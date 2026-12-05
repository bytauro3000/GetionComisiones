package com.vendelote.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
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
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.vendelote.dto.reporte.ReporteSeparacionFilaDTO;
import com.vendelote.dto.reporte.ReporteSeparacionProgramaDTO;
import com.vendelote.dto.reporte.ReporteSeparacionesDTO;
import com.vendelote.exception.NegocioException;

/** PDF del reporte "Mis separaciones" usando OpenPDF. */
@Service
public class ReporteSeparacionesPdfService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Color NAVY = new Color(15, 23, 42);
    private static final Color BLUE = new Color(67, 56, 202);
    private static final Color BLUE_SOFT = new Color(238, 242, 255);
    private static final Color GREEN_SOFT = new Color(236, 253, 245);
    private static final Color BORDER = new Color(226, 232, 240);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final DecimalFormat MONEY;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        MONEY = new DecimalFormat("#,##0.00", symbols);
    }

    public byte[] generar(ReporteSeparacionesDTO reporte) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 24, 24, 24, 28);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new Footer());
            doc.open();

            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, NAVY);
            Font subtitle = FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED);
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 8, NAVY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, NAVY);
            Font tiny = FontFactory.getFont(FontFactory.HELVETICA, 7, MUTED);
            Font program = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BLUE);

            doc.add(new Paragraph("Mis separaciones", title));
            doc.add(new Paragraph("Reporte de separaciones agrupado por programa", subtitle));
            doc.add(new Paragraph(
                    "Vendedor: " + texto(reporte.getVendedor())
                    + "   |   Socio: " + (reporte.getSocioFiltro() == null
                            ? "Todos" : reporte.getSocioFiltro())
                    + "   |   Periodo: " + fecha(reporte.getDesde())
                    + " al " + fecha(reporte.getHasta())
                    + "   |   Emitido: " + fechaHora(reporte), tiny));

            doc.add(new Paragraph(" "));
            resumen(doc, reporte, bold, body);

            for (ReporteSeparacionProgramaDTO p : reporte.getProgramas()) {
                doc.add(new Paragraph(" "));
                Paragraph grupo = new Paragraph(
                        texto(p.getPrograma()) + "  ·  " + p.getLotes()
                        + " lote(s)  ·  " + p.getSeparaciones() + " separación(es)",
                        program);
                grupo.setSpacingAfter(5);
                doc.add(grupo);
                tablaPrograma(doc, p, bold, body, tiny);
            }

            doc.add(new Paragraph(" "));
            total(doc, reporte, bold);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new NegocioException(
                    "No se pudo generar el PDF del reporte de separaciones: " + e.getMessage());
        }
    }

    private void resumen(Document doc, ReporteSeparacionesDTO r, Font bold, Font body)
            throws Exception {
        var s = r.getResumen();
        PdfPTable table = new PdfPTable(new float[] {
                1.0f, 1.0f, 1.0f, 1.0f, 1.5f, 1.5f
        });
        table.setWidthPercentage(100);
        encabezado(table, bold, "Separaciones");
        encabezado(table, bold, "Lotes");
        encabezado(table, bold, "Vencidas");
        encabezado(table, bold, "Por vencer");
        encabezado(table, bold, "Monto USD");
        encabezado(table, bold, "Monto PEN");
        celda(table, String.valueOf(s.getSeparaciones()), body, Element.ALIGN_CENTER);
        celda(table, String.valueOf(s.getLotes()), body, Element.ALIGN_CENTER);
        celda(table, String.valueOf(s.getVencidas()), body, Element.ALIGN_CENTER);
        celda(table, String.valueOf(s.getPorVencer()), body, Element.ALIGN_CENTER);
        celda(table, money(s.getMontoUsd(), "USD"), bold, Element.ALIGN_RIGHT);
        celda(table, money(s.getMontoPen(), "PEN"), bold, Element.ALIGN_RIGHT);
        doc.add(table);
    }

    private void tablaPrograma(Document doc, ReporteSeparacionProgramaDTO p,
                               Font bold, Font body, Font tiny) throws Exception {
        PdfPTable table = new PdfPTable(new float[] {
                0.8f, 0.8f, 0.8f, 0.75f, 0.75f, 1.7f, 1.0f, 0.9f, 0.9f, 1.25f
        });
        table.setWidthPercentage(100);
        table.setHeaderRows(1);

        encabezado(table, bold, "Recibo");
        encabezado(table, bold, "Separa");
        encabezado(table, bold, "Vence");
        encabezado(table, bold, "Días");
        encabezado(table, bold, "Lote");
        encabezado(table, bold, "Cliente");
        encabezado(table, bold, "Celular");
        encabezado(table, bold, "Monto");
        encabezado(table, bold, "Estado");
        encabezado(table, bold, "Vendedor");

        for (ReporteSeparacionFilaDTO f : p.getFilas()) {
            celda(table, texto(f.getNumero()), body, Element.ALIGN_CENTER);
            celda(table, fecha(f.getFechaSeparacion()), body, Element.ALIGN_CENTER);
            celda(table, fecha(f.getFechaVence()), body, Element.ALIGN_CENTER);
            celda(table, dias(f.getDiasRestantes()), tiny, Element.ALIGN_CENTER);
            celda(table, "Mz. " + texto(f.getManzana()) + " Lt. " + texto(f.getNumeroLote()),
                    body, Element.ALIGN_CENTER);
            celda(table, texto(f.getCliente()), body, Element.ALIGN_LEFT);
            celda(table, texto(f.getTelefono()), tiny, Element.ALIGN_LEFT);
            celda(table, f.isPrimeraFilaSeparacion()
                    ? money(f.getMonto(), f.getMoneda()) : "", bold, Element.ALIGN_RIGHT);
            celda(table, texto(f.getEstado()), tiny, Element.ALIGN_CENTER);
            celda(table, texto(f.getVendedor()), tiny, Element.ALIGN_LEFT);
        }

        PdfPCell subtotal = new PdfPCell(new Phrase(
                "Subtotal " + texto(p.getPrograma()), bold));
        subtotal.setColspan(7);
        subtotal.setPadding(4);
        subtotal.setBackgroundColor(BLUE_SOFT);
        subtotal.setBorderColor(BORDER);
        table.addCell(subtotal);
        table.addCell(celda(money(p.getMontoUsd(), "USD")
                + (p.getMontoPen().signum() > 0
                        ? " / " + money(p.getMontoPen(), "PEN") : ""),
                bold, Element.ALIGN_RIGHT));
        table.addCell(celda("", bold, Element.ALIGN_CENTER));
        table.addCell(celda("", bold, Element.ALIGN_CENTER));
        doc.add(table);
    }

    private void total(Document doc, ReporteSeparacionesDTO r, Font bold) throws Exception {
        var s = r.getResumen();
        PdfPTable table = new PdfPTable(new float[] {
                2.2f, 1.0f, 1.0f, 1.0f, 1.0f, 1.2f, 1.2f
        });
        table.setWidthPercentage(100);
        PdfPCell label = new PdfPCell(new Phrase("TOTAL GENERAL", bold));
        label.setPadding(5);
        label.setBackgroundColor(GREEN_SOFT);
        label.setBorderColor(BORDER);
        table.addCell(label);
        celda(table, s.getSeparaciones() + " recibos", bold, Element.ALIGN_CENTER);
        celda(table, s.getLotes() + " lotes", bold, Element.ALIGN_CENTER);
        celda(table, s.getVencidas() + " vencidas", bold, Element.ALIGN_CENTER);
        celda(table, s.getPorVencer() + " por vencer", bold, Element.ALIGN_CENTER);
        celda(table, money(s.getMontoUsd(), "USD"), bold, Element.ALIGN_RIGHT);
        celda(table, money(s.getMontoPen(), "PEN"), bold, Element.ALIGN_RIGHT);
        doc.add(table);
    }

    private static void encabezado(PdfPTable table, Font font, String text) {
        table.addCell(celda(text, font, Element.ALIGN_CENTER));
    }

    private static PdfPCell celda(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(3);
        cell.setBorderColor(BORDER);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    private static void celda(PdfPTable table, String text, Font font, int align) {
        table.addCell(celda(text, font, align));
    }

    private static String money(BigDecimal value, String moneda) {
        if (value == null) return "";
        String simbolo = "PEN".equalsIgnoreCase(moneda) ? "S/ " : "$ ";
        return simbolo + MONEY.format(value);
    }

    private static String fecha(java.time.LocalDate value) {
        return value == null ? "" : value.format(FECHA);
    }

    private static String fechaHora(ReporteSeparacionesDTO r) {
        return r.getGeneradoEn() == null ? "" :
                r.getGeneradoEn().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    private static String dias(Integer dias) {
        if (dias == null) return "";
        if (dias < 0) return Math.abs(dias) + " venc.";
        if (dias == 0) return "Hoy";
        return dias + " d";
    }

    private static String texto(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private static class Footer extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            com.lowagie.text.pdf.PdfContentByte cb = writer.getDirectContent();
            com.lowagie.text.pdf.ColumnText.showTextAligned(
                    cb, Element.ALIGN_CENTER,
                    new Phrase("Closure · Reporte de separaciones · Página "
                            + writer.getPageNumber(),
                            FontFactory.getFont(FontFactory.HELVETICA, 7, MUTED)),
                    (document.left() + document.right()) / 2,
                    document.bottom() - 10, 0);
        }
    }
}
