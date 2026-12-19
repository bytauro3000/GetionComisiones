package com.vendelote.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/** Respuesta de api-sunat: {estado, mensaje, datos:{...}} (factura creada/consultada). */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class FacturaApiRespuestaDTO {

    private String estado;

    private String mensaje;

    private Datos datos;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Datos {
        private Integer id;

        @JsonProperty("tipo_documento")
        private String tipoDocumento;

        private String serie;

        private String correlativo;

        @JsonProperty("numero_completo")
        private String numeroCompleto;

        @JsonProperty("sunat_status")
        private String sunatStatus;

        @JsonProperty("sunat_code")
        private String sunatCode;

        @JsonProperty("sunat_description")
        private String sunatDescription;

        private Sunat sunat;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Sunat {
        private String estado;
        private String codigo;
        private String descripcion;
        /** api-sunat devuelve notas como array (o null), no como texto. */
        private Object notas;
        private String hashCpe;
    }

    public boolean esExito() {
        return "exito".equalsIgnoreCase(estado);
    }

    public String getEstadoSunat() {
        if (datos == null) return null;
        if (datos.getSunatStatus() != null && !datos.getSunatStatus().isBlank()) {
            return datos.getSunatStatus();
        }
        return datos.getSunat() != null ? datos.getSunat().getEstado() : null;
    }

    public String getCodigoSunat() {
        if (datos == null) return null;
        if (datos.getSunatCode() != null && !datos.getSunatCode().isBlank()) {
            return datos.getSunatCode();
        }
        return datos.getSunat() != null ? datos.getSunat().getCodigo() : null;
    }

    public String getDescripcionSunat() {
        if (datos == null) return null;
        if (datos.getSunatDescription() != null && !datos.getSunatDescription().isBlank()) {
            return datos.getSunatDescription();
        }
        return datos.getSunat() != null ? datos.getSunat().getDescripcion() : null;
    }
}
