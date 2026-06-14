package com.funtip.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.DTOs.InvoiceDto;
import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.funtip.repository.InvoiceRepository;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Dashboard invoice listing endpoints.
 *
 * Authentication: JWT → @AuthenticationPrincipal resolves to streamer email.
 * We look up the streamer by email — frontend never sends a raw Long ID.
 *
 * GET /api/billing/invoices        → all invoices (newest first)
 * GET /api/billing/invoices/unpaid → pending/initiated/overdue only
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/invoices")
@RequiredArgsConstructor
public class InvoiceDashboardController {

    private final InvoiceRepository  invoiceRepository;
    private final StreamerRepository streamerRepository;

    @GetMapping
    public ResponseEntity<?> getInvoices(@AuthenticationPrincipal String email) {
        Streamer streamer = findStreamerOrThrow(email);
        List<Invoice> invoices = invoiceRepository
                .findByStreamerIdOrderByCreatedAtDesc(streamer.getId());

        log.debug("Fetched {} invoices for streamer {}", invoices.size(), email);
        return ResponseEntity.ok(invoices.stream().map(InvoiceDto::from).toList());
    }

    @GetMapping("/unpaid")
    public ResponseEntity<?> getUnpaidInvoices(@AuthenticationPrincipal String email) {
        Streamer streamer = findStreamerOrThrow(email);
        List<Invoice> unpaid = invoiceRepository.findUnpaidByStreamerId(streamer.getId());

        log.debug("Fetched {} unpaid invoices for streamer {}", unpaid.size(), email);
        return ResponseEntity.ok(unpaid.stream().map(InvoiceDto::from).toList());
    }

    // ─────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────

    private Streamer findStreamerOrThrow(String email) {
        return streamerRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.warn("Invoice dashboard: no streamer found for email {}", email);
                    return new IllegalArgumentException("Streamer not found for email: " + email);
                });
    }
}