package com.funtip.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.funtip.entity.InvoiceAuditLog;

@Repository
public interface InvoiceAuditLogRepository extends JpaRepository<InvoiceAuditLog, Long> {
    
    List<InvoiceAuditLog> findByInvoiceIdOrderByCreatedAtDesc(Long invoiceId);
}