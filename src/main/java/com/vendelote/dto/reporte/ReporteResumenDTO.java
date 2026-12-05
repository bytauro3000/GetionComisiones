package com.vendelote.dto.reporte;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Totales generales del reporte de ventas. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteResumenDTO {

    private int lotes;
    private int ventas;
    private BigDecimal precioVenta;
    private BigDecimal inicial;
    private BigDecimal comisionTotal;
    private BigDecimal comisionPagada;
    private BigDecimal comisionPendiente;

    /** Parte informativa que corresponde al socio (50% si la venta tiene socio). */
    private BigDecimal comisionAsociado;
    private BigDecimal comisionAsociadoPagada;
    private BigDecimal comisionAsociadoPendiente;
}
