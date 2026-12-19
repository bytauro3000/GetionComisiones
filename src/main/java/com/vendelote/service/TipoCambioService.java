package com.vendelote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendelote.dto.TipoCambioDTO;
import com.vendelote.exception.NegocioException;

import lombok.RequiredArgsConstructor;

/**
 * Tipos de cambio SBS (S/ por US$) desde BCRPData.
 *
 * - PD04639PD = TC Sistema bancario SBS - Compra.
 * - PD04640PD = TC Sistema bancario SBS - Venta (se usa para detracciones).
 *
 * Se consulta a diario con caché de 6 horas y se conserva el último valor
 * válido. Para fechas pasadas se consulta la serie de venta hasta esa fecha.
 */
@Service
@RequiredArgsConstructor
public class TipoCambioService {

    private static final String SERIE_COMPRA = "PD04639PD";
    private static final String SERIE_VENTA = "PD04640PD";
    private static final long TTL_MS = 6L * 60L * 60L * 1000L;
    private static final String FUENTE = "BCRP - SBS";
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final ObjectMapper objectMapper;
    private final Object lock = new Object();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private volatile BigDecimal ultimoCompra;
    private volatile BigDecimal ultimoVenta;
    private volatile String fechaCompra;
    private volatile String fechaVenta;
    private volatile long actualizadoEn = 0L;

    public BigDecimal obtenerCompra() {
        return obtener().compra();
    }

    /**
     * Tipo de cambio venta SBS vigente para la fecha de emisión.
     * Si la fecha es hoy (o futura) usa el último publicado; si es una fecha
     * pasada, consulta la serie hasta esa fecha (el último día con valor).
     */
    public BigDecimal obtenerVenta(LocalDate fecha) {
        if (fecha == null || !fecha.isBefore(LocalDate.now(LIMA))) {
            return obtener().venta();
        }
        try {
            return consultarSerie(SERIE_VENTA, fecha.minusDays(14), fecha).valor();
        } catch (Exception e) {
            throw new NegocioException(
                    "No se pudo obtener el tipo de cambio venta SBS del BCRP para la fecha "
                            + fecha + ". Intente más tarde.");
        }
    }

    public TipoCambioDTO obtener() {
        if (vigente()) {
            return aDTO(FUENTE);
        }
        synchronized (lock) {
            if (vigente()) {
                return aDTO(FUENTE);
            }
            try {
                LocalDate hoy = LocalDate.now(LIMA);
                LocalDate desde = hoy.minusDays(14);
                TasaFecha compra = consultarSerie(SERIE_COMPRA, desde, hoy);
                TasaFecha venta = consultarSerie(SERIE_VENTA, desde, hoy);
                ultimoCompra = compra.valor();
                fechaCompra = compra.fecha();
                ultimoVenta = venta.valor();
                fechaVenta = venta.fecha();
                actualizadoEn = System.currentTimeMillis();
                return aDTO(FUENTE);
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
        return new TipoCambioDTO(ultimoCompra, ultimoVenta, fecha, fuente);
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
            return new TasaFecha(
                    new BigDecimal(valor).setScale(4, RoundingMode.HALF_UP),
                    periodo.path("name").asText(""));
        }
        throw new IllegalStateException("BCRP no devolvió tipo de cambio para " + serie);
    }

    private boolean vigente() {
        return ultimoCompra != null && ultimoVenta != null
                && (System.currentTimeMillis() - actualizadoEn) < TTL_MS;
    }

    private record TasaFecha(BigDecimal valor, String fecha) {
    }
}
