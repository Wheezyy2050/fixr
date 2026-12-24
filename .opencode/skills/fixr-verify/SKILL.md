---
name: fixr-verify
description: Run Fixr's pre-finish verification checks, browser viewport checks, cleanup, and reporting format before finishing any frontend or backend batch.
---

## Verification Checklist
- Confirm `AGENTS.md` and already-applied Flyway migrations (`V1`-`V3` or higher) were not modified unless explicitly asked.
- Remove any temporary viewport probe or test files before finishing (for example `frontend/probe.html`, `frontend/probe-frame.html`, `frontend/src/__probe.jsx`, or `frontend/public/probe.html`).
- Frontend changes: run `npm run lint` (0 warnings and 0 errors) and `npm run build` in `frontend/`.
- Backend changes: run `.\mvnw.cmd -q test-compile` in `backend/` (note that live PostgreSQL tests require `DB_PASSWORD` and `JWT_SECRET`, so do not run them directly or ask for passwords).
- When checking UI in a browser, verify `0px` horizontal overflow at `360px` and `1280px`, confirm no `Unauthorized` toast appears while logged out on `/` or `/?intro=1`, check `<select>` chevron right padding, and confirm `#16A34A` green dots appear only on actionable/matching-trade items.

## Report Format
- List every file added, modified, or deleted.
- State exact lint, build, and test-compile results.
- Include short manual verification steps covering restart requirements (backend restart needed only for Java/SQL/config changes).