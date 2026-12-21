# 0009 - CareLink design system

## Context

CareLink's migrated screens used overlapping blue and green styles, external font requests and individual form and feedback treatments. Phase 9 calls for a consistent accessible visual language while preserving the existing authentication, booking and role workflows.

## Decision

Use a tokenized teal palette with the existing brand colour, warm amber focus and explicit semantic status colours. Host the DM Sans and Fraunces variable fonts with the frontend build. Store an explicit light, dark or system preference locally. Use native form controls for familiar keyboard and assistive technology behavior, Radix for modal dialogs and menus, and a calendar with radio-based time selection for booking. Display text and icons for all status variants. A development-only `/design` route demonstrates the reusable components and their states. Production builds omit this route.

Use the same tokens for existing screen-specific layout rules. Keep the decorative landing image and ASCII sign-in artwork, with the latter hidden on mobile and under reduced motion. Dedicated layout files retain the landing, authentication and workspace structures. Success toasts last eight seconds, errors persist until dismissed, and route-level feedback includes an offline banner and session-expiry dialogue.

## Consequences

The contrast gate verifies all declared semantic text and background pairs, and browser checks cover the catalogue and interactive overlays at 320 and 1440 pixels in both themes. The development browser suite also checks the patient, doctor, hospital administrator and platform administrator overview and profile layouts with synthetic API responses at 320 pixels. Remaining legacy screen-specific copy, advanced reporting and comprehensive route-by-route accessibility verification belong to Phases 10 and 11. File upload shows start and completion progress for the existing Fetch transport. The rich, authenticated workflows will continue migrating to the shared data table and form primitives as their screens are rebuilt.
