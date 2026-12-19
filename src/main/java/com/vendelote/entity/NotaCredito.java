package com.vendelote.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.vendelote.enums.EstadoComprobante;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Nota de crédito (tipo 07) que modifica una factura aceptada.
 * La factura original no se borra; recién pasa a ANULADA cuando la NC es
 * aceptada por SUNAT.
 */
@Entity
@Table(name = "nota_credito",
        indexes = {
            @Index(name = "idx_nota_credito_tenant", columnList = "id_vendedor"),
            @Index(name = "idx_nota_credito_afectado", columnList = "id_vendedor,id_comprobante_afectado")
        })
@EntityListeners(TenantAwareListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotaCredito implements TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_nota_credito")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    @Column(name = "id_comprobante_afectado", nullable = false)
    private Integer idComprobanteAfectado;

    @Column(name = "id_api_sunat", length = 40)
    private String idApiSunat;

    @Column(name = "serie", length = 20)
    private String serie;

    @Column(name = "correlativo", length = 20)
    private String correlativo;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDate fechaEmision;

    @Column(name = "total", nullable = false, precision = 14, scale = 2)
    private BigDecimal total;

    /** Catálogo 09: 01 anulación, 06 devolución, etc. */
    @Column(name = "cod_motivo", nullable = false, length = 2)
    private String codMotivo;

    @Column(name = "des_motivo", nullable = false, length = 250)
    private String desMotivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoComprobante estado = EstadoComprobante.EN_PROCESO;

    @Column(name = "sunat_codigo", length = 50)
    private String sunatCodigo;

    @Column(name = "sunat_descripcion", length = 500)
    private String sunatDescripcion;

    @CreationTimestamp
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;
}
