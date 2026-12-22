package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final NotifyProperties notifyProperties;
    private final boolean configured;

    public SmtpEmailSender(
            JavaMailSender mailSender,
            NotifyProperties notifyProperties,
            @Value("${spring.mail.password:}") String password
    ) {
        this.mailSender = mailSender;
        this.notifyProperties = notifyProperties;
        this.configured = password != null && !password.isBlank();
    }

    @Override
    public void send(String to, String subject, String bodyText) {
        send(to, subject, bodyText, null);
    }

    @Override
    public void send(String to, String subject, String bodyText, String replyTo) {
        if (to == null || to.isBlank()) {
            throw new IllegalArgumentException("Email recipient is required");
        }
        if (!configured) {
            throw new IllegalStateException("SMTP is not configured (set MAIL_PASSWORD)");
        }
        String safeSubject = subject == null || subject.isBlank() ? "Agence Colis" : subject;
        String html = EmailTemplate.render(safeSubject, bodyText == null ? "" : bodyText);
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(notifyProperties.from());
            helper.setTo(to.trim());
            helper.setSubject(safeSubject);
            helper.setText(html, true);
            if (replyTo != null && !replyTo.isBlank()) {
                helper.setReplyTo(replyTo.trim());
            }
            mailSender.send(message);
            log.info("Email sent to {} subject={}", to.trim(), safeSubject);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("SMTP send failed for " + to.trim() + ": " + ex.getMessage(), ex);
        }
    }
}
