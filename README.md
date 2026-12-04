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

Flyway is enabled and scans `classpath:db/migration`. Hibernate uses `ddl-auto=validate`; it does not create or modify the schema. The first application migration and Notification table are introduced with R7.3, when the entity model is defined.

## Run locally

From the repository root:

    mvn spring-boot:run

The application listens on port 8080 by default. Override it with the SERVER_PORT environment variable. A reachable Notification Service PostgreSQL database and valid DB credentials are required.

## Verify

Run the test suite:

    mvn clean test

The basic application context test uses an isolated in-memory H2 test profile and does not require a running local PostgreSQL server. Flyway is disabled only for that context smoke test; PostgreSQL migration validation will be covered by database-backed tests as the schema is introduced.

Check application health after startup:

    GET http://localhost:8080/actuator/health

## Event integration boundary

When AI assessment events are consumed, their exchange, routing keys, envelope, payload and versioning must follow the canonical J2.5–J2.7 contract documented in the fixforward-infrastructure repository. The Notification Service owns its consumer queue, binding and failure-handling configuration according to the agreed integration design; it must not access another service's database.

## Configuration and secrets

Runtime-specific values must be supplied through environment variables. Never commit credentials, tokens or local .env files.
