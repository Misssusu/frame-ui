# Repository Guidelines

## Project Structure & Module Organization

pigx aggregates Spring Cloud services through the root `pom.xml`. Runtime services sit under dedicated folders:
`pigx-register` (service discovery/Nacos), `pigx-gateway` (edge routing), `pigx-auth` (OAuth2), `pigx-upms` (user &
permission), `pigx-flow` (workflow), `pigx-app-server`, `pigx-aigc`, and `pigx-visual` (monitoring plus
schedulers). Shared libraries and DTOs live in `pigx-common`. Sample SQL and Docker build contexts reside in `db/`,
while infra manifests live in `docker-compose.yml`. Every module uses the standard `src/main/java` and `src/test/java`
layout.

## Build, Test, and Development Commands

Direct Maven commands are allowed only for test execution. Package, start, and restart the local single backend only
through the workspace `startup --backend` script (see workspace `.agents/LOCAL-RUN.md`).

## Testing Guidelines

Use `spring-boot-starter-test` (JUnit 5, AssertJ, Mockito) for unit and slice tests. Name classes `*Tests.java` and
colocate fixtures in `src/test/resources`. Run the focused existing tests and runtime checks that cover the changed
behavior. Add tests only within the workspace-level limits; there is no task-independent coverage target. Do not use `mvn verify` as a build shortcut unless the user explicitly requests it.

## Commit & Pull Request Guidelines

Follow the repo’s `type(scope): summary` history, e.g. `fix(upms): clear login failure cache` or
`feat(ai-voice): add speech transcription`. Each PR must describe the impact area, list affected modules, and reference
internal tickets or issues. Attach curl/Postman snippets or screenshots whenever UI or OpenAPI responses change. Use the task's agreed base branch and verify the current refs before any rebase; do not infer authorization to rebase from this guide.
Avoid committing generated artifacts, and call out schema/config updates explicitly.

## Security & Configuration Tips

Never commit environment secrets; rely on `docker-compose.yml` plus `.env` overrides ignored by Git. Keep `db/` seed
data sanitized. Ordinary local integration uses the workspace `startup --backend` single-backend flow. Only discovery or
microservice-topology changes need checks against `pigx-register` and `pigx-gateway`; verify actual processes and ports.
