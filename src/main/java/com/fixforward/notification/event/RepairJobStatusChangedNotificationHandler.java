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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

import java.time.Instant;
import java.util.UUID;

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

        deliverEmail(event, event.customerId(), RecipientType.CUSTOMER,
                recipients.emailForUser(event.customerId()), delivery);
        deliverProviderOrTechnicianEmail(event, event.providerId(), RecipientType.PROVIDER, delivery);
        deliverProviderOrTechnicianEmail(event, event.technicianId(), RecipientType.TECHNICIAN, delivery);
    }

    private void deliverProviderOrTechnicianEmail(
            EventPayloadParser.RepairJobStatusChangedEvent event,
            UUID recipientId,
            RecipientType recipientType,
            EmailNotificationDeliveryService delivery) {
        if (recipientId == null) {
            return;
        }

        final String email;
        try {
            email = recipientType == RecipientType.PROVIDER
                    ? recipients.emailForProvider(recipientId)
                    : recipients.emailForTechnician(recipientId);
        } catch (HttpClientErrorException.NotFound notFound) {
            // Inactive, unverified or uncontactable provider/technician records are not recipients.
            // A missing contact is an eligibility outcome, not a transient delivery failure.
            return;
        }

        deliverEmail(event, recipientId, recipientType, email, delivery);
    }

    private void deliverEmail(
            EventPayloadParser.RepairJobStatusChangedEvent event,
            UUID recipientId,
            RecipientType recipientType,
            String emailAddress,
            EmailNotificationDeliveryService delivery) {
        String emailKey = event.eventId() + ":" + recipientType.name() + ":REPAIR_JOB_UPDATE:EMAIL";
        Notification email = repository.findByDeduplicationKey(emailKey).orElseGet(() -> {
            Notification notification = new Notification(
                    recipientId,
                    recipientType,
                    NotificationType.REPAIR_JOB_UPDATE,
                    NotificationChannel.EMAIL,
                    "Repair progress updated",
                    messageFor(recipientType, event));
            notification.setSourceEventId(event.eventId());
            notification.setCorrelationId(event.bookingId());
            notification.setDeduplicationKey(emailKey);
            return repository.save(notification);
        });

        if (email.getStatus() == NotificationStatus.SENT
                || email.getStatus() == NotificationStatus.DELIVERED) {
            return;
        }

        EmailNotificationDeliveryService.EmailDeliveryResult result =
                delivery.deliver(email, emailAddress);
        if (!result.sent()) {
            throw new IllegalStateException(
                    "Repair-job " + recipientType.name().toLowerCase()
                            + " email delivery failed: " + result.failureReason());
        }
    }

    private String messageFor(
            RecipientType recipientType,
            EventPayloadParser.RepairJobStatusChangedEvent event) {
        return switch (recipientType) {
            case CUSTOMER -> "Your repair has moved from " + event.previousStatus()
                    + " to " + event.newStatus() + ".";
            case PROVIDER -> "A repair booking has moved from " + event.previousStatus()
                    + " to " + event.newStatus() + ".";
            case TECHNICIAN -> "Your assigned repair has moved from " + event.previousStatus()
                    + " to " + event.newStatus() + ".";
            case ADMIN -> "A repair job has moved from " + event.previousStatus()
                    + " to " + event.newStatus() + ".";
        };
    }

    private void persistInApp(EventPayloadParser.RepairJobStatusChangedEvent event,
            UUID recipientId, RecipientType recipientType, String messagePrefix) {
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
