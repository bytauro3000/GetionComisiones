package com.vendelote.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vendelote.entity.Separacion;
import com.vendelote.enums.EstadoSeparacion;

public interface SeparacionRepository extends JpaRepository<Separacion, Integer> {

    @Override
    @EntityGraph(attributePaths = "lotes")
    List<Separacion> findAll();

    Optional<Separacion> findByIdAndIdVendedor(Integer id, Integer idVendedor);

    Optional<Separacion> findByPublicToken(String publicToken);

    List<Separacion> findByIdVendedorOrderByFechaRegistroDesc(Integer idVendedor);

    List<Separacion> findByIdVendedorAndEstadoOrderByFechaRegistroDesc(
            Integer idVendedor, EstadoSeparacion estado);

    @EntityGraph(attributePaths = "lotes")
    List<Separacion> findByIdVendedorAndEstadoInOrderByFechaRegistroDesc(
            Integer idVendedor, Collection<EstadoSeparacion> estados);

    @EntityGraph(attributePaths = "lotes")
    List<Separacion> findByEstadoAndFechaVenceBefore(EstadoSeparacion estado, LocalDate fecha);

    @EntityGraph(attributePaths = "lotes")
    List<Separacion> findByEstadoAndAjenaFalseAndFechaVenceBefore(
            EstadoSeparacion estado, LocalDate fecha);

    List<Separacion> findByEstadoAndFechaVence(EstadoSeparacion estado, LocalDate fecha);

    List<Separacion> findByEstadoAndAjenaFalseAndFechaVence(
            EstadoSeparacion estado, LocalDate fecha);

    @Query("SELECT s FROM Separacion s WHERE s.idVendedor = :idVendedor "
            + "AND s.estado = :estado AND s.ajena = false AND s.fechaVence = :fecha")
    List<Separacion> findPropiasPorVencer(@Param("idVendedor") Integer idVendedor,
                                          @Param("estado") EstadoSeparacion estado,
                                          @Param("fecha") LocalDate fecha);

    boolean existsByIdVendedorAndIdClienteAndEstadoAndIdNot(
            Integer idVendedor, Integer idCliente, EstadoSeparacion estado, Integer id);
}
