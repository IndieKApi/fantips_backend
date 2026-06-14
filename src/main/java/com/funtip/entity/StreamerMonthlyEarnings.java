package com.funtip.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "streamer_monthly_earnings",
       uniqueConstraints = @UniqueConstraint(columnNames = {"streamer_id", "period_year", "period_month"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class StreamerMonthlyEarnings {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "streamer_id", nullable = false)
    private Streamer streamer;

    @Column(name = "period_year")  private int periodYear;
    @Column(name = "period_month") private int periodMonth;
    @Column(name = "period_start") private LocalDate periodStart;
    @Column(name = "period_end")   private LocalDate periodEnd;

    @Column(name = "gross_earnings",  precision = 12, scale = 2)
    private BigDecimal grossEarnings = BigDecimal.ZERO;

    @Column(name = "total_donations")
    private int totalDonations;

    // TRUE only if grossEarnings >= ₹100 — eligibility gate
    @Column(name = "is_eligible")
    private boolean eligible;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist public void onCreate() { createdAt = LocalDateTime.now(); }
}