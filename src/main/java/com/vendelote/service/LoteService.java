package com.vendelote.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.LoteDTO;
import com.vendelote.dto.LoteEstadoDTO;
import com.vendelote.dto.LoteSeparacionDTO;
import com.vendelote.dto.SeparacionCrearDTO;
import com.vendelote.dto.SeparacionLoteCrearDTO;
import com.vendelote.entity.Comision;
import com.vendelote.entity.ComisionReparto;
import com.vendelote.entity.Empresa;
import com.vendelote.entity.Lote;
import com.vendelote.entity.Proyecto;
import com.vendelote.entity.Usuario;
import com.vendelote.entity.Venta;
import com.vendelote.entity.VentaLote;
import com.vendelote.enums.EstadoLote;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.enums.EstadoVenta;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ComisionRepartoRepository;
import com.vendelote.repository.ComisionRepository;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.LoteVendedorProjection;
import com.vendelote.repository.SeparacionLoteRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.VentaLoteRepository;
import com.vendelote.repository.VentaRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/** Lotes del tenant (filtros por empresa/proyecto/estado resueltos en memoria). */
@Service
@RequiredArgsConstructor
public class LoteService {

    private static final int MAX_CUOTAS_DEFAULT = 160;
    private static final int MAX_CUOTAS_AMPLIADO = 170;
    private static final Pattern PRUDENCIA_IV =
            Pattern.compile("\\b(IV|4|4TA|CUARTA)\\b");

    private final LoteRepository loteRepository;
    private final VentaLoteRepository ventaLoteRepository;
    private final VentaRepository ventaRepository;
    private final ComisionRepository comisionRepository;
    private final ComisionRepartoRepository comisionRepartoRepository;
    private final EmpresaService empresaService;
    private final ProyectoService proyectoService;
    private final SeparacionService separacionService;
    private final SeparacionLoteRepository separacionLoteRepository;
    private final UsuarioRepository usuarioRepository;
    private final NotificacionService notificacionService;

    @Transactional(readOnly = true)
    public List<Lote> listar(Integer idEmpresa, Integer idProyecto, String estado) {
        Integer idV = TenantContext.idVendedorRequerido();
        List<Lote> todos = loteRepository.findByIdVendedorOrderByFechaRegistroDesc(idV);
        Set<Integer> conVenta = lotesConVentaActiva(idV);
        Map<Integer, List<Integer>> vendedoresPorLote = vendedoresPorLote(idV);
        Set<Integer> idsVendedores = new HashSet<>();
        vendedoresPorLote.values().forEach(idsVendedores::addAll);
        Map<Integer, String> nombres = nombresVendedores(idsVendedores);

        return todos.stream()
                .peek(l -> {
                    l.setVentaActiva(conVenta.contains(l.getId()));
                    List<Integer> ids = vendedoresPorLote.get(l.getId());
                    if (ids != null && !ids.isEmpty()) {
                        l.setIdVendedorAsociadoActual(ids.get(0));
                        String nombresLote = ids.stream()
                                .map(nombres::get)
                                .filter(Objects::nonNull)
                                .distinct()
                                .collect(Collectors.joining(", "));
                        l.setVendedorAsociadoNombre(nombresLote.isBlank() ? null : nombresLote);
                    }
                })
                .filter(l -> idEmpresa == null || l.getIdEmpresa().equals(idEmpresa))
                .filter(l -> idProyecto == null || idProyecto.equals(l.getIdProyecto()))
                .filter(l -> estado == null || estado.isBlank()
                        || l.getEstado().name().equalsIgnoreCase(estado.trim()))
                .toList();
    }

    @Transactional
    public Lote crear(LoteDTO dto) {
        Integer idV = TenantContext.idVendedorRequerido();

        Empresa empresa = empresaService.buscar(dto.getIdEmpresa());
        Proyecto proyecto = proyectoService.buscarDeEmpresa(dto.getIdProyecto(), empresa.getId());

        if (loteRepository.existsByIdVendedorAndIdEmpresaAndProyectoAndManzanaAndNumero(
                idV, empresa.getId(), proyecto.getNombre(), dto.getManzana().trim(),
                dto.getNumero().trim())) {
            throw new NegocioException("Ya existe ese lote en esa empresa");
        }

        Lote lote = new Lote();
        lote.setIdVendedor(idV);
        aplicar(lote, dto, empresa, proyecto);
        if (dto.getEstado() != null && !dto.getEstado().isBlank()) {
            lote.setEstado(estadoDesde(dto.getEstado()));
        }
        return loteRepository.save(lote);
    }

    @Transactional
    public Lote editar(Integer id, LoteDTO dto) {
        Lote lote = buscar(id);
        Empresa empresa = empresaService.buscar(dto.getIdEmpresa());
        Proyecto proyecto = proyectoService.buscarDeEmpresa(dto.getIdProyecto(), empresa.getId());

        if (loteRepository.existsByIdVendedorAndIdEmpresaAndProyectoAndManzanaAndNumeroAndIdNot(
                lote.getIdVendedor(), empresa.getId(), proyecto.getNombre(),
                dto.getManzana().trim(), dto.getNumero().trim(), lote.getId())) {
            throw new NegocioException("Ya existe ese lote en esa empresa");
        }

        // Un lote con venta propia activa solo se libera anulando la venta.
        if (dto.getEstado() != null && !dto.getEstado().isBlank()) {
            EstadoLote nuevo = estadoDesde(dto.getEstado());
            if (nuevo != EstadoLote.VENDIDO && tieneVentaActiva(lote)) {
                throw new NegocioException(
                        "El lote tiene una venta activa: anule la venta para devolverlo a DISPONIBLE");
            }
        }

        aplicar(lote, dto, empresa, proyecto);
        if (dto.getEstado() != null && !dto.getEstado().isBlank()) {
            EstadoLote nuevo = estadoDesde(dto.getEstado());
            lote.setEstado(nuevo);
            if (nuevo == EstadoLote.RESERVADO_JEFE) {
                separacionService.cerrarPorLote(lote.getId());
                lote.setFechaVinceSeparacion(null);
                lote.setMontoSeparacion(null);
                lote.setSeparacionAjena(false);
                lote.setClienteSeparacion(null);
                lote.setNotaSeparacion(null);
            }
        }
        return loteRepository.save(lote);
    }

    @Transactional
    public void eliminar(Integer id) {
        Lote lote = buscar(id);
        if (ventaLoteRepository.existsByVenta_IdVendedorAndIdLoteAndVenta_Estado(
                lote.getIdVendedor(), lote.getId(), com.vendelote.enums.EstadoVenta.ACTIVA)) {
            throw new NegocioException("No se puede eliminar: el lote tiene una venta activa");
        }
        loteRepository.delete(lote);
    }

    /**
     * Cambio rápido de estado desde la tabla (switch "vendido"), sin venta.
     * Sirve para enterarse de ventas hechas fuera del sistema (otro vendedor
     * / oficina) y sacar el lote del inventario disponible.
     *
     * Regla: si el lote tiene UNA VENTA PROPIA ACTIVA, su estado lo gobierna
     * la venta — no se puede devolver a DISPONIBLE/RESERVADO por acá (hay que
     * anular la venta, que ya devuelve los lotes a DISPONIBLE).
     */
    /**
     * Separar (reservar) un lote por un plazo. Las separaciones propias NO
     * bloquean la venta (el vendedor puede cerrar con su cliente dentro del
     * plazo); las ajenas SÍ bloquean la venta.
     */
    @Transactional
    public Lote separar(Integer id, LoteSeparacionDTO dto) {
        buscar(id); // valida tenant

        SeparacionCrearDTO crear = new SeparacionCrearDTO();
        crear.setFechaSeparacion(LocalDate.now());
        crear.setFechaVence(dto.getFechaVence());
        crear.setMonto(dto.getMonto() != null ? dto.getMonto() : BigDecimal.ZERO);
        crear.setClienteNombres(dto.getCliente());
        crear.setNota(dto.getNota());
        crear.setAjena(dto.isAjena());
        SeparacionLoteCrearDTO lote = new SeparacionLoteCrearDTO();
        lote.setIdLote(id);
        crear.setLotes(List.of(lote));

        separacionService.crear(crear);
        return buscar(id);
    }

    /** Libera la separación del lote: el lote vuelve a DISPONIBLE. */
    @Transactional
    public Lote liberarSeparacion(Integer id) {
        buscar(id); // valida tenant
        separacionService.liberarLote(id);
        return buscar(id);
    }

    /** Lotes separados (RESERVADO) del vendedor, con días restantes y aviso de vencimiento. */
    @Transactional(readOnly = true)
    public List<Lote> listarSeparaciones() {
        Integer idV = TenantContext.idVendedorRequerido();
        Set<Integer> conVenta = lotesConVentaActiva(idV);
        LocalDate hoy = LocalDate.now();

        return loteRepository.findByIdVendedorOrderByFechaRegistroDesc(idV).stream()
                .peek(l -> l.setVentaActiva(conVenta.contains(l.getId())))
                .filter(l -> l.getEstado() == EstadoLote.RESERVADO)
                .sorted(Comparator.comparing(Lote::getFechaVinceSeparacion,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Transactional
    public Lote cambiarEstado(Integer id, LoteEstadoDTO dto) {
        Lote lote = buscar(id);
        EstadoLote nuevo = estadoDesde(dto.getEstado());

        boolean ventaActiva = tieneVentaActiva(lote);
        if (ventaActiva && nuevo != EstadoLote.VENDIDO) {
            throw new NegocioException(
                    "El lote tiene una venta activa: anule la venta para devolverlo a DISPONIBLE");
        }

        if (nuevo == EstadoLote.RESERVADO) {
            // RESERVADO solo se alcanza por la acción "Separar" (con fecha y monto).
            if (lote.getFechaVinceSeparacion() == null) {
                throw new NegocioException(
                        "Para separar un lote use la acción Separar (indica el plazo y el monto)");
            }
        } else {
            // Al salir de RESERVADO se cierra la separación vigente (si existe).
            separacionService.cerrarPorLote(lote.getId());
            lote.setFechaVinceSeparacion(null);
            lote.setMontoSeparacion(null);
            lote.setSeparacionAjena(false);
            lote.setClienteSeparacion(null);
            lote.setNotaSeparacion(null);
        }

        lote.setEstado(nuevo);
        if (nuevo == EstadoLote.VENDIDO) {
            String motivo = dto.getMotivo() != null ? dto.getMotivo().trim() : null;
            lote.setMotivoEstado(motivo == null || motivo.isEmpty() ? null : motivo);
        } else {
            lote.setMotivoEstado(null); // el motivo aplica solo a VENDIDO
        }
        lote.setVentaActiva(ventaActiva);
        Lote guardado = loteRepository.save(lote);

        if (nuevo == EstadoLote.VENDIDO) {
            String mensaje = "Se marcó como vendido el lote " + lote.getProyecto()
                    + " Mz." + lote.getManzana() + " Lt." + lote.getNumero() + ".";
            if (lote.getMotivoEstado() != null) {
                mensaje += " Motivo: " + lote.getMotivoEstado();
            }
            notificacionService.crear(lote.getIdVendedor(), "LOTE_VENDIDO",
                    "Lote vendido", mensaje, lote.getId(), null);
        }

        return guardado;
    }

    @Transactional(readOnly = true)
    public Lote buscar(Integer id) {
        Lote lote = loteRepository.findByIdAndIdVendedor(id, TenantContext.idVendedorRequerido())
                .orElseThrow(() -> new NegocioException("Lote no encontrado"));
        lote.setVentaActiva(tieneVentaActiva(lote));
        return lote;
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    /** ¿El lote tiene una venta propia ACTIVA? (entonces solo la anulación lo libera). */
    private boolean tieneVentaActiva(Lote lote) {
        return ventaLoteRepository.existsByVenta_IdVendedorAndIdLoteAndVenta_Estado(
                lote.getIdVendedor(), lote.getId(), EstadoVenta.ACTIVA);
    }

    /** Ids de los lotes del vendedor con venta ACTIVA (evita una consulta por lote). */
    private Set<Integer> lotesConVentaActiva(Integer idVendedor) {
        return new HashSet<>(ventaLoteRepository.findDistinctIdLoteConVentaActiva(
                idVendedor, EstadoVenta.ACTIVA));
    }

    /**
     * Mapa idLote -> ids de vendedores asociados (separación vigente o venta
     * activa, incluyendo ambos asociados en el caso excepcional sin jefe).
     */
    private Map<Integer, List<Integer>> vendedoresPorLote(Integer idVendedor) {
        Map<Integer, List<Integer>> mapa = new HashMap<>();

        for (LoteVendedorProjection p : separacionLoteRepository
                .findVendedoresPorLote(idVendedor, EstadoSeparacion.RESERVADA)) {
            Integer idAsoc = p.getIdVendedorAsociado();
            if (idAsoc != null && !idAsoc.equals(idVendedor)) {
                mapa.computeIfAbsent(p.getIdLote(), k -> new ArrayList<>()).add(idAsoc);
            }
        }

        List<Venta> ventasActivas = ventaRepository
                .findByIdVendedorOrderByFechaVentaDesc(idVendedor).stream()
                .filter(v -> v.getEstado() == EstadoVenta.ACTIVA)
                .toList();
        if (!ventasActivas.isEmpty()) {
            Map<Integer, Comision> comisionPorVenta = comisionRepository
                    .findByIdVendedorOrderByIdDesc(idVendedor).stream()
                    .collect(Collectors.toMap(Comision::getIdVenta, c -> c, (a, b) -> a));
            Map<Integer, List<ComisionReparto>> repartosPorComision = comisionRepartoRepository
                    .findByIdVendedor(idVendedor).stream()
                    .collect(Collectors.groupingBy(ComisionReparto::getIdComision));

            for (Venta venta : ventasActivas) {
                List<Integer> ids = new ArrayList<>();
                Comision comision = comisionPorVenta.get(venta.getId());
                if (comision != null) {
                    for (ComisionReparto r : repartosPorComision.getOrDefault(
                            comision.getId(), List.of())) {
                        Integer idSocio = r.getIdSocio();
                        if (idSocio != null && !idSocio.equals(idVendedor) && !ids.contains(idSocio)) {
                            ids.add(idSocio);
                        }
                    }
                }
                if (ids.isEmpty() && venta.getIdVendedorAsociado() != null
                        && !venta.getIdVendedorAsociado().equals(idVendedor)) {
                    ids.add(venta.getIdVendedorAsociado());
                }
                if (ids.isEmpty()) {
                    continue;
                }
                for (VentaLote vl : venta.getLotes()) {
                    mapa.put(vl.getIdLote(), new ArrayList<>(ids));
                }
            }
        }

        return mapa;
    }

    private Map<Integer, String> nombresVendedores(Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return usuarioRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Usuario::getId,
                        u -> (u.getNombres()
                                + (u.getApellidos() != null ? " " + u.getApellidos() : "")).trim()));
    }

    private void aplicar(Lote lote, LoteDTO dto, Empresa empresa, Proyecto proyecto) {
        validarCuotas(proyecto, dto.getNumCuotas());
        lote.setIdVendedor(TenantContext.idVendedorRequerido());
        lote.setIdEmpresa(empresa.getId());
        lote.setIdProyecto(proyecto.getId());
        lote.setProyecto(proyecto.getNombre()); // copia sincronizada (facturación la usa)
        lote.setManzana(dto.getManzana().trim());
        lote.setNumero(dto.getNumero().trim());
        lote.setDescripcion(dto.getDescripcion() != null ? dto.getDescripcion().trim() : null);
        lote.setAreaM2(dto.getAreaM2());
        lote.setPrecioM2(dto.getPrecioM2());
        lote.setPrecio(dto.getPrecio());
        lote.setInicial(dto.getInicial());
        lote.setNumCuotas(dto.getNumCuotas());
        lote.setSaldo(calcularSaldo(dto.getPrecio(), dto.getInicial()));
    }

    private void validarCuotas(Proyecto proyecto, Integer numCuotas) {
        if (numCuotas == null) {
            return;
        }
        int maximo = permiteCuotasHasta170(proyecto.getNombre())
                ? MAX_CUOTAS_AMPLIADO
                : MAX_CUOTAS_DEFAULT;
        if (numCuotas > maximo) {
            throw new NegocioException(
                    "El máximo de cuotas para " + proyecto.getNombre() + " es " + maximo);
        }
    }

    private boolean permiteCuotasHasta170(String nombre) {
        if (nombre == null) {
            return false;
        }
        String normalizado = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
        return (normalizado.contains("PRUDENCIA")
                && PRUDENCIA_IV.matcher(normalizado).find())
                || normalizado.contains("VINA IMPERIAL")
                || normalizado.contains("VILLA FAMILIA");
    }

    /**
     * Saldo financiable = max(0, precio − inicial). Misma fórmula que la vista
     * "registrar contrato" del sistema InmobiliariaIvan (actualizarSaldo).
     */
    private BigDecimal calcularSaldo(BigDecimal precio, BigDecimal inicial) {
        BigDecimal base = inicial != null ? inicial : BigDecimal.ZERO;
        BigDecimal saldo = precio.subtract(base);
        return saldo.signum() < 0 ? BigDecimal.ZERO : saldo;
    }

    private EstadoLote estadoDesde(String valor) {
        try {
            return EstadoLote.valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            throw new NegocioException("Estado no válido: use DISPONIBLE, RESERVADO, RESERVADO_JEFE o VENDIDO");
        }
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
