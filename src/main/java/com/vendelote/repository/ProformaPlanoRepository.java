package com.vendelote.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vendelote.entity.ProformaPlano;

public interface ProformaPlanoRepository extends JpaRepository<ProformaPlano, Integer> {

    @Modifying
    @Query("delete from ProformaPlano pp where pp.idProforma in "
            + "(select p.id from Proforma p where p.idVendedor = :idVendedor)")
    void deleteByIdVendedor(@Param("idVendedor") Integer idVendedor);
}
