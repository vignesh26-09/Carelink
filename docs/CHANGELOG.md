# Changelog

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
