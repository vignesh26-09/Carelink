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
  Services --> EmailQueue
  EmailQueue --> SMTP
```

The backend remains organized by technical layer in Phase 1. Single-implementation services are concrete classes named `*Service`. Future phases introduce modules, API versioning, a storage adapter, a reporting query service and server-sent events. The current public directory still exposes account properties and clinical records are not fully hospital-isolated. See [SECURITY.md](SECURITY.md).

The frontend currently navigates using state in App.jsx, polls server-side data and stores its JWT in session storage. The TypeScript migration and router change belong to Phase 8. The existing route behavior and sign-in links are preserved through the repository move.

The [README](../README.md) contains the measured local read workload and its limitations.
