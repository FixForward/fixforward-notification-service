package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class RepairJobStatusChangedNotificationHandler {
    private final NotificationRepository repository;

    public RepairJobStatusChangedNotificationHandler(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void handle(EventPayloadParser.RepairJobStatusChangedEvent event) {
        persist(event, event.customerId(), RecipientType.CUSTOMER, "Your repair");
        if (event.providerId() != null) persist(event, event.providerId(), RecipientType.PROVIDER, "A repair booking");
        if (event.technicianId() != null) persist(event, event.technicianId(), RecipientType.TECHNICIAN, "Your assigned repair");
    }

    private void persist(EventPayloadParser.RepairJobStatusChangedEvent event, UUID recipientId,
            RecipientType recipientType, String subject) {
        String deduplicationKey = event.eventId() + ":" + recipientType.name() + ":REPAIR_JOB_UPDATE";
        if (repository.findByDeduplicationKey(deduplicationKey).isPresent()) return;
        Notification notification = new Notification(recipientId, recipientType,
                NotificationType.REPAIR_JOB_UPDATE, NotificationChannel.IN_APP,
                "Repair progress updated",
                subject + " has moved from " + event.previousStatus() + " to " + event.newStatus() + ".");
        notification.setSourceEventId(event.eventId());
        notification.setCorrelationId(event.bookingId());
        notification.setDeduplicationKey(deduplicationKey);
        notification.markDelivered(Instant.now());
        repository.save(notification);
    }
}
