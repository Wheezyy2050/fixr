---
name: fixr-backend
description: Enforce Fixr's Spring Boot 4, Hibernate, PostgreSQL 19, Flyway migration, security, photo storage, and multi-trade rules whenever editing backend Java code, SQL migrations, or application properties.
---

## Database and Flyway Rules
- Keep `spring.jpa.hibernate.ddl-auto=validate` at all times. Put every schema change into a new versioned file under `backend/src/main/resources/db/migration/` (next version after the highest existing `V*__*.sql`).
- Never edit or delete already-applied migrations (`V1__baseline.sql`, `V2__job_photos.sql`, `V3__provider_trades.sql`) and never edit `AGENTS.md`.
- Never connect to PostgreSQL directly or ask for `DB_PASSWORD`.
- Strip any `pg_dump` or `psql` backslash commands (such as `\restrict` / `\unrestrict`) from SQL migrations.
- Spring Boot 4.x requires `spring-boot-starter-flyway` plus `flyway-database-postgresql`.

## Domain and Security Invariants
- Never log, hardcode, or return `DB_PASSWORD`, `JWT_SECRET`, or raw filesystem paths.
- Prevent unauthenticated initial page loads from firing authenticated API calls or popping `Unauthorized` toasts before login.
- Multi-trade matching (E3): keep legacy `provider_profiles.trade` synced to the primary trade in `provider_trades`. Providers may only accept or quote `OPEN` jobs matching a trade in their assigned `provider_trades` set.
- Job photos (E2): store files outside `src/main/resources/` with UUID storage keys and path-traversal checks, validate magic bytes (`image/jpeg`, `image/png`, `image/webp`, max 5 MB), stream via authenticated endpoints with `X-Content-Type-Options: nosniff`, and keep Completion PIN flow optional with no photo required.
- Windows wrapper note: if `.\mvnw.cmd` reports `'powershell' is not recognized`, prepend `C:\Windows\System32\WindowsPowerShell\v1.0;C:\Windows\System32;` to `$env:Path` for the shell session.