package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Data;

/** Pago de comisión cobrado y su parte correspondiente al socio. */
@Data
public class LiquidacionItemDTO {

    private Integer idPago;
    private Integer idComision;
    private Integer idLote;
    private String programa;
    private String manzana;
    private String numero;
    private String tipoPago;
    private Integer numeroCuota;
    private LocalDate fechaPago;
    private LocalDate fechaProgramada;
    private BigDecimal montoPago;
    private BigDecimal montoSocio;
    private BigDecimal montoLiquidado;
    private BigDecimal montoPendiente;
    private String estado;
}
