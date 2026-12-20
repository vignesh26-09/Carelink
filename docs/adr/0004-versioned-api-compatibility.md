# ADR 0004 - Versioned API and existing frontend compatibility

## Context

The current React frontend depends on numeric identifiers and array responses. Existing database rows use legacy role and status fields alongside normalized tables introduced in Phase 3.

## Decision

Move backend Java files into feature packages using git moves. Introduce DTO response records with MapStruct and remove public account objects. Keep existing route shapes for the React client and expose UUID, paginated versioned routes as they become available. The public directory includes a next-available date; authenticated patients can retrieve exact times. Platform owners receive aggregate reporting. Assigned hospital administrators have hospital-scoped reads and unassigned legacy clinic administrators can access only the unassigned queue.

Use database-generated UUIDs, row locks for the patient and slot, partial unique indexes and transactional idempotency for versioned booking, cancellation and simulated payment. Persist canonical membership, slot, consultation and billing records while compatible REST flows are still using the old tables.

## Consequences

The versioned contract and feature structure coexist with legacy routes until frontend migration. STAFF has a hospital-scoped backend and no clinical record access; its dedicated frontend arrives in Phase 10. Owning-feature application services expose cross-feature operations and ArchUnit tests reject direct foreign repository access. Remaining versioned workflows and the final legacy cutover require further work. New hospital or doctor records use canonical scope while historic unassigned records require operator review. The existing sign-in and dashboard workflows remain available.

## Follow-up implementation

The Phase 4 continuation adds UUID platform hospital and administrator management, hospital departments, hospital reporting and CSV, scoped audit searches, patient medical history and timeline, documents, and persisted data export/deletion requests. Checkout holds lock the existing slot inside a transaction and expire after the configured five minutes. Legacy booking calls honor the same reservation, and the canonical slot state records the hold.

Doctor membership approval is now independent for each hospital; the account approval flag is the aggregate workspace gate. Hospital slots carry their membership, and the slot's fee and hospital are captured at booking. Rules generate slots for each approved membership while retaining doctor-wide overlap checks. An unassigned legacy slot remains a compatibility exception. Existing numeric routes remain supported.

Cancellation records actor, time, reason and policy classification. Current billing creates invoices only after completion, so pre-visit cancellation, including late cancellation, has a zero fee. Doctor cancellation sends a rebooking invitation. Refund automation belongs to the payment adapter phase.

Patient uploads currently use transactional PostgreSQL bytea content paired with the shared document metadata. This permits authorized access and checksum validation without losing files on transaction rollback. Phase 6 will migrate that content into the local/S3 storage abstraction and add streaming, thumbnails and cleanup. Data requests are durable tickets; processing, verified export delivery and deletion policy remain operational work rather than automatic deletion.

Security hardening, full canonical account-role cutover, audit event persistence, SSE, payment/refund adapters and server PDFs remain in their scheduled later phases. Frontend adoption of the UUID routes and dedicated staff screens remain in Phases 8?10.
