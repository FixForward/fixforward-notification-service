package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationStatus;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import com.fixforward.notification.service.EmailNotificationDeliveryService;
import com.fixforward.notification.service.NotificationRecipientResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class RepairJobStatusChangedNotificationHandler {
    private final NotificationRepository repository;
    private final NotificationRecipientResolver recipients;
    private final ObjectProvider<EmailNotificationDeliveryService> emailDelivery;

    public RepairJobStatusChangedNotificationHandler(
            NotificationRepository repository,
            NotificationRecipientResolver recipients,
            ObjectProvider<EmailNotificationDeliveryService> emailDelivery) {
        this.repository = repository;
        this.recipients = recipients;
        this.emailDelivery = emailDelivery;
    }

    @Transactional
    public void handle(EventPayloadParser.RepairJobStatusChangedEvent event) {
        String baseKey = event.eventId() + ":CUSTOMER:REPAIR_JOB_UPDATE";
        if (repository.findByDeduplicationKey(baseKey + ":IN_APP").isEmpty()) {
            Notification inApp = new Notification(
                event.customerId(),
                RecipientType.CUSTOMER,
                NotificationType.REPAIR_JOB_UPDATE,
                NotificationChannel.IN_APP,
                "Repair progress updated",
                "Your repair has moved from " + event.previousStatus() + " to " + event.newStatus() + "."
            );
            inApp.setSourceEventId(event.eventId());
            inApp.setCorrelationId(event.bookingId());
            inApp.setDeduplicationKey(baseKey + ":IN_APP");
            inApp.markDelivered(Instant.now());
            repository.save(inApp);
        }

        EmailNotificationDeliveryService delivery = emailDelivery.getIfAvailable();
        if (delivery == null) {
            return;
        }

        String emailKey = baseKey + ":EMAIL";
        Notification email = repository.findByDeduplicationKey(emailKey).orElseGet(() -> {
            Notification notification = new Notification(
                event.customerId(),
                RecipientType.CUSTOMER,
                NotificationType.REPAIR_JOB_UPDATE,
                NotificationChannel.EMAIL,
                "Repair progress updated",
                "Your repair has moved from " + event.previousStatus() + " to " + event.newStatus() + "."
            );
            notification.setSourceEventId(event.eventId());
            notification.setCorrelationId(event.bookingId());
            notification.setDeduplicationKey(emailKey);
            return repository.save(notification);
        });

        if (email.getStatus() != NotificationStatus.SENT
                && email.getStatus() != NotificationStatus.DELIVERED) {
            EmailNotificationDeliveryService.EmailDeliveryResult result =
                delivery.deliver(email, recipients.emailForUser(event.customerId()));
            if (!result.sent()) {
                throw new IllegalStateException("Repair-job status email delivery failed: " + result.failureReason());
            }
        }
    }
}