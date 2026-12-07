package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepairJobStatusChangedNotificationHandler {
    private final NotificationRepository repository;

    public RepairJobStatusChangedNotificationHandler(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void handle(EventPayloadParser.RepairJobStatusChangedEvent event) {
        String deduplicationKey = event.eventId() + ":CUSTOMER:REPAIR_JOB_UPDATE";
        if (repository.findByDeduplicationKey(deduplicationKey).isPresent()) {
            return;
        }

        Notification notification = new Notification(
            event.customerId(),
            RecipientType.CUSTOMER,
            NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.IN_APP,
            "Repair progress updated",
            "Your repair has moved from " + event.previousStatus() + " to " + event.newStatus() + "."
        );
        notification.setSourceEventId(event.eventId());
        notification.setCorrelationId(event.bookingId());
        notification.setDeduplicationKey(deduplicationKey);
        repository.save(notification);
    }
}
