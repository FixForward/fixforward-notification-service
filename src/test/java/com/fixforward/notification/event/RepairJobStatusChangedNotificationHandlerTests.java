package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import com.fixforward.notification.service.EmailNotificationDeliveryService;
import com.fixforward.notification.service.NotificationRecipientResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RepairJobStatusChangedNotificationHandlerTests {
    @Mock private NotificationRepository repository;
    @Mock private NotificationRecipientResolver recipients;
    @Mock private ObjectProvider<EmailNotificationDeliveryService> emailProvider;
    @Mock private EmailNotificationDeliveryService emailDelivery;

    private RepairJobStatusChangedNotificationHandler handler() {
        return new RepairJobStatusChangedNotificationHandler(repository, recipients, emailProvider);
    }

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
        when(emailProvider.getIfAvailable()).thenReturn(null);

        handler().handle(event);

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
    void sendsEmailWhenEmailDeliveryIsEnabled() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
            customerId, "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED"
        );
        when(repository.findByDeduplicationKey(any())).thenReturn(Optional.empty());
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(emailProvider.getIfAvailable()).thenReturn(emailDelivery);
        when(recipients.emailForUser(customerId)).thenReturn("customer@example.test");
        when(emailDelivery.deliver(any(Notification.class), eq("customer@example.test")))
            .thenReturn(new EmailNotificationDeliveryService.EmailDeliveryResult(true, 1, null));

        handler().handle(event);

        verify(emailDelivery).deliver(argThat(n -> n.getChannel() == NotificationChannel.EMAIL),
            eq("customer@example.test"));
        verify(repository, times(2)).save(any(Notification.class));
    }

    @Test
    void propagatesEmailFailureSoRabbitListenerCanRetryTheEvent() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
            customerId, "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED"
        );
        when(repository.findByDeduplicationKey(any())).thenReturn(Optional.empty());
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(emailProvider.getIfAvailable()).thenReturn(emailDelivery);
        when(recipients.emailForUser(customerId)).thenReturn("customer@example.test");
        when(emailDelivery.deliver(any(Notification.class), eq("customer@example.test")))
            .thenReturn(new EmailNotificationDeliveryService.EmailDeliveryResult(false, 1, "MailSendException"));

        assertThatThrownBy(() -> handler().handle(event))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("email delivery failed");
    }

    @Test
    void ignoresRedeliveryOfAlreadyProcessedInAppAndEmailNotifications() {
        UUID eventId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED"
        );
        when(repository.findByDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE"))
            .thenReturn(Optional.of(mock(Notification.class)));
        when(emailProvider.getIfAvailable()).thenReturn(null);

        handler().handle(event);

        verify(repository, never()).save(any(Notification.class));
    }
    @Test
    void doesNotResendEmailWhenTheEventAlreadyHasASentEmailNotification() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
            eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
            customerId, "TECHNICIAN_ASSIGNED", "REPAIR_IN_PROGRESS"
        );
        Notification sentEmail = new Notification(
            customerId, RecipientType.CUSTOMER, NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.EMAIL, "Repair progress updated", "Your repair is in progress."
        );
        sentEmail.setSourceEventId(eventId);
        sentEmail.setDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE:EMAIL");
        sentEmail.markSent(Instant.now());

        when(repository.findByDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE"))
            .thenReturn(Optional.of(mock(Notification.class)));
        when(repository.findByDeduplicationKey(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE:EMAIL"))
            .thenReturn(Optional.of(sentEmail));
        when(emailProvider.getIfAvailable()).thenReturn(emailDelivery);

        handler().handle(event);

        verify(emailProvider).getIfAvailable();
        verifyNoInteractions(recipients, emailDelivery);
        verify(repository, never()).save(any(Notification.class));
    }

}
