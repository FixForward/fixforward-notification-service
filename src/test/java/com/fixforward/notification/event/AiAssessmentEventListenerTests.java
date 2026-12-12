package com.fixforward.notification.event;

import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AiAssessmentEventListenerTests {
    private final EventPayloadParser parser = mock(EventPayloadParser.class);
    private final AiAssessmentNotificationHandler handler = mock(AiAssessmentNotificationHandler.class);
    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final Channel channel = mock(Channel.class);
    private final AiAssessmentEventListener listener =
        new AiAssessmentEventListener(parser, handler, JsonMapper.builder().build(), rabbitTemplate);

    @Test
    void schedulesBoundedRetryAndAcknowledgesOriginalAfterRetryPublish() throws Exception {
        when(parser.parseAiAssessmentCompleted(any())).thenReturn(null);
        doThrow(new IllegalStateException("temporary downstream outage"))
            .when(handler).completed(isNull());

        Message message = message("{\"eventName\":\"AIRepairAssessmentCompleted\"}", 0);
        listener.consume(message, channel);

        verify(rabbitTemplate).send(
            eq(RabbitMqTopologyConfiguration.AI_ASSESSMENT_COMPLETED_RETRY_QUEUE), any(Message.class));
        verify(channel).basicAck(41L, false);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void deadLettersEventAfterRetryBudgetIsExhausted() throws Exception {
        when(parser.parseAiAssessmentFailed(any())).thenReturn(null);
        doThrow(new IllegalStateException("temporary downstream outage"))
            .when(handler).failed(isNull());

        listener.consume(message("{\"eventName\":\"AIRepairAssessmentFailed\"}", 3), channel);

        verify(channel).basicNack(41L, false, false);
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void permanentlyRejectsMalformedJsonWithoutRetry() throws Exception {
        listener.consume(message("{not-json", 0), channel);

        verify(channel).basicNack(41L, false, false);
        verifyNoInteractions(rabbitTemplate);
        verifyNoInteractions(parser, handler);
    }

    private Message message(String body, int retryCount) {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(41L);
        properties.setHeader(AiAssessmentEventListener.RETRY_COUNT_HEADER, retryCount);
        return new Message(body.getBytes(java.nio.charset.StandardCharsets.UTF_8), properties);
    }
}
