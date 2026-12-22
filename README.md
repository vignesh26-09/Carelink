# CareLink

CareLink is a multi-hospital healthcare demo connecting patients, doctors, front-desk staff and administrators—from registration and slot-based booking through consultations, prescriptions, simulated billing and follow-up.

Billing and medicine fulfilment are simulated. The hospital directory uses sample facilities and illustrative images; do not use real patient records without independent security, privacy and legal review.

![CareLink landing page](docs/screenshots/landing-page.png)

## Quick start

Start Docker Desktop (Linux containers), then from the repo root:

- **Windows:** `.\deploy\scripts\start-stack.ps1`
- **Linux / macOS:** `make up`

Open CareLink at **http://127.0.0.1:10000** and Mailpit (local email inbox) at **http://127.0.0.1:8025**. See [docs/RUNBOOK.md](docs/RUNBOOK.md) for backup, restore, metrics and stopping the stack.

## Architecture

```mermaid
flowchart LR
  B["React 19 + TS<br/>(i18n EN/TA)"] --> A["Spring Boot 3.5<br/>Java 21"]
  A --> DB[("PostgreSQL 16+<br/>Flyway V1-V22")]
  A --> O["Outbox -> SMTP/Mailpit"]
  A --> S["Private storage<br/>(Local / S3 / DB)"]
  A --> C["Caffeine cache"]
  DB -->|"LISTEN/NOTIFY"| C
  DB -->|"SSE"| B
```

- **Backend:** feature-grouped modular monolith under `backend/src/main/java/com/learning/carelink/` (ArchUnit-checked, MapStruct DTOs, RFC 9457 errors, 15m JWT + 14d HttpOnly refresh rotation + TOTP MFA).
- **Frontend:** strict TypeScript, React Router, TanStack Query, Tailwind CSS, self-hosted DM Sans & Fraunces, light/dark themes, responsive AVIF/WebP images, English & Tamil (`en`/`ta`).
- **Database:** PostgreSQL is the only engine; Flyway owns DDL and Hibernate uses `ddl-auto: validate` in every profile.

## Layout

```text
Carelink/
├── backend/    Spring Boot 3.5 / Java 21 API & Flyway migrations (V1–V22)
├── frontend/   React 19 + TypeScript UI, Vitest/MSW, Playwright & budgets
├── deploy/     Dockerfile, compose.yml, compose.e2e.yml, render.yaml, loadtest/
├── docs/       Architecture, data model, API, OpenAPI, security, runbook, ADRs
└── .github/    ci.yml, codeql.yml, release.yml, dependabot.yml, CODEOWNERS
```

## Commands

```powershell
# Backend (requires Docker for Testcontainers PostgreSQL; JaCoCo >= 80% gate)
.\backend\mvnw.cmd -f backend/pom.xml verify

# Frontend
npm --prefix frontend run lint
npm --prefix frontend run typecheck
npm --prefix frontend test
npm --prefix frontend run build         # contrast + Vite build + bundle budgets
npm --prefix frontend run test:design   # Playwright wcag22aa axe suite

# Mixed read + contended booking load test (against running stack)
k6 run deploy/loadtest/booking-loadtest.js
```

## Historical read benchmark (pre-Phase 7)

Recorded on 20 Dec 2026 against local Docker (12 vCPUs, ~1.9 GiB Docker memory, 7 accounts, 4 doctors, 3 hospitals) rotating 5 GET endpoints with zero failures across 12,300 requests. Sustained mixed read/write capacity should be re-measured with `deploy/loadtest/booking-loadtest.js`.

| Workers | Req/s | Median | p95 | Failures |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 195.5 | 4.7 ms | 8.9 ms | 0 |
| 5 | 554.7 | 8.7 ms | 15.9 ms | 0 |
| 20 | 640.6 | 28.7 ms | 49.9 ms | 0 |
| 40 | 1,059.3 | 36.0 ms | 54.9 ms | 0 |

## Docs

- [Final rebuild report & audit traceability](docs/FINAL-REPORT.md)
- [Architecture, state machines & sequences](docs/ARCHITECTURE.md)
- [Data model & migrations](docs/DATA-MODEL.md)
- [API reference](docs/API.md) · [OpenAPI spec](docs/openapi.json)
- [Security & STRIDE threat model](docs/SECURITY.md) · [Compliance gaps](docs/COMPLIANCE-NOTES.md)
- [Runbook](docs/RUNBOOK.md) · [Contributing](docs/CONTRIBUTING.md) · [Changelog](docs/CHANGELOG.md)
- [Load testing (k6)](deploy/loadtest/README.md) · [Render deploy notes](docs/RENDER-DEPLOY.md)
