package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RepairJobStatusChangedListenerTests {

    @Test
    void schedulesRetryWithCopiedPropertiesAndAcknowledgesOriginal() throws Exception {
        EventPayloadParser parser = new EventPayloadParser(tools.jackson.databind.json.JsonMapper.builder().build());
        RepairJobStatusChangedNotificationHandler handler = mock(RepairJobStatusChangedNotificationHandler.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        doThrow(new IllegalStateException("database temporarily unavailable"))
            .when(handler).handle(any());

        RepairJobStatusChangedListener listener =
            new RepairJobStatusChangedListener(parser, handler, rabbitTemplate);
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(41L);
        properties.setMessageId("event-message-1");
        properties.setCorrelationId("booking-correlation-1");
        properties.setContentType("application/json");
        Message original = new Message(payload(), properties);

        listener.consume(original, channel);

        var captor = org.mockito.ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq(RabbitMqTopologyConfiguration.REPAIR_JOB_RETRY_QUEUE), captor.capture());
        Message retry = captor.getValue();
        assertThat(retry.getMessageProperties().getHeaders())
            .containsEntry(RepairJobStatusChangedListener.RETRY_COUNT_HEADER, 1);
        assertThat(retry.getMessageProperties().getMessageId()).isEqualTo("event-message-1");
        assertThat(retry.getMessageProperties().getCorrelationId()).isEqualTo("booking-correlation-1");
        assertThat(retry.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(original.getMessageProperties().getHeaders())
            .doesNotContainKey(RepairJobStatusChangedListener.RETRY_COUNT_HEADER);
        verify(channel).basicAck(41L, false);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void deadLettersAfterMaximumRetryCount() throws Exception {
        EventPayloadParser parser = new EventPayloadParser(tools.jackson.databind.json.JsonMapper.builder().build());
        RepairJobStatusChangedNotificationHandler handler = mock(RepairJobStatusChangedNotificationHandler.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        doThrow(new IllegalStateException("database unavailable")).when(handler).handle(any());

        RepairJobStatusChangedListener listener =
            new RepairJobStatusChangedListener(parser, handler, rabbitTemplate);
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(42L);
        properties.setHeader(RepairJobStatusChangedListener.RETRY_COUNT_HEADER,
            RepairJobStatusChangedListener.MAX_RETRIES);
        listener.consume(new Message(payload(), properties), channel);

        verify(channel).basicNack(42L, false, false);
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void rejectsMalformedPayloadWithoutRetrying() throws Exception {
        RepairJobStatusChangedNotificationHandler handler = mock(RepairJobStatusChangedNotificationHandler.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        RepairJobStatusChangedListener listener =
            new RepairJobStatusChangedListener(new EventPayloadParser(tools.jackson.databind.json.JsonMapper.builder().build()), handler, rabbitTemplate);
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(43L);

        listener.consume(new Message("not-json".getBytes(StandardCharsets.UTF_8), properties), channel);

        verify(channel).basicNack(43L, false, false);
        verifyNoInteractions(handler, rabbitTemplate);
    }

    private byte[] payload() {
        String json = """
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
            """.formatted(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID());
        return json.getBytes(StandardCharsets.UTF_8);
    }
}
