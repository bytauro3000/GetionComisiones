package com.vendelote.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendelote.dto.WebAuthnCredentialDTO;
import com.vendelote.dto.WebAuthnFinishDTO;
import com.vendelote.entity.Usuario;
import com.vendelote.entity.WebAuthnChallenge;
import com.vendelote.entity.WebAuthnCredential;
import com.vendelote.enums.AccionAuditoria;
import com.vendelote.enums.EstadoUsuario;
import com.vendelote.exception.NegocioException;
import com.vendelote.exception.WebAuthnAuthenticationException;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.WebAuthnChallengeRepository;
import com.vendelote.repository.WebAuthnCredentialRepository;
import com.yubico.webauthn.AssertionRequest;
import com.yubico.webauthn.AssertionResult;
import com.yubico.webauthn.FinishAssertionOptions;
import com.yubico.webauthn.FinishRegistrationOptions;
import com.yubico.webauthn.RegistrationResult;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.StartAssertionOptions;
import com.yubico.webauthn.StartRegistrationOptions;
import com.yubico.webauthn.data.AuthenticatorAttachment;
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredential;
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions;
import com.yubico.webauthn.data.ResidentKeyRequirement;
import com.yubico.webauthn.data.UserIdentity;
import com.yubico.webauthn.data.UserVerificationRequirement;
import com.yubico.webauthn.data.AuthenticatorTransport;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;


@Slf4j
@Service
@RequiredArgsConstructor
public class WebAuthnService {

    private static final Pattern UUID_PATTERN =
            Pattern.compile("^[0-9a-fA-F-]{36}$");
    private static final int MAX_CREDENCIALES = 10;

    private final RelyingParty relyingParty;
    private final UsuarioRepository usuarioRepository;
    private final WebAuthnCredentialRepository credentialRepository;
    private final WebAuthnChallengeRepository challengeRepository;
    private final AuditoriaService auditoriaService;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${webauthn.challenge-ttl-seconds:120}")
    private long challengeTtlSeconds;

    @Value("${jwt.cookie-secure:false}")
    private boolean cookieSecure;

    @Value("${jwt.cookie-same-site:Lax}")
    private String cookieSameSite;


    @Transactional
    public JsonNode iniciarRegistro(Usuario usuario, String contrasena, HttpServletResponse response) {
        exigirUsuarioActivo(usuario);
        if (contrasena == null || !passwordEncoder.matches(contrasena, usuario.getContrasena())) {
            throw new NegocioException("Contraseña incorrecta");
        }
        if (credentialRepository.countByIdUsuarioAndRevokedFalse(usuario.getId()) >= MAX_CREDENCIALES) {
            throw new NegocioException("Ya alcanzó el máximo de dispositivos registrados");
        }

        String handle = asegurarHandle(usuario);
        UserIdentity user = UserIdentity.builder()
                .name(usuario.getCorreo())
                .displayName(nombreVisible(usuario))
                .id(YubicoCredentialRepositoryAdapter.hex(handle))
                .build();

        AuthenticatorSelectionCriteria selection = AuthenticatorSelectionCriteria.builder()
                .authenticatorAttachment(AuthenticatorAttachment.PLATFORM)
                .residentKey(ResidentKeyRequirement.REQUIRED)
                .userVerification(UserVerificationRequirement.REQUIRED)
                .build();

        PublicKeyCredentialCreationOptions options = relyingParty.startRegistration(
                StartRegistrationOptions.builder()
                        .user(user)
                        .authenticatorSelection(selection)
                        .timeout(challengeTtlSeconds * 1000)
                        .build());

        try {
            String requestJson = options.toJson();
            String publicJson = options.toCredentialsCreateJson();
            String flowId = guardarChallenge(
                    options.getChallenge(), "REGISTRO", usuario.getId(), requestJson);
            escribirCookieChallenge(response, flowId);
            return objectMapper.readTree(publicJson);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo iniciar el registro de la passkey", e);
        }
    }

    @Transactional
    public WebAuthnCredentialDTO finalizarRegistro(Usuario usuario, WebAuthnFinishDTO dto,
                                                   String flowId, HttpServletResponse response) {
        exigirUsuarioActivo(usuario);
        WebAuthnChallenge challenge = consumirDesafio(flowId, "REGISTRO", usuario.getId());
        String credentialJson = serializarCredencial(dto);

        try {
            PublicKeyCredentialCreationOptions request =
                    PublicKeyCredentialCreationOptions.fromJson(challenge.getRequestJson());
            PublicKeyCredential<com.yubico.webauthn.data.AuthenticatorAttestationResponse,
                    com.yubico.webauthn.data.ClientRegistrationExtensionOutputs> responseCredential =
                    PublicKeyCredential.parseRegistrationResponseJson(credentialJson);

            RegistrationResult result = relyingParty.finishRegistration(
                    FinishRegistrationOptions.builder()
                            .request(request)
                            .response(responseCredential)
                            .build());

            if (!result.isUserVerified()) {
                throw new NegocioException(
                        "El dispositivo no confirmó la verificación con huella, rostro o PIN");
            }
            if (result.isDiscoverable().isPresent() && !result.isDiscoverable().get()) {
                throw new NegocioException(
                        "Este dispositivo no permite el acceso directo con huella. "
                                + "Use un passkey del sistema (Google/iCloud) o el lector del teléfono");
            }

            String credentialId = result.getKeyId().getId().getBase64Url();
            String hash = YubicoCredentialRepositoryAdapter.hash(result.getKeyId().getId());
            if (credentialRepository.existsByCredentialIdHash(hash)) {
                throw new NegocioException("Este dispositivo ya está registrado");
            }

            WebAuthnCredential entity = new WebAuthnCredential();
            entity.setIdUsuario(usuario.getId());
            entity.setCredentialId(credentialId);
            entity.setCredentialIdHash(hash);
            entity.setPublicKeyCose(result.getPublicKeyCose().getBase64Url());
            entity.setSignatureCount(result.getSignatureCount());
            entity.setTransports(result.getKeyId().getTransports()
                    .map(t -> t.stream().map(AuthenticatorTransport::getId)
                            .sorted().reduce((a, b) -> a + "," + b).orElse(null))
                    .orElse(null));
            entity.setAaguid(result.getAaguid() == null ? null : result.getAaguid().getBase64Url());
            entity.setBackupEligible(result.isBackupEligible());
            entity.setBackupState(result.isBackedUp());
            entity.setNickname(limpiarNickname(dto.getNickname()));
            entity.setCreatedAt(LocalDateTime.now());
            entity.setRevoked(false);

            WebAuthnCredential guardada = credentialRepository.save(entity);
            auditoriaService.registrar(AccionAuditoria.CREAR, "WebAuthn", usuario.getId(),
                    "Passkey registrada: " + guardada.getNickname());

            return toDTO(guardada);
        } catch (NegocioException | WebAuthnAuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Registro WebAuthn rechazado para {}: {}", usuario.getCorreo(), e.getMessage());
            throw new NegocioException("No se pudo validar la huella. Intente nuevamente");
        } finally {
            borrarCookieChallenge(response);
        }
    }


    @Transactional
    public JsonNode iniciarLogin(HttpServletResponse response, String username) {
        StartAssertionOptions.StartAssertionOptionsBuilder builder = StartAssertionOptions.builder()
                .userVerification(UserVerificationRequirement.REQUIRED)
                .timeout(challengeTtlSeconds * 1000);

        // Si el usuario indicó su correo, se limita a sus credenciales: el
        // navegador va directo a la huella sin mostrar el selector de passkey.
        if (username != null && !username.isBlank()) {
            builder.username(username.trim().toLowerCase(Locale.ROOT));
        }

        AssertionRequest request = relyingParty.startAssertion(builder.build());

        try {
            String requestJson = request.toJson();
            String publicJson = request.toCredentialsGetJson();
            String flowId = guardarChallenge(
                    request.getPublicKeyCredentialRequestOptions().getChallenge(),
                    "LOGIN", null, requestJson);
            escribirCookieChallenge(response, flowId);
            return objectMapper.readTree(publicJson);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo iniciar el acceso con huella", e);
        }
    }

    @Transactional
    public Usuario finalizarLogin(WebAuthnFinishDTO dto, String flowId,
                                  HttpServletRequest request, HttpServletResponse response) {
        WebAuthnChallenge challenge = consumirDesafio(flowId, "LOGIN", null);
        String credentialJson = serializarCredencial(dto);

        try {
            AssertionRequest assertionRequest = AssertionRequest.fromJson(challenge.getRequestJson());
            PublicKeyCredential<com.yubico.webauthn.data.AuthenticatorAssertionResponse,
                    com.yubico.webauthn.data.ClientAssertionExtensionOutputs> responseCredential =
                    PublicKeyCredential.parseAssertionResponseJson(credentialJson);

            AssertionResult result = relyingParty.finishAssertion(
                    FinishAssertionOptions.builder()
                            .request(assertionRequest)
                            .response(responseCredential)
                            .build());

            if (!result.isSuccess() || !result.isUserVerified()) {
                throw new WebAuthnAuthenticationException(
                        "No se pudo verificar la huella en este dispositivo");
            }

            Usuario usuario = usuarioRepository.findByCorreo(
                            result.getUsername().trim().toLowerCase(Locale.ROOT))
                    .orElseThrow(() -> new WebAuthnAuthenticationException(
                            "No se pudo verificar la huella en este dispositivo"));

            if (usuario.getEstado() != EstadoUsuario.activo) {
                throw new WebAuthnAuthenticationException(
                        "La cuenta no está activa. Contacte al administrador");
            }

            String hash = YubicoCredentialRepositoryAdapter.hash(result.getCredentialId());
            WebAuthnCredential credential = credentialRepository
                    .findByCredentialIdHashAndRevokedFalse(hash)
                    .filter(c -> c.getIdUsuario().equals(usuario.getId()))
                    .orElseThrow(() -> new WebAuthnAuthenticationException(
                            "Este dispositivo ya no tiene acceso autorizado"));

            credential.setSignatureCount(result.getSignatureCount());
            credential.setLastUsedAt(LocalDateTime.now());
            credentialRepository.save(credential);

            auditoriaService.registrar(AccionAuditoria.LOGIN, "Usuario", usuario.getId(),
                    "LOGIN con passkey: " + usuario.getCorreo()
                            + " | IP: " + ip(request));
            return usuario;
        } catch (WebAuthnAuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Login WebAuthn rechazado: {}", e.getMessage());
            throw new WebAuthnAuthenticationException(
                    "No se pudo verificar la huella. Use correo y contraseña");
        } finally {
            borrarCookieChallenge(response);
        }
    }


    @Transactional(readOnly = true)
    public List<WebAuthnCredentialDTO> listar(Integer idUsuario) {
        return credentialRepository.findByIdUsuarioAndRevokedFalseOrderByCreatedAtDesc(idUsuario)
                .stream().map(this::toDTO).toList();
    }

    @Transactional
    public void revocar(Integer idUsuario, Long idCredencial) {
        WebAuthnCredential credential = credentialRepository
                .findByIdAndIdUsuario(idCredencial, idUsuario)
                .orElseThrow(() -> new NegocioException("Dispositivo no encontrado"));
        credential.setRevoked(true);
        credentialRepository.save(credential);
        auditoriaService.registrar(AccionAuditoria.ELIMINAR, "WebAuthn", idUsuario,
                "Passkey revocada: " + credential.getNickname());
    }


    private String guardarChallenge(ByteArray challenge, String tipo, Integer idUsuario,
                                    String requestJson) {
        WebAuthnChallenge entity = new WebAuthnChallenge();
        entity.setId(UUID.randomUUID().toString());
        entity.setChallenge(challenge.getBase64Url());
        entity.setTipo(tipo);
        entity.setIdUsuario(idUsuario);
        entity.setRequestJson(requestJson);
        entity.setCreatedAt(LocalDateTime.now());
        entity.setExpiresAt(LocalDateTime.now().plusSeconds(challengeTtlSeconds));
        entity.setUsed(false);
        return challengeRepository.save(entity).getId();
    }

    private WebAuthnChallenge consumirDesafio(String flowId, String tipo, Integer idUsuario) {
        if (flowId == null || !UUID_PATTERN.matcher(flowId).matches()) {
            throw new WebAuthnAuthenticationException("Solicitud inválida o expirada");
        }
        int filas = challengeRepository.consumir(flowId, tipo, LocalDateTime.now());
        if (filas != 1) {
            throw new WebAuthnAuthenticationException(
                    "La solicitud expiró. Intente nuevamente");
        }
        WebAuthnChallenge challenge = challengeRepository.findById(flowId)
                .orElseThrow(() -> new WebAuthnAuthenticationException(
                        "La solicitud expiró. Intente nuevamente"));
        if (idUsuario != null && !idUsuario.equals(challenge.getIdUsuario())) {
            throw new WebAuthnAuthenticationException("Solicitud inválida");
        }
        return challenge;
    }

    private String serializarCredencial(WebAuthnFinishDTO dto) {
        if (dto == null || dto.getCredential() == null || dto.getCredential().isNull()) {
            throw new NegocioException("La respuesta del dispositivo es obligatoria");
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(dto.getCredential());
        } catch (Exception e) {
            throw new NegocioException("Respuesta del dispositivo inválida");
        }
        if (json.length() > 65_536) {
            throw new NegocioException("Respuesta del dispositivo inválida");
        }
        return json;
    }

    private String asegurarHandle(Usuario usuario) {
        if (usuario.getWebauthnUserHandle() == null || usuario.getWebauthnUserHandle().isBlank()) {
            usuario.setWebauthnUserHandle(
                    UUID.randomUUID().toString().replace("-", ""));
            usuarioRepository.save(usuario);
        }
        return usuario.getWebauthnUserHandle();
    }

    private void exigirUsuarioActivo(Usuario usuario) {
        if (usuario == null || usuario.getEstado() != EstadoUsuario.activo) {
            throw new NegocioException("La cuenta no está activa");
        }
    }

    private String nombreVisible(Usuario u) {
        String nombre = ((u.getNombres() == null ? "" : u.getNombres()) + " "
                + (u.getApellidos() == null ? "" : u.getApellidos())).trim();
        return nombre.isBlank() ? u.getCorreo() : nombre;
    }

    private String limpiarNickname(String valor) {
        String limpio = valor == null ? "" : valor.replaceAll("[\\p{Cntrl}]", "").trim();
        if (limpio.isBlank()) {
            return "Dispositivo móvil";
        }
        return limpio.length() > 80 ? limpio.substring(0, 80) : limpio;
    }

    private WebAuthnCredentialDTO toDTO(WebAuthnCredential c) {
        return new WebAuthnCredentialDTO(
                c.getId(), c.getNickname(), c.getCreatedAt(), c.getLastUsedAt(),
                c.getBackupEligible(), c.getBackupState(), c.getTransports());
    }

    private void escribirCookieChallenge(HttpServletResponse response, String flowId) {
        Cookie cookie = new Cookie("webauthn_flow", flowId);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/api");
        cookie.setMaxAge((int) challengeTtlSeconds);
        cookie.setAttribute("SameSite", cookieSameSite);
        response.addCookie(cookie);
    }

    private void borrarCookieChallenge(HttpServletResponse response) {
        Cookie cookie = new Cookie("webauthn_flow", null);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/api");
        cookie.setMaxAge(0);
        cookie.setAttribute("SameSite", cookieSameSite);
        response.addCookie(cookie);
    }

    private String ip(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    @Scheduled(cron = "0 */10 * * * *")
    @Transactional
    public void limpiarDesafios() {
        challengeRepository.limpiar(LocalDateTime.now().minusMinutes(1));
    }
}

