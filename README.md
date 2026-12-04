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
- Jakarta Bean Validation

## Prerequisites

- JDK 21
- Apache Maven 3.9 or later
- Shared FixForward PostgreSQL infrastructure running locally, or an accessible PostgreSQL instance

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

The repository supports recipient notification history and lookup by deduplication key. Queue consumers, email delivery, templates, retries and delivery orchestration are introduced in later R7 tasks.

## Run locally

From the repository root:

    mvn spring-boot:run

The application listens on port 8080 by default. Override it with the SERVER_PORT environment variable. A reachable Notification Service PostgreSQL database and valid DB credentials are required.

## Verify

Run the test suite:

    mvn clean test

The test profile uses an isolated in-memory H2 database in PostgreSQL compatibility mode. Flyway applies the real versioned migration and Hibernate validates the resulting schema. This verifies migration/entity compatibility in H2; it is not a substitute for running the migration against the project's actual PostgreSQL instance.

Check application health after startup:

    GET http://localhost:8080/actuator/health

## Event integration boundary

When AI assessment events are consumed, their exchange, routing keys, envelope, payload and versioning must follow the canonical J2.5–J2.7 contract documented in the fixforward-infrastructure repository. The Notification Service owns its consumer queue, binding and failure-handling configuration according to the agreed integration design; it must not access another service's database.

## Configuration and secrets

Runtime-specific values must be supplied through environment variables. Never commit credentials, tokens or local .env files.
