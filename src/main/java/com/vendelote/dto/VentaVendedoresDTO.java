package com.vendelote.dto;

import java.math.BigDecimal;
import java.util.List;

import lombok.Data;

/** Configuración de vendedores de una venta (para editarla después de creada). */
@Data
public class VentaVendedoresDTO {

    private Integer idVenta;
    private String modalidad;
    private BigDecimal precioVenta;
    private BigDecimal montoInicial;
    private Integer idVendedorAsociado;
    private Boolean participaJefe;
    private List<ComisionRepartoSocioDTO> socios;
}
