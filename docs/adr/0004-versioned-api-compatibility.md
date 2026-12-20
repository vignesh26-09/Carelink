# ADR 0004 - Versioned API and existing frontend compatibility

## Context

The current React frontend depends on numeric identifiers and array responses. Existing database rows use legacy role and status fields alongside normalized tables introduced in Phase 3.

## Decision

Move backend Java files into feature packages using git moves. Introduce DTO response records with MapStruct and remove public account objects. Keep existing route shapes for the React client and expose UUID, paginated versioned routes as they become available. The public directory includes a next-available date; authenticated patients can retrieve exact times. Platform owners receive aggregate reporting. Assigned hospital administrators have hospital-scoped reads and unassigned legacy clinic administrators can access only the unassigned queue.

Use database-generated UUIDs, row locks for the patient and slot, partial unique indexes and transactional idempotency for versioned booking, cancellation and simulated payment. Persist canonical membership, slot, consultation and billing records while compatible REST flows are still using the old tables.

## Consequences

The versioned contract and feature structure coexist with legacy routes until frontend migration. STAFF has a hospital-scoped backend and no clinical record access; its dedicated frontend arrives in Phase 10. Owning-feature application services expose cross-feature operations and ArchUnit tests reject direct foreign repository access. Remaining versioned workflows and the final legacy cutover require further work. New hospital or doctor records use canonical scope while historic unassigned records require operator review. The existing sign-in and dashboard workflows remain available.

## Remaining Phase 4 scope

The legacy API still uses clinic-admin flags and a primary hospital per doctor. UUID-based platform hospital and administrator CRUD, department management, complete multi-hospital doctor workflows, full record and document APIs, exports, and account deletion/export requests remain incomplete. Checkout slot holds are only cleaned up by the maintenance job; a hold creation workflow is still needed. Cancellation and reschedule operations release the slot; financial cancellation and refund policy will be connected to the billing adapter in Phase 6. Server PDF delivery, audit search and SSE likewise require their later implementations. Legacy array routes are server-paginated but the old UI has no general pagination controls.
