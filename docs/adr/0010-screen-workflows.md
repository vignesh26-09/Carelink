# 0010 - Screen workflows and API compatibility

## Context

CareLink has a versioned API, existing role dashboards and a shared design system. Several workflows needed additional screens and a small number of scoped API reads for document attachment, staff booking and consent status.

## Decision

Use the versioned API for the new patient, doctor and administration screens. Keep compatible single-slot availability and existing profile actions available during the migration. Use the server's slot hold for booking review and attach owned documents in the booking transaction. Documents remain private and appointment downloads require the booking patient or attending doctor. Staff patient lookup uses an exact verified email and returns only the public patient identifier and name. Staff availability is scoped to their assigned hospital.

Collect registration data in a multi-step form and retain additional onboarding information in memory until the verified matching account signs in. A patient accepts versioned terms and privacy information at registration, and the acceptance is recorded after sign-in. Doctor credentials are uploaded after email verification through the approval workspace. The same workflow allows an applicant or approved doctor to manage professional details and memberships. The pilot terms and privacy text require operator review before production.

## Consequences

The new screens can be validated with the local PostgreSQL and Mailpit Compose stack using the Playwright journey. Synthetic test accounts use the reserved `.invalid` domain to exercise email delivery in the isolated mailbox. A newly seeded platform owner uses email code and TOTP. Scheduled no-show processing remains available, follow-up dates are recorded, and fuller clinical reporting, external video visits, ICD-10 lookup and automated follow-up notifications require additional integration. Hospital image URLs currently come from stored metadata and image administration remains a follow-up. Complete translation and exhaustive accessibility checks continue in Phase 11.

## Verification

- Maven verify passed all 72 backend tests, including PostgreSQL migrations and authorization checks.
- Frontend lint, strict type checking, 19 Vitest tests, production build and 38 contrast checks passed.
- Eight browser design and mobile workspace tests passed.
- The J1-J8 Playwright journey passed against a freshly migrated PostgreSQL and Mailpit Compose stack, including TOTP enrollment, prescription medicine entry, receipt download, appointment rescheduling, cancellation and data export requests. This journey exercises the primary workflow for each role. Full route-by-route accessibility, all alternative authentication paths and integration coverage remain planned for the later verification phases.
