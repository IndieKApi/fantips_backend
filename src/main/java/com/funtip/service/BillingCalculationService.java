package com.funtip.service;


import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure calculation logic — no DB, no I/O.
 * Easy to unit test in isolation.
 *
 * Fee logic:
 *   Platform fee = gross * 4%
 *   GST          = platform_fee * 18%
 *   Total due    = platform_fee + GST
 *
 * Example: gross = ₹10,000
 *   Platform fee = ₹400
 *   GST          = ₹72
 *   Total due    = ₹472
 */
@Slf4j
@Service
public class BillingCalculationService {

    private static final BigDecimal PLATFORM_FEE_PCT = new BigDecimal("4.00");
    private static final BigDecimal GST_PCT          = new BigDecimal("18.00");
    private static final BigDecimal HUNDRED          = new BigDecimal("100");

    // Minimum earnings to be eligible for invoice
    public static final BigDecimal MINIMUM_ELIGIBLE_EARNINGS = new BigDecimal("100.00");

    public boolean isEligible(BigDecimal grossEarnings) {
        if (grossEarnings == null) return false;
        return grossEarnings.compareTo(MINIMUM_ELIGIBLE_EARNINGS) >= 0;
    }

    public BillingResult calculate(BigDecimal grossEarnings) {
        BigDecimal platformFeeAmount = grossEarnings
                .multiply(PLATFORM_FEE_PCT)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);

        BigDecimal gstAmount = platformFeeAmount
                .multiply(GST_PCT)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);

        BigDecimal totalDue = platformFeeAmount.add(gstAmount);

        log.debug("Billing calc: gross={} fee={} gst={} total={}",
                grossEarnings, platformFeeAmount, gstAmount, totalDue);

        return BillingResult.builder()
                .grossEarnings(grossEarnings)
                .platformFeePct(PLATFORM_FEE_PCT)
                .platformFeeAmount(platformFeeAmount)
                .gstPct(GST_PCT)
                .gstAmount(gstAmount)
                .totalDue(totalDue)
                .build();
    }

    // Convert rupees to paise for Razorpay (₹472.00 → 47200)
    public long toPaise(BigDecimal rupees) {
        return rupees.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    @lombok.Builder @lombok.Getter
    public static class BillingResult {
        private BigDecimal grossEarnings;
        private BigDecimal platformFeePct;
        private BigDecimal platformFeeAmount;
        private BigDecimal gstPct;
        private BigDecimal gstAmount;
        private BigDecimal totalDue;
    }
}