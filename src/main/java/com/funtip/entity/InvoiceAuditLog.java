package com.funtip.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_audit_log")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class InvoiceAuditLog {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "old_status") private String oldStatus;
    @Column(name = "new_status") private String newStatus;
    @Column(name = "changed_by") private String changedBy;  // "SYSTEM" or admin email
    @Column(name = "note")       private String note;
    @Column(name = "created_at") private LocalDateTime createdAt;

    @PrePersist public void onCreate() { createdAt = LocalDateTime.now(); }
}