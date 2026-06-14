package com.funtip.DTOs;

import com.funtip.entity.StreamerBankDetails.PaymentMethod;
import lombok.Data;

@Data
public class PaymentDetailsRequest {

    private PaymentMethod paymentMethod;

    // ── Bank fields ─────────────────────
    private String accountHolderName;
    private String accountNumber;
    private String ifscCode;

    // ── UPI fields ──────────────────────
    private String upiVpa;
    private String upiAccountHolderName;

    // ── Common fields ───────────────────
    private String panNumber;
    private String phone;
}