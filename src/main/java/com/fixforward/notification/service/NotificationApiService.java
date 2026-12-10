package com.fixforward.notification.service;

import com.fixforward.notification.api.NotificationResponse;
import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationApiService {
    private final NotificationRepository repository;

    public NotificationApiService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listForCustomer(UUID customerId) {
        return repository.findByRecipientIdOrderByCreatedAtDesc(customerId).stream()
            .map(NotificationApiService::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public NotificationResponse getForCustomer(UUID customerId, UUID notificationId) {
        return toResponse(findOwnedNotification(customerId, notificationId));
    }

    @Transactional
    public NotificationResponse markRead(UUID customerId, UUID notificationId) {
        Notification notification = findOwnedNotification(customerId, notificationId);
        if (notification.getChannel() != NotificationChannel.IN_APP) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Only in-app notifications can be marked read.");
        }
        notification.markRead(Instant.now());
        return toResponse(repository.save(notification));
    }

    private Notification findOwnedNotification(UUID customerId, UUID notificationId) {
        Notification notification = repository.findById(notificationId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found."));
        if (!customerId.equals(notification.getRecipientId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found.");
        }
        return notification;
    }

    private static NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
            notification.getId(),
            notification.getRecipientId(),
            notification.getRecipientType(),
            notification.getNotificationType(),
            notification.getChannel(),
            notification.getTitle(),
            notification.getMessage(),
            notification.getStatus(),
            notification.getSourceEventId(),
            notification.getCorrelationId(),
            notification.getCreatedAt(),
            notification.getSentAt(),
            notification.getDeliveredAt(),
            notification.getReadAt(),
            notification.getAttemptCount(),
            notification.getFailureReason()
        );
    }
}
