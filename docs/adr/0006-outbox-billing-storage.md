# ADR 0006 - Durable notifications, billing and storage

## Context

Phase 3 introduced canonical tables while the demo continued to write legacy email and invoice records. Certificates and patient attachments were persisted as byte arrays. Browser queries used three-second polling.

## Decision

Use the canonical outbox for account and appointment notices. Keep legacy code/OTP delivery direct to avoid durable plaintext authentication proofs. Use a generic escaped Thymeleaf notice with event-specific English subject/text. Persist in-app notices separately from email delivery status. The SMTP and Resend paths accept plain text and HTML; retries are bounded and provider acceptance has at-least-once semantics. Use PostgreSQL invalidation rows with per-account and per-hospital stream selectors, session checks, heartbeat and 30-second browser refresh.

Number invoices using an atomic per-hospital/year counter; retain old invoice numbers for historic rows. Tax is configured as a decimal rate, defaults to zero, and is rounded per line. Keep simulated capture/refund behind a provider interface and block it in production. The Razorpay skeleton verifies signed webhook bytes and deduplicates event IDs; it does not create orders or settle funds. The completed-visit billing model generates invoices only after care is complete, so booking cancellations normally have no captured amount to refund. Support hospital-scoped explicit simulated full refunds for paid invoices.

Store new uploads in private local or S3 object storage. Use a database adapter for the existing free Render deployment, whose filesystem is ephemeral. Keep old database content readable without copying it automatically. Delete metadata transactionally and clean orphaned objects with an age grace period.

## Consequences

Deployment must persist the local upload directory or use private durable object storage. Switching providers requires copying affected objects with their metadata. The browser now displays recent notifications, while the full notification centre and targeted query bindings remain Phase 8/10 work. Domain-specific and background-access audit records, production payment order/capture integration and real-provider verification remain open.

Razorpay signature validation and duplicate-event handling follow [the provider webhook documentation](https://razorpay.com/docs/webhooks). Mail delivery tests use [Mailpit HTTP integration endpoints](https://mailpit.axllent.org/docs/integration/).

## Verification and remaining work

The full Maven verification passed 70 tests, including PostgreSQL migration and booking tests, recipient-isolated SSE and notification read state, scoped refunds and PDF downloads, outbox retry, and real SMTP multipart notice delivery through Mailpit. Frontend lint, typecheck, tests and production build passed. The local storage path was exercised by integration tests; S3 and the optional production database storage adapter still need deployment-specific end-to-end verification. SMS and WhatsApp channels are deferred until their delivery contracts are selected. Existing numeric-ID frontend invoice screens retain their browser PDF implementation until the versioned UUID interface is adopted. Live Razorpay order creation and payment/refund reconciliation remain disabled pending integration and provider tests.
