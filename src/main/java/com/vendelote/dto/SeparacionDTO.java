package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Recibo de separación con sus lotes. */
public record SeparacionDTO(
        Integer id,
        String numero,
        LocalDate fechaSeparacion,
        LocalDate fechaVence,
        Integer idCliente,
        String clienteNombres,
        String clienteDocumento,
        String clienteTelefono,
        BigDecimal monto,
        Integer plazoDias,
        String moneda,
        String nota,
        boolean ajena,
        Integer idVendedorAsociado,
        String vendedorNombre,
        String estado,
        Integer idVenta,
        String publicToken,
        LocalDateTime fechaRegistro,
        List<SeparacionLoteDTO> lotes
) {
}
