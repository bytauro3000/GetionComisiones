package com.vendelote.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.vendelote.entity.Separacion;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.repository.SeparacionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Genera avisos (in-app) para las separaciones PROPIAS que vencen en 3 y 1 días.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificacionJob {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SeparacionRepository separacionRepository;
    private final NotificacionService notificacionService;

    @Scheduled(cron = "${app.notificaciones.cron:0 0 8 * * *}")
    public void avisarSeparacionesPorVencer() {
        LocalDate hoy = LocalDate.now();
        int creadas = 0;
        for (int dias : new int[] { 3, 1, 0 }) {
            LocalDate fecha = hoy.plusDays(dias);
            List<Separacion> separaciones = separacionRepository
                    .findByEstadoAndAjenaFalseAndFechaVence(EstadoSeparacion.RESERVADA, fecha);
            for (Separacion sep : separaciones) {
                String clave = "SEP:" + dias + ":" + sep.getId() + ":" + fecha;
                String detalle = sep.getLotes().stream()
                        .map(l -> "Mz." + l.getManzana() + " Lt." + l.getNumero())
                        .collect(Collectors.joining(", "));
                String cuando = dias == 0 ? "hoy" : "en " + dias + " día(s)";
                String mensaje = "La separación " + sep.getNumero() + " (" + detalle + ") vence "
                        + cuando + " (" + fecha.format(FMT) + ").";
                notificacionService.crear(sep.getIdVendedor(),
                        "SEPARACION_POR_VENCER", "Separación por vencer", mensaje,
                        sep.getId(), clave);
                creadas++;
            }
        }
        if (creadas > 0) {
            log.info("Avisos de separaciones evaluados: {} (se omiten duplicados)", creadas);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alIniciar() {
        avisarSeparacionesPorVencer();
    }
}
