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
        persistInApp(event, event.customerId(), RecipientType.CUSTOMER,
                "Your repair has moved from ");
        if (event.providerId() != null) {
            persistInApp(event, event.providerId(), RecipientType.PROVIDER,
                    "A repair booking has moved from ");
        }
        if (event.technicianId() != null) {
            persistInApp(event, event.technicianId(), RecipientType.TECHNICIAN,
                    "Your assigned repair has moved from ");
        }

        EmailNotificationDeliveryService delivery = emailDelivery.getIfAvailable();
        if (delivery == null) {
            return;
        }

        String emailKey = event.eventId() + ":CUSTOMER:REPAIR_JOB_UPDATE:EMAIL";
        Notification email = repository.findByDeduplicationKey(emailKey).orElseGet(() -> {
            Notification notification = new Notification(
                    event.customerId(),
                    RecipientType.CUSTOMER,
                    NotificationType.REPAIR_JOB_UPDATE,
                    NotificationChannel.EMAIL,
                    "Repair progress updated",
                    "Your repair has moved from " + event.previousStatus()
                            + " to " + event.newStatus() + ".");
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
                throw new IllegalStateException(
                        "Repair-job status email delivery failed: " + result.failureReason());
            }
        }
    }

    private void persistInApp(EventPayloadParser.RepairJobStatusChangedEvent event,
            java.util.UUID recipientId, RecipientType recipientType, String messagePrefix) {
        String key = event.eventId() + ":" + recipientType.name() + ":REPAIR_JOB_UPDATE";
        if (repository.findByDeduplicationKey(key).isPresent()) {
            return;
        }

        Notification notification = new Notification(
                recipientId,
                recipientType,
                NotificationType.REPAIR_JOB_UPDATE,
                NotificationChannel.IN_APP,
                "Repair progress updated",
                messagePrefix + event.previousStatus() + " to " + event.newStatus() + ".");
        notification.setSourceEventId(event.eventId());
        notification.setCorrelationId(event.bookingId());
        notification.setDeduplicationKey(key);
        notification.markDelivered(Instant.now());
        repository.save(notification);
    }
}
