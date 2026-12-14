package com.vendelote.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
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

import com.vendelote.dto.reporte.ReporteSeparacionFilaDTO;
import com.vendelote.dto.reporte.ReporteSeparacionProgramaDTO;
import com.vendelote.dto.reporte.ReporteSeparacionResumenDTO;
import com.vendelote.dto.reporte.ReporteSeparacionesDTO;
import com.vendelote.entity.Lote;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.SeparacionLote;
import com.vendelote.entity.Usuario;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.SeparacionRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Reporte de separaciones agrupado por programa y ordenado por manzana/lote.
 * El socio solo consulta sus propios recibos; el jefe puede filtrar por socio.
 */
@Service
@RequiredArgsConstructor
public class ReporteSeparacionesService {

    private static final Pattern NUMERO = Pattern.compile("^(\\d+)(.*)$");

    private final SeparacionRepository separacionRepository;
    private final LoteRepository loteRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public ReporteSeparacionesDTO generar(LocalDate desde, LocalDate hasta,
                                           Integer idProyecto,
                                           Integer idVendedorAsociado,
                                           boolean incluirAnuladas) {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer idAsociadoSesion = TenantContext.esAsociado()
                ? TenantContext.idUsuarioActual() : null;

        LocalDate hoy = LocalDate.now();
        LocalDate desdeFinal = desde != null ? desde : hoy.withDayOfMonth(1);
        LocalDate hastaFinal = hasta != null ? hasta : hoy;
        if (desdeFinal.isAfter(hastaFinal)) {
            throw new NegocioException("La fecha inicial no puede ser mayor que la fecha final");
        }

        Integer filtroAsociado = idAsociadoSesion != null
                ? idAsociadoSesion
                : idVendedorAsociado;

        List<Separacion> separaciones = separacionRepository
                .findByIdVendedorOrderByFechaRegistroDesc(idV)
                .stream()
                .filter(s -> s.getFechaSeparacion() != null)
                .filter(s -> !s.getFechaSeparacion().isBefore(desdeFinal)
                        && !s.getFechaSeparacion().isAfter(hastaFinal))
                .filter(s -> incluirAnuladas
                        || s.getEstado() != EstadoSeparacion.ANULADA)
                .filter(s -> filtroAsociado == null
                        || filtroAsociado.equals(s.getIdVendedorAsociado()))
                .toList();

        if (separaciones.isEmpty()) {
            return vacio(idV, filtroAsociado, desdeFinal, hastaFinal,
                    incluirAnuladas, idAsociadoSesion != null);
        }

        Set<Integer> idsLotes = separaciones.stream()
                .flatMap(s -> s.getLotes().stream())
                .map(SeparacionLote::getIdLote)
                .collect(Collectors.toSet());
        Map<Integer, Lote> lotes = loteRepository.findAllById(idsLotes).stream()
                .collect(Collectors.toMap(Lote::getId, Function.identity(), (a, b) -> a));

        Set<Integer> idsUsuarios = new HashSet<>();
        idsUsuarios.add(idV);
        separaciones.stream().map(Separacion::getIdVendedorAsociado)
                .filter(Objects::nonNull).forEach(idsUsuarios::add);
        Map<Integer, Usuario> usuarios = usuarioRepository.findAllById(idsUsuarios).stream()
                .collect(Collectors.toMap(Usuario::getId, Function.identity(), (a, b) -> a));

        Map<String, ProgramaAcumulado> programas = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<SeparacionConLotes> separacionesReporte = new ArrayList<>();

        for (Separacion separacion : separaciones) {
            List<SeparacionLote> lotesSeparacion = separacion.getLotes().stream()
                    .filter(l -> {
                        if (idProyecto == null) return true;
                        Lote lote = lotes.get(l.getIdLote());
                        return lote != null && idProyecto.equals(lote.getIdProyecto());
                    })
                    .sorted(Comparator
                            .comparing((SeparacionLote l) -> normalizar(l.getManzana()))
                            .thenComparing(l -> claveNumero(l.getNumero())))
                    .toList();

            if (lotesSeparacion.isEmpty()) {
                continue;
            }

            String vendedor = separacion.isAjena()
                    ? "Vendedor externo"
                    : nombreUsuario(usuarios.get(
                            separacion.getIdVendedorAsociado() != null
                                    ? separacion.getIdVendedorAsociado() : idV));
            Integer dias = separacion.getFechaVence() == null ? null
                    : (int) ChronoUnit.DAYS.between(hoy, separacion.getFechaVence());
            boolean vigente = separacion.getEstado() == EstadoSeparacion.RESERVADA;
            boolean vencida = vigente && dias != null && dias < 0;
            boolean porVencer = vigente && dias != null && dias >= 0 && dias <= 3;

            separacionesReporte.add(new SeparacionConLotes(
                    separacion, lotesSeparacion, dias, vencida, porVencer));

            boolean primera = true;
            for (SeparacionLote lote : lotesSeparacion) {
                String programa = lote.getPrograma() == null || lote.getPrograma().isBlank()
                        ? "Sin programa" : lote.getPrograma();
                ProgramaAcumulado grupo = programas.computeIfAbsent(
                        programa, ProgramaAcumulado::new);

                ReporteSeparacionFilaDTO fila = ReporteSeparacionFilaDTO.builder()
                        .idSeparacion(separacion.getId())
                        .numero(separacion.getNumero())
                        .fechaSeparacion(separacion.getFechaSeparacion())
                        .fechaVence(separacion.getFechaVence())
                        .diasRestantes(dias)
                        .plazoDias(separacion.getPlazoDias())
                        .programa(programa)
                        .manzana(lote.getManzana())
                        .numeroLote(lote.getNumero())
                        .areaM2(lote.getAreaM2())
                        .precio(lote.getPrecio())
                        .inicial(lote.getInicial())
                        .numCuotas(lote.getNumCuotas())
                        .cliente(separacion.getClienteNombres())
                        .documento(separacion.getClienteDocumento())
                        .telefono(separacion.getClienteTelefono())
                        .monto(primera ? separacion.getMonto() : null)
                        .moneda(separacion.getMoneda())
                        .estado(separacion.getEstado().name())
                        .vendedor(vendedor)
                        .nota(separacion.getNota())
                        .idVenta(separacion.getIdVenta())
                        .primeraFilaSeparacion(primera)
                        .build();

                grupo.filas.add(fila);
                grupo.lotes++;
                grupo.separacionIds.add(separacion.getId());
                if (primera) {
                    BigDecimal monto = valor(separacion.getMonto());
                    if ("PEN".equalsIgnoreCase(separacion.getMoneda())) {
                        grupo.montoPen = grupo.montoPen.add(monto);
                    } else {
                        grupo.montoUsd = grupo.montoUsd.add(monto);
                    }
                    if (vencida) grupo.vencidas++;
                    if (porVencer) grupo.porVencer++;
                    if (separacion.isAjena()) grupo.externas++;
                }
                primera = false;
            }
        }

        if (separacionesReporte.isEmpty()) {
            return vacio(idV, filtroAsociado, desdeFinal, hastaFinal,
                    incluirAnuladas, idAsociadoSesion != null);
        }

        List<ReporteSeparacionProgramaDTO> programasDto = programas.values().stream()
                .map(ProgramaAcumulado::toDTO)
                .toList();

        return ReporteSeparacionesDTO.builder()
                .vendedor(nombreUsuario(usuarios.get(idV)))
                .socioFiltro(filtroAsociado != null
                        ? nombreUsuario(usuarios.get(filtroAsociado)) : null)
                .desde(desdeFinal)
                .hasta(hastaFinal)
                .generadoEn(LocalDateTime.now())
                .asociado(idAsociadoSesion != null)
                .incluirAnuladas(incluirAnuladas)
                .resumen(resumen(separacionesReporte))
                .programas(programasDto)
                .build();
    }

    private ReporteSeparacionResumenDTO resumen(List<SeparacionConLotes> separaciones) {
        int lotes = 0;
        int vencidas = 0;
        int porVencer = 0;
        int externas = 0;
        BigDecimal montoUsd = BigDecimal.ZERO;
        BigDecimal montoPen = BigDecimal.ZERO;

        for (SeparacionConLotes s : separaciones) {
            lotes += s.lotes.size();
            if (s.vencida) vencidas++;
            if (s.porVencer) porVencer++;
            if (s.separacion.isAjena()) externas++;
            BigDecimal monto = valor(s.separacion.getMonto());
            if ("PEN".equalsIgnoreCase(s.separacion.getMoneda())) {
                montoPen = montoPen.add(monto);
            } else {
                montoUsd = montoUsd.add(monto);
            }
        }

        return ReporteSeparacionResumenDTO.builder()
                .lotes(lotes)
                .separaciones(separaciones.size())
                .vencidas(vencidas)
                .porVencer(porVencer)
                .externas(externas)
                .montoUsd(montoUsd)
                .montoPen(montoPen)
                .build();
    }

    private ReporteSeparacionesDTO vacio(Integer idV, Integer filtroAsociado,
                                          LocalDate desde, LocalDate hasta,
                                          boolean incluirAnuladas, boolean asociado) {
        Map<Integer, Usuario> usuarios = usuarioRepository.findAllById(
                        java.util.stream.Stream.of(idV, filtroAsociado)
                                .filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Usuario::getId, Function.identity()));
        return ReporteSeparacionesDTO.builder()
                .vendedor(nombreUsuario(usuarios.get(idV)))
                .socioFiltro(filtroAsociado != null
                        ? nombreUsuario(usuarios.get(filtroAsociado)) : null)
                .desde(desde)
                .hasta(hasta)
                .generadoEn(LocalDateTime.now())
                .asociado(asociado)
                .incluirAnuladas(incluirAnuladas)
                .resumen(ReporteSeparacionResumenDTO.builder()
                        .lotes(0).separaciones(0).vencidas(0).porVencer(0).externas(0)
                        .montoUsd(BigDecimal.ZERO).montoPen(BigDecimal.ZERO)
                        .build())
                .programas(List.of())
                .build();
    }

    private static BigDecimal valor(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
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

    private static final class SeparacionConLotes {
        private final Separacion separacion;
        private final List<SeparacionLote> lotes;
        private final Integer dias;
        private final boolean vencida;
        private final boolean porVencer;

        private SeparacionConLotes(Separacion separacion, List<SeparacionLote> lotes,
                                   Integer dias, boolean vencida, boolean porVencer) {
            this.separacion = separacion;
            this.lotes = lotes;
            this.dias = dias;
            this.vencida = vencida;
            this.porVencer = porVencer;
        }
    }

    private static final class ProgramaAcumulado {
        private final String programa;
        private final List<ReporteSeparacionFilaDTO> filas = new ArrayList<>();
        private final Set<Integer> separacionIds = new HashSet<>();
        private int lotes;
        private int vencidas;
        private int porVencer;
        private int externas;
        private BigDecimal montoUsd = BigDecimal.ZERO;
        private BigDecimal montoPen = BigDecimal.ZERO;

        private ProgramaAcumulado(String programa) {
            this.programa = programa;
        }

        private ReporteSeparacionProgramaDTO toDTO() {
            filas.sort(Comparator
                    .comparing((ReporteSeparacionFilaDTO f) -> normalizar(f.getManzana()))
                    .thenComparing(f -> claveNumero(f.getNumeroLote()))
                    .thenComparing(ReporteSeparacionFilaDTO::getFechaSeparacion));
            return ReporteSeparacionProgramaDTO.builder()
                    .programa(programa)
                    .lotes(lotes)
                    .separaciones(separacionIds.size())
                    .vencidas(vencidas)
                    .porVencer(porVencer)
                    .externas(externas)
                    .montoUsd(montoUsd)
                    .montoPen(montoPen)
                    .filas(filas)
                    .build();
        }
    }
}
