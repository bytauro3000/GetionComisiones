package com.vendelote.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.entity.Lote;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.SeparacionLote;
import com.vendelote.enums.EstadoLote;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.SeparacionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Anula los recibos de separación vencidos y devuelve sus lotes a DISPONIBLE.
 * Tarea de sistema: opera sobre todos los tenants sin contexto de seguridad.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeparacionExpirationJob {

    private final SeparacionRepository separacionRepository;
    private final LoteRepository loteRepository;

    @Scheduled(cron = "${app.separaciones.expiracion-cron:0 30 0 * * *}")
    @Transactional
    public void liberarSeparacionesVencidas() {
        LocalDate hoy = LocalDate.now();
        List<Separacion> vencidas = separacionRepository
                .findByEstadoAndFechaVenceBefore(EstadoSeparacion.RESERVADA, hoy);

        if (vencidas.isEmpty()) {
            return;
        }

        for (Separacion separacion : vencidas) {
            for (SeparacionLote sl : separacion.getLotes()) {
                Lote lote = loteRepository.findById(sl.getIdLote()).orElse(null);
                if (lote != null && lote.getEstado() == EstadoLote.RESERVADO) {
                    lote.setEstado(EstadoLote.DISPONIBLE);
                    lote.setMotivoEstado(null);
                    loteRepository.save(lote);
                }
            }
            separacion.setEstado(EstadoSeparacion.ANULADA);
            separacionRepository.save(separacion);
        }

        log.info("Separaciones vencidas anuladas: {}", vencidas.size());
    }
}
