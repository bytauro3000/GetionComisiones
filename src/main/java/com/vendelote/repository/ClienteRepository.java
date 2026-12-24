package com.vendelote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vendelote.entity.Cliente;

public interface ClienteRepository extends JpaRepository<Cliente, Integer> {

    Optional<Cliente> findByIdAndIdVendedor(Integer id, Integer idVendedor);

    Optional<Cliente> findByIdVendedorAndNumDocumento(Integer idVendedor, String numDocumento);

    List<Cliente> findByIdVendedorOrderByNombresAsc(Integer idVendedor);

    boolean existsByIdVendedorAndNumDocumento(Integer idVendedor, String numDocumento);

    boolean existsByIdVendedorAndNumDocumentoAndIdNot(Integer idVendedor, String numDocumento, Integer id);

    Optional<Cliente> findByIdVendedorAndIdVendedorAsociadoAndNumDocumento(
            Integer idVendedor, Integer idVendedorAsociado, String numDocumento);

    @Query("SELECT c FROM Cliente c WHERE c.idVendedor = :idVendedor "
            + "AND c.numDocumento = :numDocumento "
            + "AND ((:idAsociado IS NULL AND c.idVendedorAsociado IS NULL) "
            + "OR c.idVendedorAsociado = :idAsociado)")
    Optional<Cliente> buscarPorDocumentoPropietario(
            @Param("idVendedor") Integer idVendedor,
            @Param("idAsociado") Integer idAsociado,
            @Param("numDocumento") String numDocumento);

    boolean existsByIdVendedorAndIdVendedorAsociadoAndNumDocumento(
            Integer idVendedor, Integer idVendedorAsociado, String numDocumento);

    boolean existsByIdVendedorAndIdVendedorAsociadoAndNumDocumentoAndIdNot(
            Integer idVendedor, Integer idVendedorAsociado, String numDocumento, Integer id);

    boolean existsByIdVendedorAsociado(Integer idVendedorAsociado);


    /** Borrado en cascada: elimina las filas del vendedor indicado. */
    void deleteByIdVendedor(Integer idVendedor);
}
