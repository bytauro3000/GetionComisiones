package com.vendelote.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** QR de pago (Plin / Yape) de la empresa. */
@Data
public class EmpresaQrDTO {

    private Integer id;
    private String tipo;
    private String etiqueta;
    private String publicToken;
    private LocalDateTime fechaRegistro;
}
