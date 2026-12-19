package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Tipo de cambio SBS (S/ por US$) publicado por el BCRP:
 * compra para referencia general y venta para detracciones.
 */
public record TipoCambioDTO(
        BigDecimal compra,
        BigDecimal venta,
        String fecha,
        String fuente,
        LocalDate fechaVenta
) {
}
