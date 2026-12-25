package com.vendelote.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
 * Detalle de una liquidación a socio: cada pago de comisión cobrado que se
 * incluyó en esa liquidación, con su parte correspondiente al socio.
 */
@Entity
@Table(name = "liquidacion_socio_detalle",
        indexes = {
            @Index(name = "idx_liq_detalle_tenant", columnList = "id_vendedor,id_socio"),
            @Index(name = "idx_liq_detalle_liquidacion", columnList = "id_liquidacion,id_vendedor"),
            @Index(name = "idx_liq_detalle_pago", columnList = "id_pago,id_vendedor")
        })
@EntityListeners(TenantAwareListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LiquidacionSocioDetalle implements TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    @Column(name = "id_liquidacion", nullable = false)
    private Integer idLiquidacion;

    @Column(name = "id_socio", nullable = false)
    private Integer idSocio;

    @Column(name = "id_pago", nullable = false)
    private Integer idPago;

    @Column(name = "id_comision", nullable = false)
    private Integer idComision;

    @Column(name = "id_lote")
    private Integer idLote;

    @Column(name = "programa", length = 120)
    private String programa;

    @Column(name = "manzana", length = 10)
    private String manzana;

    @Column(name = "numero", length = 10)
    private String numero;

    @Column(name = "tipo_pago", length = 20)
    private String tipoPago;

    @Column(name = "numero_cuota")
    private Integer numeroCuota;

    @Column(name = "fecha_pago")
    private LocalDate fechaPago;

    @Column(name = "monto_bruto", nullable = false, precision = 14, scale = 2)
    private BigDecimal montoBruto = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;
}
