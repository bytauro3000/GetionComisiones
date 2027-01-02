package com.vendelote.controller;

import java.util.List;

import org.springframework.http.CacheControl;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vendelote.dto.DocumentoAdjuntoDTO;
import com.vendelote.dto.EmpresaDTO;
import com.vendelote.entity.Empresa;
import com.vendelote.enums.AccionAuditoria;
import com.vendelote.exception.NegocioException;
import com.vendelote.service.AuditoriaService;
import com.vendelote.service.DocumentoAdjuntoService;
import com.vendelote.service.EmpresaQrService;
import com.vendelote.service.EmpresaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Empresas del vendedor autenticado (tenant). */
@RestController
@RequestMapping("/api/empresas")
@RequiredArgsConstructor
public class EmpresaController {

    private final EmpresaService empresaService;
    private final DocumentoAdjuntoService documentoAdjuntoService;
    private final EmpresaQrService empresaQrService;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public ResponseEntity<List<Empresa>> listar() {
        return ResponseEntity.ok(empresaService.listar());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Empresa> obtener(@PathVariable Integer id) {
        return ResponseEntity.ok(empresaService.buscar(id));
    }

    @PostMapping
    public ResponseEntity<Empresa> crear(@Valid @RequestBody EmpresaDTO dto) {
        Empresa creada = empresaService.crear(dto);
        auditoriaService.registrar(AccionAuditoria.CREAR, "Empresa", creada.getId(),
                "Empresa creada: " + creada.getRuc() + " - " + creada.getRazonSocial());
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Empresa> editar(@PathVariable Integer id, @Valid @RequestBody EmpresaDTO dto) {
        Empresa actualizada = empresaService.editar(id, dto);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Empresa", id,
                "Empresa editada: " + actualizada.getRuc() + " - " + actualizada.getRazonSocial());
        return ResponseEntity.ok(actualizada);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        Empresa empresa = empresaService.buscar(id);
        String detalle = "Empresa eliminada: " + empresa.getRuc() + " - " + empresa.getRazonSocial();
        empresaService.eliminar(id);
        auditoriaService.registrar(AccionAuditoria.ELIMINAR, "Empresa", id, detalle);
        return ResponseEntity.noContent().build();
    }

    // ── Documentos PDF (vigencia de poderes, ficha RUC) ──────────────────────

    @PostMapping(value = "/{id}/documentos/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Empresa> subirDocumento(@PathVariable Integer id,
                                                  @PathVariable String tipo,
                                                  @RequestPart("archivo") MultipartFile archivo) {
        empresaService.buscar(id);
        DocumentoAdjuntoDTO doc = documentoAdjuntoService.subir(
                DocumentoAdjuntoService.ENTIDAD_EMPRESA, id, tipo, archivo);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Empresa", id,
                "Documento subido: " + doc.getEtiqueta() + " (" + doc.getNombreArchivo() + ")");
        return ResponseEntity.ok(empresaService.buscar(id));
    }

    @GetMapping("/{id}/documentos/{tipo}/archivo")
    public ResponseEntity<byte[]> verDocumento(@PathVariable Integer id, @PathVariable String tipo) {
        empresaService.buscar(id);
        DocumentoAdjuntoService.ArchivoRecurso recurso = documentoAdjuntoService
                .recurso(DocumentoAdjuntoService.ENTIDAD_EMPRESA, id, tipo)
                .orElseThrow(() -> new NegocioException("Documento no encontrado"));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + recurso.nombreArchivo() + "\"")
                .body(recurso.bytes());
    }

    @DeleteMapping("/{id}/documentos/{tipo}")
    public ResponseEntity<Empresa> eliminarDocumento(@PathVariable Integer id, @PathVariable String tipo) {
        empresaService.buscar(id);
        documentoAdjuntoService.eliminar(DocumentoAdjuntoService.ENTIDAD_EMPRESA, id, tipo);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Empresa", id,
                "Documento eliminado: " + tipo);
        return ResponseEntity.ok(empresaService.buscar(id));
    }

    // ── QR de pago (Plin / Yape) ─────────────────────────────────────────────

    @PostMapping(value = "/{id}/qr/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Empresa> subirQr(@PathVariable Integer id,
                                           @PathVariable String tipo,
                                           @RequestPart("archivo") MultipartFile archivo) {
        empresaService.buscar(id);
        empresaQrService.subir(id, tipo, archivo);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Empresa", id,
                "QR subido: " + tipo.toUpperCase());
        return ResponseEntity.ok(empresaService.buscar(id));
    }

    @GetMapping("/{id}/qr/{tipo}/imagen")
    public ResponseEntity<byte[]> verQr(@PathVariable Integer id, @PathVariable String tipo) {
        empresaService.buscar(id);
        EmpresaQrService.QrRecurso recurso = empresaQrService.recurso(id, tipo)
                .orElseThrow(() -> new NegocioException("QR no encontrado"));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(recurso.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(recurso.bytes());
    }

    @DeleteMapping("/{id}/qr/{tipo}")
    public ResponseEntity<Empresa> eliminarQr(@PathVariable Integer id, @PathVariable String tipo) {
        empresaService.buscar(id);
        empresaQrService.eliminar(id, tipo);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Empresa", id,
                "QR eliminado: " + tipo.toUpperCase());
        return ResponseEntity.ok(empresaService.buscar(id));
    }
}
