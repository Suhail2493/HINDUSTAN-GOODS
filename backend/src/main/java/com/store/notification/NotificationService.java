package com.store.notification;

import com.store.cms.StoreSetting;
import com.store.cms.StoreSettingRepository;
import com.store.config.AppProperties;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ResendEmailClient resendEmailClient;
    private final BrevoEmailClient brevoEmailClient;
    private final NotificationLogRepository notificationLogRepository;
    private final StoreSettingRepository storeSettingRepository;
    private final AppProperties appProperties;

    public NotificationService(ObjectProvider<JavaMailSender> mailSenderProvider,
                               ResendEmailClient resendEmailClient,
                               BrevoEmailClient brevoEmailClient,
                               NotificationLogRepository notificationLogRepository,
                               StoreSettingRepository storeSettingRepository,
                               AppProperties appProperties) {
        this.mailSenderProvider = mailSenderProvider;
        this.resendEmailClient = resendEmailClient;
        this.brevoEmailClient = brevoEmailClient;
        this.notificationLogRepository = notificationLogRepository;
        this.storeSettingRepository = storeSettingRepository;
        this.appProperties = appProperties;
    }

    @Async
    @Transactional
    public void sendEmailIdempotent(String recipientEmail, String eventType, String referenceId,
                                    String subject, String htmlBody) {
        if (referenceId != null && !referenceId.isBlank()
                && notificationLogRepository.existsByEventTypeAndReferenceIdAndRecipientEmail(
                        eventType, referenceId, recipientEmail)) {
            log.debug("Skipping duplicate email event={} ref={} to={}", eventType, referenceId, recipientEmail);
            return;
        }

        NotificationLog entry = new NotificationLog();
        entry.setRecipientEmail(recipientEmail);
        entry.setEventType(eventType);
        entry.setReferenceId(referenceId);
        entry.setSubject(subject);

        boolean useResend = resendEmailClient.isConfigured();
        boolean useBrevo = !useResend && brevoEmailClient.isConfigured();
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!useResend && !useBrevo && (!appProperties.getMail().isEnabled() || mailSender == null)) {
            log.info("[MAIL-SIMULATED] event={} to={} subject={}", eventType, recipientEmail, subject);
            entry.setStatus("SIMULATED");
            notificationLogRepository.save(entry);
            return;
        }

        try {
            String wrappedHtml = wrapHtmlTemplate(subject, htmlBody);
            if (useResend) {
                resendEmailClient.sendHtml(recipientEmail, subject, wrappedHtml);
            } else if (useBrevo) {
                brevoEmailClient.sendHtml(recipientEmail, subject, wrappedHtml);
            } else {
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
                helper.setFrom(appProperties.getMail().getFrom());
                helper.setTo(recipientEmail);
                helper.setSubject(subject);
                helper.setText(wrappedHtml, true);
                mailSender.send(mimeMessage);
            }
            entry.setStatus("SENT");
        } catch (Exception ex) {
            log.error("Failed to send email event={} to={}: {}", eventType, recipientEmail, ex.getMessage());
            entry.setStatus("FAILED");
            entry.setErrorMessage(ex.getMessage() != null
                    ? ex.getMessage().substring(0, Math.min(480, ex.getMessage().length()))
                    : "Mail send error");
        }
        notificationLogRepository.save(entry);
    }

    public void sendRegistrationAndVerificationEmail(String email, String firstName, String verificationToken) {
        String verifyUrl = appProperties.getFrontendUrl() + "/verify-email?token=" + verificationToken;
        String body = """
                <p>Hi %s,</p>
                <p>Welcome to <strong>Hindustan Goods</strong>! Please verify your email address to activate full account features.</p>
                <p style="margin:24px 0;">
                  <a href="%s" style="background:#111315;color:#ffffff;padding:12px 24px;text-decoration:none;border-radius:6px;display:inline-block;">
                    Verify Email Address
                  </a>
                </p>
                <p>Or copy this link into your browser: <br/><span>%s</span></p>
                """.formatted(escapeHtml(firstName), verifyUrl, escapeHtml(verifyUrl));

        sendEmailIdempotent(email, "EMAIL_VERIFICATION", verificationToken,
                "Verify your Hindustan Goods account", body);
    }

    public void sendPasswordResetEmail(String email, String firstName, String resetToken) {
        String resetUrl = appProperties.getFrontendUrl() + "/reset-password?token=" + resetToken;
        String body = """
                <p>Hi %s,</p>
                <p>We received a request to reset your password. This link expires in 30 minutes.</p>
                <p style="margin:24px 0;">
                  <a href="%s" style="background:#111315;color:#ffffff;padding:12px 24px;text-decoration:none;border-radius:6px;display:inline-block;">
                    Reset Password
                  </a>
                </p>
                <p>If you did not request this, you can safely ignore this email.</p>
                """.formatted(escapeHtml(firstName), resetUrl);

        sendEmailIdempotent(email, "PASSWORD_RESET", resetToken,
                "Reset your Hindustan Goods password", body);
    }

    public void sendOrderConfirmationEmail(String email, String customerName, String orderNumber, String formattedTotal) {
        String body = """
                <p>Hi %s,</p>
                <p>Thank you for your prepaid order <strong>#%s</strong>!</p>
                <p>Your payment of <strong>%s</strong> has been verified and your order is now confirmed for processing.</p>
                <p><a href="%s/account/orders/%s" style="background:#111315;color:#ffffff;padding:10px 20px;text-decoration:none;border-radius:6px;display:inline-block;">View Order Details</a></p>
                """.formatted(escapeHtml(customerName), escapeHtml(orderNumber), escapeHtml(formattedTotal),
                appProperties.getFrontendUrl(), escapeHtml(orderNumber));
        sendEmailIdempotent(email, "ORDER_CONFIRMED", orderNumber,
                "Order Confirmed #" + orderNumber, body);
    }

    public void sendPaymentConfirmationEmail(String email, String orderNumber, String gatewayPaymentId, String formattedTotal) {
        String body = """
                <p>Payment received for order <strong>#%s</strong>.</p>
                <p>Amount Paid: <strong>%s</strong><br/>Transaction ID: <code>%s</code></p>
                """.formatted(escapeHtml(orderNumber), escapeHtml(formattedTotal), escapeHtml(gatewayPaymentId));
        sendEmailIdempotent(email, "PAYMENT_PAID", gatewayPaymentId,
                "Payment Confirmation for #" + orderNumber, body);
    }

    public void sendPaymentFailureEmail(String email, String orderNumber, String reason) {
        String body = """
                <p>Your prepaid payment attempt for order <strong>#%s</strong> could not be completed.</p>
                <p>Reason: %s</p>
                <p>You can safely retry your payment from your order page while stock remains reserved.</p>
                <p><a href="%s/account/orders/%s" style="background:#111315;color:#ffffff;padding:10px 20px;text-decoration:none;border-radius:6px;display:inline-block;">Retry Payment</a></p>
                """.formatted(escapeHtml(orderNumber), escapeHtml(reason != null ? reason : "Payment declined or cancelled"),
                appProperties.getFrontendUrl(), escapeHtml(orderNumber));
        sendEmailIdempotent(email, "PAYMENT_FAILED", orderNumber + ":" + System.currentTimeMillis(),
                "Payment Failed for Order #" + orderNumber, body);
    }

    public void sendOrderShippedEmail(String email, String orderNumber, String courier, String trackingNumber) {
        String body = """
                <p>Great news! Your order <strong>#%s</strong> has been shipped.</p>
                <p>Courier: <strong>%s</strong><br/>Tracking Number: <strong>%s</strong></p>
                <p><a href="%s/account/orders/%s" style="background:#111315;color:#ffffff;padding:10px 20px;text-decoration:none;border-radius:6px;display:inline-block;">Track Order</a></p>
                """.formatted(escapeHtml(orderNumber), escapeHtml(courier), escapeHtml(trackingNumber),
                appProperties.getFrontendUrl(), escapeHtml(orderNumber));
        sendEmailIdempotent(email, "ORDER_SHIPPED", orderNumber,
                "Your Order #" + orderNumber + " Has Shipped", body);
    }

    public void sendOrderDeliveredEmail(String email, String orderNumber) {
        String body = """
                <p>Your order <strong>#%s</strong> has been delivered.</p>
                <p>We hope you love your purchase! You can leave a verified review from the product page.</p>
                """.formatted(escapeHtml(orderNumber));
        sendEmailIdempotent(email, "ORDER_DELIVERED", orderNumber,
                "Order #" + orderNumber + " Delivered", body);
    }

    public void sendOrderCancelledEmail(String email, String orderNumber, String reason) {
        String body = """
                <p>Your order <strong>#%s</strong> has been cancelled.</p>
                <p>Reason: %s</p>
                """.formatted(escapeHtml(orderNumber), escapeHtml(reason != null ? reason : "Cancelled"));
        sendEmailIdempotent(email, "ORDER_CANCELLED", orderNumber,
                "Order #" + orderNumber + " Cancelled", body);
    }

    public void sendRefundConfirmationEmail(String email, String orderNumber, String formattedAmount, String refundId) {
        String body = """
                <p>A refund of <strong>%s</strong> has been initiated for order <strong>#%s</strong>.</p>
                <p>Refund Reference: <code>%s</code></p>
                <p>Funds typically settle back to your original prepaid payment method within 5–7 business days.</p>
                """.formatted(escapeHtml(formattedAmount), escapeHtml(orderNumber), escapeHtml(refundId));
        sendEmailIdempotent(email, "REFUND_CONFIRMED", refundId,
                "Refund Initiated for Order #" + orderNumber, body);
    }

    public void sendContactInquiryNotification(Long inquiryId, String name, String email, String phone,
                                               String subject, String message) {
        String body = """
                <p>New contact inquiry received on <strong>Hindustan Goods</strong>.</p>
                <p><strong>Name:</strong> %s<br/>
                <strong>Email:</strong> %s<br/>
                <strong>Phone:</strong> %s<br/>
                <strong>Subject:</strong> %s</p>
                <p><strong>Message:</strong><br/>%s</p>
                """.formatted(
                escapeHtml(name), escapeHtml(email), escapeHtml(phone),
                escapeHtml(subject), escapeHtml(message).replace("\n", "<br/>"));
        String recipient = resolveContactRecipient();
        sendEmailIdempotent(recipient, "CONTACT_INQUIRY", String.valueOf(inquiryId),
                "Contact Inquiry #" + inquiryId + ": " + subject, body);
    }

    private String resolveContactRecipient() {
        String supportEmail = storeSettingRepository.findBySettingKey("store.support_email")
                .map(StoreSetting::getSettingValue)
                .map(String::trim)
                .orElse("");
        if (!supportEmail.isEmpty() && !"support@hindustangoods.com".equalsIgnoreCase(supportEmail)) {
            return supportEmail;
        }
        String adminEmail = appProperties.getAdminBootstrap().getEmail();
        if (adminEmail != null && !adminEmail.isBlank()) {
            return adminEmail.trim();
        }
        String mailFrom = appProperties.getMail().getFrom();
        if (mailFrom != null && !mailFrom.isBlank() && !"noreply@hindustangoods.com".equalsIgnoreCase(mailFrom)) {
            return mailFrom.trim();
        }
        return "support@hindustangoods.com";
    }

    public String wrapHtmlTemplate(String title, String content) {
        return """
                <!DOCTYPE html>
                <html>
                <head><meta charset="UTF-8"><title>%s</title></head>
                <body style="margin:0;padding:24px;background:#f7f7f8;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#111315;">
                  <div style="max-width:600px;margin:0 auto;background:#ffffff;border-radius:12px;border:1px solid #e5e7eb;overflow:hidden;">
                    <div style="background:#111315;color:#ffffff;padding:20px 28px;">
                      <h2 style="margin:0;font-size:18px;letter-spacing:0.04em;">HINDUSTAN GOODS</h2>
                    </div>
                    <div style="padding:28px;line-height:1.6;font-size:15px;">
                      %s
                    </div>
                    <div style="padding:16px 28px;background:#faf7f2;border-top:1px solid #e5e7eb;font-size:12px;color:#525866;">
                      Prepaid-only secure storefront &bull; Do not reply directly to this automated email.
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(escapeHtml(title), content);
    }

    public String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
