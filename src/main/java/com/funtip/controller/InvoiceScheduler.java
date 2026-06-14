package com.funtip.controller;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.funtip.service.InvoiceService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Invoice cron jobs.
 *
 * Requires @EnableScheduling on your main Spring Boot class.
 *
 * Schedule:
 *   Monthly job  → midnight on 1st of every month  → generate invoices
 *   Daily job    → midnight every day               → freeze accounts exactly 7 days after invoice
 *                  (NOT every Monday — freeze happens on the exact 7th day regardless of weekday)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InvoiceScheduler {

    private final InvoiceService invoiceService;

    // ── Runs at midnight IST on 1st of every month ────────────────
    @Scheduled(cron = "0 0 0 1 * *", zone = "Asia/Kolkata")
    public void runMonthlyInvoiceJob() {
        log.info(">>> Monthly invoice cron triggered");
        invoiceService.processMonthlyInvoicesForLastMonth();
    }

    // ── Runs DAILY at midnight — freezes accounts exactly 7 days after invoice ──
    // Previous version ran every Monday which was wrong —
    // an invoice created on Wednesday would be frozen the following Monday (5 days)
    // or the Monday after that (12 days), not exactly 7 days later.
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Kolkata")
    public void runDailyOverdueCheck() {
        log.info(">>> Daily overdue check triggered");
        invoiceService.markOverdueInvoices();
    }
}