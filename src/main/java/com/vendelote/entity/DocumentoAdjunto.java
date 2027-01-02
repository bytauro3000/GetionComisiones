package com.vendelote.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Documento PDF adjunto a una empresa o proyecto (copia literal, contrato,
 * plano de vías, vigencia de poderes, ficha RUC, etc.).
 */
@Entity
@Table(name = "documento_adjunto",
        uniqueConstraints = @UniqueConstraint(name = "uk_documento_entidad_tipo",
                columnNames = { "id_vendedor", "entidad", "id_entidad", "tipo" }),
        indexes = {
                @Index(name = "idx_documento_tenant", columnList = "id_vendedor"),
                @Index(name = "idx_documento_entidad", columnList = "entidad,id_entidad")
        })
@EntityListeners(TenantAwareListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DocumentoAdjunto implements TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_documento")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    /** EMPRESA | PROYECTO */
    @Column(name = "entidad", nullable = false, length = 20)
    private String entidad;

    @Column(name = "id_entidad", nullable = false)
    private Integer idEntidad;

    @Column(name = "tipo", nullable = false, length = 30)
    private String tipo;

    @Column(name = "nombre_archivo", nullable = false, length = 255)
    private String nombreArchivo;

    /** URL de Cloudinary o nombre del archivo en disco local. */
    @JsonIgnore
    @Column(name = "ruta", nullable = false, length = 500)
    private String ruta;

    @CreationTimestamp
    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;
}
