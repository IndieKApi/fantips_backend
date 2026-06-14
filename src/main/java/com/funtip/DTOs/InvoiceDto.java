package com.funtip.DTOs;

import com.funtip.entity.Invoice;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Clean DTO for invoice API responses.
 * Never expose raw entity internals (Streamer object, DB IDs) to the frontend.
 *
 * Status values (match InvoiceStatus enum exactly — frontend depends on these strings):
 *   PENDING | EMAIL_SENT | PAYMENT_INITIATED | PAID | OVERDUE | WAIVED
 */
@Data
@Builder
public class InvoiceDto {

    private String        invoiceNumber;
    private int           periodYear;
    private int           periodMonth;
    private LocalDate     periodStart;
    private LocalDate     periodEnd;

    // Amount breakdown — frontend shows GST tooltip on hover
    private BigDecimal    grossEarnings;
    private BigDecimal    platformFeePct;
    private BigDecimal    platformFeeAmount;
    private BigDecimal    gstPct;
    private BigDecimal    gstAmount;
    private BigDecimal    totalDue;

    // Status — sent as enum name string so frontend STATUS_CONFIG can key on it directly
    private String        status;

    // Payment failure details — populated when status = PAYMENT_FAILED
    private String        lastFailureReason;   // human-readable, shown in table row
    private String        lastFailureCode;     // e.g. "BAD_REQUEST_ERROR" — for support
    private Integer       paymentAttemptCount; // how many times payment has been tried

    private boolean       hasPdf;           // true when PDF is ready in S3
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;

    public static InvoiceDto from(Invoice invoice) {
        return InvoiceDto.builder()
                .invoiceNumber(invoice.getInvoiceNumber())
                .periodYear(invoice.getPeriodYear())
                .periodMonth(invoice.getPeriodMonth())
                .periodStart(invoice.getPeriodStart())
                .periodEnd(invoice.getPeriodEnd())
                .grossEarnings(invoice.getGrossEarnings())
                .platformFeePct(invoice.getPlatformFeePct())
                .platformFeeAmount(invoice.getPlatformFeeAmount())
                .gstPct(invoice.getGstPct())
                .gstAmount(invoice.getGstAmount())
                .totalDue(invoice.getTotalDue())
                .status(invoice.getStatus().name())
                .lastFailureReason(invoice.getLastFailureReason())
                .lastFailureCode(invoice.getLastFailureCode())
                .paymentAttemptCount(invoice.getPaymentAttemptCount())
                .hasPdf(invoice.getPdfS3Key() != null && !invoice.getPdfS3Key().isBlank())
                .paidAt(invoice.getPaidAt())
                .createdAt(invoice.getCreatedAt())
                .build();
    }
}