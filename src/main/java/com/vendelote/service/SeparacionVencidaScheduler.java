package com.vendelote.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.vendelote.entity.Lote;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.SeparacionLote;
import com.vendelote.enums.EstadoLote;
import com.vendelote.enums.EstadoSeparacion;
import com.vendelote.realtime.RealtimeWebSocketHandler;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.SeparacionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Libera los lotes de las separaciones cuyo plazo ya venció, marca el recibo
 * como VENCIDA y genera un aviso por cada lote liberado.
 * Tarea de sistema: opera sobre todos los tenants sin contexto de seguridad.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeparacionVencidaScheduler {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final SeparacionRepository separacionRepository;
    private final LoteRepository loteRepository;
    private final NotificacionService notificacionService;
    private final ClienteService clienteService;
    private final RealtimeWebSocketHandler realtimeHandler;

    @Scheduled(
            cron = "${app.separaciones.expiracion-cron:0 5 0 * * *}",
            zone = "America/Lima")
    @Transactional
    public void liberarSeparacionesVencidas() {
        LocalDate hoy = LocalDate.now(LIMA);
        List<Separacion> vencidas = separacionRepository
                .findByEstadoAndAjenaFalseAndFechaVenceBefore(
                        EstadoSeparacion.RESERVADA, hoy);

        if (vencidas.isEmpty()) {
            return;
        }

        List<String> mensajes = new ArrayList<>();
        for (Separacion separacion : vencidas) {
            for (SeparacionLote linea : separacion.getLotes()) {
                Lote lote = loteRepository.findById(linea.getIdLote()).orElse(null);
                if (lote == null || lote.getEstado() != EstadoLote.RESERVADO) {
                    continue;
                }

                lote.setEstado(EstadoLote.DISPONIBLE);
                lote.setMotivoEstado(null);
                lote.setFechaVinceSeparacion(null);
                lote.setMontoSeparacion(null);
                lote.setSeparacionAjena(false);
                lote.setClienteSeparacion(null);
                lote.setNotaSeparacion(null);
                loteRepository.save(lote);

                String programa = linea.getPrograma() != null
                        && !linea.getPrograma().isBlank()
                        ? linea.getPrograma()
                        : lote.getProyecto();
                String mensaje = "El lote Mz. " + linea.getManzana() + " Lt. "
                        + linea.getNumero() + " del programa " + programa
                        + " quedó disponible porque cumplió su plazo de separación.";
                mensajes.add(mensaje);

                notificacionService.crear(
                        separacion.getIdVendedor(),
                        "SEPARACION_VENCIDA",
                        "Lote disponible",
                        mensaje,
                        lote.getId(),
                        "SEP_VENCIDA:" + separacion.getId() + ":" + lote.getId());
            }

            separacion.setEstado(EstadoSeparacion.VENCIDA);
            separacionRepository.save(separacion);
            clienteService.archivarSiHuerfanoPorSeparacion(
                    separacion.getIdCliente(), separacion.getIdVendedor(), separacion.getId());
        }

        log.info("Separaciones vencidas procesadas: {} (lotes liberados: {})",
                vencidas.size(), mensajes.size());
        difundir(mensajes);
    }

    /** Publica el toast WebSocket solo después de confirmar la transacción. */
    private void difundir(List<String> mensajes) {
        if (mensajes.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            enviar(mensajes);
                        }
                    });
        } else {
            enviar(mensajes);
        }
    }

    private void enviar(List<String> mensajes) {
        for (String mensaje : mensajes) {
            realtimeHandler.broadcastUpdate("separacion", "vencida", mensaje);
        }
    }
}
