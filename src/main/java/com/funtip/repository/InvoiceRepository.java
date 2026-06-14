package com.funtip.repository;

import com.funtip.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    Optional<Invoice> findByRazorpayOrderId(String razorpayOrderId);

    List<Invoice> findByStreamerIdOrderByCreatedAtDesc(Long streamerId);

    Optional<Invoice> findByStreamerIdAndPeriodYearAndPeriodMonth(
            Long streamerId, int year, int month);

    @Query("""
        SELECT i FROM Invoice i
        WHERE i.streamer.id = :streamerId
          AND i.status IN ('PENDING', 'EMAIL_SENT', 'PAYMENT_INITIATED', 'OVERDUE')
        ORDER BY i.createdAt DESC
        """)
    List<Invoice> findUnpaidByStreamerId(@Param("streamerId") Long streamerId);

    /**
     * Find invoices that are unpaid AND whose email was sent more than 7 days ago.
     *
     * Key fix: uses emailSentAt (not createdAt) as grace period start.
     * The streamer can only pay after receiving the email, so the 7-day
     * countdown starts from when the email was sent.
     *
     * Also excludes PAYMENT_INITIATED — streamer has started paying, give them time.
     */
    @Query("""
        SELECT i FROM Invoice i
        WHERE i.status IN ('PENDING', 'EMAIL_SENT')
          AND i.emailSentAt IS NOT NULL
          AND i.emailSentAt < :cutoff
        """)
    List<Invoice> findOverdue(@Param("cutoff") LocalDateTime cutoff);

    @Query("SELECT MAX(i.id) FROM Invoice i WHERE i.periodYear = :year AND i.periodMonth = :month")
    Optional<Long> findMaxIdForPeriod(@Param("year") int year, @Param("month") int month);
    
 
    boolean existsByRazorpayPaymentId(String razorpayPaymentId);
    
    boolean existsByStreamerIdAndStatus(Long streamerId, Invoice.InvoiceStatus status);
    
}