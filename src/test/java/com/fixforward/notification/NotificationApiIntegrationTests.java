package com.fixforward.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationStatus;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.fixforward.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class NotificationApiIntegrationTests {

    private static final UUID CUSTOMER_ID =
        UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID OTHER_CUSTOMER_ID =
        UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NotificationRepository repository;

    @BeforeEach
    void clearNotifications() {
        repository.deleteAll();
    }

    @Test
    void listsGetsAndReadsOnlyTheAuthenticatedCustomersInAppNotifications() throws Exception {
        Notification owned = notification(CUSTOMER_ID, "Owned repair update");
        owned.markDelivered(Instant.parse("2026-12-10T00:00:00Z"));
        repository.save(owned);

        Notification other = notification(OTHER_CUSTOMER_ID, "Other customer's update");
        repository.save(other);

        mvc.perform(get("/api/v1/notifications")
                .with(customer(CUSTOMER_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(owned.getId().toString()))
            .andExpect(jsonPath("$[0].recipientId").value(CUSTOMER_ID.toString()));

        mvc.perform(get("/api/v1/notifications/{id}", owned.getId())
                .with(customer(CUSTOMER_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("DELIVERED"));

        mvc.perform(patch("/api/v1/notifications/{id}/read", owned.getId())
                .with(customer(CUSTOMER_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("READ"))
            .andExpect(jsonPath("$.readAt").exists());

        Notification reloaded = repository.findById(owned.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(NotificationStatus.READ);
        assertThat(reloaded.getReadAt()).isNotNull();

        mvc.perform(get("/api/v1/notifications/{id}", owned.getId())
                .with(customer(OTHER_CUSTOMER_ID)))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/api/v1/notifications"))
            .andExpect(status().isUnauthorized());

        mvc.perform(get("/actuator/health/readiness"))
            .andExpect(status().isOk());
    }

    @Test
    void rejectsReadForEmailNotifications() throws Exception {
        Notification email = notification(
            CUSTOMER_ID, "Email update", NotificationChannel.EMAIL);
        email.setStatus(NotificationStatus.SENT);
        repository.save(email);

        mvc.perform(patch("/api/v1/notifications/{id}/read", email.getId())
                .with(customer(CUSTOMER_ID)))
            .andExpect(status().isBadRequest());
    }

    private Notification notification(UUID customerId, String title) {
        return notification(customerId, title, NotificationChannel.IN_APP);
    }

    private Notification notification(
        UUID customerId,
        String title,
        NotificationChannel channel
    ) {
        Notification notification = new Notification(
            customerId,
            RecipientType.CUSTOMER,
            NotificationType.REPAIR_JOB_UPDATE,
            channel,
            title,
            "Your repair has changed."
        );
        notification.setSourceEventId(UUID.randomUUID());
        notification.setCorrelationId(UUID.randomUUID());
        return notification;
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor customer(
        UUID customerId
    ) {
        return jwt()
            .jwt(token -> token
                .tokenValue("customer-test-token")
                .claim("userId", customerId.toString())
                .claim("roles", List.of("ROLE_CUSTOMER")))
            .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }
}
