# Flagship

Feature-flag management console. Java 21, Spring Boot, Thymeleaf, PostgreSQL 16, JdbcTemplate (no ORM).
Live: https://flagship-sfoz.onrender.com (app on Render, database on Neon)

Run locally: create a database `flagship`, run `src/main/resources/db/schema.sql` then `data.sql`, then `./gradlew bootRun`.

## SQL injection
- All user values use `?` placeholders or `:named` parameters (JdbcTemplate / NamedParameterJdbcTemplate), so they are sent as data, never as SQL text.
- `ReportRepository.evaluationConditions` builds dynamic SQL, but only from fixed fragments written in code; every value is a named parameter.
- `FlagController.validate` enforces the flag key pattern `[a-z0-9][a-z0-9-]{0,63}`; environment and segment ids are read only from existing rows; rollout percentages are clamped.
- Database CHECK constraints are a second layer. Thymeleaf escapes output.
- Tested with the name `'); DROP TABLE flags; --`: stored as plain text, tables intact.

## Indexes
Table `evaluations` (60,000 rows), measured with `EXPLAIN (ANALYZE, BUFFERS)`:
- `idx_evaluations_flag_env_time (flag_id, environment_id, evaluated_at)`: per-flag report query. Seq Scan, 14.4 ms -> Bitmap Index Scan, 0.64 ms. Also supports ON DELETE CASCADE from flags (Postgres does not index foreign keys automatically).
- `idx_evaluations_env_time (environment_id, evaluated_at)`: report summary query. Seq Scan, 21.2 ms -> Bitmap Index Scan, 0.87 ms.
- With the default 30-day window about a third of the table matches, so Postgres correctly keeps a sequential scan there.

## Transactions and isolation
- `FlagService.create/update/delete`: `@Transactional(isolation = READ_COMMITTED)` (Postgres default, made explicit). Multi-statement writes commit or roll back together and avoid dirty reads. Known weakness: two admins editing one flag can overwrite each other (last write wins); a version column with optimistic locking would fix it.
- `ReportService.build`: `@Transactional(readOnly = true, isolation = REPEATABLE_READ)` so the report's three queries (summary, reason breakdown, rows) read one consistent snapshot.

## AI Usage
- Tool: Claude (Anthropic).
- Tasks: project planning, schema and seed data, explanations, debugging, and demo scripts.
- How I used it: Claude generated the basic project skeleton (Spring Boot setup, controllers, templates and wiring) so that I wouldn't have to spend my time on the application engineering and could focus on writing the required SQL, the database design and the flag evaluation logic.
- What I wrote myself: the database design (tables, keys, CHECK constraints and cascades), the SQL queries for the flag CRUD and the evaluation report, the flag evaluation rules, and the index and isolation-level choices.
- Docs I read: PostgreSQL documentation, [Transaction Isolation](https://www.postgresql.org/docs/current/transaction-iso.html)
