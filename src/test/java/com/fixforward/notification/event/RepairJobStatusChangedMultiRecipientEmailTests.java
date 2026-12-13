package com.fixforward.notification.event;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RepairJobStatusChangedMultiRecipientEmailTests {
    @Mock private NotificationRepository repository;
    @Mock private NotificationRecipientResolver recipients;
    @Mock private ObjectProvider<EmailNotificationDeliveryService> emailProvider;
    @Mock private EmailNotificationDeliveryService delivery;

    @Test
    void emailsCustomerProviderAndTechnicianUsingTheirOwnContactContracts() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        UUID technicianId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
                eventId, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
                customerId, providerId, technicianId,
                "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED", 2);

        when(emailProvider.getIfAvailable()).thenReturn(delivery);
        when(repository.findByDeduplicationKey(any())).thenReturn(Optional.empty());
        when(repository.save(any(Notification.class))).thenAnswer(call -> call.getArgument(0));
        when(recipients.emailForUser(customerId)).thenReturn("customer@example.test");
        when(recipients.emailForProvider(providerId)).thenReturn("provider@example.test");
        when(recipients.emailForTechnician(technicianId)).thenReturn("technician@example.test");
        when(delivery.deliver(any(Notification.class), any())).thenAnswer(call ->
                new EmailNotificationDeliveryService.EmailDeliveryResult(true, 1, null));

        new RepairJobStatusChangedNotificationHandler(repository, recipients, emailProvider).handle(event);

        verify(recipients).emailForUser(customerId);
        verify(recipients).emailForProvider(providerId);
        verify(recipients).emailForTechnician(technicianId);
        verify(delivery).deliver(argThat(n -> n.getRecipientType() == RecipientType.CUSTOMER
                && n.getChannel() == NotificationChannel.EMAIL), eq("customer@example.test"));
        verify(delivery).deliver(argThat(n -> n.getRecipientType() == RecipientType.PROVIDER
                && n.getRecipientId().equals(providerId)), eq("provider@example.test"));
        verify(delivery).deliver(argThat(n -> n.getRecipientType() == RecipientType.TECHNICIAN
                && n.getRecipientId().equals(technicianId)), eq("technician@example.test"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(6)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Notification::getDeduplicationKey)
                .contains(eventId + ":CUSTOMER:REPAIR_JOB_UPDATE:EMAIL",
                        eventId + ":PROVIDER:REPAIR_JOB_UPDATE:EMAIL",
                        eventId + ":TECHNICIAN:REPAIR_JOB_UPDATE:EMAIL");
    }

    @Test
    void doesNotCreateProviderOrTechnicianEmailForUnassignedRecipients() {
        UUID customerId = UUID.randomUUID();
        var event = new EventPayloadParser.RepairJobStatusChangedEvent(
                UUID.randomUUID(), Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
                customerId, null, null, "BOOKING_CONFIRMED", "REPAIR_IN_PROGRESS", 2);

        when(emailProvider.getIfAvailable()).thenReturn(delivery);
        when(repository.findByDeduplicationKey(any())).thenReturn(Optional.empty());
        when(repository.save(any(Notification.class))).thenAnswer(call -> call.getArgument(0));
        when(recipients.emailForUser(customerId)).thenReturn("customer@example.test");
        when(delivery.deliver(any(Notification.class), eq("customer@example.test"))).thenReturn(
                new EmailNotificationDeliveryService.EmailDeliveryResult(true, 1, null));

        new RepairJobStatusChangedNotificationHandler(repository, recipients, emailProvider).handle(event);

        verify(recipients, never()).emailForProvider(any());
        verify(recipients, never()).emailForTechnician(any());
        verify(delivery, times(1)).deliver(any(Notification.class), any());
    }
}
