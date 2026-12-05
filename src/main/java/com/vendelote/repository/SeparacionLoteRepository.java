package com.vendelote.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vendelote.entity.SeparacionLote;
import com.vendelote.enums.EstadoSeparacion;

public interface SeparacionLoteRepository extends JpaRepository<SeparacionLote, Integer> {

    List<SeparacionLote> findBySeparacion_EstadoAndIdLoteIn(
            EstadoSeparacion estado, List<Integer> idsLote);

    @Query("SELECT sl.idLote AS idLote, s.idVendedorAsociado AS idVendedorAsociado "
            + "FROM SeparacionLote sl JOIN sl.separacion s "
            + "WHERE s.idVendedor = :idVendedor "
            + "AND s.estado = :estado "
            + "AND s.idVendedorAsociado IS NOT NULL")
    List<LoteVendedorProjection> findVendedoresPorLote(
            @Param("idVendedor") Integer idVendedor,
            @Param("estado") EstadoSeparacion estado);
}
