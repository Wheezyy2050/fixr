# Fixr Audit & Redesign Plan

**App root:** `C:\Users\cwins\Downloads\fixr-main\fixr-main/` (inner `fixr-main/`)
**Status:** Phase 1 in progress / Phases 2-3 and Batches A-B deferred
**Decisions locked:**
- Mobile viewport target: **360px** (`.ux-profile.md`), desktop **1280px**
- Visual style: **(A)** Apple Native per `.ux-profile.md` — `#f2f2f7` canvas, `#0f766e` accent, 12px radius, 48px touch targets, Lucide-only icons, no glassmorphism/pastel badges/neon gradients
- Missing frontend pages: **deferred** to Batch A (quotes, job status, completion) and Batch B (provider detail, reviews, favorites, notifications)
- Duplicate `frontend/src/assets/JobCard.jsx`: delete after verifying zero imports
- CORS: configurable via `CORS_ALLOWED_ORIGINS` env var, default `http://localhost:5173`, never `*` with credentials

---

## Phase 1: Critical Bugs & Security (in progress)

### 1.1 Backend won't compile — `notifyProviders()` undefined

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `backend/src/main/java/io/reflectoring/demo/job/JobController.java` (line 63) | `create()` calls `notifyProviders(saved)` but no such method exists → compile error | Implement a minimal `notifyProviders(Job job)` that creates a `Notification` for each provider matching the job's trade+area (use existing `ProviderProfileRepository` + `NotificationRepository`). Add `import org.springframework.data.domain.PageRequest`. | `./mvnw test-compile` passes with zero errors |
| `backend/src/main/java/io/reflectoring/demo/job/JobController.java` (lines 29, 85) | `MAX_PHOTOS = 3` but error message says "at most 4 photos" | Change message to `"A job can have at most 3 photos"` | Submit 4th photo via API → 400 with corrected message |

### 1.2 No global exception handler — raw 500s / stack traces leak

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `backend/src/main/java/io/reflectoring/demo/config/GlobalExceptionHandler.java` (new) | No `@RestControllerAdvice` → unexpected errors return Spring's default whitelabel or stack traces | Create `GlobalExceptionHandler` handling `Exception`, `MethodArgumentNotValidException`, `jakarta.validation.ConstraintViolationException`, `org.springframework.dao.DataAccessException` → consistent JSON `{ message, status }` with no stack trace | Force a DB error / bad input → JSON body with status code, no stack trace |

### 1.3 CORS not configured

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `backend/src/main/java/io/reflectoring/demo/config/SecurityConfig.java` | CSRF disabled (correct) but no `CorsConfigurationSource` bean → cross-origin frontend blocked | Add `CorsConfigurationSource` bean reading `app.cors.allowed-origins` (env `CORS_ALLOWED_ORIGINS`), default `http://localhost:5173`, allow `Authorization` header, `allowCredentials(true)`, never `*` with credentials | Serve frontend from a different origin → `/api` calls not CORS-blocked |

### 1.4 JWT secret / DB password config risks

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `backend/src/main/java/io/reflectoring/demo/config/SecurityConfig.java` | `JWT_SECRET` accepted at any length → short HS256 secret trivially crackable | Add startup validation in `SecurityConfig` constructor: if `secret.length() < 32`, throw `IllegalStateException` with a clear message (never print the secret) | Start with 1-char secret → app refuses to start with clear log; 64-char secret → starts |
| `backend/src/main/resources/application.properties` (line 5) | `spring.jpa.hibernate.ddl-auto=update` can silently alter/drop columns in production; no migrations | Add a comment warning `update` is unsafe for production; recommend `validate` + Flyway/Liquibase | Comment present; no entity/schema changes in Phase 1 |
| `backend/src/main/resources/application.properties` (lines 4, 6) | `DB_PASSWORD` / `JWT_SECRET` required but no documentation of required env vars | Document required env vars in `FIXR_AUDIT_PLAN.md` (done) and `README.md` (optional follow-up) | — |

### 1.5 No brute-force / rate limiting on auth

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `backend/src/main/java/io/reflectoring/demo/auth/AuthController.java` | `/api/auth/login` and `/api/auth/register` have no rate limiting | Add simple rate limiting (e.g., Bucket4J or a request-count filter) on `/api/auth/login` and `/api/auth/register` | 20 rapid failed logins → 429 after threshold |

### 1.6 Frontend: no automatic 401 → logout handling

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/api.js` | 401 responses handled inconsistently per component; `App.jsx` silently clears token with no message | In `api()`: on 401, clear `sessionStorage`, dispatch `window` event `fixr:session-expired`, throw error with `status = 401` | Expire token, call API → token cleared, event dispatched |
| `frontend/src/App.jsx` | `.catch(() => setToken(null))` silently logs out | Listen for `fixr:session-expired`, show "Session expired. Please log in again.", clear form | Expire token → clear message + return to login |

### 1.7 Frontend: `api.js` swallows non-JSON error bodies

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/api.js` (line 23) | `res.json().catch(() => null)` → non-JSON 500 (whitelabel HTML) degrades to "Request failed (500)" | Fall back to `res.text()` when JSON parse fails; include truncated body in error message | Kill DB, trigger 500 → frontend shows more than "Request failed (500)" |

### 1.8 Dead code / file-type consistency

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/App.css` (184 lines) | Unused Vite template CSS (`.counter`, `.hero`, `#center`, etc.) referencing undefined vars; not imported anywhere | Delete entire file | `grep -r "App.css" frontend/src` → 0 matches; `npm run build` passes |
| `frontend/src/assets/JobCard.jsx` | Duplicate stripped-down JobCard, not imported anywhere | Verify zero imports → delete file | `grep -r "assets/JobCard" frontend/src` → 0 matches; build passes |
| `frontend/src/MobilePillNav.tsx` | `.tsx` in a no-TypeScript project; uses banned glassmorphism (`backdrop-blur-xl`, `bg-white/80`, shadows, `dark:` variants) | Convert to `MobilePillNav.jsx` (remove TS annotations); rewrite as solid `bg-surface` pill with hairline bottom border, no blur/shadow, no `dark:` variants, keep 48px touch targets + focus rings | `npm run lint` clean; open at 360px → solid surface, no backdrop-filter |

### 1.9 Bug: `JobCard.jsx` cancel/dispute always uses `requests[0]`

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/JobCard.jsx` (lines 78, 282, 290) | `cancelBooking(requests[0].id)` / `disputeBooking(requests[0].id)` always targets the first request, regardless of which provider row is actioned | Pass the specific `r.id` from each request row to `cancelBooking` / `disputeBooking` | Job with 2 provider quotes → cancel the 2nd → verify 2nd booking cancelled, not 1st |
| `frontend/src/JobCard.jsx` (line 98) | `disputeBooking` reuses `cancelReason` with fallback "Work was not completed" | Add a separate dispute-reason field/state | File dispute with custom reason → reason sent correctly |

### 1.10 Bug: `ProviderDashboard.jsx` swallowed errors + brutal reload

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/ProviderDashboard.jsx` (line 248) | `changeAvailability` has `catch { }` — silently swallows errors | Add user-visible `setListError(...)` on failure | Toggle availability with backend down → error message shown |
| `frontend/src/ProviderDashboard.jsx` (line 280) | `uploadPortfolio` calls `window.location.reload()` — loses all unsaved state | Replace with targeted state refresh (`setProfile`, `refreshRequests`) + success message | Upload portfolio photo → success toast, no full-page reload |

### 1.11 Missing client-side validation

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/FindProviders.jsx` (line 372) | `<form ... noValidate>` — booking sheet can submit with no job selected | Add client-side required check before `sendRequest`; show inline error | Submit booking request without selecting a job → inline error, no API call |

### 1.12 Dead / duplicated logic in AdminDashboard

| File | Wrong | Fix | Verify |
|------|-------|-----|--------|
| `frontend/src/AdminDashboard.jsx` (lines 19-27, 29-44) | Unused `load` callback + duplicate `useEffect` doing the same fetch | Remove unused `load` callback; keep one `useEffect` | `npm run lint` clean; no unused-variable warnings |

---

## Phase 2: Frontend Layout & UI Redesign (deferred to follow-up)

**Target viewports:** 360px mobile, 1280px desktop
**Style:** Apple Native per `.ux-profile.md`

Planned screens to audit/redesign:
- `App.jsx` (login/register) — already mostly compliant; verify 360px
- `AppShell.jsx` — header, 220px sidebar, 960px content, 48px bottom tabs < 768px
- `CustomerDashboard.jsx` — jobs/find/post tabs
- `ProviderDashboard.jsx` — requests/profile/verification
- `FindProviders.jsx` — search, filters, booking sheet
- `PostJob.jsx` — job creation form
- `JobCard.jsx` — expandable job card
- `ChatView.jsx` — chat thread
- `VerificationCard.jsx` — document upload
- `LocationControl.jsx`, `CategoryTabs.jsx`, `Sheet.jsx`, `Skeletons.jsx`, `ui.jsx`

Known conflicts to resolve at 360px: bottom pill nav overlap with main content padding, location control width, quote template grid on phone.

---

## Phase 3: Polish, Lint/Build & Cleanup (deferred to follow-up)

- Convert `MobilePillNav.tsx` → `.jsx` (done in Phase 1)
- Add Vitest + React Testing Library (frontend smoke tests: login, post job, booking request, provider search)
- Add `@WebMvcTest` controller tests (backend: auth, jobs, bookings, role-based 403)
- Add GitHub Actions CI: `./mvnw test` + `npm run lint` + `npm run build`
- Add pre-commit config / `opencode.json`
- Lightweight manual verification gate (no CI yet): backend compile + test, frontend lint + build + preview, open at 360px & 1280px

---

## Batch A (follow-up): quotes, job status updates, job completion

Backend endpoints already exist but have no frontend UI:
- `PATCH /api/bookings/{id}/quote` — provider sends quote
- `PATCH /api/bookings/{id}/status` — provider: on the way / in progress / completed
- `POST /api/bookings/{id}/complete` — completion PIN + photos

New frontend pages/components needed:
- Quote form in provider booking-request detail
- Provider job-status update buttons (on the way, in progress, completed)
- Customer completion flow: PIN entry + completion photo upload
- Review flow after completion (`POST /api/providers/{id}/reviews`)

---

## Batch B (follow-up): provider detail, reviews, favorites, notifications

Backend endpoints already exist but have no frontend UI:
- `GET /api/providers/{id}` — provider detail page
- `GET/POST /api/providers/{id}/reviews` — rating UI
- `POST/GET /api/providers/{id}/favorite`, `GET /api/providers/favorites/mine` — favorite toggle + Favorites tab
- `GET /api/notifications` — notifications page/tab for customer & provider

---

## Decisions confirmed (do not re-litigate)

| Decision | Value |
|----------|-------|
| Mobile viewport | 360px (covers 375px devices) |
| Desktop viewport | 1280px |
| Visual style | Apple Native per `.ux-profile.md` |
| MobilePillNav | Convert `.tsx` → `.jsx`, strip glassmorphism → solid surface pill |
| Missing pages | Deferred to Batch A & Batch B |
| Duplicate JobCard | Delete `frontend/src/assets/JobCard.jsx` |
| CORS | `CORS_ALLOWED_ORIGINS` env var, default `http://localhost:5173`, no `*` with credentials |
| ddl-auto | `update` kept; no entity/schema changes in Phase 1 |
| AGENTS.md | Not touched |
