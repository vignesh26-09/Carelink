# Architecture

CareLink currently runs as a single Spring Boot application that serves its REST API and the bundled React frontend. PostgreSQL stores persistent state. The local development launcher uses PostgreSQL and a separate Vite server.

```mermaid
flowchart TD
  Browser --> React
  React --> SecurityFilter
  SecurityFilter --> Controllers
  Controllers --> Services
  Services --> Repositories
  Repositories --> PostgreSQL
  Services --> Outbox
  Outbox --> SMTP
  Services --> PrivateStorage
  Services --> PostgreSQL
  PostgreSQL -->|LISTEN / NOTIFY| DirectoryCache
  PostgreSQL --> SSE
  SSE --> Browser
  Services --> Metrics
```

The backend is organized into feature packages under com.learning.carelink. Each feature owns its API, application services and domain where applicable. The common package contains configuration, security, error contracts and shared response mapping. Notification mail transport is in infra. Controllers call application services and return explicit DTOs; ArchUnit checks controller contracts and prevents direct repository dependencies.

The legacy REST routes remain available to the existing React frontend. The versioned API starts with public directory, authentication and appointment workflows. Public directory responses contain no account objects. Hospital-admin appointment and patient reads are scoped to the hospital recorded on the visit, and platform administrators can access aggregate reports without clinical notes. Cross-feature application services call owning-feature application services; ArchUnit prohibits direct cross-feature repository dependencies in application, infrastructure and common security code. Legacy seed configuration remains a bootstrap orchestration exception. Canonical API coverage remains work in progress.

The frontend uses strict TypeScript, React Router browser routes, lazy feature screens, TanStack Query and a same-origin API client. The client keeps its access token in memory, rotates refresh cookies on demand and receives authenticated SSE invalidation with a visibility-aware 30-second fallback. The feature screens consume versioned directories, family and health records, appointment details, invoice and prescription data, doctor memberships, staff operations and hospital reports. Transitional workspace summaries and single-slot scheduling continue to use the compatible legacy endpoints. The generated types track the checked-in OpenAPI contract.

The [README](../README.md) contains the measured local read workload and its limitations.

## Phase 7 performance and operations

Public doctor and hospital DTOs use six bounded Caffeine caches (512 entries each, 60-second TTL). PostgreSQL statement triggers publish directory-change notifications after commit; each application instance listens and evicts the public caches. Cache reads inside transactions bypass cached values. The listener reserves one connection from the configured pool. Appointment page fetches include to-one relations and load dependent names in a single batch query.

The integration suite instruments JDBC statements on the request thread. The query budgets for a cold response with seeded data are at most three for the legacy doctor list, three for the legacy hospital list, three for the versioned doctor list, twelve for the authenticated versioned appointment list and eight for the authenticated dashboard. The latter two include authentication and audit statements. Warm public doctor lists use no database statements. These are verified query budgets, not throughput or latency promises.

Operations expose restricted Prometheus metrics, readiness/liveness and request correlation. Deployment uses a digest-pinned layered Spring Boot image and a fresh three-service Compose stack with PostgreSQL 16, Mailpit and persistent storage. See [RUNBOOK.md](RUNBOOK.md) and [Spring Boot layered container guidance](https://docs.spring.io/spring-boot/3.5/reference/packaging/container-images/dockerfiles.html).
