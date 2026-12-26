package com.vendelote.controller;

import java.io.IOException;
import java.util.Base64;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vendelote.dto.CobrarPagosDTO;
import com.vendelote.dto.ComisionListadoDTO;
import com.vendelote.dto.ComisionRepartoDTO;
import com.vendelote.dto.ComisionRepartoSocioDTO;
import com.vendelote.dto.FacturadoExternoDTO;
import com.vendelote.entity.FacturaExterna;
import com.vendelote.enums.AccionAuditoria;
import com.vendelote.exception.NegocioException;
import com.vendelote.service.AuditoriaService;
import com.vendelote.service.ComisionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Comisiones y cobros del vendedor (tenant).
 * POST /{id}/pagos → cobrar 1..N pagos; POST /{id}/pagos/{idPago}/revertir → deshacer.
 */
@RestController
@RequestMapping("/api/comisiones")
@RequiredArgsConstructor
public class ComisionController {

    private final ComisionService comisionService;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public ResponseEntity<List<ComisionListadoDTO>> listar(
            @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(comisionService.listar(estado));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ComisionListadoDTO> obtener(@PathVariable Integer id) {
        return ResponseEntity.ok(comisionService.obtener(id));
    }

    @GetMapping("/{id}/reparto")
    public ResponseEntity<List<ComisionRepartoDTO>> obtenerReparto(@PathVariable Integer id) {
        return ResponseEntity.ok(comisionService.obtenerRepartos(id));
    }

    /** Reemplaza el reparto con socios (inicial y/o letras). */
    @PutMapping("/{id}/reparto")
    public ResponseEntity<ComisionListadoDTO> actualizarReparto(
            @PathVariable Integer id,
            @RequestBody List<ComisionRepartoSocioDTO> socios) {
        ComisionListadoDTO resultado = comisionService.actualizarReparto(id, socios);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Reparto de comisión actualizado: " + socios.size() + " socio(s)");
        return ResponseEntity.ok(resultado);
    }

    /** Regenera el plan de pagos pendiente con los datos actuales de la venta. */
    @PostMapping("/{id}/recalcular-plan")
    public ResponseEntity<ComisionListadoDTO> recalcularPlan(@PathVariable Integer id) {
        ComisionListadoDTO resultado = comisionService.recalcularPlan(id);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Plan de pagos recalculado");
        return ResponseEntity.ok(resultado);
    }

    @PostMapping("/{id}/pagos")
    public ResponseEntity<ComisionListadoDTO> cobrar(@PathVariable Integer id,
                                                     @Valid @RequestBody CobrarPagosDTO dto) {
        ComisionListadoDTO resultado = comisionService.cobrar(id, dto);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Cobro registrado: " + dto.getPagos().size() + " pago(s) | fecha: " + dto.getFechaPago()
                        + (dto.getFormaPago() != null ? " | " + dto.getFormaPago() : ""));
        return ResponseEntity.ok(resultado);
    }

    @PostMapping("/{id}/pagos/{idPago}/revertir")
    public ResponseEntity<ComisionListadoDTO> revertir(@PathVariable Integer id,
                                                       @PathVariable Integer idPago) {
        ComisionListadoDTO resultado = comisionService.revertirCobro(id, idPago);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Cobro revertido: pago #" + idPago);
        return ResponseEntity.ok(resultado);
    }

    @PostMapping("/{id}/pagos/{idPago}/facturado-externo")
    public ResponseEntity<ComisionListadoDTO> marcarFacturadoExterno(
            @PathVariable Integer id,
            @PathVariable Integer idPago,
            @RequestBody FacturadoExternoDTO dto) {
        ComisionListadoDTO resultado = comisionService.marcarFacturadoExterno(
                id, idPago, dto.isFacturadoExterno());
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Pago #" + idPago + (dto.isFacturadoExterno()
                        ? " marcado como ya facturado externamente"
                        : " habilitado nuevamente para facturación"));
        return ResponseEntity.ok(resultado);
    }

    /** Registra el PDF de una factura emitida en SUNAT SOL para 1..N pagos de la comisión. */
    @PostMapping(value = "/{id}/factura-externa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ComisionListadoDTO> registrarFacturaExterna(
            @PathVariable Integer id,
            @RequestParam("pagos") List<Integer> pagos,
            @RequestParam("archivo") MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new NegocioException("Seleccione el PDF de la factura emitida en SOL");
        }
        String nombre = archivo.getOriginalFilename() != null
                ? archivo.getOriginalFilename() : "factura-sol.pdf";
        String contentType = archivo.getContentType() != null ? archivo.getContentType() : "";
        if (!nombre.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                && !contentType.toLowerCase(java.util.Locale.ROOT).contains("pdf")) {
            throw new NegocioException("El archivo debe ser un PDF");
        }
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (IOException e) {
            throw new NegocioException("No se pudo leer el archivo PDF");
        }
        ComisionListadoDTO resultado = comisionService.registrarFacturaExterna(
                id, pagos, nombre, contenido);
        auditoriaService.registrar(AccionAuditoria.ACTUALIZAR, "Comision", id,
                "Factura SOL registrada para " + pagos.size() + " pago(s): " + nombre);
        return ResponseEntity.ok(resultado);
    }

    /** Ver/descargar el PDF de la factura SOL registrada. */
    @GetMapping(value = "/facturas-externas/{idFactura}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> descargarFacturaExterna(@PathVariable Integer idFactura) {
        FacturaExterna factura = comisionService.obtenerFacturaExterna(idFactura);
        byte[] pdf = Base64.getDecoder().decode(factura.getContenidoBase64());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + factura.getNombreArchivo() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
