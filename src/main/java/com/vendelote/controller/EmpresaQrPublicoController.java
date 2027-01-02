package com.vendelote.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vendelote.service.EmpresaQrService;

import lombok.RequiredArgsConstructor;

/**
 * Imagen pública del QR de pago (Plin / Yape) a partir de un token opaco.
 * Se usa en el mensaje de WhatsApp que recibe el cliente.
 */
@RestController
@RequestMapping("/api/public/qr")
@RequiredArgsConstructor
public class EmpresaQrPublicoController {

    private final EmpresaQrService empresaQrService;

    @GetMapping("/{token}")
    public ResponseEntity<byte[]> obtener(@PathVariable String token) {
        return empresaQrService.recursoPublico(token)
                .map(recurso -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .contentType(MediaType.parseMediaType(recurso.contentType()))
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(recurso.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
