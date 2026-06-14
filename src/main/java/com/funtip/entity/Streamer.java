package com.funtip.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Data;

@Entity
@Data
public class Streamer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    private String name;

    private String profilePictureUrl;

    private LocalDateTime lastLogin;

    @Column(unique = true)
    private String username;

    // ── Google OAuth tokens ──────────────────────────────
    @Column(length = 2048)
    private String googleAccessToken;

    @Column(length = 2048)
    private String googleRefreshToken;

    @Column(unique = true)
    private String streamKey;

    private LocalDateTime tokenExpiresAt;

    private String role = "USER";

    @Enumerated(EnumType.STRING)
    private StreamerStatus status = StreamerStatus.INCOMPLETE;

    // ── Billing / KYC fields ─────────────────────────────
    // Optional separate billing email (if null, fall back to login email)
    @Column(nullable = true)
    private String billingEmail;

    // GSTIN for GST invoices (optional — individuals may not have one)
    @Column(nullable = true, length = 15)
    private String gstNumber;

    // ── Razorpay OAuth tokens (Technology Partner flow) ──
    // Streamer connects their Razorpay account via OAuth.
    // We create donation orders ON BEHALF of the streamer using their access_token.
    @Column(length = 2048)
    private String razorpayAccessToken;   // Bearer token — expires in 90 days

    @Column(length = 2048)
    private String razorpayRefreshToken;  // Use to get new access_token before expiry (valid 180 days)

    @Column(length = 512)
    private String razorpayPublicToken;   // rzp_test_oauth_xxx — used in Checkout.js on frontend

    @Column(unique = true)
    private String razorpayAccountId;     // acc_XXXXX — Razorpay sub-merchant ID

    private LocalDateTime razorpayTokenExpiresAt;  // When access_token expires

    // ── OAuth state for CSRF prevention ──────────────────
    @Column(length = 128)
    private String razorpayOauthState;
    
    @Column(nullable = false)
    private boolean donationPageActive = false;

    // ── Convenience helpers ───────────────────────────────

    /** True when streamer has connected Razorpay and is ACTIVE. */
    public boolean isActive() {
        return status == StreamerStatus.ACTIVE;
    }

    /** Display name — falls back to email prefix if name is null. */
    public String getDisplayName() {
        return name != null && !name.isBlank() ? name : email.split("@")[0];
    }

    public enum StreamerStatus {
        INCOMPLETE,   // not yet connected Razorpay
        PENDING,      // OAuth initiated, awaiting callback
        ACTIVE        // Razorpay connected — can accept donations
    }
}
