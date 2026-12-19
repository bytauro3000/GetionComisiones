package com.vendelote.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class NotaCreditoCrearDTO {

    /** Catálogo 09 de SUNAT. Por defecto 01 (anulación de la operación). */
    @Pattern(regexp = "0[1-9]", message = "Código de motivo SUNAT no válido")
    private String codMotivo = "01";

    @NotBlank(message = "Indique la descripción del motivo")
    @Size(max = 250, message = "La descripción del motivo no puede superar 250 caracteres")
    private String desMotivo;
}
