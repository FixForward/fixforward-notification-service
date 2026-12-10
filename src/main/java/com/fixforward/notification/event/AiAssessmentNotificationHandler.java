package com.fixforward.notification.event;
import com.fixforward.notification.domain.*;
import com.fixforward.notification.repository.NotificationRepository;
import com.fixforward.notification.service.EmailNotificationDeliveryService;
import com.fixforward.notification.service.NotificationRecipientResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;
@Service
public class AiAssessmentNotificationHandler {
 private final NotificationRepository repository; private final NotificationRecipientResolver recipients;
 private final ObjectProvider<EmailNotificationDeliveryService> emailDelivery;
 public AiAssessmentNotificationHandler(NotificationRepository repository,NotificationRecipientResolver recipients,
  ObjectProvider<EmailNotificationDeliveryService> emailDelivery) {
  this.repository=repository; this.recipients=recipients; this.emailDelivery=emailDelivery;
 }
 @Transactional public void completed(EventPayloadParser.AiAssessmentCompletedEvent event) {
  notify(event.eventId(),event.repairRequestId(),"AI assessment completed","Your repair assessment is ready.");
 }
 @Transactional public void failed(EventPayloadParser.AiAssessmentFailedEvent event) {
  notify(event.eventId(),event.repairRequestId(),"AI assessment could not be completed","Your repair assessment could not be completed. Please try again later.");
 }
 private void notify(UUID eventId,UUID requestId,String title,String message) {
  UUID customer=recipients.customerIdForRepairRequest(requestId);
  String key=eventId+":CUSTOMER:AI_ASSESSMENT_UPDATE:IN_APP";
  if(repository.findByDeduplicationKey(key).isEmpty()) {
   Notification n=new Notification(customer,RecipientType.CUSTOMER,NotificationType.AI_ASSESSMENT_UPDATE,NotificationChannel.IN_APP,title,message);
   n.setSourceEventId(eventId); n.setCorrelationId(requestId); n.setDeduplicationKey(key); n.markDelivered(Instant.now()); repository.save(n);
  }
  EmailNotificationDeliveryService delivery=emailDelivery.getIfAvailable();
  if(delivery!=null) {
   String emailKey=eventId+":CUSTOMER:AI_ASSESSMENT_UPDATE:EMAIL";
   Notification email=repository.findByDeduplicationKey(emailKey).orElseGet(()->{
    Notification n=new Notification(customer,RecipientType.CUSTOMER,NotificationType.AI_ASSESSMENT_UPDATE,NotificationChannel.EMAIL,title,message);
    n.setSourceEventId(eventId); n.setCorrelationId(requestId); n.setDeduplicationKey(emailKey); return repository.save(n);
   });
   if(email.getStatus()!=NotificationStatus.SENT&&email.getStatus()!=NotificationStatus.DELIVERED)
    delivery.deliver(email,recipients.emailForUser(customer));
  }
 }
}