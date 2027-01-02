package com.vendelote.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.vendelote.exception.NegocioException;

import lombok.RequiredArgsConstructor;

/**
 * Almacenamiento de archivos de entidades (documentos PDF, QR de pago).
 * Usa Cloudinary si está configurado; si no, cae al disco local en la misma
 * carpeta de subidas que los planos. Las rutas guardadas bastan para leer o
 * eliminar el archivo después.
 */
@Service
@RequiredArgsConstructor
public class ArchivoStorageService {

    private final CloudinaryService cloudinaryService;

    @Value("${app.uploads.dir:uploads/planos}")
    private String uploadsDir;

    /** Guarda los bytes y devuelve la URL de Cloudinary o el nombre local. */
    public String guardar(byte[] bytes, String contentType, String carpeta, String extension) {
        if (cloudinaryService.disponible()) {
            String publicId = UUID.randomUUID().toString().replace("-", "") + "_" + extension;
            return cloudinaryService.subir(bytes, contentType, carpeta, publicId);
        }
        String nombre = UUID.randomUUID() + "." + extension;
        Path destino = Paths.get(uploadsDir, nombre);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, bytes);
        } catch (IOException e) {
            throw new NegocioException("No se pudo guardar el archivo");
        }
        return nombre;
    }

    /** Lee los bytes; devuelve null si el archivo ya no está disponible. */
    public byte[] leer(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return null;
        }
        if (ruta.startsWith("http")) {
            try {
                return cloudinaryService.descargar(ruta);
            } catch (Exception e) {
                return null;
            }
        }
        Path archivo = Paths.get(uploadsDir, ruta);
        if (!Files.exists(archivo)) {
            return null;
        }
        try {
            return Files.readAllBytes(archivo);
        } catch (IOException e) {
            return null;
        }
    }

    public void eliminar(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return;
        }
        if (ruta.startsWith("http")) {
            cloudinaryService.eliminarPorUrl(ruta);
            return;
        }
        try {
            Files.deleteIfExists(Paths.get(uploadsDir, ruta));
        } catch (IOException ignored) {
            // el archivo viejo no bloquea la operación
        }
    }

    public static String extension(String nombre) {
        if (nombre == null || !nombre.contains(".")) {
            return "";
        }
        return nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    public static String contentTypePdf() {
        return "application/pdf";
    }

    public static String contentTypeImagen(String ruta) {
        return switch (extension(ruta)) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "pdf" -> "application/pdf";
            default -> "application/octet-stream";
        };
    }
}
