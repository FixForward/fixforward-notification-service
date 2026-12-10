ALTER TABLE notifications
    ADD COLUMN sent_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN last_attempt_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN failure_reason VARCHAR(1000);

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_attempt_count_nonnegative
    CHECK (attempt_count >= 0);
