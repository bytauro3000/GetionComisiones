package com.vendelote.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendelote.dto.TipoCambioDTO;
import com.vendelote.exception.NegocioException;

import lombok.RequiredArgsConstructor;

/**
 * Tipo de cambio de compra (S/ por US$) desde BCRPData.
 *
 * Serie PD04639PD = "Tipo de cambio - TC Sistema bancario SBS (S/ por US$) - Compra".
 * Se consulta a diario con caché de 6 horas y se conserva el último valor válido.
 */
@Service
@RequiredArgsConstructor
public class TipoCambioService {

    private static final String SERIES = "PD04639PD";
    private static final long TTL_MS = 6L * 60L * 60L * 1000L;
    private static final String FUENTE = "BCRP - SBS compra";

    private final ObjectMapper objectMapper;
    private final Object lock = new Object();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private volatile BigDecimal ultimo;
    private volatile String fechaUltimo;
    private volatile long actualizadoEn = 0L;

    public BigDecimal obtenerCompra() {
        return obtener().compra();
    }

    public TipoCambioDTO obtener() {
        if (vigente()) {
            return new TipoCambioDTO(ultimo, fechaUltimo, FUENTE);
        }
        synchronized (lock) {
            if (vigente()) {
                return new TipoCambioDTO(ultimo, fechaUltimo, FUENTE);
            }
            try {
                LocalDate hoy = LocalDate.now();
                LocalDate desde = hoy.minusDays(12);
                String url = "https://estadisticas.bcrp.gob.pe/estadisticas/series/api/"
                        + SERIES + "/json/" + desde + "/" + hoy + "/esp";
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
                    BigDecimal tasa = new BigDecimal(valor)
                            .setScale(4, java.math.RoundingMode.HALF_UP);
                    ultimo = tasa;
                    fechaUltimo = periodo.path("name").asText("");
                    actualizadoEn = System.currentTimeMillis();
                    return new TipoCambioDTO(tasa, fechaUltimo, FUENTE);
                }
                throw new IllegalStateException("BCRP no devolvió tipo de cambio");
            } catch (Exception e) {
                if (ultimo != null) {
                    return new TipoCambioDTO(ultimo, fechaUltimo, FUENTE + " (último disponible)");
                }
                throw new NegocioException(
                        "No se pudo obtener el tipo de cambio del BCRP. Intente más tarde.");
            }
        }
    }

    private boolean vigente() {
        return ultimo != null && (System.currentTimeMillis() - actualizadoEn) < TTL_MS;
    }
}
