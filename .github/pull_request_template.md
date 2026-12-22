## Summary

<!-- Describe what changed and why. -->

## Type of change

- [ ] Feature
- [ ] Bug fix
- [ ] Refactor / hygiene
- [ ] Documentation
- [ ] Security / configuration

## Checklist

- [ ] Backend: `./mvnw verify` passes (Testcontainers PostgreSQL, ArchUnit, JaCoCo >= 80% coverage)
- [ ] Frontend: `npm run lint && npm run typecheck && npm test && npm run build` passes (contrast & bundle budgets)
- [ ] Accessibility: Playwright `npm run test:design` (`wcag22aa`) passes with zero serious/critical axe findings
- [ ] Database: schema changes are additive Flyway migrations; `ddl-auto` remains `validate`
- [ ] API contract: `docs/openapi.json` and `frontend/src/lib/generated/api.ts` regenerated if endpoints changed
- [ ] i18n: user-visible strings added to both `en.json` and `ta.json`
- [ ] Security: no secrets, tokens, OTPs or PHI logged or committed
