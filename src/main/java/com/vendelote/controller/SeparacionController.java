package com.vendelote.controller;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vendelote.dto.SeparacionCrearDTO;
import com.vendelote.dto.SeparacionDTO;
import com.vendelote.dto.SeparacionEditarDTO;
import com.vendelote.entity.Separacion;
import com.vendelote.enums.AccionAuditoria;
import com.vendelote.service.AuditoriaService;
import com.vendelote.service.SeparacionPdfService;
import com.vendelote.service.SeparacionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Recibos de separación multi-lote (serie RS-). */
@RestController
@RequestMapping("/api/separaciones")
@RequiredArgsConstructor
public class SeparacionController {

    private final SeparacionService separacionService;
    private final SeparacionPdfService separacionPdfService;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public ResponseEntity<List<SeparacionDTO>> listar() {
        return ResponseEntity.ok(separacionService.listar());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SeparacionDTO> obtener(@PathVariable Integer id) {
        return ResponseEntity.ok(separacionService.obtener(id));
    }

    @PostMapping
    public ResponseEntity<SeparacionDTO> crear(@Valid @RequestBody SeparacionCrearDTO dto) {
        SeparacionDTO creada = separacionService.crear(dto);
        auditoriaService.registrar(AccionAuditoria.CREAR, "Separacion", creada.id(),
                "Separación creada: " + creada.numero() + " | USD " + creada.monto());
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @PutMapping("/{id}")
    public ResponseEntity<SeparacionDTO> editar(@PathVariable Integer id,
                                                @Valid @RequestBody SeparacionEditarDTO dto) {
        SeparacionDTO actualizada = separacionService.editar(id, dto);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Separacion", id,
                "Separación editada: " + actualizada.numero());
        return ResponseEntity.ok(actualizada);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> anular(@PathVariable Integer id) {
        separacionService.anular(id);
        auditoriaService.registrar(AccionAuditoria.ELIMINAR, "Separacion", id,
                "Separación anulada");
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Integer id) {
        Separacion sep = separacionService.buscar(id);
        byte[] pdf = separacionPdfService.generar(sep);
        String nombre = "Separacion-" + sep.getNumero() + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + nombre + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    /** PDF por enlace público (sin login) para enviar por WhatsApp. */
    @GetMapping("/pdf-publico/{token}")
    public ResponseEntity<byte[]> pdfPublico(@PathVariable String token) {
        Separacion sep = separacionService.buscarPorToken(token);
        byte[] pdf = separacionPdfService.generar(sep);
        String nombre = "Separacion-" + sep.getNumero() + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + nombre + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
