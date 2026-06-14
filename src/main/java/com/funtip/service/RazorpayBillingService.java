package com.funtip.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Razorpay BILLING service — uses FunTip's OWN Razorpay key+secret
 * to create orders that charge streamers the monthly platform fee.
 *
 * Authentication: Basic Auth using our key_id + key_secret.
 * No OAuth tokens involved — we are the merchant.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RazorpayBillingService {

    private static final String RAZORPAY_API = "https://api.razorpay.com/v1";

    @Value("${razorpay.billing.key-id}")
    private String keyId;

    @Value("${razorpay.billing.key-secret}")
    private String keySecret;

    @Value("${razorpay.billing.webhook-secret}")
    private String webhookSecret;

    // e.g. https://easeful-maxima-bombastic.ngrok-free.dev
    // or   https://app.funtip.in  in production
    @Value("${app.base-url}")
    private String appBaseUrl;

    private final RestTemplate restTemplate;

    // ─────────────────────────────────────────────────────────────
    // Order creation
    // ─────────────────────────────────────────────────────────────

    /**
     * Create a Razorpay order for the monthly billing fee.
     *
     * The callbackUrl is returned to the frontend so Razorpay Checkout
     * knows where to redirect after payment completes.
     *
     * @param invoiceNumber  our internal invoice number (used as receipt, max 40 chars)
     * @param amountPaise    amount in paise (₹999 = 99900 paise)
     * @param streamerEmail  for notes / support lookup
     * @return Razorpay order object: { id, amount, currency, receipt, ... }
     */
    public Map<String, Object> createBillingOrder(String invoiceNumber,
                                                   long amountPaise,
                                                   String streamerEmail) {
        log.info("Creating Razorpay billing order | invoice={} amount=₹{} streamer={}",
                invoiceNumber, amountPaise / 100, streamerEmail);

        Map<String, Object> body = new HashMap<>();
        body.put("amount",   amountPaise);
        body.put("currency", "INR");
        body.put("receipt",  invoiceNumber); // must be ≤ 40 chars

        Map<String, String> notes = new HashMap<>();
        notes.put("invoice_number", invoiceNumber);
        notes.put("streamer_email", streamerEmail);
        notes.put("purpose",        "FunTip monthly platform fee");
        body.put("notes", notes);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                    RAZORPAY_API + "/orders",
                    HttpMethod.POST,
                    new HttpEntity<>(body, buildAuthHeaders()),
                    Map.class
            );

            Map<String, Object> order = response.getBody();
            if (order == null || !order.containsKey("id")) {
                throw new RuntimeException("Razorpay returned empty/invalid order response");
            }

            log.info("Razorpay order created | orderId={} invoice={}", order.get("id"), invoiceNumber);
            return order;

        } catch (HttpClientErrorException e) {
            log.error("Razorpay API error | invoice={} status={} body={}",
                    invoiceNumber, e.getStatusCode(), e.getResponseBodyAsString());
            throw new RuntimeException("Failed to create Razorpay order: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error creating Razorpay order | invoice={}: {}",
                    invoiceNumber, e.getMessage(), e);
            throw new RuntimeException("Failed to create Razorpay order: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Checkout config (returned to frontend alongside orderId)
    // ─────────────────────────────────────────────────────────────

    /**
     * Build the full Razorpay Checkout config the frontend needs to open the payment modal.
     *
     * Frontend usage (JS):
     *   const rzp = new Razorpay(config);
     *   rzp.open();
     *
     * callback_url  → Razorpay POSTs payment result here after card/UPI flow
     * redirect      → true means Razorpay will redirect to callback_url on success
     *                 false means it fires the JS handler.open() callback instead.
     *                 For dashboard SPA, keep false and handle in JS handler.
     */
    public Map<String, Object> buildCheckoutConfig(String razorpayOrderId,
                                                    String invoiceNumber,
                                                    long amountPaise,
                                                    String streamerEmail,
                                                    String streamerName) {
        Map<String, Object> config = new HashMap<>();
        config.put("key",      keyId);          // rzp_test_xxx — safe to send to frontend
        config.put("order_id", razorpayOrderId);
        config.put("amount",   amountPaise);
        config.put("currency", "INR");
        config.put("name",     "FanTips");
        config.put("description", "Monthly platform fee — " + invoiceNumber);

        // Where Razorpay sends the user / posts payment data after completion.
        // This is your dashboard billing page — streamer lands back here after paying.
        config.put("callback_url", appBaseUrl + "/api/billing/payments/callback");
        config.put("redirect",     false); // false = SPA JS handler; true = hard redirect

        // Pre-fill streamer details so they don't have to type them in Razorpay modal
        Map<String, String> prefill = new HashMap<>();
        prefill.put("email", streamerEmail);
        prefill.put("name",  streamerName != null ? streamerName : streamerEmail);
        config.put("prefill", prefill);

        Map<String, String> notes = new HashMap<>();
        notes.put("invoice_number", invoiceNumber);
        config.put("notes", notes);

        // Restrict to relevant payment methods for B2B billing
        Map<String, Object> config_opts = new HashMap<>();
        config_opts.put("display", Map.of(
            "blocks", Map.of(
                "banks", Map.of("name", "Pay via UPI or Cards", "instruments", java.util.List.of(
                    Map.of("method", "upi"),
                    Map.of("method", "card"),
                    Map.of("method", "netbanking")
                ))
            ),
            "sequence", java.util.List.of("block.banks"),
            "preferences", Map.of("show_default_blocks", false)
        ));
        config.put("config", config_opts);

        return config;
    }

    // ─────────────────────────────────────────────────────────────
    // Webhook signature verification
    // ─────────────────────────────────────────────────────────────

    /**
     * Verify Razorpay webhook HMAC-SHA256 signature.
     * Always call this FIRST before processing any webhook event.
     */
    public boolean isValidWebhookSignature(String payload, String receivedSignature) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash     = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String computed = java.util.HexFormat.of().formatHex(hash);

            boolean valid = computed.equals(receivedSignature);
            if (!valid) {
                log.warn("Webhook signature mismatch | computed={} received={}",
                        computed, receivedSignature);
            }
            return valid;

        } catch (Exception e) {
            log.error("Webhook signature verification failed: {}", e.getMessage(), e);
            return false;
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────

    /**
     * Basic Auth header using our key_id:key_secret.
     * Used for all direct Razorpay API calls (order creation, fetch, refund etc.)
     */
    private HttpHeaders buildAuthHeaders() {
        String credentials = keyId + ":" + keySecret;
        String encoded     = Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Basic " + encoded);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    /** Safe to send to frontend — used to initialise Razorpay Checkout.js */
    public String getPublicKeyId() {
        return keyId;
    }
}