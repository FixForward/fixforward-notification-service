# FixForward Notification Service

The Notification Service is responsible for recording and delivering notifications to FixForward customers, service providers and technicians. Its planned capabilities include asynchronous event consumption, email and in-app notifications, templates, delivery tracking and retry handling.

This repository is being developed according to Raja's Individual Development Plan (R7).

## Technology baseline

- Java 21
- Spring Boot 4.2.0
- Maven
- Spring MVC
- Spring Boot Actuator
- Jakarta Bean Validation

## Prerequisites

- JDK 21
- Apache Maven 3.9 or later

## Run locally

From the repository root:

    mvn spring-boot:run

The application listens on port 8080 by default. Override it with the SERVER_PORT environment variable.

## Verify

Run the test suite:

    mvn test

Check application health after startup:

    GET http://localhost:8080/actuator/health

## Development scope

The initial R7.1 foundation deliberately does not configure PostgreSQL, create notification tables, or declare RabbitMQ consumers. Those responsibilities are introduced in R7.2–R7.5.

When AI assessment events are consumed, their exchange, routing keys, envelope, payload and versioning must follow the canonical J2.5–J2.7 contract documented in the fixforward-infrastructure repository. The Notification Service will own its consumer queue, binding and failure-handling configuration as specified by the relevant integration decisions; it must not access another service's database.

## Configuration

Runtime-specific values should be supplied through environment variables. Do not commit credentials, tokens or local .env files.
