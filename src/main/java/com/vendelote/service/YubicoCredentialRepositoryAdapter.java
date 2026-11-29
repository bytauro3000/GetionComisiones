package com.vendelote.service;

import java.security.MessageDigest;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.vendelote.entity.Usuario;
import com.vendelote.entity.WebAuthnCredential;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.WebAuthnCredentialRepository;
import com.yubico.webauthn.CredentialRepository;
import com.yubico.webauthn.RegisteredCredential;
import com.yubico.webauthn.data.AuthenticatorTransport;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor;
import com.yubico.webauthn.data.PublicKeyCredentialType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;


@Slf4j
@Component
@RequiredArgsConstructor
public class YubicoCredentialRepositoryAdapter implements CredentialRepository {

    private final UsuarioRepository usuarioRepository;
    private final WebAuthnCredentialRepository credentialRepository;

    @Override
    public Set<PublicKeyCredentialDescriptor> getCredentialIdsForUsername(String username) {
        return usuarioRepository.findByCorreo(normalizar(username))
                .map(u -> credentialRepository.findActivasByUsuario(u.getId()).stream()
                        .map(this::descriptor)
                        .collect(Collectors.toSet()))
                .orElseGet(Collections::emptySet);
    }

    @Override
    public Optional<ByteArray> getUserHandleForUsername(String username) {
        return usuarioRepository.findByCorreo(normalizar(username))
                .map(Usuario::getWebauthnUserHandle)
                .filter(h -> h != null && !h.isBlank())
                .map(YubicoCredentialRepositoryAdapter::hex);
    }

    @Override
    public Optional<String> getUsernameForUserHandle(ByteArray userHandle) {
        if (userHandle == null) {
            return Optional.empty();
        }
        return usuarioRepository.findByWebauthnUserHandle(userHandle.getHex())
                .map(Usuario::getCorreo);
    }

    @Override
    public Optional<RegisteredCredential> lookup(ByteArray credentialId, ByteArray userHandle) {
        if (credentialId == null || userHandle == null) {
            return Optional.empty();
        }
        return credentialRepository.findByCredentialIdHashAndRevokedFalse(hash(credentialId))
                .flatMap(c -> usuarioRepository.findById(c.getIdUsuario())
                        .filter(u -> userHandle.getHex().equalsIgnoreCase(u.getWebauthnUserHandle()))
                        .map(u -> registered(c, u)));
    }

    @Override
    public Set<RegisteredCredential> lookupAll(ByteArray credentialId) {
        if (credentialId == null) {
            return Collections.emptySet();
        }
        return credentialRepository.findByCredentialIdHashAndRevokedFalse(hash(credentialId))
                .flatMap(c -> usuarioRepository.findById(c.getIdUsuario())
                        .map(u -> registered(c, u)))
                .map(Set::of)
                .orElseGet(Collections::emptySet);
    }

    private RegisteredCredential registered(WebAuthnCredential c, Usuario u) {
        return RegisteredCredential.builder()
                .credentialId(b64(c.getCredentialId()))
                .userHandle(hex(u.getWebauthnUserHandle()))
                .publicKeyCose(b64(c.getPublicKeyCose()))
                .signatureCount(c.getSignatureCount())
                .backupEligible(c.getBackupEligible())
                .backupState(c.getBackupState())
                .build();
    }

    private PublicKeyCredentialDescriptor descriptor(WebAuthnCredential c) {
        PublicKeyCredentialDescriptor.PublicKeyCredentialDescriptorBuilder builder =
                PublicKeyCredentialDescriptor.builder()
                        .id(b64(c.getCredentialId()))
                        .type(PublicKeyCredentialType.PUBLIC_KEY);

        Set<AuthenticatorTransport> transports = transportes(c.getTransports());
        if (!transports.isEmpty()) {
            builder.transports(transports);
        }
        return builder.build();
    }

    private Set<AuthenticatorTransport> transportes(String valor) {
        if (valor == null || valor.isBlank()) {
            return Collections.emptySet();
        }
        return java.util.Arrays.stream(valor.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(AuthenticatorTransport::of)
                .collect(Collectors.toSet());
    }

    public static ByteArray b64(String valor) {
        try {
            return ByteArray.fromBase64Url(valor);
        } catch (Exception e) {
            throw new IllegalStateException("Credencial WebAuthn inválida", e);
        }
    }

    public static ByteArray hex(String valor) {
        try {
            return ByteArray.fromHex(valor);
        } catch (Exception e) {
            throw new IllegalStateException("Handle WebAuthn inválido", e);
        }
    }

    public static String hash(ByteArray credentialId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(credentialId.getBytes());
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo calcular el hash de la credencial", e);
        }
    }

    public static String hash(String credentialIdBase64Url) {
        return hash(b64(credentialIdBase64Url));
    }

    private String normalizar(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
