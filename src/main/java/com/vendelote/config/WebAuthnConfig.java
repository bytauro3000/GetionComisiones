package com.vendelote.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.yubico.webauthn.CredentialRepository;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.data.AttestationConveyancePreference;
import com.yubico.webauthn.data.PublicKeyCredentialParameters;
import com.yubico.webauthn.data.RelyingPartyIdentity;


@Configuration
public class WebAuthnConfig {

    @Bean
    public RelyingParty relyingParty(
            CredentialRepository credentialRepository,
            @Value("${webauthn.rp-id:localhost}") String rpId,
            @Value("${webauthn.rp-name:Closure}") String rpName,
            @Value("${webauthn.origins:http://localhost:4200}") String origins) {

        Set<String> allowedOrigins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .collect(Collectors.toUnmodifiableSet());

        RelyingPartyIdentity identity = RelyingPartyIdentity.builder()
                .id(rpId.trim().toLowerCase())
                .name(rpName)
                .build();

        return RelyingParty.builder()
                .identity(identity)
                .credentialRepository(credentialRepository)
                .origins(allowedOrigins)
                .allowOriginPort(false)
                .allowOriginSubdomain(false)
                .allowUntrustedAttestation(true)
                .validateSignatureCounter(true)
                .attestationConveyancePreference(AttestationConveyancePreference.NONE)
                .preferredPubkeyParams(List.of(
                        PublicKeyCredentialParameters.ES256,
                        PublicKeyCredentialParameters.RS256))
                .build();
    }
}
