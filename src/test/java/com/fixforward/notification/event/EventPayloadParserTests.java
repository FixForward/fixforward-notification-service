package com.fixforward.notification.event;

import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventPayloadParserTests {

    private final EventPayloadParser parser = new EventPayloadParser(JsonMapper.builder().build());

    @Test
    void parsesAiAssessmentCompletedUsingNestedDataEnvelope() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventName":"AIRepairAssessmentCompleted",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:30:00Z",
              "producer":"fixforward-ai-service",
              "correlationId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "data":{
                "repairRequestId":"6170d214-3484-4d9e-a996-c56af173bce9",
                "aiTaskId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
                "assessmentId":"7e7c9529-c8d9-4e44-9efc-59b38374555c",
                "assessmentSchemaVersion":1,
                "assessment":{"summary":"Inspection recommended"}
              }
            }
            """;

        var event = parser.parseAiAssessmentCompleted(payload);

        assertThat(event.repairRequestId().toString())
            .isEqualTo("6170d214-3484-4d9e-a996-c56af173bce9");
        assertThat(event.assessmentSchemaVersion()).isEqualTo(1);
        assertThat(event.assessment().path("summary").asText()).isEqualTo("Inspection recommended");
    }

    @Test
    void parsesAiAssessmentFailedOnlyWhenTerminalAndWithinAttemptLimit() {
        String payload = """
            {
              "eventId":"6f1c8dc8-3f62-4b5e-8a9d-e8cb3f598af3",
              "eventName":"AIRepairAssessmentFailed",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:35:00Z",
              "producer":"fixforward-ai-service",
              "correlationId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "data":{
                "repairRequestId":"6170d214-3484-4d9e-a996-c56af173bce9",
                "aiTaskId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
                "failureCode":"AI_PROVIDER_ERROR",
                "failureStage":"PROVIDER_CALL",
                "attemptCount":3,
                "maxAttempts":3,
                "terminal":true,
                "retryExhaustedAt":"2026-12-05T10:35:00Z"
              }
            }
            """;

        var event = parser.parseAiAssessmentFailed(payload);

        assertThat(event.failureCode()).isEqualTo("AI_PROVIDER_ERROR");
        assertThat(event.failureStage()).isEqualTo("PROVIDER_CALL");
        assertThat(event.attemptCount()).isEqualTo(3);
    }

    @Test
    void parsesRepairJobStatusChangedUsingItsFlatEventTypeContract() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventType":"RepairJobStatusChanged",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:30:00Z",
              "repairJobId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "bookingId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
              "customerId":"7e7c9529-c8d9-4e44-9efc-59b38374555c",
              "previousStatus":"BOOKING_CONFIRMED",
              "newStatus":"TECHNICIAN_ASSIGNED"
            }
            """;

        var event = parser.parseRepairJobStatusChanged(payload);

        assertThat(event.repairJobId().toString())
            .isEqualTo("6170d214-3484-4d9e-a996-c56af173bce9");
        assertThat(event.customerId().toString()).isEqualTo("7e7c9529-c8d9-4e44-9efc-59b38374555c");
        assertThat(event.previousStatus()).isEqualTo("BOOKING_CONFIRMED");
        assertThat(event.newStatus()).isEqualTo("TECHNICIAN_ASSIGNED");
    }


    @Test
    void parsesV2RepairJobStatusChangedWithDomainRecipientIds() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventType":"RepairJobStatusChanged",
              "schemaVersion":2,
              "occurredAt":"2026-12-05T10:30:00Z",
              "repairJobId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "bookingId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
              "customerId":"7e7c9529-c8d9-4e44-9efc-59b38374555c",
              "providerId":"a5c7f3aa-3e65-4f87-8d62-cb79cce6eab1",
              "technicianId":"f3a4c2f0-9f65-47db-8b53-f0a4f7c0d001",
              "previousStatus":"TECHNICIAN_ASSIGNED",
              "newStatus":"TECHNICIAN_ON_THE_WAY"
            }
            """;

        var event = parser.parseRepairJobStatusChanged(payload);

        assertThat(event.schemaVersion()).isEqualTo(2);
        assertThat(event.providerId().toString()).isEqualTo("a5c7f3aa-3e65-4f87-8d62-cb79cce6eab1");
        assertThat(event.technicianId().toString()).isEqualTo("f3a4c2f0-9f65-47db-8b53-f0a4f7c0d001");
    }

    @Test
    void rejectsRepairJobStatusChangedWithoutCustomerRecipient() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventType":"RepairJobStatusChanged",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:30:00Z",
              "repairJobId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "bookingId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
              "previousStatus":"BOOKING_CONFIRMED",
              "newStatus":"TECHNICIAN_ASSIGNED"
            }
            """;

        assertThatThrownBy(() -> parser.parseRepairJobStatusChanged(payload))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("customerId");
    }

    @Test
    void rejectsUnsupportedAiEventSchemaVersion() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventName":"AIRepairAssessmentFailed",
              "schemaVersion":2,
              "occurredAt":"2026-12-05T10:35:00Z",
              "producer":"fixforward-ai-service",
              "correlationId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "data":{}
            }
            """;

        assertThatThrownBy(() -> parser.parseAiAssessmentFailed(payload))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("schemaVersion");
    }

    @Test
    void rejectsNonTerminalAiFailure() {
        String payload = """
            {
              "eventId":"6f1c8dc8-3f62-4b5e-8a9d-e8cb3f598af3",
              "eventName":"AIRepairAssessmentFailed",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:35:00Z",
              "producer":"fixforward-ai-service",
              "correlationId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "data":{
                "repairRequestId":"6170d214-3484-4d9e-a996-c56af173bce9",
                "aiTaskId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
                "failureCode":"AI_PROVIDER_ERROR",
                "failureStage":"PROVIDER_CALL",
                "attemptCount":1,
                "maxAttempts":3,
                "terminal":false,
                "retryExhaustedAt":"2026-12-05T10:35:00Z"
              }
            }
            """;

        assertThatThrownBy(() -> parser.parseAiAssessmentFailed(payload))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("terminal");
    }

    @Test
    void rejectsWrongRepairJobEventType() {
        String payload = """
            {
              "eventId":"2a7e4f4a-1af9-4bd5-a321-75c39edcd913",
              "eventType":"SomethingElse",
              "schemaVersion":1,
              "occurredAt":"2026-12-05T10:30:00Z",
              "repairJobId":"6170d214-3484-4d9e-a996-c56af173bce9",
              "bookingId":"4c44d0a1-9702-4b93-b5ad-0c3ef6a5b7d1",
              "previousStatus":"BOOKING_CONFIRMED",
              "newStatus":"TECHNICIAN_ASSIGNED"
            }
            """;

        assertThatThrownBy(() -> parser.parseRepairJobStatusChanged(payload))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("eventType");
    }

    @Test
    void rejectsMalformedJson() {
        assertThatThrownBy(() -> parser.parseRepairJobStatusChanged("{not-json"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("valid JSON");
    }
}
