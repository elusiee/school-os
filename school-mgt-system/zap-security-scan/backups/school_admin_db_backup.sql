--
-- PostgreSQL database dump
--

\restrict C9H5qVke0iFBq96ApHly5ZNn4E2TE2IcGaSymj17be4Kcyf8D844GDxSyZGW5v9

-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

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
-- Name: pgcrypto; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA public;


--
-- Name: EXTENSION pgcrypto; Type: COMMENT; Schema: -; Owner: 
--

COMMENT ON EXTENSION pgcrypto IS 'cryptographic functions';


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: feature_flags; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.feature_flags (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    feature_key character varying(150) NOT NULL,
    description text,
    enabled boolean DEFAULT false NOT NULL,
    rollout_percentage integer DEFAULT 100 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_feature_rollout_percentage CHECK (((rollout_percentage >= 0) AND (rollout_percentage <= 100)))
);


ALTER TABLE public.feature_flags OWNER TO postgres;

--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE public.flyway_schema_history OWNER TO postgres;

--
-- Name: payments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.payments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    subscription_id uuid,
    amount numeric(15,2) NOT NULL,
    currency character varying(10) DEFAULT 'NGN'::character varying NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    provider character varying(50),
    provider_reference character varying(255),
    payment_method character varying(50),
    paid_at timestamp with time zone,
    metadata jsonb,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_payment_amount CHECK ((amount >= (0)::numeric)),
    CONSTRAINT chk_payment_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SUCCESS'::character varying, 'FAILED'::character varying, 'CANCELLED'::character varying, 'REFUNDED'::character varying])::text[])))
);


ALTER TABLE public.payments OWNER TO postgres;

--
-- Name: plans; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.plans (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(100) NOT NULL,
    code character varying(100) NOT NULL,
    description text,
    price numeric(15,2) DEFAULT 0 NOT NULL,
    currency character varying(10) DEFAULT 'NGN'::character varying NOT NULL,
    billing_interval character varying(30) DEFAULT 'MONTHLY'::character varying NOT NULL,
    max_users integer,
    max_branches integer,
    max_students integer,
    storage_limit_mb bigint,
    ai_credits integer,
    is_active boolean DEFAULT true NOT NULL,
    is_public boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_plan_billing_interval CHECK (((billing_interval)::text = ANY ((ARRAY['MONTHLY'::character varying, 'YEARLY'::character varying, 'LIFETIME'::character varying, 'CUSTOM'::character varying])::text[]))),
    CONSTRAINT chk_plan_price CHECK ((price >= (0)::numeric))
);


ALTER TABLE public.plans OWNER TO postgres;

--
-- Name: platform_admin_notifications; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admin_notifications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    target_admin_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    message text NOT NULL,
    audience_scope character varying(50) NOT NULL,
    is_read boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_admin_notifications OWNER TO postgres;

--
-- Name: platform_admin_roles; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admin_roles (
    admin_id uuid NOT NULL,
    role_id uuid NOT NULL
);


ALTER TABLE public.platform_admin_roles OWNER TO postgres;

--
-- Name: platform_admin_two_factor_auth; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admin_two_factor_auth (
    admin_id uuid NOT NULL,
    secret_ciphertext text,
    pending_secret_ciphertext text,
    pending_expires_at timestamp with time zone,
    enabled boolean DEFAULT false NOT NULL,
    last_accepted_time_step bigint,
    enabled_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_admin_two_factor_auth OWNER TO postgres;

--
-- Name: platform_admin_two_factor_challenges; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admin_two_factor_challenges (
    id uuid NOT NULL,
    admin_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    purpose character varying(20) NOT NULL,
    domain character varying(20) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    attempts integer DEFAULT 0 NOT NULL
);


ALTER TABLE public.platform_admin_two_factor_challenges OWNER TO postgres;

--
-- Name: platform_admin_two_factor_recovery_codes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admin_two_factor_recovery_codes (
    id uuid NOT NULL,
    admin_id uuid NOT NULL,
    code_hash character varying(64) NOT NULL,
    salt character varying(64) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    consumed_at timestamp with time zone
);


ALTER TABLE public.platform_admin_two_factor_recovery_codes OWNER TO postgres;

--
-- Name: platform_admins; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_admins (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(255) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    last_login_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_platform_admin_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'DISABLED'::character varying])::text[])))
);


ALTER TABLE public.platform_admins OWNER TO postgres;

--
-- Name: platform_audit_logs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_audit_logs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    admin_id uuid,
    organization_id uuid,
    target_user_id uuid,
    action character varying(150) NOT NULL,
    resource_type character varying(100),
    resource_id uuid,
    description text,
    ip_address character varying(45),
    user_agent text,
    success boolean DEFAULT true NOT NULL,
    metadata jsonb,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_audit_logs OWNER TO postgres;

--
-- Name: platform_jobs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_jobs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    job_type character varying(100) NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    organization_id uuid,
    attempts integer DEFAULT 0 NOT NULL,
    max_attempts integer DEFAULT 3 NOT NULL,
    payload jsonb,
    error_message text,
    started_at timestamp with time zone,
    completed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_platform_job_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'RUNNING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying, 'CANCELLED'::character varying, 'DEAD_LETTER'::character varying])::text[])))
);


ALTER TABLE public.platform_jobs OWNER TO postgres;

--
-- Name: platform_password_reset_tokens; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_password_reset_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    token character varying(500) NOT NULL,
    admin_id uuid NOT NULL,
    expiry_date timestamp with time zone NOT NULL
);


ALTER TABLE public.platform_password_reset_tokens OWNER TO postgres;

--
-- Name: platform_permissions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_permissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(150) NOT NULL,
    description text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_permissions OWNER TO postgres;

--
-- Name: platform_refresh_tokens; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_refresh_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    admin_id uuid NOT NULL,
    token_hash character varying(512) NOT NULL,
    device_info character varying(255),
    issued_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone
);


ALTER TABLE public.platform_refresh_tokens OWNER TO postgres;

--
-- Name: platform_role_permissions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_role_permissions (
    role_id uuid NOT NULL,
    permission_id uuid NOT NULL
);


ALTER TABLE public.platform_role_permissions OWNER TO postgres;

--
-- Name: platform_roles; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(100) NOT NULL,
    code character varying(100) NOT NULL,
    description text,
    is_system_role boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_roles OWNER TO postgres;

--
-- Name: platform_settings; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.platform_settings (
    setting_key character varying(150) NOT NULL,
    setting_value text,
    description text,
    is_sensitive boolean DEFAULT false NOT NULL,
    updated_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.platform_settings OWNER TO postgres;

--
-- Name: subscriptions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.subscriptions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    plan_id uuid NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    start_date timestamp with time zone NOT NULL,
    end_date timestamp with time zone,
    auto_renew boolean DEFAULT true NOT NULL,
    external_subscription_id character varying(255),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_subscription_dates CHECK (((end_date IS NULL) OR (end_date >= start_date))),
    CONSTRAINT chk_subscription_status CHECK (((status)::text = ANY ((ARRAY['TRIAL'::character varying, 'ACTIVE'::character varying, 'PAST_DUE'::character varying, 'SUSPENDED'::character varying, 'CANCELLED'::character varying, 'EXPIRED'::character varying])::text[])))
);


ALTER TABLE public.subscriptions OWNER TO postgres;

--
-- Name: tenant_exports; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.tenant_exports (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    organization_slug character varying(120) NOT NULL,
    organization_name character varying(255) NOT NULL,
    kind character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    requested_by_kind character varying(20) NOT NULL,
    requested_by_id uuid,
    requested_by_email character varying(255),
    file_name character varying(255),
    storage_path character varying(500),
    size_bytes bigint,
    sha256 character varying(64),
    encrypted boolean DEFAULT false NOT NULL,
    format_version integer DEFAULT 1 NOT NULL,
    table_counts jsonb,
    failure_reason character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    started_at timestamp with time zone,
    ready_at timestamp with time zone,
    expires_at timestamp with time zone,
    downloaded_at timestamp with time zone,
    download_count integer DEFAULT 0 NOT NULL,
    CONSTRAINT ck_tenant_exports_kind CHECK (((kind)::text = ANY ((ARRAY['OWNER'::character varying, 'ADMIN'::character varying, 'PRE_PURGE'::character varying])::text[]))),
    CONSTRAINT ck_tenant_exports_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'RUNNING'::character varying, 'READY'::character varying, 'FAILED'::character varying, 'EXPIRED'::character varying])::text[])))
);


ALTER TABLE public.tenant_exports OWNER TO postgres;

--
-- Name: tenant_tombstones; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.tenant_tombstones (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    slug character varying(120) NOT NULL,
    name character varying(255) NOT NULL,
    requested_by_kind character varying(20) NOT NULL,
    requested_by_id uuid,
    requested_by_email character varying(255),
    reason character varying(500),
    requested_at timestamp with time zone NOT NULL,
    purged_at timestamp with time zone,
    archive_export_id uuid,
    slug_reserved_until timestamp with time zone NOT NULL,
    restored_at timestamp with time zone,
    restored_organization_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.tenant_tombstones OWNER TO postgres;

--
-- Data for Name: feature_flags; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.feature_flags (id, feature_key, description, enabled, rollout_percentage, created_at, updated_at) FROM stdin;
83deb3b5-7de4-4630-a46a-5dc855836f00	RECAPTCHA_ENABLED	Toggle Google reCAPTCHA on public school forms (login, register, password reset)	f	100	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
\.


--
-- Data for Name: flyway_schema_history; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	1	init schema	SQL	V1__init_schema.sql	2039037100	postgres	2026-10-08 14:53:39.323508	541	t
2	2	change ip address to varchar	SQL	V2__change_ip_address_to_varchar.sql	-659406476	postgres	2026-10-08 18:21:54.788174	162	t
3	3	create platform refresh token table	SQL	V3__create_platform_refresh_token_table.sql	596457361	postgres	2026-10-10 10:52:27.235224	232	t
4	4	create password reset token	SQL	V4__create_password_reset_token.sql	617013012	postgres	2026-10-10 14:52:51.135768	162	t
6	6	support ticketing permissions	SQL	V6__support_ticketing_permissions.sql	-1888618334	postgres	2026-10-30 09:25:45.982128	27	t
7	7	remove seeded payment credentials	SQL	V7__remove_seeded_payment_credentials.sql	-1473571045	postgres	2026-11-02 14:45:03.931435	14	t
8	8	add notification management permission	SQL	V8__add_notification_management_permission.sql	-825604629	postgres	2026-11-02 14:45:03.962488	31	t
9	9	add admin authentication permissions	SQL	V9__add_admin_authentication_permissions.sql	1589146647	postgres	2026-11-02 14:45:04.005408	5	t
10	10	legal admin	SQL	V10__legal_admin.sql	-318542485	postgres	2026-11-02 14:45:04.022117	6	t
11	5	seed feature flags	SQL	V5__seed_feature_flags.sql	-698338490	postgres	2026-11-12 14:57:49.314922	36	t
12	11	two factor authentication	SQL	V11__two_factor_authentication.sql	-1322782484	postgres	2026-11-18 01:47:39.607529	335	t
13	12	tenant lifecycle control plane	SQL	V12__tenant_lifecycle_control_plane.sql	1244068369	postgres	2026-11-19 17:03:36.820151	398	t
14	13	platform admin notifications	SQL	V13__platform_admin_notifications.sql	252725064	postgres	2026-11-21 16:22:19.6362	22	t
\.


--
-- Data for Name: payments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.payments (id, organization_id, subscription_id, amount, currency, status, provider, provider_reference, payment_method, paid_at, metadata, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: plans; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.plans (id, name, code, description, price, currency, billing_interval, max_users, max_branches, max_students, storage_limit_mb, ai_credits, is_active, is_public, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: platform_admin_notifications; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_notifications (id, target_admin_id, title, message, audience_scope, is_read, created_at) FROM stdin;
167b3db4-b16f-4fe1-98fd-1c688a770ce6	22222222-2222-2222-2222-222222222222	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	ALL_TENANTS	f	2026-11-21 17:07:21.579696+01
78349506-1db8-4949-a7bd-a04575dcf7ae	11111111-1111-1111-1111-111111111111	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	ALL_TENANTS	f	2026-11-21 17:07:21.581694+01
\.


--
-- Data for Name: platform_admin_roles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_roles (admin_id, role_id) FROM stdin;
11111111-1111-1111-1111-111111111111	bfd402f4-fb37-49e1-a4ad-f535f7e37ef6
11111111-1111-1111-1111-111111111111	aaaaaaaa-0000-0000-0000-000000000004
11111111-1111-1111-1111-111111111111	aaaaaaaa-0000-0000-0000-000000000005
22222222-2222-2222-2222-222222222222	aaaaaaaa-0000-0000-0000-000000000003
33333333-3333-3333-3333-333333333333	aaaaaaaa-0000-0000-0000-000000000004
\.


--
-- Data for Name: platform_admin_two_factor_auth; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_two_factor_auth (admin_id, secret_ciphertext, pending_secret_ciphertext, pending_expires_at, enabled, last_accepted_time_step, enabled_at, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: platform_admin_two_factor_challenges; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_two_factor_challenges (id, admin_id, token_hash, purpose, domain, created_at, expires_at, consumed_at, attempts) FROM stdin;
\.


--
-- Data for Name: platform_admin_two_factor_recovery_codes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_two_factor_recovery_codes (id, admin_id, code_hash, salt, created_at, consumed_at) FROM stdin;
\.


--
-- Data for Name: platform_admins; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admins (id, email, password_hash, first_name, last_name, status, last_login_at, created_at, updated_at) FROM stdin;
22222222-2222-2222-2222-222222222222	ops.admin@empuci.dev	$2b$10$F8WOoU/s/O7hNvxSqO85Ce.bGLAuh3HIVV4PhcztuHITfULexSRzO	Chinedu	Okafor	ACTIVE	2026-10-08 22:19:24.66538+01	2026-10-09 22:19:24.66538+01	2026-10-09 22:19:24.66538+01
33333333-3333-3333-3333-333333333333	support.admin@empuci.dev	$2b$10$F8WOoU/s/O7hNvxSqO85Ce.bGLAuh3HIVV4PhcztuHITfULexSRzO	Fatima	Yusuf	SUSPENDED	\N	2026-10-09 22:19:24.66538+01	2026-10-09 22:19:24.66538+01
11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	$2a$10$VSDT5phG1eL6ePV7coZWcuRINZklqhpw94HDi4oo6pVq46DkNgoDy	Amina	Bello	ACTIVE	2026-11-19 17:54:57.810748+01	2026-10-09 22:19:24.66538+01	2026-11-19 17:54:57.827755+01
\.


--
-- Data for Name: platform_audit_logs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_audit_logs (id, admin_id, organization_id, target_user_id, action, resource_type, resource_id, description, ip_address, user_agent, success, metadata, created_at) FROM stdin;
738d6e95-9297-436e-8938-236485e5c814	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	t	{"tokenType": "impersonation"}	2026-11-17 16:41:50.295285+01
3521dc13-86c4-4ded-a24c-46c5a3a20ce6	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 16:43:46.775225+01
bb1b6a71-ad1d-40cd-b7e8-0fcb6ed9a575	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000103	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000002	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 16:45:06.416599+01
807e0036-7023-40f0-8e24-dade5d65640f	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 17:11:59.411853+01
92f107e4-0054-4158-a96f-72752e36f22f	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 17:12:32.356576+01
af7e7bbf-09ad-4507-961d-248fd4a322c4	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 17:28:44.140942+01
f9798da1-fd32-4e82-bdc2-6e75bf44a39c	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000103	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000002	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 17:41:38.52549+01
094a28a9-31db-40af-b593-603be090b094	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000006	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 17:55:18.144816+01
40c341b7-57b4-4bb7-bcba-0a9dd676cc47	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	t	{"tokenType": "impersonation"}	2026-11-17 18:33:52.563899+01
9641ebad-6e45-4784-8465-1cc7c32205e4	11111111-1111-1111-1111-111111111111	5d341369-4db2-4715-b320-af88032b233b	\N	TENANT_EXPORT_REQUESTED	ORGANIZATION	5d341369-4db2-4715-b320-af88032b233b	Platform administrator requested a complete data export	\N	\N	t	{"exportId": "edaabb3d-7b53-4a96-a4b3-c3c8b2d1ee7a"}	2026-11-19 18:16:28.767378+01
93ca3954-702b-4f1b-bc5a-4fb7ebfc24df	11111111-1111-1111-1111-111111111111	5d341369-4db2-4715-b320-af88032b233b	\N	TENANT_EXPORT_DOWNLOADED	ORGANIZATION	5d341369-4db2-4715-b320-af88032b233b	Platform export archive downloaded	\N	\N	t	{"exportId": "edaabb3d-7b53-4a96-a4b3-c3c8b2d1ee7a"}	2026-11-19 18:19:52.119745+01
4f7779ec-a81b-4a20-b3f1-798416f8a519	11111111-1111-1111-1111-111111111111	5d341369-4db2-4715-b320-af88032b233b	\N	TENANT_EXPORT_REQUESTED	ORGANIZATION	5d341369-4db2-4715-b320-af88032b233b	Platform administrator requested a complete data export	\N	\N	t	{"exportId": "6aa413af-6e23-498b-8fc4-4c39cb56de15"}	2026-11-19 18:20:39.571535+01
aa5bb6df-dcb6-4267-aa85-78983a958bb2	\N	\N	\N	PLATFORM_BROADCAST_DISPATCH	ALL_TENANTS	\N	Broadcast executed: 'TEST NOTIFICATION FROM THE CREATOR'. Routed to 25 emails and 19 phone configurations.	\N	\N	t	\N	2026-11-21 14:10:46.892954+01
2bc60905-dc26-4403-baa2-7f9d8b4501da	\N	\N	\N	PLATFORM_BROADCAST_DISPATCH	ALL_TENANTS	\N	Broadcast executed: 'YELLO WORLD'. Routed to 25 emails and 19 phone configurations.	\N	\N	t	\N	2026-11-21 14:17:35.570589+01
3e03f4e6-5207-43b9-a8ea-c6fbbf1fb2f3	\N	\N	\N	PLATFORM_BROADCAST_DISPATCH	ALL_TENANTS	\N	Broadcast executed: 'TEST NOTIFICATION FROM THE CREATOR'. Routed to 25 emails and 19 phone configurations.	\N	\N	t	\N	2026-11-21 17:07:21.590216+01
\.


--
-- Data for Name: platform_jobs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_jobs (id, job_type, status, organization_id, attempts, max_attempts, payload, error_message, started_at, completed_at, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: platform_password_reset_tokens; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_password_reset_tokens (id, token, admin_id, expiry_date) FROM stdin;
1a016a8d-5093-419c-8c7d-be8b2244cdc7	c01d46de-ddc5-464b-b640-1722cc404c2b-4cd58aee-5514-4e03-ba58-9764763b8147	11111111-1111-1111-1111-111111111111	2026-11-19 17:37:47.87334+01
\.


--
-- Data for Name: platform_permissions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_permissions (id, code, description, created_at) FROM stdin;
547224a4-b2f6-4f9b-aa58-7695bcd8a3b8	DASHBOARD_VIEW	View platform dashboard	2026-10-08 14:53:39.408633+01
6a955c76-d8c1-4839-b83f-e94650a638e4	ORGANIZATION_VIEW	View organizations	2026-10-08 14:53:39.408633+01
81ce31ad-47cc-4e39-84f2-b6088514c18e	ORGANIZATION_MANAGE	Manage organizations	2026-10-08 14:53:39.408633+01
b5af29e9-f34f-49dc-8d7a-608284b9800a	ORGANIZATION_SUSPEND	Suspend organizations	2026-10-08 14:53:39.408633+01
69a2f960-5287-4789-aa80-f39c5a31b9cb	USER_VIEW	View school users	2026-10-08 14:53:39.408633+01
bdabb44c-97b9-4f82-84fa-99d1424f6ec2	USER_MANAGE	Manage school users	2026-10-08 14:53:39.408633+01
3863a04a-197b-4097-a9c0-bcc3b988721c	PLAN_VIEW	View subscription plans	2026-10-08 14:53:39.408633+01
a7c5dc5b-d40f-4436-96c4-297d2d83b454	PLAN_MANAGE	Manage subscription plans	2026-10-08 14:53:39.408633+01
c13e35a1-4065-4fea-989a-2d137bdd8e20	SUBSCRIPTION_VIEW	View subscriptions	2026-10-08 14:53:39.408633+01
eb23e9e3-7aa7-4be2-a0ed-01ca74d96bbc	SUBSCRIPTION_MANAGE	Manage subscriptions	2026-10-08 14:53:39.408633+01
73156e54-9287-4018-a04f-de77c7924d5b	PAYMENT_VIEW	View payments	2026-10-08 14:53:39.408633+01
cca40789-f305-44fe-a5a3-9d45d476d936	PAYMENT_MANAGE	Manage payments	2026-10-08 14:53:39.408633+01
00a68f21-2391-4e44-9569-65026d687075	USAGE_VIEW	View platform usage	2026-10-08 14:53:39.408633+01
01701df7-b64d-4791-a30d-8364dc9831dc	JOB_VIEW	View platform jobs	2026-10-08 14:53:39.408633+01
64702fa9-7d9b-453e-bb54-32631588b7d9	JOB_MANAGE	Manage platform jobs	2026-10-08 14:53:39.408633+01
b4997fe8-fe4f-4567-9bea-bf8a710ac705	AUDIT_LOG_VIEW	View audit logs	2026-10-08 14:53:39.408633+01
0b9f1c90-f403-4089-9587-cd32ed9e639f	FEATURE_FLAG_VIEW	View feature flags	2026-10-08 14:53:39.408633+01
764f692c-f8d3-489c-a412-7ff2500e7c71	FEATURE_FLAG_MANAGE	Manage feature flags	2026-10-08 14:53:39.408633+01
e0c1dabd-6c30-47e2-89dd-994e3575feca	ADMIN_VIEW	View platform administrators	2026-10-08 14:53:39.408633+01
7fbe6f0f-3d6d-4c38-821e-0b4175f9923e	ADMIN_MANAGE	Manage platform administrators	2026-10-08 14:53:39.408633+01
3b55843c-da45-4e91-b7f8-e027dc9e11cb	SYSTEM_VIEW	View system information	2026-10-08 14:53:39.408633+01
881470a5-d334-494c-b2a4-e017e0c62a5e	IMPERSONATION_USE	Impersonate school users	2026-10-08 14:53:39.408633+01
209fbd39-d868-49d4-aed0-dd04e8d3a08b	PLATFORM_SUPPORT_VIEW	View support tickets across all organizations, their history and attachments	2026-10-30 09:25:45.989106+01
24a2468e-bf87-4083-a58e-424b6fafbd79	PLATFORM_SUPPORT_REPLY	Reply publicly to support tickets and add internal notes	2026-10-30 09:25:45.989106+01
76fc2523-8e5c-4353-8b74-c1489488d800	PLATFORM_SUPPORT_ASSIGN	Assign and reassign support tickets to platform support agents	2026-10-30 09:25:45.989106+01
f1444921-97c4-420b-8692-145405ae5b3e	PLATFORM_SUPPORT_MANAGE	Change support ticket status and priority	2026-10-30 09:25:45.989106+01
4db397b3-beb3-4c66-b585-2920d26f6629	NOTIFICATION_MANAGE	Send platform-wide notification broadcasts	2026-11-02 14:45:03.968548+01
4ebfd9be-0ce7-4af3-b4fd-078c213051cf	ADMIN_SESSION_REVOKE	Revoke a platform administrator session	2026-11-02 14:45:04.011916+01
e8569b3a-1d9c-4271-94d9-2c4f99a6388d	ADMIN_PASSWORD_CHANGE	Change a platform administrator password	2026-11-02 14:45:04.011916+01
bc86840b-ac6e-4134-afdc-41ba58729315	ADMIN_PROFILE_VIEW	View the current platform administrator profile	2026-11-02 14:45:04.011916+01
62ace03c-4276-4f5a-9acf-ee6e3c97bdac	SYSTEM_MANAGE	Manage platform system settings	2026-11-02 14:45:04.011916+01
d12210e7-0ce8-4aac-9405-364124cc862e	PLATFORM_LEGAL_VIEW	View legal documents, versions, settings and school acceptances	2026-11-02 14:45:04.027118+01
94fd58b6-e684-471b-b300-58976a625aaa	PLATFORM_LEGAL_MANAGE	Create legal documents and draft versions; edit the legal settings	2026-11-02 14:45:04.027118+01
199e9de3-98cb-4aa3-a265-afa36f58122d	PLATFORM_LEGAL_PUBLISH	Publish a legal document version (makes it live and binding)	2026-11-02 14:45:04.027118+01
454428b8-acf1-48ea-916b-f2e8034de91a	PLATFORM_PRIVACY_MANAGE	View and handle data-subject requests (access, correction, deletion ...)	2026-11-02 14:45:04.027118+01
31e494dd-5414-4dd4-a252-8907dc4c3d90	ORGANIZATION_EXPORT	Create and download a complete archive of one school's data	2026-11-19 17:03:36.837152+01
3eae0316-96c8-4461-a6d7-9c9d93813d1e	ORGANIZATION_DELETE	Schedule a school and all of its data for permanent deletion	2026-11-19 17:03:36.837152+01
46ff8d9c-cfa6-4aaf-8800-ce79928d2c1d	ORGANIZATION_RESTORE	Cancel a scheduled deletion, or restore a school from an archive	2026-11-19 17:03:36.837152+01
dfa42166-6065-4b55-b37c-82102ceb5ba5	ORGANIZATION_PURGE	Wipe a scheduled school immediately, skipping the remaining grace period	2026-11-19 17:03:36.837152+01
\.


--
-- Data for Name: platform_refresh_tokens; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_refresh_tokens (id, admin_id, token_hash, device_info, issued_at, expires_at, revoked_at) FROM stdin;
f8c02205-3825-4c56-8191-78954643def5	11111111-1111-1111-1111-111111111111	pFyn2fkGsde63xZaeTRHFi3Pc0dOrl1RS2tRLFhB5nc=		2026-10-10 12:19:25.356957+01	2026-10-17 12:19:25+01	2026-10-10 12:28:27.083856+01
36f5e17b-929a-43fa-94f7-f9c542210ce2	11111111-1111-1111-1111-111111111111	9/ZBvPqRWJQrpAJFqedObqDomMyOAeAzf1aIkPI1bWs=	postman	2026-10-10 14:57:29.094162+01	2026-10-17 14:57:29+01	2026-10-10 14:58:25.510561+01
9dda12f5-756a-46af-8d40-0a14a0b9e0ed	11111111-1111-1111-1111-111111111111	VC8LdglReNVv4fKBSDHW/D9E34vcEu0amLZoQ6kLovk=	postman	2026-10-10 15:02:22.658876+01	2026-10-17 15:02:22+01	\N
162d1c04-bee0-4468-8386-7fdaac8c7a56	11111111-1111-1111-1111-111111111111	iR04Pc6Y4JWr/2UJ2utVlt7cpGuXHR7p3lbnXym8Gjs=	postman	2026-10-10 15:35:42.725218+01	2026-10-17 15:35:42+01	\N
586302fd-697b-4031-9a5e-738b829e89ef	11111111-1111-1111-1111-111111111111	UxteRFcwX4IWadh6aUJh6RyFkvUL9tzGL04L2dyVMZM=	postman	2026-10-10 16:03:50.562503+01	2026-10-17 16:03:50+01	\N
6eb6d5f4-5b5b-4032-8239-f324a0163039	11111111-1111-1111-1111-111111111111	WCG9kGQnyHYMvg7z67TNxZ+/9CeLb2dTtjt5csXOqtU=	postman	2026-10-10 16:30:11.714531+01	2026-10-17 16:30:11+01	\N
1afe344c-b3bb-4d43-a69a-3ef92e7045ac	11111111-1111-1111-1111-111111111111	87H4QVZFth41YXYb6ssGrWc8mTa9ISAIGUUbgOU1/po=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36	2026-10-11 17:35:00.56893+01	2026-10-18 17:35:00+01	2026-10-11 17:44:41.612847+01
595cccc3-82ac-476d-b039-0520838664f0	11111111-1111-1111-1111-111111111111	82QW2zX30cuhnrzQ33ExKSwHHs4zzRoX4TYFx2fEEe4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-07 18:55:00.216432+01	2026-11-14 18:55:00+01	\N
f372d2a0-a79f-41be-adb8-48d41346a5e2	11111111-1111-1111-1111-111111111111	Cp5gfQSOHPn2dTuJOwG+pvqczX1hRVuUacOTQyEwQIc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-07 18:56:10.848805+01	2026-11-14 18:56:10+01	\N
728688e5-001a-42db-bb1b-648e29882351	11111111-1111-1111-1111-111111111111	iKhuuS/tkrTLWKGX0hsW+x+y8DpaUwlI8eK9WDFwmtY=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-14 14:34:04.502888+01	2026-11-21 14:34:04+01	\N
b0bda537-cbff-4c12-94a1-9df91f799971	11111111-1111-1111-1111-111111111111	CPmaI02TOUSOPpZ9J1dzdG8MjmaGQvGlwwSaP3ohZAA=	school-mgt-zap-scan/1.0	2026-11-14 15:49:13.792868+01	2026-11-21 15:49:13+01	\N
78190306-d666-4699-9dff-671ceefa1c4b	11111111-1111-1111-1111-111111111111	JSYcvBpOwiUat9el2A5Rqp02Ri4yeuK1gu3zSA3SxwQ=	school-mgt-zap-scan/1.0	2026-11-14 16:12:43.41405+01	2026-11-21 16:12:43+01	\N
899c9fa8-e37e-48a3-a324-01a4973cbe57	11111111-1111-1111-1111-111111111111	YP+Nm4iMGi8uOdKACPgg2ipnvBcX5XA0c6VSvEdcikE=	school-mgt-zap-scan/1.0	2026-11-14 16:44:24.912473+01	2026-11-21 16:44:24+01	\N
706b934f-beb0-4388-8376-278beeb4002d	11111111-1111-1111-1111-111111111111	550ePdcHNk0mLLaTCZTnLw6vz+d4jJOREpxo1ANQBOI=	school-mgt-zap-scan/1.0	2026-11-14 18:43:55.116794+01	2026-11-21 18:43:55+01	\N
080215f2-de85-4942-9077-ce5bc8065c80	11111111-1111-1111-1111-111111111111	Y5NaCnK033jo6ywUzGk+6u91jwceW4mZ4dFyBeJ9akw=	school-mgt-zap-scan/1.0	2026-11-14 19:16:22.59089+01	2026-11-21 19:16:22+01	\N
d2e9b792-564a-4f0c-95da-22b4d8cd30a7	11111111-1111-1111-1111-111111111111	lVthp1HLOQX+8Dydrely1pmohcmEc0iltjpwitOZg7Y=	school-mgt-zap-scan/1.0	2026-11-14 20:19:41.665881+01	2026-11-21 20:19:41+01	\N
667a0a2e-4d7f-41de-836d-94cc89ac0ac5	11111111-1111-1111-1111-111111111111	P4uBUS+hKjHCMTMKUwwjzFGp7vh6R/MQuCkIGkNCMQ4=	school-mgt-zap-scan/1.0	2026-11-15 12:25:32.56675+01	2026-11-22 12:25:32+01	\N
91847f9f-f2c0-4039-be80-905059e9b95d	11111111-1111-1111-1111-111111111111	uhaCoQa707JTyDXCweAKveY7nvJ0erqwc1LGvW/Zufk=	school-mgt-zap-scan/1.0	2026-11-15 14:09:18.286975+01	2026-11-22 14:09:18+01	\N
237ae7c7-5db4-4116-b926-195c14eaa5c5	11111111-1111-1111-1111-111111111111	xiNou/CbvGqgYySpti/HpOtLqDbCeaEtx5CEiSR6QjI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-14 14:34:12.593375+01	2026-11-21 14:34:12+01	2026-11-17 13:26:14.981053+01
a66e2173-851f-4ee5-b470-2fe32401496c	11111111-1111-1111-1111-111111111111	oxl/Gw+f7odjcdDj2P0LxfXYhcYy4wiXgb4ReuL/+C0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 13:26:18.075551+01	2026-11-24 13:26:18+01	\N
dd46ac82-4f71-4fb6-be91-0f72add03de4	11111111-1111-1111-1111-111111111111	SsOzdG0d4sGI8pSmb7lBY1ppEKzepatZuu1eac/6Xfc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 13:26:31.644696+01	2026-11-24 13:26:31+01	2026-11-17 14:09:17.218447+01
da0b3004-2fe7-47f8-bc4b-74c1abffb2d9	11111111-1111-1111-1111-111111111111	5qQcdETluIV13dcm70lxEbYzM0CsH2YbgoJHKsl5IRU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 14:09:20.684346+01	2026-11-24 14:09:20+01	2026-11-17 14:23:50.51622+01
4cf3bcf7-bc17-4247-9fc5-6f27fceca7fd	11111111-1111-1111-1111-111111111111	oHTUi9iZWAarV0YwXLjdiycqdUV5t4r04kz+BMd0wbQ=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 14:23:52.660802+01	2026-11-24 14:23:52+01	2026-11-17 14:46:42.054426+01
441cfe0b-8909-4f46-a938-36756365e726	11111111-1111-1111-1111-111111111111	yYHaPcc86k48gdcY+scBaoA3aBGbqldgufvL1JNfcG0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 14:46:44.346594+01	2026-11-24 14:46:44+01	2026-11-17 14:46:58.476649+01
edae9ac6-669b-4dd9-82af-7c14bf57ab87	11111111-1111-1111-1111-111111111111	UYz8Dt8L6YhcViM5NdwePNmWEwy+qkhHIj6hBpCJbzw=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 14:47:01.139767+01	2026-11-24 14:47:01+01	2026-11-17 14:56:47.504048+01
d1ac0c77-daf1-4ead-9c5f-8b24c0ba8545	11111111-1111-1111-1111-111111111111	Y6MG/3hR48XGPvdia2+FYwl9Ua+aPUN0KkW5dHXXEkc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 14:56:49.621398+01	2026-11-24 14:56:49+01	2026-11-17 16:43:15.753092+01
eb30874e-b25c-4af0-b452-7755071fb977	11111111-1111-1111-1111-111111111111	/ITrurY8jEtCjuGzE/Rw8wvvpy+GSHr+z0pVoP3Xw8c=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36	2026-11-17 16:43:34.985257+01	2026-11-24 16:43:34+01	\N
3d7d7972-cf73-40a8-a028-86261a5f49c5	11111111-1111-1111-1111-111111111111	GKk3jjZnX8vANQCPqgyyRP+kNILKc00vXrMK5CD+5DA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-18 11:18:32.966595+01	2026-11-25 11:18:32+01	2026-11-19 15:57:41.042698+01
59f5ca8e-2893-4e92-a413-c2236876e271	11111111-1111-1111-1111-111111111111	R4Ff1VdHaIa8DJjAiF8V7+5DBI+KCwkxiAj5exIgg0E=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 15:57:59.13346+01	2026-11-26 15:57:59+01	2026-11-19 16:37:37.393772+01
5069a114-c12b-4500-b1e1-8fab3755015c	11111111-1111-1111-1111-111111111111	BhcTzHap6YTmbCMJFHgJ0cj283ot9zRr4Rx6/7wegvU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 17:54:57.648937+01	2026-11-26 17:54:57+01	\N
\.


--
-- Data for Name: platform_role_permissions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_role_permissions (role_id, permission_id) FROM stdin;
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	547224a4-b2f6-4f9b-aa58-7695bcd8a3b8
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	6a955c76-d8c1-4839-b83f-e94650a638e4
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	81ce31ad-47cc-4e39-84f2-b6088514c18e
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	b5af29e9-f34f-49dc-8d7a-608284b9800a
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	69a2f960-5287-4789-aa80-f39c5a31b9cb
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	bdabb44c-97b9-4f82-84fa-99d1424f6ec2
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	3863a04a-197b-4097-a9c0-bcc3b988721c
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	a7c5dc5b-d40f-4436-96c4-297d2d83b454
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	c13e35a1-4065-4fea-989a-2d137bdd8e20
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	eb23e9e3-7aa7-4be2-a0ed-01ca74d96bbc
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	73156e54-9287-4018-a04f-de77c7924d5b
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	cca40789-f305-44fe-a5a3-9d45d476d936
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	00a68f21-2391-4e44-9569-65026d687075
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	01701df7-b64d-4791-a30d-8364dc9831dc
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	64702fa9-7d9b-453e-bb54-32631588b7d9
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	b4997fe8-fe4f-4567-9bea-bf8a710ac705
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	0b9f1c90-f403-4089-9587-cd32ed9e639f
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	764f692c-f8d3-489c-a412-7ff2500e7c71
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	e0c1dabd-6c30-47e2-89dd-994e3575feca
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	7fbe6f0f-3d6d-4c38-821e-0b4175f9923e
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	3b55843c-da45-4e91-b7f8-e027dc9e11cb
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	881470a5-d334-494c-b2a4-e017e0c62a5e
aaaaaaaa-0000-0000-0000-000000000003	547224a4-b2f6-4f9b-aa58-7695bcd8a3b8
aaaaaaaa-0000-0000-0000-000000000003	6a955c76-d8c1-4839-b83f-e94650a638e4
aaaaaaaa-0000-0000-0000-000000000003	69a2f960-5287-4789-aa80-f39c5a31b9cb
aaaaaaaa-0000-0000-0000-000000000003	b4997fe8-fe4f-4567-9bea-bf8a710ac705
aaaaaaaa-0000-0000-0000-000000000003	881470a5-d334-494c-b2a4-e017e0c62a5e
aaaaaaaa-0000-0000-0000-000000000004	547224a4-b2f6-4f9b-aa58-7695bcd8a3b8
aaaaaaaa-0000-0000-0000-000000000004	6a955c76-d8c1-4839-b83f-e94650a638e4
aaaaaaaa-0000-0000-0000-000000000004	69a2f960-5287-4789-aa80-f39c5a31b9cb
aaaaaaaa-0000-0000-0000-000000000004	3863a04a-197b-4097-a9c0-bcc3b988721c
aaaaaaaa-0000-0000-0000-000000000004	c13e35a1-4065-4fea-989a-2d137bdd8e20
aaaaaaaa-0000-0000-0000-000000000004	73156e54-9287-4018-a04f-de77c7924d5b
aaaaaaaa-0000-0000-0000-000000000004	00a68f21-2391-4e44-9569-65026d687075
aaaaaaaa-0000-0000-0000-000000000004	01701df7-b64d-4791-a30d-8364dc9831dc
aaaaaaaa-0000-0000-0000-000000000004	b4997fe8-fe4f-4567-9bea-bf8a710ac705
aaaaaaaa-0000-0000-0000-000000000004	0b9f1c90-f403-4089-9587-cd32ed9e639f
aaaaaaaa-0000-0000-0000-000000000004	e0c1dabd-6c30-47e2-89dd-994e3575feca
aaaaaaaa-0000-0000-0000-000000000004	3b55843c-da45-4e91-b7f8-e027dc9e11cb
aaaaaaaa-0000-0000-0000-000000000005	547224a4-b2f6-4f9b-aa58-7695bcd8a3b8
aaaaaaaa-0000-0000-0000-000000000005	0b9f1c90-f403-4089-9587-cd32ed9e639f
aaaaaaaa-0000-0000-0000-000000000005	764f692c-f8d3-489c-a412-7ff2500e7c71
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	209fbd39-d868-49d4-aed0-dd04e8d3a08b
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	24a2468e-bf87-4083-a58e-424b6fafbd79
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	76fc2523-8e5c-4353-8b74-c1489488d800
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	f1444921-97c4-420b-8692-145405ae5b3e
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	4db397b3-beb3-4c66-b585-2920d26f6629
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	4ebfd9be-0ce7-4af3-b4fd-078c213051cf
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	e8569b3a-1d9c-4271-94d9-2c4f99a6388d
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	bc86840b-ac6e-4134-afdc-41ba58729315
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	62ace03c-4276-4f5a-9acf-ee6e3c97bdac
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	d12210e7-0ce8-4aac-9405-364124cc862e
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	94fd58b6-e684-471b-b300-58976a625aaa
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	199e9de3-98cb-4aa3-a265-afa36f58122d
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	454428b8-acf1-48ea-916b-f2e8034de91a
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	31e494dd-5414-4dd4-a252-8907dc4c3d90
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	3eae0316-96c8-4461-a6d7-9c9d93813d1e
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	46ff8d9c-cfa6-4aaf-8800-ce79928d2c1d
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	dfa42166-6065-4b55-b37c-82102ceb5ba5
\.


--
-- Data for Name: platform_roles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_roles (id, name, code, description, is_system_role, created_at, updated_at) FROM stdin;
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	Super Administrator	SUPER_ADMIN	Full platform administration access	t	2026-10-08 14:53:39.408633+01	2026-10-08 14:53:39.408633+01
aaaaaaaa-0000-0000-0000-000000000003	Support Admin	SUPPORT_ADMIN	Handles customer support tickets and read-only org data	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
aaaaaaaa-0000-0000-0000-000000000004	Read-Only Auditor	AUDITOR	Read-only access to all platform data for compliance review	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
aaaaaaaa-0000-0000-0000-000000000005	Feature Manager	FEATURE_MANAGER	Manages feature flags and rollouts	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
\.


--
-- Data for Name: platform_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_settings (setting_key, setting_value, description, is_sensitive, updated_by, created_at, updated_at) FROM stdin;
PLATFORM.NAME	Empuci School Manager	Public-facing platform name shown in emails and UI	f	\N	2026-10-09 22:19:25.407687+01	2026-10-09 22:19:25.407687+01
BILLING.DEFAULT_CURRENCY	NGN	Default currency for new subscriptions	f	\N	2026-10-09 22:19:25.407687+01	2026-10-09 22:19:25.407687+01
INTEGRATIONS.PAYSTACK.SECRET_KEY	REMOVED_TEST_PLACEHOLDER	Paystack secret key (never logged)	t	\N	2026-10-09 22:19:25.407687+01	2026-10-09 22:19:25.407687+01
RECAPTCHA.SITE_KEY		Google reCAPTCHA public site key	f	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
RECAPTCHA.SECRET_KEY		Google reCAPTCHA secret key	t	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
RECAPTCHA.MIN_SCORE	0.5	v3 score threshold (0.0–1.0)	f	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
PLATFORM_THEME	{"productName":"School OS","primaryColor":"#039C88","accentColor":"#F59E0B","secondaryColor":"#10B981","backgroundColor":"#151B23","sidebarColor":"#FFFFFF","fontFamily":"Bricolage Grotesque"}	Platform theme configuration (JSON, non-sensitive)	f	\N	2026-11-21 13:33:58.364402+01	2026-11-21 13:39:08.966416+01
\.


--
-- Data for Name: subscriptions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subscriptions (id, organization_id, plan_id, status, start_date, end_date, auto_renew, external_subscription_id, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: tenant_exports; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.tenant_exports (id, organization_id, organization_slug, organization_name, kind, status, requested_by_kind, requested_by_id, requested_by_email, file_name, storage_path, size_bytes, sha256, encrypted, format_version, table_counts, failure_reason, created_at, started_at, ready_at, expires_at, downloaded_at, download_count) FROM stdin;
edaabb3d-7b53-4a96-a4b3-c3c8b2d1ee7a	5d341369-4db2-4715-b320-af88032b233b	madison-high	Madison High School	ADMIN	READY	ADMIN	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	tenant-edaabb3d-7b53-4a96-a4b3-c3c8b2d1ee7a.zip	tenant-edaabb3d-7b53-4a96-a4b3-c3c8b2d1ee7a.zip	17305	3a1661b41212c96dca0c1af99ea907e99c74c183fa1b843df84144ebc4dd63c2	f	1	{"files": 0, "tables": {"roles": 1, "terms": 0, "users": 1, "assets": 0, "venues": 0, "classes": 0, "branches": 0, "messages": 0, "subjects": 0, "audit_logs": 0, "timetables": 0, "assessments": 0, "report_jobs": 0, "custom_forms": 0, "grade_scales": 0, "term_results": 0, "transactions": 0, "announcements": 0, "library_books": 0, "library_loans": 0, "organizations": 1, "student_bills": 0, "class_sections": 0, "fee_structures": 0, "student_scores": 0, "calendar_events": 0, "support_tickets": 0, "role_permissions": 172, "student_profiles": 0, "academic_sessions": 0, "legal_acceptances": 0, "timetable_entries": 0, "timetable_periods": 0, "transaction_items": 0, "assessment_changes": 0, "assessment_configs": 0, "attendance_records": 0, "custom_form_fields": 0, "timetable_versions": 0, "assessment_sessions": 0, "assessment_versions": 0, "parent_student_maps": 0, "payment_adjustments": 0, "score_override_logs": 0, "result_override_logs": 0, "assessment_candidates": 0, "manual_payment_audits": 0, "organization_branding": 0, "user_role_assignments": 1, "class_section_subjects": 0, "internal_notifications": 0, "support_ticket_history": 0, "announcement_broadcasts": 0, "assessment_invigilators": 0, "custom_form_submissions": 0, "support_ticket_messages": 0, "schedule_public_settings": 0, "assessment_class_sections": 0, "assessment_session_classes": 0, "assignment_resource_scopes": 0, "attendance_sync_operations": 0, "support_ticket_attachments": 0, "student_enrollment_histories": 0, "announcement_broadcast_deliveries": 0, "announcement_broadcast_attachments": 0, "organization_notification_settings": 0}, "missingFiles": 0, "uncompressedBytes": 19712}	\N	2026-11-19 18:16:28.741676+01	2026-11-19 18:16:28.770393+01	2026-11-19 18:16:29.42148+01	2027-02-17 18:16:29.42148+01	2026-11-19 18:19:52.112162+01	1
6aa413af-6e23-498b-8fc4-4c39cb56de15	5d341369-4db2-4715-b320-af88032b233b	madison-high	Madison High School	ADMIN	READY	ADMIN	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	tenant-6aa413af-6e23-498b-8fc4-4c39cb56de15.zip	tenant-6aa413af-6e23-498b-8fc4-4c39cb56de15.zip	17305	f0df2aea6306bd70bf02786f1952a25886c27716956f15868b69b0a5cfe61b73	f	1	{"files": 0, "tables": {"roles": 1, "terms": 0, "users": 1, "assets": 0, "venues": 0, "classes": 0, "branches": 0, "messages": 0, "subjects": 0, "audit_logs": 0, "timetables": 0, "assessments": 0, "report_jobs": 0, "custom_forms": 0, "grade_scales": 0, "term_results": 0, "transactions": 0, "announcements": 0, "library_books": 0, "library_loans": 0, "organizations": 1, "student_bills": 0, "class_sections": 0, "fee_structures": 0, "student_scores": 0, "calendar_events": 0, "support_tickets": 0, "role_permissions": 172, "student_profiles": 0, "academic_sessions": 0, "legal_acceptances": 0, "timetable_entries": 0, "timetable_periods": 0, "transaction_items": 0, "assessment_changes": 0, "assessment_configs": 0, "attendance_records": 0, "custom_form_fields": 0, "timetable_versions": 0, "assessment_sessions": 0, "assessment_versions": 0, "parent_student_maps": 0, "payment_adjustments": 0, "score_override_logs": 0, "result_override_logs": 0, "assessment_candidates": 0, "manual_payment_audits": 0, "organization_branding": 0, "user_role_assignments": 1, "class_section_subjects": 0, "internal_notifications": 0, "support_ticket_history": 0, "announcement_broadcasts": 0, "assessment_invigilators": 0, "custom_form_submissions": 0, "support_ticket_messages": 0, "schedule_public_settings": 0, "assessment_class_sections": 0, "assessment_session_classes": 0, "assignment_resource_scopes": 0, "attendance_sync_operations": 0, "support_ticket_attachments": 0, "student_enrollment_histories": 0, "announcement_broadcast_deliveries": 0, "announcement_broadcast_attachments": 0, "organization_notification_settings": 0}, "missingFiles": 0, "uncompressedBytes": 19712}	\N	2026-11-19 18:20:39.566536+01	2026-11-19 18:20:39.574536+01	2026-11-19 18:20:39.728912+01	2027-02-17 18:20:39.728912+01	\N	0
\.


--
-- Data for Name: tenant_tombstones; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.tenant_tombstones (id, organization_id, slug, name, requested_by_kind, requested_by_id, requested_by_email, reason, requested_at, purged_at, archive_export_id, slug_reserved_until, restored_at, restored_organization_id, created_at) FROM stdin;
\.


--
-- Name: feature_flags feature_flags_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.feature_flags
    ADD CONSTRAINT feature_flags_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: payments payments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT payments_pkey PRIMARY KEY (id);


--
-- Name: plans plans_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plans
    ADD CONSTRAINT plans_pkey PRIMARY KEY (id);


--
-- Name: platform_admin_notifications platform_admin_notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_notifications
    ADD CONSTRAINT platform_admin_notifications_pkey PRIMARY KEY (id);


--
-- Name: platform_admin_roles platform_admin_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_roles
    ADD CONSTRAINT platform_admin_roles_pkey PRIMARY KEY (admin_id, role_id);


--
-- Name: platform_admin_two_factor_auth platform_admin_two_factor_auth_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_auth
    ADD CONSTRAINT platform_admin_two_factor_auth_pkey PRIMARY KEY (admin_id);


--
-- Name: platform_admin_two_factor_challenges platform_admin_two_factor_challenges_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_challenges
    ADD CONSTRAINT platform_admin_two_factor_challenges_pkey PRIMARY KEY (id);


--
-- Name: platform_admin_two_factor_recovery_codes platform_admin_two_factor_recovery_codes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_recovery_codes
    ADD CONSTRAINT platform_admin_two_factor_recovery_codes_pkey PRIMARY KEY (id);


--
-- Name: platform_admins platform_admins_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admins
    ADD CONSTRAINT platform_admins_pkey PRIMARY KEY (id);


--
-- Name: platform_audit_logs platform_audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_audit_logs
    ADD CONSTRAINT platform_audit_logs_pkey PRIMARY KEY (id);


--
-- Name: platform_jobs platform_jobs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_jobs
    ADD CONSTRAINT platform_jobs_pkey PRIMARY KEY (id);


--
-- Name: platform_password_reset_tokens platform_password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_password_reset_tokens
    ADD CONSTRAINT platform_password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: platform_password_reset_tokens platform_password_reset_tokens_token_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_password_reset_tokens
    ADD CONSTRAINT platform_password_reset_tokens_token_key UNIQUE (token);


--
-- Name: platform_permissions platform_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_permissions
    ADD CONSTRAINT platform_permissions_pkey PRIMARY KEY (id);


--
-- Name: platform_refresh_tokens platform_refresh_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_refresh_tokens
    ADD CONSTRAINT platform_refresh_tokens_pkey PRIMARY KEY (id);


--
-- Name: platform_refresh_tokens platform_refresh_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_refresh_tokens
    ADD CONSTRAINT platform_refresh_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: platform_role_permissions platform_role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_role_permissions
    ADD CONSTRAINT platform_role_permissions_pkey PRIMARY KEY (role_id, permission_id);


--
-- Name: platform_roles platform_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_roles
    ADD CONSTRAINT platform_roles_pkey PRIMARY KEY (id);


--
-- Name: platform_settings platform_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_settings
    ADD CONSTRAINT platform_settings_pkey PRIMARY KEY (setting_key);


--
-- Name: subscriptions subscriptions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscriptions
    ADD CONSTRAINT subscriptions_pkey PRIMARY KEY (id);


--
-- Name: tenant_exports tenant_exports_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.tenant_exports
    ADD CONSTRAINT tenant_exports_pkey PRIMARY KEY (id);


--
-- Name: tenant_tombstones tenant_tombstones_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.tenant_tombstones
    ADD CONSTRAINT tenant_tombstones_pkey PRIMARY KEY (id);


--
-- Name: feature_flags uk_feature_flags_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.feature_flags
    ADD CONSTRAINT uk_feature_flags_key UNIQUE (feature_key);


--
-- Name: plans uk_plans_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plans
    ADD CONSTRAINT uk_plans_code UNIQUE (code);


--
-- Name: platform_admins uk_platform_admins_email; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admins
    ADD CONSTRAINT uk_platform_admins_email UNIQUE (email);


--
-- Name: platform_permissions uk_platform_permissions_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_permissions
    ADD CONSTRAINT uk_platform_permissions_code UNIQUE (code);


--
-- Name: platform_roles uk_platform_roles_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_roles
    ADD CONSTRAINT uk_platform_roles_code UNIQUE (code);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_payments_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_payments_organization ON public.payments USING btree (organization_id);


--
-- Name: idx_payments_provider_reference; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_payments_provider_reference ON public.payments USING btree (provider_reference);


--
-- Name: idx_payments_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_payments_status ON public.payments USING btree (status);


--
-- Name: idx_payments_subscription; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_payments_subscription ON public.payments USING btree (subscription_id);


--
-- Name: idx_platform_admin_2fa_challenge_admin; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_admin_2fa_challenge_admin ON public.platform_admin_two_factor_challenges USING btree (admin_id);


--
-- Name: idx_platform_admin_2fa_recovery_admin; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_admin_2fa_recovery_admin ON public.platform_admin_two_factor_recovery_codes USING btree (admin_id);


--
-- Name: idx_platform_admin_notifications_admin_read; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_admin_notifications_admin_read ON public.platform_admin_notifications USING btree (target_admin_id, is_read, created_at DESC);


--
-- Name: idx_platform_audit_action; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_audit_action ON public.platform_audit_logs USING btree (action);


--
-- Name: idx_platform_audit_admin; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_audit_admin ON public.platform_audit_logs USING btree (admin_id);


--
-- Name: idx_platform_audit_created_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_audit_created_at ON public.platform_audit_logs USING btree (created_at);


--
-- Name: idx_platform_audit_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_audit_organization ON public.platform_audit_logs USING btree (organization_id);


--
-- Name: idx_platform_audit_target_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_audit_target_user ON public.platform_audit_logs USING btree (target_user_id);


--
-- Name: idx_platform_jobs_created_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_jobs_created_at ON public.platform_jobs USING btree (created_at);


--
-- Name: idx_platform_jobs_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_jobs_organization ON public.platform_jobs USING btree (organization_id);


--
-- Name: idx_platform_jobs_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_jobs_status ON public.platform_jobs USING btree (status);


--
-- Name: idx_platform_password_reset_token_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_password_reset_token_lookup ON public.platform_password_reset_tokens USING btree (token);


--
-- Name: idx_platform_refresh_tokens_admin_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_refresh_tokens_admin_id ON public.platform_refresh_tokens USING btree (admin_id);


--
-- Name: idx_platform_refresh_tokens_hash; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_platform_refresh_tokens_hash ON public.platform_refresh_tokens USING btree (token_hash);


--
-- Name: idx_subscriptions_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscriptions_organization ON public.subscriptions USING btree (organization_id);


--
-- Name: idx_subscriptions_plan; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscriptions_plan ON public.subscriptions USING btree (plan_id);


--
-- Name: idx_subscriptions_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscriptions_status ON public.subscriptions USING btree (status);


--
-- Name: idx_tenant_exports_expiry; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_tenant_exports_expiry ON public.tenant_exports USING btree (expires_at) WHERE ((status)::text = 'READY'::text);


--
-- Name: idx_tenant_exports_org_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_tenant_exports_org_created ON public.tenant_exports USING btree (organization_id, created_at DESC);


--
-- Name: idx_tenant_exports_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_tenant_exports_status ON public.tenant_exports USING btree (status);


--
-- Name: idx_tenant_tombstones_purged; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_tenant_tombstones_purged ON public.tenant_tombstones USING btree (purged_at);


--
-- Name: idx_tenant_tombstones_slug; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_tenant_tombstones_slug ON public.tenant_tombstones USING btree (lower((slug)::text));


--
-- Name: uk_platform_admin_2fa_challenge_token_hash; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uk_platform_admin_2fa_challenge_token_hash ON public.platform_admin_two_factor_challenges USING btree (token_hash);


--
-- Name: uq_tenant_tombstones_open_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_tenant_tombstones_open_org ON public.tenant_tombstones USING btree (organization_id) WHERE (restored_at IS NULL);


--
-- Name: payments fk_payments_subscription; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_subscription FOREIGN KEY (subscription_id) REFERENCES public.subscriptions(id) ON DELETE SET NULL;


--
-- Name: platform_admin_two_factor_auth fk_platform_admin_2fa_auth_admin; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_auth
    ADD CONSTRAINT fk_platform_admin_2fa_auth_admin FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: platform_admin_two_factor_challenges fk_platform_admin_2fa_challenge_admin; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_challenges
    ADD CONSTRAINT fk_platform_admin_2fa_challenge_admin FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: platform_admin_two_factor_recovery_codes fk_platform_admin_2fa_recovery_auth; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_two_factor_recovery_codes
    ADD CONSTRAINT fk_platform_admin_2fa_recovery_auth FOREIGN KEY (admin_id) REFERENCES public.platform_admin_two_factor_auth(admin_id) ON DELETE CASCADE;


--
-- Name: platform_admin_roles fk_platform_admin_roles_admin; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_roles
    ADD CONSTRAINT fk_platform_admin_roles_admin FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: platform_admin_roles fk_platform_admin_roles_role; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_roles
    ADD CONSTRAINT fk_platform_admin_roles_role FOREIGN KEY (role_id) REFERENCES public.platform_roles(id) ON DELETE CASCADE;


--
-- Name: platform_audit_logs fk_platform_audit_admin; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_audit_logs
    ADD CONSTRAINT fk_platform_audit_admin FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE SET NULL;


--
-- Name: platform_password_reset_tokens fk_platform_password_reset_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_password_reset_tokens
    ADD CONSTRAINT fk_platform_password_reset_user FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: platform_refresh_tokens fk_platform_refresh_tokens_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_refresh_tokens
    ADD CONSTRAINT fk_platform_refresh_tokens_user FOREIGN KEY (admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: platform_role_permissions fk_platform_role_permissions_permission; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_role_permissions
    ADD CONSTRAINT fk_platform_role_permissions_permission FOREIGN KEY (permission_id) REFERENCES public.platform_permissions(id) ON DELETE CASCADE;


--
-- Name: platform_role_permissions fk_platform_role_permissions_role; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_role_permissions
    ADD CONSTRAINT fk_platform_role_permissions_role FOREIGN KEY (role_id) REFERENCES public.platform_roles(id) ON DELETE CASCADE;


--
-- Name: platform_settings fk_platform_settings_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_settings
    ADD CONSTRAINT fk_platform_settings_updated_by FOREIGN KEY (updated_by) REFERENCES public.platform_admins(id) ON DELETE SET NULL;


--
-- Name: subscriptions fk_subscriptions_plan; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscriptions
    ADD CONSTRAINT fk_subscriptions_plan FOREIGN KEY (plan_id) REFERENCES public.plans(id);


--
-- Name: tenant_tombstones fk_tenant_tombstones_archive; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.tenant_tombstones
    ADD CONSTRAINT fk_tenant_tombstones_archive FOREIGN KEY (archive_export_id) REFERENCES public.tenant_exports(id) ON DELETE SET NULL;


--
-- Name: platform_admin_notifications platform_admin_notifications_target_admin_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_notifications
    ADD CONSTRAINT platform_admin_notifications_target_admin_id_fkey FOREIGN KEY (target_admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--

\unrestrict C9H5qVke0iFBq96ApHly5ZNn4E2TE2IcGaSymj17be4Kcyf8D844GDxSyZGW5v9

