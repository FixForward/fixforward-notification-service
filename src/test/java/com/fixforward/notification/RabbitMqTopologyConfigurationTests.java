package com.fixforward.notification;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitMqTopologyConfigurationTests {

    private final RabbitMqTopologyConfiguration configuration = new RabbitMqTopologyConfiguration();

    @Test
    void declaresDurableNotificationOwnedQueueAndDeadLetterTopology() {
        Declarables declarables = configuration.notificationRabbitTopology();
        Collection<Declarable> declarations = declarables.getDeclarables();

        TopicExchange eventsExchange = find(declarations, TopicExchange.class);
        DirectExchange deadLetterExchange = find(declarations, DirectExchange.class);
        List<Queue> queues = declarations.stream()
            .filter(Queue.class::isInstance)
            .map(Queue.class::cast)
            .toList();

        assertThat(eventsExchange.getName()).isEqualTo(RabbitMqTopologyConfiguration.EVENTS_EXCHANGE);
        assertThat(eventsExchange.isDurable()).isTrue();
        assertThat(deadLetterExchange.getName()).isEqualTo(RabbitMqTopologyConfiguration.DEAD_LETTER_EXCHANGE);
        assertThat(deadLetterExchange.isDurable()).isTrue();

        Queue mainQueue = queue(queues, RabbitMqTopologyConfiguration.EVENTS_QUEUE);
        Queue deadLetterQueue = queue(queues, RabbitMqTopologyConfiguration.DEAD_LETTER_QUEUE);
        Queue repairJobQueue = queue(queues, RabbitMqTopologyConfiguration.REPAIR_JOB_QUEUE);
        Queue retryQueue = queue(queues, RabbitMqTopologyConfiguration.REPAIR_JOB_RETRY_QUEUE);
        Queue repairJobDeadLetterQueue = queue(queues, RabbitMqTopologyConfiguration.REPAIR_JOB_DEAD_LETTER_QUEUE);

        assertThat(mainQueue.isDurable()).isTrue();
        assertThat(mainQueue.getArguments())
            .containsEntry("x-dead-letter-exchange", RabbitMqTopologyConfiguration.DEAD_LETTER_EXCHANGE)
            .containsEntry("x-dead-letter-routing-key", RabbitMqTopologyConfiguration.DEAD_LETTER_ROUTING_KEY);
        assertThat(deadLetterQueue.isDurable()).isTrue();
        assertThat(repairJobQueue.isDurable()).isTrue();
        assertThat(repairJobQueue.getArguments())
            .containsEntry("x-dead-letter-exchange", RabbitMqTopologyConfiguration.DEAD_LETTER_EXCHANGE)
            .containsEntry("x-dead-letter-routing-key", RabbitMqTopologyConfiguration.REPAIR_JOB_DEAD_LETTER_ROUTING_KEY);
        assertThat(retryQueue.isDurable()).isTrue();
        assertThat(retryQueue.getArguments())
            .containsEntry("x-message-ttl", RabbitMqTopologyConfiguration.REPAIR_JOB_RETRY_DELAY_MS)
            .containsEntry("x-dead-letter-exchange", RabbitMqTopologyConfiguration.EVENTS_EXCHANGE)
            .containsEntry("x-dead-letter-routing-key", RabbitMqTopologyConfiguration.REPAIR_JOB_STATUS_CHANGED_ROUTE);
        assertThat(repairJobDeadLetterQueue.isDurable()).isTrue();
    }

    @Test
    void bindsOnlyDocumentedEventRoutesAndTheNotificationDeadLetterRoute() {
        List<Binding> bindings = configuration.notificationRabbitTopology().getDeclarables().stream()
            .filter(Binding.class::isInstance)
            .map(Binding.class::cast)
            .toList();

        assertThat(bindings)
            .extracting(Binding::getRoutingKey)
            .containsExactlyInAnyOrder(
                RabbitMqTopologyConfiguration.AI_ASSESSMENT_COMPLETED_ROUTE,
                RabbitMqTopologyConfiguration.AI_ASSESSMENT_FAILED_ROUTE,
                RabbitMqTopologyConfiguration.REPAIR_JOB_STATUS_CHANGED_ROUTE,
                RabbitMqTopologyConfiguration.DEAD_LETTER_ROUTING_KEY,
                RabbitMqTopologyConfiguration.REPAIR_JOB_DEAD_LETTER_ROUTING_KEY
            );

        assertThat(bindings)
            .filteredOn(binding -> RabbitMqTopologyConfiguration.EVENTS_QUEUE.equals(binding.getDestination()))
            .extracting(Binding::getRoutingKey)
            .containsExactlyInAnyOrder(
                RabbitMqTopologyConfiguration.AI_ASSESSMENT_COMPLETED_ROUTE,
                RabbitMqTopologyConfiguration.AI_ASSESSMENT_FAILED_ROUTE
            );

        assertThat(bindings)
            .filteredOn(binding -> RabbitMqTopologyConfiguration.REPAIR_JOB_QUEUE.equals(binding.getDestination()))
            .extracting(Binding::getRoutingKey)
            .containsExactly(RabbitMqTopologyConfiguration.REPAIR_JOB_STATUS_CHANGED_ROUTE);

        assertThat(bindings)
            .filteredOn(binding -> RabbitMqTopologyConfiguration.DEAD_LETTER_QUEUE.equals(binding.getDestination()))
            .extracting(Binding::getExchange)
            .containsOnly(RabbitMqTopologyConfiguration.DEAD_LETTER_EXCHANGE);
        assertThat(bindings)
            .filteredOn(binding -> RabbitMqTopologyConfiguration.REPAIR_JOB_DEAD_LETTER_QUEUE.equals(binding.getDestination()))
            .extracting(Binding::getExchange)
            .containsOnly(RabbitMqTopologyConfiguration.DEAD_LETTER_EXCHANGE);
    }

    private Queue queue(List<Queue> queues, String name) {
        return queues.stream().filter(queue -> queue.getName().equals(name)).findFirst().orElseThrow();
    }

    private <T extends Declarable> T find(Collection<Declarable> declarations, Class<T> type) {
        return declarations.stream()
            .filter(type::isInstance)
            .map(type::cast)
            .findFirst()
            .orElseThrow();
    }
}
