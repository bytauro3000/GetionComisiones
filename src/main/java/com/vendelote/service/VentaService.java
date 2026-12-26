package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.ComisionRepartoSocioDTO;
import com.vendelote.dto.ComisionResumenDTO;
import com.vendelote.dto.PagoComisionDTO;
import com.vendelote.dto.VentaCrearDTO;
import com.vendelote.dto.VentaDetalleDTO;
import com.vendelote.dto.VentaListadoDTO;
import com.vendelote.dto.VentaVendedoresDTO;
import com.vendelote.entity.Cliente;
import com.vendelote.entity.Comision;
import com.vendelote.entity.ComisionReparto;
import com.vendelote.entity.Empresa;
import com.vendelote.entity.Lote;
import com.vendelote.entity.ParametroComision;
import com.vendelote.entity.PagoComision;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.Usuario;
import com.vendelote.entity.Venta;
import com.vendelote.entity.VentaCliente;
import com.vendelote.entity.VentaLote;
import com.vendelote.enums.EstadoComision;
import com.vendelote.enums.EstadoLote;
import com.vendelote.enums.EstadoPago;
import com.vendelote.enums.EstadoVenta;
import com.vendelote.enums.ModalidadVenta;
import com.vendelote.enums.TipoPago;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ClienteRepository;
import com.vendelote.repository.ComisionRepartoRepository;
import com.vendelote.repository.ComisionRepository;
import com.vendelote.repository.ComprobantePagoRepository;
import com.vendelote.repository.EmpresaRepository;
import com.vendelote.repository.LiquidacionSocioDetalleRepository;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.PagoComisionRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.repository.VentaClienteRepository;
import com.vendelote.repository.VentaLoteRepository;
import com.vendelote.repository.VentaRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Ventas AGRUPADAS (uno o varios lotes + uno o varios clientes en la MISMA
 * venta) + generación automática de comisión y plan de pagos.
 *
 * Reglas acordadas (SaaS, todo en USD):
 * - precioVenta = TOTAL de la venta (suma de precios de lista de los lotes,
 *   editable por si hay descuento).
 * - CONTADO: comisión total de una vez (pago tipo TOTAL en la fecha de venta);
 *   puede ser inferior al 3% → porcentaje_comision_contado o comisionManual.
 * - FINANCIADO: comisión = 3% × precio; anticipo = anticipoPorcentaje (30%)
 *   × INICIAL que pagó el cliente (o monto fijo si está configurado); saldo
 *   en cuotas de $50 desde fechaVenta + meses_espera (8). La última cuota
 *   absorbe el residuo.
 * - Si la empresa paga el anticipo días después, solo cambia la fechaPago
 *   real: la programación y el conteo de 8 meses no se mueven.
 */
@Service
@RequiredArgsConstructor
public class VentaService {

    private final VentaRepository ventaRepository;
    private final VentaLoteRepository ventaLoteRepository;
    private final VentaClienteRepository ventaClienteRepository;
    private final ComisionRepository comisionRepository;
    private final PagoComisionRepository pagoRepository;
    private final LiquidacionSocioDetalleRepository liquidacionSocioDetalleRepository;
    private final ComisionRepartoRepository comisionRepartoRepository;
    private final ComprobantePagoRepository comprobantePagoRepository;
    private final LoteRepository loteRepository;
    private final ClienteRepository clienteRepository;
    private final EmpresaRepository empresaRepository;
    private final ParametroComisionService parametroService;
    private final LoteService loteService;
    private final ClienteService clienteService;
    private final ComisionRepartoService repartoService;
    private final AsociadoService asociadoService;
    private final SeparacionService separacionService;
    private final NotificacionService notificacionService;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public List<VentaListadoDTO> listar() {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer idAsociadoActual = TenantContext.esAsociado()
                ? TenantContext.idUsuarioActual() : null;

        List<Comision> comisiones = comisionRepository.findByIdVendedorOrderByIdDesc(idV);
        Map<Integer, Comision> comisionesPorVenta = comisiones.stream()
                .collect(Collectors.toMap(Comision::getIdVenta, c -> c, (a, b) -> a));
        Map<Integer, List<ComisionReparto>> repartosPorComision = comisionRepartoRepository
                .findByIdVendedor(idV).stream()
                .collect(Collectors.groupingBy(ComisionReparto::getIdComision));

        List<Venta> todas = ventaRepository.findByIdVendedorOrderByFechaVentaDesc(idV);
        Map<Integer, List<Integer>> participantesPorVenta = new HashMap<>();
        for (Venta v : todas) {
            List<Integer> ids = new ArrayList<>();
            Comision c = comisionesPorVenta.get(v.getId());
            if (c != null) {
                for (ComisionReparto r : repartosPorComision.getOrDefault(c.getId(), List.of())) {
                    if (r.getIdSocio() != null && !ids.contains(r.getIdSocio())) {
                        ids.add(r.getIdSocio());
                    }
                }
            }
            if (ids.isEmpty() && v.getIdVendedorAsociado() != null) {
                ids.add(v.getIdVendedorAsociado());
            }
            participantesPorVenta.put(v.getId(), ids);
        }

        List<Venta> ventas = todas.stream()
                .filter(v -> idAsociadoActual == null
                        || participantesPorVenta.get(v.getId()).contains(idAsociadoActual))
                .toList();
        if (ventas.isEmpty()) {
            return List.of();
        }

        List<Integer> idsLotes = ventas.stream().flatMap(v -> v.getLotes().stream())
                .map(VentaLote::getIdLote).distinct().toList();
        List<Integer> idsClientes = ventas.stream().flatMap(v -> v.getClientes().stream())
                .map(VentaCliente::getIdCliente).distinct().toList();
        Set<Integer> idsVendedores = new HashSet<>();
        for (Venta v : ventas) {
            idsVendedores.addAll(participantesPorVenta.get(v.getId()));
        }

        Map<Integer, Lote> lotes = porId(loteRepository.findAllById(idsLotes), Lote::getId);
        Map<Integer, Cliente> clientes = porId(clienteRepository.findAllById(idsClientes), Cliente::getId);
        Map<Integer, Empresa> empresas = porId(empresaRepository.findAllById(ids(ventas, Venta::getIdEmpresa)), Empresa::getId);
        Map<Integer, Comision> comisionesPorVentaFiltradas = comisionesPorVenta;
        Map<Integer, String> nombresAsociados = usuarioRepository.findAllById(idsVendedores)
                .stream().collect(Collectors.toMap(Usuario::getId,
                        u -> (u.getNombres() + " " + (u.getApellidos() == null ? "" : u.getApellidos())).trim()));

        return ventas.stream().map(v -> {
            List<Lote> lotesVenta = v.getLotes().stream()
                    .map(vl -> lotes.get(vl.getIdLote()))
                    .filter(Objects::nonNull).toList();
            List<Cliente> clientesVenta = v.getClientes().stream()
                    .map(vc -> clientes.get(vc.getIdCliente()))
                    .filter(Objects::nonNull).toList();
            Empresa empresa = empresas.get(v.getIdEmpresa());
            Comision comision = comisionesPorVentaFiltradas.get(v.getId());
            List<Integer> idsParticipantes = participantesPorVenta.get(v.getId());
            String vendedorAsociado = idsParticipantes.stream()
                    .map(nombresAsociados::get)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", "));
            String programas = lotesVenta.stream()
                    .map(Lote::getProyecto)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.joining(", "));
            return new VentaListadoDTO(
                    v.getId(), v.getFechaVenta(), v.getModalidad().name(), v.getEstado().name(),
                    v.getPrecioVenta(), v.getMontoInicial(),
                    etiquetaLotes(lotesVenta), programas, nombresClientes(clientesVenta),
                    v.getIdEmpresa(), empresa != null ? empresa.getRazonSocial() : "",
                    v.getIdVendedorAsociado(), idsParticipantes,
                    vendedorAsociado.isBlank() ? null : vendedorAsociado,
                    v.isParticipaJefe(),
                    comision != null ? comision.getMontoTotal() : null,
                    comision != null ? comision.getMontoPagado() : null,
                    comision != null ? comision.getEstado().name() : null,
                    v.getFechaRegistro());
        }).toList();
    }

    @Transactional(readOnly = true)
    public VentaDetalleDTO obtener(Integer id) {
        return detalle(id);
    }

    /** Vendedores actuales de una venta (para el modal de edición). */
    @Transactional(readOnly = true)
    public VentaVendedoresDTO obtenerVendedores(Integer id) {
        Venta venta = buscar(id);
        Comision comision = comisionRepository
                .findByIdVentaAndIdVendedor(id, venta.getIdVendedor()).orElse(null);
        List<ComisionRepartoSocioDTO> socios = comision == null
                ? List.of()
                : comisionRepartoRepository
                        .findByIdComisionAndIdVendedor(comision.getId(), venta.getIdVendedor())
                        .stream().map(this::aRepartoSocioDTO).toList();
        VentaVendedoresDTO dto = new VentaVendedoresDTO();
        dto.setIdVenta(venta.getId());
        dto.setModalidad(venta.getModalidad().name());
        dto.setPrecioVenta(venta.getPrecioVenta());
        dto.setMontoInicial(venta.getMontoInicial());
        dto.setIdVendedorAsociado(venta.getIdVendedorAsociado());
        dto.setParticipaJefe(venta.isParticipaJefe());
        dto.setSocios(socios);
        return dto;
    }

    /**
     * Cambia los vendedores/reparto de una venta activa sin tocar lotes,
     * clientes, pagos programados ni el monto de la comisión.
     */
    @Transactional
    public VentaVendedoresDTO actualizarVendedores(Integer id, VentaVendedoresDTO dto) {
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede editar los vendedores de una venta");
        }
        Venta venta = buscar(id);
        if (venta.getEstado() != EstadoVenta.ACTIVA) {
            throw new NegocioException("Solo se pueden editar ventas activas");
        }

        BigDecimal nuevoPrecio = dto.getPrecioVenta() != null
                ? dto.getPrecioVenta().setScale(2, RoundingMode.HALF_UP)
                : venta.getPrecioVenta();
        if (nuevoPrecio == null || nuevoPrecio.signum() <= 0) {
            throw new NegocioException("El costo total debe ser mayor a 0");
        }
        BigDecimal nuevaInicial;
        if (venta.getModalidad() == ModalidadVenta.CONTADO) {
            nuevaInicial = nuevoPrecio;
        } else {
            nuevaInicial = dto.getMontoInicial() != null
                    ? dto.getMontoInicial().setScale(2, RoundingMode.HALF_UP)
                    : venta.getMontoInicial();
            if (nuevaInicial == null || nuevaInicial.signum() <= 0) {
                throw new NegocioException("La inicial debe ser mayor a 0");
            }
            if (nuevaInicial.compareTo(nuevoPrecio) >= 0) {
                throw new NegocioException("La inicial debe ser menor al costo total");
            }
        }

        boolean participaJefe = dto.getParticipaJefe() == null || dto.getParticipaJefe();
        Integer idAsociado = participaJefe
                ? asociadoService.resolverAsociado(dto.getIdVendedorAsociado()) : null;
        List<ComisionRepartoSocioDTO> repartosFinal = normalizarRepartos(dto.getSocios());
        if (!participaJefe) {
            validarRepartoJefeExcluido(repartosFinal);
            idAsociado = repartosFinal.get(0).getIdSocio();
        } else if (repartosFinal.isEmpty() && idAsociado != null) {
            ComisionRepartoSocioDTO auto = new ComisionRepartoSocioDTO();
            auto.setIdSocio(idAsociado);
            auto.setParticipaInicial(true);
            auto.setPorcentajeInicial(new BigDecimal("0.50"));
            auto.setParticipaCuotas(true);
            auto.setPorcentajeCuotas(new BigDecimal("0.50"));
            repartosFinal = List.of(auto);
        } else if (idAsociado == null && !repartosFinal.isEmpty()) {
            idAsociado = repartosFinal.get(0).getIdSocio();
        }

        Comision comision = comisionRepository
                .findByIdVentaAndIdVendedor(id, venta.getIdVendedor()).orElse(null);
        ParametroComision parametro = null;
        if (comision != null) {
            if (comision.getEstado() == EstadoComision.ANULADA) {
                throw new NegocioException("La venta está anulada");
            }
            List<PagoComision> pagosExistentes = pagoRepository
                    .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                            comision.getId(), venta.getIdVendedor());
            boolean tienePagosCobrados = pagosExistentes.stream()
                    .anyMatch(p -> p.getEstado() == EstadoPago.PAGADO
                            || p.getIdFacturaExterna() != null);
            if (tienePagosCobrados) {
                throw new NegocioException(
                        "No se pueden cambiar importes ni vendedores: la comisión ya tiene pagos cobrados o facturados");
            }
            parametro = parametroService.resolver(venta.getIdEmpresa());
        }

        venta.setPrecioVenta(nuevoPrecio);
        venta.setMontoInicial(nuevaInicial);
        venta.setIdVendedorAsociado(idAsociado);
        venta.setParticipaJefe(participaJefe);
        ventaRepository.save(venta);

        if (comision != null) {
            recalcularComisionSinPagos(venta, comision, parametro);
            comision.setIdVendedorAsociado(idAsociado);
            comision.setParticipaJefe(participaJefe);
            comisionRepository.save(comision);

            BigDecimal inicialTotal = venta.getModalidad() == ModalidadVenta.CONTADO
                    ? comision.getMontoTotal() : comision.getMontoAnticipo();
            BigDecimal cuotaBase = comision.getCantidadCuotas() != null
                    && comision.getCantidadCuotas() > 0 ? comision.getMontoCuota() : null;
            repartoService.reemplazar(comision, repartosFinal, inicialTotal, cuotaBase);
        }

        return obtenerVendedores(id);
    }

    /** Recalcula comisión y plan de pagos al editar costo total o inicial (sin pagos cobrados). */
    private void recalcularComisionSinPagos(Venta venta, Comision comision,
                                             ParametroComision parametro) {
        boolean contado = venta.getModalidad() == ModalidadVenta.CONTADO;
        BigDecimal total;
        BigDecimal porcentaje = null;
        if (venta.getComisionManual() != null) {
            total = venta.getComisionManual();
        } else {
            porcentaje = contado ? parametro.getPorcentajeComisionContado()
                    : parametro.getPorcentajeComision();
            total = venta.getPrecioVenta().multiply(porcentaje)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        if (total.signum() < 0) {
            throw new NegocioException("La comisión no puede ser negativa");
        }

        BigDecimal montoCuota = comision.getMontoCuota() != null && comision.getMontoCuota().signum() > 0
                ? comision.getMontoCuota() : parametro.getMontoCuota();
        BigDecimal porcentajeAnticipo = null;
        if (!contado) {
            porcentajeAnticipo = comision.getPorcentajeAnticipo() != null
                    ? comision.getPorcentajeAnticipo() : parametro.getAnticipoPorcentaje();
            if (venta.getPorcentajeAnticipo() != null) {
                porcentajeAnticipo = venta.getPorcentajeAnticipo();
            }
        }
        BigDecimal anticipo = contado ? BigDecimal.ZERO
                : calcularAnticipo(venta, parametro, total, porcentajeAnticipo);
        BigDecimal saldo = total.subtract(anticipo);

        List<PagoComision> pagosViejos = pagoRepository
                .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                        comision.getId(), comision.getIdVendedor());
        if (!pagosViejos.isEmpty()) {
            pagoRepository.deleteAll(pagosViejos);
            pagoRepository.flush();
        }

        comision.setMontoTotal(total);
        comision.setMontoPagado(BigDecimal.ZERO);
        comision.setMontoCuota(montoCuota);
        comision.setPorcentajeAplicado(venta.getComisionManual() == null ? porcentaje : null);
        comision.setPorcentajeAnticipo(parametro.getAnticipoMontoFijo() != null
                ? null : porcentajeAnticipo);
        comision.setFechaInicioCuotas(contado ? venta.getFechaVenta() : venta.getFechaInicioCuotas());
        comision.setEstado(total.signum() == 0 ? EstadoComision.PAGADA : EstadoComision.PENDIENTE);

        List<PagoComision> pagos = new ArrayList<>();
        if (contado) {
            comision.setMontoAnticipo(BigDecimal.ZERO);
            comision.setMontoSaldo(BigDecimal.ZERO);
            comision.setCantidadCuotas(0);
            if (total.signum() > 0) {
                pagos.add(nuevoPago(venta, TipoPago.TOTAL, total, venta.getFechaVenta(), null));
            }
        } else {
            comision.setMontoAnticipo(anticipo);
            comision.setMontoSaldo(saldo);
            if (anticipo.signum() > 0) {
                pagos.add(nuevoPago(venta, TipoPago.ANTICIPO, anticipo, venta.getFechaVenta(), null));
            }
            if (saldo.signum() > 0) {
                if (montoCuota.signum() <= 0) {
                    throw new NegocioException("El monto de cuota debe ser mayor a 0");
                }
                int cantidad = saldo.divide(montoCuota, 0, RoundingMode.CEILING).intValue();
                comision.setCantidadCuotas(cantidad);
                LocalDate inicio = comision.getFechaInicioCuotas();
                if (inicio == null) {
                    inicio = venta.getFechaVenta().plusMonths(parametro.getMesesEspera());
                    comision.setFechaInicioCuotas(inicio);
                }
                for (int i = 1; i <= cantidad; i++) {
                    BigDecimal monto = (i < cantidad)
                            ? montoCuota
                            : saldo.subtract(montoCuota.multiply(BigDecimal.valueOf(cantidad - 1)));
                    pagos.add(nuevoPago(venta, TipoPago.CUOTA, monto, inicio.plusMonths(i - 1), i));
                }
            } else {
                comision.setCantidadCuotas(0);
            }
        }

        Comision guardada = comisionRepository.save(comision);
        for (PagoComision pago : pagos) {
            pago.setIdComision(guardada.getId());
            pagoRepository.save(pago);
        }
    }

    /**
     * Regenera el plan de pagos de una comisión existente usando el costo,
     * inicial, modalidad y parámetros actuales de la venta. Solo se permite si
     * no hay pagos cobrados/facturados ni pagos incluidos en liquidaciones.
     */
    @Transactional
    public void recalcularPlanComision(Integer idComision) {
        Integer idV = TenantContext.idVendedorRequerido();
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede recalcular el plan de pagos");
        }
        Comision comision = comisionRepository.findByIdAndIdVendedor(idComision, idV)
                .orElseThrow(() -> new NegocioException("Comisión no encontrada"));
        if (comision.getEstado() == EstadoComision.ANULADA) {
            throw new NegocioException("La comisión está anulada");
        }
        Venta venta = ventaRepository.findByIdAndIdVendedor(comision.getIdVenta(), idV)
                .orElseThrow(() -> new NegocioException("Venta no encontrada"));
        if (venta.getEstado() != EstadoVenta.ACTIVA) {
            throw new NegocioException("Solo se puede recalcular el plan de una venta activa");
        }

        List<PagoComision> pagos = pagoRepository
                .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                        comision.getId(), idV);
        boolean bloqueado = pagos.stream().anyMatch(p ->
                p.getEstado() == EstadoPago.PAGADO
                        || p.getIdFacturaExterna() != null
                        || p.isFacturadoExterno());
        if (bloqueado) {
            throw new NegocioException(
                    "No se puede recalcular el plan: la comisión ya tiene pagos cobrados o facturados");
        }
        if (!pagos.isEmpty()) {
            List<Integer> idsPagos = pagos.stream().map(PagoComision::getId).toList();
            if (liquidacionSocioDetalleRepository.existsByIdPagoInAndIdVendedor(idsPagos, idV)) {
                throw new NegocioException(
                        "No se puede recalcular el plan: hay pagos incluidos en liquidaciones");
            }
        }

        ParametroComision parametro = parametroService.resolver(venta.getIdEmpresa());
        recalcularComisionSinPagos(venta, comision, parametro);

        List<ComisionReparto> repartos = comisionRepartoRepository
                .findByIdComisionAndIdVendedor(comision.getId(), idV);
        if (!repartos.isEmpty()) {
            List<ComisionRepartoSocioDTO> socios = repartos.stream()
                    .map(this::aRepartoSocioDTO).toList();
            BigDecimal inicialTotal = venta.getModalidad() == ModalidadVenta.CONTADO
                    ? comision.getMontoTotal() : comision.getMontoAnticipo();
            BigDecimal cuotaBase = comision.getCantidadCuotas() != null
                    && comision.getCantidadCuotas() > 0 ? comision.getMontoCuota() : null;
            repartoService.reemplazar(comision, socios, inicialTotal, cuotaBase);
        }
    }

    private ComisionRepartoSocioDTO aRepartoSocioDTO(ComisionReparto r) {
        ComisionRepartoSocioDTO dto = new ComisionRepartoSocioDTO();
        dto.setIdSocio(r.getIdSocio());
        dto.setParticipaInicial(r.isParticipaInicial());
        dto.setPorcentajeInicial(r.getPorcentajeInicial());
        dto.setMontoInicial(r.getMontoInicial());
        dto.setParticipaCuotas(r.isParticipaCuotas());
        dto.setPorcentajeCuotas(r.getPorcentajeCuotas());
        dto.setMontoCuotaSocio(r.getMontoCuotaSocio());
        return dto;
    }

    /**
     * Registra la venta AGRUPADA (varios lotes + varios clientes en la misma
     * venta) y genera en la misma transacción la comisión con su plan de
     * pagos. Marca TODOS los lotes como VENDIDOS.
     */
    @Transactional
    public VentaDetalleDTO crear(VentaCrearDTO dto) {
        Integer idV = TenantContext.idVendedorRequerido();

        List<Integer> idsLotes = dto.getIdsLotes().stream().distinct().toList();
        List<Integer> idsClientes = dto.getIdsClientes().stream().distinct().toList();

        List<Lote> lotes = idsLotes.stream().map(loteService::buscar).toList();

        // La comisión se resuelve con el parámetro de la empresa: todos los
        // lotes deben ser de la MISMA empresa.
        if (lotes.stream().map(Lote::getIdEmpresa).distinct().count() > 1) {
            throw new NegocioException("Todos los lotes deben pertenecer a la misma empresa");
        }

        validarLotesDisponibles(idV, lotes);

        // Separaciones que cubren estos lotes (opción 1: deben incluirse todos).
        List<Separacion> separaciones = separacionService.validarParaVenta(idV, idsLotes);

        // La venta hereda automáticamente el cliente registrado en la separación.
        LinkedHashSet<Integer> idsClientesFinal = new LinkedHashSet<>(idsClientes);
        for (Separacion s : separaciones) {
            if (s.getIdCliente() != null) {
                idsClientesFinal.add(s.getIdCliente());
            } else if (s.getClienteDocumento() != null && !s.getClienteDocumento().isBlank()) {
                clienteService.buscarPorDocumento(s.getClienteDocumento())
                        .ifPresent(c -> idsClientesFinal.add(c.getId()));
            }
        }
        if (idsClientesFinal.isEmpty()) {
            throw new NegocioException("Debe indicar al menos un cliente");
        }
        List<Cliente> clientes = idsClientesFinal.stream().map(clienteService::buscar).toList();

        if (dto.getFechaVenta().isAfter(LocalDate.now())) {
            throw new NegocioException("La fecha de venta no puede ser futura");
        }

        ModalidadVenta modalidad = modalidadDesde(dto.getModalidad());
        BigDecimal inicial;
        if (modalidad == ModalidadVenta.CONTADO) {
            inicial = dto.getPrecioVenta();
        } else {
            inicial = dto.getMontoInicial();
            if (inicial == null || inicial.signum() <= 0) {
                throw new NegocioException("En FINANCIADO la inicial debe ser mayor a 0");
            }
            if (inicial.compareTo(dto.getPrecioVenta()) >= 0) {
                throw new NegocioException("La inicial debe ser menor al precio de venta (use CONTADO si se paga todo)");
            }
        }
        if (dto.getComisionManual() != null && dto.getComisionManual().signum() < 0) {
            throw new NegocioException("La comisión manual no puede ser negativa");
        }

        ParametroComision parametro = parametroService.resolver(lotes.get(0).getIdEmpresa());
        boolean participaJefe = dto.getParticipaJefe() == null || dto.getParticipaJefe();
        Integer idAsociado = asociadoService.resolverAsociado(dto.getIdVendedorAsociado());
        List<ComisionRepartoSocioDTO> repartosFinal = normalizarRepartos(dto.getSocios());
        if (!participaJefe) {
            if (TenantContext.esAsociado()) {
                throw new NegocioException(
                        "Solo el vendedor jefe puede registrar una venta sin su participación");
            }
            validarRepartoJefeExcluido(repartosFinal);
            idAsociado = repartosFinal.get(0).getIdSocio();
        } else if (idAsociado == null && !repartosFinal.isEmpty()) {
            idAsociado = repartosFinal.get(0).getIdSocio();
        }

        Venta venta = new Venta();
        venta.setIdVendedor(idV);
        venta.setIdVendedorAsociado(idAsociado);
        venta.setParticipaJefe(participaJefe);
        venta.setIdEmpresa(lotes.get(0).getIdEmpresa());
        venta.setFechaVenta(dto.getFechaVenta());
        venta.setPrecioVenta(dto.getPrecioVenta());
        venta.setMontoInicial(inicial);
        venta.setModalidad(modalidad);
        venta.setComisionManual(dto.getComisionManual());
        venta.setMontoCuota(dto.getMontoCuota());
        venta.setPorcentajeAnticipo(dto.getPorcentajeAnticipo());
        venta.setNotas(dto.getNotas());
        if (modalidad == ModalidadVenta.FINANCIADO) {
            venta.setFechaInicioCuotas(dto.getFechaVenta().plusMonths(parametro.getMesesEspera()));
        }

        for (Lote lote : lotes) {
            VentaLote ventaLote = new VentaLote();
            ventaLote.setVenta(venta);
            ventaLote.setIdLote(lote.getId());
            venta.getLotes().add(ventaLote);
        }
        for (Cliente cliente : clientes) {
            VentaCliente ventaCliente = new VentaCliente();
            ventaCliente.setVenta(venta);
            ventaCliente.setIdCliente(cliente.getId());
            venta.getClientes().add(ventaCliente);
        }

        // Si la registra un vendedor socio, queda PENDIENTE de aprobación del
        // jefe: no se genera comisión ni se marca el lote como vendido.
        boolean requiereAprobacion = TenantContext.esAsociado();
        venta.setEstado(requiereAprobacion ? EstadoVenta.PENDIENTE : EstadoVenta.ACTIVA);

        Venta guardada = ventaRepository.save(venta);

        if (requiereAprobacion) {
            notificar(guardada, "VENTA_PENDIENTE", "Venta pendiente de aprobación",
                    "Un vendedor asociado registró una venta pendiente de tu aprobación: "
                            + detalleVenta(lotes) + ".");
            return detalle(guardada.getId());
        }

        generarComisionConPagos(guardada, parametro, lotes.get(0).getId(),
                dto.getMontoCuota(), dto.getPorcentajeAnticipo(), repartosFinal);

        for (Lote lote : lotes) {
            lote.setEstado(EstadoLote.VENDIDO);
            loteRepository.save(lote);
        }

        // Convierte las separaciones y aplica su monto a la inicial del contrato.
        BigDecimal aplicado = separacionService.convertir(separaciones, guardada.getId());
        if (aplicado.signum() > 0) {
            guardada.setMontoSeparacionAplicado(aplicado);
            ventaRepository.save(guardada);
        }

        notificar(guardada, "VENTA_CREADA", "Nueva venta",
                "Se registró una venta " + detalleVenta(lotes)
                        + " por USD " + guardada.getPrecioVenta() + ".");

        return detalle(guardada.getId());
    }

    /** El jefe confirma una venta registrada por un vendedor socio. */
    @Transactional
    public VentaDetalleDTO aprobar(Integer id) {
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede aprobar ventas");
        }
        Venta venta = buscar(id);
        if (venta.getEstado() != EstadoVenta.PENDIENTE) {
            throw new NegocioException("La venta no está pendiente de aprobación");
        }

        List<Lote> lotes = venta.getLotes().stream()
                .map(vl -> loteService.buscar(vl.getIdLote())).toList();
        validarLotesDisponibles(venta.getIdVendedor(), lotes);

        List<Integer> idsLotes = lotes.stream().map(Lote::getId).toList();
        List<Separacion> separaciones = separacionService.validarParaVenta(
                venta.getIdVendedor(), idsLotes);

        ParametroComision parametro = parametroService.resolver(venta.getIdEmpresa());
        venta.setEstado(EstadoVenta.ACTIVA);
        ventaRepository.save(venta);

        generarComisionConPagos(venta, parametro, lotes.get(0).getId(),
                venta.getMontoCuota(), venta.getPorcentajeAnticipo(), null);

        for (Lote lote : lotes) {
            lote.setEstado(EstadoLote.VENDIDO);
            loteRepository.save(lote);
        }

        BigDecimal aplicado = separacionService.convertir(separaciones, venta.getId());
        if (aplicado.signum() > 0) {
            venta.setMontoSeparacionAplicado(aplicado);
            ventaRepository.save(venta);
        }
        notificar(venta, "VENTA_APROBADA", "Venta aprobada",
                "Se aprobó la venta " + detalleVenta(lotes) + ".");
        return detalle(venta.getId());
    }

    /** El jefe rechaza una venta pendiente; no genera comisión. */
    @Transactional
    public VentaDetalleDTO rechazar(Integer id) {
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede rechazar ventas");
        }
        Venta venta = buscar(id);
        if (venta.getEstado() != EstadoVenta.PENDIENTE) {
            throw new NegocioException("La venta no está pendiente de aprobación");
        }
        venta.setEstado(EstadoVenta.RECHAZADA);
        ventaRepository.save(venta);
        return detalle(venta.getId());
    }

    /**
     * Elimina una venta de forma definitiva (útil para datos de prueba).
     * Bloquea si ya hay pagos cobrados o comprobantes emitidos: en ese caso
     * corresponde anular, no eliminar.
     */
    @Transactional
    public void eliminar(Integer id) {
        if (!TenantContext.esVendedorJefe()) {
            throw new NegocioException("Solo el vendedor jefe puede eliminar ventas");
        }
        Venta venta = buscar(id);
        Integer idV = venta.getIdVendedor();

        Comision comision = comisionRepository
                .findByIdVentaAndIdVendedor(venta.getId(), idV).orElse(null);
        if (comision != null) {
            if (comision.getMontoPagado() != null && comision.getMontoPagado().signum() > 0) {
                throw new NegocioException(
                        "No se puede eliminar: la venta tiene pagos registrados. Anúlala en lugar de eliminarla.");
            }

            List<PagoComision> pagos = pagoRepository
                    .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                            comision.getId(), idV);
            for (PagoComision pago : pagos) {
                if (comprobantePagoRepository
                        .existsByIdPagoAndIdVendedorAndLiberadoFalse(pago.getId(), idV)) {
                    throw new NegocioException(
                            "No se puede eliminar: hay comprobantes emitidos. Anúlala en lugar de eliminarla.");
                }
            }

            comisionRepartoRepository.deleteByIdComisionAndIdVendedor(comision.getId(), idV);
            pagoRepository.deleteAll(pagos);
            comisionRepository.delete(comision);
        }

        // Liberar los lotes que esta venta había marcado como vendidos.
        List<Lote> lotesVenta = new ArrayList<>();
        for (VentaLote ventaLote : venta.getLotes()) {
            Lote lote = loteRepository
                    .findByIdAndIdVendedor(ventaLote.getIdLote(), idV).orElse(null);
            if (lote != null) {
                lotesVenta.add(lote);
                if (lote.getEstado() == EstadoLote.VENDIDO) {
                    lote.setEstado(EstadoLote.DISPONIBLE);
                    loteRepository.save(lote);
                }
            }
        }

        notificar(venta, "VENTA_ELIMINADA", "Venta eliminada",
                "Se eliminó la venta " + detalleVenta(lotesVenta)
                        + ". Los lotes volvieron a estar disponibles.");

        ventaRepository.delete(venta);
    }

    /** Detalle del vendedor/programa de los lotes para las notificaciones. */
    private String detalleVenta(List<Lote> lotes) {
        String programas = lotes.stream()
                .map(Lote::getProyecto)
                .filter(p -> p != null && !p.isBlank())
                .distinct()
                .collect(Collectors.joining(", "));
        return (programas.isBlank() ? "" : "del programa " + programas + " ")
                + etiquetaLotes(lotes);
    }

    private void notificar(Venta venta, String tipo, String titulo, String mensaje) {
        notificacionService.crear(venta.getIdVendedor(), tipo, titulo, mensaje,
                venta.getId(), tipo + ":" + venta.getId());
    }

    /** Valida que los lotes estén disponibles (ni vendidos ni con venta activa). */
    private void validarLotesDisponibles(Integer idV, List<Lote> lotes) {
        for (Lote lote : lotes) {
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
                        + " Lt." + lote.getNumero() + " ya tiene una venta activa");
            }
            // Separación AJENA vigente (la hizo otro vendedor): no se puede vender.
            // Las separaciones propias sí permiten cerrar la venta dentro del plazo.
            if (lote.isSeparacionAjena() && lote.getFechaVinceSeparacion() != null
                    && !lote.getFechaVinceSeparacion().isBefore(LocalDate.now())) {
                throw new NegocioException("El lote Mz." + lote.getManzana()
                        + " Lt." + lote.getNumero() + " está separado por otro vendedor hasta el "
                        + lote.getFechaVinceSeparacion().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            }
        }
    }

    /** Anula la venta (solo si la comisión no tiene pagos) y libera el lote. */
    @Transactional
    public VentaDetalleDTO anular(Integer id) {
        Venta venta = buscar(id);
        if (venta.getEstado() == EstadoVenta.ANULADA) {
            throw new NegocioException("La venta ya está anulada");
        }

        Comision comision = comisionRepository.findByIdVentaAndIdVendedor(venta.getId(), venta.getIdVendedor())
                .orElse(null);
        if (comision != null) {
            if (comision.getMontoPagado().signum() > 0) {
                throw new NegocioException(
                        "No se puede anular: la comisión ya tiene pagos registrados (regularice primero)");
            }
            comision.setEstado(EstadoComision.ANULADA);
            comisionRepository.save(comision);
            for (PagoComision pago : pagoRepository
                    .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                            comision.getId(), comision.getIdVendedor())) {
                if (pago.getEstado() == EstadoPago.PENDIENTE) {
                    pago.setEstado(EstadoPago.ANULADO);
                    pagoRepository.save(pago);
                }
            }
        }

        venta.setEstado(EstadoVenta.ANULADA);
        ventaRepository.save(venta);

        // Libera TODOS los lotes de la venta agrupada
        List<Lote> lotesVenta = new ArrayList<>();
        for (Integer idLote : venta.getLotes().stream().map(VentaLote::getIdLote).toList()) {
            Lote lote = loteRepository.findByIdAndIdVendedor(idLote, venta.getIdVendedor()).orElse(null);
            if (lote != null) {
                lotesVenta.add(lote);
                if (lote.getEstado() == EstadoLote.VENDIDO) {
                    lote.setEstado(EstadoLote.DISPONIBLE);
                    loteRepository.save(lote);
                }
            }
        }
        notificar(venta, "VENTA_ANULADA", "Venta anulada",
                "Se anuló la venta " + detalleVenta(lotesVenta)
                        + ". Los lotes volvieron a estar disponibles.");
        return detalle(venta.getId());
    }

    @Transactional(readOnly = true)
    public Venta buscar(Integer id) {
        Venta venta = ventaRepository.findByIdAndIdVendedor(id, TenantContext.idVendedorRequerido())
                .orElseThrow(() -> new NegocioException("Venta no encontrada"));
        if (TenantContext.esAsociado()
                && !esParticipanteDeVenta(venta, TenantContext.idUsuarioActual())) {
            throw new NegocioException("Venta no encontrada");
        }
        return venta;
    }

    private boolean esParticipanteDeVenta(Venta venta, Integer idUsuario) {
        if (idUsuario == null) {
            return false;
        }
        if (idUsuario.equals(venta.getIdVendedorAsociado())) {
            return true;
        }
        Comision comision = comisionRepository
                .findByIdVentaAndIdVendedor(venta.getId(), venta.getIdVendedor()).orElse(null);
        if (comision == null) {
            return false;
        }
        return comisionRepartoRepository
                .findByIdComisionAndIdVendedor(comision.getId(), venta.getIdVendedor())
                .stream().anyMatch(r -> idUsuario.equals(r.getIdSocio()));
    }

    private List<ComisionRepartoSocioDTO> normalizarRepartos(
            List<ComisionRepartoSocioDTO> socios) {
        if (socios == null) {
            return List.of();
        }
        List<ComisionRepartoSocioDTO> resultado = new ArrayList<>();
        for (ComisionRepartoSocioDTO s : socios) {
            if (s == null || s.getIdSocio() == null) {
                throw new NegocioException("Seleccione el vendedor en cada reparto");
            }
            Integer idSocio = asociadoService.resolverAsociado(s.getIdSocio());
            ComisionRepartoSocioDTO n = new ComisionRepartoSocioDTO();
            n.setIdSocio(idSocio);
            n.setParticipaInicial(s.isParticipaInicial());
            n.setPorcentajeInicial(s.getPorcentajeInicial());
            n.setMontoInicial(s.getMontoInicial());
            n.setParticipaCuotas(s.isParticipaCuotas());
            n.setPorcentajeCuotas(s.getPorcentajeCuotas());
            n.setMontoCuotaSocio(s.getMontoCuotaSocio());
            resultado.add(n);
        }
        return resultado;
    }

    private void validarRepartoJefeExcluido(List<ComisionRepartoSocioDTO> repartos) {
        if (repartos.size() != 2) {
            throw new NegocioException(
                    "Si el jefe no participa, debe repartir la comisión entre dos vendedores asociados");
        }
        if (repartos.get(0).getIdSocio().equals(repartos.get(1).getIdSocio())) {
            throw new NegocioException("Los dos vendedores del reparto deben ser distintos");
        }
        validarPorcentajeReparto(repartos, true);
        validarPorcentajeReparto(repartos, false);
    }

    private void validarPorcentajeReparto(List<ComisionRepartoSocioDTO> repartos,
                                          boolean inicial) {
        BigDecimal suma = BigDecimal.ZERO;
        boolean hayPorcentajes = false;
        for (ComisionRepartoSocioDTO r : repartos) {
            boolean participa = inicial ? r.isParticipaInicial() : r.isParticipaCuotas();
            if (!participa) {
                continue;
            }
            BigDecimal pct = inicial ? r.getPorcentajeInicial() : r.getPorcentajeCuotas();
            if (pct != null) {
                hayPorcentajes = true;
                suma = suma.add(pct);
            }
        }
        if (hayPorcentajes && suma.subtract(BigDecimal.ONE).abs()
                .compareTo(new BigDecimal("0.0001")) > 0) {
            throw new NegocioException(inicial
                    ? "El reparto del pago inicial entre los vendedores debe sumar 100%"
                    : "El reparto de las letras entre los vendedores debe sumar 100%");
        }
    }

    // ── Generación de comisión + pagos ─────────────────────────────────────────

    private void generarComisionConPagos(Venta venta, ParametroComision parametro,
                                         Integer idPrimerLote, BigDecimal montoCuotaOverride,
                                         BigDecimal porcentajeAnticipoOverride,
                                         List<ComisionRepartoSocioDTO> repartos) {
        boolean contado = venta.getModalidad() == ModalidadVenta.CONTADO;
        BigDecimal porcentaje = contado
                ? parametro.getPorcentajeComisionContado()
                : parametro.getPorcentajeComision();

        BigDecimal total;
        if (venta.getComisionManual() != null) {
            total = venta.getComisionManual();
        } else {
            total = venta.getPrecioVenta().multiply(porcentaje).setScale(2, RoundingMode.HALF_UP);
        }
        if (total.signum() < 0) {
            throw new NegocioException("La comisión no puede ser negativa");
        }

        // Monto de cada letra (override por venta o parámetro).
        BigDecimal montoCuota = montoCuotaOverride != null
                ? montoCuotaOverride
                : parametro.getMontoCuota();

        // % del inicial del cliente aplicado al anticipo (override o parámetro).
        BigDecimal porcentajeAnticipo = contado ? null
                : (parametro.getAnticipoMontoFijo() != null ? null
                        : (porcentajeAnticipoOverride != null
                                ? porcentajeAnticipoOverride
                                : parametro.getAnticipoPorcentaje()));

        Comision comision = new Comision();
        comision.setIdVendedor(venta.getIdVendedor());
        comision.setIdVendedorAsociado(venta.getIdVendedorAsociado());
        comision.setParticipaJefe(venta.isParticipaJefe());
        comision.setIdVenta(venta.getId());
        comision.setIdEmpresa(venta.getIdEmpresa());
        // Es UNA comisión por venta agrupada; se referencia al primer lote
        comision.setIdLote(idPrimerLote);
        comision.setPorcentajeAplicado(venta.getComisionManual() == null ? porcentaje : null);
        comision.setMontoTotal(total);
        comision.setMontoCuota(montoCuota);
        comision.setPorcentajeAnticipo(porcentajeAnticipo);
        comision.setFechaInicioCuotas(contado ? venta.getFechaVenta() : venta.getFechaInicioCuotas());

        List<PagoComision> pagos = new ArrayList<>();
        BigDecimal inicialTotal;

        if (contado) {
            comision.setMontoAnticipo(BigDecimal.ZERO);
            comision.setMontoSaldo(BigDecimal.ZERO);
            comision.setCantidadCuotas(0);
            comision.setEstado(total.signum() == 0 ? EstadoComision.PAGADA : EstadoComision.PENDIENTE);
            inicialTotal = total;
            if (total.signum() > 0) {
                pagos.add(nuevoPago(venta, TipoPago.TOTAL, total, venta.getFechaVenta(), null));
            }
        } else {
            BigDecimal anticipo = calcularAnticipo(venta, parametro, total, porcentajeAnticipoOverride);
            BigDecimal saldo = total.subtract(anticipo);
            comision.setMontoAnticipo(anticipo);
            comision.setMontoSaldo(saldo);
            inicialTotal = anticipo;
            // Nace PENDIENTE: ningún pago está cobrado aún (el anticipo se cobra
            // después; el estado se recalcula en cada cobro/revertir).
            comision.setEstado(total.signum() == 0
                    ? EstadoComision.PAGADA : EstadoComision.PENDIENTE);

            if (anticipo.signum() > 0) {
                pagos.add(nuevoPago(venta, TipoPago.ANTICIPO, anticipo, venta.getFechaVenta(), null));
            }
            if (saldo.signum() > 0) {
                if (montoCuota.signum() <= 0) {
                    throw new NegocioException("El monto de cuota debe ser mayor a 0");
                }
                int cantidad = saldo.divide(montoCuota, 0, RoundingMode.CEILING).intValue();
                comision.setCantidadCuotas(cantidad);
                LocalDate inicio = venta.getFechaInicioCuotas();
                for (int i = 1; i <= cantidad; i++) {
                    BigDecimal monto = (i < cantidad)
                            ? montoCuota
                            : saldo.subtract(montoCuota.multiply(BigDecimal.valueOf(cantidad - 1)));
                    pagos.add(nuevoPago(venta, TipoPago.CUOTA, monto, inicio.plusMonths(i - 1), i));
                }
            } else {
                comision.setCantidadCuotas(0);
            }
        }

        Comision guardada = comisionRepository.save(comision);
        for (PagoComision pago : pagos) {
            pago.setIdComision(guardada.getId());
            pagoRepository.save(pago);
        }

        // Reparto con socios. Si no se detalló, pero la venta está atribuida a
        // un vendedor socio, se crea automáticamente el 50/50 (jefe + socio).
        // En CONTADO el "inicial" es el TOTAL.
        BigDecimal cuotaBase = guardada.getCantidadCuotas() != null && guardada.getCantidadCuotas() > 0
                ? montoCuota : null;
        List<ComisionRepartoSocioDTO> repartosCalc = repartos;
        if ((repartosCalc == null || repartosCalc.isEmpty())
                && guardada.getIdVendedorAsociado() != null) {
            ComisionRepartoSocioDTO auto = new ComisionRepartoSocioDTO();
            auto.setIdSocio(guardada.getIdVendedorAsociado());
            auto.setParticipaInicial(true);
            auto.setPorcentajeInicial(new BigDecimal("0.50"));
            auto.setParticipaCuotas(true);
            auto.setPorcentajeCuotas(new BigDecimal("0.50"));
            repartosCalc = List.of(auto);
        }
        repartoService.reemplazar(guardada, repartosCalc, inicialTotal, cuotaBase);
    }

    /**
     * Anticipo de la comisión en FINANCIADO: % (override o parámetro) ×
     * INICIAL que pagó el cliente, con tope en la comisión total.
     * (Antes se calculaba sobre la comisión total; el negocio lo hace sobre la inicial.)
     */
    private BigDecimal calcularAnticipo(Venta venta, ParametroComision parametro,
                                        BigDecimal total, BigDecimal porcentajeOverride) {
        BigDecimal anticipoBase;
        if (parametro.getAnticipoMontoFijo() != null) {
            anticipoBase = parametro.getAnticipoMontoFijo();
        } else {
            BigDecimal pct = porcentajeOverride != null
                    ? porcentajeOverride : parametro.getAnticipoPorcentaje();
            BigDecimal base = venta.getMontoInicial() != null
                    ? venta.getMontoInicial() : BigDecimal.ZERO;
            anticipoBase = base.multiply(pct).setScale(2, RoundingMode.HALF_UP);
        }
        if (anticipoBase.signum() < 0) {
            anticipoBase = BigDecimal.ZERO;
        }
        return anticipoBase.compareTo(total) > 0 ? total : anticipoBase;
    }

    private PagoComision nuevoPago(Venta venta, TipoPago tipo, BigDecimal monto,
                                   LocalDate fechaProgramada, Integer numeroCuota) {
        PagoComision pago = new PagoComision();
        pago.setIdVendedor(venta.getIdVendedor());
        pago.setTipo(tipo);
        pago.setNumeroCuota(numeroCuota);
        pago.setMonto(monto);
        pago.setFechaProgramada(fechaProgramada);
        pago.setEstado(EstadoPago.PENDIENTE);
        return pago;
    }

    // ── Mapeo a DTOs ───────────────────────────────────────────────────────────

    private VentaDetalleDTO detalle(Integer id) {
        Venta venta = buscar(id);

        List<Integer> idsLotes = venta.getLotes().stream().map(VentaLote::getIdLote).toList();
        List<Integer> idsClientes = venta.getClientes().stream().map(VentaCliente::getIdCliente).toList();
        Map<Integer, Lote> lotes = porId(loteRepository.findAllById(idsLotes), Lote::getId);
        Map<Integer, Cliente> clientes = porId(clienteRepository.findAllById(idsClientes), Cliente::getId);
        List<Lote> lotesVenta = idsLotes.stream().map(lotes::get).filter(Objects::nonNull).toList();
        List<Cliente> clientesVenta = idsClientes.stream().map(clientes::get).filter(Objects::nonNull).toList();

        Empresa empresa = empresaRepository.findByIdAndIdVendedor(venta.getIdEmpresa(), venta.getIdVendedor()).orElse(null);

        Comision comision = comisionRepository.findByIdVentaAndIdVendedor(venta.getId(), venta.getIdVendedor())
                .orElse(null);
        ComisionResumenDTO comisionDTO = null;
        List<PagoComisionDTO> pagos = List.of();
        if (comision != null) {
            comisionDTO = resumen(comision);
            pagos = pagoRepository
                    .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(
                            comision.getId(), comision.getIdVendedor())
                    .stream().map(this::toPagoDTO).toList();
        }

        return new VentaDetalleDTO(
                venta.getId(), venta.getFechaVenta(), venta.getModalidad().name(),
                venta.getEstado().name(), venta.getPrecioVenta(), venta.getMontoInicial(),
                venta.getFechaInicioCuotas(), venta.getNotas(),
                etiquetaLotes(lotesVenta),
                venta.getIdEmpresa(), empresa != null ? empresa.getRazonSocial() : "",
                nombresClientes(clientesVenta), documentosClientes(clientesVenta),
                comisionDTO, pagos, venta.getMontoSeparacionAplicado(),
                venta.getFechaRegistro());
    }

    public ComisionResumenDTO resumen(Comision c) {
        return new ComisionResumenDTO(
                c.getId(), c.getIdVenta(), c.getPorcentajeAplicado(), c.getMontoTotal(),
                c.getMontoAnticipo(), c.getMontoSaldo(), c.getMontoPagado(), c.getMontoCuota(),
                c.getCantidadCuotas(),
                c.getFechaInicioCuotas() != null ? c.getFechaInicioCuotas().toString() : null,
                c.getEstado().name());
    }

    public PagoComisionDTO toPagoDTO(PagoComision p) {
        return new PagoComisionDTO(
                p.getId(), p.getIdComision(), p.getTipo().name(), p.getNumeroCuota(), p.getMonto(),
                p.getFechaProgramada(), p.getFechaPago(), p.getEstado().name(),
                p.getFormaPago() != null ? p.getFormaPago().name() : null,
                p.getReferencia(), p.getNotas(), p.getFechaRegistro(),
            p.isFacturadoExterno(), p.getIdFacturaExterna());
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private ModalidadVenta modalidadDesde(String valor) {
        try {
            return ModalidadVenta.valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            throw new NegocioException("Modalidad no válida: use CONTADO o FINANCIADO");
        }
    }

    private String etiquetaLote(Lote lote) {
        if (lote == null) {
            return "";
        }
        return lote.getProyecto() + " Mz." + lote.getManzana() + " Lt." + lote.getNumero();
    }

    /** Etiqueta de los lotes de la venta: 1 lote → completa; varios → "Mz.A Lt.1, Mz.B Lt.2 (N lotes)". */
    private String etiquetaLotes(List<Lote> lotes) {
        if (lotes.isEmpty()) {
            return "";
        }
        if (lotes.size() == 1) {
            return etiquetaLote(lotes.get(0));
        }
        String joins = lotes.stream()
                .map(l -> "Mz." + l.getManzana() + " Lt." + l.getNumero())
                .collect(Collectors.joining(", "));
        return joins + " (" + lotes.size() + " lotes)";
    }

    private String nombresClientes(List<Cliente> clientes) {
        if (clientes.isEmpty()) {
            return "";
        }
        return clientes.stream().map(this::nombreCliente).collect(Collectors.joining(", "));
    }

    private String documentosClientes(List<Cliente> clientes) {
        if (clientes.isEmpty()) {
            return null;
        }
        return clientes.stream()
                .map(c -> c.getTipoDocumento().name() + " " + c.getNumDocumento())
                .collect(Collectors.joining(", "));
    }

    private String nombreCliente(Cliente c) {
        if (c == null) {
            return "";
        }
        String apellidos = c.getApellidos() == null ? "" : " " + c.getApellidos();
        return (c.getNombres() + apellidos).trim();
    }

    private <T> List<Integer> ids(List<Venta> ventas, Function<Venta, Integer> extractor) {
        return ventas.stream().map(extractor).distinct().toList();
    }

    private <T> Map<Integer, T> porId(List<T> entidades, Function<T, Integer> idExtractor) {
        return entidades.stream().collect(Collectors.toMap(idExtractor, e -> e, (a, b) -> a));
    }
}
