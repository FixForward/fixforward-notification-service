package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class AiAssessmentEventListener {
    static final String RETRY_COUNT_HEADER = "x-notification-retry-count";
    static final int MAX_RETRIES = 3;
    private static final Logger log = LoggerFactory.getLogger(AiAssessmentEventListener.class);

    private final EventPayloadParser parser;
    private final AiAssessmentNotificationHandler handler;
    private final JsonMapper mapper;
    private final RabbitTemplate rabbitTemplate;

    public AiAssessmentEventListener(
            EventPayloadParser parser,
            AiAssessmentNotificationHandler handler,
            JsonMapper mapper,
            RabbitTemplate rabbitTemplate) {
        this.parser = parser;
        this.handler = handler;
        this.mapper = mapper;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = RabbitMqTopologyConfiguration.EVENTS_QUEUE)
    public void consume(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        final String eventName;
        try {
            var root = mapper.readTree(payload);
            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException("AI event payload must be a JSON object");
            }
            eventName = root.path("eventName").asString("");
            if (!RabbitMqTopologyConfiguration.AI_ASSESSMENT_COMPLETED_ROUTE.endsWith(".v1")
                    || !("AIRepairAssessmentCompleted".equals(eventName)
                    || "AIRepairAssessmentFailed".equals(eventName))) {
                throw new IllegalArgumentException("Unsupported AI notification event");
            }
        } catch (IllegalArgumentException | JacksonException invalid) {
            log.warn("Rejecting invalid AI notification event permanently: {}", invalid.getMessage());
            channel.basicNack(tag, false, false);
            return;
        }

        try {
            if ("AIRepairAssessmentCompleted".equals(eventName)) {
                handler.completed(parser.parseAiAssessmentCompleted(payload));
            } else {
                handler.failed(parser.parseAiAssessmentFailed(payload));
            }
            channel.basicAck(tag, false);
        } catch (IllegalArgumentException invalid) {
            log.warn("Rejecting invalid AI notification event permanently: {}", invalid.getMessage());
            channel.basicNack(tag, false, false);
        } catch (RuntimeException transientFailure) {
            retryOrDeadLetter(message, channel, tag, eventName, transientFailure);
        }
    }

    private void retryOrDeadLetter(
            Message original,
            Channel channel,
            long deliveryTag,
            String eventName,
            RuntimeException failure) throws IOException {
        int retries = retryCount(original);
        if (retries >= MAX_RETRIES) {
            log.error("AI notification event exhausted {} retries; dead-lettering", MAX_RETRIES, failure);
            channel.basicNack(deliveryTag, false, false);
            return;
        }

        String retryQueue = "AIRepairAssessmentCompleted".equals(eventName)
            ? RabbitMqTopologyConfiguration.AI_ASSESSMENT_COMPLETED_RETRY_QUEUE
            : RabbitMqTopologyConfiguration.AI_ASSESSMENT_FAILED_RETRY_QUEUE;
        MessageProperties properties = new MessageProperties();
        properties.getHeaders().putAll(original.getMessageProperties().getHeaders());
        properties.setMessageId(original.getMessageProperties().getMessageId());
        properties.setCorrelationId(original.getMessageProperties().getCorrelationId());
        properties.setContentType(original.getMessageProperties().getContentType());
        properties.setContentEncoding(original.getMessageProperties().getContentEncoding());
        properties.setDeliveryMode(original.getMessageProperties().getDeliveryMode());
        properties.setTimestamp(original.getMessageProperties().getTimestamp());
        properties.setType(original.getMessageProperties().getType());
        properties.setHeader(RETRY_COUNT_HEADER, retries + 1);

        try {
            rabbitTemplate.send(retryQueue, new Message(original.getBody(), properties));
            log.warn("Scheduled AI notification retry {} of {}", retries + 1, MAX_RETRIES);
            channel.basicAck(deliveryTag, false);
        } catch (RuntimeException publishFailure) {
            log.error("Could not publish AI notification retry; requeueing original delivery", publishFailure);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    private int retryCount(Message message) {
        Object value = message.getMessageProperties().getHeaders().get(RETRY_COUNT_HEADER);
        return value instanceof Number number ? Math.max(0, number.intValue()) : 0;
    }
}