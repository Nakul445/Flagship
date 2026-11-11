-- =====================================================================
-- Flagship - seed data (CS 348 Stage 2)
--
-- Run AFTER schema.sql:   psql flagship -f src/main/resources/db/data.sql
-- setseed() makes random() repeatable, so every reset produces the same data.
-- =====================================================================

SELECT setseed(0.348);

-- Environments ---------------------------------------------------------
INSERT INTO environments (key, name, sort_order) VALUES
                                                     ('development', 'Development', 1),
                                                     ('staging',     'Staging',     2),
                                                     ('production',  'Production',  3);

-- Accounts: 500 generated customers --------------------------------------
INSERT INTO accounts (external_key, name, plan_tier, region)
SELECT 'acct-' || lpad(n::text, 4, '0'),
       'Customer ' || n,
       CASE WHEN n % 10 = 0 THEN 'enterprise'
            WHEN n % 3  = 0 THEN 'pro'
            ELSE 'free' END,
       (ARRAY['us-east', 'us-west', 'eu-west', 'ap-south'])[1 + n % 4]
FROM generate_series(1, 500) AS n;

-- Segments ----------------------------------------------------------------
INSERT INTO segments (key, name, description) VALUES
                                                  ('internal-staff',       'Internal staff',       'Employee test accounts'),
                                                  ('beta-testers',         'Beta testers',         'Customers who opted into early access'),
                                                  ('enterprise-customers', 'Enterprise customers', 'Accounts on the enterprise plan'),
                                                  ('eu-accounts',          'EU accounts',          'Accounts hosted in the EU region');

INSERT INTO segment_members (segment_id, account_id)
SELECT s.id, a.id FROM segments s JOIN accounts a ON a.id <= 20
WHERE s.key = 'internal-staff';

INSERT INTO segment_members (segment_id, account_id)
SELECT s.id, a.id FROM segments s JOIN accounts a ON a.id % 7 = 0
WHERE s.key = 'beta-testers';

INSERT INTO segment_members (segment_id, account_id)
SELECT s.id, a.id FROM segments s JOIN accounts a ON a.plan_tier = 'enterprise'
WHERE s.key = 'enterprise-customers';

INSERT INTO segment_members (segment_id, account_id)
SELECT s.id, a.id FROM segments s JOIN accounts a ON a.region = 'eu-west'
WHERE s.key = 'eu-accounts';

-- Flags -------------------------------------------------------------------
INSERT INTO flags (key, name, description, default_value) VALUES
                                                              ('new-checkout',        'New checkout flow',       'Redesigned single-page checkout',             false),
                                                              ('dark-mode',           'Dark mode',               'Dark theme for the web dashboard',            false),
                                                              ('ai-reply-suggestions','AI reply suggestions',    'Suggested replies in the inbox',              false),
                                                              ('invoice-v2',          'Invoices v2',             'New invoice PDF renderer',                    false),
                                                              ('bulk-import',         'Bulk contact import',     'CSV import of up to 50k contacts',            false),
                                                              ('sms-reminders',       'SMS reminders',           'Text message appointment reminders',          false),
                                                              ('legacy-reports',      'Legacy reports',          'Old reporting page, being retired',           true),
                                                              ('gdpr-export',         'GDPR data export',        'Self-serve personal data export',             false),
                                                              ('calendar-sync',       'Calendar sync',           'Two-way Google and Outlook calendar sync',    false),
                                                              ('payments-retry',      'Smart payment retries',   'Retry failed card payments on a schedule',    false);

-- Flag states: one row per flag x environment.
-- Development is fully on, staging partly on, production partly on.
INSERT INTO flag_states (flag_id, environment_id, enabled, rollout_pct)
SELECT f.id, e.id,
       CASE e.key WHEN 'development' THEN true
                  WHEN 'staging'     THEN f.key <> 'payments-retry'
                  ELSE f.key NOT IN ('payments-retry', 'calendar-sync') END,
       CASE e.key WHEN 'development' THEN 100
                  WHEN 'staging'     THEN 50
                  ELSE (ARRAY[10, 25, 50, 75, 100])[1 + (f.id % 5)] END
FROM flags f CROSS JOIN environments e;

-- Segment rules.
INSERT INTO flag_rules (flag_id, segment_id, rule_type)
SELECT f.id, s.id, r.rule_type
FROM (VALUES
          ('new-checkout',         'internal-staff',       'ALLOW'),
          ('new-checkout',         'beta-testers',         'ALLOW'),
          ('new-checkout',         'enterprise-customers', 'BLOCK'),
          ('ai-reply-suggestions', 'beta-testers',         'ALLOW'),
          ('invoice-v2',           'enterprise-customers', 'BLOCK'),
          ('gdpr-export',          'eu-accounts',          'ALLOW'),
          ('dark-mode',            'internal-staff',       'ALLOW')
     ) AS r(flag_key, segment_key, rule_type)
JOIN flags    f ON f.key = r.flag_key
    JOIN segments s ON s.key = r.segment_key;

-- Evaluations: 60,000 synthetic evaluations over the last 30 days. -------
-- Each result is computed with the real evaluation rules, checked in order:
--   1. flag off in this environment  -> false  FLAG_OFF
--   2. account in a BLOCK segment    -> false  BLOCKED_BY_SEGMENT
--   3. account in an ALLOW segment   -> true   ALLOWED_BY_SEGMENT
--   4. hash bucket under rollout %   -> true   IN_ROLLOUT
--   5. otherwise                     -> default value, NOT_IN_ROLLOUT
WITH draws AS (
    SELECT 1 + floor(random() * (SELECT count(*) FROM flags))::int        AS flag_id,
        1 + floor(random() * (SELECT count(*) FROM environments))::int AS environment_id,
        1 + floor(random() * (SELECT count(*) FROM accounts))::int     AS account_id,
        now() - random() * interval '30 days'                          AS evaluated_at
    FROM generate_series(1, 60000)
),
     facts AS (
         SELECT d.*,
                fs.enabled,
                fs.rollout_pct,
                f.default_value,
                abs(hashtext(f.key || ':' || d.account_id)) % 100 AS bucket,
                EXISTS (SELECT 1 FROM flag_rules r JOIN segment_members m ON m.segment_id = r.segment_id
                        WHERE r.flag_id = d.flag_id AND r.rule_type = 'BLOCK'
                          AND m.account_id = d.account_id) AS blocked,
                EXISTS (SELECT 1 FROM flag_rules r JOIN segment_members m ON m.segment_id = r.segment_id
                        WHERE r.flag_id = d.flag_id AND r.rule_type = 'ALLOW'
                          AND m.account_id = d.account_id) AS allowed
         FROM draws d
                  JOIN flags f        ON f.id = d.flag_id
                  JOIN flag_states fs ON fs.flag_id = d.flag_id AND fs.environment_id = d.environment_id
     )
INSERT INTO evaluations (flag_id, environment_id, account_id, result, reason, evaluated_at)
SELECT flag_id, environment_id, account_id,
       CASE WHEN NOT enabled            THEN false
            WHEN blocked                THEN false
            WHEN allowed                THEN true
            WHEN bucket < rollout_pct   THEN true
            ELSE default_value END,
       CASE WHEN NOT enabled            THEN 'FLAG_OFF'
            WHEN blocked                THEN 'BLOCKED_BY_SEGMENT'
            WHEN allowed                THEN 'ALLOWED_BY_SEGMENT'
            WHEN bucket < rollout_pct   THEN 'IN_ROLLOUT'
            ELSE 'NOT_IN_ROLLOUT' END,
       evaluated_at
FROM facts;

ANALYZE;
