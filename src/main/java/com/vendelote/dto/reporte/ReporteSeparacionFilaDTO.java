package com.vendelote.dto.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Una fila del reporte: un lote dentro de un recibo de separación. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteSeparacionFilaDTO {

    private Integer idSeparacion;
    private String numero;
    private LocalDate fechaSeparacion;
    private LocalDate fechaVence;
    private Integer diasRestantes;
    private Integer plazoDias;

    private String programa;
    private String manzana;
    private String numeroLote;
    private BigDecimal areaM2;
    private BigDecimal precio;
    private BigDecimal inicial;
    private Integer numCuotas;

    private String cliente;
    private String documento;
    private String telefono;

    private BigDecimal monto;
    private String moneda;
    private String estado;
    private String vendedor;
    private String nota;
    private Integer idVenta;

    /** El monto corresponda al recibo, no a cada lote. */
    private boolean primeraFilaSeparacion;
}
