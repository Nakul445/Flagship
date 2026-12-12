DROP TABLE IF EXISTS evaluations, flag_rules, flag_states, segment_members,
                     flags, segments, accounts, environments CASCADE;

CREATE TABLE environments (
    id          SERIAL       PRIMARY KEY,
    key         VARCHAR(32)  NOT NULL UNIQUE,
    name        VARCHAR(64)  NOT NULL,
    sort_order  INT          NOT NULL DEFAULT 0
);

CREATE TABLE accounts (
    id            SERIAL       PRIMARY KEY,
    external_key  VARCHAR(32)  NOT NULL UNIQUE,
    name          VARCHAR(128) NOT NULL,
    plan_tier     VARCHAR(16)  NOT NULL CHECK (plan_tier IN ('free', 'pro', 'enterprise')),
    region        VARCHAR(16)  NOT NULL
);

CREATE TABLE segments (
    id           SERIAL       PRIMARY KEY,
    key          VARCHAR(64)  NOT NULL UNIQUE,
    name         VARCHAR(128) NOT NULL,
    description  TEXT
);

CREATE TABLE segment_members (
    segment_id  INT NOT NULL REFERENCES segments(id) ON DELETE CASCADE,
    account_id  INT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    PRIMARY KEY (segment_id, account_id)
);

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

CREATE TABLE flag_states (
    flag_id         INT       NOT NULL REFERENCES flags(id) ON DELETE CASCADE,
    environment_id  INT       NOT NULL REFERENCES environments(id),
    enabled         BOOLEAN   NOT NULL DEFAULT FALSE,
    rollout_pct     SMALLINT  NOT NULL DEFAULT 0 CHECK (rollout_pct BETWEEN 0 AND 100),
    PRIMARY KEY (flag_id, environment_id)
);

CREATE TABLE flag_rules (
    flag_id     INT         NOT NULL REFERENCES flags(id)    ON DELETE CASCADE,
    segment_id  INT         NOT NULL REFERENCES segments(id) ON DELETE CASCADE,
    rule_type   VARCHAR(5)  NOT NULL CHECK (rule_type IN ('ALLOW', 'BLOCK')),
    PRIMARY KEY (flag_id, segment_id)
);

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

CREATE INDEX idx_evaluations_flag_env_time
    ON evaluations (flag_id, environment_id, evaluated_at);

CREATE INDEX idx_evaluations_env_time
    ON evaluations (environment_id, evaluated_at);
