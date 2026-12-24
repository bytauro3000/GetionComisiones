package com.vendelote.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SeparacionCrearDTO {

    /** Por defecto se usa la fecha de hoy si no se envía. */
    private LocalDate fechaSeparacion;

    /** Null en separaciones externas: la oficina libera el lote. */
    private LocalDate fechaVence;

    /** Cliente registrado (recomendado para separaciones propias). */
    private Integer idCliente;

    @Size(max = 150)
    private String clienteNombres;

    @Size(max = 15)
    private String clienteDocumento;

    @Size(max = 100)
    private String clienteTelefono;

    @NotNull(message = "El monto es obligatorio")
    @PositiveOrZero(message = "El monto no puede ser negativo")
    private BigDecimal monto;

    /** Plazo en días (si no se envía, se calcula de las fechas). */
    private Integer plazoDias;

    /** Moneda del monto: USD | PEN. Por defecto USD. */
    @Size(max = 3)
    private String moneda;

    @Size(max = 300)
    private String nota;

    private boolean ajena;

    /** Vendedor asociado (opcional). Null = vendedor jefe. */
    private Integer idVendedorAsociado;

    @NotEmpty(message = "Agregue al menos un lote")
    @Valid
    private List<SeparacionLoteCrearDTO> lotes;
}
