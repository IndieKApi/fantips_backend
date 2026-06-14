package com.funtip.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.funtip.entity.Donation;
import com.funtip.entity.Donation.DonationStatus;

@Repository
public interface DonationRepository extends JpaRepository<Donation, Long> {

    // Find by Razorpay order ID (used in webhook + verification)
    Optional<Donation> findByRazorpayOrderId(String razorpayOrderId);

    // All donations for a streamer
    List<Donation> findByStreamerIdOrderByCreatedAtDesc(Long streamerId);

    // Only successful donations
    List<Donation> findByStreamerIdAndStatusOrderByCreatedAtDesc(
            Long streamerId, DonationStatus status);

    // Count successful donations
    long countByStreamerIdAndStatus(Long streamerId, DonationStatus status);

    // OBS widget: last 24h donations for stream key
    List<Donation> findByStreamer_StreamKeyAndPaidAtAfter(
            String streamKey,
            LocalDateTime time,
            DonationStatus status
    );
}
