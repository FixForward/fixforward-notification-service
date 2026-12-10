package com.fixforward.notification.event;
import com.fixforward.notification.config.RabbitMqTopologyConfiguration;
import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
@Component
public class AiAssessmentEventListener {
 private final EventPayloadParser parser; private final AiAssessmentNotificationHandler handler; private final JsonMapper mapper;
 public AiAssessmentEventListener(EventPayloadParser parser,AiAssessmentNotificationHandler handler,JsonMapper mapper) {
  this.parser=parser; this.handler=handler; this.mapper=mapper;
 }
 @RabbitListener(queues=RabbitMqTopologyConfiguration.EVENTS_QUEUE)
 public void consume(Message message,Channel channel)throws IOException {
  long tag=message.getMessageProperties().getDeliveryTag(); String payload=new String(message.getBody(),StandardCharsets.UTF_8);
  try {
   var root=mapper.readTree(payload); String name=root.path("eventName").asString("");
   if("AIRepairAssessmentCompleted".equals(name)) handler.completed(parser.parseAiAssessmentCompleted(payload));
   else if("AIRepairAssessmentFailed".equals(name)) handler.failed(parser.parseAiAssessmentFailed(payload));
   else throw new IllegalArgumentException("Unsupported AI notification eventName");
   channel.basicAck(tag,false);
  } catch(IllegalArgumentException | JacksonException invalid) { channel.basicNack(tag,false,false); }
    catch(RuntimeException transientFailure) { channel.basicNack(tag,false,true); }
 }
}