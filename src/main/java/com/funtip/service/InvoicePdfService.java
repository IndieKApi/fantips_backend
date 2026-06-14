package com.funtip.service;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.IBlockElement;
import com.itextpdf.layout.element.LineSeparator;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;

import lombok.extern.slf4j.Slf4j;

/**
 * Generates invoice PDF as byte[] using iText 7 (free community edition).
 * PDF is stored in DB as BYTEA — no S3 needed.
 *
 * Maven dependency:
 *   <dependency>
 *     <groupId>com.itextpdf</groupId>
 *     <artifactId>itext7-core</artifactId>
 *     <version>7.2.5</version>
 *     <type>pom</type>
 *   </dependency>
 */
@Slf4j
@Service
public class InvoicePdfService {

    private static final DeviceRgb BRAND_PURPLE = new DeviceRgb(98, 54, 220);
    private static final DeviceRgb LIGHT_GRAY   = new DeviceRgb(245, 245, 245);
    private static final DeviceRgb DARK_TEXT     = new DeviceRgb(30, 30, 30);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    
    @Value("${company.name}")
    private String companyName;

    @Value("${company.gst}")
    private String companyGst;

    @Value("${company.address}")
    private String companyAddress;

    public byte[] generateInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfWriter writer   = new PdfWriter(baos);
            PdfDocument pdf    = new PdfDocument(writer);
            Document document  = new Document(pdf);

            document.setMargins(40, 50, 40, 50);

            addHeader(document, invoice);
            addDivider(document);
            addStreamerInfo(document, invoice);
            addDivider(document);
            addEarningsSummary(document, invoice);
            addFeeBreakdown(document, invoice);
            addFooter(document, invoice);

            document.close();
            log.info("PDF generated for invoice {}, size={}KB",
                    invoice.getInvoiceNumber(), baos.size() / 1024);
            return baos.toByteArray();

        } catch (Exception e) {
            log.error("PDF generation failed for invoice {}", invoice.getInvoiceNumber(), e);
            throw new RuntimeException("PDF generation failed", e);
        }
    }

    private void addHeader(Document doc, Invoice invoice) {
        // Brand name + invoice title in one row
        Table header = new Table(UnitValue.createPercentArray(new float[]{1, 1}))
                .setWidth(UnitValue.createPercentValue(100));

//        Paragraph brand = new Paragraph("Fantips")
//                .setFontSize(26).setBold()
//                .setFontColor(BRAND_PURPLE);
        Div leftBlock = new Div()
                // Company Name (Legal entity)
                .add(new Paragraph(companyName)
                        .setFontSize(18)
                        .setBold()
                        .setFontColor(BRAND_PURPLE))

                // GST
                .add(new Paragraph("GSTIN: " + companyGst)
                        .setFontSize(10)
                        .setFontColor(ColorConstants.GRAY))

                // Address
                .add(new Paragraph(companyAddress)
                        .setFontSize(10)
                        .setFontColor(ColorConstants.GRAY))

                // 🔥 Product Branding (separate line)
                .add(new Paragraph("Fantips (A Product of ColdBeer Studios)")
                        .setFontSize(10)
                        .setItalic()
                        .setFontColor(new DeviceRgb(120, 120, 120))
                        .setMarginTop(4));
        header.addCell(noBoard(leftBlock).setTextAlignment(TextAlignment.LEFT));
        Paragraph invoiceLabel = new Paragraph("TAX INVOICE")
                .setFontSize(14).setBold()
                .setFontColor(DARK_TEXT);
        Paragraph invoiceNum = new Paragraph(invoice.getInvoiceNumber())
                .setFontSize(11).setFontColor(ColorConstants.GRAY);
        Cell rightCell = noBoard(new Div().add(invoiceLabel).add(invoiceNum))
                .setTextAlignment(TextAlignment.RIGHT);
        header.addCell(rightCell);

        doc.add(header);
    }

    private void addStreamerInfo(Document doc, Invoice invoice) {
        Streamer s = invoice.getStreamer();
        Table info = new Table(UnitValue.createPercentArray(new float[]{1, 1}))
                .setWidth(UnitValue.createPercentValue(100));

        // Bill To
        Div billTo = new Div()
                .add(small("BILL TO"))
                .add(bold(s.getDisplayName()))
                .add(small(s.getBillingEmail() != null ? s.getBillingEmail() : s.getEmail()));
        if (s.getGstNumber() != null)
            billTo.add(small("GSTIN: " + s.getGstNumber()));
        info.addCell(noBoard(billTo));

        // Invoice Details
        Div details = new Div()
                .add(small("Invoice Date:  " + invoice.getCreatedAt().format(DATE_FMT)))
                .add(small("Billing Period: " + invoice.getPeriodStart().format(DATE_FMT)
                                        + " – " + invoice.getPeriodEnd().format(DATE_FMT)))
                .add(small("Status: " + invoice.getStatus().name()));
        info.addCell(noBoard(details).setTextAlignment(TextAlignment.RIGHT));

        doc.add(info);
    }

    private void addEarningsSummary(Document doc, Invoice invoice) {
        doc.add(new Paragraph("Earnings Summary")
                .setFontSize(13).setBold().setMarginBottom(6));

        // Header row
        Table table = new Table(UnitValue.createPercentArray(new float[]{4, 2}))
                .setWidth(UnitValue.createPercentValue(100));

        table.addHeaderCell(headerCell("Description"));
        table.addHeaderCell(headerCell("Amount (₹)").setTextAlignment(TextAlignment.RIGHT));

        table.addCell(dataCell("Total donations received from fans"));
        table.addCell(dataCell(fmt(invoice.getGrossEarnings())).setTextAlignment(TextAlignment.RIGHT));

        doc.add(table);
    }

    private void addFeeBreakdown(Document doc, Invoice invoice) {
        doc.add(new Paragraph("Platform Fee Breakdown")
                .setFontSize(13).setBold().setMarginTop(16).setMarginBottom(6));

        Table table = new Table(UnitValue.createPercentArray(new float[]{4, 2}))
                .setWidth(UnitValue.createPercentValue(100));

        table.addHeaderCell(headerCell("Charge"));
        table.addHeaderCell(headerCell("Amount (₹)").setTextAlignment(TextAlignment.RIGHT));

        table.addCell(dataCell("Platform fee (" + invoice.getPlatformFeePct() + "% of gross)"));
        table.addCell(dataCell(fmt(invoice.getPlatformFeeAmount())).setTextAlignment(TextAlignment.RIGHT));

        table.addCell(dataCell("GST (" + invoice.getGstPct() + "% on platform fee)"));
        table.addCell(dataCell(fmt(invoice.getGstAmount())).setTextAlignment(TextAlignment.RIGHT));

        // Total row with highlight
        Cell totalLabel = new Cell().add(new Paragraph("Total Due").setBold().setFontSize(12))
                .setBackgroundColor(BRAND_PURPLE).setFontColor(ColorConstants.WHITE)
                .setPadding(8).setBorder(Border.NO_BORDER);
        Cell totalAmount = new Cell().add(new Paragraph("₹ " + fmt(invoice.getTotalDue())).setBold().setFontSize(12))
                .setBackgroundColor(BRAND_PURPLE).setFontColor(ColorConstants.WHITE)
                .setPadding(8).setBorder(Border.NO_BORDER).setTextAlignment(TextAlignment.RIGHT);
        table.addCell(totalLabel);
        table.addCell(totalAmount);

        doc.add(table);
    }

    private void addFooter(Document doc, Invoice invoice) {
        doc.add(new Paragraph(
                "\nTo pay this invoice, log in to your Fantips dashboard → Billing → Pay Now.\n" +
                "For questions, contact billing@fantips.live\n\n" +
                "This is a computer-generated invoice and does not require a physical signature."
        ).setFontSize(9).setFontColor(ColorConstants.GRAY).setMarginTop(24));
    }

    private void addDivider(Document doc) {
        doc.add(new LineSeparator(new com.itextpdf.kernel.pdf.canvas.draw.SolidLine(0.5f))
                .setMarginTop(10).setMarginBottom(10));
    }

    // ── Helpers ──────────────────────────────────────────────

    private String fmt(java.math.BigDecimal v) {
        return String.format("%,.2f", v);
    }

    private Paragraph small(String text) {
        return new Paragraph(text).setFontSize(10).setFontColor(ColorConstants.GRAY).setMargin(1);
    }

    private Paragraph bold(String text) {
        return new Paragraph(text).setFontSize(12).setBold().setMargin(2);
    }

    private Cell headerCell(String text) {
        return new Cell().add(new Paragraph(text).setBold().setFontSize(10))
                .setBackgroundColor(LIGHT_GRAY).setPadding(8).setBorder(Border.NO_BORDER);
    }

    private Cell dataCell(String text) {
        return new Cell().add(new Paragraph(text).setFontSize(10))
                .setPadding(7).setBorder(Border.NO_BORDER);
    }

    private Cell noBoard(IBlockElement element) {
        return new Cell().add(element).setBorder(Border.NO_BORDER).setPadding(4);
    }

    private Cell noBoard(Paragraph p) {
        return new Cell().add(p).setBorder(Border.NO_BORDER).setPadding(4);
    }

    // alias (typo-safe)
    private Cell noBoard(Div d) {
        return new Cell().add(d).setBorder(Border.NO_BORDER).setPadding(4);
    }

    private Cell noBoard(Paragraph p, boolean right) {
        Cell c = new Cell().add(p).setBorder(Border.NO_BORDER).setPadding(4);
        if (right) c.setTextAlignment(TextAlignment.RIGHT);
        return c;
    }
}