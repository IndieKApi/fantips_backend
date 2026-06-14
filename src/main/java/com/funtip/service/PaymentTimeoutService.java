package com.funtip.service;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.funtip.entity.Invoice;
import com.funtip.repository.InvoiceRepository;

@Service
public class PaymentTimeoutService {

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final InvoiceRepository invoiceRepo;

    public PaymentTimeoutService(InvoiceRepository invoiceRepo) {
        this.invoiceRepo = invoiceRepo;
    }

    public void scheduleTimeoutCheck(Long invoiceId, String orderId) {

        scheduler.schedule(() -> {
            try {
                handleTimeout(invoiceId, orderId);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, 5, TimeUnit.MINUTES);
    }

    private void handleTimeout(Long invoiceId, String orderId) {

        Invoice invoice = invoiceRepo.findById(invoiceId).orElse(null);
        if (invoice == null) return;

        // If already paid → do nothing
        if (invoice.getStatus() == Invoice.InvoiceStatus.PAID) return;

        // If orderId changed → user retried → ignore old job
        if (!orderId.equals(invoice.getRazorpayOrderId())) return;

        // 🔥 Decide status
        if (invoice.getStatus() == Invoice.InvoiceStatus.PAYMENT_INITIATED) {
        	boolean isOverdue = false;

            if (invoice.getEmailSentAt() != null) {
                LocalDateTime cutoff = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).minusDays(7);
                isOverdue = invoice.getEmailSentAt().isBefore(cutoff);
            }
            if (isOverdue) {
                invoice.setStatus(Invoice.InvoiceStatus.OVERDUE);
            } else {
                invoice.setStatus(Invoice.InvoiceStatus.PENDING);
            }
        } else {
            invoice.setStatus(Invoice.InvoiceStatus.PENDING);
        }

        invoice.setRazorpayOrderId(null);
        invoiceRepo.save(invoice);

        System.out.println("Timeout handled for invoice " + invoice.getInvoiceNumber());
    }
}