-- The schema of a database Hibernate built with ddl-auto: update before Flyway (taken from
-- the project's own database in December 2026, structure only), for FlywayUpgradeTest.

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: account_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.account_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: bank_account; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bank_account (
    id integer NOT NULL,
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

--
-- Name: file_uploads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.file_uploads (
    id bigint NOT NULL,
    failed_transactions integer NOT NULL,
    file_name character varying(255),
    successful_transactions integer NOT NULL,
    uploaded_at timestamp(6) without time zone,
    account_id integer
);

--
-- Name: file_uploads_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.file_uploads_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: file_uploads_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.file_uploads_id_seq OWNED BY public.file_uploads.id;

--
-- Name: payee_segment_rule_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.payee_segment_rule_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: payee_segment_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payee_segment_rules (
    id integer NOT NULL,
    paid_to character varying(255),
    segment character varying(255),
    match_type character varying(255)
);

--
-- Name: payee_type_rule_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.payee_type_rule_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: payee_type_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payee_type_rules (
    id integer NOT NULL,
    paid_to character varying(255),
    type character varying(255)
);

--
-- Name: segment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.segment (
    id integer NOT NULL,
    name character varying(255),
    group_id integer,
    archived boolean,
    role character varying(255)
);

--
-- Name: segment_budget; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.segment_budget (
    id integer NOT NULL,
    monthly_amount numeric(38,2),
    start_month date,
    segment_id integer NOT NULL
);

--
-- Name: segment_budget_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.segment_budget_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: segment_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.segment_group (
    id integer NOT NULL,
    name character varying(255),
    "position" integer NOT NULL
);

--
-- Name: segment_group_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.segment_group_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: segment_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.segment_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: transaction; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.transaction (
    id integer NOT NULL,
    amount numeric(38,2),
    category character varying(255),
    date date,
    memo character varying(255),
    paid_to character varying(255),
    segment character varying(255),
    account_id integer,
    file_upload_id bigint,
    type character varying(255)
);

--
-- Name: transaction_id_sequence; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.transaction_id_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: file_uploads id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.file_uploads ALTER COLUMN id SET DEFAULT nextval('public.file_uploads_id_seq'::regclass);

--
-- Name: bank_account bank_account_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_account
    ADD CONSTRAINT bank_account_pkey PRIMARY KEY (id);

--
-- Name: file_uploads file_uploads_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.file_uploads
    ADD CONSTRAINT file_uploads_pkey PRIMARY KEY (id);

--
-- Name: payee_segment_rules payee_segment_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payee_segment_rules
    ADD CONSTRAINT payee_segment_rules_pkey PRIMARY KEY (id);

--
-- Name: payee_type_rules payee_type_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payee_type_rules
    ADD CONSTRAINT payee_type_rules_pkey PRIMARY KEY (id);

--
-- Name: segment_budget segment_budget_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment_budget
    ADD CONSTRAINT segment_budget_pkey PRIMARY KEY (id);

--
-- Name: segment_group segment_group_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment_group
    ADD CONSTRAINT segment_group_pkey PRIMARY KEY (id);

--
-- Name: segment segment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment
    ADD CONSTRAINT segment_pkey PRIMARY KEY (id);

--
-- Name: transaction transaction_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction
    ADD CONSTRAINT transaction_pkey PRIMARY KEY (id);

--
-- Name: segment_budget ukp3rvvkl74kg8x4pl9ebapc9mm; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment_budget
    ADD CONSTRAINT ukp3rvvkl74kg8x4pl9ebapc9mm UNIQUE (segment_id, start_month);

--
-- Name: file_uploads fk1qbs8qjwmolvt9ue8llvo4uhv; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.file_uploads
    ADD CONSTRAINT fk1qbs8qjwmolvt9ue8llvo4uhv FOREIGN KEY (account_id) REFERENCES public.bank_account(id);

--
-- Name: transaction fk39a303qtsn29mv6kksw98ob2w; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction
    ADD CONSTRAINT fk39a303qtsn29mv6kksw98ob2w FOREIGN KEY (account_id) REFERENCES public.bank_account(id);

--
-- Name: segment fkcwp7lblp14d7ojlqt4rmllq7r; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment
    ADD CONSTRAINT fkcwp7lblp14d7ojlqt4rmllq7r FOREIGN KEY (group_id) REFERENCES public.segment_group(id);

--
-- Name: transaction fkg9m5nxvglw5trjfwoywhm69qu; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction
    ADD CONSTRAINT fkg9m5nxvglw5trjfwoywhm69qu FOREIGN KEY (file_upload_id) REFERENCES public.file_uploads(id);

--
-- Name: segment_budget fkohss3es9gea80ced38xji4e7q; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.segment_budget
    ADD CONSTRAINT fkohss3es9gea80ced38xji4e7q FOREIGN KEY (segment_id) REFERENCES public.segment(id);

--
--

