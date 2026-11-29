package com.vendelote.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Línea de un recibo de separación: snapshot del lote al momento de separar. */
@Entity
@Table(name = "separacion_lote",
        indexes = @Index(name = "idx_separacion_lote_lote", columnList = "id_lote"))
@Getter
@Setter
@NoArgsConstructor
public class SeparacionLote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_separacion_lote")
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "id_separacion", nullable = false)
    private Separacion separacion;

    @Column(name = "id_lote", nullable = false)
    private Integer idLote;

    @Column(name = "empresa_nombre", length = 150)
    private String empresaNombre;

    @Column(name = "programa", length = 120)
    private String programa;

    @Column(name = "manzana", length = 20)
    private String manzana;

    @Column(name = "numero", length = 20)
    private String numero;

    @Column(name = "area_m2", precision = 12, scale = 2)
    private BigDecimal areaM2;

    @Column(name = "precio_m2", precision = 14, scale = 2)
    private BigDecimal precioM2;

    @Column(name = "precio", nullable = false, precision = 14, scale = 2)
    private BigDecimal precio;

    @Column(name = "inicial", precision = 14, scale = 2)
    private BigDecimal inicial;

    @Column(name = "num_cuotas")
    private Integer numCuotas;
}
