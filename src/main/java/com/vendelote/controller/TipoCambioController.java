package com.vendelote.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vendelote.dto.TipoCambioDTO;
import com.vendelote.dto.TipoCambioVentaDTO;
import com.vendelote.service.TipoCambioService;

import lombok.RequiredArgsConstructor;

/** Tipos de cambio SBS compra/venta del día (BCRP). */
@RestController
@RequestMapping("/api/tipo-cambio")
@RequiredArgsConstructor
public class TipoCambioController {

    private final TipoCambioService tipoCambioService;

    @GetMapping
    public ResponseEntity<TipoCambioDTO> actual() {
        return ResponseEntity.ok(tipoCambioService.obtener());
    }

    @GetMapping("/venta")
    public ResponseEntity<TipoCambioVentaDTO> venta(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(tipoCambioService.obtenerVentaInfo(fecha));
    }
}
