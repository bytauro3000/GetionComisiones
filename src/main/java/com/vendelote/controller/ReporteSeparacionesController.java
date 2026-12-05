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

import com.vendelote.dto.reporte.ReporteSeparacionesDTO;
import com.vendelote.service.ReporteSeparacionesPdfService;
import com.vendelote.service.ReporteSeparacionesService;

import lombok.RequiredArgsConstructor;

/** Reporte de separaciones del vendedor autenticado (jefe o socio). */
@RestController
@RequestMapping("/api/reportes/separaciones")
@RequiredArgsConstructor
public class ReporteSeparacionesController {

    private final ReporteSeparacionesService reporteService;
    private final ReporteSeparacionesPdfService pdfService;

    @GetMapping
    public ResponseEntity<ReporteSeparacionesDTO> obtener(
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
        ReporteSeparacionesDTO reporte = reporteService.generar(
                desde, hasta, idProyecto, idVendedorAsociado, incluirAnuladas);
        byte[] pdf = pdfService.generar(reporte);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"reporte-mis-separaciones.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
