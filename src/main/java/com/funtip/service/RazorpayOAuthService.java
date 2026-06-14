package com.funtip.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import com.funtip.entity.Streamer;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;


/**
 * Handles Razorpay OAuth for Technology Partner flow.
 *
 * Flow:
 *  1. Partner redirects streamer to Razorpay authorize URL  → streamer logs in & approves
 *  2. Razorpay redirects back to /streamer/oauth/callback?code=XYZ&state=ABC
 *  3. We exchange code → access_token + refresh_token + razorpay_account_id
 *  4. Store tokens on Streamer entity  → streamer is now ACTIVE
 *  5. For every donation order, use streamer's access_token as Bearer auth
 *  6. Refresh access_token when it expires (every 90 days)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RazorpayOAuthService {

    // ── Config ───────────────────────────────────────────────────────────
    @Value("${razorpay.oauth.client.id}")
    private String clientId;

    @Value("${razorpay.oauth.client.secret}")
    private String clientSecret;

    @Value("${razorpay.oauth.redirect.uri}")
    private String redirectUri;

    @Value("${razorpay.oauth.mode}")
    private String mode; // "test" or "live"

    @Value("${app.frontend.url}")
    private String frontendUrl;

    // Razorpay auth base URL
    private static final String AUTH_BASE  = "https://auth.razorpay.com";
    private static final String API_BASE   = "https://api.razorpay.com/v1";

    private final RestTemplate       restTemplate;
    private final StreamerRepository streamerRepo;

    // ── Step 1: Build authorize URL ──────────────────────────────────────
    /**
     * Returns the URL to redirect the streamer to for OAuth authorization.
     * The frontend should redirect the streamer to this URL.
     *
     * @param state  random CSRF-prevention string (store in DB/session before redirecting)
     */
    public String buildAuthorizeUrl(String state) {
        return AUTH_BASE + "/authorize"
                + "?client_id=" + clientId
                + "&response_type=code"
                + "&redirect_uri=" + java.net.URLEncoder.encode(redirectUri, java.nio.charset.StandardCharsets.UTF_8)
                + "&scope=read_write"
                + "&state=" + state;
    }

    // ── Step 2: Exchange code for tokens ─────────────────────────────────
    /**
     * Called from the OAuth callback endpoint.
     * Exchanges the authorization code for access_token + refresh_token.
     * Saves tokens on the streamer and marks them ACTIVE.
     *
     * @param email  the currently logged-in streamer's email (from JWT)
     * @param code   URL-decoded authorization code from Razorpay redirect
     * @param state  state value returned by Razorpay (must match what was stored)
     */
    public Map<String, Object> exchangeCodeForTokens(String email, String code, String state) {
        log.info("Exchanging Razorpay OAuth code for streamer: {}", email);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("client_id",     clientId);
        requestBody.put("client_secret", clientSecret);
        requestBody.put("grant_type",    "authorization_code");
        requestBody.put("redirect_uri",  redirectUri);
        requestBody.put("code",          code);
        requestBody.put("mode",          mode);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    AUTH_BASE + "/token", request, Map.class);

            Map<String, Object> body = response.getBody();
            if (body == null) {
                throw new RuntimeException("Empty response from Razorpay token endpoint");
            }

            String accessToken        = (String) body.get("access_token");
            String publicToken        = (String) body.get("public_token");
            String refreshToken       = (String) body.get("refresh_token");
            String razorpayAccountId  = (String) body.get("razorpay_account_id");
            Integer expiresIn         = (Integer) body.get("expires_in"); // seconds

            // Persist tokens on streamer
            System.out.println(email);
            log.info(email);
            Streamer streamer = streamerRepo.findByEmail(email)
                    .orElseThrow(() -> new RuntimeException("Streamer not found: " + email));

            streamer.setRazorpayAccessToken(accessToken);
            streamer.setRazorpayPublicToken(publicToken);
            streamer.setRazorpayRefreshToken(refreshToken);
            streamer.setRazorpayAccountId(razorpayAccountId);
            streamer.setRazorpayTokenExpiresAt(
                    LocalDateTime.now().plusSeconds(expiresIn != null ? expiresIn : 7776000L) // 90 days default
            );
            // OAuth connected → mark ACTIVE
            streamer.setStatus(Streamer.StreamerStatus.ACTIVE);
            streamerRepo.save(streamer);

            log.info("Razorpay OAuth connected for streamer: {} accountId: {}", email, razorpayAccountId);
            
            try {
                createWebhookForCreator(accessToken);
                log.info("Webhook created for streamer: {}", email);
            } catch (Exception e) {
                log.warn("Webhook creation failed for {} (non-fatal): {}", email, e.getMessage());
                // OAuth is still successful — don't rethrow
            }
            
            return Map.of(
                    "message",          "Razorpay account connected successfully",
                    "accountId",        razorpayAccountId != null ? razorpayAccountId : "",
                    "publicToken",      publicToken != null ? publicToken : "",
                    "status",           "ACTIVE"
            );

        } catch (Exception e) {
            log.error("Failed to exchange Razorpay OAuth code for {}: {}", email, e.getMessage());
            throw new RuntimeException("Failed to connect Razorpay account: " + e.getMessage());
        }
    }

    // ── Step 3: Refresh access token ─────────────────────────────────────
    /**
     * Refreshes the access token using the stored refresh token.
     * Should be called automatically before API calls when token is near expiry.
     */
    public void refreshAccessToken(Streamer streamer) {
        log.info("Refreshing Razorpay access token for streamer: {}", streamer.getEmail());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("client_id",     clientId);
        requestBody.put("client_secret", clientSecret);
        requestBody.put("grant_type",    "refresh_token");
        requestBody.put("refresh_token", streamer.getRazorpayRefreshToken());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    AUTH_BASE + "/token", request, Map.class);

            Map<String, Object> body = response.getBody();
            if (body == null) throw new RuntimeException("Empty refresh response");

            streamer.setRazorpayAccessToken((String) body.get("access_token"));
            streamer.setRazorpayPublicToken((String) body.get("public_token"));
            streamer.setRazorpayRefreshToken((String) body.get("refresh_token"));
            Integer expiresIn = (Integer) body.get("expires_in");
            streamer.setRazorpayTokenExpiresAt(
                    LocalDateTime.now().plusSeconds(expiresIn != null ? expiresIn : 7776000L));
            streamerRepo.save(streamer);

            log.info("Access token refreshed for streamer: {}", streamer.getEmail());

        } catch (Exception e) {
            log.error("Failed to refresh token for {}: {}", streamer.getEmail(), e.getMessage());
            throw new RuntimeException("Token refresh failed: " + e.getMessage());
        }
    }

    // ── Step 4: Create Razorpay order ON BEHALF of streamer ─────────────
    /**
     * Creates a payment order using the streamer's OAuth access_token.
     * Razorpay will credit the payment to the streamer's account.
     *
     * @param streamer    the streamer (client) on whose behalf the order is created
     * @param amountPaise amount in paise (₹1 = 100 paise)
     * @param receipt     unique receipt identifier (our internal order ref)
     */
    public Map<String, Object> createOrderForStreamer(Streamer streamer,
                                                       long amountPaise,
                                                       String receipt) {
        // Auto-refresh if token is near expiry (within 1 hour)
        if (streamer.getRazorpayTokenExpiresAt() != null &&
                streamer.getRazorpayTokenExpiresAt().isBefore(LocalDateTime.now().plusHours(1))) {
            refreshAccessToken(streamer);
            // Re-fetch after refresh so we have the latest token
            streamer = streamerRepo.findById(streamer.getId())
                    .orElseThrow(() -> new RuntimeException("Streamer not found after token refresh"));
        }

        String accessToken = streamer.getRazorpayAccessToken();
        if (accessToken == null || accessToken.isBlank()) {
            throw new RuntimeException("Streamer has not connected Razorpay account");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("amount",   amountPaise);
        requestBody.put("currency", "INR");
        requestBody.put("receipt",  receipt);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    API_BASE + "/orders", request, Map.class);

            Map<String, Object> body = response.getBody();
            log.info("Razorpay order created for streamer {}: {}", streamer.getEmail(), body);
            return body;

        } catch (Exception e) {
            log.error("Failed to create Razorpay order for {}: {}", streamer.getEmail(), e.getMessage());
            throw new RuntimeException("Failed to create payment order: " + e.getMessage());
        }
    }

    // ── Step 5: Create billing order (charge streamer monthly fee) ───────
    /**
     * Creates an order to charge the streamer (our client) their monthly platform fee.
     * Uses OUR Razorpay key (not the streamer's token) since we are charging them.
     */
    public Map<String, Object> createBillingOrder(String invoiceNumber,
                                                    long amountPaise,
                                                    String streamerEmail) {
        log.info("Creating billing order for streamer {} invoice {} amount paise {}",
                streamerEmail, invoiceNumber, amountPaise);

        HttpHeaders headers = new HttpHeaders();
        // Use our own Razorpay key+secret for billing (not the streamer's token)
        String credentials = clientId + ":" + clientSecret;
        String encoded = java.util.Base64.getEncoder().encodeToString(
                credentials.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        headers.set("Authorization", "Basic " + encoded);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("amount",   amountPaise);
        requestBody.put("currency", "INR");
        requestBody.put("receipt",  invoiceNumber);
        Map<String, String> notes = new HashMap<>();
        notes.put("invoice_number", invoiceNumber);
        notes.put("streamer_email", streamerEmail);
        requestBody.put("notes", notes);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    API_BASE + "/orders", request, Map.class);
            return response.getBody();
        } catch (Exception e) {
            log.error("Failed to create billing order for {}: {}", streamerEmail, e.getMessage());
            throw new RuntimeException("Failed to create billing order: " + e.getMessage());
        }
    }

    // ── Disconnect / Revoke ───────────────────────────────────────────────
    /**
     * Revokes the access token for the given streamer (disconnects Razorpay).
     */
    public void revokeAccess(Streamer streamer) {
        if (streamer.getRazorpayAccessToken() == null) return;

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("client_id",       clientId);
        requestBody.put("client_secret",   clientSecret);
        requestBody.put("token_type_hint", "access_token");
        requestBody.put("token",           streamer.getRazorpayAccessToken());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

        try {
            restTemplate.postForEntity(AUTH_BASE + "/revoke", request, Map.class);

            streamer.setRazorpayAccessToken(null);
            streamer.setRazorpayPublicToken(null);
            streamer.setRazorpayRefreshToken(null);
            streamer.setRazorpayAccountId(null);
            streamer.setRazorpayTokenExpiresAt(null);
            streamer.setStatus(Streamer.StreamerStatus.INCOMPLETE);
            streamerRepo.save(streamer);

            log.info("Razorpay access revoked for streamer: {}", streamer.getEmail());
        } catch (Exception e) {
            log.warn("Failed to revoke Razorpay access for {}: {}", streamer.getEmail(), e.getMessage());
        }
    }

    // ── Helper: get valid access token (refresh if needed) ───────────────
    public String getValidAccessToken(Streamer streamer) {
        if (streamer.getRazorpayTokenExpiresAt() != null &&
                streamer.getRazorpayTokenExpiresAt().isBefore(LocalDateTime.now().plusHours(1))) {
            refreshAccessToken(streamer);
            streamer = streamerRepo.findById(streamer.getId()).orElseThrow();
        }
        String token = streamer.getRazorpayAccessToken();
        if (token == null || token.isBlank()) {
            throw new RuntimeException("Streamer Razorpay account not connected");
        }
        return token;
    }
    
    @Value("${razorpay.webhook.secret}")
    private String webhookSecret;
    
    @Value("${app.webhook.base-url}")
    private String webhookBaseUrl;

    public void createWebhookForCreator(String accessToken) {
        // 1. Check existing webhooks
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map> existing = restTemplate.exchange(
            API_BASE + "/webhooks", HttpMethod.GET,
            new HttpEntity<>(headers), Map.class
        );
        List<Map<String, Object>> items = (List<Map<String, Object>>)
            ((Map<?, ?>) existing.getBody()).get("items");
        
        boolean alreadyRegistered = items != null && items.stream()
            .anyMatch(w -> (webhookBaseUrl + "/tip/webhook").equals(w.get("url")));

        if (alreadyRegistered) {
            log.info("Webhook already registered, skipping creation");
            return;
        }

        // 2. Create webhook
        Map<String, Object> body = new HashMap<>();
        body.put("url", webhookBaseUrl + "/tip/webhook");

        Map<String, Boolean> events = new HashMap<>();
        events.put("payment.captured", true);
        events.put("payment.failed", true);
        body.put("events", events);
        body.put("secret", webhookSecret);

        restTemplate.postForEntity(
            API_BASE + "/webhooks",
            new HttpEntity<>(body, headers),
            Map.class
        );
    }
}
