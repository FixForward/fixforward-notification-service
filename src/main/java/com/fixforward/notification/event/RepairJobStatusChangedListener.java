package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.amqp.rabbit.connection.ChannelProxy;
import com.rabbitmq.client.Channel;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class RepairJobStatusChangedListener {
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
        final EventPayloadParser.RepairJobStatusChangedEvent event;
        try {
            event = parser.parseRepairJobStatusChanged(
                new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException permanentFailure) {
            channel.basicNack(tag, false, false);
            return;
        }

        try {
            handler.handle(event);
            channel.basicAck(tag, false);
        } catch (RuntimeException transientFailure) {
            channel.basicNack(tag, false, true);
        }
    }
}
