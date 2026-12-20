# ADR 0003 - Additive Flyway migration and legacy cutover

## Context

The existing application reads and writes legacy account roles, hospital string identifiers, slot flags, consultation fields, invoices and pending email records. Changing those columns destructively would break the current application before Phase 4.

## Decision

V1 reproduces the current schema and subsequent migrations add the canonical model. A generated account access role maps the old role and flags. The migration retains historic IDs, creates UUID public IDs, makes email unique case-insensitively and backfills tenant memberships only for known hospitals. Unassigned doctor and administrator records are flagged for review. Historical clinical and billing data is retained, including unparseable source text. The normalization procedure is rerunnable before Phase 4 cutover, while old application code continues to own the legacy tables. Production uses validated migrations and adopts an unversioned legacy schema only when explicitly enabled and the table and column signature matches V1.

## Consequences

The old and new API data representations coexist during the rebuild. Phase 4 must reconcile legacy writes again before enabling the new API, then enforce mandatory tenant keys and move away from legacy role and status columns. The one-time migration cannot recover exact verification dates or infer consents, hospital affiliations or clinical detail. It preserves available data and leaves unknown values empty. Existing legacy timestamps are interpreted in UTC; review native deployments using other wall-clock conventions. Encryption and storage migration remain in their scheduled phases.
