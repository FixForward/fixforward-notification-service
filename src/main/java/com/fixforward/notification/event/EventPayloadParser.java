package com.fixforward.notification.event;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@Component
public class EventPayloadParser {
    private static final String AI_COMPLETED = "AIRepairAssessmentCompleted";
    private static final String AI_FAILED = "AIRepairAssessmentFailed";
    private static final String REPAIR_JOB_STATUS_CHANGED = "RepairJobStatusChanged";
    private final JsonMapper objectMapper;

    public EventPayloadParser(JsonMapper objectMapper) { this.objectMapper = objectMapper; }

    public AiAssessmentCompletedEvent parseAiAssessmentCompleted(String payload) {
        JsonNode root = readObject(payload);
        validateAiEnvelope(root, AI_COMPLETED);
        JsonNode data = requiredObject(root, "data");
        UUID repairRequestId = requiredUuid(data, "repairRequestId");
        UUID correlationId = requiredUuid(root, "correlationId");
        if (!correlationId.equals(repairRequestId)) throw invalid("correlationId must equal data.repairRequestId");
        UUID aiTaskId = requiredUuid(data, "aiTaskId");
        UUID assessmentId = requiredUuid(data, "assessmentId");
        int assessmentSchemaVersion = requiredPositiveInt(data, "assessmentSchemaVersion");
        JsonNode assessment = requiredObject(data, "assessment");
        if (assessment.isEmpty()) throw invalid("data.assessment must not be empty");
        return new AiAssessmentCompletedEvent(requiredUuid(root, "eventId"), requiredInstant(root, "occurredAt"),
            correlationId, repairRequestId, aiTaskId, assessmentId, assessmentSchemaVersion, assessment.deepCopy());
    }

    public AiAssessmentFailedEvent parseAiAssessmentFailed(String payload) {
        JsonNode root = readObject(payload);
        validateAiEnvelope(root, AI_FAILED);
        JsonNode data = requiredObject(root, "data");
        UUID repairRequestId = requiredUuid(data, "repairRequestId");
        UUID correlationId = requiredUuid(root, "correlationId");
        if (!correlationId.equals(repairRequestId)) throw invalid("correlationId must equal data.repairRequestId");
        String failureStage = requiredText(data, "failureStage");
        if (!("PROVIDER_CALL".equals(failureStage) || "STRUCTURED_OUTPUT".equals(failureStage)
            || "ASSESSMENT_VALIDATION".equals(failureStage))) throw invalid("data.failureStage is not supported");
        int attemptCount = requiredPositiveInt(data, "attemptCount");
        int maxAttempts = requiredPositiveInt(data, "maxAttempts");
        if (attemptCount > maxAttempts) throw invalid("data.attemptCount must not exceed data.maxAttempts");
        JsonNode terminal = data.get("terminal");
        if (terminal == null || !terminal.isBoolean() || !terminal.booleanValue())
            throw invalid("data.terminal must be true for a terminal failure event");
        return new AiAssessmentFailedEvent(requiredUuid(root, "eventId"), requiredInstant(root, "occurredAt"),
            correlationId, repairRequestId, requiredUuid(data, "aiTaskId"), requiredText(data, "failureCode"),
            failureStage, attemptCount, maxAttempts, requiredInstant(data, "retryExhaustedAt"));
    }

    /** Supports v1 customer-only messages and v2 messages with optional provider/technician entity IDs. */
    public RepairJobStatusChangedEvent parseRepairJobStatusChanged(String payload) {
        JsonNode root = readObject(payload);
        if (!REPAIR_JOB_STATUS_CHANGED.equals(requiredText(root, "eventType")))
            throw invalid("eventType must be " + REPAIR_JOB_STATUS_CHANGED);
        int version = requiredSchemaVersion(root, 1, 2);
        return new RepairJobStatusChangedEvent(requiredUuid(root, "eventId"), requiredInstant(root, "occurredAt"),
            requiredUuid(root, "repairJobId"), requiredUuid(root, "bookingId"), requiredUuid(root, "customerId"),
            optionalUuid(root, "providerId"), optionalUuid(root, "technicianId"),
            requiredText(root, "previousStatus"), requiredText(root, "newStatus"), version);
    }

    private void validateAiEnvelope(JsonNode root, String expectedEventName) {
        if (!expectedEventName.equals(requiredText(root, "eventName"))) throw invalid("eventName must be " + expectedEventName);
        requireSchemaVersion(root);
        if (!"fixforward-ai-service".equals(requiredText(root, "producer"))) throw invalid("producer must be fixforward-ai-service");
    }
    private void requireSchemaVersion(JsonNode root) { requiredSchemaVersion(root, 1, 1); }
    private int requiredSchemaVersion(JsonNode root, int min, int max) {
        JsonNode version = root.get("schemaVersion");
        if (version == null || !version.isIntegralNumber() || version.intValue() < min || version.intValue() > max)
            throw invalid("schemaVersion must be between " + min + " and " + max);
        return version.intValue();
    }
    private JsonNode readObject(String payload) {
        if (payload == null || payload.isBlank()) throw invalid("Event payload must not be blank");
        try {
            JsonNode root = objectMapper.readTree(payload);
            if (root == null || !root.isObject()) throw invalid("Event payload must be a JSON object");
            return root;
        } catch (JacksonException exception) { throw new IllegalArgumentException("Event payload is not valid JSON", exception); }
    }
    private JsonNode requiredObject(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || !value.isObject()) throw invalid(field + " must be a JSON object");
        return value;
    }
    private String requiredText(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) throw invalid(field + " must be a non-blank string");
        return value.asText();
    }
    private UUID requiredUuid(JsonNode parent, String field) {
        try { return UUID.fromString(requiredText(parent, field)); }
        catch (IllegalArgumentException exception) { throw invalid(field + " must be a UUID"); }
    }
    private UUID optionalUuid(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isTextual() || value.asText().isBlank()) throw invalid(field + " must be a UUID when present");
        try { return UUID.fromString(value.asText()); }
        catch (IllegalArgumentException exception) { throw invalid(field + " must be a UUID"); }
    }
    private Instant requiredInstant(JsonNode parent, String field) {
        try { return Instant.parse(requiredText(parent, field)); }
        catch (DateTimeParseException exception) { throw invalid(field + " must be an ISO-8601 instant"); }
    }
    private int requiredPositiveInt(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || !value.isIntegralNumber() || value.intValue() < 1) throw invalid(field + " must be a positive integer");
        return value.intValue();
    }
    private IllegalArgumentException invalid(String message) { return new IllegalArgumentException("Invalid notification event: " + message); }

    public record AiAssessmentCompletedEvent(UUID eventId, Instant occurredAt, UUID correlationId,
            UUID repairRequestId, UUID aiTaskId, UUID assessmentId, int assessmentSchemaVersion, JsonNode assessment) { }
    public record AiAssessmentFailedEvent(UUID eventId, Instant occurredAt, UUID correlationId,
            UUID repairRequestId, UUID aiTaskId, String failureCode, String failureStage,
            int attemptCount, int maxAttempts, Instant retryExhaustedAt) { }
    public record RepairJobStatusChangedEvent(UUID eventId, Instant occurredAt, UUID repairJobId,
            UUID bookingId, UUID customerId, UUID providerId, UUID technicianId,
            String previousStatus, String newStatus, int schemaVersion) {
        public RepairJobStatusChangedEvent(UUID eventId, Instant occurredAt, UUID repairJobId, UUID bookingId,
                UUID customerId, String previousStatus, String newStatus) {
            this(eventId, occurredAt, repairJobId, bookingId, customerId, null, null, previousStatus, newStatus, 1);
        }
    }
}
