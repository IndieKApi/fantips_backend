package com.funtip.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoices")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Invoice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "invoice_number", nullable = false, unique = true)
	private String invoiceNumber; // FT-2025-04-00042

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "streamer_id", nullable = false)
	private Streamer streamer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "earnings_id", nullable = false)
	private StreamerMonthlyEarnings earnings;

	@Column(name = "period_year")
	private int periodYear;
	@Column(name = "period_month")
	private int periodMonth;
	@Column(name = "period_start")
	private LocalDate periodStart;
	@Column(name = "period_end")
	private LocalDate periodEnd;

	// Amounts
	@Column(name = "gross_earnings", precision = 12, scale = 2)
	private BigDecimal grossEarnings;
	@Column(name = "platform_fee_pct", precision = 5, scale = 2)
	private BigDecimal platformFeePct;
	@Column(name = "platform_fee_amount", precision = 12, scale = 2)
	private BigDecimal platformFeeAmount;
	@Column(name = "gst_pct", precision = 5, scale = 2)
	private BigDecimal gstPct;
	@Column(name = "gst_amount", precision = 12, scale = 2)
	private BigDecimal gstAmount;
	@Column(name = "total_due", precision = 12, scale = 2)
	private BigDecimal totalDue;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private InvoiceStatus status = InvoiceStatus.PENDING;

	// S3 key — store the path, never the full URL (presigned URLs expire; key is
	// permanent)
	// Example: invoices/2025/04/FT-2025-04-00042.pdf
	@Column(name = "pdf_s3_key")
	private String pdfS3Key;
	@Column(name = "pdf_generated_at")
	private LocalDateTime pdfGeneratedAt;

	// Razorpay
	@Column(name = "razorpay_order_id")
	private String razorpayOrderId;
	@Column(name = "razorpay_payment_id")
	private String razorpayPaymentId;
	@Column(name = "paid_at")
	private LocalDateTime paidAt;

	// ── Payment failure tracking ──────────────────────────────
	// A streamer may fail and retry multiple times before succeeding.
	// We keep only the LAST failure details — full history is in logs.
	@Column(name = "last_failed_payment_id", length = 64)
	private String lastFailedPaymentId; // pay_xxx from Razorpay

	@Column(name = "last_failure_code", length = 64)
	private String lastFailureCode; // e.g. "BAD_REQUEST_ERROR"

	@Column(name = "last_failure_reason", length = 512)
	private String lastFailureReason; // human-readable, shown in dashboard

	@Column(name = "failed_at")
	private LocalDateTime failedAt;

	@Column(name = "payment_attempt_count")
	private Integer paymentAttemptCount = 0; // incremented on every failure

	// Email
	@Column(name = "email_sent_at")
	private LocalDateTime emailSentAt;
	@Column(name = "email_attempts")
	private int emailAttempts;
	@Column(name = "reminder_sent_at")
	private LocalDateTime reminderSentAt;

	@Column(name = "created_at")
	private LocalDateTime createdAt;
	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	@PrePersist
	public void onCreate() {
		createdAt = updatedAt = LocalDateTime.now();
	}

	@PreUpdate
	public void onUpdate() {
		updatedAt = LocalDateTime.now();
	}

	public enum InvoiceStatus {
		PENDING, EMAIL_SENT, PAYMENT_INITIATED, PAYMENT_FAILED, PAID, OVERDUE, WAIVED
	}
}