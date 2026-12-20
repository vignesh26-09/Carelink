# ADR 0001 — Repository layout and phase boundaries

## Context

The original working demo nested its Maven module, React frontend, scripts and notes under carelink/. The rebuild needs predictable module paths and independent frontend and backend quality checks.

## Decision

Move tracked files with Git to backend/, frontend/, deploy/ and docs/. Keep one root README and preserve previous handoff notes under docs/archive/. Keep the database volume and existing local encrypted credentials. Use concrete service classes where a single implementation exists.

Phase 1 introduces a focused TypeScript check for the prescription formatting logic. The larger JSX migration and stricter accessibility tests belong to Phases 8 and 11. H2 and the legacy schema initialization remain until the PostgreSQL migration and test phases.

The request specifies a license file without specifying an open-source license grant. Retain copyright holders' rights until they choose an explicit grant.

## Consequences

Build and deployment commands use repository-relative paths. Existing containers and the database volume can be retained. Further phases need to change configuration, schema, access control and client routing before the production definition of done is satisfied.
