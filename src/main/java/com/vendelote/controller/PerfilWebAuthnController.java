package com.vendelote.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendelote.dto.WebAuthnCredentialDTO;
import com.vendelote.dto.WebAuthnFinishDTO;
import com.vendelote.dto.WebAuthnRegisterStartDTO;
import com.vendelote.entity.Usuario;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.security.TenantContext;
import com.vendelote.service.AuthSessionService;
import com.vendelote.service.WebAuthnRateLimiter;
import com.vendelote.service.WebAuthnService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;


@RestController
@RequestMapping("/api/perfil/webauthn")
@RequiredArgsConstructor
public class PerfilWebAuthnController {

    private final WebAuthnService webAuthnService;
    private final WebAuthnRateLimiter rateLimiter;
    private final AuthSessionService authSessionService;
    private final UsuarioRepository usuarioRepository;

    @PostMapping("/registro/opciones")
    public ResponseEntity<JsonNode> opcionesRegistro(
            @Valid @RequestBody WebAuthnRegisterStartDTO dto,
            HttpServletRequest request,
            HttpServletResponse response) {
        Usuario usuario = usuarioActual();
        exigirLimite("registro:" + authSessionService.obtenerIpCliente(request), 10);
        return ResponseEntity.ok(webAuthnService.iniciarRegistro(
                usuario, dto.getContrasena(), response));
    }

    @PostMapping("/registro/verificar")
    public ResponseEntity<WebAuthnCredentialDTO> verificarRegistro(
            @Valid @RequestBody WebAuthnFinishDTO dto,
            @CookieValue(name = "webauthn_flow", required = false) String flowId,
            HttpServletRequest request,
            HttpServletResponse response) {
        Usuario usuario = usuarioActual();
        exigirLimite("registro-verificar:" + authSessionService.obtenerIpCliente(request), 10);
        return ResponseEntity.ok(
                webAuthnService.finalizarRegistro(usuario, dto, flowId, response));
    }

    @GetMapping("/credenciales")
    public ResponseEntity<List<WebAuthnCredentialDTO>> listar() {
        return ResponseEntity.ok(webAuthnService.listar(usuarioActual().getId()));
    }

    @DeleteMapping("/credenciales/{id}")
    public ResponseEntity<Map<String, String>> revocar(@PathVariable Long id) {
        webAuthnService.revocar(usuarioActual().getId(), id);
        return ResponseEntity.ok(Map.of("mensaje", "Acceso del dispositivo revocado"));
    }

    private Usuario usuarioActual() {
        Integer id = TenantContext.idUsuarioActual();
        if (id == null) {
            throw new NegocioException("No se pudo identificar al usuario autenticado");
        }
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new NegocioException("Usuario no encontrado"));
    }

    private void exigirLimite(String clave, int maximo) {
        if (!rateLimiter.permitir(clave, maximo, 60_000)) {
            throw new NegocioException("Demasiados intentos. Espere un minuto");
        }
    }
}
