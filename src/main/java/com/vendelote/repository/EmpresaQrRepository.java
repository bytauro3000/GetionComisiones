package com.vendelote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.EmpresaQr;

public interface EmpresaQrRepository extends JpaRepository<EmpresaQr, Integer> {

    List<EmpresaQr> findByIdVendedorAndIdEmpresaOrderByFechaRegistroDesc(
            Integer idVendedor, Integer idEmpresa);

    Optional<EmpresaQr> findByIdVendedorAndIdEmpresaAndTipo(
            Integer idVendedor, Integer idEmpresa, String tipo);

    Optional<EmpresaQr> findByPublicToken(String publicToken);
}
