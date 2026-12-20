# Current data model

This diagram represents the existing entities and selected associations before the Flyway and domain-model changes in Phase 3.

```mermaid
erDiagram
  ACCOUNTS ||--o| PATIENT_PROFILES : has
  ACCOUNTS ||--o| DOCTOR_PROFILES : has
  ACCOUNTS ||--o{ ACCOUNT_EMAIL_CODES : requests
  ACCOUNTS ||--o| DOCTOR_CERTIFICATES : uploads
  HOSPITALS o|--o{ ACCOUNTS : assigned
  DOCTOR_PROFILES ||--o{ AVAILABILITY_SLOTS : publishes
  PATIENT_PROFILES ||--o{ APPOINTMENTS : books
  DOCTOR_PROFILES ||--o{ APPOINTMENTS : handles
  AVAILABILITY_SLOTS ||--o{ APPOINTMENTS : historically_assigned
  APPOINTMENTS ||--o| CARE_INVOICES : billed
  APPOINTMENTS ||--o{ PRESCRIPTIONS : legacy
```

The separate pending email table records recipient, event, attempts and delivery timing. Invoices store medicine items in JSON. Existing prescription rows are retained for migration, even though no repository currently uses the legacy prescription entity.

The current schema uses bigint internal identifiers and legacy account role and approval flags. Migration into hospital memberships and UUID public identifiers belongs to Phase 3. Avoid deleting existing tables or using a fresh schema as a substitute for migration verification.
