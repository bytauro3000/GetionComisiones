package com.vendelote.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.vendelote.dto.DocumentoAdjuntoDTO;
import com.vendelote.entity.DocumentoAdjunto;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.DocumentoAdjuntoRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * Documentos PDF de empresas y proyectos: un archivo por tipo, subir de nuevo
 * reemplaza el anterior. Los archivos se guardan en Cloudinary o en disco.
 */
@Service
@RequiredArgsConstructor
public class DocumentoAdjuntoService {

    public static final String ENTIDAD_EMPRESA = "EMPRESA";
    public static final String ENTIDAD_PROYECTO = "PROYECTO";

    private static final long MAX_BYTES = 10L * 1024 * 1024; // 10 MB
    private static final String CARPETA_CLOUDINARY = "vendelote/documentos";

    private static final Map<String, Map<String, String>> TIPOS = crearTipos();

    private final DocumentoAdjuntoRepository documentoRepository;
    private final ArchivoStorageService archivoStorage;

    private static Map<String, Map<String, String>> crearTipos() {
        Map<String, Map<String, String>> entidades = new LinkedHashMap<>();

        Map<String, String> empresa = new LinkedHashMap<>();
        empresa.put("VIGENCIA_PODERES", "Vigencia de poderes");
        empresa.put("FICHA_RUC", "Ficha RUC");
        entidades.put(ENTIDAD_EMPRESA, Collections.unmodifiableMap(empresa));

        Map<String, String> proyecto = new LinkedHashMap<>();
        proyecto.put("COPIA_LITERAL", "Copia literal del proyecto");
        proyecto.put("MODELO_CONTRATO", "Modelo de contrato");
        proyecto.put("PLANO_VIAS", "Plano de vías");
        entidades.put(ENTIDAD_PROYECTO, Collections.unmodifiableMap(proyecto));

        return Collections.unmodifiableMap(entidades);
    }

    /** Metadatos de los documentos existentes, en el orden de los tipos. */
    @Transactional(readOnly = true)
    public List<DocumentoAdjuntoDTO> listar(String entidad, Integer idEntidad) {
        Integer idV = TenantContext.idVendedorRequerido();
        Map<String, String> tipos = tiposDe(entidad);
        List<DocumentoAdjunto> docs = documentoRepository
                .findByIdVendedorAndEntidadAndIdEntidad(idV, entidad, idEntidad);
        Map<String, DocumentoAdjunto> porTipo = new LinkedHashMap<>();
        for (DocumentoAdjunto doc : docs) {
            porTipo.putIfAbsent(doc.getTipo(), doc);
        }
        List<DocumentoAdjuntoDTO> resultado = new ArrayList<>();
        for (String tipo : tipos.keySet()) {
            DocumentoAdjunto doc = porTipo.get(tipo);
            if (doc != null) {
                resultado.add(toDto(doc, tipos.get(tipo)));
            }
        }
        return resultado;
    }

    @Transactional
    public DocumentoAdjuntoDTO subir(String entidad, Integer idEntidad, String tipo, MultipartFile archivo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(entidad, tipo);
        byte[] bytes = leerPdfValido(archivo);
        String nombreOriginal = nombreSeguro(archivo.getOriginalFilename(), tipoNormalizado);

        DocumentoAdjunto existente = documentoRepository
                .findByIdVendedorAndEntidadAndIdEntidadAndTipo(idV, entidad, idEntidad, tipoNormalizado)
                .orElse(null);

        String ruta = archivoStorage.guardar(bytes, ArchivoStorageService.contentTypePdf(),
                CARPETA_CLOUDINARY, "pdf");

        if (existente == null) {
            existente = new DocumentoAdjunto();
            existente.setIdVendedor(idV);
            existente.setEntidad(entidad);
            existente.setIdEntidad(idEntidad);
            existente.setTipo(tipoNormalizado);
        } else {
            archivoStorage.eliminar(existente.getRuta());
        }
        existente.setNombreArchivo(nombreOriginal);
        existente.setRuta(ruta);
        existente.setFechaRegistro(LocalDateTime.now());
        DocumentoAdjunto guardado = documentoRepository.save(existente);
        return toDto(guardado, tiposDe(entidad).get(tipoNormalizado));
    }

    @Transactional(readOnly = true)
    public Optional<ArchivoRecurso> recurso(String entidad, Integer idEntidad, String tipo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(entidad, tipo);
        return documentoRepository
                .findByIdVendedorAndEntidadAndIdEntidadAndTipo(idV, entidad, idEntidad, tipoNormalizado)
                .flatMap(doc -> {
                    byte[] bytes = archivoStorage.leer(doc.getRuta());
                    if (bytes == null || bytes.length == 0) {
                        return Optional.empty();
                    }
                    return Optional.of(new ArchivoRecurso(bytes, doc.getNombreArchivo()));
                });
    }

    @Transactional
    public void eliminar(String entidad, Integer idEntidad, String tipo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(entidad, tipo);
        documentoRepository
                .findByIdVendedorAndEntidadAndIdEntidadAndTipo(idV, entidad, idEntidad, tipoNormalizado)
                .ifPresent(doc -> {
                    archivoStorage.eliminar(doc.getRuta());
                    documentoRepository.delete(doc);
                });
    }

    /** Elimina todos los documentos de una entidad (al borrar la empresa/proyecto). */
    @Transactional
    public void eliminarTodos(String entidad, Integer idEntidad) {
        Integer idV = TenantContext.idVendedorRequerido();
        List<DocumentoAdjunto> docs = documentoRepository
                .findByIdVendedorAndEntidadAndIdEntidad(idV, entidad, idEntidad);
        for (DocumentoAdjunto doc : docs) {
            archivoStorage.eliminar(doc.getRuta());
        }
        documentoRepository.deleteAll(docs);
    }

    private byte[] leerPdfValido(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new NegocioException("Debe seleccionar un archivo PDF");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new NegocioException("El documento no puede superar 10 MB");
        }
        if (!"pdf".equals(ArchivoStorageService.extension(archivo.getOriginalFilename()))) {
            throw new NegocioException("Formato no válido: el documento debe ser un PDF");
        }
        try {
            byte[] bytes = archivo.getBytes();
            String cabecera = new String(bytes, 0, Math.min(bytes.length, 5), StandardCharsets.US_ASCII);
            if (!cabecera.startsWith("%PDF")) {
                throw new NegocioException("El archivo seleccionado no es un PDF válido");
            }
            return bytes;
        } catch (IOException e) {
            throw new NegocioException("No se pudo leer el archivo PDF");
        }
    }

    private Map<String, String> tiposDe(String entidad) {
        if (entidad == null) {
            throw new NegocioException("Entidad de documento no válida");
        }
        Map<String, String> tipos = TIPOS.get(entidad.toUpperCase(Locale.ROOT));
        if (tipos == null) {
            throw new NegocioException("Entidad de documento no válida");
        }
        return tipos;
    }

    private String normalizarTipo(String entidad, String tipo) {
        Map<String, String> tipos = tiposDe(entidad);
        String normalizado = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!tipos.containsKey(normalizado)) {
            throw new NegocioException("Tipo de documento no válido");
        }
        return normalizado;
    }

    private String nombreSeguro(String original, String tipo) {
        String nombre = original == null || original.isBlank() ? tipo + ".pdf" : original.trim();
        if (nombre.length() > 255) {
            nombre = nombre.substring(nombre.length() - 255);
        }
        return nombre.replace("\"", "").replace("\r", "").replace("\n", "");
    }

    private DocumentoAdjuntoDTO toDto(DocumentoAdjunto doc, String etiqueta) {
        DocumentoAdjuntoDTO dto = new DocumentoAdjuntoDTO();
        dto.setId(doc.getId());
        dto.setTipo(doc.getTipo());
        dto.setEtiqueta(etiqueta);
        dto.setNombreArchivo(doc.getNombreArchivo());
        dto.setFechaRegistro(doc.getFechaRegistro());
        return dto;
    }

    /** bytes + nombre original del PDF. */
    public record ArchivoRecurso(byte[] bytes, String nombreArchivo) {
    }
}
