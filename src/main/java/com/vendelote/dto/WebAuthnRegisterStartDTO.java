package com.vendelote.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class WebAuthnRegisterStartDTO {

    @NotBlank(message = "Confirma tu contraseña para activar la huella")
    @Size(max = 200, message = "Contraseña inválida")
    private String contrasena;
}
