package com.fixforward.notification.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;

@Configuration
@EnableRabbit
public class RabbitMqTopologyConfiguration {

    public static final String EVENTS_EXCHANGE = "fixforward.events";
    public static final String EVENTS_QUEUE = "fixforward.notification-service.events";
    public static final String DEAD_LETTER_EXCHANGE = "fixforward.events.dlx";
    public static final String DEAD_LETTER_QUEUE = "fixforward.notification-service.events.dlq";
    public static final String DEAD_LETTER_ROUTING_KEY = "notification-service.events.dead";

    public static final String AI_ASSESSMENT_COMPLETED_ROUTE = "ai.repair-assessment.completed.v1";
    public static final String AI_ASSESSMENT_FAILED_ROUTE = "ai.repair-assessment.failed.v1";
    public static final String REPAIR_JOB_STATUS_CHANGED_ROUTE = "repair-job.status-changed.v1";

    @Bean
    public Declarables notificationRabbitTopology() {
        TopicExchange eventsExchange = new TopicExchange(EVENTS_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);

        Queue notificationQueue = QueueBuilder.durable(EVENTS_QUEUE)
            .deadLetterExchange(DEAD_LETTER_EXCHANGE)
            .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
            .build();

        Queue deadLetterQueue = QueueBuilder.durable(DEAD_LETTER_QUEUE).build();

        Binding completedBinding = BindingBuilder.bind(notificationQueue)
            .to(eventsExchange)
            .with(AI_ASSESSMENT_COMPLETED_ROUTE);
        Binding failedBinding = BindingBuilder.bind(notificationQueue)
            .to(eventsExchange)
            .with(AI_ASSESSMENT_FAILED_ROUTE);
        Binding repairJobBinding = BindingBuilder.bind(notificationQueue)
            .to(eventsExchange)
            .with(REPAIR_JOB_STATUS_CHANGED_ROUTE);
        Binding deadLetterBinding = BindingBuilder.bind(deadLetterQueue)
            .to(deadLetterExchange)
            .with(DEAD_LETTER_ROUTING_KEY);

        return new Declarables(
            eventsExchange,
            deadLetterExchange,
            notificationQueue,
            deadLetterQueue,
            completedBinding,
            failedBinding,
            repairJobBinding,
            deadLetterBinding
        );
    }
}
