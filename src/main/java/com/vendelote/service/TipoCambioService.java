package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendelote.dto.TipoCambioDTO;
import com.vendelote.dto.TipoCambioVentaDTO;
import com.vendelote.exception.NegocioException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tipos de cambio SBS (S/ por US$) desde BCRPData.
 *
 * - PD04639PD = TC Sistema bancario SBS - Compra.
 * - PD04640PD = TC Sistema bancario SBS - Venta (se usa para detracciones).
 *
 * Se consulta a diario con caché de 6 horas y se conserva el último valor
 * válido. Para fechas pasadas se consulta la serie de venta hasta esa fecha.
 * Si el último día hábil esperado aún no está publicado, se pide confirmación
 * explícita antes de usar un tipo de cambio anterior.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TipoCambioService {

    private static final String SERIE_COMPRA = "PD04639PD";
    private static final String SERIE_VENTA = "PD04640PD";
    private static final String SUNAT_TC_URL =
            "https://e-consulta.sunat.gob.pe/cl-at-ittipcam/tcS01Alias/listarTipoCambio";
    private static final DateTimeFormatter SUNAT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final long TTL_MS = 6L * 60L * 60L * 1000L;
    private static final String FUENTE = "BCRP - SBS";
    private static final String FUENTE_SUNAT = "SUNAT - TC oficial";
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter FECHA_LIMA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ObjectMapper objectMapper;
    private final Object lock = new Object();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private volatile BigDecimal ultimoCompra;
    private volatile BigDecimal ultimoVenta;
    private volatile String fechaCompra;
    private volatile String fechaVenta;
    private volatile LocalDate fechaLocalCompra;
    private volatile LocalDate fechaLocalVenta;
    private volatile long actualizadoEn = 0L;
    private volatile String fuenteActual = FUENTE;

    public BigDecimal obtenerCompra() {
        return obtener().compra();
    }

    /**
     * Tipo de cambio venta SBS vigente para la fecha de emisión.
     * Si la fecha es hoy (o futura) usa el último publicado; si es una fecha
     * pasada, consulta la serie hasta esa fecha.
     */
    public BigDecimal obtenerVenta(LocalDate fecha) {
        return obtenerVenta(fecha, false);
    }

    /**
     * @param permitirDesactualizado true solo si el usuario confirmó usar el
     * último TC disponible cuando aún no se publica el del día esperado.
     */
    public BigDecimal obtenerVenta(LocalDate fecha, boolean permitirDesactualizado) {
        TipoCambioVentaDTO info = obtenerVentaInfo(fecha);
        if (info.requiereConfirmacion() && !permitirDesactualizado) {
            throw new NegocioException(
                    "El BCRP aún no tiene el cierre SBS del "
                            + info.fechaEsperada().format(FECHA_LIMA)
                            + ", que es el TC oficial SUNAT de la fecha de emisión (último disponible: "
                            + info.fechaVenta().format(FECHA_LIMA)
                            + " = S/ " + info.venta()
                            + "). Verifique SBS/SUNAT y reintente; para usar un TC verificado manualmente confirme la emisión.");
        }
        return info.venta();
    }

    /**
     * Información del TC venta para una fecha de emisión.
     *
     * El TC oficial que publica SUNAT para una fecha es el cierre SBS del día
     * hábil anterior (por eso la factura del 18/12 usa el cierre SBS del 17/12).
     * Si el cierre esperado aún no está cargado en BCRPData, se marca para
     * confirmación manual en lugar de usar en silencio un día más antiguo.
     */
    public TipoCambioVentaDTO obtenerVentaInfo(LocalDate fecha) {
        LocalDate fechaEval = fecha == null ? LocalDate.now(LIMA) : fecha;

        // Fuente principal: tabla oficial de SUNAT para la fecha exacta.
        // SUNAT ya aplica el cierre SBS del día hábil anterior y repite el
        // último valor en días sin publicación (fines de semana/feriados).
        try {
            TasaSunat tasasSunat = consultarTasasSunat(fechaEval);
            return new TipoCambioVentaDTO(
                    tasasSunat.venta(), fechaEval, fechaEval, false, FUENTE_SUNAT);
        } catch (Exception e) {
            log.warn("No se pudo leer el TC oficial SUNAT para {}: {}", fechaEval, e.getMessage());
        }

        // Respaldo: BCRPData (SBS) con el cierre del día hábil anterior.
        LocalDate fechaEsperada = diaHabilAnterior(fechaEval);
        TasaFecha tasa;
        try {
            tasa = consultarSerie(SERIE_VENTA, fechaEsperada.minusDays(14), fechaEsperada);
        } catch (Exception e) {
            throw new NegocioException(
                    "No se pudo obtener el tipo de cambio venta oficial para la fecha "
                            + fechaEval.format(FECHA_LIMA) + ". Intente más tarde.");
        }

        boolean requiereConfirmacion = tasa.fecha().isBefore(fechaEsperada);
        return new TipoCambioVentaDTO(
                tasa.valor(), tasa.fecha(), fechaEsperada, requiereConfirmacion, FUENTE);
    }

    /**
     * POST /tcS01Alias/listarTipoCambio: TC oficial SUNAT del día.
     * La tabla devuelve ambos códigos: C = compra y V = venta.
     */
    private TasaSunat consultarTasasSunat(LocalDate fecha) throws Exception {
        // SUNAT espera el mes en base 0 (0 = enero, 11 = diciembre).
        String body = "{\"anio\":" + fecha.getYear()
                + ",\"mes\":" + (fecha.getMonthValue() - 1)
                + ",\"token\":\"x\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(SUNAT_TC_URL))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                        + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .header("Referer", "https://e-consulta.sunat.gob.pe/cl-at-ittipcam/tcS01Alias")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = http.send(request,
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("SUNAT HTTP " + response.statusCode());
        }

        JsonNode rows = objectMapper.readTree(response.body());
        if (!rows.isArray()) {
            throw new IllegalStateException("SUNAT no devolvió el listado de tipo de cambio");
        }

        String fechaSunat = fecha.format(SUNAT_FECHA);
        BigDecimal compra = null;
        BigDecimal venta = null;
        for (JsonNode row : rows) {
            if (!fechaSunat.equals(row.path("fecPublica").asText(""))) {
                continue;
            }
            String codigo = row.path("codTipo").asText("");
            String valor = row.path("valTipo").asText("").replace(',', '.').trim();
            if (valor.isEmpty()) {
                continue;
            }
            BigDecimal tasa = new BigDecimal(valor).setScale(4, RoundingMode.HALF_UP);
            if ("C".equalsIgnoreCase(codigo)) {
                compra = tasa;
            } else if ("V".equalsIgnoreCase(codigo)) {
                venta = tasa;
            }
        }
        if (compra == null || venta == null) {
            throw new IllegalStateException("SUNAT no devolvió TC compra/venta del " + fechaSunat);
        }
        return new TasaSunat(compra, venta);
    }

    public TipoCambioDTO obtener() {
        if (vigente()) {
            return aDTO(fuenteActual);
        }
        synchronized (lock) {
            if (vigente()) {
                return aDTO(fuenteActual);
            }

            LocalDate hoy = LocalDate.now(LIMA);

            // Fuente principal: tabla oficial SUNAT (compra y venta).
            // En Hetzner BCRPData bloquea las consultas desde datacenter.
            try {
                TasaSunat sunat = consultarTasasSunat(hoy);
                ultimoCompra = sunat.compra();
                fechaCompra = hoy.format(FECHA_LIMA);
                fechaLocalCompra = hoy;
                ultimoVenta = sunat.venta();
                fechaVenta = hoy.format(FECHA_LIMA);
                fechaLocalVenta = hoy;
                actualizadoEn = System.currentTimeMillis();
                fuenteActual = FUENTE_SUNAT;
                return aDTO(fuenteActual);
            } catch (Exception e) {
                log.warn("No se pudo obtener TC SUNAT compra/venta para {}: {}", hoy, e.getMessage());
            }

            // Respaldo: BCRPData (SBS).
            try {
                LocalDate desde = hoy.minusDays(14);
                TasaFecha compra = consultarSerie(SERIE_COMPRA, desde, hoy);
                TasaFecha venta = consultarSerie(SERIE_VENTA, desde, hoy);
                ultimoCompra = compra.valor();
                fechaCompra = compra.fechaTexto();
                fechaLocalCompra = compra.fecha();
                ultimoVenta = venta.valor();
                fechaVenta = venta.fechaTexto();
                fechaLocalVenta = venta.fecha();
                actualizadoEn = System.currentTimeMillis();
                fuenteActual = FUENTE;
                return aDTO(fuenteActual);
            } catch (Exception e) {
                if (ultimoCompra != null && ultimoVenta != null) {
                    return aDTO(FUENTE + " (último disponible)");
                }
                throw new NegocioException(
                        "No se pudo obtener el tipo de cambio del BCRP. Intente más tarde.");
            }
        }
    }

    private TipoCambioDTO aDTO(String fuente) {
        String fecha = fechaVenta != null ? fechaVenta : fechaCompra;
        return new TipoCambioDTO(ultimoCompra, ultimoVenta, fecha, fuente, fechaLocalVenta);
    }

    private TasaFecha consultarSerie(String serie, LocalDate desde, LocalDate hasta) throws Exception {
        String url = "https://estadisticas.bcrp.gob.pe/estadisticas/series/api/"
                + serie + "/json/" + desde + "/" + hasta + "/esp";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(12))
                .GET()
                .build();
        HttpResponse<String> response = http.send(request,
                HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() >= 400) {
            throw new IllegalStateException("BCRP HTTP " + response.statusCode());
        }

        JsonNode periods = objectMapper.readTree(response.body()).path("periods");
        // Se recorren del más reciente al más antiguo y se toma el primer
        // valor numérico válido (los días sin dato vienen como "n.d.").
        for (int i = periods.size() - 1; i >= 0; i--) {
            JsonNode periodo = periods.get(i);
            JsonNode values = periodo.path("values");
            if (values.isEmpty()) {
                continue;
            }
            String valor = values.get(0).asText("").trim();
            if (valor.isEmpty() || "n.d.".equalsIgnoreCase(valor)) {
                continue;
            }
            String fechaTexto = periodo.path("name").asText("");
            LocalDate fecha = parseFechaBcrp(fechaTexto);
            if (fecha == null) {
                throw new IllegalStateException("Fecha BCRP no reconocida: " + fechaTexto);
            }
            return new TasaFecha(
                    new BigDecimal(valor).setScale(4, RoundingMode.HALF_UP),
                    fecha, fechaTexto);
        }
        throw new IllegalStateException("BCRP no devolvió tipo de cambio para " + serie);
    }

    /** BCRP devuelve fechas como "17.Dic.26". */
    private LocalDate parseFechaBcrp(String texto) {
        if (texto == null) {
            return null;
        }
        String[] partes = texto.trim().split("\\.");
        if (partes.length != 3) {
            return null;
        }
        String mes = partes[1].toLowerCase(Locale.ROOT);
        int numeroMes = switch (mes) {
            case "ene" -> 1;
            case "feb" -> 2;
            case "mar" -> 3;
            case "abr" -> 4;
            case "may" -> 5;
            case "jun" -> 6;
            case "jul" -> 7;
            case "ago" -> 8;
            case "set", "sep" -> 9;
            case "oct" -> 10;
            case "nov" -> 11;
            case "dic" -> 12;
            default -> -1;
        };
        if (numeroMes < 0) {
            return null;
        }
        try {
            int dia = Integer.parseInt(partes[0]);
            int anio = Integer.parseInt(partes[2]);
            if (anio < 100) {
                anio += 2000;
            }
            return LocalDate.of(anio, numeroMes, dia);
        } catch (Exception e) {
            return null;
        }
    }

    /** Fecha del cierre SBS que SUNAT usa como TC oficial de la fecha dada. */
    private LocalDate diaHabilAnterior(LocalDate fecha) {
        LocalDate dia = fecha.minusDays(1);
        while (dia.getDayOfWeek() == DayOfWeek.SATURDAY
                || dia.getDayOfWeek() == DayOfWeek.SUNDAY) {
            dia = dia.minusDays(1);
        }
        return dia;
    }

    private boolean vigente() {
        return ultimoCompra != null && ultimoVenta != null
                && (System.currentTimeMillis() - actualizadoEn) < TTL_MS;
    }

    private record TasaFecha(BigDecimal valor, LocalDate fecha, String fechaTexto) {
    }

    private record TasaSunat(BigDecimal compra, BigDecimal venta) {
    }
}
