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

## State machines

### Appointment lifecycle

```mermaid
stateDiagram-v2
  [*] --> REQUESTED
  [*] --> PENDING
  REQUESTED --> CONFIRMED
  PENDING --> CONFIRMED
  REQUESTED --> CANCELLED
  PENDING --> CANCELLED
  REQUESTED --> EXPIRED
  PENDING --> EXPIRED
  REQUESTED --> RESCHEDULED
  PENDING --> RESCHEDULED
  CONFIRMED --> CHECKED_IN
  CONFIRMED --> IN_PROGRESS
  CONFIRMED --> CANCELLED
  CONFIRMED --> NO_SHOW
  CONFIRMED --> RESCHEDULED
  CHECKED_IN --> IN_PROGRESS
  CHECKED_IN --> CANCELLED
  CHECKED_IN --> NO_SHOW
  IN_PROGRESS --> COMPLETED
  IN_PROGRESS --> CANCELLED
  COMPLETED --> [*]
  CANCELLED --> [*]
  NO_SHOW --> [*]
  EXPIRED --> [*]
  RESCHEDULED --> [*]
```

### Invoice lifecycle

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> ISSUED
  ISSUED --> ACCEPTED
  ACCEPTED --> DEMO_PAID
  ACCEPTED --> PAID
  ISSUED --> VOID
  ACCEPTED --> VOID
  DEMO_PAID --> REFUNDED
  PAID --> REFUNDED
  VOID --> [*]
  REFUNDED --> [*]
```

## Key sequences

### Sign-in, MFA and refresh-token rotation

```mermaid
sequenceDiagram
  participant B as Browser (React)
  participant A as Auth API
  participant DB as PostgreSQL
  B->>A: POST /api/auth/login (email, password)
  A->>DB: Check rate limit & BCrypt hash
  alt MFA required
    A-->>B: mfaChallenge
    B->>A: POST /api/v1/auth/mfa/verify (TOTP / recovery)
  end
  A->>DB: Store hashed refresh family
  A-->>B: 15m Access JWT (memory) + HttpOnly SameSite=Strict refresh cookie
  B->>A: Protected API call (Bearer JWT)
  alt Access JWT expired (401)
    B->>A: POST /api/v1/auth/refresh (cookie + X-CareLink-CSRF: 1)
    A->>DB: Lock account, detect reuse, rotate refresh hash
    A-->>B: New 15m Access JWT + rotated cookie
  end
```

### Booking and concurrency control

```mermaid
sequenceDiagram
  participant P as Patient Browser
  participant API as Appointment API
  participant DB as PostgreSQL
  participant O as Outbox Worker
  P->>API: POST /api/v1/appointments (slotId, Idempotency-Key)
  API->>DB: Begin TX, check idempotency key
  API->>DB: Lock patient row & enforce max-pending limit
  API->>DB: SELECT slot FOR UPDATE & verify OPEN + future
  API->>DB: Insert appointment (partial unique active slot index)
  API->>DB: Insert outbox_events row & store idempotency response
  API-->>P: 201 Created (or 409 Conflict if slot already reserved)
  O->>DB: Poll due outbox rows (SKIP LOCKED)
  O-->>P: Send email & push SSE invalidation
```
