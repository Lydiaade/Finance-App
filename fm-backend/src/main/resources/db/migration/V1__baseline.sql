-- The schema as Hibernate built it (ddl-auto: update) up to the year view, before Flyway took over.
-- It runs on a new database and on one Hibernate already built: every table, column and sequence is
-- created only if it's missing, and each unique and foreign key constraint is dropped and added
-- again, so an older database gains what it lacks and keeps its data. Constraint names are the
-- ones Hibernate generated, so they match databases it built.

-- Sequences (allocationSize = 1, so each id is the next value)
CREATE SEQUENCE IF NOT EXISTS account_id_sequence;
CREATE SEQUENCE IF NOT EXISTS account_balance_id_sequence;
CREATE SEQUENCE IF NOT EXISTS column_match_id_sequence;
CREATE SEQUENCE IF NOT EXISTS dismissed_transfer_pair_id_sequence;
CREATE SEQUENCE IF NOT EXISTS isa_allowance_id_sequence;
CREATE SEQUENCE IF NOT EXISTS payee_segment_rule_id_sequence;
CREATE SEQUENCE IF NOT EXISTS payee_type_rule_id_sequence;
CREATE SEQUENCE IF NOT EXISTS segment_id_sequence;
CREATE SEQUENCE IF NOT EXISTS segment_budget_id_sequence;
CREATE SEQUENCE IF NOT EXISTS segment_group_id_sequence;
CREATE SEQUENCE IF NOT EXISTS transaction_id_sequence;

-- Tables
CREATE TABLE IF NOT EXISTS bank_account (
    id integer NOT NULL PRIMARY KEY,
    account_number character varying(255),
    account_type character varying(255),
    bank_name character varying(255),
    currency character varying(3),
    current_balance numeric(38,2),
    current_balance_date date,
    is_main_bank_account boolean NOT NULL,
    name character varying(255),
    sort_code character varying(255)
);

CREATE TABLE IF NOT EXISTS account_balances (
    id integer NOT NULL PRIMARY KEY,
    balance numeric(38,2) NOT NULL,
    balance_date date NOT NULL,
    recorded_at timestamp(6) without time zone,
    account_id integer NOT NULL
);

CREATE TABLE IF NOT EXISTS app_settings (
    id integer NOT NULL PRIMARY KEY,
    carry_over_budgets boolean
);

CREATE TABLE IF NOT EXISTS column_matches (
    id integer NOT NULL PRIMARY KEY,
    account_column character varying(255),
    amount_column character varying(255),
    category_column character varying(255),
    date_column character varying(255),
    date_format character varying(255),
    money_in_column character varying(255),
    money_out_column character varying(255),
    note_column character varying(255),
    payee_column character varying(255),
    preset character varying(255),
    purchases_positive boolean NOT NULL,
    account_id integer NOT NULL
);

CREATE TABLE IF NOT EXISTS dismissed_transfer_pairs (
    id integer NOT NULL PRIMARY KEY,
    in_transaction_id integer NOT NULL,
    out_transaction_id integer NOT NULL
);

CREATE TABLE IF NOT EXISTS file_uploads (
    id bigserial NOT NULL PRIMARY KEY,
    failed_transactions integer NOT NULL,
    file_name character varying(255),
    successful_transactions integer NOT NULL,
    uploaded_at timestamp(6) without time zone,
    account_id integer
);

CREATE TABLE IF NOT EXISTS isa_allowances (
    id integer NOT NULL PRIMARY KEY,
    amount numeric(38,2) NOT NULL,
    start_year integer NOT NULL
);

CREATE TABLE IF NOT EXISTS payee_segment_rules (
    id integer NOT NULL PRIMARY KEY,
    match_type character varying(255),
    paid_to character varying(255),
    segment character varying(255),
    transfer_account_id integer
);

CREATE TABLE IF NOT EXISTS payee_type_rules (
    id integer NOT NULL PRIMARY KEY,
    paid_to character varying(255),
    type character varying(255)
);

CREATE TABLE IF NOT EXISTS segment_group (
    id integer NOT NULL PRIMARY KEY,
    name character varying(255),
    "position" integer NOT NULL
);

CREATE TABLE IF NOT EXISTS segment (
    id integer NOT NULL PRIMARY KEY,
    archived boolean,
    counts_towards_isa boolean,
    name character varying(255),
    role character varying(255),
    set_aside boolean,
    group_id integer
);

CREATE TABLE IF NOT EXISTS segment_budget (
    id integer NOT NULL PRIMARY KEY,
    entered_amount numeric(38,2),
    monthly_amount numeric(38,2),
    period character varying(255),
    start_month date,
    segment_id integer NOT NULL
);

CREATE TABLE IF NOT EXISTS transaction (
    id integer NOT NULL PRIMARY KEY,
    added_by_app boolean,
    amount numeric(38,2),
    category character varying(255),
    date date,
    memo character varying(255),
    paid_to character varying(255),
    segment character varying(255),
    type character varying(255),
    account_id integer,
    file_upload_id bigint,
    linked_transaction_id integer,
    transfer_account_id integer
);

-- Columns added to existing tables after they were first created. All of them allow nulls, so they
-- can be added to tables that already have rows.
ALTER TABLE payee_segment_rules ADD COLUMN IF NOT EXISTS match_type character varying(255);
ALTER TABLE payee_segment_rules ADD COLUMN IF NOT EXISTS transfer_account_id integer;
ALTER TABLE segment ADD COLUMN IF NOT EXISTS archived boolean;
ALTER TABLE segment ADD COLUMN IF NOT EXISTS counts_towards_isa boolean;
ALTER TABLE segment ADD COLUMN IF NOT EXISTS role character varying(255);
ALTER TABLE segment ADD COLUMN IF NOT EXISTS set_aside boolean;
ALTER TABLE segment ADD COLUMN IF NOT EXISTS group_id integer;
ALTER TABLE segment_budget ADD COLUMN IF NOT EXISTS entered_amount numeric(38,2);
ALTER TABLE segment_budget ADD COLUMN IF NOT EXISTS period character varying(255);
ALTER TABLE transaction ADD COLUMN IF NOT EXISTS added_by_app boolean;
ALTER TABLE transaction ADD COLUMN IF NOT EXISTS linked_transaction_id integer;
ALTER TABLE transaction ADD COLUMN IF NOT EXISTS transfer_account_id integer;

-- Unique constraints
ALTER TABLE column_matches DROP CONSTRAINT IF EXISTS uk_bk1r8b17kbb9r03nborlb56k7;
ALTER TABLE column_matches ADD CONSTRAINT uk_bk1r8b17kbb9r03nborlb56k7 UNIQUE (account_id);

ALTER TABLE isa_allowances DROP CONSTRAINT IF EXISTS uk_mxpel8iks81x2cd9sk8wgd6pn;
ALTER TABLE isa_allowances ADD CONSTRAINT uk_mxpel8iks81x2cd9sk8wgd6pn UNIQUE (start_year);

ALTER TABLE segment_budget DROP CONSTRAINT IF EXISTS ukp3rvvkl74kg8x4pl9ebapc9mm;
ALTER TABLE segment_budget ADD CONSTRAINT ukp3rvvkl74kg8x4pl9ebapc9mm UNIQUE (segment_id, start_month);

-- Foreign keys
ALTER TABLE account_balances DROP CONSTRAINT IF EXISTS fkooduero1sk5d30vwcyj9f009b;
ALTER TABLE account_balances ADD CONSTRAINT fkooduero1sk5d30vwcyj9f009b
    FOREIGN KEY (account_id) REFERENCES bank_account (id);

ALTER TABLE column_matches DROP CONSTRAINT IF EXISTS fkqexvrdijjqwblbumc7ceunfnr;
ALTER TABLE column_matches ADD CONSTRAINT fkqexvrdijjqwblbumc7ceunfnr
    FOREIGN KEY (account_id) REFERENCES bank_account (id);

ALTER TABLE file_uploads DROP CONSTRAINT IF EXISTS fk1qbs8qjwmolvt9ue8llvo4uhv;
ALTER TABLE file_uploads ADD CONSTRAINT fk1qbs8qjwmolvt9ue8llvo4uhv
    FOREIGN KEY (account_id) REFERENCES bank_account (id);

ALTER TABLE payee_segment_rules DROP CONSTRAINT IF EXISTS fkcvi9qpbc7lln9xga5eguqsm7h;
ALTER TABLE payee_segment_rules ADD CONSTRAINT fkcvi9qpbc7lln9xga5eguqsm7h
    FOREIGN KEY (transfer_account_id) REFERENCES bank_account (id);

ALTER TABLE segment DROP CONSTRAINT IF EXISTS fkcwp7lblp14d7ojlqt4rmllq7r;
ALTER TABLE segment ADD CONSTRAINT fkcwp7lblp14d7ojlqt4rmllq7r
    FOREIGN KEY (group_id) REFERENCES segment_group (id);

ALTER TABLE segment_budget DROP CONSTRAINT IF EXISTS fkohss3es9gea80ced38xji4e7q;
ALTER TABLE segment_budget ADD CONSTRAINT fkohss3es9gea80ced38xji4e7q
    FOREIGN KEY (segment_id) REFERENCES segment (id);

ALTER TABLE transaction DROP CONSTRAINT IF EXISTS fk39a303qtsn29mv6kksw98ob2w;
ALTER TABLE transaction ADD CONSTRAINT fk39a303qtsn29mv6kksw98ob2w
    FOREIGN KEY (account_id) REFERENCES bank_account (id);

ALTER TABLE transaction DROP CONSTRAINT IF EXISTS fkg9m5nxvglw5trjfwoywhm69qu;
ALTER TABLE transaction ADD CONSTRAINT fkg9m5nxvglw5trjfwoywhm69qu
    FOREIGN KEY (file_upload_id) REFERENCES file_uploads (id);

ALTER TABLE transaction DROP CONSTRAINT IF EXISTS fk6pin8hvb5pt1fs2e5p5cukqmu;
ALTER TABLE transaction ADD CONSTRAINT fk6pin8hvb5pt1fs2e5p5cukqmu
    FOREIGN KEY (linked_transaction_id) REFERENCES transaction (id);

ALTER TABLE transaction DROP CONSTRAINT IF EXISTS fkp0ureo1kdjp71ls4jch0fqgrx;
ALTER TABLE transaction ADD CONSTRAINT fkp0ureo1kdjp71ls4jch0fqgrx
    FOREIGN KEY (transfer_account_id) REFERENCES bank_account (id);
