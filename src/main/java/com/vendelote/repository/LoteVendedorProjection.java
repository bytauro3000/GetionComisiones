package com.vendelote.repository;

/** Proyección mínima para resolver el vendedor asociado de un lote. */
public interface LoteVendedorProjection {

    Integer getIdLote();

    Integer getIdVendedorAsociado();
}
