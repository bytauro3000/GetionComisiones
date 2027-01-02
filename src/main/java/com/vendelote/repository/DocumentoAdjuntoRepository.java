package com.vendelote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.DocumentoAdjunto;

public interface DocumentoAdjuntoRepository extends JpaRepository<DocumentoAdjunto, Integer> {

    List<DocumentoAdjunto> findByIdVendedorAndEntidadAndIdEntidad(
            Integer idVendedor, String entidad, Integer idEntidad);

    Optional<DocumentoAdjunto> findByIdVendedorAndEntidadAndIdEntidadAndTipo(
            Integer idVendedor, String entidad, Integer idEntidad, String tipo);
}
