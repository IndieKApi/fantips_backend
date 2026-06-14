package com.funtip.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.DTOs.DonationResponse;
import com.funtip.service.TipService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.fasterxml.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/tip")
@RequiredArgsConstructor
@Slf4j
public class TipController {

    private final TipService   tipService;
    private final ObjectMapper objectMapper;

    @Value("${razorpay.webhook.secret}")
    private String webhookSecret;

    // ── Get streamer public info ───────────────────────────────
    // GET /tip/{username}/info
    @GetMapping("/{username}/info")
    public ResponseEntity<?> getStreamerInfo(@PathVariable String username) {
        try {
            return ResponseEntity.ok(tipService.getStreamerPublicInfo(username));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ── Create payment order ───────────────────────────────────
    // POST /tip/{username}/order
    // Creates a Razorpay order on behalf of the streamer using their OAuth access_token.
    // The frontend then opens Razorpay Checkout with the returned orderId + razorpayKey.
    @PostMapping("/{username}/order")
    public ResponseEntity<?> createOrder(
            @PathVariable String username,
            @RequestBody Map<String, Object> body) {
        try {
            return ResponseEntity.ok(tipService.createOrder(
                    username,
                    Double.parseDouble(body.get("amount").toString()),
                    (String) body.get("donorName"),
                    (String) body.get("donorEmail"),
                    (String) body.get("donorPhone"),
                    (String) body.get("message"),
                    Boolean.parseBoolean(body.getOrDefault("anonymous", "false").toString())
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Order creation failed: {}", e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to create order"));
        }
    }

    // ── Razorpay Donation Webhook ──────────────────────────────
    // POST /tip/webhook
    // Razorpay calls this after a fan's payment is captured.
    // We verify the HMAC-SHA256 signature then mark the donation as SUCCESS.
    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String rawBody) {

        log.info("Donation webhook received");

        try {
            // Step 1: Verify webhook signature
            if (!isValidSignature(rawBody, signature)) {
                log.error("Invalid Razorpay donation webhook signature");
                return ResponseEntity.status(400)
                        .body(Map.of("status", "invalid signature"));
            }

            // Step 2: Parse payload
            @SuppressWarnings("unchecked")
            Map<String, Object> webhookData = objectMapper.readValue(rawBody, Map.class);

            String event = (String) webhookData.get("event");
            log.info("Donation webhook event: {}", event);

            // Step 3: Handle payment.captured event
            if ("payment.captured".equals(event)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> payload = (Map<String, Object>) webhookData.get("payload");
                @SuppressWarnings("unchecked")
                Map<String, Object> paymentEntity = (Map<String, Object>)
                        ((Map<String, Object>) payload.get("payment")).get("entity");

                String orderId   = (String) paymentEntity.get("order_id");
                String paymentId = (String) paymentEntity.get("id");

                tipService.verifyPayment(orderId, paymentId);
                log.info("Donation payment.captured processed: orderId={}", orderId);

            } else if ("payment.failed".equals(event)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> payload = (Map<String, Object>) webhookData.get("payload");
                @SuppressWarnings("unchecked")
                Map<String, Object> paymentEntity = (Map<String, Object>)
                        ((Map<String, Object>) payload.get("payment")).get("entity");

                String orderId = (String) paymentEntity.get("order_id");
                String reason  = (String) paymentEntity.getOrDefault("error_description", "Payment failed");
                tipService.markFailed(orderId, reason);
                log.warn("Donation payment.failed processed: orderId={}", orderId);
            }

            return ResponseEntity.ok(Map.of("status", "webhook processed"));

        } catch (Exception e) {
            log.error("Donation webhook processing error: {}", e.getMessage());
            // Always return 200 to Razorpay to prevent retries for non-signature errors
            return ResponseEntity.ok(Map.of("status", "webhook received"));
        }
    }

    // ── OBS: Last 24h donations for stream key ────────────────
    @GetMapping("/{streamKey}/donations")
    public List<DonationResponse> getDonations(@PathVariable String streamKey) {
        return tipService.getLast24HoursDonations(streamKey);
    }

    // ── Signature verification (HMAC-SHA256) ─────────────────
    private boolean isValidSignature(String payload, String signature) {
        if (signature == null || signature.isBlank()) {
            log.warn("Missing Razorpay webhook signature header");
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash     = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String computed = java.util.HexFormat.of().formatHex(hash);
            return computed.equals(signature);
        } catch (Exception e) {
            log.error("Signature verification error: {}", e.getMessage());
            return false;
        }
    }
}
