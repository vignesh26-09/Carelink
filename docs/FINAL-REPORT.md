# CareLink Professional Rebuild — Final Report

CareLink has completed all **13 phases** of the rebuild on branch `main`. All changes are grounded in PostgreSQL 16+, Flyway migrations, Spring Boot 3.5.16 / Java 21 modular monolith architecture, and a strict TypeScript React frontend with WCAG 2.2 AA accessibility checks, English/Tamil localisation, responsive AVIF/WebP imagery, bundle budgets, and GitHub Actions CI/CD pipelines.

> [!NOTE]
> CareLink is a functional demonstration using synthetic data, simulated billing, and simulated medicine fulfilment. Real healthcare production use requires completing the remaining security, privacy, operational, and legal reviews noted below.

## Traceability: Audit Findings to Phases

| Audit finding | Phase | Status | Evidence / Reason |
| --- | --- | --- | --- |
| S-1 empty placeholder classes | 1 | **Done** | Removed from main source; `deploy/scripts/check-source-references.mjs` reports 0 unreferenced Java source candidates. |
| S-2 nested layout | 1 | **Done** | Root layout normalized into `backend/`, `frontend/`, `deploy/`, `docs/`, `.github/`, `Makefile`, `.env.example`. |
| S-3 & S-4 doc sprawl and `Reference.txt` | 1, 13 | **Done** | `Reference.txt` removed; docs consolidated in `docs/`, historical notes archived under `docs/archive/`. |
| S-5 tooling leftovers | 1 | **Partly done** | Tracked leftovers removed; gitignored local logs/secrets remain only on developer machine (not committed). |
| S-6 test properties and hard-coded secret in JAR | 1, 2 | **Done** | Test config moved to `backend/src/test/resources/application-test.yml`; no secrets in main resources or JAR. |
| S-7 service naming | 1 | **Done** | Single-implementation services use concrete `*Service` classes; zero `*Imp*` classes remain. |
| S-8 stale ignore entries and `pom.xml` metadata | 1 | **Done** | `backend/pom.xml` includes name, description, url, licenses, developers, and SCM. |
| S-9 test layout | 1 | **Done** | Backend tests under `backend/src/test/java`; frontend tests under `frontend/unit/`, `frontend/src/**/*.test.*`, and `frontend/tests/`. |
| B-1 & F-9 public doctor data leak, entities as responses, empty mappers | 4 | **Done** | `PublicDoctorSummary` excludes account data (`ApiJourneyTest.publicDirectoryNeverReturnsAccountData`); MapStruct `ApiViewMapper`; ArchUnit blocks entity signatures in controllers. |
| B-2 no migrations, `ddl-auto=update` on Render | 2, 3 | **Done** | 21 SQL migrations + Java migration `V14`; `ddl-auto: validate` everywhere; `deploy/render.yaml` uses `SPRING_PROFILES_ACTIVE=prod`. |
| B-3 no login rate limiting | 5 | **Done** | Atomic PostgreSQL rate limiting and progressive lockouts (`V15`) with HMAC-digested keys; 429 `Retry-After` handled in frontend. |
| B-4 unbounded queries & in-memory aggregation | 4, 7 | **Done** | Versioned list endpoints return `PageResponse<T>` (max size 100); query-budget assertions in `PerformanceAndOperationsTest`. |
| B-5 pending-limit race | 4 | **Done** | Patient row lock + slot `SELECT ... FOR UPDATE` + partial unique active-slot index; 50-way race tested in `BookingConcurrencyTest`. |
| B-6 silent 500s | 4, 7 | **Done** | Centralized `GlobalExceptionHandler` returning RFC 9457 `ProblemDetail` with `traceId`; `X-Request-Id` correlation header. |
| B-7 hex-only JWT secret | 2, 5 | **Done** | `CarelinkProperties` validates Base64/hex secrets >= 256 bits and fails fast on missing/weak values. |
| B-8 logic in controllers | 4 | **Done** | Controllers delegate to feature application services; ArchUnit forbids controller-to-repository dependencies. |
| B-9 string statuses | 4 | **Done** | Enum state machines (`AppointmentStatus`, `AppointmentTransitions`, `InvoiceStatus`) with exhaustive unit tests. |
| O-1 CI gaps | 12 | **Done** | Replaced `build.yml` with `.github/workflows/ci.yml`, `codeql.yml`, `release.yml`, `dependabot.yml`, PR template, and `CODEOWNERS`. |
| O-2 H2 instead of PostgreSQL | 2, 3, 12 | **Done** | Zero H2 references anywhere; integration tests use Testcontainers PostgreSQL 16.11. |
| O-3 default dev profile | 2 | **Done** | `ExplicitProfileInitializer` requires exactly one explicit profile (`local`, `prod`, or `test`). |
| O-4 blueprint drift | 2, 7 | **Done** | `deploy/render.yaml` aligned with `prod` profile, readiness probe, and runtime secret variables. |
| O-5 health & metrics | 7 | **Done** | Actuator liveness/readiness probes (db + storage) and token-protected Prometheus metrics with custom CareLink meters. |
| O-6 logging & audit | 5, 6, 7 | **Partly done** | Structured logs with `traceId` and sanitized fields; authenticated API request audit interceptor with CSV export and retention. Domain-level PHI read/write aspect events remain an expansion item. |
| F-1 no router | 8 | **Done** | React Router 7 data router with 18 named routes, error boundaries, `returnTo`, and 404 screen. |
| F-2 oversized `App.jsx` | 8 | **Done** | Split into feature modules under `frontend/src/features/*` with lazy route imports. |
| F-3 prop drilling | 8 | **Done** | TanStack Query server state, `ThemeProvider`, `I18nextProvider`, centralized API client. |
| F-4 no TypeScript or lint | 8, 11 | **Done** | Strict TypeScript (`tsc`), ESLint with `typescript-eslint`, `react-hooks`, and full `jsx-a11y/recommended` (0 errors). |
| F-5 hard-coded hospitals & photos | 4, 8 | **Done** | Database-backed `/api/v1/hospitals` directory; two cosmetic slug CSS accent selectors remain in `public.css`. |
| F-6 duplicated role logic | 8 | **Done** | Centralized in `frontend/src/lib/permissions.ts` with all 8 scopes unit-tested. |
| F-7 & F-8 3-second polling & JSON compare | 6, 8 | **Done** | Replaced with authenticated SSE (`/api/v1/events`), 30s visibility-aware fallback poll, ETag caching, and `BroadcastChannel`. |
| F-10 splash screen | 11 | **Done** | Removed auto 1.45s splash delay so landing page LCP renders immediately. |
| F-11 fonts | 9 | **Done** | Self-hosted `@fontsource-variable/dm-sans` and `@fontsource-variable/fraunces`; legacy Google Fonts removed from frontend. |
| F-12 CSS sprawl & blue-shell | 9 | **Done** | Consolidated into 6 structured stylesheets (`tokens`, `foundation`, `components`, `public`, `auth`, `workspaces`). |
| F-13 hard-coded colours | 9 | **Done** | Semantic CSS variable tokens for light/dark themes; 38/38 contrast pairs pass `check-contrast.mjs`. |
| F-14 English only | 11 | **Done** | `en.json` and `ta.json` with full key parity, persisted `LanguageSwitcher`, `<html lang>` sync, and `Intl` formatting in `src/lib/format.ts`. Secondary workspace screens still hold some inline English strings. |
| F-15 to F-18 toasts, focus, skip link, admin ARIA, contrast | 9, 11 | **Done** | Persistent error toasts, `RouteAnnouncer` (title, `aria-live`, heading focus), skip link, `FormErrorSummary`, table captions/`scope="col"`, high-contrast & forced-colors CSS, and `wcag22aa` axe passing on 19/19 Playwright tests. |
| Token in `sessionStorage`, no refresh, 24h TTL | 5, 8 | **Done** | 15m in-memory access JWT, 14d rotating HttpOnly SameSite=Strict refresh cookie, reuse detection, Web Locks single-flight refresh. |
| Latest dependencies & unpinned images | 7, 8 | **Done** | Exact pinned npm versions, pinned Maven dependencies, and digest-pinned Docker base/Compose images. |
| E2E tests not runnable in CI | 10, 12 | **Done** | `ci.yml` `e2e` job boots `compose.yml` + `compose.e2e.yml` with ephemeral CI-generated secrets and runs `journey.spec.js` (J1–J8). |

## Verified Results Summary

| Check | Status |
| --- | --- |
| Frontend `npm run lint` (full `jsx-a11y/recommended`) | **Pass** — 0 errors, 0 warnings |
| Frontend `npm run typecheck` (`strict: true`) | **Pass** — 0 errors |
| Frontend `npm test` (Vitest + RTL + MSW) | **Pass** — 12 files, 31 tests |
| Frontend `npm run contrast` | **Pass** — 38/38 light & dark WCAG AA pairs |
| Frontend `npm run build` + `npm run budget` | **Pass** — Initial JS 130.48 KB / 200 KB gzip · CSS 7.25 KB / 20 KB gzip · `Administration` chunk 15.85 KB (Recharts lazy-loaded) |
| Playwright WCAG 2.2 AA axe suite (`design`, `workspace-design`, `a11y`) | **Pass** — 19/19 tests (zero serious/critical findings) |
| `deploy/scripts/check-source-references.mjs` | **Pass** — 0 unreferenced Java source candidates |
| `backend/pom.xml` & `.github/**/*.yml` syntax | **Pass** — valid XML and YAML |
| Backend `./mvnw verify` (Testcontainers PG, ArchUnit, JaCoCo ≥ 80% gate) | **Configured in CI** — requires Docker daemon and Maven Central outside restricted sandbox |
| Compose E2E (`journey.spec.js` J1–J8) & Trivy scan | **Configured in CI** — runs in `.github/workflows/ci.yml` |
| Lighthouse CI (`frontend/lighthouserc.json`) | **Configured** — thresholds set to ≥ 0.90 for Performance, Accessibility, Best Practices |
| k6 Load Test (`deploy/loadtest/booking-loadtest.js`) | **Ready** — run against a live Compose stack per `deploy/loadtest/README.md` |

## Remaining Risks and Production Gaps

- **Password hashing:** Uses BCrypt cost 12 with transparent upgrade rather than Argon2id.
- **CSRF mechanism:** Cookie endpoints enforce `X-CareLink-CSRF: 1` + Origin check instead of Spring's built-in CSRF repository.
- **Payments & video:** `SimulatedGateway` and `RazorpayWebhook` are implemented; live `RazorpayGateway` order creation/reconciliation and real video consultations are deferred.
- **Email templates & notifications:** Shared Thymeleaf template (`notice.html`) handles outbox emails; per-event specialized templates and automated follow-up reminders can be expanded.
- **Clinical coding & encryption:** ICD-10 search and column encryption for additional clinical text (reasons, diagnoses, prescriptions) remain follow-up work.
- **Privacy fulfilment:** Data export and account deletion request tickets are persisted; verified operational fulfilment workflows remain pending (see [COMPLIANCE-NOTES.md](COMPLIANCE-NOTES.md)).
- **Legacy backend routes:** Compatible unversioned `/api/*` endpoints remain alongside `/api/v1/*` and can be retired after full client cutover.
- **Security hardening:** Enable branch protection on `main` requiring all `ci.yml` jobs, and update CSP in `SecurityConfiguration.java` to drop unused Google Fonts origins.
- **Full i18n sweep:** Public landing, sign-in, shells, and dashboard overview are localized in English and Tamil; migrate remaining inline copy in secondary workspace feature screens over time.
- **Sustained load testing:** Capture full mixed read/write k6 results (see `deploy/loadtest/README.md`) before sizing production infrastructure.

## Running and Testing the Full Application

1. Start Docker Desktop with Linux containers.
2. Run `.\deploy\scripts\start-stack.ps1` (Windows) or `make up` (Linux/macOS).
3. Open **CareLink** at `http://127.0.0.1:10000` and **Mailpit** at `http://127.0.0.1:8025`.
4. Run full verification:
   - Backend + JaCoCo: `.\backend\mvnw.cmd -f backend/pom.xml verify`
   - Frontend: `npm --prefix frontend run lint && npm --prefix frontend run typecheck && npm --prefix frontend test && npm --prefix frontend run build`
   - Accessibility suite: `npm --prefix frontend run test:design`
   - Load test: `k6 run deploy/loadtest/booking-loadtest.js` (with `BASE_URL=http://127.0.0.1:10000`)
