package com.funtip.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.funtip.entity.Streamer;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controls whether a streamer's donation page is live.
 *
 * A donation page is ACTIVE only when:
 *   1. Streamer has completed Razorpay OAuth onboarding (status = ACTIVE)
 *   2. All invoices are paid (no overdue billing)
 *
 * This service is called by:
 *   - InvoiceService.markPaid()              → activate after payment
 *   - BillingCronJob (every Monday)          → deactivate if unpaid invoice exists
 *   - RazorpayWebhookController (revocation) → deactivate if OAuth revoked
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StreamerActivationService {

    private final StreamerRepository streamerRepository;

    /**
     * Activate donation page — called after successful payment.
     */
    @Transactional
    public void activate(Streamer streamer) {
        if (streamer.getStatus() == Streamer.StreamerStatus.ACTIVE
                && Boolean.TRUE.equals(streamer.isDonationPageActive())) {
            log.debug("Streamer {} donation page already active — skipping", streamer.getEmail());
            return;
        }

        streamer.setDonationPageActive(true);
        streamerRepository.save(streamer);

        log.info("Donation page ACTIVATED for streamer {}", streamer.getEmail());
    }

    /**
     * Deactivate donation page — called when payment is overdue or OAuth revoked.
     * Does NOT delete any data, only hides the donation page.
     */
    @Transactional
    public void deactivate(Streamer streamer) {
        if (Boolean.FALSE.equals(streamer.isDonationPageActive())) {
            log.debug("Streamer {} donation page already inactive — skipping", streamer.getEmail());
            return;
        }

        streamer.setDonationPageActive(false);
        streamerRepository.save(streamer);

        log.info("Donation page DEACTIVATED for streamer {} (reason: unpaid invoice or OAuth revocation)",
                streamer.getEmail());
    }
}