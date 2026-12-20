# Contributing

Use Java 21 and Node.js 22. Keep changes scoped to a numbered rebuild phase, preserve the existing behaviors and use synthetic data in tests. Do not add credentials or health information to Git.

From the repository root, run the following checks.

```powershell
.\backend\mvnw.cmd -f backend/pom.xml verify
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend run typecheck
npm --prefix frontend test
npm --prefix frontend run build
node deploy/scripts/check-source-references.mjs
```

The current type-check verifies the extracted, typed prescription formatting module. Full strict TypeScript coverage, comprehensive component tests and the new browser journeys will arrive in the frontend phases. The existing Playwright tests require a test inbox and seeded staff accounts as described in [sample tests](../deploy/sample-test-runs/README.md).

For database modifications, follow the migration plan in the master rebuild. Record architectural decisions in `docs/adr` and update the relevant API or operational documentation when changing behavior.
