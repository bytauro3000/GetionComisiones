package com.vendelote.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Entity
@Table(name = "webauthn_challenge")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WebAuthnChallenge {

    @Id
    @Column(name = "id_challenge", length = 36)
    private String id;

    @Column(nullable = false, length = 256)
    private String challenge;

    @Column(nullable = false, length = 30)
    private String tipo;

    @Column(name = "id_usuario")
    private Integer idUsuario;

    @Lob
    @Column(name = "request_json", nullable = false)
    private String requestJson;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean used;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
