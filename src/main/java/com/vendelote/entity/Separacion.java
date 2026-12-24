package com.vendelote.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;

import com.vendelote.enums.EstadoSeparacion;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Recibo de separación: agrupa uno o varios lotes con un monto único, serie
 * (RS-000001), cliente y fechas. Al concretarse la venta queda CONVERTIDA.
 */
@Entity
@Table(name = "separacion",
        indexes = {
            @Index(name = "idx_separacion_tenant", columnList = "id_vendedor"),
            @Index(name = "idx_separacion_venta", columnList = "id_venta")
        })
@EntityListeners(TenantAwareListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Separacion implements TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_separacion")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    /** Vendedor asociado al que se atribuye (null = vendedor jefe). */
    @Column(name = "id_vendedor_asociado")
    private Integer idVendedorAsociado;

    @Column(name = "numero", nullable = false, length = 20)
    private String numero;

    @Column(name = "fecha_separacion", nullable = false)
    private LocalDate fechaSeparacion;

    /** Null en separaciones externas: la oficina libera el lote. */
    @Column(name = "fecha_vence")
    private LocalDate fechaVence;

    /** Cliente registrado (null en separaciones externas o antiguas). */
    @Column(name = "id_cliente")
    private Integer idCliente;

    @Column(name = "cliente_nombres", length = 150)
    private String clienteNombres;

    @Column(name = "cliente_documento", length = 15)
    private String clienteDocumento;

    @Column(name = "cliente_telefono", length = 100)
    private String clienteTelefono;

    @Column(name = "monto", nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    /** Plazo pactado en días (15, 30 o personalizado). */
    @Column(name = "plazo_dias")
    private Integer plazoDias;

    /** Moneda del monto de separación: USD | PEN. */
    @Column(name = "moneda", nullable = false, length = 3)
    private String moneda = "USD";

    @Column(name = "nota", length = 300)
    private String nota;

    @Column(name = "ajena", nullable = false)
    private boolean ajena = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoSeparacion estado = EstadoSeparacion.RESERVADA;

    @Column(name = "id_venta")
    private Integer idVenta;

    @Column(name = "public_token", length = 36)
    private String publicToken;

    @CreationTimestamp
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @OneToMany(mappedBy = "separacion", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<SeparacionLote> lotes = new ArrayList<>();
}
