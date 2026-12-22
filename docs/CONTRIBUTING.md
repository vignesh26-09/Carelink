# Contributing

Use Java 21, Node.js 22 and Docker Desktop (for Testcontainers PostgreSQL and the Compose E2E stack). Keep changes scoped, preserve existing behavior and use synthetic data in tests. Never commit credentials, tokens, OTPs or patient health information.

## Local checks

```powershell
# Backend (requires Docker for Testcontainers PostgreSQL; enforces JaCoCo >= 80% line coverage)
.\backend\mvnw.cmd -f backend/pom.xml verify

# Frontend
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend run typecheck
npm --prefix frontend test
npm --prefix frontend run build        # runs WCAG contrast + bundle budget checks
npm --prefix frontend run test:design  # Playwright WCAG 2.2 AA axe suite

# Source hygiene
node deploy/scripts/check-source-references.mjs
```

## CI/CD and workflows

- `.github/workflows/ci.yml` runs on pull requests and pushes to `main` (code quality, backend + JaCoCo + OpenAPI diff, frontend + MSW + bundle budgets + Playwright axe, Compose E2E J1–J8, Docker build + Trivy scan, PR dependency review).
- `.github/workflows/codeql.yml` runs SAST for Java and TypeScript.
- `.github/workflows/release.yml` publishes versioned GHCR container images on `v*` tags.
- `.github/dependabot.yml` keeps Maven, npm, Docker and GitHub Actions dependencies up to date.

## Conventions

- All database schema changes are additive Flyway migrations; Hibernate `ddl-auto` remains `validate`.
- Update `docs/openapi.json` and regenerate `frontend/src/lib/generated/api.ts` (`npm run generate:api`) whenever API contracts change.
- Add user-visible frontend text to both `frontend/src/i18n/en.json` and `frontend/src/i18n/ta.json`.
- Record architectural decisions in `docs/adr/` and update operational docs when behavior changes.
