package com.funtip.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * Stores the streamer's bank/UPI details for informational/KYC purposes.
 * NOTE: With Razorpay OAuth, payouts go directly to the streamer's Razorpay account.
 * This entity is kept for compliance/display, but payment routing is handled via OAuth tokens on Streamer.
 */
@Entity
@Table(name = "streamer_bank_details")
@Data
public class StreamerBankDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "streamer_id", nullable = false, unique = true)
    private Streamer streamer;

    // ── Payment method ────────────────────────────────
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    // ── Bank account fields ───────────────────────────
    @Column(nullable = true)
    private String accountHolderName;
    @Column(nullable = true)
    private String accountNumber;
    private String ifscCode;

    // ── UPI fields ────────────────────────────────────
    @Column(nullable = true)
    private String upiVpa;
    @Column(nullable = true)
    private String upiAccountHolder;

    // ── Common KYC fields ─────────────────────────────
    @Column(nullable = true)
    private String panNumber;

    @Column(nullable = true)
    private String phone;

    // ── Razorpay OAuth status (replaces Cashfree vendor tracking) ────────
    // The actual OAuth tokens are stored on the Streamer entity.
    // This field tracks whether the streamer's Razorpay account is linked.
    @Column(nullable = true)
    private String razorpayLinkedStatus; // "LINKED" | "NOT_LINKED" | "REVOKED"

    // ── Timestamps ────────────────────────────────────
    private LocalDateTime submittedAt;
    private LocalDateTime updatedAt;

    public enum PaymentMethod {
        BANK_ACCOUNT,
        UPI
    }
}
