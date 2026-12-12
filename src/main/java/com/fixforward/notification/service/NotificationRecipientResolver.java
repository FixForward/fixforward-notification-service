package com.fixforward.notification.service;

import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class NotificationRecipientResolver {
    private final RestClient identity;
    private final RestClient repairRequests;
    private final RestClient providers;
    private final InternalServiceTokenProvider tokens;

    public NotificationRecipientResolver(InternalServiceTokenProvider tokens,
            @Value("${fixforward.internal.identity.base-url}") String identityUrl,
            @Value("${fixforward.internal.repair-request.base-url}") String repairUrl,
            @Value("${fixforward.internal.provider.base-url}") String providerUrl) {
        this.tokens = tokens;
        this.identity = RestClient.builder().baseUrl(identityUrl).build();
        this.repairRequests = RestClient.builder().baseUrl(repairUrl).build();
        this.providers = RestClient.builder().baseUrl(providerUrl).build();
    }

    public UUID customerIdForRepairRequest(UUID id) {
        @SuppressWarnings("unchecked")
        Map<String, Object> data = repairRequests.get()
                .uri("/internal/v1/repair-requests/{id}/notification-recipient", id)
                .headers(h -> h.setBearerAuth(tokens.getToken("notification.recipient.read")))
                .retrieve().body(Map.class);
        if (data == null || !id.toString().equals(data.get("repairRequestId"))
                || !(data.get("customerId") instanceof String customer))
            throw new IllegalStateException("Invalid recipient response from Repair Request Service");
        return UUID.fromString(customer);
    }

    public String emailForUser(UUID id) {
        @SuppressWarnings("unchecked")
        Map<String, Object> data = identity.get().uri("/internal/v1/users/{id}/notification-contact", id)
                .headers(h -> h.setBearerAuth(tokens.getToken("notification.contact.read")))
                .retrieve().body(Map.class);
        return validatedEmail(data, id, "userId", "Identity Service");
    }

    public String emailForProvider(UUID providerId) {
        @SuppressWarnings("unchecked")
        Map<String, Object> data = providers.get()
                .uri("/internal/v1/notifications/providers/{id}/contact", providerId)
                .headers(h -> h.setBearerAuth(tokens.getToken("notification.contact.read")))
                .retrieve().body(Map.class);
        return validatedEmail(data, providerId, "recipientId", "Provider Service");
    }

    public String emailForTechnician(UUID technicianId) {
        @SuppressWarnings("unchecked")
        Map<String, Object> data = providers.get()
                .uri("/internal/v1/notifications/technicians/{id}/contact", technicianId)
                .headers(h -> h.setBearerAuth(tokens.getToken("notification.contact.read")))
                .retrieve().body(Map.class);
        return validatedEmail(data, technicianId, "recipientId", "Provider Service");
    }

    private String validatedEmail(Map<String, Object> data, UUID expectedId, String idField, String serviceName) {
        if (data == null || !expectedId.toString().equals(data.get(idField))
                || !(data.get("email") instanceof String email) || email.isBlank())
            throw new IllegalStateException("Invalid contact response from " + serviceName);
        return email;
    }
}
