package com.vendelote.dto.reporte;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Reporte completo de separaciones listo para pantalla o PDF. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteSeparacionesDTO {

    private String vendedor;
    private String socioFiltro;
    private LocalDate desde;
    private LocalDate hasta;
    private LocalDateTime generadoEn;
    private boolean asociado;
    private boolean incluirAnuladas;

    private ReporteSeparacionResumenDTO resumen;
    private List<ReporteSeparacionProgramaDTO> programas;
}
