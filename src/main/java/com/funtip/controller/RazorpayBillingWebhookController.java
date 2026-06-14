package com.funtip.controller;

import com.funtip.entity.Streamer;
import com.funtip.repository.StreamerRepository;
import com.funtip.service.InvoiceService;
import com.funtip.service.RazorpayBillingService;
import com.funtip.service.StreamerActivationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

/**
 * POST /api/webhooks/razorpay/billing
 *
 * Configure this URL in Razorpay Dashboard → Webhooks:
 *   https://easeful-maxima-bombastic.ngrok-free.dev/api/webhooks/razorpay/billing  (dev)
 *   https://app.funtip.in/api/webhooks/razorpay/billing                            (prod)
 *
 * Events to enable in dashboard:
 *   ✅ payment.captured
 *   ✅ payment.failed
 *   ✅ account.app.authorization_revoked
 */
@Slf4j
@RestController
@RequestMapping("/api/webhooks/razorpay/billing")
@RequiredArgsConstructor
public class RazorpayBillingWebhookController {

    private final InvoiceService            invoiceService;
    private final RazorpayBillingService    razorpayBillingService;
    private final StreamerRepository        streamerRepository;
    private final StreamerActivationService streamerActivationService;

    @PostMapping
    public ResponseEntity<String> handleWebhook(
            @RequestBody String payload,
            @RequestHeader("X-Razorpay-Signature") String signature) {

        // Always verify signature first — rejects forged/random POST requests
        if (!razorpayBillingService.isValidWebhookSignature(payload, signature)) {
            log.warn("Billing webhook: invalid signature — rejecting");
            return ResponseEntity.status(400).body("Invalid signature");
        }

        JSONObject body  = new JSONObject(payload);
        String     event = body.getString("event");
        log.info("Billing webhook | event={}", event);

        return switch (event) {
            case "payment.captured"                   -> handlePaymentCaptured(body);
            case "payment.failed"                     -> handlePaymentFailed(body);
            case "account.app.authorization_revoked"  -> handleAuthorizationRevoked(body);
            default -> {
                log.debug("Billing webhook: unhandled event={}", event);
                yield ResponseEntity.ok("OK");
            }
        };
    }

    // ─────────────────────────────────────────────────────────────
    // Handlers
    // ─────────────────────────────────────────────────────────────

    private ResponseEntity<String> handlePaymentCaptured(JSONObject body) {
        try {
            JSONObject payment = body
                    .getJSONObject("payload")
                    .getJSONObject("payment")
                    .getJSONObject("entity");

            String orderId   = payment.getString("order_id");
            String paymentId = payment.getString("id");

            // markPaid is idempotent — safe if Razorpay retries
            invoiceService.markPaid(orderId, paymentId);

            log.info("Payment captured and invoice marked paid | orderId={} paymentId={}", orderId, paymentId);
            return ResponseEntity.ok("OK");

        } catch (Exception e) {
            log.error("Failed to process payment.captured: {}", e.getMessage(), e);
            return ResponseEntity.ok("OK");
        }
    }

    /**
     * payment.failed — streamer's payment attempt was declined/failed.
     *
     * We mark the invoice PAYMENT_FAILED and clear the Razorpay orderId so
     * the streamer can initiate a fresh payment attempt from the dashboard.
     *
     * Razorpay payload path:
     *   payload.payment.entity.id                → failedPaymentId
     *   payload.payment.entity.order_id          → razorpayOrderId
     *   payload.payment.entity.error_code        → e.g. "BAD_REQUEST_ERROR"
     *   payload.payment.entity.error_description → human-readable reason
     */
    private ResponseEntity<String> handlePaymentFailed(JSONObject body) {
        try {
            JSONObject payment = body
                    .getJSONObject("payload")
                    .getJSONObject("payment")
                    .getJSONObject("entity");

            String orderId          = payment.optString("order_id",          null);
            String failedPaymentId  = payment.optString("id",                null);
            String errorCode        = payment.optString("error_code",        "UNKNOWN");
            String errorDescription = payment.optString("error_description", "Payment failed");

            if (orderId == null || failedPaymentId == null) {
                log.warn("payment.failed webhook missing order_id or payment id — skipping");
                return ResponseEntity.ok("OK");
            }

            invoiceService.markPaymentFailed(orderId, failedPaymentId, errorCode, errorDescription);

            log.warn("Payment failed handled | orderId={} paymentId={} code={} reason={}",
                    orderId, failedPaymentId, errorCode, errorDescription);
            return ResponseEntity.ok("OK");

        } catch (Exception e) {
            log.error("Failed to process payment.failed webhook: {}", e.getMessage(), e);
            return ResponseEntity.ok("OK");
        }
    }

    private ResponseEntity<String> handleAuthorizationRevoked(JSONObject body) {
        String accountId = body.optString("account_id", null);

        if (accountId == null || accountId.isBlank()) {
            log.warn("authorization_revoked missing account_id");
            return ResponseEntity.ok("OK");
        }

        Optional<Streamer> streamerOpt = streamerRepository.findByRazorpayAccountId(accountId);

        streamerOpt.ifPresentOrElse(
                streamer -> {
                    streamer.setRazorpayAccessToken(null);
                    streamer.setRazorpayRefreshToken(null);
                    streamer.setRazorpayPublicToken(null);
                    streamer.setRazorpayAccountId(null);
                    streamer.setRazorpayTokenExpiresAt(null);
                    streamer.setStatus(Streamer.StreamerStatus.INCOMPLETE);
                    streamerRepository.save(streamer);

                    streamerActivationService.deactivate(streamer);
                    log.info("OAuth revoked | streamer={} accountId={}", streamer.getEmail(), accountId);
                },
                () -> log.warn("authorization_revoked: no streamer for accountId={}", accountId)
        );

        return ResponseEntity.ok("OK");
    }
}