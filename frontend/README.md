# CareLink React frontend

This React/Vite application provides the patient, doctor, and administrator workspaces.

Run `npm ci`, then `npm run dev -- --host 127.0.0.1`. Vite forwards `/api` to the backend on port 1327. See the [application guide](../docs/APPLICATION-GUIDE.md) for startup instructions.

Login validates a password against the backend. Role selection is a visual guide; authorization comes from the server. Sessions are revalidated through /api/auth/me after refresh.

## Frontend architecture and session behavior

React Router provides URLs for public and protected screens, including `/signin`, `/register`, `/hospitals`, `/doctors`, `/book/:doctorId` and `/workspace/:tab`. Role navigation and return targets are checked centrally. Spring Boot serves the application shell on direct navigation to known frontend routes.

Strict TypeScript feature modules consume the shared API client. Generate response types with `npm run generate:api` after updating the checked-in OpenAPI contract. TanStack Query caches results and re-fetches affected query families after server-sent events and same-origin BroadcastChannel hints. A 30-second fallback poll pauses in hidden tabs. The request client supports ETags, cancellation and idempotency keys.

Short-lived access tokens are held in memory. A rotating HttpOnly refresh cookie restores the session after reload and the client coalesces concurrent renewal requests. Logout clears cached personal data. Browser tabs share the same cookie-backed session for the origin.

## Workspaces

- Patient: dashboard counts, doctor directory, bookings/history, consultation notes, prescription acceptance, itemized invoices and downloads.
- Doctor: queue/in-progress/completed bookings, approval, consultations, priced medicine lines and instructions, in-person referrals, availability creation/removal, completed consultation counts and demo earnings.
- Administrator: clinic bookings, consultation and reported-recovery counts, doctor/medicine revenue breakdown, account creation and deactivation.

## Payments and medicine delivery

Payment is explicitly a development simulation. No cards are requested, no money is collected, and no medicine is dispatched.
A completed care plan creates an immutable invoice. The patient accepts it before demo payment. Amounts are calculated by the server, including the fee captured at booking and each medicine quantity times its unit price.
Repeated demo-payment requests do not create additional payments. In-person referrals produce fee-only invoices and no delivery order.
Real gateway callbacks, pharmacy stock/pricing, addresses, fulfillment, refunds, tax invoices, commissions and settlement are not implemented.

## Checks

- `npm run build`: production compilation.
- `npx playwright test`: browser journeys against the development PostgreSQL backend. Requires installed Chrome and ignored local demo configuration.
- Tests create synthetic patients/doctors and preserve test appointment records. They deactivate their synthetic accounts on successful completion.

The user-provided phase-one credential screenshot is retained in ../references/private and excluded from Git.
