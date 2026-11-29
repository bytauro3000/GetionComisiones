package com.vendelote.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vendelote.entity.SecuenciaSeparacion;

import jakarta.persistence.LockModeType;

public interface SecuenciaSeparacionRepository extends JpaRepository<SecuenciaSeparacion, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SecuenciaSeparacion s WHERE s.idVendedor = :idVendedor")
    Optional<SecuenciaSeparacion> bloquear(@Param("idVendedor") Integer idVendedor);
}
