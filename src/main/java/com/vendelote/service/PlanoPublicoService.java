package com.vendelote.service;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vendelote.dto.LotePublicoDTO;
import com.vendelote.dto.PlanoPublicoDTO;
import com.vendelote.entity.Lote;
import com.vendelote.entity.Proyecto;
import com.vendelote.repository.LoteRepository;
import com.vendelote.repository.ProyectoRepository;

import lombok.RequiredArgsConstructor;

/**
 * Lectura pública del plano. Expone solo manzana, número, estado y programa
 * de los lotes VF/PV del vendedor dueño del token. No expone clientes, ventas,
 * identificadores internos ni precios/financiamiento.
 */
@Service
@RequiredArgsConstructor
public class PlanoPublicoService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final ProyectoRepository proyectoRepository;
    private final LoteRepository loteRepository;

    @Transactional(readOnly = true)
    public Optional<PlanoPublicoDTO> obtenerPorToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        return proyectoRepository.findByPlanoPublicToken(token.trim())
                .filter(this::vigente)
                .map(this::construir);
    }

    private boolean vigente(Proyecto proyecto) {
        return proyecto.getPlanoPublicExpira() != null
                && LocalDateTime.now(LIMA).isBefore(proyecto.getPlanoPublicExpira());
    }

    private PlanoPublicoDTO construir(Proyecto proyecto) {
        String programa = programaDesde(proyecto.getNombre());
        if (programa == null) {
            return null;
        }

        List<LotePublicoDTO> lotes = loteRepository
                .findByIdVendedorOrderByFechaRegistroDesc(proyecto.getIdVendedor())
                .stream()
                .map(this::aPublico)
                .filter(java.util.Objects::nonNull)
                .toList();

        return new PlanoPublicoDTO(proyecto.getNombre(), programa, lotes);
    }

    private LotePublicoDTO aPublico(Lote lote) {
        String programa = programaDesde(lote.getProyecto());
        if (programa == null || lote.getEstado() == null) {
            return null;
        }
        String estadoPublico = lote.getEstado() == com.vendelote.enums.EstadoLote.RESERVADO_JEFE
                ? "RESERVADO" : lote.getEstado().name();
        return new LotePublicoDTO(
                programa,
                lote.getProyecto(),
                lote.getManzana(),
                lote.getNumero(),
                estadoPublico
        );
    }

    private String programaDesde(String nombre) {
        if (nombre == null) {
            return null;
        }
        String n = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\bRESIDENCIAL\\b", "")
                .replaceAll("\\s+", " ")
                .trim();

        if (n.contains("VILLA FAMILIA")) {
            return "VF";
        }
        if (n.contains("PRUDENCIA")) {
            return "PV";
        }
        if (n.contains("VINA IMPERIAL")) {
            return "VI";
        }
        if (n.contains("VILLAS DE LA MOLINA") || n.contains("VILLA DE LA MOLINA")) {
            return "VM";
        }
        return null;
    }
}
