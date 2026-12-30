# Kairos

[中文](README.md) · [Documentation](docs/README.md) · [HTTP API](docs/api/README.md)

Kairos is a flash-sale platform built with Java 21, Spring Boot, MySQL, Redis and Vue 3. The backend supports authentication, product management, activity drafts, stock reservation on publication and manual withdrawal. The web app currently provides admin login and product management. Customer checkout, asynchronous orders, payment and automatic settlement are planned.

## Local development

Use JDK 21, Maven 3.9+, Node.js 22.18+ or 24.12+, MySQL 8 and Redis 7. Follow the [setup guide](docs/guides/development.md) to configure a local `.env` from `.env.example`. The root Compose file supplies RabbitMQ only.

**The development schema selects `kairos_db` and drops five tables.** Only initialize a disposable, empty instance. Review the [migration guide](docs/guides/deployment.md) before working with existing data.

Run `mvn spring-boot:run` inside `kairos-server/`. In a second terminal, run `npm ci` and `npm run dev` inside `kairos-web/`. Check `GET /api/health` on port 8080.

## Verification

- Backend unit tests use `mvn test`. For integration tests, prepare [isolated services](docs/guides/testing.md) before `mvn verify`.
- Frontend checks use `npm run type-check` and `npm run build`.
- `labs/` contains independent exercises. Local scratch work under `labs/playground/` is ignored.

See the [design](docs/design/2026-12-02-kairos-design.md), [roadmap](docs/plans/2026-12-02-kairos-plan-overview.md) and [decisions](docs/decisions/002-redis-lua.md) for design goals and their current limits.
