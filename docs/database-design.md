# Flagship — Database Design (CS 348, Stage 2)

**DBMS:** PostgreSQL 16 · **Access:** Spring `JdbcTemplate` with parameterized SQL (no ORM)
**Full DDL:** `src/main/resources/db/schema.sql` · **Seed data:** `src/main/resources/db/data.sql`

Flagship manages **feature flags**: switches that turn a feature on for some customers before
everyone. A flag can be on or off separately in each environment, rolled out to a percentage of
accounts, and forced on or off for named groups of accounts (segments). Every time the service
decides whether a flag is on for an account, that decision is recorded as an evaluation.

## Tables

| Table | Role | Primary key | Foreign keys |
|---|---|---|---|
| `environments` | Lookup: development, staging, production | `id` | — |
| `accounts` | Customer accounts flags are evaluated for | `id` | — |
| `segments` | Named groups of accounts | `id` | — |
| `segment_members` | Which accounts are in which segment (many-to-many) | (`segment_id`, `account_id`) | `segment_id → segments.id`, `account_id → accounts.id` |
| **`flags`** | **Main table for Requirement 1** | `id` | — |
| `flag_states` | A flag's on/off state and rollout % in one environment | (`flag_id`, `environment_id`) | `flag_id → flags.id`, `environment_id → environments.id` |
| `flag_rules` | Segment targeting: always ALLOW or BLOCK a segment | (`flag_id`, `segment_id`) | `flag_id → flags.id`, `segment_id → segments.id` |
| `evaluations` | History of every flag decision; source of the Requirement 2 report | `id` | `flag_id → flags.id`, `environment_id → environments.id`, `account_id → accounts.id` |

## Columns

**environments**: `id SERIAL`, `key VARCHAR(32) UNIQUE`, `name VARCHAR(64)`, `sort_order INT`

**accounts**: `id SERIAL`, `external_key VARCHAR(32) UNIQUE`, `name VARCHAR(128)`,
`plan_tier VARCHAR(16) CHECK IN ('free','pro','enterprise')`, `region VARCHAR(16)`

**segments**: `id SERIAL`, `key VARCHAR(64) UNIQUE`, `name VARCHAR(128)`, `description TEXT`

**segment_members**: `segment_id INT`, `account_id INT`

**flags**: `id SERIAL`, `key VARCHAR(64) UNIQUE CHECK (lowercase letters, digits, dashes)`,
`name VARCHAR(128)`, `description TEXT`, `default_value BOOLEAN`, `created_at TIMESTAMPTZ`,
`updated_at TIMESTAMPTZ`

**flag_states**: `flag_id INT`, `environment_id INT`, `enabled BOOLEAN`,
`rollout_pct SMALLINT CHECK (0–100)`

**flag_rules**: `flag_id INT`, `segment_id INT`, `rule_type VARCHAR(5) CHECK IN ('ALLOW','BLOCK')`

**evaluations**: `id BIGSERIAL`, `flag_id INT`, `environment_id INT`, `account_id INT`,
`result BOOLEAN`, `reason VARCHAR(24) CHECK IN (FLAG_OFF, BLOCKED_BY_SEGMENT, ALLOWED_BY_SEGMENT,
IN_ROLLOUT, NOT_IN_ROLLOUT)`, `evaluated_at TIMESTAMPTZ`

## Relationships

- A **flag** has exactly one **flag_state** per **environment** (1 : N, enforced by the composite key).
- A **flag** has zero or more **flag_rules**, each pointing at one **segment** (1 : N).
- **Segments** and **accounts** are many-to-many through **segment_members**.
- An **evaluation** references one flag, one environment and one account.

## Design decisions

1. **Composite primary key `(flag_id, environment_id)` on `flag_states`.** There can be only one
   state per flag per environment. Changing production can never touch staging, because they are
   different rows. This rules out cross-environment mistakes at the schema level.
2. **Composite primary key `(flag_id, segment_id)` on `flag_rules`.** A segment can be either
   allowed or blocked for a flag, never both.
3. **`ON DELETE CASCADE` from `flags`.** Deleting a flag removes its states, rules and evaluation
   history in the same statement, so no orphaned rows are left.
4. **`CHECK` constraints** (key format, rollout 0–100, rule type, reason, plan tier) stop invalid
   data at the database, even if the application has a bug.
5. **Configuration and history are separate.** `flags`, `flag_states` and `flag_rules` are small
   and change rarely. `evaluations` is append-only and grows without limit. The report joins them
   to show each flag's current configuration next to its history.
6. **Flag keys can't be changed after creation.** Client code refers to flags by key, so the
   `UPDATE` statement doesn't touch `key`.

## How the application uses the tables

| Feature | Tables written | Tables read |
|---|---|---|
| Req. 1: create / edit flag | `flags`, `flag_states`, `flag_rules` (one transaction) | `environments`, `segments` (build the form) |
| Req. 1: delete flag | `flags` (cascades to `flag_states`, `flag_rules`, `evaluations`) | — |
| Req. 2: evaluation report | — | `evaluations`, `flags`, `flag_states`, `segment_members`; drop-downs from `environments`, `flags`, `segments` |

Indexes beyond the automatic primary-key and `UNIQUE` indexes are planned for Stage 3, backed by
`EXPLAIN ANALYZE` measurements on the report queries.
