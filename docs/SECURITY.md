# Security

Current authentication uses BCrypt password hashes, HMAC-protected single-use email code digests, and 24-hour signed JWTs. Password revisions and account state enforce session invalidation. Google authentication verifies identity through the configured OAuth client. Certificate access is scoped to the owner and eligible application reviewers.

The current system is a demonstration. Public doctor responses still include account properties, and some clinic endpoints have shared clinical-data scope. Phase 4 will replace entity responses with scoped DTOs. Phase 5 adds short-lived tokens, refresh rotation, throttling, MFA, data encryption, comprehensive authorization checks and security headers.

## Runtime secrets

Provide database, mail and Google credentials privately at runtime. The JWT signing key belongs in runtime configuration. Windows launcher credential files use local user encryption and are excluded from Git and Docker build contexts. The fixed test key resides only under backend/src/test/resources.

Run healthcare data tests with synthetic records. Use opaque request identifiers in operational logs. Restrict database access to authorized operators.

## Incident triage

If credentials are exposed, revoke and rotate the affected credential and investigate the affected account and service. A suspected unauthorized clinical-data access requires restricting access and preserving evidence for investigation. Formal incident response, audit search, retention and encryption-key rotation procedures are pending the security and observability phases.
