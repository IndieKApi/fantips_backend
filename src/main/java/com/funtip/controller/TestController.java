package com.funtip.controller;

import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.funtip.repository.InvoiceRepository;
import com.funtip.repository.StreamerRepository;
import com.funtip.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ⚠️ TEST ONLY — never expose in production
 * Activate only with: spring.profiles.active=dev
 */
@Slf4j
@RestController
@RequestMapping("/test")
@RequiredArgsConstructor
//@Profile("dev") // 🔒 only runs in dev profile, never in prod
public class TestController {

    private final StreamerRepository     streamerRepo;
    private final InvoiceRepository      invoiceRepo;
    private final InvoiceService         invoiceService;
    private final InvoicePdfService      pdfService;
    private final EmailService           emailService;
    private final S3Service              s3Service;
    private final InvoiceScheduler invoiceScheduler;

    // ─────────────────────────────────────────────────────────
    // 1. S3 — smoke test
    // GET /test/s3
    // Uploads a dummy file and returns a presigned download URL
    // ─────────────────────────────────────────────────────────
    @GetMapping("/s3")
    public ResponseEntity<Map<String, String>> testS3() {
        byte[] dummy = "Hello from Fantips S3 test!".getBytes();
        String key = s3Service.uploadInvoicePdf("TEST-001", 2025, 1, dummy);
        String url = s3Service.generatePresignedDownloadUrl(key);

        return ResponseEntity.ok(Map.of(
                "status",       "S3 upload successful",
                "s3Key",        key,
                "downloadUrl",  url,
                "instruction",  "Paste the downloadUrl in browser — you should see the text"
        ));
    }

    // ─────────────────────────────────────────────────────────
    // 2. PDF generation — check layout without touching S3/email
    // GET /test/pdf/{streamerId}
    // Returns raw PDF bytes — Postman will show a preview
    // ─────────────────────────────────────────────────────────
    @GetMapping("/pdf/{streamerId}")
    public ResponseEntity<byte[]> testPdf(@PathVariable Long streamerId) {
        Streamer streamer = streamerRepo.findById(streamerId)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + streamerId));

        // Build a fake invoice — nothing saved to DB
        Invoice fakeInvoice = buildFakeInvoice(streamer);
        byte[] pdfBytes = pdfService.generateInvoicePdf(fakeInvoice);

        return ResponseEntity.ok()
                .header("Content-Type", "application/pdf")
                .header("Content-Disposition", "inline; filename=test-invoice.pdf")
                .body(pdfBytes);
    }

    // ─────────────────────────────────────────────────────────
    // 3. Email — send a real invoice email to yourself
    // GET /test/email/{streamerId}
    // Uses a fake invoice — no DB write, just sends the email
    // ─────────────────────────────────────────────────────────
    @GetMapping("/email/{streamerId}")
    public ResponseEntity<Map<String, String>> testEmail(@PathVariable Long streamerId) {
        Streamer streamer = streamerRepo.findById(streamerId)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + streamerId));

        Invoice fakeInvoice = buildFakeInvoice(streamer);
        byte[] pdfBytes = pdfService.generateInvoicePdf(fakeInvoice);
        emailService.sendInvoiceEmail(fakeInvoice, pdfBytes);

        return ResponseEntity.ok(Map.of(
                "status", "Email sent",
                "sentTo", streamer.getEmail(),
                "invoice", fakeInvoice.getInvoiceNumber()
        ));
    }

    // ─────────────────────────────────────────────────────────
    // 4. Full invoice flow for ONE streamer
    // POST /test/invoice/single/{streamerId}
    // Runs the real processStreamer() — saves to DB, uploads to S3, sends email
    // ─────────────────────────────────────────────────────────
    @PostMapping("/invoice/single/{streamerId}")
    public ResponseEntity<Map<String, Object>> testSingleInvoice(@PathVariable Long streamerId) {
        Streamer streamer = streamerRepo.findById(streamerId)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + streamerId));

        YearMonth lastMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")).minusMonths(1);

        boolean created = invoiceService.processStreamer(
                streamer,
                lastMonth,
                lastMonth.atDay(1),
                lastMonth.atEndOfMonth()
        );

        Map<String, Object> result = new HashMap<>();
        result.put("streamer", streamer.getDisplayName());
        result.put("period", lastMonth.toString());

        if (created) {
            invoiceRepo.findByStreamerIdOrderByCreatedAtDesc(streamer.getId())
                    .stream()
                    .filter(i -> i.getPeriodYear() == lastMonth.getYear()
                              && i.getPeriodMonth() == lastMonth.getMonthValue())
                    .findFirst()
                    .ifPresent(inv -> {                                    // 👈 this was missing
                        result.put("invoiceNumber", inv.getInvoiceNumber());
                        result.put("totalDue",      inv.getTotalDue());
                        result.put("status",        inv.getStatus());
                        result.put("s3Key",         inv.getPdfS3Key());
                        result.put("emailSentAt",   inv.getEmailSentAt());
                    });
            result.put("result", "Invoice created, uploaded to S3, and emailed");
        } else {
            result.put("result", "Skipped — earnings below ₹100 threshold");
        }

        return ResponseEntity.ok(result);
    }

    // ─────────────────────────────────────────────────────────
    // 5. Full monthly cron — runs for ALL active streamers
    // POST /test/invoice/all
    // Same as what the cron job does on the 1st of every month
    // ─────────────────────────────────────────────────────────
    @PostMapping("/invoice/all")
    public ResponseEntity<Map<String, String>> testAllInvoices() {
        invoiceService.processMonthlyInvoicesForLastMonth();
        return ResponseEntity.ok(Map.of(
                "status", "Monthly invoice job triggered — check logs for details"
        ));
    }

    // ─────────────────────────────────────────────────────────
    // 6. Reminder emails — marks overdue and sends reminders
    // POST /test/invoice/reminders
    // ─────────────────────────────────────────────────────────
    @PostMapping("/invoice/reminders")
    public ResponseEntity<Map<String, String>> testReminders() {
        invoiceService.markOverdueInvoices();
        return ResponseEntity.ok(Map.of(
                "status", "Overdue check ran — reminder emails sent where applicable"
        ));
    }

    // ─────────────────────────────────────────────────────────
    // 7. S3 presigned URL for an existing invoice
    // GET /test/invoice/{invoiceNumber}/download
    // Returns a 1-hour download URL for any saved invoice
    // ─────────────────────────────────────────────────────────
    @GetMapping("/invoice/{invoiceNumber}/download")
    public ResponseEntity<Map<String, String>> testDownloadUrl(
            @PathVariable String invoiceNumber) {

        Invoice invoice = invoiceRepo.findByInvoiceNumber(invoiceNumber)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceNumber));

        if (invoice.getPdfS3Key() == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "No S3 key on this invoice — PDF was never uploaded"
            ));
        }

        String url = s3Service.generatePresignedDownloadUrl(invoice.getPdfS3Key());
        return ResponseEntity.ok(Map.of(
                "invoiceNumber", invoiceNumber,
                "s3Key",         invoice.getPdfS3Key(),
                "downloadUrl",   url,
                "expiresIn",     "1 hour"
        ));
    }

    // ─────────────────────────────────────────────────────────
    // 8. List all invoices for a streamer
    // GET /test/invoices/{streamerId}
    // ─────────────────────────────────────────────────────────
    @GetMapping("/invoices/{streamerId}")
    public ResponseEntity<List<Map<String, Object>>> testListInvoices(
            @PathVariable Long streamerId) {

        Streamer streamer = streamerRepo.findById(streamerId)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + streamerId));

        List<Map<String, Object>> result = invoiceRepo.findByStreamerIdOrderByCreatedAtDesc(streamer.getId())
                .stream()
                .map(inv -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("invoiceNumber", inv.getInvoiceNumber());
                    m.put("period",        inv.getPeriodYear() + "-" +
                                           String.format("%02d", inv.getPeriodMonth()));
                    m.put("totalDue",      inv.getTotalDue());
                    m.put("status",        inv.getStatus());
                    m.put("hasPdf",        inv.getPdfS3Key() != null);
                    m.put("emailSentAt",   inv.getEmailSentAt());
                    m.put("paidAt",        inv.getPaidAt());
                    return m;
                })
                .toList();

        return ResponseEntity.ok(result);
    }
    
    
	// ─────────────────────────────────────────────────────────
	// 9. Trigger Monthly Cron Manually
	// GET /test/cron/monthly
	// ─────────────────────────────────────────────────────────
	@GetMapping("/cron/monthly")
	public ResponseEntity<Map<String, String>> triggerMonthlyCron() {
		invoiceScheduler.runMonthlyInvoiceJob();

		return ResponseEntity.ok(Map.of("status", "Monthly cron executed manually"));
	}

	// ─────────────────────────────────────────────────────────
	// 10. Trigger Daily Cron Manually
	// GET /test/cron/daily
	// ─────────────────────────────────────────────────────────
	@GetMapping("/cron/daily")
	public ResponseEntity<Map<String, String>> triggerDailyCron() {
		invoiceScheduler.runDailyOverdueCheck();

		return ResponseEntity.ok(Map.of("status", "Daily cron executed manually"));
	}
	
	@PostMapping("/force-overdue/{invoiceNumber}")
	public ResponseEntity<?> forceOverdue(@PathVariable String invoiceNumber) {
	    Invoice invoice = invoiceRepo.findByInvoiceNumber(invoiceNumber)
	            .orElseThrow();

	    invoice.setEmailSentAt(LocalDateTime.now().minusDays(8));
	    invoiceRepo.save(invoice);

	    invoiceService.markOverdueInvoices();

	    return ResponseEntity.ok("Forced overdue executed");
	}

    // ─────────────────────────────────────────────────────────
    // Helper — builds a fake invoice for PDF/email tests
    // Nothing is saved to the DB
    // ─────────────────────────────────────────────────────────
    private Invoice buildFakeInvoice(Streamer streamer) {
        YearMonth period = YearMonth.now(ZoneId.of("Asia/Kolkata")).minusMonths(1);
        return Invoice.builder()
                .invoiceNumber("TEST-" + streamer.getId() + "-" + period)
                .streamer(streamer)
                .periodYear(period.getYear())
                .periodMonth(period.getMonthValue())
                .periodStart(period.atDay(1))
                .periodEnd(period.atEndOfMonth())
                .grossEarnings(new BigDecimal("5000.00"))
                .platformFeePct(new BigDecimal("0.04"))
                .platformFeeAmount(new BigDecimal("200.00"))
                .gstPct(new BigDecimal("0.18"))
                .gstAmount(new BigDecimal("36.00"))
                .totalDue(new BigDecimal("236.00"))
                .status(Invoice.InvoiceStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
    }
}