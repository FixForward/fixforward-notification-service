package com.fixforward.notification;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NotificationPersistenceTests {

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void persistsNotificationAndLoadsItByRecipient() {
        UUID recipientId = UUID.randomUUID();
        Notification notification = new Notification(
            recipientId,
            RecipientType.CUSTOMER,
            NotificationType.BOOKING_UPDATE,
            NotificationChannel.IN_APP,
            "Booking updated",
            "Your repair booking has been confirmed."
        );
        UUID sourceEventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        notification.setSourceEventId(sourceEventId);
        notification.setCorrelationId(correlationId);
        notification.setDeduplicationKey("booking-confirmed:" + sourceEventId + ":" + recipientId);

        Notification saved = notificationRepository.saveAndFlush(notification);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getStatus().name()).isEqualTo("PENDING");

        Notification reloaded = notificationRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getRecipientId()).isEqualTo(recipientId);
        assertThat(reloaded.getRecipientType()).isEqualTo(RecipientType.CUSTOMER);
        assertThat(reloaded.getNotificationType()).isEqualTo(NotificationType.BOOKING_UPDATE);
        assertThat(reloaded.getChannel()).isEqualTo(NotificationChannel.IN_APP);
        assertThat(reloaded.getTitle()).isEqualTo("Booking updated");
        assertThat(reloaded.getMessage()).isEqualTo("Your repair booking has been confirmed.");
        assertThat(reloaded.getSourceEventId()).isEqualTo(sourceEventId);
        assertThat(reloaded.getCorrelationId()).isEqualTo(correlationId);
        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(recipientId))
            .extracting(Notification::getId)
            .contains(saved.getId());
        assertThat(notificationRepository.findByDeduplicationKey(
            "booking-confirmed:" + sourceEventId + ":" + recipientId
        )).contains(reloaded);
    }

    @Test
    void persistsEmailDeliveryAttemptAndOutcomeFields() {
        Notification notification = newNotification(UUID.randomUUID(), null);
        notification.markAttempted(java.time.Instant.parse("2026-12-10T10:00:00Z"));
        notification.markFailed("MailSendException");

        Notification saved = notificationRepository.saveAndFlush(notification);
        Notification reloaded = notificationRepository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded.getAttemptCount()).isEqualTo(1);
        assertThat(reloaded.getLastAttemptAt()).isEqualTo(java.time.Instant.parse("2026-12-10T10:00:00Z"));
        assertThat(reloaded.getStatus().name()).isEqualTo("FAILED");
        assertThat(reloaded.getFailureReason()).isEqualTo("MailSendException");
        assertThat(reloaded.getSentAt()).isNull();
        assertThat(reloaded.getDeliveredAt()).isNull();
    }

    @Test
    void rejectsDuplicateNonNullDeduplicationKeys() {
        String key = "same-event-recipient-purpose";
        notificationRepository.saveAndFlush(newNotification(UUID.randomUUID(), key));

        assertThrows(DataIntegrityViolationException.class, () ->
            notificationRepository.saveAndFlush(newNotification(UUID.randomUUID(), key))
        );
    }

    private Notification newNotification(UUID recipientId, String deduplicationKey) {
        Notification notification = new Notification(
            recipientId,
            RecipientType.PROVIDER,
            NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.EMAIL,
            "Repair update",
            "A repair job has changed."
        );
        notification.setDeduplicationKey(deduplicationKey);
        return notification;
    }
}
