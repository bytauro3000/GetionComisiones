package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.LiquidacionItemDTO;
import com.vendelote.dto.LiquidacionResumenDTO;
import com.vendelote.dto.LiquidacionSocioDTO;
import com.vendelote.dto.LiquidacionSocioDetalleDTO;
import com.vendelote.dto.SaldoSocioDTO;
import com.vendelote.entity.Comision;
import com.vendelote.entity.ComisionReparto;
import com.vendelote.entity.Comprobante;
import com.vendelote.entity.ComprobantePago;
import com.vendelote.entity.LiquidacionSocio;
import com.vendelote.entity.LiquidacionSocioDetalle;
import com.vendelote.entity.Lote;
import com.vendelote.entity.PagoComision;
import com.vendelote.entity.Usuario;
import com.vendelote.enums.EstadoComision;
import com.vendelote.enums.EstadoComprobante;
import com.vendelote.enums.RolUsuario;
import com.vendelote.enums.EstadoPago;
import com.vendelote.enums.TipoPago;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ComisionRepartoRepository;
import com.vendelote.repository.ComisionRepository;
import com.vendelote.repository.ComprobantePagoRepository;
import com.vendelote.repository.ComprobanteRepository;
import com.vendelote.repository.LiquidacionSocioDetalleRepository;
import com.vendelote.repository.LiquidacionSocioRepository;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.PagoComisionRepository;
import com.vendelote.repository.UsuarioRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Liquidaciones a socios: calcula la parte bruta del socio sobre las comisiones
 * COBRADAS y le descuenta su proporción de IGV y la detracción de su parte
 * (10%); la empresa asume la detracción de su propia parte.
 */
@Service
@RequiredArgsConstructor
public class LiquidacionSocioService {

    private final UsuarioRepository usuarioRepository;
    private final ComisionRepository comisionRepository;
    private final ComisionRepartoRepository repartoRepository;
    private final PagoComisionRepository pagoRepository;
    private final ComprobanteRepository comprobanteRepository;
    private final ComprobantePagoRepository comprobantePagoRepository;
    private final LiquidacionSocioRepository liquidacionRepository;
    private final LiquidacionSocioDetalleRepository detalleRepository;
    private final LoteRepository loteRepository;

    @Transactional(readOnly = true)
    public List<SaldoSocioDTO> saldos() {
        Integer idV = TenantContext.idVendedorRequerido();
        if (TenantContext.esAsociado()) {
            Integer propio = TenantContext.idUsuarioActual();
            LiquidacionResumenDTO r = calcular(propio, idV);
            return List.of(new SaldoSocioDTO(propio, r.getSocioNombre(),
                    r.getMontoBruto(), r.getMontoLiquidado(), r.getMontoPendiente()));
        }
        List<Usuario> socios = usuarioRepository.findByIdVendedorJefeOrderByNombresAsc(idV)
                .stream().filter(u -> u.getRol() == RolUsuario.VENDEDOR_ASOCIADO).toList();
        return socios.stream().map(s -> {
            LiquidacionResumenDTO r = calcular(s.getId(), idV);
            return new SaldoSocioDTO(s.getId(), r.getSocioNombre(),
                    r.getMontoBruto(), r.getMontoLiquidado(), r.getMontoPendiente());
        }).toList();
    }

    @Transactional(readOnly = true)
    public LiquidacionResumenDTO sugerir(Integer idSocio) {
        Integer idV = TenantContext.idVendedorRequerido();
        return calcular(idSocioEfectivo(idSocio), idV);
    }

    @Transactional(readOnly = true)
    public List<LiquidacionSocioDTO> listar(Integer idSocio) {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer filtro = idSocioEfectivo(idSocio);
        List<LiquidacionSocio> lista = filtro != null
                ? liquidacionRepository.findByIdVendedorAndIdSocioOrderByFechaRegistroDesc(idV, filtro)
                : liquidacionRepository.findByIdVendedorOrderByFechaRegistroDesc(idV);
        Map<Integer, Usuario> socios = usuarioRepository.findByIdVendedorJefeOrderByNombresAsc(idV)
                .stream().filter(u -> u.getRol() == RolUsuario.VENDEDOR_ASOCIADO)
                .collect(Collectors.toMap(Usuario::getId, Function.identity(), (a, b) -> a));
        return lista.stream().map(l -> toDTO(l, socios.get(l.getIdSocio()))).toList();
    }

    @Transactional(readOnly = true)
    public LiquidacionSocioDetalleDTO detalle(Integer idSocio) {
        Integer idV = TenantContext.idVendedorRequerido();
        Integer efectivo = idSocioEfectivo(idSocio);
        if (efectivo == null) {
            throw new NegocioException("Debe indicar el socio");
        }
        LiquidacionResumenDTO r = calcular(efectivo, idV);
        List<LiquidacionItemDTO> items = construirItems(efectivo, idV).stream()
                .map(ItemSocio::toDTO)
                .toList();
        return new LiquidacionSocioDetalleDTO(
                r.getIdSocio(), r.getSocioNombre(), r.getMontoBruto(),
                r.getMontoLiquidado(), r.getMontoPendiente(), r.getDescuentoIgv(),
                r.getDescuentoDetraccion(), r.getMontoNeto(), items);
    }

    @Transactional
    public LiquidacionSocioDTO crear(LiquidacionSocioDTO dto) {
        Integer idV = TenantContext.idVendedorRequerido();
        if (dto.getIdSocio() == null) {
            throw new NegocioException("Debe indicar el socio");
        }
        Usuario socio = usuarioRepository.findByIdAndIdVendedorJefe(dto.getIdSocio(), idV)
                .filter(u -> u.getRol() == RolUsuario.VENDEDOR_ASOCIADO)
                .orElseThrow(() -> new NegocioException("Vendedor socio no encontrado"));

        List<Integer> idsPagos = dto.getIdsPagos() == null
                ? List.of()
                : dto.getIdsPagos().stream().filter(Objects::nonNull).distinct().toList();
        if (idsPagos.isEmpty()) {
            throw new NegocioException("Seleccione al menos un lote/pago cobrado para liquidar");
        }

        Map<Integer, ItemSocio> disponibles = construirItems(socio.getId(), idV).stream()
                .filter(i -> i.montoPendiente.signum() > 0)
                .collect(Collectors.toMap(i -> i.pago.getId(), Function.identity(), (a, b) -> a));
        List<ItemSocio> seleccionados = new ArrayList<>();
        for (Integer idPago : idsPagos) {
            ItemSocio item = disponibles.get(idPago);
            if (item == null) {
                throw new NegocioException(
                        "El pago #" + idPago + " no está disponible para liquidar (ya fue liquidado o no está cobrado)");
            }
            seleccionados.add(item);
        }

        BigDecimal bruto = seleccionados.stream()
                .map(i -> i.montoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal igv = monto(dto.getDescuentoIgv());
        BigDecimal detraccion = monto(dto.getDescuentoDetraccion());
        BigDecimal neto = bruto.subtract(igv).subtract(detraccion);
        if (neto.signum() < 0) {
            throw new NegocioException("Los descuentos no pueden superar el monto bruto");
        }

        LiquidacionSocio l = new LiquidacionSocio();
        l.setIdVendedor(idV);
        l.setIdSocio(socio.getId());
        l.setFecha(dto.getFecha() != null ? dto.getFecha() : LocalDate.now());
        l.setMontoBruto(bruto);
        l.setDescuentoIgv(igv);
        l.setDescuentoDetraccion(detraccion);
        l.setMontoNeto(neto.setScale(2, RoundingMode.HALF_UP));
        l.setReferencia(limpiar(dto.getReferencia()));
        l.setNotas(limpiar(dto.getNotas()));
        LiquidacionSocio guardada = liquidacionRepository.save(l);

        for (ItemSocio item : seleccionados) {
            LiquidacionSocioDetalle detalle = new LiquidacionSocioDetalle();
            detalle.setIdVendedor(idV);
            detalle.setIdLiquidacion(guardada.getId());
            detalle.setIdSocio(socio.getId());
            detalle.setIdPago(item.pago.getId());
            detalle.setIdComision(item.comision.getId());
            detalle.setIdLote(item.comision.getIdLote());
            if (item.lote != null) {
                detalle.setPrograma(item.lote.getProyecto());
                detalle.setManzana(item.lote.getManzana());
                detalle.setNumero(item.lote.getNumero());
            }
            detalle.setTipoPago(item.pago.getTipo() != null ? item.pago.getTipo().name() : null);
            detalle.setNumeroCuota(item.pago.getNumeroCuota());
            detalle.setFechaPago(item.pago.getFechaPago());
            detalle.setMontoBruto(item.montoPendiente.setScale(2, RoundingMode.HALF_UP));
            detalleRepository.save(detalle);
        }

        return toDTO(guardada, socio);
    }

    @Transactional
    public void eliminar(Integer id) {
        Integer idV = TenantContext.idVendedorRequerido();
        LiquidacionSocio l = liquidacionRepository.findById(id)
                .filter(x -> x.getIdVendedor().equals(idV))
                .orElseThrow(() -> new NegocioException("Liquidación no encontrada"));
        detalleRepository.deleteByIdLiquidacionAndIdVendedor(id, idV);
        liquidacionRepository.delete(l);
    }

    // ── Cálculo ────────────────────────────────────────────────────────────────

    private LiquidacionResumenDTO calcular(Integer idSocio, Integer idV) {
        Usuario socio = usuarioRepository.findByIdAndIdVendedorJefe(idSocio, idV)
                .filter(u -> u.getRol() == RolUsuario.VENDEDOR_ASOCIADO)
                .orElseThrow(() -> new NegocioException("Vendedor socio no encontrado"));

        List<ItemSocio> items = construirItems(idSocio, idV);
        Map<Integer, PagoComision> pagosPorId = new HashMap<>();
        Map<Integer, BigDecimal> sharePorPago = new HashMap<>();
        BigDecimal bruto = BigDecimal.ZERO;
        for (ItemSocio item : items) {
            pagosPorId.put(item.pago.getId(), item.pago);
            sharePorPago.put(item.pago.getId(), item.share);
            bruto = bruto.add(item.share);
        }

        BigDecimal igv = BigDecimal.ZERO;
        for (Comprobante comp : comprobanteRepository.findByIdVendedorOrderByFechaEmisionDesc(idV)) {
            if (comp.getEstado() == EstadoComprobante.ANULADO) {
                continue;
            }
            if (comp.getSubtotal() == null || comp.getSubtotal().signum() <= 0) {
                continue;
            }
            BigDecimal socioSubtotal = BigDecimal.ZERO;
            BigDecimal totalAplicado = BigDecimal.ZERO;
            for (ComprobantePago cp : comprobantePagoRepository
                    .findByIdComprobanteAndIdVendedor(comp.getId(), idV)) {
                if (cp.isLiberado()) {
                    continue;
                }
                PagoComision pago = pagosPorId.get(cp.getIdPago());
                BigDecimal pagoMonto = pago != null && pago.getMonto() != null
                        ? pago.getMonto() : BigDecimal.ZERO;
                BigDecimal aplicado = cp.getMontoAplicado() != null
                        ? cp.getMontoAplicado() : pagoMonto;
                if (aplicado.signum() > 0) {
                    totalAplicado = totalAplicado.add(aplicado);
                }
                BigDecimal share = sharePorPago.get(cp.getIdPago());
                if (share == null || pagoMonto.signum() <= 0 || aplicado.signum() <= 0) {
                    continue;
                }
                socioSubtotal = socioSubtotal.add(
                        share.multiply(aplicado).divide(pagoMonto, 2, RoundingMode.HALF_UP));
            }
            if (socioSubtotal.signum() <= 0 || totalAplicado.signum() <= 0) {
                continue;
            }
            // Proporción del socio sobre el total facturado (los montos ya incluyen IGV).
            BigDecimal ratio = socioSubtotal.divide(totalAplicado, 6, RoundingMode.HALF_UP);
            if (ratio.compareTo(BigDecimal.ONE) > 0) {
                ratio = BigDecimal.ONE;
            }
            if (comp.getIgv() != null) {
                igv = igv.add(comp.getIgv().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
            }
        }

        BigDecimal liquidado = liquidacionRepository
                .findByIdVendedorAndIdSocioOrderByFechaRegistroDesc(idV, idSocio).stream()
                .map(LiquidacionSocio::getMontoBruto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendiente = bruto.subtract(liquidado);

        // Cada parte asume la detracción de su mitad: al socio se le descuenta
        // el 10% de su liquidación pendiente y la empresa asume el 10% de la suya.
        BigDecimal baseDetraccion = pendiente.signum() > 0 ? pendiente : BigDecimal.ZERO;
        BigDecimal detraccion = baseDetraccion
                .multiply(new BigDecimal("0.10"))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal neto = bruto.subtract(igv).subtract(detraccion);

        return new LiquidacionResumenDTO(socio.getId(), nombre(socio),
                escalar(bruto), escalar(igv), escalar(detraccion), escalar(neto),
                escalar(liquidado), escalar(pendiente));
    }

    /**
     * Pagos de comisión cobrados del socio con su parte y cuánto queda
     * pendiente por liquidar. Las liquidaciones históricas sin detalle se
     * asignan a los pagos más antiguos para no volver a liquidarlos.
     */
    private List<ItemSocio> construirItems(Integer idSocio, Integer idV) {
        List<Comision> comisiones = comisionRepository.findByIdVendedorOrderByIdDesc(idV);
        Map<Integer, ComisionReparto> repartoPorComision = repartoRepository
                .findByIdVendedor(idV).stream()
                .filter(r -> r.getIdSocio().equals(idSocio))
                .collect(Collectors.toMap(ComisionReparto::getIdComision, Function.identity(), (a, b) -> a));

        Map<Integer, Lote> lotes = new HashMap<>();
        List<ItemSocio> items = new ArrayList<>();
        for (Comision c : comisiones) {
            if (c.getEstado() == EstadoComision.ANULADA) {
                continue;
            }
            ComisionReparto reparto = repartoPorComision.get(c.getId());
            if (reparto == null) {
                continue;
            }
            List<PagoComision> pagos = pagoRepository
                    .findByIdComisionAndIdVendedorOrderByFechaProgramadaAscNumeroCuotaAsc(c.getId(), idV);
            for (PagoComision p : pagos) {
                if (p.getEstado() != EstadoPago.PAGADO) {
                    continue;
                }
                BigDecimal share = shareSocio(reparto, c, p);
                if (share.signum() <= 0) {
                    continue;
                }
                Lote lote = null;
                if (c.getIdLote() != null) {
                    if (!lotes.containsKey(c.getIdLote())) {
                        lotes.put(c.getIdLote(),
                                loteRepository.findByIdAndIdVendedor(c.getIdLote(), idV).orElse(null));
                    }
                    lote = lotes.get(c.getIdLote());
                }
                items.add(new ItemSocio(p, c, lote, share));
            }
        }

        items.sort(Comparator
                .comparing((ItemSocio i) -> i.fechaPago(),
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(i -> i.pago.getId(), Comparator.nullsLast(Comparator.naturalOrder())));

        List<LiquidacionSocioDetalle> detalles =
                detalleRepository.findByIdVendedorAndIdSocio(idV, idSocio);
        Map<Integer, BigDecimal> detallePorPago = new HashMap<>();
        BigDecimal totalDetalles = BigDecimal.ZERO;
        for (LiquidacionSocioDetalle d : detalles) {
            BigDecimal m = d.getMontoBruto() != null ? d.getMontoBruto() : BigDecimal.ZERO;
            detallePorPago.merge(d.getIdPago(), m, BigDecimal::add);
            totalDetalles = totalDetalles.add(m);
        }
        BigDecimal liquidado = liquidacionRepository
                .findByIdVendedorAndIdSocioOrderByFechaRegistroDesc(idV, idSocio).stream()
                .map(LiquidacionSocio::getMontoBruto)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal historico = liquidado.subtract(totalDetalles);
        if (historico.signum() < 0) {
            historico = BigDecimal.ZERO;
        }

        for (ItemSocio item : items) {
            BigDecimal detallado = detallePorPago.getOrDefault(item.pago.getId(), BigDecimal.ZERO);
            if (detallado.compareTo(item.share) > 0) {
                detallado = item.share;
            }
            item.montoLiquidado = detallado;
            item.montoPendiente = item.share.subtract(detallado);
        }

        BigDecimal restanteHistorico = historico;
        for (ItemSocio item : items) {
            if (restanteHistorico.signum() <= 0) {
                break;
            }
            if (item.montoPendiente.signum() <= 0) {
                continue;
            }
            BigDecimal consume = item.montoPendiente.min(restanteHistorico);
            item.montoPendiente = item.montoPendiente.subtract(consume);
            item.montoLiquidado = item.montoLiquidado.add(consume);
            restanteHistorico = restanteHistorico.subtract(consume);
        }
        return items;
    }

    private static final class ItemSocio {
        final PagoComision pago;
        final Comision comision;
        final Lote lote;
        final BigDecimal share;
        BigDecimal montoLiquidado = BigDecimal.ZERO;
        BigDecimal montoPendiente = BigDecimal.ZERO;

        ItemSocio(PagoComision pago, Comision comision, Lote lote, BigDecimal share) {
            this.pago = pago;
            this.comision = comision;
            this.lote = lote;
            this.share = share;
        }

        LocalDate fechaPago() {
            return pago.getFechaPago() != null ? pago.getFechaPago() : pago.getFechaProgramada();
        }

        LiquidacionItemDTO toDTO() {
            LiquidacionItemDTO dto = new LiquidacionItemDTO();
            dto.setIdPago(pago.getId());
            dto.setIdComision(comision.getId());
            dto.setIdLote(comision.getIdLote());
            dto.setPrograma(lote != null ? lote.getProyecto() : null);
            dto.setManzana(lote != null ? lote.getManzana() : null);
            dto.setNumero(lote != null ? lote.getNumero() : null);
            dto.setTipoPago(pago.getTipo() != null ? pago.getTipo().name() : null);
            dto.setNumeroCuota(pago.getNumeroCuota());
            dto.setFechaPago(pago.getFechaPago());
            dto.setFechaProgramada(pago.getFechaProgramada());
            dto.setMontoPago(pago.getMonto() != null
                    ? pago.getMonto().setScale(2, RoundingMode.HALF_UP) : null);
            dto.setMontoSocio(share.setScale(2, RoundingMode.HALF_UP));
            dto.setMontoLiquidado(montoLiquidado.setScale(2, RoundingMode.HALF_UP));
            dto.setMontoPendiente(montoPendiente.setScale(2, RoundingMode.HALF_UP));
            dto.setEstado(montoPendiente.signum() > 0 ? "PENDIENTE" : "LIQUIDADO");
            return dto;
        }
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
            return pct(r.getPorcentajeInicial()).multiply(base == null ? BigDecimal.ZERO : base)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        if (!r.isParticipaCuotas()) {
            return BigDecimal.ZERO;
        }
        if (r.getMontoCuotaSocio() != null) {
            return r.getMontoCuotaSocio();
        }
        return pct(r.getPorcentajeCuotas())
                .multiply(p.getMonto() == null ? BigDecimal.ZERO : p.getMonto())
                .setScale(2, RoundingMode.HALF_UP);
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    /** El vendedor socio solo puede consultar su propia liquidación. */
    private Integer idSocioEfectivo(Integer solicitado) {
        if (TenantContext.esAsociado()) {
            return TenantContext.idUsuarioActual();
        }
        return solicitado;
    }

    private BigDecimal pct(BigDecimal fraccion) {
        return fraccion == null ? BigDecimal.ZERO : fraccion;
    }

    private BigDecimal monto(BigDecimal valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        if (valor.signum() < 0) {
            throw new NegocioException("Los montos de la liquidación no pueden ser negativos");
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal escalar(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor.setScale(2, RoundingMode.HALF_UP);
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private String nombre(Usuario s) {
        return (s.getNombres() + (s.getApellidos() != null ? " " + s.getApellidos() : "")).trim();
    }

    private LiquidacionSocioDTO toDTO(LiquidacionSocio l, Usuario socio) {
        LiquidacionSocioDTO dto = new LiquidacionSocioDTO();
        dto.setId(l.getId());
        dto.setIdSocio(l.getIdSocio());
        dto.setSocioNombre(socio != null ? nombre(socio) : "Socio");
        dto.setFecha(l.getFecha());
        dto.setMontoBruto(l.getMontoBruto());
        dto.setDescuentoIgv(l.getDescuentoIgv());
        dto.setDescuentoDetraccion(l.getDescuentoDetraccion());
        dto.setMontoNeto(l.getMontoNeto());
        dto.setReferencia(l.getReferencia());
        dto.setNotas(l.getNotas());
        dto.setFechaRegistro(l.getFechaRegistro());
        return dto;
    }
}
