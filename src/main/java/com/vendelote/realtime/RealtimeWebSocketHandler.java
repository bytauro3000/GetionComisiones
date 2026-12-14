package com.vendelote.realtime;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Canal WebSocket único para avisos de cambios. Normalmente solo notifica que
 * algo cambió; para eventos concretos (p. ej. una separación vencida) puede
 * incluir un mensaje breve para mostrar un toast global.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RealtimeWebSocketHandler extends TextWebSocketHandler {

    private final Set<WebSocketSession> sesiones = ConcurrentHashMap.newKeySet();
    private final AtomicLong version = new AtomicLong();
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sesiones.add(session);
        log.debug("WebSocket conectado: {}", session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sesiones.remove(session);
        log.debug("WebSocket cerrado: {} ({})", session.getId(), status);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        // El cliente envía "ping" periódicamente para mantener viva la conexión
        // detrás de proxies/Render.
        if ("ping".equalsIgnoreCase(message.getPayload())) {
            enviar(session, "{\"type\":\"pong\"}");
        }
    }

    /** Avisa a todas las vistas internas y enlaces públicos conectados. */
    public void broadcastDataChanged() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "data-changed");
        payload.put("version", version.incrementAndGet());
        broadcast(toJson(payload));
    }

    /**
     * Avisa un evento de negocio concreto. El frontend lo usa para mostrar un
     * toast global y recargar la vista afectada.
     */
    public void broadcastUpdate(String entity, String action, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "update");
        payload.put("entity", entity);
        payload.put("action", action);
        payload.put("message", message == null ? "" : message);
        payload.put("version", version.incrementAndGet());
        broadcast(toJson(payload));
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.warn("No se pudo serializar el aviso WebSocket", e);
            return "{\"type\":\"data-changed\",\"version\":" + version.incrementAndGet() + "}";
        }
    }

    private void broadcast(String payload) {
        for (WebSocketSession session : sesiones) {
            try {
                enviar(session, payload);
            } catch (Exception e) {
                sesiones.remove(session);
                try {
                    session.close(CloseStatus.SERVER_ERROR);
                } catch (IOException ignored) {
                    // La sesión ya no es utilizable.
                }
            }
        }
    }

    private void enviar(WebSocketSession session, String payload) throws IOException {
        if (!session.isOpen()) {
            sesiones.remove(session);
            return;
        }
        synchronized (session) {
            session.sendMessage(new TextMessage(payload));
        }
    }
}
