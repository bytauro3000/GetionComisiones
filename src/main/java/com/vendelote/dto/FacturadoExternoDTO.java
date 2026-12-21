package com.vendelote.dto;

import lombok.Data;

/** Marca un pago como ya facturado fuera del sistema o lo desmarca. */
@Data
public class FacturadoExternoDTO {

    private boolean facturadoExterno;
}
