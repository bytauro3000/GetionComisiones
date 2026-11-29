package com.vendelote.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

/** Lote incluido en una nueva separación (inicial y cuotas editables). */
@Data
public class SeparacionLoteCrearDTO {

    @NotNull(message = "El lote es obligatorio")
    private Integer idLote;

    @PositiveOrZero(message = "La inicial no puede ser negativa")
    private BigDecimal inicial;

    @Min(value = 0, message = "La cantidad de letras no puede ser negativa")
    @Max(value = 170, message = "La cantidad de letras no puede superar 170")
    private Integer numCuotas;
}
