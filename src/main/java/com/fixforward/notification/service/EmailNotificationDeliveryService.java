package com.fixforward.notification.service;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.repository.NotificationRepository;
import jakarta.mail.MessagingException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@ConditionalOnProperty(prefix = "fixforward.notifications.email", name = "enabled", havingValue = "true")
public class EmailNotificationDeliveryService {
    private final NotificationRepository notificationRepository;
    private final EmailNotificationSender emailSender;

    public EmailNotificationDeliveryService(
            NotificationRepository notificationRepository,
            EmailNotificationSender emailSender) {
        this.notificationRepository = notificationRepository;
        this.emailSender = emailSender;
    }

    @Transactional
    public EmailDeliveryResult deliver(Notification notification, String recipientEmail) {
        if (notification.getChannel() != NotificationChannel.EMAIL) {
            throw new IllegalArgumentException("Only EMAIL notifications can use the email delivery service");
        }

        notification.markAttempted(Instant.now());
        notificationRepository.saveAndFlush(notification);

        try {
            emailSender.send(notification, recipientEmail);
            notification.markSent(Instant.now());
            notificationRepository.save(notification);
            return new EmailDeliveryResult(true, notification.getAttemptCount(), null);
        } catch (MessagingException | MailException failure) {
            String failureType = failure.getClass().getSimpleName();
            notification.markFailed(failureType);
            notificationRepository.save(notification);
            return new EmailDeliveryResult(false, notification.getAttemptCount(), failureType);
        }
    }

    public record EmailDeliveryResult(boolean sent, int attemptCount, String failureReason) {
    }
}
