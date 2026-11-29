package com.vendelote.service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;


@Component
public class WebAuthnRateLimiter {

    private final Map<String, Deque<Long>> intentos = new ConcurrentHashMap<>();

    public boolean permitir(String clave, int maximo, long ventanaMs) {
        long ahora = Instant.now().toEpochMilli();
        Deque<Long> cola = intentos.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (cola) {
            while (!cola.isEmpty() && ahora - cola.peekFirst() > ventanaMs) {
                cola.pollFirst();
            }
            if (cola.size() >= maximo) {
                return false;
            }
            cola.addLast(ahora);
            return true;
        }
    }
}
