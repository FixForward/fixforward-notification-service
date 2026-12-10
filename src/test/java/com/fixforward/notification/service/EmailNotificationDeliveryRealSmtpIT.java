package com.fixforward.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationStatus;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.MimeMessage;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {
    "fixforward.notifications.email.enabled=true",
    "fixforward.notifications.email.from=no-reply@fixforward.test",
    "spring.mail.host=127.0.0.1",
    "spring.mail.properties.mail.smtp.auth=false",
    "spring.mail.properties.mail.smtp.starttls.enable=false"
})
@ActiveProfiles("test")
class EmailNotificationDeliveryRealSmtpIT {

    private static final GreenMail GREEN_MAIL = new GreenMail(
        new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));

    @Autowired
    private EmailNotificationDeliveryService deliveryService;

    @Autowired
    private NotificationRepository repository;

    @DynamicPropertySource
    static void smtpProperties(DynamicPropertyRegistry registry) {
        GREEN_MAIL.start();
        registry.add("spring.mail.port", () -> GREEN_MAIL.getSmtp().getPort());
    }

    @AfterAll
    static void stopSmtp() {
        GREEN_MAIL.stop();
    }

    @BeforeEach
    void clearState() throws Exception {
        repository.deleteAll();
        GREEN_MAIL.purgeEmailFromAllMailboxes();
    }

    @Test
    void deliversEmailAndPersistsSentStatusThroughARealSmtpServer() throws Exception {
        Notification notification = new Notification(
            UUID.randomUUID(),
            RecipientType.CUSTOMER,
            NotificationType.REPAIR_JOB_UPDATE,
            NotificationChannel.EMAIL,
            "Repair progress updated",
            "Your repair has moved to technician assignment."
        );
        repository.save(notification);

        EmailNotificationDeliveryService.EmailDeliveryResult result =
            deliveryService.deliver(notification, "customer@example.test");

        assertThat(result.sent()).isTrue();
        assertThat(result.attemptCount()).isEqualTo(1);
        Notification persisted = repository.findById(notification.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(persisted.getAttemptCount()).isEqualTo(1);
        assertThat(persisted.getSentAt()).isNotNull();
        assertThat(persisted.getDeliveredAt()).isNull();

        MimeMessage[] messages = GREEN_MAIL.getReceivedMessages();
        assertThat(messages).hasSize(1);
        assertThat(messages[0].getSubject()).isEqualTo("Repair progress updated");
        assertThat(messages[0].getAllRecipients()).hasSize(1);
        assertThat(messages[0].getAllRecipients()[0].toString())
            .isEqualTo("customer@example.test");
        assertThat(GreenMailUtil.getWholeMessage(messages[0]))
            .contains("Your repair has moved to technician assignment.");
    }
}
