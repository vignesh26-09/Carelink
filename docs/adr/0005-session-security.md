# ADR 0005 - Session and credential security

## Context

CareLink supported password, OTP, magic link and Google login with independent access-token issuance. Existing browser code stored the access JWT in sessionStorage. The deployment uses PostgreSQL and legacy role values while the versioned API and membership model are being introduced.

## Decision

Use a shared session issuer for all sign-in methods, hashed opaque refresh families, account-row locking and runtime issuer/audience validation. Use PostgreSQL atomic counters for distributed throttling instead of introducing a second rate-limit backend, and BCrypt cost 12 with transparent upgrades rather than introducing Argon2 dependencies. Retain the existing 12-character minimum. Use RFC-style time-based authenticator codes with encrypted secrets and single-use recovery codes. Preserve the existing legacy roles with a mapping to effective MFA roles. The development and existing journey tests explicitly configure MFA as optional; a dedicated integration test uses mandatory roles and production rate limits.

Use application-level AES-GCM, a JPA registration-number converter and shared JDBC cryptography for the fields that use direct queries. A key-aware Java Flyway migration encrypts the existing data in bounded batches. Use a servlet interceptor to write sanitized audit attempts before the handler and outcomes after completion, including denied requests that reach method-level authorization. Keep role checks at service boundaries and add a request-scoped context and method evaluator on consultation reads.

## Consequences

Old JWTs must be replaced by sign-in. Staff in mandatory roles must enroll their authenticator. The startup migration requires the configured data key, which must be preserved with backups. Local HTTP allows a development cookie; production requires HTTPS and trusted ingress. PostgreSQL must be available for authentication. The existing UI changes are intentionally limited to session continuity and MFA; full route redesign, richer security settings, automated key rotation, broader common-password screening, full authorization matrix and deeper domain audit arrive with later work.
