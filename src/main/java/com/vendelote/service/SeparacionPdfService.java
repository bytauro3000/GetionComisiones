package com.vendelote.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.vendelote.entity.Separacion;
import com.vendelote.entity.SeparacionLote;
import com.vendelote.entity.Usuario;
import com.vendelote.repository.UsuarioRepository;

import lombok.RequiredArgsConstructor;

/** Genera el PDF del recibo de separación (OpenPDF). */
@Service
@RequiredArgsConstructor
public class SeparacionPdfService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat MONEY;

    static {
        DecimalFormatSymbols s = new DecimalFormatSymbols(Locale.US);
        s.setGroupingSeparator(',');
        s.setDecimalSeparator('.');
        MONEY = new DecimalFormat("#,##0.00", s);
    }

    private final UsuarioRepository usuarioRepository;

    public byte[] generar(Separacion sep) {
        Usuario vendedor = usuarioRepository.findById(sep.getIdVendedor()).orElse(null);
        String empresa = sep.getLotes().stream().map(SeparacionLote::getEmpresaNombre)
                .filter(n -> n != null && !n.isBlank()).findFirst().orElse("—");

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 40, 40);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font h1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8);

            PdfPTable head = new PdfPTable(new float[] { 1.4f, 1f });
            head.setWidthPercentage(100);
            PdfPCell izq = new PdfPCell();
            izq.setBorder(0);
            izq.addElement(new Paragraph(empresa, h2));
            izq.addElement(new Paragraph("Recibo de separación", small));
            if (vendedor != null) {
                izq.addElement(new Paragraph("Vendedor: " + nombre(vendedor), normal));
            }
            head.addCell(izq);

            PdfPCell der = new PdfPCell();
            der.setBorder(0);
            der.setHorizontalAlignment(Element.ALIGN_RIGHT);
            der.addElement(new Paragraph(sep.getNumero(), h1));
            der.addElement(new Paragraph("Fecha: " + sep.getFechaSeparacion().format(FECHA), normal));
            der.addElement(new Paragraph("Vence: " + sep.getFechaVence().format(FECHA), normal));
            if (sep.getPlazoDias() != null) {
                der.addElement(new Paragraph("Plazo: " + sep.getPlazoDias() + " día(s)", normal));
            }
            head.addCell(der);
            doc.add(head);

            doc.add(new Paragraph(" ", small));

            Paragraph titulo = new Paragraph("DATOS DEL CLIENTE", bold);
            titulo.setSpacingBefore(6);
            doc.add(titulo);

            PdfPTable cliente = new PdfPTable(new float[] { 1, 1 });
            cliente.setWidthPercentage(100);
            cliente.addCell(celda("Cliente: " + nvl(sep.getClienteNombres()), normal, false));
            cliente.addCell(celda("Documento: " + nvl(sep.getClienteDocumento()), normal, false));
            cliente.addCell(celda("Celular: " + nvl(sep.getClienteTelefono()), normal, false));
            cliente.addCell(celda("Monto de separación: "
                    + simbolo(sep.getMoneda()) + " " + money(sep.getMonto()), bold, false));
            doc.add(cliente);

            doc.add(new Paragraph(" ", small));
            doc.add(new Paragraph("LOTES SEPARADOS (USD)", bold));

            PdfPTable t = new PdfPTable(new float[] { 1.9f, 0.9f, 0.8f, 1.0f, 1.1f, 1.0f, 1.0f, 0.6f, 1.0f });
            t.setWidthPercentage(100);
            t.setSpacingBefore(4);
            String[] cols = { "Programa", "Mz / Lt", "Área m²", "Precio m²", "Total", "Inicial", "Saldo", "Letras", "Cuota" };
            for (String c : cols) {
                PdfPCell hc = new PdfPCell(new Paragraph(c, bold));
                hc.setGrayFill(0.92f);
                hc.setPadding(4);
                t.addCell(hc);
            }

            BigDecimal totalPrecio = BigDecimal.ZERO;
            BigDecimal totalInicial = BigDecimal.ZERO;
            BigDecimal totalSaldo = BigDecimal.ZERO;
            for (SeparacionLote l : sep.getLotes()) {
                BigDecimal precio = l.getPrecio() != null ? l.getPrecio() : BigDecimal.ZERO;
                BigDecimal inicial = l.getInicial() != null ? l.getInicial() : BigDecimal.ZERO;
                BigDecimal saldo = precio.subtract(inicial);
                totalPrecio = totalPrecio.add(precio);
                totalInicial = totalInicial.add(inicial);
                totalSaldo = totalSaldo.add(saldo);
                t.addCell(celda(nvl(l.getPrograma()), normal, false));
                t.addCell(celda("Mz." + nvl(l.getManzana()) + " Lt." + nvl(l.getNumero()), normal, false));
                t.addCell(celda(l.getAreaM2() != null ? MONEY.format(l.getAreaM2()) : "—", normal, false));
                t.addCell(celda(money(l.getPrecioM2()), normal, false));
                t.addCell(celda(money(precio), normal, false));
                t.addCell(celda(money(inicial), normal, false));
                t.addCell(celda(money(saldo), normal, false));
                t.addCell(celda(l.getNumCuotas() != null ? String.valueOf(l.getNumCuotas()) : "—", normal, false));
                BigDecimal cuota = BigDecimal.ZERO;
                if (l.getNumCuotas() != null && l.getNumCuotas() > 0 && saldo.signum() > 0) {
                    cuota = saldo.divide(BigDecimal.valueOf(l.getNumCuotas()), 2, RoundingMode.HALF_UP);
                }
                t.addCell(celda(cuota.signum() > 0 ? money(cuota) : "—", normal, false));
            }
            t.addCell(celda("TOTAL", bold, true));
            t.addCell(celda("", normal, false));
            t.addCell(celda("", normal, false));
            t.addCell(celda("", normal, false));
            t.addCell(celda(money(totalPrecio), bold, false));
            t.addCell(celda(money(totalInicial), bold, false));
            t.addCell(celda(money(totalSaldo), bold, false));
            t.addCell(celda("", normal, false));
            t.addCell(celda("", normal, false));
            doc.add(t);

            if (sep.getNota() != null && !sep.getNota().isBlank()) {
                Paragraph nota = new Paragraph("Nota: " + sep.getNota(), small);
                nota.setSpacingBefore(10);
                doc.add(nota);
            }

            Paragraph legal = new Paragraph(
                    "Este recibo acredita la separación de los lotes indicados. La reserva vence el "
                            + sep.getFechaVence().format(FECHA) + ".", small);
            legal.setSpacingBefore(12);
            doc.add(legal);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("No se pudo generar el PDF de la separación", e);
        }
    }

    private PdfPCell celda(String texto, Font font, boolean bold) {
        PdfPCell c = new PdfPCell(new Paragraph(texto == null ? "" : texto, font));
        c.setPadding(4);
        if (bold) {
            c.setGrayFill(0.96f);
        }
        return c;
    }

    private String nombre(Usuario u) {
        return (u.getNombres() + " " + (u.getApellidos() != null ? u.getApellidos() : "")).trim();
    }

    private String nvl(String v) {
        return v == null ? "" : v;
    }

    private String money(BigDecimal v) {
        return v == null ? "0.00" : MONEY.format(v);
    }

    private String simbolo(String moneda) {
        return "PEN".equalsIgnoreCase(moneda) ? "S/" : "USD";
    }
}
