package com.vendelote.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.vendelote.dto.LoginResponse;
import com.vendelote.entity.RefreshToken;
import com.vendelote.entity.Usuario;
import com.vendelote.enums.AccionAuditoria;
import com.vendelote.security.JwtUtil;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;


@Service
@RequiredArgsConstructor
public class AuthSessionService {

    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;
    private final SesionActivaService sesionActivaService;
    private final AuditoriaService auditoriaService;

    @Value("${jwt.cookie-secure:false}")
    private boolean cookieSecure;

    @Value("${jwt.cookie-same-site:Lax}")
    private String cookieSameSite;

    public LoginResponse iniciarSesion(Usuario usuario, HttpServletRequest request,
                                       HttpServletResponse response, String metodo) {
        String token = jwtUtil.generateTokenFromUsuario(usuario);
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(usuario.getId());
        agregarCookieRefreshToken(response, refreshToken.getToken());

        String ip = obtenerIpCliente(request);
        sesionActivaService.registrarLogin(usuario, ip, request.getHeader("User-Agent"));
        auditoriaService.registrar(AccionAuditoria.LOGIN, "Usuario", usuario.getId(),
                "LOGIN exitoso (" + metodo + "): " + usuario.getCorreo() + " | IP: " + ip);

        return new LoginResponse(token);
    }

    public void agregarCookieRefreshToken(HttpServletResponse response, String refreshToken) {
        Cookie cookie = new Cookie("refresh_token", refreshToken);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge(7 * 24 * 60 * 60);
        cookie.setAttribute("SameSite", cookieSameSite);
        response.addCookie(cookie);
    }

    public void eliminarCookieRefreshToken(HttpServletResponse response) {
        Cookie cookie = new Cookie("refresh_token", null);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        cookie.setAttribute("SameSite", cookieSameSite);
        response.addCookie(cookie);
    }

    public String obtenerIpCliente(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
