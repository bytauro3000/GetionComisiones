package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.FacturaApiRespuestaDTO;
import com.vendelote.dto.NotaCreditoCrearDTO;
import com.vendelote.dto.NotaCreditoListadoDTO;
import com.vendelote.entity.Comprobante;
import com.vendelote.entity.ComprobantePago;
import com.vendelote.entity.DetalleComprobante;
import com.vendelote.entity.Empresa;
import com.vendelote.entity.IntegracionSunat;
import com.vendelote.entity.NotaCredito;
import com.vendelote.enums.EstadoComprobante;
import com.vendelote.enums.TipoComprobante;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.ComprobantePagoRepository;
import com.vendelote.repository.ComprobanteRepository;
import com.vendelote.repository.DetalleComprobanteRepository;
import com.vendelote.repository.EmpresaRepository;
import com.vendelote.repository.NotaCreditoRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Notas de crédito (tipo 07) contra facturas aceptadas.
 * La factura original se conserva; solo pasa a ANULADA cuando la NC es
 * aceptada por SUNAT. La NC tiene su propio PDF y estado.
 */
@Service
@RequiredArgsConstructor
public class NotaCreditoService {

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal PORCENTAJE_IGV = new BigDecimal("18");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final NotaCreditoRepository notaCreditoRepository;
    private final ComprobanteRepository comprobanteRepository;
    private final ComprobantePagoRepository comprobantePagoRepository;
    private final DetalleComprobanteRepository detalleRepository;
    private final EmpresaRepository empresaRepository;
    private final IntegracionSunatService integracionService;
    private final SunatApiClient sunatApiClient;

    @Transactional(readOnly = true)
    public List<NotaCreditoListadoDTO> listar() {
        Integer idV = TenantContext.idVendedorRequerido();
        return notaCreditoRepository.findByIdVendedorOrderByFechaRegistroDesc(idV).stream()
                .map(this::aDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public NotaCreditoListadoDTO obtener(Integer id) {
        return aDTO(buscar(id));
    }

    @Transactional
    public NotaCreditoListadoDTO emitir(Integer idComprobante, NotaCreditoCrearDTO dto) {
        Integer idV = TenantContext.idVendedorRequerido();
        Comprobante factura = comprobanteRepository.findByIdAndIdVendedor(idComprobante, idV)
                .orElseThrow(() -> new NegocioException("Factura no encontrada"));
        if (factura.getTipo() != TipoComprobante.FACTURA) {
            throw new NegocioException("Solo se puede emitir nota de crédito contra una factura");
        }
        if (factura.getEstado() != EstadoComprobante.ACEPTADO) {
            throw new NegocioException("Solo se puede emitir nota de crédito contra una factura ACEPTADA");
        }
        if (factura.getSerie() == null || factura.getCorrelativo() == null
                || factura.getSerie().isBlank() || factura.getCorrelativo().isBlank()) {
            throw new NegocioException("La factura no tiene serie/correlativo para identificar el documento afectado");
        }
        if (notaCreditoRepository.existsByIdVendedorAndIdComprobanteAfectadoAndEstadoIn(
                idV, factura.getId(), List.of(EstadoComprobante.EN_PROCESO, EstadoComprobante.ACEPTADO))) {
            throw new NegocioException("La factura ya tiene una nota de crédito en proceso o aceptada");
        }

        String codMotivo = dto.getCodMotivo() == null || dto.getCodMotivo().isBlank()
                ? "01" : dto.getCodMotivo().trim();
        if (!codMotivo.matches("0[1-9]")) {
            throw new NegocioException("Código de motivo SUNAT no válido (Catálogo 09)");
        }
        String desMotivo = dto.getDesMotivo() == null ? "" : dto.getDesMotivo().trim();
        if (desMotivo.isBlank()) {
            throw new NegocioException("Indique la descripción del motivo de la nota de crédito");
        }
        if (desMotivo.length() > 250) {
            throw new NegocioException("La descripción del motivo no puede superar 250 caracteres");
        }

        Empresa empresa = empresaRepository.findByIdAndIdVendedor(factura.getIdEmpresa(), idV)
                .orElseThrow(() -> new NegocioException("Empresa de la factura no encontrada"));
        if (empresa.getRuc() == null || !empresa.getRuc().matches("\\d{11}")) {
            throw new NegocioException("La empresa debe tener un RUC válido (11 dígitos)");
        }
        IntegracionSunat config = integracionService.requerirParaEmitir();

        LocalDate fechaEmision = LocalDate.now(LIMA);
        String serieNc = serieNotaCredito(config);
        String urlBase = sunatApiClient.urlBase(config.getApiUrl());
        sunatApiClient.asegurarSerieNotaCredito(
                urlBase, config.getApiKey(), config.getApiSecret(), serieNc);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("serie", serieNc);
        payload.put("fecha_emision", fechaEmision.toString());
        payload.put("tipo_moneda", "USD");

        Map<String, Object> cliente = new LinkedHashMap<>();
        cliente.put("tipo_doc", "6");
        cliente.put("num_doc", empresa.getRuc());
        cliente.put("razon_social", empresa.getRazonSocial());
        String direccion = direccionCompleta(empresa);
        if (direccion != null) {
            cliente.put("direccion", direccion);
        }
        if (empresa.getCorreo() != null && !empresa.getCorreo().isBlank()) {
            cliente.put("email", empresa.getCorreo());
        }
        if (empresa.getTelefono() != null && !empresa.getTelefono().isBlank()) {
            cliente.put("telefono", empresa.getTelefono().split(",")[0].trim());
        }
        payload.put("cliente", cliente);

        payload.put("doc_afectado_tipo", "01");
        payload.put("doc_afectado_serie", factura.getSerie());
        payload.put("doc_afectado_correlativo", factura.getCorrelativo());
        payload.put("cod_motivo", codMotivo);
        payload.put("des_motivo", desMotivo);
        payload.put("items", itemsCredito(factura, idV, config, urlBase));

        FacturaApiRespuestaDTO respuesta = sunatApiClient.crearNotaCredito(
                urlBase,
                config.getApiKey(), config.getApiSecret(), payload);
        if (respuesta.getDatos() == null || respuesta.getDatos().getId() == null) {
            throw new NegocioException("api-sunat no devolvió el id de la nota de crédito");
        }

        NotaCredito nota = new NotaCredito();
        nota.setIdVendedor(idV);
        nota.setIdComprobanteAfectado(factura.getId());
        nota.setIdApiSunat(String.valueOf(respuesta.getDatos().getId()));
        nota.setSerie(respuesta.getDatos().getSerie() != null
                ? respuesta.getDatos().getSerie() : serieNc);
        nota.setCorrelativo(respuesta.getDatos().getCorrelativo());
        nota.setFechaEmision(fechaEmision);
        nota.setTotal(factura.getTotal().setScale(2, RoundingMode.HALF_UP));
        nota.setCodMotivo(codMotivo);
        nota.setDesMotivo(desMotivo);
        nota.setEstado(estadoDesdeSunat(respuesta.getEstadoSunat()));
        nota.setSunatCodigo(respuesta.getCodigoSunat());
        nota.setSunatDescripcion(respuesta.getDescripcionSunat());

        NotaCredito guardada = notaCreditoRepository.save(nota);
        if (guardada.getEstado() == EstadoComprobante.ACEPTADO) {
            marcarFacturaAnulada(factura, idV);
            liberarPagos(factura.getId(), idV);
        }
        return aDTO(guardada);
    }

    @Transactional
    public NotaCreditoListadoDTO sincronizar(Integer id) {
        NotaCredito nota = buscar(id);
        if (nota.getIdApiSunat() == null || nota.getIdApiSunat().isBlank()) {
            throw new NegocioException("La nota de crédito no fue emitida ante api-sunat");
        }
        IntegracionSunat config = integracionService.requerirParaEmitir();
        FacturaApiRespuestaDTO respuesta = sunatApiClient.obtenerNotaCredito(
                sunatApiClient.urlBase(config.getApiUrl()),
                config.getApiKey(), config.getApiSecret(),
                Integer.valueOf(nota.getIdApiSunat()));
        if (respuesta.getDatos() == null) {
            throw new NegocioException(respuesta.getMensaje() != null
                    ? respuesta.getMensaje() : "api-sunat no devolvió datos de la nota de crédito");
        }

        nota.setEstado(estadoDesdeSunat(respuesta.getEstadoSunat()));
        nota.setSunatCodigo(respuesta.getCodigoSunat());
        nota.setSunatDescripcion(respuesta.getDescripcionSunat());
        if (nota.getSerie() == null && respuesta.getDatos().getSerie() != null) {
            nota.setSerie(respuesta.getDatos().getSerie());
        }
        if (nota.getCorrelativo() == null && respuesta.getDatos().getCorrelativo() != null) {
            nota.setCorrelativo(respuesta.getDatos().getCorrelativo());
        }
        NotaCredito guardada = notaCreditoRepository.save(nota);

        if (guardada.getEstado() == EstadoComprobante.ACEPTADO) {
            Comprobante factura = comprobanteRepository
                    .findByIdAndIdVendedor(guardada.getIdComprobanteAfectado(), guardada.getIdVendedor())
                    .orElse(null);
            if (factura != null) {
                marcarFacturaAnulada(factura, guardada.getIdVendedor());
                liberarPagos(factura.getId(), guardada.getIdVendedor());
            }
        }
        return aDTO(guardada);
    }

    public byte[] descargarPdf(Integer id) {
        NotaCredito nota = buscar(id);
        if (nota.getIdApiSunat() == null || nota.getIdApiSunat().isBlank()) {
            throw new NegocioException("La nota de crédito no fue emitida ante api-sunat");
        }
        IntegracionSunat config = integracionService.requerirParaEmitir();
        return sunatApiClient.descargarPdfNotaCredito(
                sunatApiClient.urlBase(config.getApiUrl()),
                config.getApiKey(), config.getApiSecret(),
                Integer.valueOf(nota.getIdApiSunat()));
    }

    public String nombreArchivoPdf(NotaCredito nota) {
        return (nota.getSerie() != null ? nota.getSerie() : "FC01") + "-"
                + (nota.getCorrelativo() != null ? nota.getCorrelativo() : nota.getId()) + ".pdf";
    }

    public byte[] descargarXml(Integer id) {
        NotaCredito nota = buscar(id);
        if (nota.getIdApiSunat() == null || nota.getIdApiSunat().isBlank()) {
            throw new NegocioException("La nota de crédito no fue emitida ante api-sunat");
        }
        IntegracionSunat config = integracionService.requerirParaEmitir();
        return sunatApiClient.descargarXmlNotaCredito(
                sunatApiClient.urlBase(config.getApiUrl()),
                config.getApiKey(), config.getApiSecret(),
                Integer.valueOf(nota.getIdApiSunat()));
    }

    public String nombreArchivoXml(NotaCredito nota) {
        String serie = nota.getSerie() != null ? nota.getSerie() : "FC01";
        String correlativo = nota.getCorrelativo();
        if (correlativo == null || correlativo.isBlank()) {
            correlativo = String.valueOf(nota.getId());
        }
        try {
            correlativo = String.format("%06d", Integer.parseInt(correlativo.trim()));
        } catch (NumberFormatException ignored) {
            // Se conserva el correlativo tal cual si no es numérico.
        }
        return serie + "-" + correlativo + ".xml";
    }

    @Transactional(readOnly = true)
    public NotaCredito buscar(Integer id) {
        return notaCreditoRepository.findByIdAndIdVendedor(id, TenantContext.idVendedorRequerido())
                .orElseThrow(() -> new NegocioException("Nota de crédito no encontrada"));
    }

    // ── Internos ───────────────────────────────────────────────────────────────

    private List<Map<String, Object>> itemsCredito(Comprobante factura, Integer idV,
                                                   IntegracionSunat config, String urlBase) {
        List<DetalleComprobante> detalles = detalleRepository
                .findByIdComprobanteAndIdVendedorOrderByIdAsc(factura.getId(), idV);

        // Facturas anteriores a V36 no guardaron montoConIgv. En ese caso se
        // copian los ítems exactos de api-sunat para no cambiar el total por
        // redondeos de IGV (el total de la NC debe coincidir con la factura).
        boolean faltanSnapshots = detalles.isEmpty()
                || detalles.stream().anyMatch(d -> d.getMontoConIgv() == null);
        if (faltanSnapshots && factura.getIdApiSunat() != null && !factura.getIdApiSunat().isBlank()) {
            try {
                FacturaApiRespuestaDTO original = sunatApiClient.obtenerFactura(
                        urlBase, config.getApiKey(), config.getApiSecret(),
                        Integer.valueOf(factura.getIdApiSunat()));
                if (original.getDatos() != null && original.getDatos().getItems() != null
                        && !original.getDatos().getItems().isEmpty()) {
                    return itemsDesdeApi(original.getDatos().getItems());
                }
            } catch (Exception e) {
                // Si falla la consulta se usa la reconstrucción local.
            }
        }

        BigDecimal total = factura.getTotal().setScale(2, RoundingMode.HALF_UP);
        List<BigDecimal> precios = new ArrayList<>();

        if (detalles.isEmpty()) {
            precios.add(total);
            detalles = List.of();
        } else {
            for (DetalleComprobante detalle : detalles) {
                BigDecimal precio;
                if (detalle.getMontoConIgv() != null && detalle.getMontoConIgv().signum() > 0) {
                    precio = detalle.getMontoConIgv();
                } else {
                    precio = detalle.getMonto().multiply(PORCENTAJE_IGV.add(CIEN))
                            .divide(CIEN, 2, RoundingMode.HALF_UP);
                }
                precios.add(precio.setScale(2, RoundingMode.HALF_UP));
            }
            if (precios.size() == 1) {
                precios.set(0, total);
            } else {
                BigDecimal suma = precios.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal ultimo = precios.get(precios.size() - 1).add(total.subtract(suma));
                if (ultimo.signum() <= 0) {
                    throw new NegocioException("No se pudieron reconstruir los importes de la factura para la nota de crédito");
                }
                precios.set(precios.size() - 1, ultimo.setScale(2, RoundingMode.HALF_UP));
            }
        }

        List<Map<String, Object>> items = new ArrayList<>();
        int n = 1;
        for (int i = 0; i < precios.size(); i++) {
            String descripcion = detalles.isEmpty()
                    ? "ANULACION DE LA FACTURA " + factura.getSerie() + "-" + factura.getCorrelativo()
                    : detalles.get(i).getDescripcion();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("codigo", "C" + String.format("%03d", n++));
            item.put("descripcion", descripcion);
            item.put("unidad", "NIU");
            item.put("cantidad", 1);
            item.put("precio_unitario", precios.get(i));
            item.put("tip_afe_igv", "10");
            item.put("porcentaje_igv", 18);
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> itemsDesdeApi(List<FacturaApiRespuestaDTO.Item> items) {
        List<Map<String, Object>> resultado = new ArrayList<>();
        int n = 1;
        for (FacturaApiRespuestaDTO.Item item : items) {
            Map<String, Object> ncItem = new LinkedHashMap<>();
            ncItem.put("codigo", item.getCodigo() != null
                    ? item.getCodigo() : "C" + String.format("%03d", n));
            ncItem.put("descripcion", item.getDescripcion() != null
                    ? item.getDescripcion() : "ANULACION DE FACTURA");
            String unidad = item.getUnidad();
            ncItem.put("unidad", unidad == null || unidad.isBlank()
                    || "ZZ".equalsIgnoreCase(unidad) ? "NIU" : unidad);
            ncItem.put("cantidad", item.getCantidad() != null ? item.getCantidad() : BigDecimal.ONE);
            ncItem.put("precio_unitario", item.getPrecioUnitario());
            ncItem.put("tip_afe_igv", "10");
            ncItem.put("porcentaje_igv", 18);
            if (item.getValorUnitario() != null) {
                ncItem.put("mto_valor_unitario", item.getValorUnitario());
            }
            if (item.getTotal() != null && item.getIgv() != null) {
                BigDecimal valorVenta = item.getTotal().subtract(item.getIgv())
                        .setScale(2, RoundingMode.HALF_UP);
                ncItem.put("mto_valor_venta", valorVenta);
                ncItem.put("mto_base_igv", valorVenta);
                ncItem.put("igv", item.getIgv());
                ncItem.put("total_impuestos", item.getIgv());
            }
            resultado.add(ncItem);
            n++;
        }
        return resultado;
    }

    private void marcarFacturaAnulada(Comprobante factura, Integer idV) {
        if (factura.getEstado() != EstadoComprobante.ANULADO) {
            factura.setEstado(EstadoComprobante.ANULADO);
            comprobanteRepository.save(factura);
        }
    }

    private void liberarPagos(Integer idComprobante, Integer idV) {
        List<ComprobantePago> vinculos = comprobantePagoRepository
                .findByIdComprobanteAndIdVendedor(idComprobante, idV);
        boolean cambios = false;
        for (ComprobantePago vinculo : vinculos) {
            if (!vinculo.isLiberado()) {
                vinculo.setLiberado(true);
                cambios = true;
            }
        }
        if (cambios) {
            comprobantePagoRepository.saveAll(vinculos);
        }
    }

    private String serieNotaCredito(IntegracionSunat config) {
        String serieFactura = config.getSerieFactura();
        if (serieFactura != null && serieFactura.length() == 4) {
            return "FC" + serieFactura.substring(2);
        }
        return "FC01";
    }

    private EstadoComprobante estadoDesdeSunat(String sunatStatus) {
        if (sunatStatus == null) {
            return EstadoComprobante.EN_PROCESO;
        }
        return switch (sunatStatus.toLowerCase(Locale.ROOT)) {
            case "aceptado" -> EstadoComprobante.ACEPTADO;
            case "rechazado" -> EstadoComprobante.RECHAZADO;
            case "anulado" -> EstadoComprobante.ANULADO;
            default -> EstadoComprobante.EN_PROCESO;
        };
    }

    private String direccionCompleta(Empresa e) {
        List<String> partes = new ArrayList<>();
        if (e.getDireccion() != null && !e.getDireccion().isBlank()) {
            partes.add(e.getDireccion().trim());
        }
        for (String extra : new String[] { e.getDistrito(), e.getProvincia(), e.getDepartamento() }) {
            if (extra != null && !extra.isBlank()
                    && !partes.stream().anyMatch(p -> p.contains(extra.trim()))) {
                partes.add(extra.trim());
            }
        }
        return partes.isEmpty() ? null : String.join(" - ", partes);
    }

    private NotaCreditoListadoDTO aDTO(NotaCredito n) {
        return new NotaCreditoListadoDTO(
                n.getId(), n.getIdComprobanteAfectado(), n.getIdApiSunat(),
                n.getSerie(), n.getCorrelativo(), n.getFechaEmision(), n.getTotal(),
                n.getCodMotivo(), n.getDesMotivo(), n.getEstado().name(),
                n.getSunatCodigo(), n.getSunatDescripcion(), n.getFechaRegistro());
    }
}
