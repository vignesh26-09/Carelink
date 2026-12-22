# Security

## Authentication and sessions

- Passwords use BCrypt cost 12. Older BCrypt hashes are upgraded on successful password authentication. The existing 12-character minimum is retained. Registration, password reset and authenticated password change reject a small common-password deny list.
- Access JWTs expire after 15 minutes by default, include issuer, audience, signing key ID, password revision and session family ID, and are held in browser memory. The signing key is configured at runtime. The server validates the current account, verification state, password revision and active refresh family on protected requests.
- Opaque refresh tokens contain 256 random bits. Only their SHA-256 digests are stored. Rotation locks the account before changing the family. Reuse revokes the family, including its associated access tokens. The browser receives the refresh token only in an HttpOnly, SameSite=Strict cookie under `/api/v1/auth`. Production sets Secure; local HTTP development permits an insecure transport cookie. Use HTTPS outside local development.
- Cookie-authenticated refresh and logout require `X-CareLink-CSRF: 1`. Browser cross-origin requests must pass the explicit CORS allow-list, and the server validates a supplied Origin against that list or the configured application origin. The browser serializes refresh calls within a tab and across tabs when Web Locks is available.
- Password, email code, magic link and validated Google OIDC identity all pass through the same session issuer. Google authorization uses PKCE. Mandatory MFA applies by default to doctors, hospital administrators and platform administrators, including legacy clinic-admin accounts. Staff and patients may enroll with their current password. First sign-in for a mandatory role requires authenticator setup and verification before a session is issued.
- TOTP uses a 30-second step and one adjacent step of clock tolerance. The last accepted step is stored to prevent replay. Setup secrets are encrypted, challenges expire after five minutes, and five failed attempts invalidate a challenge. Eight random single-use recovery codes are returned on enrollment and stored as digests. Recovery codes must be kept privately. There is currently no self-service MFA reset if all recovery codes are lost; authorized account recovery needs an independently verified operational procedure.
- Login, registration, OTP requests, OTP verification and reset are throttled by account and IP with atomic PostgreSQL counters. Login excess attempts increase the lockout interval up to an hour. Unknown accounts receive the same bad-credentials response as incorrect passwords. A correct password for an unverified account still returns the existing verification-required response. The rate-limit keys are HMAC digests.

## Scoped access and auditing

Hospital context is derived from the current account, never from a client-supplied tenant header. Existing service-level checks constrain appointments, patient documents, doctor memberships and approval decisions. A method-security access evaluator checks ownership before clinical consultation reads. Platform administrators do not have routine access to clinical records. The API writes request-attempt and outcome audit rows around authenticated API handlers, including actor, effective role, resource type, UUID when available, hospital, IP and request ID. No request bodies, clinical field values, credentials or email codes are recorded. Audit records can be searched by action, entity, actor and date, and exported by the assigned hospital administrator. Retention deletes expired rows in bounded batches. Background PHI access and domain-specific audit events still require fuller coverage.

Certificate and patient document uploads use size limits, content signatures and scoped downloads. Public doctor DTOs exclude account properties. Security headers include CSP, frame restrictions, HSTS on HTTPS, content-type protection, referrer and permissions policy. Fonts are now self-hosted via `@fontsource-variable`; tighten CSP to remove unused Google Fonts origins during final hardening.

## Sensitive data and keys

| Classification | Examples | Protection |
| --- | --- | --- |
| Secret | Password, OTP, refresh and recovery token | Password hashes or one-way keyed/digest storage; never log or commit |
| Restricted | Doctor registration number, allergies, conditions, consultation notes, MFA secret | AES-256-GCM with random nonce and field-purpose associated data |
| Restricted clinical | Appointment reasons, diagnoses, prescriptions, documents | Scoped APIs and storage access; field-encryption expansion still required |
| Internal | Audit metadata, hospital assignments, financial records | Role-based access, restricted database access |
| Public | Hospital directory, approved doctor public summary | Minimal public DTOs |

Flyway V13 expands registration number storage and V14 encrypts existing sensitive values using the runtime data key. JPA conversion and JDBC read/write paths share the same cipher. The ciphertext format is `v1:nonce:ciphertext`; the GCM authentication tag is included in the ciphertext. Keep the data key separate from the JWT key. Back up the encryption key securely along with the recoverable database backup. No plaintext fallback is accepted by the application.

For key rotation, stop application writers, take an encrypted backup and verify restoration in an isolated database, migrate the encrypted columns and MFA secrets from the old key to a new key in a controlled transaction, then update runtime configuration before restarting. The current format uses a single key version and does not yet include an automated online rotation utility; do not replace the key without re-encrypting existing records. For signing-key rotation, replace the JWT key and revoke existing refresh families as part of the maintenance window.

## Threat model (STRIDE)

| Threat | Controls | Remaining work |
| --- | --- | --- |
| Spoofing | OIDC validation, credential hashing, TOTP, throttling, short access tokens | Independent identity verification and recovery workflow |
| Tampering | Signed tokens, GCM authentication, database locks and state transitions | Payment webhook and external storage verification |
| Repudiation | Actor-scoped request audit, approval records, request IDs | Domain audit records and tamper-evident retention/export |
| Information disclosure | DTO minimization, tenant and patient checks, encrypted selected fields | Complete PHI encryption coverage and generated authorization matrix |
| Denial of service | Persistent throttling, pagination, upload size and signature checks | Distributed ingress limits and load testing |
| Elevation of privilege | Scoped tenant and clinical checks, MFA for privileged roles | Full legacy role cutover and exhaustive per-endpoint matrix |

## Deployment and incident checklist

- Configure runtime secrets privately and restrict database, backup and key access. Production ingress must strip untrusted forwarded headers and terminate HTTPS correctly. Never enable verbose SQL bind logging.
- Verify JWT issuance, cookie flags, logout and reuse detection, required role MFA, forbidden cross-tenant access and private downloads before deployment. Use synthetic data in tests.
- For a compromised session, revoke the family or sign out all devices. For suspected password compromise, reset the password and invalidate sessions. For leaked signing credentials, rotate the signing key and revoke refresh families. For leaked encryption credentials, restrict the database, preserve evidence and re-encrypt with a new key after the impact review.
- Investigate suspected unauthorized PHI access using request and audit identifiers. Restrict affected access, preserve evidence, and coordinate notification decisions with the responsible organization. Do not place PHI or authentication secrets in incident tickets.

CareLink remains under development. Independent security review, operational recovery exercises, exhaustive role and tenant testing, audit retention and additional PHI encryption are required before production use with real patient records.

## Phase 6 processing and file protection

Notification outbox payloads contain generic event names and recipient references rather than clinical content. Authentication codes and magic-link proofs are sent directly and are never persisted in an outbox as plaintext. The worker locks due rows with SKIP LOCKED and bounds retries; external email delivery is at least once if the provider accepts a message before a database failure. SSE invalidations are restricted to the current account or assigned hospital and include no PHI.

Private files use server-generated keys, signature and size checks, bounded image decoding, checksums and an authorized download endpoint. Local files require a persistent private directory; use encrypted disks in deployment. S3 requires a private bucket and HTTPS in prod. The database adapter preserves persistence on ephemeral deployments. Uploads made under a different storage type require controlled object migration before switching adapters. Delete operations remove authorization metadata immediately; an orphan cleanup job removes unreferenced objects older than one day.

Razorpay webhook signatures are validated against the original request bytes and duplicate event IDs are stored only once. The foundation does not create external payment orders or move real money. Simulated payment and refund operations are forbidden under the production profile. See [Razorpay webhook guidance](https://razorpay.com/docs/webhooks).
