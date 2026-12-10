package com.fixforward.notification.service;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EmailNotificationDeliveryServiceTests {

    @Test
    void marksEmailSentAfterSmtpAcceptsMessage() throws Exception {
        NotificationRepository repository = mock(NotificationRepository.class);
        EmailNotificationSender sender = mock(EmailNotificationSender.class);
        EmailNotificationDeliveryService service =
            new EmailNotificationDeliveryService(repository, sender);
        Notification notification = notification();

        EmailNotificationDeliveryService.EmailDeliveryResult result =
            service.deliver(notification, "customer@example.test");

        assertThat(result.sent()).isTrue();
        assertThat(result.attemptCount()).isEqualTo(1);
        assertThat(notification.getStatus().name()).isEqualTo("SENT");
        assertThat(notification.getSentAt()).isNotNull();
        assertThat(notification.getDeliveredAt()).isNull();
        verify(repository).saveAndFlush(notification);
        verify(repository).save(notification);
        verify(sender).send(notification, "customer@example.test");
    }

    @Test
    void recordsFailureAndAttemptCountWhenSmtpRejectsMessage() throws Exception {
        NotificationRepository repository = mock(NotificationRepository.class);
        EmailNotificationSender sender = mock(EmailNotificationSender.class);
        doThrow(new MailSendException("SMTP unavailable"))
            .when(sender).send(any(Notification.class), anyString());
        EmailNotificationDeliveryService service =
            new EmailNotificationDeliveryService(repository, sender);
        Notification notification = notification();

        EmailNotificationDeliveryService.EmailDeliveryResult result =
            service.deliver(notification, "customer@example.test");

        assertThat(result.sent()).isFalse();
        assertThat(result.attemptCount()).isEqualTo(1);
        assertThat(result.failureReason()).isEqualTo("MailSendException");
        assertThat(notification.getStatus().name()).isEqualTo("FAILED");
        assertThat(notification.getFailureReason()).isEqualTo("MailSendException");
        verify(repository).saveAndFlush(notification);
        verify(repository).save(notification);
    }

    private Notification notification() {
        return new Notification(
            UUID.randomUUID(), RecipientType.CUSTOMER, NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.EMAIL, "Repair progress updated", "Your repair status changed."
        );
    }
}
