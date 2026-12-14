package com.vendelote.dto.reporte;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Grupo de separaciones de un programa con su subtotal. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteSeparacionProgramaDTO {

    private String programa;
    private int lotes;
    private int separaciones;
    private int vencidas;
    private int porVencer;
    private int externas;
    private BigDecimal montoUsd;
    private BigDecimal montoPen;
    private List<ReporteSeparacionFilaDTO> filas;
}
