CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL,
    recipient_type VARCHAR(30) NOT NULL,
    notification_type VARCHAR(40) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(4000) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    source_event_id UUID,
    correlation_id UUID,
    deduplication_key VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    delivered_at TIMESTAMP WITH TIME ZONE,
    read_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_notifications_deduplication_key UNIQUE (deduplication_key),
    CONSTRAINT chk_notifications_recipient_type
        CHECK (recipient_type IN ('CUSTOMER', 'PROVIDER', 'TECHNICIAN', 'ADMIN')),
    CONSTRAINT chk_notifications_type
        CHECK (notification_type IN ('BOOKING_UPDATE', 'REPAIR_JOB_UPDATE', 'AI_ASSESSMENT_UPDATE', 'GENERAL')),
    CONSTRAINT chk_notifications_channel
        CHECK (channel IN ('IN_APP', 'EMAIL')),
    CONSTRAINT chk_notifications_status
        CHECK (status IN ('PENDING', 'SENT', 'DELIVERED', 'READ', 'FAILED'))
);

CREATE INDEX idx_notifications_recipient_created
    ON notifications (recipient_id, created_at DESC);

CREATE INDEX idx_notifications_source_event
    ON notifications (source_event_id);
