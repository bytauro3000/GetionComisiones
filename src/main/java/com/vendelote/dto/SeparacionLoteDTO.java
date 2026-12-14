package com.vendelote.dto;

import java.math.BigDecimal;

/** Línea de un recibo de separación. */
public record SeparacionLoteDTO(
        Integer idLote,
        String empresaNombre,
        String programa,
        String nombrePrograma,
        String manzana,
        String numero,
        BigDecimal areaM2,
        BigDecimal precioM2,
        BigDecimal precio,
        BigDecimal inicial,
        Integer numCuotas
) {
}
