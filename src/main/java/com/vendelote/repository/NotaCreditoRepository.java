package com.vendelote.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.NotaCredito;
import com.vendelote.enums.EstadoComprobante;

public interface NotaCreditoRepository extends JpaRepository<NotaCredito, Integer> {

    List<NotaCredito> findByIdVendedorOrderByFechaRegistroDesc(Integer idVendedor);

    Optional<NotaCredito> findByIdAndIdVendedor(Integer id, Integer idVendedor);

    boolean existsByIdVendedorAndIdComprobanteAfectadoAndEstadoIn(
            Integer idVendedor, Integer idComprobanteAfectado, Collection<EstadoComprobante> estados);

    void deleteByIdVendedor(Integer idVendedor);
}
