package com.funtip.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.DTOs.PaymentDetailsRequest;
import com.funtip.service.OnboardingService;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/streamer")
@RequiredArgsConstructor
@Slf4j
public class OnboardingController {

    private final OnboardingService onboardingService;

    // ── Profile ───────────────────────────────────────────────
    @GetMapping("/me")
    public ResponseEntity<?> getMe(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(onboardingService.getStreamerProfile(email));
    }

    @PostMapping("/username")
    public ResponseEntity<?> updateUsername(
            @AuthenticationPrincipal String email,
            @RequestBody Map<String, String> body) {
        try {
            return ResponseEntity.ok(
                onboardingService.updateUsername(email, body.get("username"))
            );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ── KYC / Bank details (informational) ───────────────────
    @PostMapping("/payment-details")
    public ResponseEntity<?> submitPaymentDetails(
            @AuthenticationPrincipal String email,
            @RequestBody PaymentDetailsRequest request) {
        try {
            return ResponseEntity.ok(
                    onboardingService.submitPaymentDetails(email, request)
            );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/payment-details")
    public ResponseEntity<?> getPaymentDetails(
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(onboardingService.getPaymentDetails(email));
    }

    // ── Razorpay OAuth connection status ──────────────────────
    // GET /streamer/vendor-status
    @GetMapping("/vendor-status")
    public ResponseEntity<?> getVendorStatus(
            @AuthenticationPrincipal String email) {
        try {
            return ResponseEntity.ok(onboardingService.getVendorStatus(email));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ── Razorpay OAuth: Step 1 — Get authorize URL ────────────
    // GET /streamer/oauth/authorize
    // Frontend redirects streamer to the returned URL.
    // Razorpay will redirect back to /streamer/oauth/callback after approval.
    @GetMapping("/oauth/authorize")
    public ResponseEntity<?> getRazorpayAuthorizeUrl(
            @AuthenticationPrincipal String email) {
        try {
            return ResponseEntity.ok(
                    onboardingService.getRazorpayAuthorizeUrl(email)
            );
        } catch (Exception e) {
            log.error("Failed to build Razorpay OAuth URL for {}: {}", email, e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to initiate Razorpay connection"));
        }
    }

    // ── Razorpay OAuth: Step 2 — Handle callback ──────────────
    // GET /streamer/oauth/callback?code=XYZ&state=ABC
    // Called after Razorpay redirects back. Exchanges code for tokens, marks streamer ACTIVE.
    @GetMapping("/oauth/callback")
    public void razorpayCallback(
    		HttpServletResponse response,
            @RequestParam String code,
            @RequestParam String state) {
        try {
            String result = onboardingService.handleOAuthCallback(code, state);
            response.sendRedirect(result);
        } catch (SecurityException e) {
            log.error("OAuth CSRF check failed for {}: {}", e.getMessage());
            
        } catch (Exception e) {
            log.error("OAuth callback failed for {}: {}", e.getMessage());
        }
    }

    // ── Razorpay OAuth: Disconnect ────────────────────────────
    // DELETE /streamer/oauth/disconnect
    @DeleteMapping("/oauth/disconnect")
    public ResponseEntity<?> disconnectRazorpay(
            @AuthenticationPrincipal String email) {
        try {
            return ResponseEntity.ok(onboardingService.disconnectRazorpay(email));
        } catch (Exception e) {
            log.error("Failed to disconnect Razorpay for {}: {}", email, e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to disconnect Razorpay account"));
        }
    }
}
