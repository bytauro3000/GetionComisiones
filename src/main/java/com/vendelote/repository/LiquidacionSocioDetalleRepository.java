package com.vendelote.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.LiquidacionSocioDetalle;

public interface LiquidacionSocioDetalleRepository extends JpaRepository<LiquidacionSocioDetalle, Integer> {

    List<LiquidacionSocioDetalle> findByIdVendedorAndIdSocio(Integer idVendedor, Integer idSocio);

    void deleteByIdLiquidacionAndIdVendedor(Integer idLiquidacion, Integer idVendedor);

    void deleteByIdVendedor(Integer idVendedor);
}
