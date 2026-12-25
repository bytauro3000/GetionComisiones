package com.vendelote.dto;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Saldo y lotes/pagos cobrados de un socio para el detalle y la liquidación. */
@Data
@AllArgsConstructor
public class LiquidacionSocioDetalleDTO {

    private Integer idSocio;
    private String socioNombre;
    private BigDecimal montoGenerado;
    private BigDecimal montoLiquidado;
    private BigDecimal montoPendiente;
    private BigDecimal descuentoIgv;
    private BigDecimal descuentoDetraccion;
    private BigDecimal montoNeto;
    private List<LiquidacionItemDTO> items;
}
