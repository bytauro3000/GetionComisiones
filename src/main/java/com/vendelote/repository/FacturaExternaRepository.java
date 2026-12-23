package com.vendelote.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.FacturaExterna;

public interface FacturaExternaRepository extends JpaRepository<FacturaExterna, Integer> {

    Optional<FacturaExterna> findByIdAndIdVendedor(Integer id, Integer idVendedor);
}
