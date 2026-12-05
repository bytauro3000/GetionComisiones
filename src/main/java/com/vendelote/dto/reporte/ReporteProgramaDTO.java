package com.vendelote.dto.reporte;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Grupo de ventas de un programa con su subtotal. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteProgramaDTO {

    private String programa;
    private int lotes;
    private int ventas;
    private BigDecimal precioVenta;
    private BigDecimal inicial;
    private BigDecimal comisionTotal;
    private BigDecimal comisionPagada;
    private BigDecimal comisionPendiente;
    private BigDecimal comisionAsociado;
    private BigDecimal comisionAsociadoPagada;
    private BigDecimal comisionAsociadoPendiente;
    private List<ReporteFilaDTO> filas;
}
