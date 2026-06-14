package com.funtip.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.funtip.DTOs.DonationResponse;
import com.funtip.entity.Donation;
import com.funtip.entity.Donation.DonationStatus;
import com.funtip.entity.Streamer;
import com.funtip.repository.DonationRepository;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TipService {

    @Value("${app.platform.fee:0.05}")
    private double platformFeeRate;

    private final StreamerRepository      streamerRepo;
    private final DonationRepository      donationRepo;
    private final AlertService            alertService;
    private final RazorpayOAuthService    razorpayOAuthService; // replaces CashfreeService

    // Character limits based on amount
    private static final Map<Double, Integer> CHAR_LIMITS = Map.of(
        100.0,  150,
        200.0,  200,
        500.0,  270,
        1000.0, 350,
        2000.0, 500,
        5000.0, 1000
    );

    // ── Get streamer public info for tip page ─────────────
    public Map<String, Object> getStreamerPublicInfo(String username) {

        Streamer streamer = streamerRepo.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Streamer not found"));

        if (streamer.getStatus() != Streamer.StreamerStatus.ACTIVE) {
            throw new RuntimeException("This streamer has not set up payments yet");
        }
        
 
        if (!streamer.isDonationPageActive()) {
        	 throw new RuntimeException("This streamer has not clear invoice payments");
        }

        return Map.of(
                "name",           streamer.getName(),
                "profilePicture", streamer.getProfilePictureUrl() != null
                                    ? streamer.getProfilePictureUrl() : "",
                "username",       streamer.getUsername(),
                "charLimits",     CHAR_LIMITS,
                // The public token is used by Checkout.js on the frontend
                "razorpayPublicToken", streamer.getRazorpayPublicToken() != null
                                    ? streamer.getRazorpayPublicToken() : ""
        );
    }

    // ── Get character limit for amount ────────────────────
    public int getCharLimit(double amount) {
        return CHAR_LIMITS.entrySet().stream()
                .filter(e -> amount >= e.getKey())
                .mapToInt(Map.Entry::getValue)
                .max()
                .orElse(100);
    }

    // ── Create Razorpay order on behalf of streamer ───────
    /**
     * Fan sends a tip to a streamer.
     * We create the Razorpay order using the streamer's OAuth access_token,
     * so the payment lands directly in the streamer's Razorpay account.
     * FanTip's platform fee is tracked and invoiced at month-end.
     */
    public Map<String, Object> createOrder(String username,
                                           double amount,
                                           String donorName,
                                           String donorEmail,
                                           String donorPhone,
                                           String message,
                                           boolean anonymous) {

        // Validate amount
        if (amount < 10) {
            throw new IllegalArgumentException("Minimum donation is ₹10");
        }

        // Validate message length
        int charLimit = getCharLimit(amount);
        if (message != null && message.length() > charLimit) {
            throw new IllegalArgumentException(
                "Message too long. Max " + charLimit
                + " characters for ₹" + (int) amount);
        }

        // Find streamer
        Streamer streamer = streamerRepo.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Streamer not found"));

        if (streamer.getStatus() != Streamer.StreamerStatus.ACTIVE) {
            throw new RuntimeException("Streamer has not connected their Razorpay account yet");
        }

        if (streamer.getRazorpayAccessToken() == null) {
            throw new RuntimeException("Streamer Razorpay account not connected");
        }

        // Calculate platform fee (tracked for month-end billing, NOT deducted from order)
        double fee            = Math.round(amount * platformFeeRate * 100.0) / 100.0;
        double streamerAmount = Math.round((amount - fee) * 100.0) / 100.0;

        // Receipt = our internal reference
        String receipt = "fantips_" + System.currentTimeMillis();

        // Convert ₹ to paise (Razorpay uses smallest currency unit)
        long amountPaise = Math.round(amount * 100);

        // Create order ON BEHALF of streamer using their OAuth access_token
        Map<String, Object> rzpResponse = razorpayOAuthService.createOrderForStreamer(
                streamer, amountPaise, receipt);

        String razorpayOrderId = rzpResponse != null ? (String) rzpResponse.get("id") : null;
        if (razorpayOrderId == null) {
            throw new RuntimeException("Failed to create Razorpay order — no order ID returned");
        }

        // Save donation to DB with CREATED status
        Donation donation = new Donation();
        donation.setStreamer(streamer);
        donation.setDonorName(anonymous ? null : donorName);
        donation.setDonorEmail(anonymous ? null : donorEmail);
        donation.setAnonymous(anonymous);
        donation.setAmount(amount);
        donation.setMessage(message);
        donation.setCharacterLimit(charLimit);
        donation.setStatus(DonationStatus.CREATED);
        donation.setRazorpayOrderId(razorpayOrderId);
        donation.setPlatformFee(fee);        // tracked for month-end billing
        donation.setStreamerAmount(streamerAmount);
        donation.setCreatedAt(LocalDateTime.now());

        donationRepo.save(donation);

        log.info("Order created: {} for streamer: {} amount: ₹{}",
                razorpayOrderId, username, amount);

        // Return to frontend — frontend uses public_token + order_id with Checkout.js
        return Map.of(
                "orderId",          razorpayOrderId,
                "razorpayKey",      streamer.getRazorpayPublicToken(),  // rzp_test_oauth_xxx
                "amount",           amountPaise,
                "currency",         "INR",
                "streamerName",     streamer.getDisplayName(),
                "charLimit",        charLimit,
                "receipt",          receipt
        );
    }

    // ── Verify payment via Razorpay webhook ──────────────
    public Map<String, Object> verifyPayment(String razorpayOrderId,
                                              String razorpayPaymentId) {

        Donation donation = donationRepo
                .findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + razorpayOrderId));

        // Mark as success
        donation.setStatus(DonationStatus.SUCCESS);
        donation.setRazorpayPaymentId(razorpayPaymentId);
        donation.setPaidAt(LocalDateTime.now());
        donationRepo.save(donation);

        log.info("Payment verified: {} amount: ₹{}", razorpayPaymentId, donation.getAmount());

        // Fire OBS alerts
        String donorDisplayName = donation.isAnonymous()
                ? "Anonymous"
                : (donation.getDonorName() != null
                        ? donation.getDonorName() : "Someone");

        alertService.onDonation(donation.getStreamer().getStreamKey(),
                donation.getStreamer().getEmail(),
                donorDisplayName,
                donation.getAmount(),
                donation.getMessage(),
                donation.getCreatedAt()
        );

        return Map.of(
                "status",  "SUCCESS",
                "message", "Payment verified successfully",
                "amount",  donation.getAmount(),
                "donor",   donorDisplayName
        );
    }

    // ── Mark payment as failed ────────────────────────────
    public void markFailed(String razorpayOrderId, String reason) {
        donationRepo.findByRazorpayOrderId(razorpayOrderId)
                .ifPresent(donation -> {
                    donation.setStatus(DonationStatus.FAILED);
                    donation.setFailureReason(reason);
                    donation.setFailedAt(LocalDateTime.now());
                    donationRepo.save(donation);
                    log.warn("Payment failed: {} reason: {}",
                            razorpayOrderId, reason);
                });
    }

    public List<DonationResponse> getLast24HoursDonations(String streamKey) {
        LocalDateTime last24h = LocalDateTime.now().minusHours(24);
        return donationRepo
                .findByStreamer_StreamKeyAndPaidAtAfter(streamKey, last24h, DonationStatus.SUCCESS)
                .stream()
                .map(d -> new DonationResponse(
                        d.isAnonymous() ? "Anonymous" : d.getDonorName(),
                        d.getAmount(),
                        d.getMessage(),
                        d.getPaidAt()
                ))
                .toList();
    }
}
