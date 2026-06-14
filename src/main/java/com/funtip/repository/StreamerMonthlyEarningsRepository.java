package com.funtip.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.funtip.entity.StreamerMonthlyEarnings;

@Repository
public interface StreamerMonthlyEarningsRepository extends JpaRepository<StreamerMonthlyEarnings, Long> {

    Optional<StreamerMonthlyEarnings> findByStreamerIdAndPeriodYearAndPeriodMonth(
            Long streamerId, int year, int month);

    /**
     * Sums all SUCCESS donations for a streamer within a date range.
     * Uses CAST to compare LocalDateTime (paidAt) against LocalDate boundaries.
     */
    @Query("""
        SELECT COALESCE(SUM(d.amount), 0)
        FROM Donation d
        WHERE d.streamer.id = :streamerId
          AND d.paidAt >= :from
          AND d.paidAt < :toExclusive
          AND d.status = 'SUCCESS'
        """)
    BigDecimal sumDonationsByStreamerAndPeriod(
            @Param("streamerId") Long streamerId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive);

    @Query("""
        SELECT COUNT(d)
        FROM Donation d
        WHERE d.streamer.id = :streamerId
          AND d.paidAt >= :from
          AND d.paidAt < :toExclusive
          AND d.status = 'SUCCESS'
        """)
    int countDonationsByStreamerAndPeriod(
            @Param("streamerId") Long streamerId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive);
}
