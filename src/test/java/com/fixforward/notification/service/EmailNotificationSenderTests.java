package com.fixforward.notification.service;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Properties;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class EmailNotificationSenderTests {

    @Test
    void rendersRepairJobTemplateAndSendsEmail() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        SpringTemplateEngine templateEngine = mock(SpringTemplateEngine.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        when(templateEngine.process(eq("email/repair-job-update"), any(Context.class)))
            .thenReturn("<html><body>Repair updated</body></html>");

        EmailNotificationSender sender =
            new EmailNotificationSender(mailSender, templateEngine, "no-reply@fixforward.test");
        Notification notification = new Notification(
            UUID.randomUUID(), RecipientType.CUSTOMER, NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.EMAIL, "Repair progress updated", "Your repair status changed."
        );

        sender.send(notification, "customer@example.test");

        verify(templateEngine).process(eq("email/repair-job-update"), any(Context.class));
        verify(mailSender).send(mimeMessage);
        org.assertj.core.api.Assertions.assertThat(mimeMessage.getSubject())
            .isEqualTo("Repair progress updated");
        org.assertj.core.api.Assertions.assertThat(mimeMessage.getAllRecipients())
            .isNotNull()
            .hasSize(1);
        org.assertj.core.api.Assertions.assertThat(mimeMessage.getAllRecipients()[0].toString())
            .isEqualTo("customer@example.test");
    }

    @Test
    void rejectsBlankRecipientAddressBeforeSending() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        SpringTemplateEngine templateEngine = mock(SpringTemplateEngine.class);
        EmailNotificationSender sender =
            new EmailNotificationSender(mailSender, templateEngine, "no-reply@fixforward.test");
        Notification notification = new Notification(
            UUID.randomUUID(), RecipientType.CUSTOMER, NotificationType.GENERAL,
            NotificationChannel.EMAIL, "Notice", "Message"
        );

        org.junit.jupiter.api.Assertions.assertThrows(
            IllegalArgumentException.class, () -> sender.send(notification, " ")
        );
        verifyNoInteractions(mailSender, templateEngine);
    }
}
