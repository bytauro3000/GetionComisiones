package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Tipo de cambio venta SBS para una fecha de emisión y estado de vigencia. */
public record TipoCambioVentaDTO(
        BigDecimal venta,
        LocalDate fechaVenta,
        LocalDate fechaEsperada,
        boolean requiereConfirmacion,
        String fuente
) {
}
