package com.vendelote.dto;

/** Datos públicos mínimos del lote: sin precios ni financiamiento. */
public record LotePublicoDTO(
        String programa,
        String programaNombre,
        String manzana,
        String numero,
        String estado
) {
}
