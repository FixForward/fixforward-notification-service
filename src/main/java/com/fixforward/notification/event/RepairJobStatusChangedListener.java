package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.rabbitmq.client.Channel;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class RepairJobStatusChangedListener {
    private static final Logger log = LoggerFactory.getLogger(RepairJobStatusChangedListener.class);
    static final String RETRY_COUNT_HEADER = "x-notification-retry-count";
    static final int MAX_RETRIES = 3;

    private final EventPayloadParser parser;
    private final RepairJobStatusChangedNotificationHandler handler;
    private final RabbitTemplate rabbitTemplate;

    public RepairJobStatusChangedListener(
            EventPayloadParser parser,
            RepairJobStatusChangedNotificationHandler handler,
            RabbitTemplate rabbitTemplate) {
        this.parser = parser;
        this.handler = handler;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = RabbitMqTopologyConfiguration.REPAIR_JOB_QUEUE)
    public void consume(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        log.info("Received repair-job status event from RabbitMQ: messageId={}, deliveryTag={}",
            message.getMessageProperties().getMessageId(), tag);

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
            int retries = retryCount(message);
            if (retries >= MAX_RETRIES) {
                log.error("Repair-job event eventId={} exhausted {} retries; dead-lettering",
                    event.eventId(), MAX_RETRIES, transientFailure);
                channel.basicNack(tag, false, false);
                return;
            }

            MessageProperties retryProperties = copyRetryProperties(message.getMessageProperties());
            retryProperties.setHeader(RETRY_COUNT_HEADER, retries + 1);
            Message retryMessage = new Message(message.getBody(), retryProperties);
            try {
                rabbitTemplate.send(RabbitMqTopologyConfiguration.REPAIR_JOB_RETRY_QUEUE, retryMessage);
                log.warn("Scheduled retry {} of {} for repair-job eventId={}",
                    retries + 1, MAX_RETRIES, event.eventId());
                channel.basicAck(tag, false);
            } catch (RuntimeException publishFailure) {
                log.error("Could not enqueue retry for eventId={}; requeueing original delivery",
                    event.eventId(), publishFailure);
                channel.basicNack(tag, false, true);
            }
        }
    }

    private MessageProperties copyRetryProperties(MessageProperties source) {
        MessageProperties copy = new MessageProperties();
        copy.getHeaders().putAll(source.getHeaders());
        copy.setMessageId(source.getMessageId());
        copy.setCorrelationId(source.getCorrelationId());
        copy.setContentType(source.getContentType());
        copy.setContentEncoding(source.getContentEncoding());
        copy.setDeliveryMode(source.getDeliveryMode());
        copy.setPriority(source.getPriority());
        copy.setTimestamp(source.getTimestamp());
        copy.setType(source.getType());
        copy.setAppId(source.getAppId());
        copy.setUserId(source.getUserId());
        return copy;
    }

    private int retryCount(Message message) {
        Object value = message.getMessageProperties().getHeaders().get(RETRY_COUNT_HEADER);
        if (value instanceof Number number) {
            return Math.max(0, number.intValue());
        }
        return 0;
    }
}
