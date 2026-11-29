package com.vendelote.enums;

public enum EstadoSeparacion {
    /** Vigente: los lotes están reservados. */
    RESERVADA,
    /** Se concretó en una venta. */
    CONVERTIDA,
    /** Se liberó/anuló: los lotes volvieron a DISPONIBLE. */
    ANULADA
}
