package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import com.rabbitmq.client.Channel;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class RepairJobStatusChangedListener {
    private static final Logger log = LoggerFactory.getLogger(RepairJobStatusChangedListener.class);
    private final EventPayloadParser parser;
    private final RepairJobStatusChangedNotificationHandler handler;

    public RepairJobStatusChangedListener(
            EventPayloadParser parser,
            RepairJobStatusChangedNotificationHandler handler) {
        this.parser = parser;
        this.handler = handler;
    }

    @RabbitListener(queues = RabbitMqTopologyConfiguration.REPAIR_JOB_QUEUE)
    public void consume(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        log.info("Received repair-job status event from RabbitMQ: messageId={}, deliveryTag={}, payload={}",
            message.getMessageProperties().getMessageId(), tag, new String(message.getBody(), StandardCharsets.UTF_8));
        final EventPayloadParser.RepairJobStatusChangedEvent event;
        try {
            event = parser.parseRepairJobStatusChanged(
                new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException permanentFailure) {
            log.error("Rejecting invalid repair-job status event permanently: {}", permanentFailure.getMessage());
            channel.basicNack(tag, false, false);
            return;
        }

        try {
            handler.handle(event);
            log.info("Persisted/processed repair-job status event eventId={} bookingId={} customerId={}",
                event.eventId(), event.bookingId(), event.customerId());
            channel.basicAck(tag, false);
        } catch (RuntimeException transientFailure) {
            log.error("Transient failure handling repair-job status event eventId={}; requeueing",
                event.eventId(), transientFailure);
            channel.basicNack(tag, false, true);
        }
    }
}
