package com.vendelote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.vendelote.entity.WebAuthnCredential;

@Repository
public interface WebAuthnCredentialRepository extends JpaRepository<WebAuthnCredential, Long> {

    Optional<WebAuthnCredential> findByCredentialIdHashAndRevokedFalse(String credentialIdHash);

    List<WebAuthnCredential> findByIdUsuarioAndRevokedFalseOrderByCreatedAtDesc(Integer idUsuario);

    @Query("select c from WebAuthnCredential c where c.idUsuario = :idUsuario and c.revoked = false")
    List<WebAuthnCredential> findActivasByUsuario(@Param("idUsuario") Integer idUsuario);

    Optional<WebAuthnCredential> findByIdAndIdUsuario(Long id, Integer idUsuario);

    long countByIdUsuarioAndRevokedFalse(Integer idUsuario);

    boolean existsByCredentialIdHash(String credentialIdHash);

    void deleteByIdUsuario(Integer idUsuario);
}
