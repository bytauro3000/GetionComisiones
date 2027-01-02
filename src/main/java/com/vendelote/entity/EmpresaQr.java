package com.vendelote.entity;

import java.time.LocalDateTime;
import java.util.UUID;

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
 * Código QR de pago (Plin / Yape) de una empresa. El token público permite
 * compartir la imagen por WhatsApp sin exponer el resto de datos del tenant.
 */
@Entity
@Table(name = "empresa_qr",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_empresa_qr_tipo",
                        columnNames = { "id_vendedor", "id_empresa", "tipo" }),
                @UniqueConstraint(name = "uk_empresa_qr_token",
                        columnNames = { "public_token" })
        },
        indexes = {
                @Index(name = "idx_empresa_qr_tenant", columnList = "id_vendedor"),
                @Index(name = "idx_empresa_qr_empresa", columnList = "id_empresa")
        })
@EntityListeners(TenantAwareListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmpresaQr implements TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_qr")
    private Integer id;

    @Column(name = "id_vendedor", nullable = false)
    private Integer idVendedor;

    @Column(name = "id_empresa", nullable = false)
    private Integer idEmpresa;

    /** PLIN | YAPE */
    @Column(name = "tipo", nullable = false, length = 20)
    private String tipo;

    /** URL de Cloudinary o nombre del archivo en disco local. */
    @JsonIgnore
    @Column(name = "ruta", nullable = false, length = 500)
    private String ruta;

    @JsonIgnore
    @Column(name = "public_token", nullable = false, length = 36)
    private String publicToken = UUID.randomUUID().toString();

    @CreationTimestamp
    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;
}
