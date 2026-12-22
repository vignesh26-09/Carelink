# CareLink database model

PostgreSQL 16 or newer is the only database engine. Flyway owns DDL; Hibernate validates the mapped schema in local, production and test profiles. SQL migrations live under backend/src/main/resources/db/migration.

| Version | Purpose |
| --- | --- |
| V1 | Complete legacy schema extracted from the existing PostgreSQL installation, including six former manual SQL updates |
| V2 | Domain tables, UUID public identifiers, case-insensitive email uniqueness, membership and appointment constraints |
| V3 | Idempotent legacy reconciliation and local directory seed |
| V4 | Foreign-key, search and reporting indexes |
| V5 | Legacy invoice optimistic locking and checked status |
| V6 | Synchronize memberships, slots and appointment hospital scope on legacy writes |
| V7 | Transactional idempotency responses |
| V8 | Request expiry timestamps and distributed scheduler locks |
| V9 | Hospital-bound staff accounts |
| V10 | Checkout holds, patient history, uploaded document content and privacy requests |
| V11 | Independent hospital memberships, scoped legacy slots and cancellation policy classification |
| V12 | Refresh-token families, MFA credentials/challenges/recovery codes |
| V13 | Widen sensitive columns (registration number) for AES-GCM ciphertext |
| V14 | Key-aware Java migration encrypting existing sensitive fields |
| V15 | Persistent PostgreSQL authentication rate limits and lockouts |
| V16 | Persistent `outbox_events`, in-app `notifications` and appointment reminders |
| V17 | Per-hospital/year `invoice_sequences`, `refunds` and signed webhook event metadata |
| V18 | Private thumbnail references for uploaded documents |
| V19 | `stored_objects` adapter backing for ephemeral deployments |
| V20 | Statement triggers for PostgreSQL `LISTEN/NOTIFY` directory cache invalidation |
| V21 | Fill missing illustrative hospital image URLs for existing sample hospital rows |
| V22 | Appointment document links with appointment, document and hospital foreign keys |

## Relationships

```mermaid
erDiagram
    ACCOUNTS ||--o| PATIENT_PROFILES : has
    ACCOUNTS ||--o| DOCTOR_PROFILES : has
    ACCOUNTS ||--o| STAFF_PROFILES : has
    ACCOUNTS ||--o{ REFRESH_TOKENS : authenticates
    ACCOUNTS ||--o{ CONSENTS : accepts
    ACCOUNTS ||--o{ DOCUMENTS : owns
    ACCOUNTS ||--o{ NOTIFICATIONS : receives
    ACCOUNTS o|--o{ AUDIT_LOG : acts
    HOSPITALS o|--o{ STAFF_PROFILES : employs
    HOSPITALS ||--o{ DEPARTMENTS : contains
    SPECIALTIES o|--o{ DEPARTMENTS : classifies
    DOCTOR_PROFILES ||--o{ DOCTOR_HOSPITAL_MEMBERSHIPS : practices
    HOSPITALS ||--o{ DOCTOR_HOSPITAL_MEMBERSHIPS : approves
    DEPARTMENTS o|--o{ DOCTOR_HOSPITAL_MEMBERSHIPS : assigns
    DOCTOR_HOSPITAL_MEMBERSHIPS ||--o{ AVAILABILITY_RULES : defines
    DOCTOR_HOSPITAL_MEMBERSHIPS ||--o{ AVAILABILITY_EXCEPTIONS : overrides
    DOCTOR_HOSPITAL_MEMBERSHIPS ||--o{ SLOTS : offers
    PATIENT_PROFILES ||--o{ DEPENDENTS : manages
    PATIENT_PROFILES ||--o{ EMERGENCY_CONTACTS : has
    PATIENT_PROFILES ||--o{ APPOINTMENTS : books
    DEPENDENTS o|--o{ APPOINTMENTS : attends
    DOCTOR_HOSPITAL_MEMBERSHIPS o|--o{ APPOINTMENTS : handles
    SLOTS o|--o{ APPOINTMENTS : reserves
    APPOINTMENTS ||--o| CONSULTATIONS : records
    CONSULTATIONS o|--o| PRESCRIPTIONS : issues
    PRESCRIPTIONS ||--o{ PRESCRIPTION_ITEMS : contains
    APPOINTMENTS ||--o| INVOICES : bills
    INVOICES ||--o{ INVOICE_LINES : contains
    INVOICES ||--o{ PAYMENTS : receives
    HOSPITALS o|--o{ AUDIT_LOG : restricts
    ACCOUNTS o|--o{ OUTBOX_EVENTS : receives
```

## Legacy cutover

The Phase 3 schema is additive so the current REST API remains usable. The account role in the legacy API remains CLINIC_ADMIN. The generated access_role stores PLATFORM_ADMIN for a master administrator or an unassigned administrator and HOSPITAL_ADMIN for an assigned clinic administrator. Unassigned administrators are flagged in migration_review for review. Doctors without hospitals stay unassigned and receive a review entry. The migration preserves account credentials, verification flags, approval timestamps and legacy appointment IDs. The historic exact email verification time cannot be reconstructed, so email_verified_at remains null for those legacy accounts.

The new STAFF role requires a hospital assignment at database level. The legacy hospital key is a string, with a distinct UUID public_id and a slug derived from its existing ID. Legacy doctor slots, invoices, pending emails and certificate content remain in their current tables. Phase 4 synchronizes new legacy scheduling, appointment scope, consultation, prescription and invoice writes into their canonical tables. The API still reads compatible legacy records for some journeys. Before fully retiring legacy writers, reconcile reviewed assignments and then enforce mandatory tenant scope. The original normalization procedure must only be invoked as part of a controlled cutover. The new outbox is inactive until Phase 6; the old worker remains the only sender. A legacy demo payment maps to a simulated gateway payment and never represents a real transfer.

Existing timezone-less timestamps are imported as UTC because the combined deployment and Phase 2 JVM use UTC. Native installations that previously stored local wall time need operator review. Unknown consultation timestamps, health fields and consents remain null or absent. Flyway V13 and V14 widen and encrypt existing doctor registration numbers, allergies, chronic conditions and consultation notes with the configured data key. Other clinical text requires further encryption coverage. Certificate metadata points to the retained bytea content until Phase 6 migrates storage.

## Integrity and indexes

A case-insensitive citext unique constraint prevents duplicate emails. Public UUIDs use gen_random_uuid(). Composite foreign keys constrain membership/department, slot and appointment hospital scope, plus dependent ownership. A partial unique index on active appointments prevents double reservation of both legacy and target slots. Completed and cancelled visits remain as history. A missing historical fee snapshot uses the old invoice fee when available. Ambiguous historic assignments remain visible only in the legacy model until reviewed.

### Query plans

Use EXPLAIN (ANALYZE, BUFFERS) on representative synthetic data in a nonproduction database. Small fixtures may legitimately use sequential scans. These three common queries have corresponding indexes:

- Patient appointment listing: EXPLAIN SELECT id,status FROM appointments WHERE patient_id=1 AND status='PENDING'; uses appointments_patient_status_idx when sufficiently selective.
- Booking calendar: EXPLAIN SELECT id,starts_at FROM slots WHERE membership_id=1 AND status='OPEN' AND starts_at>=now() ORDER BY starts_at; uses slots_open_idx, which omits non-open slots.
- Scheduled delivery: EXPLAIN SELECT id FROM outbox_events WHERE status='PENDING' AND next_attempt_at<=now() ORDER BY next_attempt_at LIMIT 10; uses outbox_due_idx to filter and order due work.

On the restored local database, EXPLAIN (COSTS OFF) showed a sequential scan for the tiny appointments table, an index scan with slots_open_idx for the calendar, and an index scan with outbox_due_idx for delivery. Measure actual latency and buffer use on realistic volume before making performance claims. Phase 7 adds repeatable load and query-count benchmarks.

## Authentication migrations (V12–V15)

Refresh families retain only token hashes and password revisions. `mfa_credentials` stores an encrypted authenticator secret and the last accepted time step. Expiring `mfa_challenges` hold hashed proofs and temporary encrypted setup keys; `mfa_recovery_codes` stores single-use code hashes. `auth_rate_limits` indexes expiry and stores bounded lockout penalties. The registration-number column was widened to fit authenticated ciphertext. Existing data is encrypted by the key-aware Flyway Java migration and cannot be read without the configured key.

## Phase 6 migrations (V16–V19)

V16 imports outstanding legacy email rows into `outbox_events`, adds delivery metadata, deduplicated appointment reminders and recipient/hospital-scoped realtime invalidations. `notifications` contains in-app notices with read timestamps. V17 adds `invoice_sequences` (hospital and year), `refunds` (unique payment and idempotency key) and signed webhook event metadata. V18 adds private thumbnail references. V19 adds `stored_objects` for deployments without a persistent filesystem. Existing certificate and patient document data remains readable from legacy PostgreSQL rows. New file content uses a random storage key and its metadata/checksum in `documents`. The old `reconcile_legacy_domain` procedure is a historical migration tool; it must not be rerun against new storage metadata.

## V20 directory invalidation

Statement triggers on hospital, department, doctor profile, membership, slot, hold and relevant account flag changes issue a PostgreSQL notification on commit. No clinical content is transmitted and no global sequence row is locked. An instance listens for the channel and clears its public directory caches; TTL is the fallback after lost connectivity.
