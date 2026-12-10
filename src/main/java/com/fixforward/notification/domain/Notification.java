package com.fixforward.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "notifications",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_notifications_deduplication_key", columnNames = "deduplication_key")
    },
    indexes = {
        @Index(name = "idx_notifications_recipient_created", columnList = "recipient_id, created_at"),
        @Index(name = "idx_notifications_source_event", columnList = "source_event_id")
    }
)
public class Notification {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_type", nullable = false, length = 30)
    private RecipientType recipientType;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 40)
    private NotificationType notificationType;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 20)
    private NotificationChannel channel;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, length = 4000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NotificationStatus status;

    @Column(name = "source_event_id")
    private UUID sourceEventId;

    @Column(name = "correlation_id")
    private UUID correlationId;

    // Set by event handling when a stable event-to-recipient delivery identity is known.
    // Nullable for manually-created notifications and events that do not require deduplication.
    @Column(name = "deduplication_key", length = 200)
    private String deduplicationKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {
    }

    public Notification(
        UUID recipientId,
        RecipientType recipientType,
        NotificationType notificationType,
        NotificationChannel channel,
        String title,
        String message
    ) {
        this.recipientId = recipientId;
        this.recipientType = recipientType;
        this.notificationType = notificationType;
        this.channel = channel;
        this.title = title;
        this.message = message;
        this.status = NotificationStatus.PENDING;
    }

    @PrePersist
    void applyPersistenceDefaults() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = NotificationStatus.PENDING;
        }
    }

    public UUID getId() { return id; }
    public UUID getRecipientId() { return recipientId; }
    public RecipientType getRecipientType() { return recipientType; }
    public NotificationType getNotificationType() { return notificationType; }
    public NotificationChannel getChannel() { return channel; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public NotificationStatus getStatus() { return status; }
    public UUID getSourceEventId() { return sourceEventId; }
    public UUID getCorrelationId() { return correlationId; }
    public String getDeduplicationKey() { return deduplicationKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public int getAttemptCount() { return attemptCount; }
    public String getFailureReason() { return failureReason; }
    public Instant getReadAt() { return readAt; }

    public void setSourceEventId(UUID sourceEventId) { this.sourceEventId = sourceEventId; }
    public void setCorrelationId(UUID correlationId) { this.correlationId = correlationId; }
    public void setDeduplicationKey(String deduplicationKey) { this.deduplicationKey = deduplicationKey; }
    public void setStatus(NotificationStatus status) { this.status = status; }
    public void markAttempted(Instant attemptedAt) {
        this.attemptCount++;
        this.lastAttemptAt = attemptedAt;
        this.status = NotificationStatus.PENDING;
        this.failureReason = null;
    }
    public void markSent(Instant sentAt) {
        this.status = NotificationStatus.SENT;
        this.sentAt = sentAt;
        this.failureReason = null;
    }
    public void markDelivered(Instant deliveredAt) {
        this.status = NotificationStatus.DELIVERED;
        this.deliveredAt = deliveredAt;
    }
    public void markRead(Instant readAt) {
        if (this.status == NotificationStatus.READ && this.readAt != null) {
            return;
        }
        this.status = NotificationStatus.READ;
        this.readAt = readAt;
        if (this.deliveredAt == null) {
            this.deliveredAt = readAt;
        }
    }
    public void markFailed(String failureReason) {
        this.status = NotificationStatus.FAILED;
        this.failureReason = failureReason == null ? "Delivery failed"
            : failureReason.substring(0, Math.min(failureReason.length(), 1000));
    }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
}
