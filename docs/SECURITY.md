# Security

Current authentication uses BCrypt password hashes, HMAC-protected single-use email code digests, and 15-minute signed JWTs. Password revisions and account state enforce session invalidation. Google authentication verifies identity through the configured OAuth client. Certificate access is scoped to the owner and eligible application reviewers.

The current system is a demonstration. Public doctor DTOs exclude account properties. Appointment reads enforce ownership or hospital scope, and administrative responses omit consultation notes. Front-desk staff have hospital-bound access to scheduling and check-in without clinical record endpoints. The remaining legacy role cutover, full tenant authorization matrix, refresh rotation, throttling, MFA, column encryption and security headers still require implementation in Phase 5.

## Runtime secrets

Provide database, mail and Google credentials privately at runtime. The JWT signing key belongs in runtime configuration. Windows launcher credential files use local user encryption and are excluded from Git and Docker build contexts. The fixed test key resides only under backend/src/test/resources.

Run healthcare data tests with synthetic records. Use opaque request identifiers in operational logs. Restrict database access to authorized operators.

## Incident triage

If credentials are exposed, revoke and rotate the affected credential and investigate the affected account and service. A suspected unauthorized clinical-data access requires restricting access and preserving evidence for investigation. Formal incident response, audit search, retention and encryption-key rotation procedures are pending the security and observability phases.
