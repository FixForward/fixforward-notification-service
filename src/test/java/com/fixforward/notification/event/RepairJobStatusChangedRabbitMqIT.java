package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
    "spring.rabbitmq.host=${SPRING_RABBITMQ_HOST:localhost}",
    "spring.rabbitmq.port=${SPRING_RABBITMQ_PORT:5672}",
    "spring.rabbitmq.username=${SPRING_RABBITMQ_USERNAME:guest}",
    "spring.rabbitmq.password=${SPRING_RABBITMQ_PASSWORD:guest}",
    "spring.rabbitmq.listener.simple.auto-startup=true"
})
@ActiveProfiles("test")
class RepairJobStatusChangedRabbitMqIT {
    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private NotificationRepository repository;

    @Test
    void consumesAndDeduplicatesCustomerNotificationThroughRabbitMq() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        String payload = """
            {
              "eventId":"%s",
              "eventType":"RepairJobStatusChanged",
              "schemaVersion":1,
              "occurredAt":"%s",
              "repairJobId":"%s",
              "bookingId":"%s",
              "customerId":"%s",
              "previousStatus":"BOOKING_CONFIRMED",
              "newStatus":"TECHNICIAN_ASSIGNED"
            }
            """.formatted(eventId, Instant.now(), UUID.randomUUID(), bookingId, customerId);

        rabbitTemplate.convertAndSend(
            RabbitMqTopologyConfiguration.EVENTS_EXCHANGE,
            RabbitMqTopologyConfiguration.REPAIR_JOB_STATUS_CHANGED_ROUTE,
            payload
        );

        var notification = awaitNotification(eventId);
        assertThat(notification.getRecipientId()).isEqualTo(customerId);
        assertThat(notification.getRecipientType()).isEqualTo(RecipientType.CUSTOMER);
        assertThat(notification.getNotificationType()).isEqualTo(NotificationType.REPAIR_JOB_UPDATE);
        assertThat(notification.getChannel()).isEqualTo(NotificationChannel.IN_APP);
        assertThat(notification.getCorrelationId()).isEqualTo(bookingId);

        rabbitTemplate.convertAndSend(
            RabbitMqTopologyConfiguration.EVENTS_EXCHANGE,
            RabbitMqTopologyConfiguration.REPAIR_JOB_STATUS_CHANGED_ROUTE,
            payload
        );

        Thread.sleep(500);
        assertThat(repository.findAll().stream()
            .filter(item -> eventId.equals(item.getSourceEventId())))
            .hasSize(1);
    }

    private com.fixforward.notification.domain.Notification awaitNotification(UUID eventId)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            var found = repository.findByDeduplicationKey(
                eventId + ":CUSTOMER:REPAIR_JOB_UPDATE");
            if (found.isPresent()) {
                return found.get();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Notification was not persisted after RabbitMQ delivery");
    }
}
