package com.vendelote.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebAuthnCredentialDTO {

    private Long id;
    private String nickname;
    private LocalDateTime createdAt;
    private LocalDateTime lastUsedAt;
    private Boolean backupEligible;
    private Boolean backupState;
    private String transports;
}
