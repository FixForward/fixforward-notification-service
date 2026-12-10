package com.fixforward.notification.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.Map;
import java.util.UUID;
@Service
public class NotificationRecipientResolver {
 private final RestClient identity,repairRequests; private final InternalServiceTokenProvider tokens;
 public NotificationRecipientResolver(InternalServiceTokenProvider tokens,
  @Value("\${fixforward.internal.identity.base-url}") String identityUrl,
  @Value("\${fixforward.internal.repair-request.base-url}") String repairUrl) {
  this.tokens=tokens; identity=RestClient.builder().baseUrl(identityUrl).build(); repairRequests=RestClient.builder().baseUrl(repairUrl).build();
 }
 public UUID customerIdForRepairRequest(UUID id) {
  @SuppressWarnings("unchecked") Map<String,Object> data=repairRequests.get().uri("/internal/v1/repair-requests/{id}/notification-recipient",id)
   .headers(h->h.setBearerAuth(tokens.getToken("notification.recipient.read"))).retrieve().body(Map.class);
  if(data==null||!id.toString().equals(data.get("repairRequestId"))||!(data.get("customerId") instanceof String customer))
   throw new IllegalStateException("Invalid recipient response from Repair Request Service");
  return UUID.fromString(customer);
 }
 public String emailForUser(UUID id) {
  @SuppressWarnings("unchecked") Map<String,Object> data=identity.get().uri("/internal/v1/users/{id}/notification-contact",id)
   .headers(h->h.setBearerAuth(tokens.getToken("notification.contact.read"))).retrieve().body(Map.class);
  if(data==null||!id.toString().equals(data.get("userId"))||!(data.get("email") instanceof String email)||email.isBlank())
   throw new IllegalStateException("Invalid contact response from Identity Service");
  return email;
 }
}