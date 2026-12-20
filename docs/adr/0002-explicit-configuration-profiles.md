# ADR 0002 ? Explicit configuration profiles

## Context

CareLink previously selected development implicitly and stored configuration in several properties files. The legacy database has no Flyway migration history.

## Decision

Use validated, typed configuration records with explicit local, prod and test profiles. Validate separate cryptographic keys and use PostgreSQL containers for integration tests. Keep optional demo seeding local and disabled until explicitly enabled. Existing Gmail and Resend configuration aliases remain supported. Production uses schema validation and secure session cookies. Local schema update and test schema creation are temporary until Phase 3 introduces a verified migration baseline. Flyway dependencies and settings are present but migration execution awaits that baseline. Newly provisioned production databases must wait for Phase 3.

The configured access token lifetime is 15 minutes. Refresh rotation and MFA enforcement arrive in Phase 5, while the additional booking, storage and notification policy fields are prepared for their implementing phases.

## Consequences

Operators must select a profile and provide independent signing and encryption keys. The local launcher generates and retains the encryption key in its existing Windows-encrypted store. Test execution requires a running Docker engine. The local Mailpit option keeps development mail on the workstation. Tests run with a UTC JVM timezone to avoid platform-specific timezone aliases rejected by PostgreSQL. Production deployment requires a database with the existing schema until Phase 3.
