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

The backend is organized into feature packages under com.learning.carelink. Each feature owns its API, application services and domain where applicable. The common package contains configuration, security, error contracts and shared response mapping. Notification mail transport is in infra. Controllers call application services and return explicit DTOs; ArchUnit checks controller contracts and prevents direct repository dependencies.

The legacy REST routes remain available to the existing React frontend. The versioned API starts with public directory, authentication and appointment workflows. Public directory responses contain no account objects. Hospital-admin appointment and patient reads are scoped to the hospital recorded on the visit, and platform administrators can access aggregate reports without clinical notes. Cross-feature application services call owning-feature application services; ArchUnit prohibits direct cross-feature repository dependencies in application, infrastructure and common security code. Legacy seed configuration remains a bootstrap orchestration exception. Canonical API coverage remains work in progress.

The frontend currently navigates using state in App.jsx, polls server-side data and stores its JWT in session storage. The TypeScript migration and router change belong to Phase 8. The existing route behavior and sign-in links are preserved through the repository move.

The [README](../README.md) contains the measured local read workload and its limitations.
