package com.vendelote.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.vendelote.entity.WebAuthnChallenge;

@Repository
public interface WebAuthnChallengeRepository extends JpaRepository<WebAuthnChallenge, String> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update WebAuthnChallenge c
               set c.used = true
             where c.id = :id
               and c.used = false
               and c.expiresAt > :ahora
               and c.tipo = :tipo
            """)
    int consumir(@Param("id") String id,
                 @Param("tipo") String tipo,
                 @Param("ahora") LocalDateTime ahora);

    @Modifying
    @Query("delete from WebAuthnChallenge c where c.expiresAt < :limite or c.used = true")
    int limpiar(@Param("limite") LocalDateTime limite);
}
