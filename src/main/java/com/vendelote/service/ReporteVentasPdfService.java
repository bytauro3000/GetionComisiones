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
import com.vendelote.dto.reporte.ReporteFilaDTO;
import com.vendelote.dto.reporte.ReporteProgramaDTO;
import com.vendelote.dto.reporte.ReporteVentasDTO;
import com.vendelote.exception.NegocioException;

/** PDF del reporte "Mis ventas" usando OpenPDF (misma librería que la proforma). */
@Service
public class ReporteVentasPdfService {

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

    public byte[] generar(ReporteVentasDTO reporte) {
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

            Paragraph heading = new Paragraph("Mis ventas", title);
            heading.setSpacingAfter(2);
            doc.add(heading);
            doc.add(new Paragraph("Reporte de ventas agrupado por programa", subtitle));
            doc.add(new Paragraph(
                    "Vendedor: " + texto(reporte.getVendedor())
                    + "   |   Socio: " + (reporte.getSocioFiltro() == null
                            ? "Todos" : reporte.getSocioFiltro())
                    + "   |   Periodo: " + periodo(reporte)
                    + "   |   Emitido: " + fechaHora(reporte),
                    tiny));

            doc.add(new Paragraph(" "));
            resumen(doc, reporte, bold, body, tiny);

            for (ReporteProgramaDTO p : reporte.getProgramas()) {
                doc.add(new Paragraph(" "));
                Paragraph grupo = new Paragraph(
                        texto(p.getPrograma()) + "  ·  " + p.getLotes()
                        + " lote(s)  ·  " + p.getVentas() + " venta(s)", program);
                grupo.setSpacingAfter(5);
                doc.add(grupo);
                tablaPrograma(doc, p, reporte.isAsociado(), bold, body, tiny);
            }

            doc.add(new Paragraph(" "));
            total(doc, reporte, bold);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("No se pudo generar el PDF del reporte: " + e.getMessage());
        }
    }

    private void resumen(Document doc, ReporteVentasDTO r, Font bold, Font body, Font tiny)
            throws Exception {
        var s = r.getResumen();
        PdfPTable table = new PdfPTable(new float[] {
                0.8f, 0.8f, 1.35f, 1.15f, 1.25f, 1.15f, 1.15f
        });
        table.setWidthPercentage(100);
        encabezado(table, bold, "Lotes");
        encabezado(table, bold, "Ventas");
        encabezado(table, bold, "Vendido");
        encabezado(table, bold, "Inicial");
        encabezado(table, bold, r.isAsociado() ? "Mi comisión" : "Comisión");
        encabezado(table, bold, r.isAsociado() ? "Mi pagado" : "Pagado");
        encabezado(table, bold, r.isAsociado() ? "Mi saldo" : "Pendiente");

        celda(table, String.valueOf(s.getLotes()), body, Element.ALIGN_CENTER);
        celda(table, String.valueOf(s.getVentas()), body, Element.ALIGN_CENTER);
        celda(table, money(s.getPrecioVenta()), body, Element.ALIGN_RIGHT);
        celda(table, money(s.getInicial()), body, Element.ALIGN_RIGHT);
        celda(table, money(r.isAsociado() ? s.getComisionAsociado() : s.getComisionTotal()),
                bold, Element.ALIGN_RIGHT);
        celda(table, money(r.isAsociado()
                ? s.getComisionAsociadoPagada() : s.getComisionPagada()),
                body, Element.ALIGN_RIGHT);
        celda(table, money(r.isAsociado()
                ? s.getComisionAsociadoPendiente() : s.getComisionPendiente()),
                body, Element.ALIGN_RIGHT);
        doc.add(table);
    }

    private void tablaPrograma(Document doc, ReporteProgramaDTO p, boolean asociado,
                               Font bold, Font body, Font tiny) throws Exception {
        PdfPTable table = new PdfPTable(new float[] {
                0.75f, 0.7f, 1.8f, 1.5f, 1.05f, 1.0f, 1.0f, 0.95f, 0.9f
        });
        table.setWidthPercentage(100);
        table.setHeaderRows(1);

        encabezado(table, bold, "Fecha");
        encabezado(table, bold, "Lote");
        encabezado(table, bold, "Cliente");
        encabezado(table, bold, "Vendedor");
        encabezado(table, bold, "Precio");
        encabezado(table, bold, "Inicial");
        encabezado(table, bold, "Comisión");
        encabezado(table, bold, asociado ? "Mi pagado" : "Pagado");
        encabezado(table, bold, "Estado");

        for (ReporteFilaDTO f : p.getFilas()) {
            celda(table, fecha(f.getFechaVenta()), body, Element.ALIGN_CENTER);
            celda(table, "Mz. " + texto(f.getManzana()) + " Lt. " + texto(f.getNumero()),
                    body, Element.ALIGN_CENTER);
            celda(table, texto(f.getCliente()), body, Element.ALIGN_LEFT);
            celda(table, texto(f.getVendedor()), body, Element.ALIGN_LEFT);
            celda(table, money(f.getPrecio()), body, Element.ALIGN_RIGHT);
            celda(table, money(f.getInicial()), body, Element.ALIGN_RIGHT);
            BigDecimal comision = f.isPrimeraFilaVenta()
                    ? (asociado ? f.getComisionAsociado() : f.getComisionTotal())
                    : null;
            BigDecimal pagada = f.isPrimeraFilaVenta()
                    ? (asociado ? f.getComisionAsociadoPagada() : f.getComisionPagada())
                    : null;
            celda(table, comision == null ? "" : money(comision), bold, Element.ALIGN_RIGHT);
            celda(table, pagada == null ? "" : money(pagada), body, Element.ALIGN_RIGHT);
            celda(table, texto(f.getEstado()), tiny, Element.ALIGN_CENTER);
        }

        PdfPCell subtotal = new PdfPCell(new Phrase(
                "Subtotal " + texto(p.getPrograma()), bold));
        subtotal.setColspan(4);
        subtotal.setPadding(4);
        subtotal.setBackgroundColor(BLUE_SOFT);
        subtotal.setBorderColor(BORDER);
        table.addCell(subtotal);
        table.addCell(celda("", bold, Element.ALIGN_RIGHT));
        table.addCell(celda(money(p.getInicial()), bold, Element.ALIGN_RIGHT));
        table.addCell(celda(money(asociado ? p.getComisionAsociado() : p.getComisionTotal()),
                bold, Element.ALIGN_RIGHT));
        table.addCell(celda(money(asociado
                ? p.getComisionAsociadoPagada() : p.getComisionPagada()),
                bold, Element.ALIGN_RIGHT));
        table.addCell(celda("", bold, Element.ALIGN_CENTER));
        doc.add(table);
    }

    private void total(Document doc, ReporteVentasDTO r, Font bold) throws Exception {
        var s = r.getResumen();
        PdfPTable table = new PdfPTable(new float[] { 2.5f, 1.2f, 1.2f, 1.2f, 1.2f, 1.2f });
        table.setWidthPercentage(100);
        PdfPCell label = new PdfPCell(new Phrase("TOTAL GENERAL", bold));
        label.setColspan(1);
        label.setPadding(5);
        label.setBackgroundColor(GREEN_SOFT);
        label.setBorderColor(BORDER);
        table.addCell(label);
        celda(table, s.getLotes() + " lotes", bold, Element.ALIGN_CENTER);
        celda(table, s.getVentas() + " ventas", bold, Element.ALIGN_CENTER);
        celda(table, money(s.getPrecioVenta()), bold, Element.ALIGN_RIGHT);
        celda(table, money(r.isAsociado() ? s.getComisionAsociado() : s.getComisionTotal()),
                bold, Element.ALIGN_RIGHT);
        celda(table, money(r.isAsociado()
                ? s.getComisionAsociadoPendiente() : s.getComisionPendiente()),
                bold, Element.ALIGN_RIGHT);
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

    private static String money(BigDecimal value) {
        return value == null ? "" : "$ " + MONEY.format(value);
    }

    private static String fecha(java.time.LocalDate value) {
        return value == null ? "" : value.format(FECHA);
    }

    private static String periodo(ReporteVentasDTO r) {
        if (r.getDesde() == null && r.getHasta() == null) {
            return "Todas las fechas";
        }
        if (r.getDesde() != null && r.getHasta() != null) {
            return fecha(r.getDesde()) + " al " + fecha(r.getHasta());
        }
        return r.getDesde() != null
                ? "Desde " + fecha(r.getDesde())
                : "Hasta " + fecha(r.getHasta());
    }

    private static String fechaHora(ReporteVentasDTO r) {
        return r.getGeneradoEn() == null ? "" :
                r.getGeneradoEn().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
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
                    new Phrase("Closure · Reporte de ventas · Página "
                            + writer.getPageNumber(),
                            FontFactory.getFont(FontFactory.HELVETICA, 7, MUTED)),
                    (document.left() + document.right()) / 2,
                    document.bottom() - 10, 0);
        }
    }
}
