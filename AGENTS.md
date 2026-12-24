# Fixr — AGENTS.md

Two packages, no root package manager. Run every command from inside its directory.

## Backend (`backend/`)
Java 25 Spring Boot 4.2.0. Maven wrapper downloads Maven 3.10.2 on first use.

- Start: `./mvnw spring-boot:run` (macOS/Linux) or `mvnw.cmd spring-boot:run` (Windows). Runs on `:8080`.
- Tests: `./mvnw test` (one smoke test only: `DemoApplicationTests`)
- Needs PostgreSQL at `jdbc:postgresql://localhost:5432/fixr`, user `postgres`.
- Required env vars: `DB_PASSWORD`, `JWT_SECRET`. Optional: `ADMIN_EMAILS`.
- `spring.jpa.hibernate.ddl-auto=update` — schema self-creates on startup.
- Uploads go to `uploads/` and `private-uploads/` (both gitignored).
- Entry: `io.reflectoring.demo.DemoApplication`. Auth is stateless JWT (HS256), roles CUSTOMER / PROVIDER / ADMIN; rules in `config/SecurityConfig.java`.

## Frontend (`frontend/`)
React 19 + Vite + Tailwind v4. No TypeScript, no test framework.

- Install: `npm install`
- Dev: `npm run dev` — proxies `/api` → `http://localhost:8080`. Start the backend first.
- Build: `npm run build`
- Lint: `npm run lint` (oxlint, `.oxlintrc.json`)
- Preview: `npm run preview`
- Entry: `src/main.jsx` → `src/App.jsx`. Token in `sessionStorage` as `fixr_token`; `src/api.js` prepends `/api` and adds `Bearer` auth.

## UI/UX (read before any UI or microcopy work)
- Read `.ux-profile.md`, then `CLAUDE.md` (domain skills: page-patterns, viewports, forms, surfaces, loaders, empty-states, copy, motion).
- Before creating a new page, read page-patterns and name the pattern. Do not write markup until named.
- Layouts must pass viewports at 375px and 1280px. Note: `.ux-profile.md` says Android-first 360px and 1280px — a conflict with `CLAUDE.md`; verify which target applies per screen.
- Icons: Lucide only (`lucide-react`), 20–24px outline. No emoji as UI icons. Icon-only controls need a tooltip + `aria-label`.
- Before finishing UI, run `ux-audit`.
- `setup-ui-ux-skills` only to change UX defaults.

## Gotchas
- Backend fails to start without `DB_PASSWORD` and `JWT_SECRET` (referenced in `application.properties` / `SecurityConfig`).
- Frontend dev proxy assumes backend is on `:8080` — start backend before frontend.
- No CI workflows, no pre-commit config, no `opencode.json` in this repo.
