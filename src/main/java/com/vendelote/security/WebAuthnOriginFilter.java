package com.vendelote.security;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;


@Component
public class WebAuthnOriginFilter extends OncePerRequestFilter {

    private final Set<String> origenesPermitidos;

    public WebAuthnOriginFilter(@Value("${webauthn.origins:http://localhost:4200}")
                                String origenes) {
        this.origenesPermitidos = Arrays.stream(origenes.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(this::normalizar)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        boolean ceremonia = uri.startsWith("/api/auth/webauthn/")
                || uri.startsWith("/api/perfil/webauthn/");

        if (!ceremonia || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank()
                && !origenesPermitidos.contains(normalizar(origin))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"mensaje\":\"Origen no autorizado\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String normalizar(String valor) {
        String v = valor.trim().toLowerCase(java.util.Locale.ROOT);
        return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
    }
}
