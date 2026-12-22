# Changelog

## Phase 10 - Screens and care workflows

- Added patient onboarding, versioned directory search and detail pages, family management, health records, documents and privacy requests.
- Added a held-slot booking review, appointment details, rescheduling, check-in, patient attachments, structured consultation notes, invoice and prescription views.
- Added doctor membership and availability screens, hospital and platform administration, scoped staff walk-ins, reporting and audit search.
- Added a Docker-based Playwright journey and extended PostgreSQL integration coverage for appointment attachments and consent.

## Phase 9 - Design system and visual language

- Consolidated the interface around semantic teal, amber and neutral tokens, self-hosted DM Sans and Fraunces variable fonts, and persistent light/dark/system themes.
- Added accessible shared controls, notification drawer, profile menu, responsive role navigation, slot calendar, form feedback and certificate upload states.
- Added the development design catalogue, automated contrast checks and Playwright accessibility tests in both themes at desktop and mobile widths.

## Phase 8 - Frontend foundation

- Migrated React source to strict TypeScript and feature directories, with lazy screen imports and browser routes.
- Added a shared API client, generated OpenAPI types, role navigation policies, in-memory access tokens and TanStack Query invalidation.
- Moved hospital images and metadata to the database-backed directory and integrated versioned booking actions and server PDFs.

## Phase 7 - Observability, performance and deployment

- Added storage-aware readiness, restricted Prometheus metrics, request correlation and sanitized structured logging.
- Added Caffeine directory caches, PostgreSQL commit-driven invalidation, fetch graphs and batched dependent queries.
- Added digest-pinned layered Docker image, persistent Compose development and E2E stacks, and checked PostgreSQL backup/restore scripts.

## Phase 6 - Notifications, billing, private files and realtime

- Replaced the legacy email queue worker with a PostgreSQL outbox, in-app inbox, retry/dead-letter state and appointment reminders.
- Added per-hospital/year invoice numbering, configurable line tax, simulated gateway and hospital-scoped full refunds.
- Added server-generated invoice, receipt and prescription PDFs, private local/S3/database storage, image thumbnails and orphan cleanup.
- Added authenticated SSE invalidation, browser notification centre, scoped audit filters/export and retention.

## Phase 5 - Authentication and security

- Added rotating refresh-token families, logout/revoke endpoints, session-aware JWTs and browser memory access tokens.
- Added persistent authentication rate limits, BCrypt cost 12 upgrades, mandatory role-based TOTP and recovery codes.
- Added encrypted fields, a Flyway data backfill, security headers, request audit and a scoped consultation access evaluator.

## Phase 4 - Domain modules and API foundation

- Follow-up: platform and department administration, independent doctor memberships, holds, medical records, document access and privacy request tickets.

- Moved Java code to feature packages and introduced DTO contracts.
- Added UUID directory, appointment, family and availability endpoints, scoped clinical queries and transactional idempotency.
- Added database-backed booking and scheduling maintenance, normalized clinical and billing writes, scoped doctor decisions, front-desk staff, walk-in bookings and check-in.

## Phase 3 - Database migrations

- Flyway creates and validates PostgreSQL schemas in every profile.
- Added a verified legacy baseline, UUID public identifiers, normalized domain tables and scoped indexes.
- Added an explicit adoption path for existing unversioned databases and synthetic upgrade tests.

## Phase 2 - Configuration

- Introduced validated YAML and explicit profiles, dedicated key configuration and PostgreSQL integration tests.

## Phase 1 — Repository restructure and hygiene

- Moved the Maven backend, React app, deployment files and documentation to root-level directories.
- Removed empty placeholder classes, outdated reference files and unused source components.
- Consolidated single-implementation services and isolated test configuration from the production artifact.
- Introduced initial frontend lint, type checking and unit-test commands and pinned direct dependencies.

The previous baseline is Git commit `69d6430`, which includes the demo features and the short read-performance benchmark.
