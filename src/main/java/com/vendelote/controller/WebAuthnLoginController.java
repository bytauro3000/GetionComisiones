package com.vendelote.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendelote.dto.LoginResponse;
import com.vendelote.dto.WebAuthnFinishDTO;
import com.vendelote.entity.Usuario;
import com.vendelote.exception.NegocioException;
import com.vendelote.service.AuthSessionService;
import com.vendelote.service.WebAuthnRateLimiter;
import com.vendelote.service.WebAuthnService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;


@RestController
@RequestMapping("/api/auth/webauthn")
@RequiredArgsConstructor
public class WebAuthnLoginController {

    private final WebAuthnService webAuthnService;
    private final AuthSessionService authSessionService;
    private final WebAuthnRateLimiter rateLimiter;

    @PostMapping("/login/opciones")
    public ResponseEntity<JsonNode> opcionesLogin(
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest request,
            HttpServletResponse response) {
        exigirLimite("login-opciones:" + authSessionService.obtenerIpCliente(request), 20);
        String username = body != null ? body.get("username") : null;
        return ResponseEntity.ok(webAuthnService.iniciarLogin(response, username));
    }

    @PostMapping("/login/verificar")
    public ResponseEntity<LoginResponse> verificarLogin(
            @Valid @RequestBody WebAuthnFinishDTO dto,
            @CookieValue(name = "webauthn_flow", required = false) String flowId,
            HttpServletRequest request,
            HttpServletResponse response) {
        exigirLimite("login-verificar:" + authSessionService.obtenerIpCliente(request), 10);
        Usuario usuario = webAuthnService.finalizarLogin(dto, flowId, request, response);
        return ResponseEntity.ok(authSessionService.iniciarSesion(
                usuario, request, response, "huella/passkey"));
    }

    private void exigirLimite(String clave, int maximo) {
        if (!rateLimiter.permitir(clave, maximo, 60_000)) {
            throw new NegocioException("Demasiados intentos. Espere un minuto");
        }
    }
}
