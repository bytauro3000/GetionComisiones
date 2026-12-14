package com.vendelote.dto.reporte;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Totales generales del reporte de separaciones. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteSeparacionResumenDTO {

    private int lotes;
    private int separaciones;
    private int vencidas;
    private int porVencer;
    private int externas;
    private BigDecimal montoUsd;
    private BigDecimal montoPen;
}
