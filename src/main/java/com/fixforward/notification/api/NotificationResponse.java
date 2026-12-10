package com.fixforward.notification.api;

import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationStatus;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
    UUID id,
    UUID recipientId,
    RecipientType recipientType,
    NotificationType type,
    NotificationChannel channel,
    String title,
    String message,
    NotificationStatus status,
    UUID sourceEventId,
    UUID correlationId,
    Instant createdAt,
    Instant sentAt,
    Instant deliveredAt,
    Instant readAt,
    int attemptCount,
    String failureReason
) {
}
