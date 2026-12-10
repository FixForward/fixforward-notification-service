package com.fixforward.notification.service;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationType;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
@ConditionalOnProperty(prefix = "fixforward.notifications.email", name = "enabled", havingValue = "true")
public class EmailNotificationSender {
    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;
    private final String fromAddress;

    public EmailNotificationSender(
            JavaMailSender mailSender,
            SpringTemplateEngine templateEngine,
            @Value("${fixforward.notifications.email.from}") String fromAddress) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.fromAddress = fromAddress;
    }

    private String templateFor(NotificationType type) {
        return switch (type) {
            case REPAIR_JOB_UPDATE -> "email/repair-job-update";
            case BOOKING_UPDATE -> "email/booking-update";
            case AI_ASSESSMENT_UPDATE -> "email/ai-assessment-update";
            case GENERAL -> "email/general";
        };
    }

    public void send(Notification notification, String recipientEmail) throws MessagingException {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            throw new IllegalArgumentException("Recipient email must not be blank");
        }

        Context context = new Context(Locale.ENGLISH);
        context.setVariable("title", notification.getTitle());
        context.setVariable("message", notification.getMessage());
        context.setVariable("notificationId", notification.getId());
        context.setVariable("createdAt", notification.getCreatedAt());

        String html = templateEngine.process(templateFor(notification.getNotificationType()), context);
        var mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
        helper.setFrom(fromAddress);
        helper.setTo(recipientEmail);
        helper.setSubject(notification.getTitle());
        helper.setText(notification.getMessage(), html);
        mailSender.send(mimeMessage);
    }
}
