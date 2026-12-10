# Repository Guidelines

## Project Structure & Module Organization
- `src/` is the app: `api/` HTTP clients (built on `/@/utils/request`), `components/` shared UI, `views/` feature pages, `router/` backend-controlled routes, `stores/` Pinia state, plus `utils/`, `i18n/`, `types/`, `layout/`, `theme/`, `assets/`.
- `public/` holds static assets; build output lands in `dist/`; main config lives in `vite.config.mts` and `tailwind.config.js`.
- Path alias `/@` maps to `src/` (for example `import Foo from '/@/components/Foo/index.vue'`). Feature directories use `FeatureName/index.vue` as the entry.
- If you add tests, keep unit specs near code under `src/**` (e.g., `feature/MyThing.spec.ts`).

## Build, Test, and Development Commands
- `pnpm install` install dependencies (Node >= 20.19.0).
- `pnpm dev` start Vite dev server (default http://localhost:8888) for local work.
- `pnpm build` production build to `dist/`; `pnpm build:docker` outputs to `docker/dist/` for containerization.
- For changed source files, use `pnpm exec eslint <files>` and `pnpm exec prettier --check <files>` as applicable.
- `pnpm lint:eslint` and `pnpm prettier` write across the source tree/repository; do not use them as read-only checks. Apply fixes only to the task files.

## Coding Style & Naming Conventions
- Prettier: tabs enabled, width 150, single quotes, semicolons.
- ESLint: Vue 3 + TypeScript; `no-console` is an error. Prefer explicit types for APIs in `src/types/`; avoid stray `any`.
- Vue: use Composition API with `<script setup>`. Components are `PascalCase.vue`; keep feature folders `FeatureName/` with an `index.vue` entry.
- Use the `/@/` alias instead of long relative imports; keep module paths stable.

## Testing Guidelines
- No test runner is bundled. Use existing file-scoped lint/format checks and relevant UI verification; do not add a runner or coverage target for ordinary changes.
- Production builds require an explicit build, packaging, or deployment request under the workspace rules.

## Commit & Pull Request Guidelines
- Conventional Commits (e.g., `feat(auth): add token refresh`, `refactor(ui): streamline menu`); keep subjects imperative and <=72 chars. Mixed Chinese/English is fine.
- PRs need scope/description, linked issues (`Fixes #123`), UI screenshots/GIFs when applicable, and validation steps.
- Before opening a PR, report the relevant checks actually run and keep debugging output out of changed code.

## Security & Configuration Tips
- Configure via `.env*` (`VITE_PORT`, `VITE_API_URL`, `VITE_PUBLIC_PATH`, proxies); never commit secrets.
- Auth headers, tenant IDs, and request encryption are centralized in `/@/utils/request.ts`; do not duplicate auth logic in components or new APIs.

## Agent-Specific Notes
- Keep changes minimal and aligned with the structure above. Place new APIs in `src/api/`, types in `src/types/`, and integrate routes via `src/router/` while following backend-controlled routing.
