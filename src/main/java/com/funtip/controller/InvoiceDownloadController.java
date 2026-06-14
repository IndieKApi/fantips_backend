package com.funtip.controller;

import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;
import com.funtip.repository.InvoiceRepository;
import com.funtip.repository.StreamerRepository;
import com.funtip.service.S3Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Invoice PDF download — returns a short-lived S3 presigned URL.
 *
 * GET /api/billing/invoices/{invoiceNumber}/download
 *
 * Ownership is enforced: a streamer can only download their own invoices.
 * JWT email is used — no raw IDs from the frontend.
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/invoices")
@RequiredArgsConstructor
public class InvoiceDownloadController {

    private final InvoiceRepository  invoiceRepository;
    private final StreamerRepository streamerRepository;
    private final S3Service          s3Service;

    @GetMapping("/{invoiceNumber}/download")
    public ResponseEntity<?> getDownloadUrl(
            @AuthenticationPrincipal String email,
            @PathVariable String invoiceNumber) {

        Streamer streamer = streamerRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Streamer not found: " + email));

        Invoice invoice = invoiceRepository.findByInvoiceNumber(invoiceNumber)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceNumber));

        // Ownership check — never let one streamer download another's invoice
        if (!invoice.getStreamer().getId().equals(streamer.getId())) {
            log.warn("Ownership violation: streamer {} tried to download invoice {} (owned by {})",
                    email, invoiceNumber, invoice.getStreamer().getEmail());
            return ResponseEntity.status(403)
                    .body(Map.of("error", "You do not have access to this invoice"));
        }

        if (invoice.getPdfS3Key() == null || invoice.getPdfS3Key().isBlank()) {
            log.warn("PDF not yet available for invoice {}", invoiceNumber);
            return ResponseEntity.status(202)
                    .body(Map.of("message", "PDF is being generated, please try again shortly"));
        }

        String presignedUrl = s3Service.generatePresignedDownloadUrl(invoice.getPdfS3Key());
        log.info("Presigned download URL generated for invoice {} by streamer {}", invoiceNumber, email);

        return ResponseEntity.ok(Map.of(
                "url",           presignedUrl,
                "invoiceNumber", invoiceNumber,
                "expiresIn",     "15 minutes"
        ));
    }
}