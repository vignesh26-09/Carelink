# 0008 - Frontend foundation and compatibility

## Context

CareLink has established patient, doctor and administrator screens alongside versioned and legacy API contracts. Changing all screen behavior and styling at once would make regressions difficult to isolate.

## Decision

Move the existing screens to strict TypeScript, feature packages and React Router. Keep session management in a shared API client backed by refresh cookies and short-lived access tokens in memory. Generate public API types directly from the backend contract. Adopt TanStack Query with a bearer-authenticated fetch stream for SSE, targeted cache invalidation and a 30-second fallback poll that pauses in hidden tabs. Versioned directory and booking calls use public identifiers. The hospital directory includes stored image URLs and hours, with a generic image when missing. Preserve compatible legacy reads until the screen rebuild.

## Consequences

Direct navigation and refresh are available for current screens. The legacy presentation and some string literals remain until Phases 9–11. Complete API coverage, data-router loaders, comprehensive translation, additional role screens and journey testing continue in those phases. The existing decorative ASCII sign-in panel is loaded on demand. React Hook Form and Zod are integrated in MFA verification, with additional form conversions planned for the screen rebuild.
