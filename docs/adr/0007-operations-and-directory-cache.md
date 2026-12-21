# ADR 0007 - Operational observability and public directory caching

## Context

CareLink has a combined application image and an established PostgreSQL 18 local volume. The versioned and legacy directory endpoints are frequently read, while appointment pages need related doctor, patient, invoice and dependent data. The existing health endpoint did not explicitly include private storage readiness and Prometheus was denied to all requests.

## Decision

Use Actuator liveness and readiness with DB and storage checks, an independent optional bearer token for Prometheus, and server-generated request IDs shared by sanitized logs, errors and audit. Count committed booking/payment operations and rejected requests through Micrometer. The outbox gauge is sampled periodically instead of executing a query per scrape.

Cache only public directory DTOs with bounded Caffeine caches. PostgreSQL statement triggers publish commit-delivered notifications across instances. A single listener connection per instance clears caches and the 60-second TTL handles lost signals. Cache inside-transaction reads is bypassed. Bookings still rely on live row locks. Add fetch graphs to appointment and legacy doctor lists and batch dependent name loads.

Build a digest-pinned multi-stage image using the Spring Boot layer extraction tool. Fresh Compose development and E2E projects run PostgreSQL 16 and Mailpit, with generated private local keys. Keep the original PostgreSQL 18 volume and launcher separate to avoid a major-version downgrade. The free Render application continues to use persistent PostgreSQL file storage. Backup archives are checked and restored into scratch databases through the original PostgreSQL container.

## Consequences

Public cache display data can be stale for up to the TTL after an event listener outage. One connection is reserved for LISTEN, which constrains the request pool by one. The metrics credential is separate from user identities. A production rollout still requires durable backups of storage objects and keys, operational alert thresholds and measured load tests. The isolated Compose stack is a development/test environment.
