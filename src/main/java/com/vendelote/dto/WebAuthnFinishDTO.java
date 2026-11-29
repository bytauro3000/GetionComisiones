package com.vendelote.dto;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;


@Data
public class WebAuthnFinishDTO {

    @NotNull(message = "La credencial es obligatoria")
    private JsonNode credential;

    @Size(max = 80, message = "El nombre del dispositivo es demasiado largo")
    private String nickname;
}
