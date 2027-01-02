package com.vendelote.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** Documento PDF adjunto a una empresa o proyecto (metadatos; el archivo va aparte). */
@Data
public class DocumentoAdjuntoDTO {

    private Integer id;
    private String tipo;
    private String etiqueta;
    private String nombreArchivo;
    private LocalDateTime fechaRegistro;
}
