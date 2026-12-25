package com.vendelote.dto;

import java.util.List;

import lombok.Data;

/** Configuración de vendedores de una venta (para editarla después de creada). */
@Data
public class VentaVendedoresDTO {

    private Integer idVenta;
    private Integer idVendedorAsociado;
    private Boolean participaJefe;
    private List<ComisionRepartoSocioDTO> socios;
}
