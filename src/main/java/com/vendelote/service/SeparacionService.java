package com.vendelote.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.SeparacionCrearDTO;
import com.vendelote.dto.SeparacionDTO;
import com.vendelote.dto.SeparacionEditarDTO;
import com.vendelote.dto.SeparacionLoteCrearDTO;
import com.vendelote.dto.SeparacionLoteDTO;
import com.vendelote.entity.Cliente;
import com.vendelote.entity.Empresa;
import com.vendelote.entity.Lote;
import com.vendelote.entity.SecuenciaSeparacion;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.SeparacionLote;
import com.vendelote.entity.Usuario;
import com.vendelote.enums.EstadoLote;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.enums.EstadoUsuario;
import com.vendelote.enums.EstadoVenta;
import com.vendelote.enums.RolUsuario;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ClienteRepository;
import com.vendelote.repository.EmpresaRepository;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.SecuenciaSeparacionRepository;
import com.vendelote.repository.SeparacionLoteRepository;
import com.vendelote.repository.SeparacionRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.VentaLoteRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Recibos de separación multi-lote con serie RS-000001.
 *
 * Reglas:
 * - Un recibo agrupa uno o varios lotes y tiene un monto único (editable).
 * - Vigencia máxima: un mes más 15 días de margen de oficina.
 * - Al registrar la venta, si incluye todos los lotes del recibo, se convierte
 *   en CONVERTIDA y su monto se aplica a la inicial del contrato.
 */
@Service
@RequiredArgsConstructor
public class SeparacionService {

    /** Un mes calendario más 15 días de margen para la oficina. */
    private static final int MAX_DIAS_VIGENCIA = 46;

    private final SeparacionRepository separacionRepository;
    private final SeparacionLoteRepository separacionLoteRepository;
    private final SecuenciaSeparacionRepository secuenciaRepository;
    private final LoteRepository loteRepository;
    private final EmpresaRepository empresaRepository;
    private final VentaLoteRepository ventaLoteRepository;
    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final ClienteService clienteService;
    private final NotificacionService notificacionService;

    @Transactional(readOnly = true)
    public List<SeparacionDTO> listar() {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer idAsociado = TenantContext.esAsociado()
                ? TenantContext.idUsuarioActual() : null;
        return separacionRepository
                .findByIdVendedorAndEstadoInOrderByFechaRegistroDesc(
                        idV, List.of(EstadoSeparacion.RESERVADA, EstadoSeparacion.VENCIDA))
                .stream()
                .filter(s -> idAsociado == null || idAsociado.equals(s.getIdVendedorAsociado()))
                .map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public SeparacionDTO obtener(Integer id) {
        return toDTO(buscar(id));
    }

    @Transactional(readOnly = true)
    public Separacion buscar(Integer id) {
        Integer idV = TenantContext.idVendedorRequerido();
        Separacion separacion = separacionRepository.findByIdAndIdVendedor(id, idV)
                .orElseThrow(() -> new NegocioException("Separación no encontrada"));
        if (TenantContext.esAsociado()
                && !TenantContext.idUsuarioActual().equals(separacion.getIdVendedorAsociado())) {
            throw new NegocioException("Separación no encontrada");
        }
        return separacion;
    }

    @Transactional(readOnly = true)
    public Separacion buscarPorToken(String token) {
        if (token == null || token.isBlank()) {
            throw new NegocioException("Enlace no válido");
        }
        return separacionRepository.findByPublicToken(token.trim())
                .orElseThrow(() -> new NegocioException("Enlace no válido o vencido"));
    }

    @Transactional
    public SeparacionDTO crear(SeparacionCrearDTO dto) {
        Integer idV = TenantContext.idVendedorRequerido();

        LocalDate fechaSeparacion = dto.getFechaSeparacion() != null
                ? dto.getFechaSeparacion() : LocalDate.now();
        boolean ajena = dto.isAjena();
        LocalDate fechaVence = ajena ? null : dto.getFechaVence();
        if (!ajena) {
            if (fechaVence == null) {
                throw new NegocioException("Indique la fecha de vencimiento");
            }
            if (fechaVence.isBefore(fechaSeparacion)) {
                throw new NegocioException("La fecha de vencimiento no puede ser anterior a la separación");
            }
            if (fechaVence.isAfter(fechaSeparacion.plusDays(MAX_DIAS_VIGENCIA))) {
                throw new NegocioException("La separación no puede superar un mes y 15 días de vigencia");
            }
        }

        List<SeparacionLoteCrearDTO> lineas = dto.getLotes();
        if (lineas == null || lineas.isEmpty()) {
            throw new NegocioException("Agregue al menos un lote");
        }

        List<Integer> idsLotes = lineas.stream().map(SeparacionLoteCrearDTO::getIdLote)
                .distinct().toList();
        if (idsLotes.size() != lineas.size()) {
            throw new NegocioException("Hay lotes repetidos en la separación");
        }

        // Valida disponibilidad de cada lote.
        List<Lote> lotes = new ArrayList<>();
        for (Integer idLote : idsLotes) {
            Lote lote = loteRepository.findByIdAndIdVendedor(idLote, idV)
                    .orElseThrow(() -> new NegocioException("Lote no encontrado"));
            if (lote.getEstado() == EstadoLote.VENDIDO) {
                throw new NegocioException("El lote Mz." + lote.getManzana()
                        + " Lt." + lote.getNumero() + " ya está vendido");
            }
            if (lote.getEstado() == EstadoLote.RESERVADO_JEFE) {
                throw new NegocioException("El lote Mz." + lote.getManzana()
                        + " Lt." + lote.getNumero() + " está reservado por la jefa (control interno)");
            }
            if (ventaLoteRepository.existsByVenta_IdVendedorAndIdLoteAndVenta_Estado(
                    idV, lote.getId(), EstadoVenta.ACTIVA)) {
                throw new NegocioException("El lote Mz." + lote.getManzana()
                        + " Lt." + lote.getNumero() + " tiene una venta activa");
            }
            if (!separacionLoteRepository.findBySeparacion_EstadoAndIdLoteIn(
                    EstadoSeparacion.RESERVADA, List.of(lote.getId())).isEmpty()) {
                throw new NegocioException("El lote Mz." + lote.getManzana()
                        + " Lt." + lote.getNumero() + " ya está en una separación vigente");
            }
            lotes.add(lote);
        }

        Separacion separacion = new Separacion();
        separacion.setIdVendedor(idV);
        separacion.setIdVendedorAsociado(
                ajena ? null : resolverVendedor(dto.getIdVendedorAsociado()));
        separacion.setNumero(siguienteNumero(idV));
        separacion.setFechaSeparacion(fechaSeparacion);
        separacion.setFechaVence(fechaVence);
        Cliente cliente = ajena ? null
                : resolverCliente(dto.getIdCliente(), idV, separacion.getIdVendedorAsociado());
        separacion.setIdCliente(cliente != null ? cliente.getId() : null);
        separacion.setClienteNombres(ajena ? null : cliente != null
                ? nombreCliente(cliente) : limpiar(dto.getClienteNombres()));
        separacion.setClienteDocumento(ajena ? null : cliente != null
                ? limpiar(cliente.getNumDocumento()) : limpiar(dto.getClienteDocumento()));
        separacion.setClienteTelefono(ajena ? null : cliente != null
                ? limpiar(cliente.getTelefono()) : limpiar(dto.getClienteTelefono()));
        separacion.setMonto(dto.getMonto() != null ? dto.getMonto() : BigDecimal.ZERO);
        separacion.setPlazoDias(ajena
                ? null : plazoDias(fechaSeparacion, fechaVence, dto.getPlazoDias()));
        separacion.setMoneda(moneda(dto.getMoneda()));
        separacion.setNota(limpiar(dto.getNota()));
        separacion.setAjena(ajena);
        separacion.setEstado(EstadoSeparacion.RESERVADA);
        separacion.setPublicToken(UUID.randomUUID().toString());

        for (SeparacionLoteCrearDTO linea : lineas) {
            Lote lote = lotes.stream().filter(l -> l.getId().equals(linea.getIdLote()))
                    .findFirst().orElseThrow();
            SeparacionLote sl = new SeparacionLote();
            sl.setSeparacion(separacion);
            sl.setIdLote(lote.getId());
            sl.setEmpresaNombre(nombreEmpresa(lote.getIdEmpresa(), idV));
            sl.setPrograma(lote.getProyecto());
            sl.setManzana(lote.getManzana());
            sl.setNumero(lote.getNumero());
            sl.setAreaM2(lote.getAreaM2());
            sl.setPrecioM2(lote.getPrecioM2());
            sl.setPrecio(lote.getPrecio());
            sl.setInicial(linea.getInicial() != null ? linea.getInicial() : lote.getInicial());
            sl.setNumCuotas(linea.getNumCuotas() != null ? linea.getNumCuotas() : lote.getNumCuotas());
            separacion.getLotes().add(sl);

            lote.setEstado(EstadoLote.RESERVADO);
            lote.setMotivoEstado(null);
            lote.setSeparacionAjena(ajena);
            if (ajena) {
                lote.setFechaVinceSeparacion(null);
                lote.setMontoSeparacion(null);
                lote.setClienteSeparacion(null);
                lote.setNotaSeparacion(null);
            } else {
                lote.setFechaVinceSeparacion(fechaVence);
                lote.setMontoSeparacion(separacion.getMonto());
                lote.setClienteSeparacion(separacion.getClienteNombres());
                lote.setNotaSeparacion(separacion.getNota());
            }
            loteRepository.save(lote);
        }

        Separacion guardada = separacionRepository.save(separacion);
        crearAvisoVencimiento(guardada);
        crearAvisoCreacion(guardada);
        return toDTO(guardada);
    }

    private void crearAvisoCreacion(Separacion s) {
        String detalle = s.getLotes().stream()
                .map(l -> "Mz." + l.getManzana() + " Lt." + l.getNumero())
                .collect(java.util.stream.Collectors.joining(", "));
        String programas = s.getLotes().stream()
                .map(SeparacionLote::getPrograma)
                .filter(p -> p != null && !p.isBlank())
                .distinct()
                .collect(java.util.stream.Collectors.joining(", "));
        String simbolo = "PEN".equalsIgnoreCase(s.getMoneda()) ? "S/" : "USD";
        String tipo = s.isAjena() ? "separación externa" : "separación";
        String mensaje = "Se registró la " + tipo + " " + s.getNumero()
                + (programas.isBlank() ? "" : " del programa " + programas)
                + " (" + detalle + ") por " + simbolo + " " + s.getMonto() + ".";
        notificacionService.crear(s.getIdVendedor(), "SEPARACION_CREADA",
                s.isAjena() ? "Separación externa registrada" : "Nueva separación",
                mensaje, s.getId(), "SEP_CREADO:" + s.getId());
    }

    /** Genera el aviso inmediato en la campana si la reserva vence pronto (hoy/3/1). */
    private void crearAvisoVencimiento(Separacion s) {
        if (s.isAjena() || s.getFechaVence() == null) {
            return;
        }
        long dias = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), s.getFechaVence());
        if (dias < 0 || dias > 3) {
            return;
        }
        String detalle = s.getLotes().stream()
                .map(l -> "Mz." + l.getManzana() + " Lt." + l.getNumero())
                .collect(java.util.stream.Collectors.joining(", "));
        String cuando = dias == 0 ? "hoy" : "en " + dias + " día(s)";
        String mensaje = "La separación " + s.getNumero() + " (" + detalle + ") vence "
                + cuando + " (" + s.getFechaVence() + ").";
        if (mensaje.length() > 300) {
            mensaje = mensaje.substring(0, 297) + "...";
        }
        String clave = "SEP:" + dias + ":" + s.getId() + ":" + s.getFechaVence();
        notificacionService.crear(s.getIdVendedor(), "SEPARACION_POR_VENCER",
                "Separación por vencer", mensaje, s.getId(), clave);
    }

    @Transactional
    public void anular(Integer id) {
        Separacion separacion = buscar(id);
        if (separacion.getEstado() != EstadoSeparacion.RESERVADA) {
            throw new NegocioException("La separación ya no está vigente");
        }
        liberarLotesDe(separacion);
        separacion.setEstado(EstadoSeparacion.ANULADA);
        separacionRepository.save(separacion);
        clienteService.archivarSiHuerfanoPorSeparacion(
                separacion.getIdCliente(), separacion.getIdVendedor(), separacion.getId());

        String detalle = separacion.getLotes().stream()
                .map(l -> "Mz." + l.getManzana() + " Lt." + l.getNumero())
                .collect(java.util.stream.Collectors.joining(", "));
        String programas = separacion.getLotes().stream()
                .map(SeparacionLote::getPrograma)
                .filter(p -> p != null && !p.isBlank())
                .distinct()
                .collect(java.util.stream.Collectors.joining(", "));
        notificacionService.crear(separacion.getIdVendedor(), "SEPARACION_ANULADA",
                "Separación anulada",
                "Se anuló la separación " + separacion.getNumero()
                        + (programas.isBlank() ? "" : " del programa " + programas)
                        + " (" + detalle + "). Los lotes volvieron a estar disponibles.",
                separacion.getId(), "SEP_ANULADA:" + separacion.getId());
    }

    /** Edita la cabecera y las condiciones de los lotes de una separación. */
    @Transactional
    public SeparacionDTO editar(Integer id, SeparacionEditarDTO dto) {
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede editar separaciones");
        }
        Separacion s = buscar(id);
        if (s.getEstado() != EstadoSeparacion.RESERVADA) {
            throw new NegocioException("Solo se editan separaciones vigentes");
        }

        LocalDate fechaSeparacion = dto.getFechaSeparacion() != null
                ? dto.getFechaSeparacion() : s.getFechaSeparacion();
        boolean ajena = dto.isAjena();
        LocalDate fechaVence = ajena ? null : dto.getFechaVence();
        if (!ajena) {
            if (fechaVence == null) {
                throw new NegocioException("Indique la fecha de vencimiento");
            }
            if (fechaVence.isBefore(fechaSeparacion)) {
                throw new NegocioException("La fecha de vencimiento no puede ser anterior a la separación");
            }
            if (fechaVence.isAfter(fechaSeparacion.plusDays(MAX_DIAS_VIGENCIA))) {
                throw new NegocioException("La separación no puede superar un mes y 15 días de vigencia");
            }
        }

        s.setFechaSeparacion(fechaSeparacion);
        s.setFechaVence(fechaVence);
        s.setAjena(ajena);
        s.setIdVendedorAsociado(
                ajena ? null : resolverVendedor(dto.getIdVendedorAsociado()));
        Cliente cliente = ajena ? null
                : resolverCliente(dto.getIdCliente(), s.getIdVendedor(), s.getIdVendedorAsociado());
        s.setIdCliente(cliente != null ? cliente.getId() : null);
        s.setClienteNombres(ajena ? null : cliente != null
                ? nombreCliente(cliente) : limpiar(dto.getClienteNombres()));
        s.setClienteDocumento(ajena ? null : cliente != null
                ? limpiar(cliente.getNumDocumento()) : limpiar(dto.getClienteDocumento()));
        s.setClienteTelefono(ajena ? null : cliente != null
                ? limpiar(cliente.getTelefono()) : limpiar(dto.getClienteTelefono()));
        s.setMonto(dto.getMonto() != null ? dto.getMonto() : BigDecimal.ZERO);
        s.setPlazoDias(ajena
                ? null : plazoDias(fechaSeparacion, fechaVence, dto.getPlazoDias()));
        s.setMoneda(moneda(dto.getMoneda()));
        s.setNota(limpiar(dto.getNota()));
        actualizarCondicionesLotes(s, dto.getLotes());
        sincronizarLotes(s);

        return toDTO(separacionRepository.save(s));
    }

    /** Actualiza solo inicial y letras de los lotes del propio recibo. */
    private void actualizarCondicionesLotes(
            Separacion separacion, List<SeparacionLoteCrearDTO> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            return;
        }
        for (SeparacionLoteCrearDTO item : lineas) {
            if (item.getIdLote() == null) {
                continue;
            }
            SeparacionLote linea = separacion.getLotes().stream()
                    .filter(l -> item.getIdLote().equals(l.getIdLote()))
                    .findFirst()
                    .orElseThrow(() -> new NegocioException(
                            "El lote indicado no pertenece a esta separación"));

            if (item.getInicial() != null) {
                if (linea.getPrecio() != null
                        && item.getInicial().compareTo(linea.getPrecio()) > 0) {
                    throw new NegocioException("La inicial del lote Mz."
                            + linea.getManzana() + " Lt." + linea.getNumero()
                            + " no puede superar su precio");
                }
                linea.setInicial(item.getInicial());
            }
            if (item.getNumCuotas() != null) {
                linea.setNumCuotas(item.getNumCuotas());
            }
        }
    }

    /** Refleja en el lote el estado y los datos de la separación vigente. */
    private void sincronizarLotes(Separacion separacion) {
        for (SeparacionLote linea : separacion.getLotes()) {
            Lote lote = loteRepository.findByIdAndIdVendedor(
                    linea.getIdLote(), separacion.getIdVendedor()).orElse(null);
            if (lote == null) {
                continue;
            }
            lote.setSeparacionAjena(separacion.isAjena());
            if (separacion.isAjena()) {
                lote.setFechaVinceSeparacion(null);
                lote.setMontoSeparacion(null);
                lote.setClienteSeparacion(null);
                lote.setNotaSeparacion(null);
            } else {
                lote.setFechaVinceSeparacion(separacion.getFechaVence());
                lote.setMontoSeparacion(separacion.getMonto());
                lote.setClienteSeparacion(separacion.getClienteNombres());
                lote.setNotaSeparacion(separacion.getNota());
            }
            loteRepository.save(lote);
        }
    }

    /** Libera un lote individual (página de Lotes). */
    @Transactional
    public void liberarLote(Integer idLote) {
        Integer idV = TenantContext.idVendedorRequerido();
        List<SeparacionLote> lineas = separacionLoteRepository
                .findBySeparacion_EstadoAndIdLoteIn(EstadoSeparacion.RESERVADA, List.of(idLote));
        if (lineas.isEmpty()) {
            return;
        }
        Separacion separacion = lineas.get(0).getSeparacion();
        if (separacion.getLotes().size() <= 1) {
            anular(separacion.getId());
            return;
        }
        // Varios lotes: se quita solo este lote del recibo.
        SeparacionLote linea = separacion.getLotes().stream()
                .filter(l -> l.getIdLote().equals(idLote)).findFirst().orElse(null);
        separacion.getLotes().removeIf(l -> l.getIdLote().equals(idLote));
        liberarLote(loteRepository.findByIdAndIdVendedor(idLote, idV).orElse(null));
        separacionRepository.save(separacion);

        String etiqueta = linea != null
                ? (linea.getPrograma() != null && !linea.getPrograma().isBlank()
                        ? linea.getPrograma() + " " : "")
                        + "Mz." + linea.getManzana() + " Lt." + linea.getNumero()
                : "lote " + idLote;
        notificacionService.crear(idV, "LOTE_LIBERADO", "Lote liberado",
                "Se liberó el lote " + etiqueta + " de la separación "
                        + separacion.getNumero() + ".",
                separacion.getId(), "LOTE_LIBERADO:" + separacion.getId() + ":" + idLote);
    }

    /**
     * Cierra la separación que contiene un lote (p. ej. al marcarlo VENDIDO
     * manualmente desde la tabla). No modifica el estado del lote.
     */
    @Transactional
    public void cerrarPorLote(Integer idLote) {
        List<SeparacionLote> lineas = separacionLoteRepository
                .findBySeparacion_EstadoAndIdLoteIn(EstadoSeparacion.RESERVADA, List.of(idLote));
        if (lineas.isEmpty()) {
            return;
        }
        Separacion separacion = lineas.get(0).getSeparacion();
        boolean quedaAnulada = separacion.getLotes().size() <= 1;
        if (quedaAnulada) {
            separacion.setEstado(EstadoSeparacion.ANULADA);
        } else {
            separacion.getLotes().removeIf(l -> l.getIdLote().equals(idLote));
        }
        separacionRepository.save(separacion);
        if (quedaAnulada) {
            clienteService.archivarSiHuerfanoPorSeparacion(
                    separacion.getIdCliente(), separacion.getIdVendedor(), separacion.getId());
        }
    }

    // ── Conversión a venta ────────────────────────────────────────────────────

    /**
     * Valida las separaciones que cubren los lotes de una venta (opción 1: la
     * venta debe incluir TODOS los lotes del recibo). Devuelve las separaciones.
     */
    @Transactional(readOnly = true)
    public List<Separacion> validarParaVenta(Integer idV, List<Integer> idsLotes) {
        if (idsLotes == null || idsLotes.isEmpty()) {
            return List.of();
        }
        List<SeparacionLote> lineas = separacionLoteRepository
                .findBySeparacion_EstadoAndIdLoteIn(EstadoSeparacion.RESERVADA, idsLotes);
        if (lineas.isEmpty()) {
            return List.of();
        }
        Set<Integer> idsSeparaciones = new HashSet<>();
        lineas.forEach(l -> idsSeparaciones.add(l.getSeparacion().getId()));
        List<Separacion> separaciones = separacionRepository.findAllById(idsSeparaciones);

        Set<Integer> enVenta = new HashSet<>(idsLotes);
        for (Separacion s : separaciones) {
            if (s.isAjena()) {
                throw new NegocioException("El lote está separado por otro vendedor ("
                        + s.getNumero() + "). No se puede vender.");
            }
            boolean todos = s.getLotes().stream().allMatch(sl -> enVenta.contains(sl.getIdLote()));
            if (!todos) {
                throw new NegocioException("La separación " + s.getNumero()
                        + " incluye más lotes. Para convertirla, la venta debe incluir todos "
                        + "sus lotes o libera los demás primero.");
            }
        }
        return separaciones;
    }

    /** Marca las separaciones como CONVERTIDAS y devuelve la suma de montos. */
    @Transactional
    public BigDecimal convertir(List<Separacion> separaciones, Integer idVenta) {
        BigDecimal total = BigDecimal.ZERO;
        if (separaciones == null) {
            return total;
        }
        for (Separacion s : separaciones) {
            if (s.getEstado() != EstadoSeparacion.RESERVADA) {
                continue;
            }
            s.setEstado(EstadoSeparacion.CONVERTIDA);
            s.setIdVenta(idVenta);
            separacionRepository.save(s);
            if (s.getMonto() != null) {
                total = total.add(s.getMonto());
            }
        }
        return total;
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private void liberarLotesDe(Separacion separacion) {
        Integer idV = separacion.getIdVendedor();
        for (SeparacionLote sl : separacion.getLotes()) {
            liberarLote(loteRepository.findByIdAndIdVendedor(sl.getIdLote(), idV).orElse(null));
        }
    }

    private void liberarLote(Lote lote) {
        if (lote == null) {
            return;
        }
        if (lote.getEstado() == EstadoLote.RESERVADO) {
            lote.setEstado(EstadoLote.DISPONIBLE);
            lote.setMotivoEstado(null);
            lote.setFechaVinceSeparacion(null);
            lote.setMontoSeparacion(null);
            lote.setSeparacionAjena(false);
            lote.setClienteSeparacion(null);
            lote.setNotaSeparacion(null);
            loteRepository.save(lote);
        }
    }

    private String nombreEmpresa(Integer idEmpresa, Integer idV) {
        if (idEmpresa == null) {
            return null;
        }
        return empresaRepository.findByIdAndIdVendedor(idEmpresa, idV)
                .map(e -> e.getNombreComercial() != null && !e.getNombreComercial().isBlank()
                        ? e.getNombreComercial() : e.getRazonSocial())
                .orElse(null);
    }

    /** RS-000001: incrementa la secuencia del vendedor con bloqueo de fila. */
    private String siguienteNumero(Integer idVendedor) {
        SecuenciaSeparacion secuencia = secuenciaRepository.bloquear(idVendedor).orElse(null);
        if (secuencia == null) {
            secuencia = new SecuenciaSeparacion();
            secuencia.setIdVendedor(idVendedor);
            secuencia.setUltimoNumero(maxNumeroExistente(idVendedor));
        }
        secuencia.setUltimoNumero(secuencia.getUltimoNumero() + 1);
        secuenciaRepository.save(secuencia);
        return String.format("RS-%06d", secuencia.getUltimoNumero());
    }

    private int maxNumeroExistente(Integer idVendedor) {
        return separacionRepository.findByIdVendedorOrderByFechaRegistroDesc(idVendedor).stream()
                .map(Separacion::getNumero)
                .filter(n -> n != null && n.startsWith("RS-"))
                .map(n -> n.substring(3))
                .map(s -> {
                    try {
                        return Integer.parseInt(s);
                    } catch (NumberFormatException e) {
                        return 0;
                    }
                })
                .max(Integer::compareTo)
                .orElse(0);
    }

    private Cliente resolverCliente(Integer idCliente, Integer idVendedor, Integer idVendedorAsociado) {
        if (idCliente == null) {
            return null;
        }
        Cliente cliente = clienteRepository.findByIdAndIdVendedor(idCliente, idVendedor)
                .orElseThrow(() -> new NegocioException("Cliente no encontrado"));
        if (TenantContext.esAsociado()
                && !TenantContext.idUsuarioActual().equals(cliente.getIdVendedorAsociado())) {
            throw new NegocioException("Cliente no encontrado");
        }
        Integer idJefe = TenantContext.idVendedorRequerido();
        if (idVendedorAsociado != null && !idVendedorAsociado.equals(idJefe)
                && !idVendedorAsociado.equals(cliente.getIdVendedorAsociado())) {
            throw new NegocioException("El cliente seleccionado no pertenece al vendedor asignado");
        }
        if (cliente.isArchivado()) {
            cliente.setArchivado(false);
            clienteRepository.save(cliente);
        }
        return cliente;
    }

    private String nombreCliente(Cliente cliente) {
        return java.util.stream.Stream.of(cliente.getNombres(), cliente.getApellidos())
                .filter(v -> v != null && !v.isBlank())
                .map(String::trim)
                .collect(java.util.stream.Collectors.joining(" "));
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private SeparacionDTO toDTO(Separacion s) {
        List<SeparacionLoteDTO> lotes = s.getLotes().stream().map(l -> new SeparacionLoteDTO(
                l.getIdLote(), l.getEmpresaNombre(), l.getPrograma(), l.getPrograma(),
                l.getManzana(), l.getNumero(), l.getAreaM2(), l.getPrecioM2(),
                l.getPrecio(), l.getInicial(), l.getNumCuotas())).toList();
        return new SeparacionDTO(
                s.getId(), s.getNumero(), s.getFechaSeparacion(), s.getFechaVence(),
                s.getIdCliente(), s.getClienteNombres(), s.getClienteDocumento(), s.getClienteTelefono(),
                s.getMonto(), s.getPlazoDias(), s.getMoneda(), s.getNota(), s.isAjena(),
                s.getIdVendedorAsociado(), nombreVendedor(s),
                s.getEstado() != null ? s.getEstado().name() : null,
                s.getIdVenta(), s.getPublicToken(), s.getFechaRegistro(), lotes);
    }

    /**
     * Resuelve el responsable de la separación:
     * - null = "Otro vendedor" (no identificado)
     * - id del jefe = "Yo (jefe)"
     * - id de un asociado = ese vendedor
     */
    private Integer resolverVendedor(Integer solicitado) {
        if (TenantContext.esAsociado()) {
            return TenantContext.idUsuarioActual();
        }
        if (solicitado == null) {
            return null;
        }
        Integer idJefe = TenantContext.idVendedorRequerido();
        if (solicitado.equals(idJefe)) {
            return idJefe;
        }
        Usuario asociado = usuarioRepository.findByIdAndIdVendedorJefe(solicitado, idJefe)
                .filter(u -> u.getRol() == RolUsuario.VENDEDOR_ASOCIADO)
                .orElseThrow(() -> new NegocioException("Vendedor no encontrado"));
        if (asociado.getEstado() != EstadoUsuario.activo) {
            throw new NegocioException("El vendedor asociado está inactivo");
        }
        return asociado.getId();
    }

    private String nombreVendedor(Separacion s) {
        if (s.isAjena()) {
            return "Vendedor externo";
        }
        Integer id = s.getIdVendedorAsociado();
        if (id == null) {
            return null;
        }
        if (id.equals(s.getIdVendedor())) {
            return "Yo (jefe)";
        }
        return usuarioRepository.findById(id).map(this::nombreUsuario).orElse(null);
    }

    private String nombreUsuario(Usuario u) {
        return (u.getNombres() + (u.getApellidos() != null ? " " + u.getApellidos() : "")).trim();
    }

    private Integer plazoDias(LocalDate desde, LocalDate hasta, Integer solicitado) {
        if (solicitado != null && solicitado > 0) {
            return solicitado;
        }
        if (desde != null && hasta != null) {
            long dias = java.time.temporal.ChronoUnit.DAYS.between(desde, hasta);
            return dias >= 0 ? (int) dias : null;
        }
        return null;
    }

    private String moneda(String valor) {
        if (valor == null || valor.isBlank()) {
            return "USD";
        }
        String m = valor.trim().toUpperCase(Locale.ROOT);
        if (!m.equals("USD") && !m.equals("PEN")) {
            throw new NegocioException("Moneda no válida: use USD o PEN");
        }
        return m;
    }
}
