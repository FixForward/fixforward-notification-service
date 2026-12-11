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
    public static final String REPAIR_JOB_QUEUE = "fixforward.notification-service.repair-job-status";
    public static final String REPAIR_JOB_RETRY_QUEUE = "fixforward.notification-service.repair-job-status.retry";
    public static final String REPAIR_JOB_DEAD_LETTER_QUEUE = "fixforward.notification-service.repair-job-status.dlq";
    public static final String REPAIR_JOB_DEAD_LETTER_ROUTING_KEY = "notification-service.repair-job-status.dead";
    public static final String REPAIR_JOB_RETRY_ROUTING_KEY = "notification-service.repair-job-status.retry";
    public static final int REPAIR_JOB_RETRY_DELAY_MS = 5_000;
    public static final String AI_ASSESSMENT_COMPLETED_ROUTE = "ai.repair-assessment.completed.v1";
    public static final String AI_ASSESSMENT_FAILED_ROUTE = "ai.repair-assessment.failed.v1";
    public static final String AI_ASSESSMENT_COMPLETED_RETRY_QUEUE = "fixforward.notification-service.events.completed.retry";
    public static final String AI_ASSESSMENT_FAILED_RETRY_QUEUE = "fixforward.notification-service.events.failed.retry";
    public static final int AI_ASSESSMENT_RETRY_DELAY_MS = 5_000;
    public static final String REPAIR_JOB_STATUS_CHANGED_ROUTE = "repair-job.status-changed.v1";

    @Bean
    public Declarables notificationRabbitTopology() {
        TopicExchange eventsExchange = new TopicExchange(EVENTS_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);

        Queue aiQueue = QueueBuilder.durable(EVENTS_QUEUE)
            .deadLetterExchange(DEAD_LETTER_EXCHANGE)
            .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY).build();
        Queue aiDeadLetterQueue = QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
        Queue aiCompletedRetryQueue = QueueBuilder.durable(AI_ASSESSMENT_COMPLETED_RETRY_QUEUE)
            .ttl(AI_ASSESSMENT_RETRY_DELAY_MS)
            .deadLetterExchange(EVENTS_EXCHANGE)
            .deadLetterRoutingKey(AI_ASSESSMENT_COMPLETED_ROUTE).build();
        Queue aiFailedRetryQueue = QueueBuilder.durable(AI_ASSESSMENT_FAILED_RETRY_QUEUE)
            .ttl(AI_ASSESSMENT_RETRY_DELAY_MS)
            .deadLetterExchange(EVENTS_EXCHANGE)
            .deadLetterRoutingKey(AI_ASSESSMENT_FAILED_ROUTE).build();

        Queue repairJobQueue = QueueBuilder.durable(REPAIR_JOB_QUEUE)
            .deadLetterExchange(DEAD_LETTER_EXCHANGE)
            .deadLetterRoutingKey(REPAIR_JOB_DEAD_LETTER_ROUTING_KEY).build();
        Queue repairJobRetryQueue = QueueBuilder.durable(REPAIR_JOB_RETRY_QUEUE)
            .ttl(REPAIR_JOB_RETRY_DELAY_MS)
            .deadLetterExchange(EVENTS_EXCHANGE)
            .deadLetterRoutingKey(REPAIR_JOB_STATUS_CHANGED_ROUTE).build();
        Queue repairJobDeadLetterQueue = QueueBuilder.durable(REPAIR_JOB_DEAD_LETTER_QUEUE).build();

        Binding completed = BindingBuilder.bind(aiQueue).to(eventsExchange).with(AI_ASSESSMENT_COMPLETED_ROUTE);
        Binding failed = BindingBuilder.bind(aiQueue).to(eventsExchange).with(AI_ASSESSMENT_FAILED_ROUTE);
        Binding aiDead = BindingBuilder.bind(aiDeadLetterQueue).to(deadLetterExchange).with(DEAD_LETTER_ROUTING_KEY);
        Binding repairJob = BindingBuilder.bind(repairJobQueue).to(eventsExchange).with(REPAIR_JOB_STATUS_CHANGED_ROUTE);
        Binding repairJobDead = BindingBuilder.bind(repairJobDeadLetterQueue).to(deadLetterExchange)
            .with(REPAIR_JOB_DEAD_LETTER_ROUTING_KEY);

        return new Declarables(eventsExchange, deadLetterExchange, aiQueue, aiDeadLetterQueue,
            aiCompletedRetryQueue, aiFailedRetryQueue, repairJobQueue, repairJobRetryQueue,
            repairJobDeadLetterQueue, completed, failed, aiDead, repairJob, repairJobDead);
    }
}