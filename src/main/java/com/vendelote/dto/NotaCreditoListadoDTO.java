package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class NotaCreditoListadoDTO {

    private Integer id;
    private Integer idComprobanteAfectado;
    private String idApiSunat;
    private String serie;
    private String correlativo;
    private LocalDate fechaEmision;
    private BigDecimal total;
    private String codMotivo;
    private String desMotivo;
    private String estado;
    private String sunatCodigo;
    private String sunatDescripcion;
    private LocalDateTime fechaRegistro;
}
