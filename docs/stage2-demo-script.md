# Stage 2 demo script (target: about 10 minutes)

The rubric weights: database design 10%, Req 1 demo + code 25%, Req 2 demo + code 25%,
UI built from DB data 5%. Each section below is timed to roughly match.

**Before you hit record:**
- Reset the data so the numbers match this script:
  `psql flagship -f src/main/resources/db/schema.sql && psql flagship -f src/main/resources/db/data.sql`
- Start the app (`./gradlew bootRun`), open http://localhost:8080/report in one tab and /flags in another.
- In IntelliJ, open: `schema.sql`, `FlagController`, `FlagService`, `FlagRepository`,
  `ReportRepository`, `LookupRepository`, `report.html`.

---

## 0:00 – Intro (30 s)

"I'm Nakul Naik, and this is my Stage 2 demo for Flagship, a feature flag management console.
A feature flag turns a feature on for some customers before everyone gets it. Admins create flags,
turn them on per environment with a rollout percentage, and force them on or off for groups of
customers called segments. Every time the service decides whether a flag is on for a customer, it
records an evaluation, and the report analyzes those."

## 0:30 – Database design (2 min) · `schema.sql`

Scroll through `schema.sql`.

- "Eight tables. `flags` is the main table for Requirement 1. `flag_states` and `flag_rules` are its
  supporting tables."
- "`flag_states` has a composite primary key on flag and environment, so there's exactly one row per
  flag per environment. Editing production can't affect staging, because they're different rows."
- "`flag_rules` links a flag to a segment with ALLOW or BLOCK. Segments and accounts are
  many-to-many through `segment_members`."
- "`evaluations` is the history the report reads. It's append-only."
- Point at a foreign key with `ON DELETE CASCADE`, and at the `CHECK` constraints on rollout_pct and rule_type.
- "The seed script generates 500 accounts and 60,000 evaluations. Each one is computed with the real
  evaluation rules: off, then block, then allow, then rollout bucket, then default."

## 2:30 – Report "before" snapshot (45 s)

Do this before you change anything.

Report page: Production, all flags, last 30 days.
- Read out the **total evaluations** tile.
- Point at `new-checkout`: `ON · 25%`. Point at `legacy-reports`: it's in the table.
- Open the Flag drop-down: there is no `demo-flag` yet.

"Keep these in mind. I'll change the data and come back."

## 3:15 – Requirement 1: insert, update, delete (3.5 min)

**Insert.** Flags → *New flag*.
- Key `demo-flag`, name "Demo flag". Development on at 100, Staging on at 50, Production off.
  Set Beta testers to *Always ON*. Click **Create flag**. It appears in the list with its states and rule.
- "Saving this one form wrote to three tables: one row in `flags`, three in `flag_states`, one in `flag_rules`."

**Update.** Edit `new-checkout`.
- Production rollout **25 → 60**. Set EU accounts to *Always OFF (block)*. Save.
- The list shows `ON · 60%` and the new BLOCK rule.

**Delete.** Delete `legacy-reports` and confirm. It's gone from the list.

**Validation (quick):** try to create another flag with key `new-checkout`. The unique constraint
rejects it and the form shows an error instead of crashing.

**Code walkthrough (most of the 25% is here, so go slowly):**
1. `FlagController.create` / `update`: reads the form fields, validates them, calls the service.
   Point out that `readForm` only reads environment and segment ids that exist in the database.
2. `FlagService`: "`@Transactional` makes the three-table save all-or-nothing. If inserting a rule
   fails, the flag and its states roll back too."
3. `FlagRepository`: show `insert` (`INSERT … RETURNING id`), `upsertState`
   (`INSERT … ON CONFLICT DO UPDATE`), `deleteRules` + `insertRule`, and `delete`.
   "Every value is a `?` parameter, never concatenated into the SQL string."
4. Optional: in the terminal log, show the `Executing prepared SQL statement` lines from the save.

## 6:45 – Requirement 2: report after the change, plus filters (2 min)

1. **After.** Rerun the report (Production, all flags):
   - `new-checkout` now shows `ON · 60%`.
   - `legacy-reports` is gone, and the total evaluations tile is lower, because deleting the flag
     cascade-deleted its history.
   - `demo-flag` is in the table with `OFF` and 0 evaluations, and it's now in the Flag drop-down.
2. **Filter.** Flag = `new-checkout`, Accounts in segment = Beta testers, then *Run report*.
   Point at the reason table: about 247 ALLOWED_BY_SEGMENT and 17 BLOCKED_BY_SEGMENT.
   "These 17 beta testers are also enterprise customers, and block wins over allow."
3. Narrow the date range (for example, the last 7 days) and rerun to show the date filter working.
4. Switch Environment to Development to show the environment filter: everything there is `ON · 100%`.

**Code walkthrough:** `ReportRepository`.
- `evaluationConditions`: "The filters are optional, so I build the WHERE clause from fixed SQL
  fragments. Only fixed text is concatenated. Every user value is a `:named` parameter."
- `findRows`: "flags joined to flag_states for the current config, then LEFT JOIN evaluations so a
  flag with no evaluations still appears with zero, like demo-flag. COUNT with FILTER gives the ON
  count and COUNT DISTINCT the accounts."
- `findSummary` and `findReasonBreakdown` reuse the same conditions.

## 8:30 – UI built from the database (1 min)

- `LookupRepository.findEnvironments()` / `findSegments()`: show the two queries.
- `report.html`: the `th:each` loops on the `<select>` elements. "None of these options are
  hard-coded. They come from those queries on every request."
- Proof: "That's why `demo-flag` appeared in the Flag drop-down right after I created it, and
  `legacy-reports` disappeared after I deleted it."
- The flag form does the same: one row per environment, one rule picker per segment, both from the database.

## 9:30 – Wrap (30 s)

"Next, for Stage 3: indexes on the evaluation report backed by EXPLAIN ANALYZE, isolation levels
for two admins editing the same flag, and my AI usage write-up."

---

**Known limitations you can mention (the FAQ says acknowledging minor bugs is encouraged):**
- No login. Anyone who can reach the app can edit flags.
- Editing a flag doesn't change past evaluations. The report shows current config next to history.
- Segment membership is seeded and can't be edited in the UI.
