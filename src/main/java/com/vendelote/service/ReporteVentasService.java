package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.reporte.ReporteFilaDTO;
import com.vendelote.dto.reporte.ReporteProgramaDTO;
import com.vendelote.dto.reporte.ReporteResumenDTO;
import com.vendelote.dto.reporte.ReporteVentasDTO;
import com.vendelote.entity.Cliente;
import com.vendelote.entity.Comision;
import com.vendelote.entity.ComisionReparto;
import com.vendelote.entity.Lote;
import com.vendelote.entity.PagoComision;
import com.vendelote.entity.Usuario;
import com.vendelote.entity.Venta;
import com.vendelote.enums.EstadoPago;
import com.vendelote.enums.EstadoVenta;
import com.vendelote.enums.TipoPago;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ClienteRepository;
import com.vendelote.repository.ComisionRepartoRepository;
import com.vendelote.repository.ComisionRepository;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.PagoComisionRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.VentaRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Reporte de ventas agrupado por programa y ordenado por fecha de contrato
 * más reciente primero.
 * El filtro de socio se resuelve contra el token: un socio nunca puede
 * consultar las ventas de otro vendedor.
 */
@Service
@RequiredArgsConstructor
public class ReporteVentasService {

    private static final BigDecimal MITAD = new BigDecimal("0.50");
    private static final Pattern NUMERO = Pattern.compile("^(\\d+)(.*)$");

    private final VentaRepository ventaRepository;
    private final LoteRepository loteRepository;
    private final ClienteRepository clienteRepository;
    private final ComisionRepository comisionRepository;
    private final PagoComisionRepository pagoComisionRepository;
    private final ComisionRepartoRepository comisionRepartoRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public ReporteVentasDTO generar(LocalDate desde, LocalDate hasta,
                                    Integer idProyecto,
                                    Integer idVendedorAsociado,
                                    boolean incluirAnuladas) {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer idAsociadoSesion = TenantContext.esAsociado()
                ? TenantContext.idUsuarioActual() : null;

        LocalDate desdeFinal = desde;
        LocalDate hastaFinal = hasta;
        if (desdeFinal != null && hastaFinal != null && desdeFinal.isAfter(hastaFinal)) {
            throw new NegocioException("La fecha inicial no puede ser mayor que la fecha final");
        }

        // Un socio solo puede verse a sí mismo; el jefe puede filtrar por socio.
        Integer filtroAsociado = idAsociadoSesion != null
                ? idAsociadoSesion
                : idVendedorAsociado;
        Integer idSocioReporte = idAsociadoSesion != null ? idAsociadoSesion : filtroAsociado;

        Map<Integer, Comision> comisiones = comisionRepository
                .findByIdVendedorOrderByIdDesc(idV).stream()
                .collect(Collectors.toMap(Comision::getIdVenta, Function.identity(), (a, b) -> a));
        Map<Integer, List<ComisionReparto>> repartosPorComision = comisionRepartoRepository
                .findByIdVendedor(idV).stream()
                .collect(Collectors.groupingBy(ComisionReparto::getIdComision));

        List<Venta> ventas = ventaRepository
                .findByIdVendedorOrderByFechaVentaDesc(idV)
                .stream()
                .filter(v -> v.getFechaVenta() != null)
                .filter(v -> desdeFinal == null || !v.getFechaVenta().isBefore(desdeFinal))
                .filter(v -> hastaFinal == null || !v.getFechaVenta().isAfter(hastaFinal))
                .filter(v -> incluirAnuladas
                        || (v.getEstado() != EstadoVenta.ANULADA
                            && v.getEstado() != EstadoVenta.RECHAZADA))
                .filter(v -> filtroAsociado == null
                        || participantesDeVenta(v, comisiones.get(v.getId()), repartosPorComision)
                                .contains(filtroAsociado))
                .toList();

        if (ventas.isEmpty()) {
            return vacio(idV, filtroAsociado, desdeFinal, hastaFinal,
                    incluirAnuladas, idAsociadoSesion != null);
        }

        Set<Integer> idsLotes = ventas.stream()
                .flatMap(v -> v.getLotes().stream())
                .map(vl -> vl.getIdLote())
                .collect(Collectors.toSet());
        Set<Integer> idsClientes = ventas.stream()
                .flatMap(v -> v.getClientes().stream())
                .map(vc -> vc.getIdCliente())
                .collect(Collectors.toSet());

        Map<Integer, Lote> lotes = loteRepository.findAllById(idsLotes).stream()
                .collect(Collectors.toMap(Lote::getId, Function.identity(), (a, b) -> a));
        Map<Integer, Cliente> clientes = clienteRepository.findAllById(idsClientes).stream()
                .collect(Collectors.toMap(Cliente::getId, Function.identity(), (a, b) -> a));

        Set<Integer> idsUsuarios = new HashSet<>();
        idsUsuarios.add(idV);
        for (Venta venta : ventas) {
            idsUsuarios.addAll(participantesDeVenta(
                    venta, comisiones.get(venta.getId()), repartosPorComision));
        }
        Map<Integer, Usuario> usuarios = usuarioRepository.findAllById(idsUsuarios).stream()
                .collect(Collectors.toMap(Usuario::getId, Function.identity(), (a, b) -> a));

        Map<String, ProgramaAcumulado> programas = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<VentaConLotes> ventasReporte = new ArrayList<>();

        for (Venta venta : ventas) {
            List<Lote> lotesVenta = venta.getLotes().stream()
                    .map(vl -> lotes.get(vl.getIdLote()))
                    .filter(Objects::nonNull)
                    .filter(l -> idProyecto == null || idProyecto.equals(l.getIdProyecto()))
                    .sorted(Comparator
                            .comparing((Lote l) -> normalizar(l.getManzana()))
                            .thenComparing(l -> claveNumero(l.getNumero())))
                    .toList();

            if (lotesVenta.isEmpty()) {
                continue;
            }

            Comision comision = comisiones.get(venta.getId());
            List<Cliente> clientesVenta = venta.getClientes().stream()
                    .map(vc -> clientes.get(vc.getIdCliente()))
                    .filter(Objects::nonNull)
                    .toList();

            List<ComisionReparto> repartos = comision != null
                    ? repartosPorComision.getOrDefault(comision.getId(), List.of())
                    : List.of();
            List<Integer> participantes = participantesDeVenta(venta, comision, repartosPorComision);
            String vendedor = participantes.isEmpty()
                    ? nombreUsuario(usuarios.get(idV))
                    : participantes.stream()
                            .map(id -> nombreUsuario(usuarios.get(id)))
                            .filter(nombre -> nombre != null && !nombre.isBlank())
                            .collect(Collectors.joining(", "));
            if (vendedor.isBlank()) {
                vendedor = nombreUsuario(usuarios.get(idV));
            }
            String cliente = nombresClientes(clientesVenta);
            String documento = documentosClientes(clientesVenta);

            BigDecimal comisionTotal = valor(comision != null ? comision.getMontoTotal() : null);
            BigDecimal comisionPagada = valor(comision != null ? comision.getMontoPagado() : null);
            BigDecimal comisionPendiente = noNegativo(comisionTotal.subtract(comisionPagada));
            BigDecimal comisionAsociado = BigDecimal.ZERO;
            BigDecimal comisionAsociadoPagada = BigDecimal.ZERO;
            if (idSocioReporte != null && comision != null) {
                List<PagoComision> pagos = pagoComisionRepository
                        .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                                comision.getId(), idV);
                for (ComisionReparto r : repartos) {
                    if (!idSocioReporte.equals(r.getIdSocio())) {
                        continue;
                    }
                    for (PagoComision p : pagos) {
                        BigDecimal parte = shareSocio(r, comision, p);
                        comisionAsociado = comisionAsociado.add(parte);
                        if (p.getEstado() == EstadoPago.PAGADO) {
                            comisionAsociadoPagada = comisionAsociadoPagada.add(parte);
                        }
                    }
                }
                // Compatibilidad con ventas antiguas sin filas de reparto.
                if (repartos.isEmpty() && idSocioReporte.equals(venta.getIdVendedorAsociado())) {
                    comisionAsociado = comisionTotal.multiply(MITAD).setScale(2, RoundingMode.HALF_UP);
                    comisionAsociadoPagada = comisionPagada.multiply(MITAD)
                            .setScale(2, RoundingMode.HALF_UP);
                }
            }
            comisionAsociado = comisionAsociado.setScale(2, RoundingMode.HALF_UP);
            comisionAsociadoPagada = comisionAsociadoPagada.setScale(2, RoundingMode.HALF_UP);

            ventasReporte.add(new VentaConLotes(
                    venta, lotesVenta, comisionTotal, comisionPagada,
                    comisionPendiente, comisionAsociado, comisionAsociadoPagada));

            boolean primeraFilaVenta = true;
            for (Lote lote : lotesVenta) {
                String programa = lote.getProyecto() == null || lote.getProyecto().isBlank()
                        ? "Sin programa" : lote.getProyecto();
                ProgramaAcumulado grupo = programas.computeIfAbsent(
                        programa, ProgramaAcumulado::new);

                ReporteFilaDTO fila = ReporteFilaDTO.builder()
                        .idVenta(venta.getId())
                        .fechaVenta(venta.getFechaVenta())
                        .programa(programa)
                        .manzana(lote.getManzana())
                        .numero(lote.getNumero())
                        .areaM2(lote.getAreaM2())
                        .precioM2(lote.getPrecioM2())
                        .precio(lote.getPrecio())
                        .inicial(lote.getInicial())
                        .modalidad(venta.getModalidad().name())
                        .cliente(cliente)
                        .documento(documento)
                        .vendedor(vendedor)
                        .estado(venta.getEstado().name())
                        .porcentajeComision(comision != null
                                ? comision.getPorcentajeAplicado() : null)
                        .comisionTotal(primeraFilaVenta ? comisionTotal : null)
                        .comisionPagada(primeraFilaVenta ? comisionPagada : null)
                        .comisionPendiente(primeraFilaVenta ? comisionPendiente : null)
                        .comisionAsociado(primeraFilaVenta ? comisionAsociado : null)
                        .comisionAsociadoPagada(primeraFilaVenta
                                ? comisionAsociadoPagada : null)
                        .primeraFilaVenta(primeraFilaVenta)
                        .build();

                grupo.filas.add(fila);
                if (fila.getFechaVenta() != null
                        && (grupo.fechaMasReciente == null
                            || fila.getFechaVenta().isAfter(grupo.fechaMasReciente))) {
                    grupo.fechaMasReciente = fila.getFechaVenta();
                }
                grupo.lotes++;
                grupo.ventaIds.add(venta.getId());
                if (primeraFilaVenta) {
                    grupo.precioVenta = grupo.precioVenta.add(valor(venta.getPrecioVenta()));
                    grupo.inicial = grupo.inicial.add(valor(venta.getMontoInicial()));
                    grupo.comisionTotal = grupo.comisionTotal.add(comisionTotal);
                    grupo.comisionPagada = grupo.comisionPagada.add(comisionPagada);
                    grupo.comisionPendiente = grupo.comisionPendiente.add(comisionPendiente);
                    grupo.comisionAsociado = grupo.comisionAsociado.add(comisionAsociado);
                    grupo.comisionAsociadoPagada = grupo.comisionAsociadoPagada
                            .add(comisionAsociadoPagada);
                }
                primeraFilaVenta = false;
            }
        }

        if (ventasReporte.isEmpty()) {
            return vacio(idV, filtroAsociado, desdeFinal, hastaFinal,
                    incluirAnuladas, idAsociadoSesion != null);
        }

        List<ReporteProgramaDTO> programasDto = programas.values().stream()
                .sorted(Comparator
                        .comparing((ProgramaAcumulado p) -> p.fechaMasReciente,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(p -> normalizar(p.programa)))
                .map(ProgramaAcumulado::toDTO)
                .toList();

        ReporteResumenDTO resumen = resumen(ventasReporte);
        return ReporteVentasDTO.builder()
                .vendedor(nombreUsuario(usuarios.get(idV)))
                .socioFiltro(filtroAsociado != null
                        ? nombreUsuario(usuarios.get(filtroAsociado)) : null)
                .desde(desdeFinal)
                .hasta(hastaFinal)
                .generadoEn(LocalDateTime.now())
                .asociado(idAsociadoSesion != null)
                .incluirAnuladas(incluirAnuladas)
                .resumen(resumen)
                .programas(programasDto)
                .build();
    }

    private ReporteResumenDTO resumen(List<VentaConLotes> ventas) {
        BigDecimal precio = BigDecimal.ZERO;
        BigDecimal inicial = BigDecimal.ZERO;
        BigDecimal comision = BigDecimal.ZERO;
        BigDecimal pagada = BigDecimal.ZERO;
        BigDecimal pendiente = BigDecimal.ZERO;
        BigDecimal comisionAsociado = BigDecimal.ZERO;
        BigDecimal comisionAsociadoPagada = BigDecimal.ZERO;
        int lotes = 0;

        for (VentaConLotes v : ventas) {
            lotes += v.lotes.size();
            precio = precio.add(valor(v.venta.getPrecioVenta()));
            inicial = inicial.add(valor(v.venta.getMontoInicial()));
            comision = comision.add(v.comisionTotal);
            pagada = pagada.add(v.comisionPagada);
            pendiente = pendiente.add(v.comisionPendiente);
            comisionAsociado = comisionAsociado.add(v.comisionAsociado);
            comisionAsociadoPagada = comisionAsociadoPagada.add(v.comisionAsociadoPagada);
        }

        return ReporteResumenDTO.builder()
                .lotes(lotes)
                .ventas(ventas.size())
                .precioVenta(precio)
                .inicial(inicial)
                .comisionTotal(comision)
                .comisionPagada(pagada)
                .comisionPendiente(pendiente)
                .comisionAsociado(comisionAsociado)
                .comisionAsociadoPagada(comisionAsociadoPagada)
                .comisionAsociadoPendiente(noNegativo(comisionAsociado
                        .subtract(comisionAsociadoPagada)))
                .build();
    }

    private ReporteVentasDTO vacio(Integer idV, Integer filtroAsociado,
                                   LocalDate desde, LocalDate hasta,
                                   boolean incluirAnuladas, boolean asociado) {
        Map<Integer, Usuario> usuarios = usuarioRepository.findAllById(
                        java.util.stream.Stream.of(idV, filtroAsociado)
                                .filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Usuario::getId, Function.identity()));
        return ReporteVentasDTO.builder()
                .vendedor(nombreUsuario(usuarios.get(idV)))
                .socioFiltro(filtroAsociado != null
                        ? nombreUsuario(usuarios.get(filtroAsociado)) : null)
                .desde(desde)
                .hasta(hasta)
                .generadoEn(LocalDateTime.now())
                .asociado(asociado)
                .incluirAnuladas(incluirAnuladas)
                .resumen(ReporteResumenDTO.builder()
                        .lotes(0).ventas(0)
                        .precioVenta(BigDecimal.ZERO).inicial(BigDecimal.ZERO)
                        .comisionTotal(BigDecimal.ZERO).comisionPagada(BigDecimal.ZERO)
                        .comisionPendiente(BigDecimal.ZERO)
                        .comisionAsociado(BigDecimal.ZERO)
                        .comisionAsociadoPagada(BigDecimal.ZERO)
                        .comisionAsociadoPendiente(BigDecimal.ZERO)
                        .build())
                .programas(List.of())
                .build();
    }

    private List<Integer> participantesDeVenta(
            Venta venta, Comision comision,
            Map<Integer, List<ComisionReparto>> repartosPorComision) {
        List<Integer> ids = new ArrayList<>();
        if (comision != null) {
            for (ComisionReparto r : repartosPorComision.getOrDefault(
                    comision.getId(), List.of())) {
                if (r.getIdSocio() != null && !ids.contains(r.getIdSocio())) {
                    ids.add(r.getIdSocio());
                }
            }
        }
        if (ids.isEmpty() && venta.getIdVendedorAsociado() != null) {
            ids.add(venta.getIdVendedorAsociado());
        }
        return ids;
    }

    /** Parte del socio en un pago; según el modo (monto fijo o porcentaje). */
    private BigDecimal shareSocio(ComisionReparto r, Comision c, PagoComision p) {
        boolean esInicial = p.getTipo() == TipoPago.ANTICIPO || p.getTipo() == TipoPago.TOTAL;
        if (esInicial) {
            if (!r.isParticipaInicial()) {
                return BigDecimal.ZERO;
            }
            if (r.getMontoInicial() != null) {
                return r.getMontoInicial();
            }
            BigDecimal base = p.getTipo() == TipoPago.TOTAL ? c.getMontoTotal() : c.getMontoAnticipo();
            BigDecimal pct = r.getPorcentajeInicial() == null
                    ? BigDecimal.ZERO : r.getPorcentajeInicial();
            return pct.multiply(base == null ? BigDecimal.ZERO : base)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        if (!r.isParticipaCuotas()) {
            return BigDecimal.ZERO;
        }
        if (r.getMontoCuotaSocio() != null) {
            return r.getMontoCuotaSocio();
        }
        BigDecimal pct = r.getPorcentajeCuotas() == null
                ? BigDecimal.ZERO : r.getPorcentajeCuotas();
        return pct.multiply(p.getMonto() == null ? BigDecimal.ZERO : p.getMonto())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal valor(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static BigDecimal noNegativo(BigDecimal value) {
        return value.signum() < 0 ? BigDecimal.ZERO : value;
    }

    private static String normalizar(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    private static String claveNumero(String value) {
        String raw = value == null ? "" : value.trim().toUpperCase();
        Matcher m = NUMERO.matcher(raw);
        if (m.matches()) {
            return String.format("%09d%s", Integer.parseInt(m.group(1)), m.group(2));
        }
        return "999999999" + raw;
    }

    private static String nombreUsuario(Usuario usuario) {
        if (usuario == null) return "";
        return (usuario.getNombres()
                + (usuario.getApellidos() != null ? " " + usuario.getApellidos() : "")).trim();
    }

    private static String nombresClientes(List<Cliente> clientes) {
        return clientes.stream()
                .map(Cliente::getNombres)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
    }

    private static String documentosClientes(List<Cliente> clientes) {
        return clientes.stream()
                .map(Cliente::getNumDocumento)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
    }

    private static final class VentaConLotes {
        private final Venta venta;
        private final List<Lote> lotes;
        private final BigDecimal comisionTotal;
        private final BigDecimal comisionPagada;
        private final BigDecimal comisionPendiente;
        private final BigDecimal comisionAsociado;
        private final BigDecimal comisionAsociadoPagada;

        private VentaConLotes(Venta venta, List<Lote> lotes,
                              BigDecimal comisionTotal, BigDecimal comisionPagada,
                              BigDecimal comisionPendiente, BigDecimal comisionAsociado,
                              BigDecimal comisionAsociadoPagada) {
            this.venta = venta;
            this.lotes = lotes;
            this.comisionTotal = comisionTotal;
            this.comisionPagada = comisionPagada;
            this.comisionPendiente = comisionPendiente;
            this.comisionAsociado = comisionAsociado;
            this.comisionAsociadoPagada = comisionAsociadoPagada;
        }
    }

    private static final class ProgramaAcumulado {
        private final String programa;
        private final List<ReporteFilaDTO> filas = new ArrayList<>();
        private final Set<Integer> ventaIds = new HashSet<>();
        private LocalDate fechaMasReciente;
        private int lotes;
        private BigDecimal precioVenta = BigDecimal.ZERO;
        private BigDecimal inicial = BigDecimal.ZERO;
        private BigDecimal comisionTotal = BigDecimal.ZERO;
        private BigDecimal comisionPagada = BigDecimal.ZERO;
        private BigDecimal comisionPendiente = BigDecimal.ZERO;
        private BigDecimal comisionAsociado = BigDecimal.ZERO;
        private BigDecimal comisionAsociadoPagada = BigDecimal.ZERO;

        private ProgramaAcumulado(String programa) {
            this.programa = programa;
        }

        private ReporteProgramaDTO toDTO() {
            filas.sort(Comparator
                    .comparing(ReporteFilaDTO::getFechaVenta,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(ReporteFilaDTO::getIdVenta,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(f -> normalizar(f.getManzana()))
                    .thenComparing(f -> claveNumero(f.getNumero())));
            return ReporteProgramaDTO.builder()
                    .programa(programa)
                    .lotes(lotes)
                    .ventas(ventaIds.size())
                    .precioVenta(precioVenta)
                    .inicial(inicial)
                    .comisionTotal(comisionTotal)
                    .comisionPagada(comisionPagada)
                    .comisionPendiente(comisionPendiente)
                    .comisionAsociado(comisionAsociado)
                    .comisionAsociadoPagada(comisionAsociadoPagada)
                    .comisionAsociadoPendiente(noNegativo(
                            comisionAsociado.subtract(comisionAsociadoPagada)))
                    .filas(filas)
                    .build();
        }
    }
}
