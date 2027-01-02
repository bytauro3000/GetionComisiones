package com.vendelote.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.vendelote.dto.EmpresaQrDTO;
import com.vendelote.entity.EmpresaQr;
import com.vendelote.exception.NegocioException;
import com.vendelote.repository.EmpresaQrRepository;
import com.vendelote.security.TenantContext;

import lombok.RequiredArgsConstructor;

/**
 * QR de pago (Plin / Yape) por empresa. Un QR por tipo; subir de nuevo
 * reemplaza la imagen y genera un token público nuevo para compartir.
 */
@Service
@RequiredArgsConstructor
public class EmpresaQrService {

    private static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final Set<String> EXTENSIONES = Set.of("jpg", "jpeg", "png", "webp");
    private static final String CARPETA_CLOUDINARY = "vendelote/qr";
    private static final Map<String, String> TIPOS = crearTipos();

    private final EmpresaQrRepository empresaQrRepository;
    private final ArchivoStorageService archivoStorage;

    private static Map<String, String> crearTipos() {
        Map<String, String> tipos = new LinkedHashMap<>();
        tipos.put("PLIN", "Plin");
        tipos.put("YAPE", "Yape");
        return Collections.unmodifiableMap(tipos);
    }

    @Transactional(readOnly = true)
    public List<EmpresaQrDTO> listar(Integer idEmpresa) {
        Integer idV = TenantContext.idVendedorRequerido();
        List<EmpresaQr> qrs = empresaQrRepository
                .findByIdVendedorAndIdEmpresaOrderByFechaRegistroDesc(idV, idEmpresa);
        Map<String, EmpresaQr> porTipo = new LinkedHashMap<>();
        for (EmpresaQr qr : qrs) {
            porTipo.putIfAbsent(qr.getTipo(), qr);
        }
        List<EmpresaQrDTO> resultado = new ArrayList<>();
        for (String tipo : TIPOS.keySet()) {
            EmpresaQr qr = porTipo.get(tipo);
            if (qr != null) {
                resultado.add(toDto(qr));
            }
        }
        return resultado;
    }

    @Transactional
    public EmpresaQrDTO subir(Integer idEmpresa, String tipo, MultipartFile archivo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(tipo);
        byte[] bytes = leerImagenValida(archivo);
        String extension = ArchivoStorageService.extension(archivo.getOriginalFilename());
        String contentType = ArchivoStorageService.contentTypeImagen("archivo." + extension);

        EmpresaQr existente = empresaQrRepository
                .findByIdVendedorAndIdEmpresaAndTipo(idV, idEmpresa, tipoNormalizado)
                .orElse(null);

        String ruta = archivoStorage.guardar(bytes, contentType, CARPETA_CLOUDINARY, extension);

        if (existente == null) {
            existente = new EmpresaQr();
            existente.setIdVendedor(idV);
            existente.setIdEmpresa(idEmpresa);
            existente.setTipo(tipoNormalizado);
        } else {
            archivoStorage.eliminar(existente.getRuta());
        }
        existente.setRuta(ruta);
        existente.setPublicToken(UUID.randomUUID().toString());
        existente.setFechaRegistro(LocalDateTime.now());
        EmpresaQr guardado = empresaQrRepository.save(existente);
        return toDto(guardado);
    }

    /** Imagen del QR para el dueño autenticado. */
    @Transactional(readOnly = true)
    public Optional<QrRecurso> recurso(Integer idEmpresa, String tipo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(tipo);
        return empresaQrRepository
                .findByIdVendedorAndIdEmpresaAndTipo(idV, idEmpresa, tipoNormalizado)
                .flatMap(this::aRecurso);
    }

    /** Imagen del QR para el enlace público (sin autenticación). */
    @Transactional(readOnly = true)
    public Optional<QrRecurso> recursoPublico(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return empresaQrRepository.findByPublicToken(token).flatMap(this::aRecurso);
    }

    @Transactional
    public void eliminar(Integer idEmpresa, String tipo) {
        Integer idV = TenantContext.idVendedorRequerido();
        String tipoNormalizado = normalizarTipo(tipo);
        empresaQrRepository
                .findByIdVendedorAndIdEmpresaAndTipo(idV, idEmpresa, tipoNormalizado)
                .ifPresent(qr -> {
                    archivoStorage.eliminar(qr.getRuta());
                    empresaQrRepository.delete(qr);
                });
    }

    @Transactional
    public void eliminarTodos(Integer idEmpresa) {
        Integer idV = TenantContext.idVendedorRequerido();
        List<EmpresaQr> qrs = empresaQrRepository
                .findByIdVendedorAndIdEmpresaOrderByFechaRegistroDesc(idV, idEmpresa);
        for (EmpresaQr qr : qrs) {
            archivoStorage.eliminar(qr.getRuta());
        }
        empresaQrRepository.deleteAll(qrs);
    }

    private Optional<QrRecurso> aRecurso(EmpresaQr qr) {
        byte[] bytes = archivoStorage.leer(qr.getRuta());
        if (bytes == null || bytes.length == 0) {
            return Optional.empty();
        }
        return Optional.of(new QrRecurso(bytes, ArchivoStorageService.contentTypeImagen(qr.getRuta()), qr.getTipo()));
    }

    private byte[] leerImagenValida(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new NegocioException("Debe seleccionar una imagen para el QR");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new NegocioException("La imagen del QR no puede superar 5 MB");
        }
        String extension = ArchivoStorageService.extension(archivo.getOriginalFilename());
        if (!EXTENSIONES.contains(extension)) {
            throw new NegocioException("Formato no válido: use JPG, PNG o WebP");
        }
        try {
            return archivo.getBytes();
        } catch (IOException e) {
            throw new NegocioException("No se pudo leer la imagen del QR");
        }
    }

    private String normalizarTipo(String tipo) {
        String normalizado = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!TIPOS.containsKey(normalizado)) {
            throw new NegocioException("Tipo de QR no válido: use PLIN o YAPE");
        }
        return normalizado;
    }

    private EmpresaQrDTO toDto(EmpresaQr qr) {
        EmpresaQrDTO dto = new EmpresaQrDTO();
        dto.setId(qr.getId());
        dto.setTipo(qr.getTipo());
        dto.setEtiqueta(TIPOS.get(qr.getTipo()));
        dto.setPublicToken(qr.getPublicToken());
        dto.setFechaRegistro(qr.getFechaRegistro());
        return dto;
    }

    /** bytes + content-type + tipo (PLIN/YAPE). */
    public record QrRecurso(byte[] bytes, String contentType, String tipo) {
    }
}
