package com.vendelote.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.net.URLConnection;
import java.util.Base64;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.vendelote.entity.Cliente;
import com.vendelote.entity.Proforma;
import com.vendelote.entity.ProformaDetalle;
import com.vendelote.entity.Usuario;
import com.vendelote.exception.NegocioException;
import com.vendelote.entity.ProformaPlano;
import com.vendelote.repository.ClienteRepository;
import com.vendelote.repository.ProformaPlanoRepository;
import com.vendelote.repository.UsuarioRepository;

import lombok.RequiredArgsConstructor;

/**
 * Genera el PDF de una proforma (OpenPDF). Layout limpio y profesional:
 * encabezado del vendedor, datos del cliente, lotes agrupados por empresa/
 * programa y observaciones.
 */
@Service
@RequiredArgsConstructor
public class ProformaPdfService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern LOTE_PATTERN =
            Pattern.compile("Mz\\.?\\s*([^·]+?)\\s*·\\s*N[°º]?\\s*(\\S+)");
    private static final Color NAVY = new Color(11, 59, 130);
    private static final Color LIME = new Color(120, 190, 32);
    private static final Color LIME_SOFT = new Color(235, 247, 220);
    private static final Color SURFACE = new Color(248, 250, 252);
    private static final Color SURFACE_BLUE = new Color(239, 246, 255);
    private static final Color BORDER = new Color(226, 232, 240);
    private static final Color BORDER_STRONG = new Color(203, 213, 225);
    private static final Color TEXT = new Color(30, 41, 59);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final float CARD_GAP = 64f;
    private static final int PLANO_MAX_W = 3000;
    private static final int PLANO_MAX_H = 3000;
    private static final float PLANO_JPEG_QUALITY = 0.85f;
    private static final long CACHE_TTL_MS = 30 * 60 * 1000L;
    private static final Map<String, PdfCache> PDF_CACHE = new ConcurrentHashMap<>();
    private static final DecimalFormat MONEY;

    static {
        DecimalFormatSymbols s = new DecimalFormatSymbols(Locale.US);
        s.setGroupingSeparator(',');
        s.setDecimalSeparator('.');
        MONEY = new DecimalFormat("#,##0.00", s);
    }

    private static volatile byte[] fondoCache;

    @Value("${proforma.pdf.fondo-url:}")
    private String fondoUrl;

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final ProformaPlanoRepository proformaPlanoRepository;

    public byte[] generar(Proforma p) {
        Integer idV = p.getIdVendedor();
        // El asesor que firma es el vendedor asociado si la proforma se le atribuye;
        // si no, el vendedor jefe (tenant).
        Integer idAsesor = p.getIdVendedorAsociado() != null
                ? p.getIdVendedorAsociado() : idV;
        Usuario vendedor = usuarioRepository.findById(idAsesor).orElse(null);
        Cliente cliente = p.getIdCliente() != null
                ? clienteRepository.findByIdAndIdVendedor(p.getIdCliente(), idV).orElse(null)
                : null;

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 190, 100);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            int[] paginaSinFondo = { -1 };
            configurarFondo(writer, paginaSinFondo);
            doc.open();

            BigDecimal tipoCambio = p.getTipoCambio();
            Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Font.NORMAL, NAVY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Font.NORMAL, TEXT);
            Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9, Font.NORMAL, TEXT);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, MUTED);
            Font header = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Font.NORMAL, TEXT);
            Font loteFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Font.NORMAL, NAVY);
            Font money = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Font.NORMAL, NAVY);
            Font tiny = FontFactory.getFont(FontFactory.HELVETICA, 7, Font.NORMAL, MUTED);
            Font cardLabel = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Font.NORMAL, NAVY);
            Font cardName = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Font.NORMAL, NAVY);
            Font projectFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Font.NORMAL, NAVY);
            Font legalFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, MUTED);
            Font emailFont = FontFactory.getFont(FontFactory.HELVETICA, 6.5f, Font.NORMAL, MUTED);

            boolean conCliente = tieneDatosCliente(cliente);
            float infoWidth = doc.getPageSize().getWidth() - doc.leftMargin() - doc.rightMargin();
            float infoCardWidth = (infoWidth - CARD_GAP * 2) / 3;
            PdfPTable info = new PdfPTable(new float[] { infoCardWidth, CARD_GAP, infoCardWidth, CARD_GAP, infoCardWidth });
            info.setWidthPercentage(100);

            PdfPCell asesor = new PdfPCell();
            asesor.setBorder(0);
            asesor.setPadding(8);
            asesor.setVerticalAlignment(Element.ALIGN_TOP);
            asesor.addElement(new Paragraph("ASESOR / VENDEDOR", cardLabel));
            asesor.addElement(new Paragraph(nombreVendedor(vendedor), cardName));
            asesor.addElement(new Paragraph("DNI: " + documentoVendedor(vendedor), small));
            asesor.addElement(new Paragraph("Celular: " + telefonoVendedor(vendedor), small));
            asesor.addElement(new Paragraph("Correo: " + correoVendedor(vendedor), emailFont));
            info.addCell(asesor);

            PdfPCell espacio = new PdfPCell();
            espacio.setBorder(0);
            info.addCell(espacio);

            if (conCliente) {
                PdfPCell clienteCell = new PdfPCell();
                clienteCell.setBorder(0);
                clienteCell.setPadding(8);
                clienteCell.setVerticalAlignment(Element.ALIGN_BOTTOM);
                clienteCell.addElement(new Paragraph("DATOS DEL CLIENTE", cardLabel));
                clienteCell.addElement(new Paragraph(nombreCliente(cliente), cardName));
                clienteCell.addElement(new Paragraph(
                        "Documento: " + (cliente.getNumDocumento() != null
                                ? cliente.getNumDocumento() : "—"), small));
                clienteCell.addElement(new Paragraph(
                        "Celular: " + (cliente.getTelefono() != null
                                ? cliente.getTelefono() : "—"), small));
                info.addCell(clienteCell);

                PdfPCell espacio2 = new PdfPCell();
                espacio2.setBorder(0);
                info.addCell(espacio2);
            } else {
                PdfPCell vacio = new PdfPCell();
                vacio.setBorder(0);
                info.addCell(vacio);
                PdfPCell espacio2 = new PdfPCell();
                espacio2.setBorder(0);
                info.addCell(espacio2);
            }

            PdfPCell pdfCell = new PdfPCell();
            pdfCell.setBorder(0);
            pdfCell.setPadding(8);
            pdfCell.setVerticalAlignment(Element.ALIGN_TOP);
            Paragraph pdfLabel = new Paragraph("PROFORMA", cardLabel);
            pdfLabel.setAlignment(Element.ALIGN_LEFT);
            pdfCell.addElement(pdfLabel);
            Paragraph pdfNumero = new Paragraph(p.getNumero() != null ? p.getNumero() : "", h2);
            pdfNumero.setAlignment(Element.ALIGN_LEFT);
            pdfCell.addElement(pdfNumero);
            Paragraph pdfFecha = new Paragraph(
                    "Fecha: " + (p.getFecha() != null ? p.getFecha().format(FECHA) : "—"), small);
            pdfFecha.setAlignment(Element.ALIGN_LEFT);
            pdfCell.addElement(pdfFecha);
            Paragraph pdfEstado = new Paragraph("Estado: " + p.getEstado(), small);
            pdfEstado.setAlignment(Element.ALIGN_LEFT);
            pdfCell.addElement(pdfEstado);
            Paragraph pdfTc = new Paragraph("Tipo de cambio: "
                    + (tipoCambio != null ? "S/ " + MONEY.format(tipoCambio) : "—"), small);
            pdfTc.setAlignment(Element.ALIGN_LEFT);
            pdfCell.addElement(pdfTc);
            info.addCell(pdfCell);

            float infoY = writer.getVerticalPosition(true);
            float infoAlto = info.getTotalHeight();
            dibujarTarjetasInfo(writer, doc, infoY, infoAlto, conCliente);
            doc.add(info);
            dibujarBordeTarjetasInfo(writer, doc, infoY, infoAlto, conCliente);

            // ── Tabla de lotes agrupada por empresa/programa ────────────────
            Map<String, List<ProformaDetalle>> grupos = agrupar(p.getDetalles());
            PdfPTable tabla = new PdfPTable(new float[] { 0.68f, 0.42f, 0.88f, 0.78f, 0.56f, 0.88f });
            tabla.setWidthPercentage(100);

            for (Map.Entry<String, List<ProformaDetalle>> g : grupos.entrySet()) {
                PdfPCell grupo = new PdfPCell(new Phrase(g.getKey(), projectFont));
                grupo.setColspan(6);
                grupo.setPadding(5);
                grupo.setBackgroundColor(LIME_SOFT);
                grupo.setBorder(PdfPCell.BOTTOM);
                grupo.setBorderColor(LIME);
                grupo.setBorderWidth(1.2f);
                grupo.setVerticalAlignment(Element.ALIGN_MIDDLE);
                tabla.addCell(grupo);

                cabecera(tabla, "Lote", Element.ALIGN_CENTER, header);
                cabecera(tabla, "Área", Element.ALIGN_CENTER, header);
                cabecera(tabla, "Costo Total", Element.ALIGN_CENTER, header);
                cabecera(tabla, "Inicial", Element.ALIGN_CENTER, header);
                cabecera(tabla, "N° Letras", Element.ALIGN_CENTER, header);
                cabecera(tabla, "Monto Letra", Element.ALIGN_CENTER, header);

                for (ProformaDetalle d : g.getValue()) {
                    BigDecimal precio = d.getPrecioUnitario() != null
                            ? d.getPrecioUnitario() : BigDecimal.ZERO;
                    BigDecimal inicial = d.getInicial() != null ? d.getInicial() : BigDecimal.ZERO;
                    int cuotas = d.getNumCuotas() != null ? d.getNumCuotas() : 0;
                    BigDecimal saldo = precio.subtract(inicial).max(BigDecimal.ZERO);
                    BigDecimal cuota = cuotas > 0
                            ? saldo.divide(BigDecimal.valueOf(cuotas), 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;

                    tabla.addCell(celda(loteTexto(d), Element.ALIGN_CENTER, loteFont));
                    tabla.addCell(celda(d.getAreaM2() != null ? MONEY.format(d.getAreaM2()) + " m²" : "—",
                            Element.ALIGN_CENTER, normal));
                    tabla.addCell(celdaMonto(precio, tipoCambio, money, tiny));
                    tabla.addCell(celdaMonto(inicial, tipoCambio, money, tiny));
                    tabla.addCell(celdaLetras(cuotas, money, tiny));
                    tabla.addCell(celdaMonto(cuota, tipoCambio, money, tiny));
                }
            }

            float tablaY = writer.getVerticalPosition(true);
            float tablaAlto = tabla.getTotalHeight();
            dibujarFondoTabla(writer, doc, tablaY, tablaAlto);
            doc.add(tabla);
            float bordeY = writer.getVerticalPosition(true) + tablaAlto;
            dibujarBordeTabla(writer, doc, bordeY, tablaAlto);
            Paragraph legal = new Paragraph(
                    "Tipo de cambio referencial: "
                            + (tipoCambio != null ? "S/ " + MONEY.format(tipoCambio) : "—")
                            + " por US$. Precios y disponibilidad sujetos a variación sin previo aviso.",
                    legalFont);
            legal.setSpacingBefore(8);
            doc.add(legal);

            if (p.getObservaciones() != null && !p.getObservaciones().isBlank()) {
                doc.add(new Paragraph("OBSERVACIONES", bold));
                doc.add(new Paragraph(p.getObservaciones(), normal));
            }

            String planoImagen = proformaPlanoRepository.findById(p.getId())
                    .map(ProformaPlano::getImagen).orElse(null);
            if (planoImagen != null && !planoImagen.isBlank()) {
                agregarPaginaPlano(doc, writer, planoImagen, paginaSinFondo);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("No se pudo generar el PDF de la proforma");
        }
    }

    public byte[] generarCacheado(Proforma p) {
        String token = p != null ? p.getPublicToken() : null;
        if (token == null || token.isBlank()) {
            return generar(p);
        }
        long ahora = System.currentTimeMillis();
        PdfCache cache = PDF_CACHE.get(token);
        if (cache != null && cache.expira() > ahora) {
            return cache.bytes();
        }
        byte[] pdf = generar(p);
        if (PDF_CACHE.size() > 150) {
            PDF_CACHE.clear();
        }
        PDF_CACHE.put(token, new PdfCache(pdf, ahora + CACHE_TTL_MS, nombrePdf(p)));
        return pdf;
    }

    public byte[] obtenerPdfCacheado(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        PdfCache cache = PDF_CACHE.get(token.trim());
        if (cache == null || cache.expira() <= System.currentTimeMillis()) {
            return null;
        }
        return cache.bytes();
    }

    public String nombrePdfCacheado(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        PdfCache cache = PDF_CACHE.get(token.trim());
        if (cache == null || cache.expira() <= System.currentTimeMillis()) {
            return null;
        }
        return cache.nombre();
    }

    private String nombrePdf(Proforma p) {
        String numero = p.getNumero() != null
                ? p.getNumero()
                : (p.getId() != null ? String.valueOf(p.getId()) : "doc");
        return "Proforma-" + numero + ".pdf";
    }

    public void invalidarCache(Proforma p) {
        if (p != null && p.getPublicToken() != null) {
            PDF_CACHE.remove(p.getPublicToken());
        }
    }

    public void precalentar(Proforma p) {
        if (p == null || p.getId() == null) {
            return;
        }
        try {
            generarCacheado(p);
        } catch (Exception ignored) {
        }
    }

    private record PdfCache(byte[] bytes, long expira, String nombre) {
    }

    private void dibujarTarjetasInfo(PdfWriter writer, Document doc,
                                     float y, float height, boolean conCliente) {
        if (height <= 0) {
            return;
        }
        float width = doc.getPageSize().getWidth() - doc.leftMargin() - doc.rightMargin();
        float cardWidth = (width - CARD_GAP * 2) / 3;
        float x1 = doc.leftMargin();
        float x2 = x1 + cardWidth + CARD_GAP;
        float x3 = x2 + cardWidth + CARD_GAP;
        PdfContentByte cb = writer.getDirectContentUnder();
        cb.saveState();
        cb.setColorFill(SURFACE);
        cb.roundRectangle(x1, y - height, cardWidth, height, 8f);
        cb.fill();
        if (conCliente) {
            cb.roundRectangle(x2, y - height, cardWidth, height, 8f);
            cb.fill();
        }
        cb.roundRectangle(x3, y - height, cardWidth, height, 8f);
        cb.fill();
        cb.restoreState();
    }

    private void dibujarBordeTarjetasInfo(PdfWriter writer, Document doc,
                                         float y, float height, boolean conCliente) {
        if (height <= 0) {
            return;
        }
        float width = doc.getPageSize().getWidth() - doc.leftMargin() - doc.rightMargin();
        float cardWidth = (width - CARD_GAP * 2) / 3;
        float x1 = doc.leftMargin();
        float x2 = x1 + cardWidth + CARD_GAP;
        float x3 = x2 + cardWidth + CARD_GAP;
        PdfContentByte cb = writer.getDirectContent();
        cb.saveState();
        cb.setColorStroke(BORDER);
        cb.setLineWidth(0.8f);
        cb.roundRectangle(x1, y - height, cardWidth, height, 8f);
        cb.stroke();
        if (conCliente) {
            cb.roundRectangle(x2, y - height, cardWidth, height, 8f);
            cb.stroke();
        }
        cb.roundRectangle(x3, y - height, cardWidth, height, 8f);
        cb.stroke();
        cb.restoreState();
    }

    private void dibujarFondoTabla(PdfWriter writer, Document doc,
                                   float y, float height) {
        if (height <= 0) {
            return;
        }
        float x = doc.leftMargin();
        float width = doc.getPageSize().getWidth() - doc.leftMargin() - doc.rightMargin();
        PdfContentByte cb = writer.getDirectContentUnder();
        cb.saveState();
        cb.setColorFill(Color.WHITE);
        cb.roundRectangle(x, y - height, width, height, 9f);
        cb.fill();
        cb.restoreState();
    }

    private void dibujarBordeTabla(PdfWriter writer, Document doc,
                                   float y, float height) {
        if (height <= 0) {
            return;
        }
        float x = doc.leftMargin();
        float width = doc.getPageSize().getWidth() - doc.leftMargin() - doc.rightMargin();
        PdfContentByte cb = writer.getDirectContent();
        cb.saveState();
        cb.setColorStroke(BORDER_STRONG);
        cb.setLineWidth(0.8f);
        cb.roundRectangle(x, y - height, width, height, 9f);
        cb.stroke();
        cb.restoreState();
    }

    private void configurarFondo(PdfWriter writer, int[] paginaSinFondo) {
        byte[] data = fondoBytes();
        if (data == null) {
            return;
        }
        writer.setPageEvent(new PdfPageEventHelper() {
            @Override
            public void onStartPage(PdfWriter w, Document d) {
                try {
                    if (w.getPageNumber() == paginaSinFondo[0]) {
                        return;
                    }
                    Image image = Image.getInstance(data);
                    float pageWidth = d.getPageSize().getWidth();
                    float pageHeight = d.getPageSize().getHeight();
                    image.scaleToFit(pageWidth, pageHeight);
                    image.setAbsolutePosition(
                            (pageWidth - image.getScaledWidth()) / 2,
                            (pageHeight - image.getScaledHeight()) / 2);
                    w.getDirectContentUnder().addImage(image);
                } catch (Exception ignored) {
                }
            }
        });
    }

    /** Página 2 (o siguiente): plano con lotes cotizados, sin el fondo corporativo. */
    private void agregarPaginaPlano(Document doc, PdfWriter writer, String dataUrl,
                                    int[] paginaSinFondo) {
        byte[] data = decodificarImagen(dataUrl);
        if (data == null || data.length == 0) {
            return;
        }
        try {
            byte[] optimizado = optimizarPlano(data);
            Image image = Image.getInstance(optimizado != null && optimizado.length > 0 ? optimizado : data);
            paginaSinFondo[0] = writer.getPageNumber() + 1;
            doc.newPage();
            float pageWidth = doc.getPageSize().getWidth();
            float pageHeight = doc.getPageSize().getHeight();
            float margen = 24f;
            image.scaleToFit(pageWidth - margen * 2, pageHeight - margen * 2);
            image.setAbsolutePosition(
                    (pageWidth - image.getScaledWidth()) / 2,
                    (pageHeight - image.getScaledHeight()) / 2);
            writer.getDirectContent().addImage(image);
        } catch (Exception ignored) {
        }
    }

    private byte[] optimizarPlano(byte[] data) {
        if (data == null || data.length == 0) {
            return data;
        }
        try {
            int ancho;
            int alto;
            try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
                if (!readers.hasNext()) {
                    return data;
                }
                ImageReader reader = readers.next();
                try {
                    reader.setInput(iis, true, true);
                    ancho = reader.getWidth(0);
                    alto = reader.getHeight(0);
                } finally {
                    reader.dispose();
                }
            }
            double escala = Math.min(1.0,
                    Math.min((double) PLANO_MAX_W / ancho, (double) PLANO_MAX_H / alto));
            if (escala >= 0.9999) {
                return data;
            }
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(data));
            if (src == null) {
                return data;
            }
            int nuevoAncho = Math.max(1, (int) Math.round(ancho * escala));
            int nuevoAlto = Math.max(1, (int) Math.round(alto * escala));
            BufferedImage dst = new BufferedImage(nuevoAncho, nuevoAlto, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            try {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, nuevoAncho, nuevoAlto);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                g.drawImage(src, 0, 0, nuevoAncho, nuevoAlto, null);
            } finally {
                g.dispose();
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            try {
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(PLANO_JPEG_QUALITY);
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(salida)) {
                    writer.setOutput(ios);
                    writer.write(null, new IIOImage(dst, null, null), param);
                }
            } finally {
                writer.dispose();
            }
            byte[] resultado = salida.toByteArray();
            return resultado.length > 0 ? resultado : data;
        } catch (Throwable e) {
            return data;
        }
    }

    private byte[] decodificarImagen(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            return null;
        }
        String valor = dataUrl.trim();
        int coma = valor.indexOf(',');
        if (valor.startsWith("data:") && coma > 0) {
            valor = valor.substring(coma + 1);
        }
        try {
            return Base64.getDecoder().decode(valor);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private byte[] fondoBytes() {
        if (fondoUrl == null || fondoUrl.isBlank()) {
            return null;
        }
        byte[] cache = fondoCache;
        if (cache != null) {
            return cache;
        }
        synchronized (ProformaPdfService.class) {
            if (fondoCache != null) {
                return fondoCache;
            }
            try {
                URLConnection connection = new URL(fondoUrl).openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("User-Agent", "Closure/1.0");
                try (InputStream in = connection.getInputStream()) {
                    cache = in.readAllBytes();
                }
                if (cache.length > 0) {
                    fondoCache = cache;
                    return cache;
                }
            } catch (Exception ignored) {
            }
            return null;
        }
    }

    // ── Helpers de layout ─────────────────────────────────────────────────────

    private PdfPCell celdaMonto(BigDecimal valor, BigDecimal tipoCambio,
                                Font normal, Font small) {
        BigDecimal monto = valor != null ? valor : BigDecimal.ZERO;
        PdfPCell c = new PdfPCell();
        c.setBorder(PdfPCell.BOX);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.4f);
        c.setPadding(2.5f);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Paragraph usd = new Paragraph("$ " + money(monto), normal);
        usd.setAlignment(Element.ALIGN_CENTER);
        c.addElement(usd);
        Paragraph soles = new Paragraph(
                tipoCambio != null ? "S/ " + money(monto.multiply(tipoCambio)) : "S/ —",
                small);
        soles.setAlignment(Element.ALIGN_CENTER);
        c.addElement(soles);
        return c;
    }

    private String loteTexto(ProformaDetalle d) {
        String descripcion = d.getDescripcion();
        if (descripcion == null || descripcion.isBlank()) {
            return "—";
        }
        Matcher matcher = LOTE_PATTERN.matcher(descripcion);
        if (matcher.find()) {
            return "Mz. " + matcher.group(1).trim() + " - Lt. " + matcher.group(2).trim();
        }
        return descripcion;
    }

    private PdfPCell celdaLetras(int cuotas, Font valueFont, Font small) {
        PdfPCell c = new PdfPCell();
        c.setBorder(PdfPCell.BOX);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.4f);
        c.setPadding(2.5f);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Paragraph valor = new Paragraph(cuotas > 0 ? String.valueOf(cuotas) : "—", valueFont);
        valor.setAlignment(Element.ALIGN_CENTER);
        c.addElement(valor);
        Paragraph etiqueta = new Paragraph("letras", small);
        etiqueta.setAlignment(Element.ALIGN_CENTER);
        c.addElement(etiqueta);
        return c;
    }

    private PdfPCell celda(String texto, int align, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(texto, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setBorder(PdfPCell.BOX);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.4f);
        c.setPadding(2.5f);
        return c;
    }

    private void cabecera(PdfPTable t, String texto, int align, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(texto, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setBorder(PdfPCell.BOX);
        c.setBackgroundColor(SURFACE);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.4f);
        c.setBorderColorBottom(LIME);
        c.setBorderWidthBottom(1.5f);
        c.setPadding(4);
        t.addCell(c);
    }

    private Map<String, List<ProformaDetalle>> agrupar(List<ProformaDetalle> detalles) {
        Map<String, List<ProformaDetalle>> mapa = new LinkedHashMap<>();
        if (detalles == null) {
            return mapa;
        }
        for (ProformaDetalle d : detalles) {
            String emp = d.getEmpresaNombre() != null ? d.getEmpresaNombre() : "Empresa";
            String proy = d.getProyecto() != null && !d.getProyecto().isBlank()
                    ? d.getProyecto() : "Programa";
            String clave = emp + " · " + proy;
            mapa.computeIfAbsent(clave, k -> new java.util.ArrayList<>()).add(d);
        }
        return mapa;
    }

    private String money(BigDecimal valor) {
        return valor == null ? "0.00" : MONEY.format(valor);
    }

    private String nombreVendedor(Usuario u) {
        if (u == null) {
            return "Vendedor";
        }
        return (u.getNombres() + (u.getApellidos() != null ? " " + u.getApellidos() : "")).trim();
    }

    private String documentoVendedor(Usuario u) {
        if (u == null) {
            return "—";
        }
        String numero = u.getNumDocumento();
        if ((numero == null || numero.isBlank())
                && u.getDni() != null && !u.getDni().isBlank()) {
            numero = u.getDni();
        }
        return numero == null || numero.isBlank() ? "—" : numero;
    }

    private String telefonoVendedor(Usuario u) {
        if (u == null || u.getTelefono() == null || u.getTelefono().isBlank()) {
            return "—";
        }
        return u.getTelefono();
    }

    private String correoVendedor(Usuario u) {
        if (u == null || u.getCorreo() == null || u.getCorreo().isBlank()) {
            return "—";
        }
        return u.getCorreo();
    }

    private boolean tieneDatosCliente(Cliente c) {
        if (c == null) {
            return false;
        }
        return !vacio(c.getNombres())
                || !vacio(c.getApellidos())
                || !vacio(c.getNumDocumento())
                || !vacio(c.getTelefono());
    }

    private boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    private String nombreCliente(Cliente c) {
        if (c == null) {
            return "Cliente";
        }
        return (c.getNombres() + (c.getApellidos() != null ? " " + c.getApellidos() : "")).trim();
    }
}
