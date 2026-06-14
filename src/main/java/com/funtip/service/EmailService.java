package com.funtip.service;


import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;

import com.funtip.entity.Invoice;
import com.funtip.entity.Streamer;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends invoice emails using Spring Mail.
 *
 * Free SMTP config (application.yml):
 * ─────────────────────────────────────
 * spring:
 *   mail:
 *     host: smtp-relay.brevo.com     # Brevo: 300 free emails/day
 *     port: 587
 *     username: your@email.com
 *     password: ${BREVO_SMTP_KEY}
 *     properties:
 *       mail.smtp.auth: true
 *       mail.smtp.starttls.enable: true
 * ─────────────────────────────────────
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${fantips.email.from:billing@fantips.live}")
    private String fromEmail;

    @Value("${fantips.dashboard.url:https://fantips.in/dashboard}")
    private String dashboardUrl;

    /**
     * Sends the monthly invoice email with PDF attached.
     * Retries up to 3 times on failure (Spring Retry).
     */
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 5000))
    public void sendInvoiceEmail(Invoice invoice, byte[] pdfBytes) {
        Streamer streamer  = invoice.getStreamer();
        String   toEmail   = streamer.getBillingEmail() != null
                             ? streamer.getBillingEmail()
                             : streamer.getEmail();
        String   monthName = Month.of(invoice.getPeriodMonth())
                                  .getDisplayName(TextStyle.FULL, Locale.ENGLISH);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Fantips Billing");
            helper.setTo(toEmail);
            helper.setSubject(String.format("Your Fantips invoice for %s %d – ₹%.2f due",
                    monthName, invoice.getPeriodYear(), invoice.getTotalDue()));

            helper.setText(buildEmailBody(invoice, streamer, monthName), true); // true = HTML

            // Attach PDF
            String filename = String.format("Fantips-Invoice-%s.pdf", invoice.getInvoiceNumber());
            helper.addAttachment(filename, new ByteArrayResource(pdfBytes), "application/pdf");

            mailSender.send(message);
            log.info("Invoice email sent to {} for invoice {}", toEmail, invoice.getInvoiceNumber());

        } catch (Exception e) {
            log.error("Failed to send invoice email to {} for invoice {}",
                    toEmail, invoice.getInvoiceNumber(), e);
            throw new RuntimeException("Email send failed", e);
        }
    }

    /**
     * Sends a reminder email for overdue invoices (no PDF re-attach, just a nudge).
     */
    public void sendReminderEmail(Invoice invoice) {
        Streamer streamer = invoice.getStreamer();
        String   toEmail  = streamer.getBillingEmail() != null
                            ? streamer.getBillingEmail()
                            : streamer.getEmail();
        String monthName = Month.of(invoice.getPeriodMonth())
                               .getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Fantips Billing");
            helper.setTo(toEmail);
            helper.setSubject(String.format("Reminder: Fantips invoice %s is unpaid",
                    invoice.getInvoiceNumber()));
            helper.setText(buildReminderBody(invoice, streamer, monthName), true);

            mailSender.send(message);
            log.info("Reminder email sent to {} for invoice {}", toEmail, invoice.getInvoiceNumber());

        } catch (Exception e) {
            log.error("Reminder email failed for invoice {}", invoice.getInvoiceNumber(), e);
        }
    }

    // ── HTML email templates ──────────────────────────────────

    private String buildEmailBody(Invoice invoice, Streamer streamer, String monthName) {
        String payUrl = dashboardUrl + "/billing?invoice=" + invoice.getInvoiceNumber();
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto">
              <div style="background:#6236DC;padding:24px;border-radius:8px 8px 0 0">
                <h1 style="color:#fff;margin:0;font-size:24px">Fantips</h1>
              </div>
              <div style="padding:28px;border:1px solid #e0e0e0;border-top:none;border-radius:0 0 8px 8px">
                <p style="color:#333;font-size:15px">Hi <strong>%s</strong>,</p>
                <p style="color:#333;font-size:15px">
                  Your Fantips platform fee invoice for <strong>%s %d</strong> is ready.
                </p>
                <table style="width:100%%;border-collapse:collapse;margin:20px 0">
                  <tr style="background:#f5f5f5">
                    <td style="padding:10px;font-size:13px">Invoice Number</td>
                    <td style="padding:10px;font-size:13px;text-align:right"><strong>%s</strong></td>
                  </tr>
                  <tr>
                    <td style="padding:10px;font-size:13px">Gross Earnings</td>
                    <td style="padding:10px;font-size:13px;text-align:right">₹ %,.2f</td>
                  </tr>
                  <tr style="background:#f5f5f5">
                    <td style="padding:10px;font-size:13px">Platform Fee (4%%)</td>
                    <td style="padding:10px;font-size:13px;text-align:right">₹ %,.2f</td>
                  </tr>
                  <tr>
                    <td style="padding:10px;font-size:13px">GST (18%% on fee)</td>
                    <td style="padding:10px;font-size:13px;text-align:right">₹ %,.2f</td>
                  </tr>
                  <tr style="background:#6236DC;color:#fff">
                    <td style="padding:12px;font-size:15px;font-weight:bold">Total Due</td>
                    <td style="padding:12px;font-size:15px;font-weight:bold;text-align:right">₹ %,.2f</td>
                  </tr>
                </table>
                <p style="text-align:center;margin:28px 0">
                  <a href="%s"
                     style="background:#6236DC;color:#fff;padding:14px 32px;text-decoration:none;
                            border-radius:6px;font-size:15px;font-weight:bold">
                    Pay Now
                  </a>
                </p>
                <p style="color:#888;font-size:12px">
                  Your invoice PDF is attached to this email.<br>
                  Questions? Reply to this email or contact billing@fantips.live
                </p>
              </div>
            </div>
            """.formatted(
                streamer.getDisplayName(), monthName, invoice.getPeriodYear(),
                invoice.getInvoiceNumber(),
                invoice.getGrossEarnings(),
                invoice.getPlatformFeeAmount(),
                invoice.getGstAmount(),
                invoice.getTotalDue(),
                payUrl
        );
    }

    private String buildReminderBody(Invoice invoice, Streamer streamer, String monthName) {
        String payUrl = dashboardUrl + "/billing?invoice=" + invoice.getInvoiceNumber();
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;padding:28px">
              <h2 style="color:#6236DC">Payment Reminder</h2>
              <p>Hi <strong>%s</strong>,</p>
              <p>Your Fantips invoice <strong>%s</strong> for %s %d
                 (₹ %,.2f) is still unpaid.</p>
              <p style="text-align:center;margin:24px 0">
                <a href="%s"
                   style="background:#6236DC;color:#fff;padding:12px 28px;
                          text-decoration:none;border-radius:6px;font-weight:bold">
                  Pay Now
                </a>
              </p>
              <p style="color:#888;font-size:12px">Need help? Contact billing@fantips.in</p>
            </div>
            """.formatted(
                streamer.getDisplayName(), invoice.getInvoiceNumber(),
                monthName, invoice.getPeriodYear(), invoice.getTotalDue(), payUrl
        );
    }
}