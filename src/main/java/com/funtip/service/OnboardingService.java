package com.funtip.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.funtip.DTOs.PaymentDetailsRequest;
import com.funtip.DTOs.StreamerProfileResponse;
import com.funtip.DTOs.VendorStatusDto;
import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.funtip.entity.Streamer.StreamerStatus;
import com.funtip.entity.StreamerBankDetails;
import com.funtip.repository.StreamerBankDetailsRepository;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingService {

    private final StreamerRepository            streamerRepo;
    private final StreamerBankDetailsRepository bankRepo;
    private final RazorpayOAuthService          razorpayOAuthService;
    private final InvoiceService 				invoiceService;
    
    @Value("${app.frontend.url}")
    private String frontendUrl;
    

    // ── Get streamer profile ──────────────────────────────────
    public StreamerProfileResponse getStreamerProfile(String email) {
        Streamer streamer = findByEmail(email);
        
        boolean hasOverdue = hasOverdueInvoice(streamer.getId());

        String billingStatus = hasOverdue ? "OVERDUE" : "CLEAR";

        return StreamerProfileResponse.builder()
                .id(streamer.getId())
                .name(streamer.getName())
                .email(streamer.getEmail())
                .username(nullSafe(streamer.getUsername()))
                .profilePicture(nullSafe(streamer.getProfilePictureUrl()))
                .streamKey(nullSafe(streamer.getStreamKey()))
                .status(streamer.getStatus())// original
                .billingStatus(billingStatus)        // ✅ NEW
                .hasOverdueInvoice(hasOverdue)      // ✅ NEW
                .tipPageUrl(buildTipPageUrl(streamer))
                .build();
    }
    
    private boolean hasOverdueInvoice(Long streamerId) {
        return invoiceService.existsByStreamerIdAndStatus(
                streamerId,
                Invoice.InvoiceStatus.OVERDUE
        );
    }

    // ── Update username ───────────────────────────────────────
    public Map<String, Object> updateUsername(String email, String newUsername) {

        String cleaned = newUsername.toLowerCase()
                                    .replaceAll("[^a-z0-9_]", "")
                                    .trim();

        if (cleaned.length() < 3) {
            throw new IllegalArgumentException("Username must be at least 3 characters");
        }
        if (cleaned.length() > 30) {
            throw new IllegalArgumentException("Username must be under 30 characters");
        }

        boolean taken = streamerRepo.findByUsername(cleaned)
                .map(s -> !s.getEmail().equals(email))
                .orElse(false);

        if (taken) {
            throw new IllegalArgumentException("Username already taken");
        }

        Streamer streamer = findByEmail(email);
        streamer.setUsername(cleaned);
        streamerRepo.save(streamer);

        log.info("Username updated for {} → {}", email, cleaned);

        return Map.of(
                "username", cleaned,
                "message",  "Username updated successfully"
        );
    }

    // ── Submit bank details (informational / KYC only) ───────
    // NOTE: Payments are routed via Razorpay OAuth (not via bank details directly).
    // Bank details are collected for KYC compliance purposes only.
    public Map<String, Object> submitPaymentDetails(String email, PaymentDetailsRequest request) {

        if (request.getPaymentMethod() == null) {
            throw new IllegalArgumentException("paymentMethod is required");
        }

        switch (request.getPaymentMethod()) {
            case BANK_ACCOUNT:
                return submitBankDetails(
                        email,
                        request.getAccountHolderName(),
                        request.getAccountNumber(),
                        request.getIfscCode(),
                        request.getPanNumber(),
                        request.getPhone()
                );
            case UPI:
                return submitUpiDetails(
                        email,
                        request.getUpiVpa(),
                        request.getUpiAccountHolderName(),
                        request.getPanNumber(),
                        request.getPhone()
                );
            default:
                throw new IllegalArgumentException("Invalid payment method");
        }
    }

    public Map<String, Object> submitBankDetails(String email, String accountHolderName,
            String accountNumber, String ifscCode, String panNumber, String phone) {

        validateBankDetails(accountHolderName, accountNumber, ifscCode, panNumber, phone);

        Streamer streamer = findByEmail(email);

        StreamerBankDetails bank = bankRepo.findByStreamerId(streamer.getId())
                .orElseGet(StreamerBankDetails::new);

        bank.setStreamer(streamer);
        bank.setPaymentMethod(StreamerBankDetails.PaymentMethod.BANK_ACCOUNT);
        bank.setAccountHolderName(accountHolderName);
        bank.setAccountNumber(accountNumber);
        bank.setIfscCode(ifscCode.toUpperCase());
        bank.setPanNumber(panNumber.toUpperCase());
        bank.setPhone(phone);
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setUpiVpa("");
        bank.setUpiAccountHolder("");

        if (bank.getSubmittedAt() == null) {
            bank.setSubmittedAt(LocalDateTime.now());
        }

        bankRepo.save(bank);

        log.info("Bank details (KYC) submitted for: {}", email);

        return Map.of(
                "message",       "Bank details saved successfully",
                "paymentMethod", "BANK_ACCOUNT",
                "status",        streamer.getStatus().name(),
                "nextStep",      "Connect your Razorpay account to start accepting donations"
        );
    }

    public Map<String, Object> submitUpiDetails(String email, String upiVpa,
            String upiAccountHolderName, String panNumber, String phone) {

        Streamer streamer = findByEmail(email);

        StreamerBankDetails bank = bankRepo.findByStreamerId(streamer.getId())
                .orElseGet(StreamerBankDetails::new);

        bank.setStreamer(streamer);
        bank.setPaymentMethod(StreamerBankDetails.PaymentMethod.UPI);
        bank.setUpiVpa(upiVpa.toLowerCase());
        bank.setUpiAccountHolder(upiAccountHolderName);
        bank.setPanNumber(panNumber.toUpperCase());
        bank.setPhone(phone);
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setAccountHolderName("");
        bank.setAccountNumber("");
        bank.setIfscCode("");

        if (bank.getSubmittedAt() == null) {
            bank.setSubmittedAt(LocalDateTime.now());
        }

        bankRepo.save(bank);

        log.info("UPI details (KYC) submitted for: {}", email);

        return Map.of(
                "message",       "UPI details saved successfully",
                "paymentMethod", "UPI",
                "status",        streamer.getStatus().name(),
                "nextStep",      "Connect your Razorpay account to start accepting donations"
        );
    }

    // ── Get bank details ──────────────────────────────────────
    public Map<String, Object> getPaymentDetails(String email) {

        Streamer streamer = findByEmail(email);

        return bankRepo.findByStreamerId(streamer.getId())
                .map(bank -> {
                    Map<String, Object> res = new HashMap<>();
                    res.put("paymentMethod", bank.getPaymentMethod().name());
                    res.put("panNumber",     maskPan(bank.getPanNumber()));
                    res.put("phone",         bank.getPhone());
                    res.put("submittedAt",   bank.getSubmittedAt());

                    if (bank.getPaymentMethod() == StreamerBankDetails.PaymentMethod.BANK_ACCOUNT) {
                        res.put("accountHolderName", bank.getAccountHolderName());
                        res.put("accountNumber",     maskAccountNumber(bank.getAccountNumber()));
                        res.put("ifscCode",          bank.getIfscCode());
                    }
                    if (bank.getPaymentMethod() == StreamerBankDetails.PaymentMethod.UPI) {
                        res.put("upiVpa",          bank.getUpiVpa());
                        res.put("upiAccountHolder", bank.getUpiAccountHolder());
                    }
                    return res;
                })
                .orElse(Map.of("message", "No payment details found"));
    }

    // ── Get Razorpay OAuth connection status ──────────────────
    public VendorStatusDto getVendorStatus(String email) {

        Streamer streamer = findByEmail(email);

        String razorpayStatus = streamer.getRazorpayAccountId() != null
                ? "LINKED"
                : "NOT_LINKED";

        return VendorStatusDto.builder()
                .fantipStatus(streamer.getStatus().name())
                .razorpayStatus(razorpayStatus)
                .razorpayAccountId(streamer.getRazorpayAccountId() != null
                        ? streamer.getRazorpayAccountId() : "")
                .razorpayConnected(streamer.getRazorpayAccountId() != null)
                .build();
    }

    // ── Build Razorpay OAuth authorize URL ────────────────────
    public Map<String, Object> getRazorpayAuthorizeUrl(String email) {
        Streamer streamer = findByEmail(email);

        // Generate a CSRF state token and persist it
        String state = UUID.randomUUID().toString().replace("-", "");
        streamer.setRazorpayOauthState(state);
        streamer.setStatus(StreamerStatus.PENDING);
        streamerRepo.save(streamer);

        String url = razorpayOAuthService.buildAuthorizeUrl(state);

        log.info("Generated Razorpay OAuth URL for: {}", email);

        return Map.of(
                "authorizeUrl", url,
                "state",        state
        );
    }

    // ── Handle OAuth callback ─────────────────────────────────
    public String handleOAuthCallback(String code, String state) {

       Streamer streamer = streamerRepo.findByRazorpayOauthState(state)
                .orElseThrow(() -> new SecurityException("Invalid OAuth state"));
       
       String email = streamer.getEmail();

        // CSRF check
        if (!state.equals(streamer.getRazorpayOauthState())) {
            throw new SecurityException("Invalid OAuth state — possible CSRF attack");
        }

        // Exchange code for tokens
        Map<String, Object> result = razorpayOAuthService.exchangeCodeForTokens(email, code, state);

        // Clear the state nonce
        streamer = findByEmail(email); // re-fetch after token save
        streamer.setRazorpayOauthState(null);
        streamerRepo.save(streamer);
        
        return frontendUrl + "/profile?razorpay=success";
    }

    // ── Disconnect Razorpay ───────────────────────────────────
    public Map<String, Object> disconnectRazorpay(String email) {
        Streamer streamer = findByEmail(email);
        razorpayOAuthService.revokeAccess(streamer);

        return Map.of(
                "message", "Razorpay account disconnected",
                "status",  "INCOMPLETE"
        );
    }

    // ── Private helpers ───────────────────────────────────────
    private Streamer findByEmail(String email) {
        return streamerRepo.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + email));
    }

    private String buildTipPageUrl(Streamer streamer) {
        if (streamer.getStatus() == StreamerStatus.ACTIVE
                && streamer.getUsername() != null) {
            return  frontendUrl + "/tip/" + streamer.getUsername();
        }
        return "";
    }

    private void validateBankDetails(String accountHolderName, String accountNumber,
            String ifscCode, String panNumber, String phone) {
        if (accountHolderName == null || accountHolderName.isBlank())
            throw new IllegalArgumentException("Account holder name is required");
        if (accountNumber == null || accountNumber.length() < 9)
            throw new IllegalArgumentException("Valid account number is required");
        if (ifscCode == null || ifscCode.length() != 11)
            throw new IllegalArgumentException("Valid IFSC code is required");
        if (panNumber == null || !panNumber.toUpperCase().matches("[A-Z]{5}[0-9]{4}[A-Z]{1}"))
            throw new IllegalArgumentException("Valid PAN number is required");
        if (phone == null || !phone.matches("[0-9]{10}"))
            throw new IllegalArgumentException("Valid 10 digit phone number is required");
    }

    private String maskAccountNumber(String acc) {
        if (acc == null || acc.length() < 4) return "****";
        return "****" + acc.substring(acc.length() - 4);
    }

    private String maskPan(String pan) {
        if (pan == null || pan.length() < 4) return "****";
        return pan.substring(0, 2) + "****" + pan.substring(pan.length() - 1);
    }

    private String nullSafe(String value) {
        return value != null ? value : "";
    }
}
