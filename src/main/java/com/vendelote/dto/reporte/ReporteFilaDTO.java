package com.vendelote.dto.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Una fila del reporte: un lote vendido dentro de una venta. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReporteFilaDTO {

    private Integer idVenta;
    private LocalDate fechaVenta;
    private String programa;
    private String manzana;
    private String numero;
    private BigDecimal areaM2;
    private BigDecimal precioM2;
    private BigDecimal precio;
    private BigDecimal inicial;
    private String modalidad;
    private String cliente;
    private String documento;
    private String vendedor;
    private String estado;

    private BigDecimal porcentajeComision;
    private BigDecimal comisionTotal;
    private BigDecimal comisionPagada;
    private BigDecimal comisionPendiente;
    private BigDecimal comisionAsociado;
    private BigDecimal comisionAsociadoPagada;

    /**
     * La comisión es de la VENTA, no de cada lote. Solo la primera fila de
     * una venta lleva los importes para no duplicarlos en pantalla/PDF.
     */
    private boolean primeraFilaVenta;
}
