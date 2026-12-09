package com.vendelote.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Imagen del plano (data URL base64) asociada a una proforma. Se guarda en
 * una tabla aparte para no cargar el LONGTEXT en los listados de proformas.
 */
@Entity
@Table(name = "proforma_plano")
@Getter
@Setter
@NoArgsConstructor
public class ProformaPlano {

    @Id
    @Column(name = "id_proforma")
    private Integer idProforma;

    @Column(name = "imagen", nullable = false, columnDefinition = "LONGTEXT")
    private String imagen;
}
