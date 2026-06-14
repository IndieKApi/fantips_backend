package com.funtip.controller;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.funtip.repository.InvoiceRepository;
import com.funtip.repository.StreamerRepository;
import com.funtip.service.InvoiceService;
import com.funtip.service.PaymentTimeoutService;
import com.funtip.service.RazorpayBillingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * POST /api/billing/payments/{invoiceNumber}/initiate
 *
 * Returns the full Razorpay Checkout config the frontend needs
 * to call new window.Razorpay(config).open().
 *
 * Key fix: previously returned { razorpayOrderId, razorpayKeyId } which
 * are NOT valid Razorpay Checkout field names. Checkout expects { key, order_id }.
 * Now we call razorpayBillingService.buildCheckoutConfig() which returns
 * the correctly named fields.
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/payments")
@RequiredArgsConstructor
public class PaymentActionController {

    private final InvoiceService         invoiceService;
    private final InvoiceRepository      invoiceRepository;
    private final StreamerRepository     streamerRepository;
    private final RazorpayBillingService razorpayBillingService;
    private final PaymentTimeoutService  paymentTimeoutService; 

    @PostMapping("/{invoiceNumber}/initiate")
    public ResponseEntity<?> initiatePayment(
            @AuthenticationPrincipal String email,
            @PathVariable String invoiceNumber) {
        try {
            Streamer streamer = streamerRepository.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("Streamer not found: " + email));

            Invoice invoice = invoiceRepository.findByInvoiceNumber(invoiceNumber)
                    .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceNumber));

            // Ownership check
            if (!invoice.getStreamer().getId().equals(streamer.getId())) {
                log.warn("Ownership violation: {} tried to pay invoice {} (owned by {})",
                        email, invoiceNumber, invoice.getStreamer().getEmail());
                return ResponseEntity.status(403)
                        .body(Map.of("error", "Invoice does not belong to this streamer"));
            }

            // Already paid → block
            if (invoice.getStatus() == Invoice.InvoiceStatus.PAID) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Invoice " + invoiceNumber + " is already paid"));
            }

            long amountPaise = invoice.getTotalDue()
                    .multiply(BigDecimal.valueOf(100))
                    .longValue();

            // 🔥 ALWAYS create new order (no reuse)
            Map<String, Object> rzpOrder = razorpayBillingService.createBillingOrder(
                    invoiceNumber, amountPaise, streamer.getEmail());
            

            String razorpayOrderId = (String) rzpOrder.get("id");
            
            paymentTimeoutService.scheduleTimeoutCheck(invoice.getId(), razorpayOrderId);

            // overwrite old orderId (important)
            invoiceService.markPaymentInitiated(invoiceNumber, razorpayOrderId);

            log.info("New Razorpay order created (no reuse) | invoice={} orderId={} streamer={}",
                    invoiceNumber, razorpayOrderId, email);

            // Build checkout config
            Map<String, Object> checkoutConfig = razorpayBillingService.buildCheckoutConfig(
                    razorpayOrderId,
                    invoiceNumber,
                    amountPaise,
                    streamer.getEmail(),
                    streamer.getDisplayName()
            );

            return ResponseEntity.ok(checkoutConfig);

        } catch (IllegalArgumentException e) {
            log.warn("Payment initiation failed | invoice={} streamer={}: {}",
                    invoiceNumber, email, e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Unexpected error initiating payment | invoice={} streamer={}: {}",
                    invoiceNumber, email, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to initiate payment. Please try again."));
        }
    }
}