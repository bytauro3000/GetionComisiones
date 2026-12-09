package com.vendelote.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProformaDTO {

    private Integer id;

    /** Empresa referencial (opcional): la proforma puede tener lotes de varias empresas. */
    private Integer idEmpresa;

    /** Cliente/prospecto (opcional). Null = proforma sin datos del cliente. */
    private Integer idCliente;

    /** Tipo de cambio (S/ por US$) para el equivalente en soles. Si es null se toma el del BCRP. */
    private BigDecimal tipoCambio;

    /** Asociado que emite/atiende la proforma (opcional; null = jefe). */
    private Integer idVendedorAsociado;

    @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
    private String observaciones;

    /** Imagen (data URL base64) del plano con los lotes cotizados resaltados. */
    @Size(max = 16_000_000, message = "La imagen del plano es demasiado grande")
    private String planoImagen;

    /** Solo informativo en respuesta; el estado se cambia vía PATCH. */
    @Pattern(regexp = "EMITIDA|ACEPTADA|ANULADA", message = "Estado no válido")
    private String estado;

    @NotEmpty(message = "Agregue al menos un lote a la proforma")
    @Valid
    private List<DetalleProformaDTO> detalles;
}
