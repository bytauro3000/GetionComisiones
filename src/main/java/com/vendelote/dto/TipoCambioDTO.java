package com.vendelote.dto;

import java.math.BigDecimal;

/** Tipo de cambio de compra (S/ por US$) publicado por el BCRP. */
public record TipoCambioDTO(
        BigDecimal compra,
        String fecha,
        String fuente
) {
}
