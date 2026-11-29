package com.vendelote.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vendelote.entity.SeparacionLote;
import com.vendelote.enums.EstadoSeparacion;

public interface SeparacionLoteRepository extends JpaRepository<SeparacionLote, Integer> {

    List<SeparacionLote> findBySeparacion_EstadoAndIdLoteIn(
            EstadoSeparacion estado, List<Integer> idsLote);
}
