package com.vendelote.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vendelote.dto.reporte.ReporteVentasDTO;
import com.vendelote.service.ReporteVentasPdfService;
import com.vendelote.service.ReporteVentasService;

import lombok.RequiredArgsConstructor;

/** Reportes de ventas del vendedor autenticado (jefe o socio). */
@RestController
@RequestMapping("/api/reportes/ventas")
@RequiredArgsConstructor
public class ReporteVentasController {

    private final ReporteVentasService reporteService;
    private final ReporteVentasPdfService pdfService;

    @GetMapping
    public ResponseEntity<ReporteVentasDTO> obtener(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer idProyecto,
            @RequestParam(required = false) Integer idVendedorAsociado,
            @RequestParam(defaultValue = "false") boolean incluirAnuladas) {
        return ResponseEntity.ok(reporteService.generar(
                desde, hasta, idProyecto, idVendedorAsociado, incluirAnuladas));
    }

    @GetMapping("/pdf")
    public ResponseEntity<byte[]> pdf(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer idProyecto,
            @RequestParam(required = false) Integer idVendedorAsociado,
            @RequestParam(defaultValue = "false") boolean incluirAnuladas) {
        ReporteVentasDTO reporte = reporteService.generar(
                desde, hasta, idProyecto, idVendedorAsociado, incluirAnuladas);
        byte[] pdf = pdfService.generar(reporte);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"reporte-mis-ventas.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
