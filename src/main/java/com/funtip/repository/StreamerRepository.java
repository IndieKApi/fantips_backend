package com.funtip.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.funtip.entity.Streamer;
import com.funtip.entity.Streamer.StreamerStatus;

@Repository
public interface StreamerRepository extends JpaRepository<Streamer, Long> {

    Optional<Streamer> findByEmail(String email);

    Optional<Streamer> findByStreamKey(String streamKey);

    Optional<Streamer> findByUsername(String username);

    boolean existsByUsername(String username);

    // For monthly invoice job — only ACTIVE streamers (those with Razorpay connected)
    @Query("SELECT s FROM Streamer s WHERE s.status = :status")
    List<Streamer> findAllByStatus(@Param("status") StreamerStatus status);

    // Convenience alias expected by InvoiceService
    default List<Streamer> findAllByIsActiveTrue() {
        return findAllByStatus(StreamerStatus.ACTIVE);
    }

    @Query("SELECT s FROM Streamer s WHERE s.status = 'ACTIVE' AND s.id = :id")
    Optional<Streamer> findActiveById(@Param("id") Long id);

    Optional<Streamer> findByRazorpayAccountId(String razorpayAccountId);
    
    Optional<Streamer> findByRazorpayOauthState(String state);
}
