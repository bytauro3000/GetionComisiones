package com.vendelote.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Correlativo de recibos de separación por vendedor (RS-000001). */
@Entity
@Table(name = "secuencia_separacion", uniqueConstraints = @UniqueConstraint(
        name = "uk_secuencia_separacion", columnNames = { "id_vendedor" }))
@Getter
@Setter
@NoArgsConstructor
public class SecuenciaSeparacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_secuencia_separacion")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    @Column(name = "ultimo_numero", nullable = false)
    private Integer ultimoNumero;
}
