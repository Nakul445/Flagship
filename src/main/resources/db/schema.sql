DROP TABLE IF EXISTS evaluations, flag_rules, flag_states, segment_members,
                     flags, segments, accounts, environments CASCADE;

-- ---------------------------------------------------------------------
-- Lookup tables (these feed the drop-downs in the UI)
-- ---------------------------------------------------------------------

-- Deployment environments: development, staging, production.
CREATE TABLE environments (
                              id          SERIAL       PRIMARY KEY,
                              key         VARCHAR(32)  NOT NULL UNIQUE,
                              name        VARCHAR(64)  NOT NULL,
                              sort_order  INT          NOT NULL DEFAULT 0
);

-- Customer accounts that flags are evaluated for.
CREATE TABLE accounts (
                          id            SERIAL       PRIMARY KEY,
                          external_key  VARCHAR(32)  NOT NULL UNIQUE,
                          name          VARCHAR(128) NOT NULL,
                          plan_tier     VARCHAR(16)  NOT NULL CHECK (plan_tier IN ('free', 'pro', 'enterprise')),
                          region        VARCHAR(16)  NOT NULL
);

-- Named groups of accounts, such as "beta-testers" or "enterprise-customers".
CREATE TABLE segments (
                          id           SERIAL       PRIMARY KEY,
                          key          VARCHAR(64)  NOT NULL UNIQUE,
                          name         VARCHAR(128) NOT NULL,
                          description  TEXT
);

-- Many-to-many: which accounts belong to which segment.
CREATE TABLE segment_members (
                                 segment_id  INT NOT NULL REFERENCES segments(id) ON DELETE CASCADE,
                                 account_id  INT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                                 PRIMARY KEY (segment_id, account_id)
);

-- ---------------------------------------------------------------------
-- Requirement 1: the main table and its supporting tables
-- ---------------------------------------------------------------------

-- MAIN TABLE. One row per feature flag.
CREATE TABLE flags (
                       id             SERIAL       PRIMARY KEY,
                       key            VARCHAR(64)  NOT NULL UNIQUE
                           CHECK (key ~ '^[a-z0-9][a-z0-9-]*$'),
    name           VARCHAR(128) NOT NULL,
    description    TEXT,
    default_value  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- SUPPORTING TABLE. A flag's on/off state and rollout percentage in each
-- environment. The composite primary key means one row per (flag, environment),
-- so a change in one environment can never touch another.
CREATE TABLE flag_states (
                             flag_id         INT       NOT NULL REFERENCES flags(id) ON DELETE CASCADE,
                             environment_id  INT       NOT NULL REFERENCES environments(id),
                             enabled         BOOLEAN   NOT NULL DEFAULT FALSE,
                             rollout_pct     SMALLINT  NOT NULL DEFAULT 0 CHECK (rollout_pct BETWEEN 0 AND 100),
                             PRIMARY KEY (flag_id, environment_id)
);

-- SUPPORTING TABLE. Segment targeting: always allow or always block a segment.
CREATE TABLE flag_rules (
                            flag_id     INT         NOT NULL REFERENCES flags(id)    ON DELETE CASCADE,
                            segment_id  INT         NOT NULL REFERENCES segments(id) ON DELETE CASCADE,
                            rule_type   VARCHAR(5)  NOT NULL CHECK (rule_type IN ('ALLOW', 'BLOCK')),
                            PRIMARY KEY (flag_id, segment_id)
);

-- ---------------------------------------------------------------------
-- Requirement 2: the history the report is built from
-- ---------------------------------------------------------------------

-- One row every time the service answered "is this flag on for this account?"
-- Append-only.
CREATE TABLE evaluations (
                             id              BIGSERIAL    PRIMARY KEY,
                             flag_id         INT          NOT NULL REFERENCES flags(id) ON DELETE CASCADE,
                             environment_id  INT          NOT NULL REFERENCES environments(id),
                             account_id      INT          NOT NULL REFERENCES accounts(id),
                             result          BOOLEAN      NOT NULL,
                             reason          VARCHAR(24)  NOT NULL CHECK (reason IN (
                                                                                     'FLAG_OFF', 'BLOCKED_BY_SEGMENT', 'ALLOWED_BY_SEGMENT',
                                                                                     'IN_ROLLOUT', 'NOT_IN_ROLLOUT')),
                             evaluated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Indexes beyond the automatic primary-key / UNIQUE ones are added in Stage 3,
-- with EXPLAIN ANALYZE before and after.
