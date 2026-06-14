package com.funtip.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.funtip.entity.Invoice;
import com.funtip.entity.Invoice.InvoiceStatus;
import com.funtip.entity.InvoiceAuditLog;
import com.funtip.entity.Streamer;
import com.funtip.entity.StreamerMonthlyEarnings;
import com.funtip.repository.InvoiceAuditLogRepository;
import com.funtip.repository.InvoiceRepository;
import com.funtip.repository.StreamerMonthlyEarningsRepository;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final StreamerRepository                streamerRepo;
    private final StreamerMonthlyEarningsRepository earningsRepo;
    private final InvoiceRepository                 invoiceRepo;
    private final InvoiceAuditLogRepository         auditRepo;
    private final BillingCalculationService         calculator;
    private final InvoicePdfService                 pdfService;
    private final EmailService                      emailService;
    private final S3Service                         s3Service;
    private final StreamerActivationService         activationService;

    // ── Called by cron on 1st of every month ─────────────────

    @Transactional
    public void processMonthlyInvoicesForLastMonth() {
        YearMonth lastMonth   = YearMonth.now(ZoneId.of("Asia/Kolkata")).minusMonths(1);
        LocalDate periodStart = lastMonth.atDay(1);
        LocalDate periodEnd   = lastMonth.atEndOfMonth();

        log.info("=== Starting monthly invoice job for period {} to {} ===", periodStart, periodEnd);

        List<Streamer> activeStreamers = streamerRepo.findAllByIsActiveTrue();
        log.info("Found {} active streamers", activeStreamers.size());

        int processed = 0, skipped = 0, failed = 0;

        for (Streamer streamer : activeStreamers) {
            try {
                boolean invoiceCreated = processStreamer(streamer, lastMonth, periodStart, periodEnd);
                if (invoiceCreated) processed++; else skipped++;
            } catch (Exception e) {
                failed++;
                log.error("Failed to process streamer id={} name={}",
                        streamer.getId(), streamer.getDisplayName(), e);
            }
        }

        log.info("=== Invoice job complete: processed={} skipped={} failed={} ===",
                processed, skipped, failed);
    }

    // ── Per-streamer processing ───────────────────────────────

    @Transactional
    public boolean processStreamer(Streamer streamer, YearMonth period,
                                   LocalDate periodStart, LocalDate periodEnd) {

        // Guard — skip if already processed this streamer for this period
        Optional<StreamerMonthlyEarnings> existingEarnings = earningsRepo
                .findByStreamerIdAndPeriodYearAndPeriodMonth(
                        streamer.getId(), period.getYear(), period.getMonthValue());

        if (existingEarnings.isPresent()) {
            log.warn("Already processed streamer {} for period {} — skipping",
                    streamer.getDisplayName(), period);
            return false;
        }

        LocalDate periodEndExclusive = periodEnd.plusDays(1);

        // 1. Fetch earnings
        BigDecimal grossEarnings = earningsRepo.sumDonationsByStreamerAndPeriod(
                streamer.getId(),
                periodStart.atStartOfDay(),
                periodEndExclusive.atStartOfDay());

        int donationCount = earningsRepo.countDonationsByStreamerAndPeriod(
                streamer.getId(),
                periodStart.atStartOfDay(),
                periodEndExclusive.atStartOfDay());

        if (grossEarnings == null) grossEarnings = BigDecimal.ZERO;

        // 2. Save earnings summary regardless of eligibility
        StreamerMonthlyEarnings earningsSummary = StreamerMonthlyEarnings.builder()
                .streamer(streamer)
                .periodYear(period.getYear())
                .periodMonth(period.getMonthValue())
                .periodStart(periodStart)
                .periodEnd(periodEnd)
                .grossEarnings(grossEarnings)
                .totalDonations(donationCount)
                .eligible(calculator.isEligible(grossEarnings))
                .build();
        earningsRepo.save(earningsSummary);

        // 3. Eligibility check — skip if < ₹100
        if (!calculator.isEligible(grossEarnings)) {
            log.info("Skipping streamer id={} name={} — earnings ₹{} below ₹100 threshold",
                    streamer.getId(), streamer.getDisplayName(), grossEarnings);
            return false;
        }

        // 4. Calculate fee + GST
        BillingCalculationService.BillingResult billing = calculator.calculate(grossEarnings);

        // 5. Create invoice record (status = PENDING)
        String invoiceNumber = generateInvoiceNumber(period, streamer.getId());
        Invoice invoice = Invoice.builder()
                .invoiceNumber(invoiceNumber)
                .streamer(streamer)
                .earnings(earningsSummary)
                .periodYear(period.getYear())
                .periodMonth(period.getMonthValue())
                .periodStart(periodStart)
                .periodEnd(periodEnd)
                .grossEarnings(billing.getGrossEarnings())
                .platformFeePct(billing.getPlatformFeePct())
                .platformFeeAmount(billing.getPlatformFeeAmount())
                .gstPct(billing.getGstPct())
                .gstAmount(billing.getGstAmount())
                .totalDue(billing.getTotalDue())
                .status(InvoiceStatus.PENDING)
                .build();
        invoiceRepo.save(invoice);
        auditLog(invoice, null, InvoiceStatus.PENDING, "SYSTEM", "Invoice created by monthly cron");

        // 6. Generate PDF and upload to S3
        byte[] pdfBytes = pdfService.generateInvoicePdf(invoice);
        String s3Key = s3Service.uploadInvoicePdf(
                invoiceNumber, period.getYear(), period.getMonthValue(), pdfBytes);
        invoice.setPdfS3Key(s3Key);
        invoice.setPdfGeneratedAt(LocalDateTime.now());
        invoiceRepo.save(invoice);

        // 7. Send email with PDF attached
        emailService.sendInvoiceEmail(invoice, pdfBytes);
        invoice.setEmailSentAt(LocalDateTime.now());
        invoice.setEmailAttempts(invoice.getEmailAttempts() + 1);
        invoice.setStatus(InvoiceStatus.EMAIL_SENT);
        invoiceRepo.save(invoice);
        auditLog(invoice, InvoiceStatus.PENDING, InvoiceStatus.EMAIL_SENT, "SYSTEM", "Invoice email sent");

        log.info("Invoice {} created and emailed for streamer {} — total due ₹{}",
                invoiceNumber, streamer.getDisplayName(), billing.getTotalDue());
        return true;
    }

    // ── Mark payment initiated ────────────────────────────────

    @Transactional
    public void markPaymentInitiated(String invoiceNumber, String razorpayOrderId) {
        Invoice invoice = invoiceRepo.findByInvoiceNumber(invoiceNumber)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceNumber));
        InvoiceStatus old = invoice.getStatus();
        invoice.setRazorpayOrderId(razorpayOrderId);
        invoice.setStatus(InvoiceStatus.PAYMENT_INITIATED);
        invoiceRepo.save(invoice);
        auditLog(invoice, old, InvoiceStatus.PAYMENT_INITIATED, "SYSTEM",
                "Razorpay order created: " + razorpayOrderId);
    }

    // ── Webhook: payment success ──────────────────────────────

    @Transactional
    public void markPaid(String razorpayOrderId, String razorpayPaymentId) {
        Invoice invoice = invoiceRepo.findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() -> new RuntimeException(
                        "Invoice not found for order: " + razorpayOrderId));

        // Idempotency — ignore if already paid (Razorpay may retry webhooks)
        if (invoice.getStatus() == InvoiceStatus.PAID) {
            log.info("Invoice {} already marked PAID — ignoring duplicate webhook",
                    invoice.getInvoiceNumber());
            return;
        }

        InvoiceStatus old = invoice.getStatus();
        invoice.setRazorpayPaymentId(razorpayPaymentId);
        invoice.setStatus(InvoiceStatus.PAID);
        invoice.setPaidAt(LocalDateTime.now());
        invoiceRepo.save(invoice);
        auditLog(invoice, old, InvoiceStatus.PAID, "RAZORPAY_WEBHOOK",
                "Payment received: " + razorpayPaymentId);

        // Activate donation page after payment
        activationService.activate(invoice.getStreamer());

        log.info("Invoice {} marked PAID — payment {}", invoice.getInvoiceNumber(), razorpayPaymentId);
    }
    
    /**
     * Called by the Razorpay webhook (payment.failed).
     *
     * Key design decisions:
     *  - Status reverts to PENDING so the streamer sees "Pending" and can retry —
     *    not PAYMENT_INITIATED, because that implies an active open order.
     *  - We keep the last failure details for support lookup.
     *  - paymentAttemptCount is incremented so we can detect repeat failures.
     *  - Idempotent: if the same failedPaymentId arrives twice, we skip it.
     *
     * Razorpay payment.failed payload shape:
     *   payload.payment.entity.id            → failedPaymentId (pay_xxx)
     *   payload.payment.entity.order_id      → razorpayOrderId
     *   payload.payment.entity.error_code    → e.g. "BAD_REQUEST_ERROR"
     *   payload.payment.entity.error_description → human-readable reason
     */
    @Transactional
    public void markPaymentFailed(String razorpayOrderId,
                                   String failedPaymentId,
                                   String errorCode,
                                   String errorDescription) {

        Invoice invoice = invoiceRepo.findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No invoice found for razorpayOrderId: " + razorpayOrderId));

        // Idempotency
        if (failedPaymentId.equals(invoice.getLastFailedPaymentId())) {
            log.warn("Duplicate payment.failed webhook for paymentId={} — skipping", failedPaymentId);
            return;
        }

        // Already paid → ignore
        if (invoice.getStatus() == Invoice.InvoiceStatus.PAID) {
            log.warn("payment.failed received for already-PAID invoice {} — ignoring", invoice.getInvoiceNumber());
            return;
        }

        // 🔥 CHECK OVERDUE LOGIC
        boolean isOverdue = false;

        if (invoice.getEmailSentAt() != null) {
            LocalDateTime cutoff = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).minusDays(7);
            isOverdue = invoice.getEmailSentAt().isBefore(cutoff);
        }

        // 🔥 SET STATUS BASED ON CONDITION
        if (isOverdue) {
            invoice.setStatus(Invoice.InvoiceStatus.OVERDUE);
        } else {
            invoice.setStatus(Invoice.InvoiceStatus.PENDING);
        }

        // Store failure info
        invoice.setLastFailedPaymentId(failedPaymentId);
        invoice.setLastFailureCode(errorCode);
        invoice.setLastFailureReason(errorDescription);
        invoice.setFailedAt(LocalDateTime.now());

        Integer currentAttempts = invoice.getPaymentAttemptCount() == null ? 0 : invoice.getPaymentAttemptCount();
        invoice.setPaymentAttemptCount(currentAttempts + 1);

        // Clear orderId for retry
        invoice.setRazorpayOrderId(null);

        invoiceRepo.save(invoice);

        log.warn("Invoice {} payment failed | finalStatus={} attempts={} overdue={}",
                invoice.getInvoiceNumber(),
                invoice.getStatus(),
                invoice.getPaymentAttemptCount(),
                isOverdue);
    }
 

    // ── Daily overdue check — freeze exactly 7 days after email sent ──────

    /**
     * Called daily at midnight by InvoiceScheduler.
     *
     * Logic: if emailSentAt is more than 7 days ago AND invoice is still unpaid
     * → mark OVERDUE → deactivate page → send reminder.
     *
     * Uses emailSentAt (not createdAt) as the grace period start,
     * because the streamer can only pay after receiving the email.
     *
     * "Every Monday" was wrong — this must run daily so the freeze
     * happens on the exact 7th day regardless of weekday.
     */
    @Transactional
    public void markOverdueInvoices() {
        // cutoff = 7 days ago — invoices emailed before this are now overdue
        LocalDateTime cutoff = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).minusDays(7);
        List<Invoice> overdue = invoiceRepo.findOverdue(cutoff);

        if (overdue.isEmpty()) {
            log.info("No overdue invoices found");
            return;
        }

        for (Invoice inv : overdue) {
            InvoiceStatus old = inv.getStatus();
            inv.setStatus(InvoiceStatus.OVERDUE);
            invoiceRepo.save(inv);
            auditLog(inv, old, InvoiceStatus.OVERDUE, "SYSTEM",
                    "Auto-marked overdue — 7 days since email sent on " + inv.getEmailSentAt());

            // Freeze streamer donation page
            activationService.deactivate(inv.getStreamer());

            // Send reminder email
            try {
                emailService.sendReminderEmail(inv);
                inv.setReminderSentAt(LocalDateTime.now());
                invoiceRepo.save(inv);
            } catch (Exception e) {
                log.error("Failed to send reminder for invoice {}: {}",
                        inv.getInvoiceNumber(), e.getMessage());
            }
        }

        log.info("Marked {} invoices as OVERDUE and deactivated streamer pages", overdue.size());
    }

    // ── Helpers ───────────────────────────────────────────────

    private String generateInvoiceNumber(YearMonth period, Long streamerId) {
        return String.format("FT-%d-%02d-%05d",
                period.getYear(), period.getMonthValue(), streamerId);
    }

    private void auditLog(Invoice invoice, InvoiceStatus oldStatus, InvoiceStatus newStatus,
                          String changedBy, String note) {
        auditRepo.save(InvoiceAuditLog.builder()
                .invoice(invoice)
                .oldStatus(oldStatus != null ? oldStatus.name() : null)
                .newStatus(newStatus.name())
                .changedBy(changedBy)
                .note(note)
                .build());
    }
    
    public boolean existsByStreamerIdAndStatus(Long streamerId, Invoice.InvoiceStatus status) {
        return invoiceRepo.existsByStreamerIdAndStatus(streamerId, status);
    }
}