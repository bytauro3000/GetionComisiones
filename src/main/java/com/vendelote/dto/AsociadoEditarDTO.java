package com.vendelote.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AsociadoEditarDTO {

    @NotBlank(message = "Los nombres son obligatorios")
    @Size(max = 80)
    private String nombres;

    @NotBlank(message = "Los apellidos son obligatorios")
    @Size(max = 100)
    private String apellidos;

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    @Size(max = 100)
    private String correo;

    @Size(max = 100)
    private String telefono;

    @Size(max = 8)
    private String dni;

    /** DNI | CE | RUC | OTRO. */
    @Size(max = 20)
    private String tipoDocumento;

    @Size(max = 15)
    private String numDocumento;
}
