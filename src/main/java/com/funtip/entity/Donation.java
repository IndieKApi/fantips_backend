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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Table(name = "donations")
@Data
public class Donation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "streamer_id", nullable = false)
    private Streamer streamer;

    // ── Donor info ────────────────────────────────────
    private String  donorName;
    private String  donorEmail;
    private boolean anonymous;

    // ── Donation details ──────────────────────────────
    @Column(nullable = false)
    private double amount;

    @Column(length = 1000)
    private String message;

    private int characterLimit;

    // ── Transaction lifecycle ─────────────────────────
    @Enumerated(EnumType.STRING)
    private DonationStatus status = DonationStatus.CREATED;

    // ── Razorpay payment tracking ─────────────────────
    // Order created on behalf of streamer via their OAuth access_token
    private String razorpayOrderId;    // Razorpay order ID (order_xxx)
    private String razorpayPaymentId;  // Razorpay payment ID (pay_xxx) — set after success
    private String failureReason;

    // ── Split tracking ────────────────────────────────
    // Streamer receives the full amount (minus Razorpay gateway fee).
    // FanTip's platform fee is invoiced separately at month-end.
    private double platformFee;       // FanTip's cut (recorded for month-end billing)
    private double streamerAmount;    // Amount streamer actually receives

    // ── Timestamps ────────────────────────────────────
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;
    private LocalDateTime failedAt;

    public enum DonationStatus {
        CREATED,
        PENDING,
        SUCCESS,
        FAILED,
        REFUNDED
    }
}
