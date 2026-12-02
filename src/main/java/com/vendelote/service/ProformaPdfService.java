package com.vendelote.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.net.URLConnection;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.vendelote.repository.ClienteRepository;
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

    public byte[] generar(Proforma p) {
        Integer idV = p.getIdVendedor();
        Usuario vendedor = usuarioRepository.findById(idV).orElse(null);
        Cliente cliente = p.getIdCliente() != null
                ? clienteRepository.findByIdAndIdVendedor(p.getIdCliente(), idV).orElse(null)
                : null;

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 190, 40);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            configurarFondo(writer);
            doc.open();

            BigDecimal tipoCambio = p.getTipoCambio();
            Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8);
            Font header = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font loteFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            Font money = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font tiny = FontFactory.getFont(FontFactory.HELVETICA, 7);

            PdfPTable head = new PdfPTable(new float[] { 1.4f, 1f });
            head.setWidthPercentage(100);

            PdfPCell izq = new PdfPCell();
            izq.setBorder(0);
            izq.addElement(new Paragraph("ASESOR / VENDEDOR", small));
            izq.addElement(new Paragraph(nombreVendedor(vendedor), h2));
            izq.addElement(new Paragraph(datosVendedor(vendedor), small));
            head.addCell(izq);

            PdfPCell der = new PdfPCell();
            der.setBorder(0);
            der.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Paragraph numero = new Paragraph(p.getNumero() != null ? p.getNumero() : "", bold);
            numero.setAlignment(Element.ALIGN_RIGHT);
            der.addElement(numero);
            Paragraph fecha = new Paragraph(
                    "Fecha: " + (p.getFecha() != null ? p.getFecha().format(FECHA) : "—"), small);
            fecha.setAlignment(Element.ALIGN_RIGHT);
            der.addElement(fecha);
            Paragraph estado = new Paragraph("Estado: " + p.getEstado(), small);
            estado.setAlignment(Element.ALIGN_RIGHT);
            der.addElement(estado);
            Paragraph tc = new Paragraph("Tipo de cambio: "
                    + (tipoCambio != null ? "S/ " + MONEY.format(tipoCambio) : "—"), small);
            tc.setAlignment(Element.ALIGN_RIGHT);
            der.addElement(tc);
            head.addCell(der);

            doc.add(head);
            doc.add(new Paragraph(" "));

            // ── Datos del cliente ────────────────────────────────────────────
            doc.add(new Paragraph("DATOS DEL CLIENTE", bold));
            doc.add(new Paragraph(
                    "Cliente: " + nombreCliente(cliente), normal));
            doc.add(new Paragraph(
                    "Documento: " + (cliente != null && cliente.getNumDocumento() != null
                            ? cliente.getNumDocumento() : "—")
                            + "     Teléfono: " + (cliente != null && cliente.getTelefono() != null
                            ? cliente.getTelefono() : "—"), normal));
            if (cliente != null && cliente.getCorreo() != null) {
                doc.add(new Paragraph("Correo: " + cliente.getCorreo(), normal));
            }
            doc.add(new Paragraph(" "));

            // ── Tabla de lotes agrupada por empresa/programa ────────────────
            Map<String, List<ProformaDetalle>> grupos = agrupar(p.getDetalles());
            PdfPTable tabla = new PdfPTable(new float[] { 0.68f, 0.42f, 0.88f, 0.78f, 0.56f, 0.88f });
            tabla.setWidthPercentage(100);

            for (Map.Entry<String, List<ProformaDetalle>> g : grupos.entrySet()) {
                PdfPCell grupo = new PdfPCell(new Phrase(g.getKey(), bold));
                grupo.setColspan(6);
                grupo.setPadding(5);
                grupo.setBorder(PdfPCell.BOX);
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
                    tabla.addCell(celda(d.getAreaM2() != null ? MONEY.format(d.getAreaM2()) : "—",
                            Element.ALIGN_CENTER, normal));
                    tabla.addCell(celdaMonto(precio, tipoCambio, money, tiny));
                    tabla.addCell(celdaMonto(inicial, tipoCambio, money, tiny));
                    tabla.addCell(celda(cuotas > 0 ? String.valueOf(cuotas) : "—",
                            Element.ALIGN_CENTER, normal));
                    tabla.addCell(celdaMonto(cuota, tipoCambio, money, tiny));
                }
            }

            float tablaY = writer.getVerticalPosition(true);
            float tablaAlto = tabla.getTotalHeight();
            dibujarFondoTabla(writer, doc, tablaY, tablaAlto);
            doc.add(tabla);
            float bordeY = writer.getVerticalPosition(true) + tablaAlto;
            dibujarBordeTabla(writer, doc, bordeY, tablaAlto);
            doc.add(new Paragraph(" "));

            if (p.getObservaciones() != null && !p.getObservaciones().isBlank()) {
                doc.add(new Paragraph("OBSERVACIONES", bold));
                doc.add(new Paragraph(p.getObservaciones(), normal));
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("No se pudo generar el PDF de la proforma");
        }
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
        cb.setColorStroke(new Color(71, 85, 105));
        cb.setLineWidth(0.5f);
        cb.roundRectangle(x, y - height, width, height, 9f);
        cb.stroke();
        cb.restoreState();
    }

    private void configurarFondo(PdfWriter writer) {
        byte[] data = fondoBytes();
        if (data == null) {
            return;
        }
        writer.setPageEvent(new PdfPageEventHelper() {
            @Override
            public void onStartPage(PdfWriter w, Document d) {
                try {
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
        c.setPadding(4);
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

    private PdfPCell celda(String texto, int align, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(texto, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setBorder(PdfPCell.BOX);
        c.setPadding(4);
        return c;
    }

    private void cabecera(PdfPTable t, String texto, int align, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(texto, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setBorder(PdfPCell.BOX);
        c.setPadding(5);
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

    private String datosVendedor(Usuario u) {
        if (u == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        String tipo = u.getTipoDocumento();
        String numero = u.getNumDocumento();
        if ((numero == null || numero.isBlank())
                && u.getDni() != null && !u.getDni().isBlank()) {
            tipo = "DNI";
            numero = u.getDni();
        }
        if (numero != null && !numero.isBlank()) {
            sb.append(tipo == null || tipo.isBlank() ? "DOC " : tipo + " ").append(numero);
        }
        if (u.getTelefono() != null && !u.getTelefono().isBlank()) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(u.getTelefono());
        }
        if (u.getCorreo() != null && !u.getCorreo().isBlank()) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(u.getCorreo());
        }
        return sb.toString();
    }

    private String nombreCliente(Cliente c) {
        if (c == null) {
            return "Cliente";
        }
        return (c.getNombres() + (c.getApellidos() != null ? " " + c.getApellidos() : "")).trim();
    }
}
