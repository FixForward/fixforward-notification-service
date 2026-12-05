# FixForward Notification Service

The Notification Service is responsible for recording and delivering notifications to FixForward customers, service providers and technicians. Its planned capabilities include asynchronous event consumption, email and in-app notifications, templates, delivery tracking and retry handling.

This repository is being developed according to Raja's Individual Development Plan (R7).

## Technology baseline

- Java 21
- Spring Boot 4.2.0
- Maven
- Spring MVC and Spring Boot Actuator
- Spring Data JPA
- PostgreSQL
- Flyway database migrations
- Spring AMQP / RabbitMQ
- Jakarta Bean Validation

## Prerequisites

- JDK 21
- Apache Maven 3.9 or later
- Shared FixForward PostgreSQL infrastructure running locally, or an accessible PostgreSQL instance
- Shared FixForward RabbitMQ infrastructure running locally, or an accessible RabbitMQ broker

## Database configuration

The Notification Service uses its own PostgreSQL database. It must not connect to another microservice's database.

| Environment variable | Default | Purpose |
|---|---|---|
| DB_URL | jdbc:postgresql://localhost:5432/notification_db | Notification database JDBC URL |
| DB_USERNAME | notification_user | Dedicated database user |
| DB_PASSWORD | empty | Dedicated database password |
| SERVER_PORT | 8080 | HTTP server port |

Provision the `notification_db` database and `notification_user` role in the shared PostgreSQL instance using the project's infrastructure/database provisioning procedure. Grant that user access only to the Notification Service database and its required schema objects. Supply the credentials through the local environment; do not commit passwords or .env files.

Flyway is enabled and scans `classpath:db/migration`. Hibernate uses `ddl-auto=validate`; it does not create or modify the schema. Migration `V1__create_notifications_table.sql` creates the notification persistence schema.

## Notification persistence model (R7.3)

The `notifications` table stores:
- A UUID notification ID and UUID recipient ID, with a recipient type discriminator. Recipient IDs are owned by other services; there are deliberately no cross-service foreign keys.
- Notification type, channel, title, message and lifecycle status.
- Optional source event ID and correlation ID for tracing.
- An optional unique `deduplication_key`. Event handling should populate this with a stable event/recipient/notification-purpose identity when idempotent creation is required. A source event can legitimately produce more than one notification, so source event ID alone is not constrained to be unique.
- Creation, delivery and read timestamps.

Enum values are stored as strings and constrained by the database migration. Initial values are:
- Recipient types: `CUSTOMER`, `PROVIDER`, `TECHNICIAN`, `ADMIN`
- Notification types: `BOOKING_UPDATE`, `REPAIR_JOB_UPDATE`, `AI_ASSESSMENT_UPDATE`, `GENERAL`
- Channels: `IN_APP`, `EMAIL`
- Statuses: `PENDING`, `SENT`, `DELIVERED`, `READ`, `FAILED`

The repository supports recipient notification history and lookup by deduplication key.

## RabbitMQ consumer topology (R7.4)

The Notification Service consumes from the shared durable topic exchange `fixforward.events`. It declares and owns its own durable queue and dead-letter queue; it does not declare, bind or modify queues owned by other services.

| Element | Name |
|---|---|
| Main exchange | `fixforward.events` (durable topic) |
| Notification queue | `fixforward.notification-service.events` (durable) |
| Dead-letter exchange | `fixforward.events.dlx` (durable direct) |
| Dead-letter queue | `fixforward.notification-service.events.dlq` (durable) |
| Dead-letter routing key | `notification-service.events.dead` |

The Notification queue binds to these documented routes:
- `ai.repair-assessment.completed.v1`
- `ai.repair-assessment.failed.v1`
- `repair-job.status-changed.v1`

The AI assessment routes and envelope follow the canonical J2.5–J2.7 contract in the infrastructure repository. The repair-job route follows the Booking and Job Service R6.11 event contract. R7.5 introduces event-specific payload parsing and schema validation. Recipient resolution and live message consumption remain gated on the jointly agreed recipient-identity contract; R7.4 does not acknowledge or discard messages through placeholder handlers.

### RabbitMQ environment variables

| Variable | Default | Purpose |
|---|---|---|
| RABBITMQ_HOST | localhost | Broker host |
| RABBITMQ_PORT | 5672 | Broker AMQP port |
| RABBITMQ_USERNAME | guest | Broker username |
| RABBITMQ_PASSWORD | guest | Broker password |
| RABBITMQ_LISTENER_AUTO_STARTUP | false | Enables listener containers when safe event handlers are available |

R7.4 declares the topology but keeps listener auto-startup disabled by default. R7.5 adds event-specific parsers for the two AI assessment envelope events and the flat RepairJobStatusChanged event. The parsers validate event identity, schema version, required UUIDs/timestamps and event-specific fields. AI events are checked against the exact producer and correlation contract. Listener consumption remains disabled until recipient identity is agreed with the producer services and the notification persistence/acknowledgement flow is complete. Retry limits and retry scheduling are deferred to R7.10; no numeric retry policy is defined here.

## Run locally

From the repository root:

    mvn spring-boot:run

The application listens on port 8080 by default. Override it with SERVER_PORT. A reachable Notification Service PostgreSQL database and valid DB credentials are required. RabbitMQ topology declarations require a reachable broker; set its connection variables as described above.

## Verify

Run the test suite:

    mvn clean test

The test profile uses an isolated in-memory H2 database in PostgreSQL compatibility mode. Flyway applies the real versioned migration and Hibernate validates the resulting schema. Topology declaration tests validate the configured exchange, queues, bindings and dead-letter arguments without requiring a running RabbitMQ broker. These H2 tests are not a substitute for running the database migration against PostgreSQL or checking broker declarations against the shared RabbitMQ instance.

Check application health after startup:

    GET http://localhost:8080/actuator/health

## Event integration boundary

The Notification Service owns its notification database, queue, bindings and dead-letter queue. It consumes shared events; it does not access another microservice's database or reuse another consumer's queue. Event IDs are the stable identity for at-least-once delivery and will be used for deduplication by the R7.5 event handler.

## Configuration and secrets

Runtime-specific values must be supplied through environment variables. Never commit credentials, tokens or local .env files.


## Event payload handling (R7.5 — in progress)

The event parser preserves the documented wire-format differences:
- AI assessment events use `eventName`, `producer`, `correlationId` and nested `data`, as defined by J2.5–J2.7.
- Repair job status events use `eventType` and the flat R6.11 payload.

Only schema version 1 is currently supported. Parsing validates required fields and rejects malformed, unsupported or non-terminal AI failure messages. The parser does not resolve recipients or create notifications.

### Recipient identity integration gate

The current three producer contracts do not include notification recipient IDs, while the Notification entity requires a recipient UUID and recipient type. The preferred direction is to add the necessary recipient identifiers to the producer event contracts, subject to joint agreement on recipient roles, field names, ownership and compatibility/versioning.

Until that contract and producer updates are complete:
- Do not infer recipient IDs from repair request, task, booking or job IDs.
- Do not query another service's database or use customer-facing APIs as an internal lookup contract.
- Do not persist recipient-specific notifications or enable live listener consumption.
