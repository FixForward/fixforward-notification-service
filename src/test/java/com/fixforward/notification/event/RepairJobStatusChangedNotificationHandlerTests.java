package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RepairJobStatusChangedNotificationHandlerTests {
    @Mock
    private NotificationRepository repository;

    @InjectMocks
    private RepairJobStatusChangedNotificationHandler handler;

    @Test
    void persistsCustomerInAppNotificationWithStableDeduplicationKey() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.parse("2026-12-08T10:00:00Z"), UUID.randomUUID(),
            bookingId, customerId, "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED"
        );
        when(repository.findByDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE"))
            .thenReturn(Optional.empty());

        handler.handle(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        Notification notification = captor.getValue();
        assertThat(notification.getRecipientId()).isEqualTo(customerId);
        assertThat(notification.getRecipientType()).isEqualTo(RecipientType.CUSTOMER);
        assertThat(notification.getNotificationType()).isEqualTo(NotificationType.REPAIR_JOB_UPDATE);
        assertThat(notification.getChannel()).isEqualTo(NotificationChannel.IN_APP);
        assertThat(notification.getSourceEventId()).isEqualTo(eventId);
        assertThat(notification.getCorrelationId()).isEqualTo(bookingId);
        assertThat(notification.getStatus()).isEqualTo(com.fixforward.notification.domain.NotificationStatus.DELIVERED);
        assertThat(notification.getDeliveredAt()).isNotNull();
        assertThat(notification.getDeduplicationKey())
            .isEqualTo(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE");
        assertThat(notification.getMessage()).contains("BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED");
    }

    @Test
    void ignoresRedeliveryOfAlreadyProcessedEvent() {
        UUID eventId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED"
        );
        when(repository.findByDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE"))
            .thenReturn(Optional.of(mock(Notification.class)));

        handler.handle(event);

        verify(repository, never()).save(any(Notification.class));
    }
}
