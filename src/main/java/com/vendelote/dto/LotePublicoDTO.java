package com.vendelote.dto;

import java.math.BigDecimal;

public record LotePublicoDTO(
        String programa,
        String programaNombre,
        String manzana,
        String numero,
        String estado,
        BigDecimal areaM2,
        BigDecimal precioM2,
        BigDecimal precio,
        BigDecimal inicial,
        Integer numCuotas
) {
}
