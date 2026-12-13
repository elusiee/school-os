--
-- PostgreSQL database dump
--

\restrict XM7N3GFC7CFemomDbP0JuDlK6FafQzDYqYFVgMChRQ2PKr0IbxEJzK8IUIjYXD6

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


--
-- Name: cms_article_versions_immutable_guard(); Type: FUNCTION; Schema: public; Owner: postgres
--

CREATE FUNCTION public.cms_article_versions_immutable_guard() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.article_id IS DISTINCT FROM OLD.article_id
        OR NEW.version_no IS DISTINCT FROM OLD.version_no
        OR NEW.title IS DISTINCT FROM OLD.title
        OR NEW.slug IS DISTINCT FROM OLD.slug
        OR NEW.excerpt IS DISTINCT FROM OLD.excerpt
        OR NEW.blocks_json IS DISTINCT FROM OLD.blocks_json
        OR NEW.seo_title IS DISTINCT FROM OLD.seo_title
        OR NEW.seo_meta_description IS DISTINCT FROM OLD.seo_meta_description
        OR NEW.og_title IS DISTINCT FROM OLD.og_title
        OR NEW.og_description IS DISTINCT FROM OLD.og_description
        OR NEW.og_image IS DISTINCT FROM OLD.og_image
        OR NEW.canonical_url IS DISTINCT FROM OLD.canonical_url
        OR NEW.is_indexable IS DISTINCT FROM OLD.is_indexable
        OR NEW.cover_media_key IS DISTINCT FROM OLD.cover_media_key
        OR NEW.featured IS DISTINCT FROM OLD.featured
        OR NEW.author_name IS DISTINCT FROM OLD.author_name
        OR NEW.author_admin_id IS DISTINCT FROM OLD.author_admin_id
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
        OR NEW.created_by IS DISTINCT FROM OLD.created_by
    THEN
        RAISE EXCEPTION 'cms_article_versions content snapshot is immutable; only lifecycle metadata may change';
    END IF;
    RETURN NEW;
END;
$$;


ALTER FUNCTION public.cms_article_versions_immutable_guard() OWNER TO postgres;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: cms_article_categories; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_categories (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(150) NOT NULL,
    slug character varying(150) NOT NULL,
    description text,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid,
    CONSTRAINT chk_cms_article_categories_slug_format CHECK (((slug)::text ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'::text))
);


ALTER TABLE public.cms_article_categories OWNER TO postgres;

--
-- Name: cms_article_category_map; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_category_map (
    article_id uuid NOT NULL,
    category_id uuid NOT NULL,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.cms_article_category_map OWNER TO postgres;

--
-- Name: cms_article_schedule_attempts; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_schedule_attempts (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    article_id uuid NOT NULL,
    scheduled_version_id uuid NOT NULL,
    retry_generation integer DEFAULT 0 NOT NULL,
    attempt_no integer NOT NULL,
    status character varying(20) NOT NULL,
    claimed_by character varying(100),
    claimed_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    lease_expires_at timestamp with time zone,
    started_at timestamp with time zone,
    completed_at timestamp with time zone,
    outcome character varying(30),
    error_message text,
    scheduled_at_snapshot timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_cms_article_schedule_attempts_attempt_no CHECK ((attempt_no > 0)),
    CONSTRAINT chk_cms_article_schedule_attempts_retry_generation CHECK ((retry_generation >= 0)),
    CONSTRAINT chk_cms_article_schedule_attempts_status CHECK (((status)::text = ANY ((ARRAY['CLAIMED'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying, 'EXPIRED'::character varying])::text[])))
);


ALTER TABLE public.cms_article_schedule_attempts OWNER TO postgres;

--
-- Name: cms_article_slug_registry; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_slug_registry (
    slug character varying(200) NOT NULL,
    article_id uuid NOT NULL,
    published_version_id uuid,
    scheduled_version_id uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_cms_article_slug_registry_has_version CHECK (((published_version_id IS NOT NULL) OR (scheduled_version_id IS NOT NULL))),
    CONSTRAINT chk_cms_article_slug_registry_slug_format CHECK (((slug)::text ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'::text))
);


ALTER TABLE public.cms_article_slug_registry OWNER TO postgres;

--
-- Name: cms_article_tag_map; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_tag_map (
    article_id uuid NOT NULL,
    tag_id uuid NOT NULL,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.cms_article_tag_map OWNER TO postgres;

--
-- Name: cms_article_tags; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_tags (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(100) NOT NULL,
    slug character varying(100) NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid,
    CONSTRAINT chk_cms_article_tags_slug_format CHECK (((slug)::text ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'::text))
);


ALTER TABLE public.cms_article_tags OWNER TO postgres;

--
-- Name: cms_article_version_categories; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_version_categories (
    article_version_id uuid NOT NULL,
    category_id uuid,
    category_name character varying(150) NOT NULL,
    category_slug character varying(150) NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    CONSTRAINT chk_cms_article_version_categories_sort CHECK ((sort_order >= 0))
);


ALTER TABLE public.cms_article_version_categories OWNER TO postgres;

--
-- Name: cms_article_version_media_refs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_version_media_refs (
    article_version_id uuid NOT NULL,
    media_storage_key character varying(255) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    usage character varying(10) DEFAULT 'BODY'::character varying NOT NULL,
    CONSTRAINT chk_cms_article_version_media_refs_usage CHECK (((usage)::text = ANY ((ARRAY['COVER'::character varying, 'BODY'::character varying])::text[])))
);


ALTER TABLE public.cms_article_version_media_refs OWNER TO postgres;

--
-- Name: cms_article_version_tags; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_version_tags (
    article_version_id uuid NOT NULL,
    tag_id uuid,
    tag_name character varying(100) NOT NULL,
    tag_slug character varying(100) NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    CONSTRAINT chk_cms_article_version_tags_sort CHECK ((sort_order >= 0))
);


ALTER TABLE public.cms_article_version_tags OWNER TO postgres;

--
-- Name: cms_article_versions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_article_versions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    article_id uuid NOT NULL,
    version_no integer NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    title character varying(300) NOT NULL,
    slug character varying(200) NOT NULL,
    excerpt text,
    blocks_json jsonb DEFAULT '[]'::jsonb NOT NULL,
    seo_title character varying(300),
    seo_meta_description text,
    og_title character varying(300),
    og_description text,
    og_image character varying(500),
    canonical_url character varying(500),
    is_indexable boolean DEFAULT true NOT NULL,
    author_name character varying(200),
    author_admin_id uuid,
    published_at timestamp with time zone,
    scheduled_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by uuid,
    promoted_at timestamp with time zone,
    cover_media_key character varying(255),
    featured boolean DEFAULT false NOT NULL,
    CONSTRAINT chk_cms_article_versions_slug_format CHECK (((slug)::text ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'::text)),
    CONSTRAINT chk_cms_article_versions_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'ARCHIVED'::character varying])::text[]))),
    CONSTRAINT chk_cms_article_versions_version_no CHECK ((version_no > 0))
);


ALTER TABLE public.cms_article_versions OWNER TO postgres;

--
-- Name: cms_articles; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_articles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    slug character varying(200) NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    current_published_version_id uuid,
    current_draft_version_id uuid,
    scheduled_version_id uuid,
    author_name character varying(200),
    author_admin_id uuid,
    published_at timestamp with time zone,
    scheduled_at timestamp with time zone,
    archived_at timestamp with time zone,
    schedule_retry_generation integer DEFAULT 0 NOT NULL,
    schedule_max_attempts integer DEFAULT 5 NOT NULL,
    row_version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid,
    CONSTRAINT chk_cms_articles_retry_generation CHECK ((schedule_retry_generation >= 0)),
    CONSTRAINT chk_cms_articles_row_version CHECK ((row_version >= 0)),
    CONSTRAINT chk_cms_articles_schedule_max_attempts CHECK (((schedule_max_attempts >= 1) AND (schedule_max_attempts <= 10))),
    CONSTRAINT chk_cms_articles_slug_format CHECK (((slug)::text ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'::text)),
    CONSTRAINT chk_cms_articles_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'PUBLISHED_SCHEDULED'::character varying, 'SCHEDULED'::character varying, 'SCHEDULE_FAILED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


ALTER TABLE public.cms_articles OWNER TO postgres;

--
-- Name: cms_audit_log; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_audit_log (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    admin_id uuid,
    admin_email character varying(300),
    action character varying(100) NOT NULL,
    entity_type character varying(100) NOT NULL,
    entity_id character varying(200) NOT NULL,
    details_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.cms_audit_log OWNER TO postgres;

--
-- Name: cms_contact_outbox; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_contact_outbox (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    recipient_email character varying(300) NOT NULL,
    subject character varying(300) NOT NULL,
    body_text text NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    attempt_count integer DEFAULT 0 NOT NULL,
    max_attempts integer DEFAULT 5 NOT NULL,
    last_error character varying(1000),
    last_attempt_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_cms_contact_outbox_attempts CHECK (((attempt_count >= 0) AND (max_attempts > 0))),
    CONSTRAINT chk_cms_contact_outbox_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SENT'::character varying, 'FAILED'::character varying])::text[])))
);


ALTER TABLE public.cms_contact_outbox OWNER TO postgres;

--
-- Name: cms_footer; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_footer (
    group_key character varying(100) NOT NULL,
    config_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid
);


ALTER TABLE public.cms_footer OWNER TO postgres;

--
-- Name: cms_media; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_media (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    storage_key character varying(255) NOT NULL,
    original_filename character varying(255) NOT NULL,
    content_type character varying(100) NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 character varying(64) NOT NULL,
    alt_text character varying(300),
    caption character varying(500),
    uploaded_by uuid,
    is_published boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_cms_media_sha256 CHECK ((length((sha256)::text) = 64)),
    CONSTRAINT chk_cms_media_size CHECK ((size_bytes > 0))
);


ALTER TABLE public.cms_media OWNER TO postgres;

--
-- Name: cms_nav_items; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_nav_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    label character varying(100) NOT NULL,
    url character varying(500) NOT NULL,
    target character varying(20) DEFAULT 'INTERNAL'::character varying NOT NULL,
    order_idx integer DEFAULT 0 NOT NULL,
    parent_id uuid,
    visible boolean DEFAULT true NOT NULL,
    CONSTRAINT chk_cms_nav_items_target CHECK (((target)::text = ANY ((ARRAY['INTERNAL'::character varying, 'EXTERNAL'::character varying])::text[])))
);


ALTER TABLE public.cms_nav_items OWNER TO postgres;

--
-- Name: cms_page_media_refs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_page_media_refs (
    page_slug character varying(200) NOT NULL,
    media_storage_key character varying(255) NOT NULL,
    alt_override character varying(300),
    caption_override character varying(500)
);


ALTER TABLE public.cms_page_media_refs OWNER TO postgres;

--
-- Name: cms_page_versions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_page_versions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    page_slug character varying(200) NOT NULL,
    version_no integer NOT NULL,
    blocks_json jsonb DEFAULT '[]'::jsonb NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by uuid,
    CONSTRAINT chk_cms_page_versions_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


ALTER TABLE public.cms_page_versions OWNER TO postgres;

--
-- Name: cms_pages; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_pages (
    slug character varying(200) NOT NULL,
    title character varying(300) NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    seo_title character varying(300),
    seo_meta_description text,
    og_title character varying(300),
    og_description text,
    og_image character varying(500),
    canonical_url character varying(500),
    is_indexable boolean DEFAULT true NOT NULL,
    current_published_version_id uuid,
    current_draft_version_id uuid,
    published_at timestamp with time zone,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid,
    CONSTRAINT chk_cms_pages_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


ALTER TABLE public.cms_pages OWNER TO postgres;

--
-- Name: cms_settings; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cms_settings (
    key character varying(200) NOT NULL,
    value_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by uuid
);


ALTER TABLE public.cms_settings OWNER TO postgres;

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
-- Name: plan_resource_assignments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.plan_resource_assignments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    plan_id uuid NOT NULL,
    resource_id uuid NOT NULL,
    value character varying(80) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.plan_resource_assignments OWNER TO postgres;

--
-- Name: plan_resources; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.plan_resources (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(80) NOT NULL,
    name character varying(150) NOT NULL,
    type character varying(20) NOT NULL,
    unit character varying(30),
    description text,
    default_value character varying(80),
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_plan_resources_type CHECK (((type)::text = ANY ((ARRAY['LIMIT'::character varying, 'FLAG'::character varying])::text[])))
);


ALTER TABLE public.plan_resources OWNER TO postgres;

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
    support_level character varying(40) DEFAULT 'STANDARD'::character varying NOT NULL,
    trial_eligible boolean DEFAULT false NOT NULL,
    prices jsonb DEFAULT '{}'::jsonb NOT NULL,
    academic_session_months integer,
    billing_arrangement character varying(40) DEFAULT 'FULL_UPFRONT'::character varying NOT NULL,
    CONSTRAINT chk_plan_billing_interval CHECK (((billing_interval)::text = ANY ((ARRAY['MONTHLY'::character varying, 'YEARLY'::character varying, 'LIFETIME'::character varying, 'CUSTOM'::character varying])::text[]))),
    CONSTRAINT chk_plan_price CHECK ((price >= (0)::numeric)),
    CONSTRAINT chk_plans_billing_arrangement CHECK (((billing_arrangement)::text = ANY ((ARRAY['FULL_UPFRONT'::character varying, 'MONTHLY_INSTALMENTS'::character varying])::text[])))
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
-- Name: school_discovery_challenges; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.school_discovery_challenges (
    id uuid NOT NULL,
    email_hmac character varying(128) NOT NULL,
    key_version character varying(16) NOT NULL,
    code_hmac character varying(128) NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    code_consumed_at timestamp with time zone,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone,
    last_sent_at timestamp with time zone NOT NULL,
    sends_day date NOT NULL,
    sends_today integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.school_discovery_challenges OWNER TO postgres;

--
-- Name: school_discovery_sessions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.school_discovery_sessions (
    id uuid NOT NULL,
    challenge_id uuid NOT NULL,
    email_hmac character varying(128) NOT NULL,
    token_hash character varying(128) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.school_discovery_sessions OWNER TO postgres;

--
-- Name: subscription_entitlement_overrides; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.subscription_entitlement_overrides (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    resource_code character varying(80) NOT NULL,
    value character varying(80) NOT NULL,
    reason text,
    actor_admin_id uuid,
    expires_at timestamp with time zone,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_subscription_override_value CHECK ((btrim((value)::text) <> ''::text))
);


ALTER TABLE public.subscription_entitlement_overrides OWNER TO postgres;

--
-- Name: subscription_instalments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.subscription_instalments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    subscription_id uuid NOT NULL,
    payment_id uuid,
    sequence integer NOT NULL,
    due_date timestamp with time zone NOT NULL,
    amount numeric(15,2) NOT NULL,
    currency character varying(10) NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    paid_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_subscription_instalment_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying, 'SKIPPED'::character varying])::text[])))
);


ALTER TABLE public.subscription_instalments OWNER TO postgres;

--
-- Name: subscription_payment_events; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.subscription_payment_events (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    provider character varying(40) NOT NULL,
    provider_reference character varying(200) NOT NULL,
    status character varying(40) NOT NULL,
    payload jsonb,
    processed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.subscription_payment_events OWNER TO postgres;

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
    trial_started_at timestamp with time zone,
    trial_ends_at timestamp with time zone,
    billing_arrangement character varying(40) DEFAULT 'FULL_UPFRONT'::character varying NOT NULL,
    instalment_count integer,
    CONSTRAINT chk_subscription_dates CHECK (((end_date IS NULL) OR (end_date >= start_date))),
    CONSTRAINT chk_subscription_status CHECK (((status)::text = ANY ((ARRAY['TRIAL'::character varying, 'ACTIVE'::character varying, 'PAST_DUE'::character varying, 'SUSPENDED'::character varying, 'CANCELLED'::character varying, 'EXPIRED'::character varying])::text[]))),
    CONSTRAINT chk_subscriptions_billing_arrangement CHECK (((billing_arrangement)::text = ANY ((ARRAY['FULL_UPFRONT'::character varying, 'MONTHLY_INSTALMENTS'::character varying])::text[])))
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
-- Data for Name: cms_article_categories; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_categories (id, name, slug, description, is_active, created_at, created_by, updated_at, updated_by) FROM stdin;
\.


--
-- Data for Name: cms_article_category_map; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_category_map (article_id, category_id, assigned_at) FROM stdin;
\.


--
-- Data for Name: cms_article_schedule_attempts; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_schedule_attempts (id, article_id, scheduled_version_id, retry_generation, attempt_no, status, claimed_by, claimed_at, lease_expires_at, started_at, completed_at, outcome, error_message, scheduled_at_snapshot, created_at) FROM stdin;
\.


--
-- Data for Name: cms_article_slug_registry; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_slug_registry (slug, article_id, published_version_id, scheduled_version_id, updated_at) FROM stdin;
organize-school-operations-in-one-system	b7df2f43-41c3-4cb1-b5d3-0d98ec3e0e5d	7ba73b03-6a12-488a-b65f-d526d0f9d970	\N	2026-12-07 13:51:37.767519+01
set-up-fees-bills-and-payment-records	dc5b0887-f2b9-4b34-85aa-ce264f783f02	38bb4704-785b-493b-8438-f24d8a8c8f0b	\N	2026-12-07 13:52:14.661139+01
improve-parent-communication-with-school-os	8b9afe59-f5af-4ca4-b8b6-ce9d9a1f123e	44d908ea-af5c-411c-a8c0-6fca84155ffb	\N	2026-12-07 13:57:17.634167+01
\.


--
-- Data for Name: cms_article_tag_map; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_tag_map (article_id, tag_id, assigned_at) FROM stdin;
\.


--
-- Data for Name: cms_article_tags; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_tags (id, name, slug, is_active, created_at, created_by, updated_at, updated_by) FROM stdin;
\.


--
-- Data for Name: cms_article_version_categories; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_version_categories (article_version_id, category_id, category_name, category_slug, sort_order) FROM stdin;
\.


--
-- Data for Name: cms_article_version_media_refs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_version_media_refs (article_version_id, media_storage_key, created_at, usage) FROM stdin;
\.


--
-- Data for Name: cms_article_version_tags; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_version_tags (article_version_id, tag_id, tag_name, tag_slug, sort_order) FROM stdin;
\.


--
-- Data for Name: cms_article_versions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_article_versions (id, article_id, version_no, status, title, slug, excerpt, blocks_json, seo_title, seo_meta_description, og_title, og_description, og_image, canonical_url, is_indexable, author_name, author_admin_id, published_at, scheduled_at, created_at, created_by, promoted_at, cover_media_key, featured) FROM stdin;
cf285874-47df-4a1d-9faa-aedf34496b21	98062d53-254f-419a-87fa-ff1572413423	1	DRAFT	A Practical Guide to Managing Attendance and Academic Records	manage-attendance-and-academic-records	Attendance and academic records are easier to manage when classes, terms, and staff workflows are connected in one system.	[{"type": "hero", "heading": "A Practical Guide to Managing Attendance and Academic Records", "subheading": "Good academic records start with structure: the right classes, terms, subjects, and people in the right place."}, {"type": "text", "content": "Attendance is one of the most routine school activities, but it depends on many details being correct. The class must exist. Students must be in the right class. The term and session must be active. Staff need the right access. When these pieces are disconnected, attendance records become difficult to trust."}, {"text": "Build the academic foundation", "type": "heading", "level": 2}, {"type": "text", "content": "Start with the academic structure. In School OS, schools can manage sessions, terms, classes, and subjects as part of academic management. This gives teachers and administrators a shared foundation for daily work."}, {"type": "features", "items": [{"title": "Classes and subjects", "description": "Organize teaching around the right class and subject structure."}, {"title": "Sessions and terms", "description": "Keep records tied to the correct academic period."}, {"title": "Role-based access", "description": "Give teachers and staff access to the records they need for their responsibilities."}]}, {"text": "Record attendance in context", "type": "heading", "level": 2}, {"type": "text", "content": "Attendance should not be a standalone spreadsheet. It should sit alongside student records and the school's academic structure. School OS supports attendance workflows that help schools capture and review attendance in the right context."}, {"text": "Use records for follow-up", "type": "heading", "level": 2}, {"type": "text", "content": "When attendance and academic records are organized, school teams can follow up more confidently. Administrators can review patterns, teachers can work with class information, and school leaders can make decisions based on consistent records."}, {"text": "Explore how School OS connects academic setup, attendance, and grading.", "type": "cta", "heading": "Strengthen your academic workflows", "primaryUrl": "/product/academic-management", "primaryLabel": "Academic Management", "secondaryUrl": "/product/attendance", "secondaryLabel": "Attendance"}]	Managing Attendance and Academic Records | School OS	Learn how schools can manage attendance and academic records with structured classes, terms, and role-based workflows.	A Practical Guide to Managing Attendance and Academic Records	How connected academic structures make attendance and record-keeping easier.	\N	\N	t	School OS Team	\N	\N	\N	2026-12-07 13:38:55.954531+01	11111111-1111-1111-1111-111111111111	\N	\N	f
c7d14c53-d104-448f-bce7-be546cdc69c1	8cf26380-04a9-4ec2-af89-3dfcafb18d42	1	DRAFT	Preparing Report Cards with Structured Grading Workflows	prepare-report-cards-with-structured-grading	Report cards are easier to prepare when assessments, grading, classes, and terms are already connected in your school system.	[{"type": "hero", "heading": "Preparing Report Cards with Structured Grading Workflows", "subheading": "Report cards should be the result of a clear process, not a last-minute scramble."}, {"type": "text", "content": "Report card season can expose gaps in school records. Missing assessment scores, inconsistent class records, and unclear responsibilities make the process stressful. The solution is not just a better report template; it is a better workflow leading up to the report."}, {"text": "Start with the academic structure", "type": "heading", "level": 2}, {"type": "text", "content": "Classes, subjects, sessions, and terms need to be set up correctly before results are recorded. School OS connects these structures so assessment and grading work happens in the right context."}, {"text": "Keep assessment and grading connected", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Assessment records", "description": "Manage assessment information within the school's academic workflows."}, {"title": "Grading workflows", "description": "Record grading information in a structured way that supports student results."}, {"title": "Report-card preparation", "description": "Use the same connected records when preparing report cards for the appropriate class and term."}]}, {"text": "Control who can do what", "type": "heading", "level": 2}, {"type": "text", "content": "Permissions matter during results processing. School OS uses role-based access so schools can control who can view, enter, or manage assessment and report-card information."}, {"type": "text", "content": "When schools use connected workflows, report cards become a natural output of records already maintained during the term. That saves time and reduces avoidable errors."}, {"text": "See how School OS supports assessments, grading, and report cards.", "type": "cta", "heading": "Make results preparation more structured", "primaryUrl": "/product/assessments-grading", "primaryLabel": "Assessments & Grading", "secondaryUrl": "/product/report-cards", "secondaryLabel": "Report Cards"}]	Preparing Report Cards with Structured Grading Workflows | School OS	Learn how structured assessment and grading workflows help schools prepare report cards with less confusion.	Preparing Report Cards with Structured Grading Workflows	Connect assessments, grading, and report cards in one school workflow.	\N	\N	t	School OS Team	\N	\N	\N	2026-12-07 13:38:55.977824+01	11111111-1111-1111-1111-111111111111	\N	\N	f
bd271b83-8d74-4e63-a67d-f57a2e070d87	f1df08b3-5211-4ca0-9bfa-825cd86b4e15	1	DRAFT	Using Roles and Branches to Improve School Accountability	use-roles-and-branches-for-accountability	Role-based access and branch-aware structure help schools give the right people the right access while keeping records organized.	[{"type": "hero", "heading": "Using Roles and Branches to Improve School Accountability", "subheading": "As a school grows, clear access rules become just as important as clear records."}, {"type": "text", "content": "A school system should make work easier, but it should also protect sensitive information. Not every staff member needs access to every record. A bursar needs finance tools. A teacher needs academic workflows. An administrator may need broader access. When permissions are unclear, mistakes and confusion become more likely."}, {"text": "Start with roles and permissions", "type": "heading", "level": 2}, {"type": "text", "content": "School OS uses roles and permissions to control access to features and records. This helps schools assign responsibilities with confidence. It also supports better day-to-day operations because users can focus on the tools relevant to their role."}, {"type": "features", "items": [{"title": "Role-based access", "description": "Grant access based on responsibilities, not convenience."}, {"title": "Branch-aware structure", "description": "Keep records and access scoped to the right campus or branch when a school operates in more than one location."}, {"title": "Audit history", "description": "Use audit and history features to review important actions recorded by the system."}]}, {"text": "Why this matters for schools", "type": "heading", "level": 2}, {"type": "text", "content": "Clear access boundaries protect student information, support financial control, and make administrative oversight easier. For multi-branch schools, branch context also helps prevent records from being mixed across campuses."}, {"type": "text", "content": "If your school is setting up a new system, define roles early. It is easier to build good access habits from the start than to fix unclear permissions later."}, {"text": "See how School OS supports role-based and branch-aware operations.", "type": "cta", "heading": "Set up School OS for your team", "primaryUrl": "/product/multi-branch", "primaryLabel": "Multi-Branch Management", "secondaryUrl": "/security", "secondaryLabel": "Security"}]	Using Roles and Branches for School Accountability | School OS	Learn how role-based permissions and branch-aware access help schools manage responsibility and protect sensitive records.	Using Roles and Branches to Improve School Accountability	How role-based access and branch structure support school accountability.	\N	\N	t	School OS Team	\N	\N	\N	2026-12-07 13:38:56.002957+01	11111111-1111-1111-1111-111111111111	\N	\N	f
7ba73b03-6a12-488a-b65f-d526d0f9d970	b7df2f43-41c3-4cb1-b5d3-0d98ec3e0e5d	1	PUBLISHED	How to Organize School Operations in One System	organize-school-operations-in-one-system	A practical guide to reducing scattered spreadsheets and paper records by bringing admissions, academics, fees, and communication into one school workflow.	[{"type": "hero", "heading": "How to Organize School Operations in One System", "subheading": "Schools run on details. When those details live in too many places, everyday work becomes slower and harder to trust."}, {"type": "text", "content": "Many schools start with familiar tools: paper files for admissions, spreadsheets for fees, group chats for announcements, and separate folders for academic records. Each tool may work on its own, but together they create gaps. A student's record is updated in one place but not another. A bill is paid but the receipt is hard to find. Staff members spend time confirming information instead of acting on it."}, {"text": "Start with the records every team shares", "type": "heading", "level": 2}, {"type": "text", "content": "The best place to begin is the information used across the school: student profiles, guardian contacts, classes, sessions, terms, and staff roles. When these records are consistent, every other workflow becomes easier. Attendance, report cards, billing, and communication all depend on accurate foundational data."}, {"type": "features", "items": [{"title": "Student records", "description": "Keep admissions details, student profiles, and guardian relationships in one place so staff can work from the same source of truth."}, {"title": "Academic structure", "description": "Set up sessions, terms, classes, and subjects before daily teaching workflows begin."}, {"title": "User access", "description": "Assign roles and permissions so administrators, teachers, finance staff, and parents see the right information."}]}, {"text": "Connect daily workflows", "type": "heading", "level": 2}, {"type": "text", "content": "Once the foundation is in place, connect the work that happens every week. Attendance should relate to the right class and term. Bills should relate to the right student and fee setup. Messages and announcements should reach the right audience. When systems are connected, staff do less duplicate entry and school leaders get clearer visibility."}, {"text": "Make accountability part of the process", "type": "heading", "level": 2}, {"type": "text", "content": "A good school system should not only store information; it should also support accountability. Role-based access, reports, and audit history help schools understand who performed an action and when. That matters for finance, student records, and administrative decisions."}, {"type": "text", "content": "School OS is designed around this approach: one connected system for records, academics, fees, communication, and administration. You can start by exploring the Product overview, then review Pricing to choose an available plan for your school."}, {"text": "See how School OS organizes the work your school already does.", "type": "cta", "heading": "Bring your school workflows together", "primaryUrl": "/product", "primaryLabel": "Explore the product", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	How to Organize School Operations in One System | School OS	Learn how schools can organize admissions, academics, fees, and communication in one connected system with clear roles and records.	How to Organize School Operations in One System	A practical guide for schools moving from scattered tools to one organized system.	\N	\N	t	School OS Team	\N	2026-12-07 13:51:37.730442+01	\N	2026-12-07 13:38:55.782037+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:51:37.730442+01	\N	t
38bb4704-785b-493b-8438-f24d8a8c8f0b	dc5b0887-f2b9-4b34-85aa-ce264f783f02	1	PUBLISHED	How to Set Up School Fees, Bills, and Payment Records	set-up-fees-bills-and-payment-records	A practical walkthrough for structuring school fees, generating bills, recording payments, and keeping finance records clear for staff and parents.	[{"type": "hero", "heading": "How to Set Up School Fees, Bills, and Payment Records", "subheading": "Clear fee records protect the school, support parents, and make financial reporting easier."}, {"type": "text", "content": "School fee management can become stressful when charges are tracked in one place, payments in another, and receipts somewhere else. A structured process helps bursars and administrators know what was billed, what was paid, what is outstanding, and what still needs review."}, {"text": "1. Define the fee structure first", "type": "heading", "level": 2}, {"type": "text", "content": "Before billing students, define the fees your school charges. A clear fee structure makes billing consistent and reduces confusion. In School OS, fee structures are managed as part of the finance workflow so the school can generate bills from an organized setup."}, {"text": "2. Generate bills from the same system", "type": "heading", "level": 2}, {"type": "text", "content": "When bills are created in the same system as student records, finance staff can work with the right context. School OS supports bill generation and helps schools keep billing tied to the appropriate student and school setup."}, {"text": "3. Record payments and review proofs carefully", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Record received payments", "description": "Capture payment records so the school has a clear history of transactions."}, {"title": "Review manual transfer proofs", "description": "When families submit transfer evidence, staff can review and verify or reject the submission with the right context."}, {"title": "Issue receipts", "description": "Use receipts to confirm payments and keep records consistent for school staff and parents."}]}, {"text": "4. Use reports for follow-up", "type": "heading", "level": 2}, {"type": "text", "content": "Financial reports help school teams see collections and outstanding balances. Instead of assembling numbers manually, staff can use reports to support follow-up and administrative decisions."}, {"type": "text", "content": "If your school needs a clearer finance workflow, see the School OS Fees & Finance module and review how it connects with student records and the parent portal."}, {"text": "Explore fee and finance workflows in School OS.", "type": "cta", "heading": "Make school finance records easier to trust", "primaryUrl": "/product/fees-finance", "primaryLabel": "See Fees & Finance", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	How to Set Up School Fees, Bills, and Payment Records | School OS	Learn a clear process for managing school fee structures, bills, payment records, receipts, and finance reporting.	How to Set Up School Fees, Bills, and Payment Records	A practical guide to clearer school fee and payment workflows.	\N	\N	t	School OS Team	\N	2026-12-07 13:52:14.635286+01	\N	2026-12-07 13:38:55.891392+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:52:14.635286+01	\N	f
44d908ea-af5c-411c-a8c0-6fca84155ffb	8b9afe59-f5af-4ca4-b8b6-ce9d9a1f123e	1	PUBLISHED	How Schools Can Improve Parent Communication Without the Chaos	improve-parent-communication-with-school-os	Learn how schools can use structured news, announcements, messages, forms, and parent access to keep families informed.	[{"type": "hero", "heading": "How Schools Can Improve Parent Communication Without the Chaos", "subheading": "Parents need timely information. Schools need a communication process that is clear, consistent, and manageable."}, {"type": "text", "content": "When school communication is scattered across informal chats, paper notes, and one-off phone calls, messages get missed. Staff also lose time answering the same questions repeatedly. A better approach is to use structured channels for the kinds of communication schools handle every term."}, {"text": "Use the right channel for the message", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "News and announcements", "description": "Use announcements for school-wide updates that parents and guardians need to see."}, {"title": "Messages", "description": "Use messaging workflows when communication needs to be more direct and organized."}, {"title": "Forms", "description": "Collect information through forms when the school needs responses instead of just sending a notice."}]}, {"text": "Give parents access to relevant information", "type": "heading", "level": 2}, {"type": "text", "content": "Communication is not only about announcements. Parents also need access to information related to linked children, such as school-shared billing information and updates. School OS supports parent and guardian access through a parent portal with role-appropriate visibility."}, {"type": "text", "content": "It is also important to be clear about access boundaries. In School OS, students do not have accounts. Parent and guardian access is used for family-facing information shared by the school."}, {"text": "Keep communication connected to school records", "type": "heading", "level": 2}, {"type": "text", "content": "Communication works best when it is connected to the same system that holds student, class, and billing records. That reduces confusion and helps school teams respond with context. School OS brings communication tools into the same platform used for daily school operations."}, {"text": "See the communication and parent portal modules in School OS.", "type": "cta", "heading": "Improve how your school communicates", "primaryUrl": "/product/communication", "primaryLabel": "See Communication", "secondaryUrl": "/product/parent-portal", "secondaryLabel": "Parent Portal"}]	Improve Parent Communication in Schools | School OS	See how schools can improve parent communication with announcements, messages, forms, and role-appropriate parent access.	How Schools Can Improve Parent Communication Without the Chaos	A practical guide to clearer school-to-parent communication.	\N	\N	t	School OS Team	\N	2026-12-07 13:57:17.574756+01	\N	2026-12-07 13:38:55.931977+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:57:17.574756+01	\N	f
\.


--
-- Data for Name: cms_articles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_articles (id, slug, status, current_published_version_id, current_draft_version_id, scheduled_version_id, author_name, author_admin_id, published_at, scheduled_at, archived_at, schedule_retry_generation, schedule_max_attempts, row_version, created_at, created_by, updated_at, updated_by) FROM stdin;
98062d53-254f-419a-87fa-ff1572413423	manage-attendance-and-academic-records	DRAFT	\N	cf285874-47df-4a1d-9faa-aedf34496b21	\N	School OS Team	\N	\N	\N	\N	0	5	1	2026-12-07 13:38:55.953527+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:38:55.957543+01	11111111-1111-1111-1111-111111111111
8cf26380-04a9-4ec2-af89-3dfcafb18d42	prepare-report-cards-with-structured-grading	DRAFT	\N	c7d14c53-d104-448f-bce7-be546cdc69c1	\N	School OS Team	\N	\N	\N	\N	0	5	1	2026-12-07 13:38:55.975831+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:38:55.980827+01	11111111-1111-1111-1111-111111111111
f1df08b3-5211-4ca0-9bfa-825cd86b4e15	use-roles-and-branches-for-accountability	DRAFT	\N	bd271b83-8d74-4e63-a67d-f57a2e070d87	\N	School OS Team	\N	\N	\N	\N	0	5	1	2026-12-07 13:38:56.001421+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:38:56.005967+01	11111111-1111-1111-1111-111111111111
b7df2f43-41c3-4cb1-b5d3-0d98ec3e0e5d	organize-school-operations-in-one-system	PUBLISHED	7ba73b03-6a12-488a-b65f-d526d0f9d970	\N	\N	School OS Team	\N	2026-12-07 13:51:37.730442+01	\N	\N	0	5	2	2026-12-07 13:38:55.763921+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:51:37.780533+01	11111111-1111-1111-1111-111111111111
dc5b0887-f2b9-4b34-85aa-ce264f783f02	set-up-fees-bills-and-payment-records	PUBLISHED	38bb4704-785b-493b-8438-f24d8a8c8f0b	\N	\N	School OS Team	\N	2026-12-07 13:52:14.635286+01	\N	\N	0	5	2	2026-12-07 13:38:55.888867+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:52:14.695553+01	11111111-1111-1111-1111-111111111111
8b9afe59-f5af-4ca4-b8b6-ce9d9a1f123e	improve-parent-communication-with-school-os	PUBLISHED	44d908ea-af5c-411c-a8c0-6fca84155ffb	\N	\N	School OS Team	\N	2026-12-07 13:57:17.574756+01	\N	\N	0	5	2	2026-12-07 13:38:55.930004+01	11111111-1111-1111-1111-111111111111	2026-12-07 13:57:17.656245+01	11111111-1111-1111-1111-111111111111
\.


--
-- Data for Name: cms_audit_log; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_audit_log (id, admin_id, admin_email, action, entity_type, entity_id, details_json, created_at) FROM stdin;
c6342e07-6d6f-4eb1-a5f0-d22d4dc9d7dc	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	about	{"slug": "about", "title": "About School OS"}	2026-12-06 21:48:41.357794+01
75675570-ba62-40dd-a41a-4a1a5bc77778	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	about	{"slug": "about", "title": "About School OS"}	2026-12-06 21:48:48.979586+01
d887eac2-2965-4e39-ab9d-a007d44beb85	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_REVISION_RESTORE	cms_page_version	b043404e-6b58-45ba-8c37-46656ffb77ae	{"slug": "about", "versionId": "b043404e-6b58-45ba-8c37-46656ffb77ae"}	2026-12-06 21:50:59.156945+01
7e59f0ff-45b7-4790-8c1b-4c78d33490b9	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	about	{"slug": "about"}	2026-12-06 21:52:30.809629+01
6927145d-0c62-465a-8cdc-105046f209eb	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_UNPUBLISH	cms_page	about	{"slug": "about"}	2026-12-07 12:08:52.965727+01
d53b1b8f-3f72-4847-83cf-a6e463151b01	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_ARCHIVE	cms_page	about	{"slug": "about"}	2026-12-07 12:08:57.856785+01
a527cee6-d87b-4278-8bb4-d876d5756cdd	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	home	{"slug": "home", "title": "School OS"}	2026-12-07 13:38:55.281661+01
817a6457-c7e5-4f3b-bff3-343dfe7da7c2	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	solutions	{"slug": "solutions", "title": "Solutions"}	2026-12-07 13:38:55.327206+01
60e2fe54-ce2c-401d-a6cb-9df20f120eff	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	product	{"slug": "product", "title": "Product Overview"}	2026-12-07 13:38:55.353276+01
463c71a5-8b1d-4ddf-acd2-a6cc27c9b338	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	student-records	{"slug": "student-records", "title": "Student Records"}	2026-12-07 13:38:55.376299+01
9b9c9dfc-4742-4dd1-a2b9-fa07dcdef775	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	academic-management	{"slug": "academic-management", "title": "Academic Management"}	2026-12-07 13:38:55.416786+01
52da5930-9de3-4c67-9459-fa2dfb8e283e	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	attendance	{"slug": "attendance", "title": "Attendance"}	2026-12-07 13:38:55.438579+01
a429983a-12dc-47e6-b20f-5896def9a28d	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	assessments-grading	{"slug": "assessments-grading", "title": "Assessments & Grading"}	2026-12-07 13:38:55.473813+01
9135384e-60a3-43aa-b457-3afb2b832d13	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	report-cards	{"slug": "report-cards", "title": "Report Cards"}	2026-12-07 13:38:55.489388+01
8a4518c8-1964-4383-90dd-4f472191cba7	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	fees-finance	{"slug": "fees-finance", "title": "Fees & Finance"}	2026-12-07 13:38:55.505955+01
86a8883d-513d-41e4-a0fa-815fcd9f3c2b	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	parent-portal	{"slug": "parent-portal", "title": "Parent Portal"}	2026-12-07 13:38:55.535745+01
3d8035cc-a928-4d8d-83a8-db1e7c92b6b6	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	communication	{"slug": "communication", "title": "Communication"}	2026-12-07 13:38:55.553926+01
d4946064-6502-45a1-b5ba-80a42005ace4	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	assignments	{"slug": "assignments", "title": "Assignments"}	2026-12-07 13:38:55.574485+01
5e52b9e8-752e-48a1-a6ae-ae7f18be55ee	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	library	{"slug": "library", "title": "Library"}	2026-12-07 13:38:55.593566+01
ab0293ed-d64b-4501-8724-66deedd826b4	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	multi-branch	{"slug": "multi-branch", "title": "Multi-Branch Management"}	2026-12-07 13:38:55.612608+01
d55fe844-47e6-44f7-9302-11702285a6f5	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	faq	{"slug": "faq", "title": "Frequently Asked Questions"}	2026-12-07 13:38:55.635802+01
43481d30-46f2-471e-85e4-06df22675681	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	downloads	{"slug": "downloads", "title": "Mobile Access"}	2026-12-07 13:38:55.6558+01
ecf5c0ee-de48-4f6e-a1a4-a368a336623a	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	security	{"slug": "security", "title": "Security"}	2026-12-07 13:38:55.676441+01
1190801f-38cc-4fcf-b041-56d0aa9a9f26	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	our-story	{"slug": "our-story", "title": "Our Story"}	2026-12-07 13:38:55.712817+01
b0c00ae0-9653-4e16-86e5-c6f23cfffb4d	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	b7df2f43-41c3-4cb1-b5d3-0d98ec3e0e5d	{"slug": "organize-school-operations-in-one-system", "title": "How to Organize School Operations in One System"}	2026-12-07 13:38:55.857319+01
8f3b2975-02c9-485e-a666-3179db2cb90c	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	dc5b0887-f2b9-4b34-85aa-ce264f783f02	{"slug": "set-up-fees-bills-and-payment-records", "title": "How to Set Up School Fees, Bills, and Payment Records"}	2026-12-07 13:38:55.917439+01
70f20ec9-9f0d-413d-a01a-197544cbb0cc	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	8b9afe59-f5af-4ca4-b8b6-ce9d9a1f123e	{"slug": "improve-parent-communication-with-school-os", "title": "How Schools Can Improve Parent Communication Without the Chaos"}	2026-12-07 13:38:55.941485+01
db872ad2-2fea-46c6-ac65-3edbdbe1ab97	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	98062d53-254f-419a-87fa-ff1572413423	{"slug": "manage-attendance-and-academic-records", "title": "A Practical Guide to Managing Attendance and Academic Records"}	2026-12-07 13:38:55.965529+01
cd714c3a-626d-42c3-a3ba-9ae67eefb365	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	8cf26380-04a9-4ec2-af89-3dfcafb18d42	{"slug": "prepare-report-cards-with-structured-grading", "title": "Preparing Report Cards with Structured Grading Workflows"}	2026-12-07 13:38:55.989357+01
7bbb6168-a380-4e14-980a-96d835d977a1	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_CREATE	cms_article	f1df08b3-5211-4ca0-9bfa-825cd86b4e15	{"slug": "use-roles-and-branches-for-accountability", "title": "Using Roles and Branches to Improve School Accountability"}	2026-12-07 13:38:56.014972+01
cc4d5de2-1407-499d-b6ff-48ca5a0e860b	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	solutions	{"slug": "solutions"}	2026-12-07 13:49:46.337015+01
129aebbd-76b3-4f8c-81ae-36fbdb73b806	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_PUBLISH	cms_article	b7df2f43-41c3-4cb1-b5d3-0d98ec3e0e5d	{"slug": "organize-school-operations-in-one-system", "status": "PUBLISHED"}	2026-12-07 13:51:37.792082+01
1df3b4b0-b725-441a-b109-a14b02dbcfea	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_PUBLISH	cms_article	dc5b0887-f2b9-4b34-85aa-ce264f783f02	{"slug": "set-up-fees-bills-and-payment-records", "status": "PUBLISHED"}	2026-12-07 13:52:14.70665+01
e3484cd6-707a-4f75-b8e1-090edf0a3dcd	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_ARTICLE_PUBLISH	cms_article	8b9afe59-f5af-4ca4-b8b6-ce9d9a1f123e	{"slug": "improve-parent-communication-with-school-os", "status": "PUBLISHED"}	2026-12-07 13:57:17.676351+01
1fc09b15-3078-475b-837f-39a3150782ef	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	about	{"slug": "about", "title": "About School OS"}	2026-12-07 14:13:48.629991+01
707d4f51-12bf-4dae-bf83-42c096a0c09d	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	about	{"slug": "about", "title": "About School OS"}	2026-12-07 14:15:59.90673+01
1dbae45d-6b70-4829-8951-bf63ccedff3f	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_UNARCHIVE	cms_page	about	{"slug": "about"}	2026-12-07 14:23:30.678709+01
57d5e261-2030-4eed-8fa9-f770b27da2c4	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	about	{"slug": "about"}	2026-12-07 14:23:34.002891+01
5613d0a3-8bf8-4a0b-ae00-d86d0cf7ff80	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	product	{"slug": "product"}	2026-12-07 15:34:46.244183+01
7d3ee57c-78c3-4158-b657-e80c41401a92	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	security	{"slug": "security", "title": "Security"}	2026-12-07 15:41:15.228668+01
c64a8eee-bd1e-410d-86f8-535944692ff9	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	security	{"slug": "security"}	2026-12-07 15:41:15.249502+01
5496ad10-ba0e-477a-831c-12b4f2aafcc9	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_EDIT	cms_page	our-story	{"slug": "our-story", "title": "Our Story"}	2026-12-07 15:41:15.309885+01
061407a7-e9c9-4c91-98a1-787d351c873e	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	our-story	{"slug": "our-story"}	2026-12-07 15:41:15.330445+01
b9e762a7-dcad-4757-a956-c843504bedd9	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	privacy-policy	{"slug": "privacy-policy", "title": "Privacy Policy"}	2026-12-07 15:44:00.951584+01
e4c30bee-148d-4918-b8f5-af1df54ac454	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	privacy-policy	{"slug": "privacy-policy"}	2026-12-07 15:44:00.994247+01
44fc2988-3bc4-40c1-aa71-4803e1359de0	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	terms-of-service	{"slug": "terms-of-service", "title": "Terms of Service"}	2026-12-07 15:44:01.04814+01
dc97fcb3-cf72-4b7a-9bc4-28c57b4bdcb6	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	terms-of-service	{"slug": "terms-of-service"}	2026-12-07 15:44:01.070794+01
80273546-6bfd-4e5c-b0cf-40574c2116c0	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	acceptable-use-policy	{"slug": "acceptable-use-policy", "title": "Acceptable Use Policy"}	2026-12-07 15:44:01.111245+01
2bc49857-ca1f-4954-8d37-949a5306412b	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	acceptable-use-policy	{"slug": "acceptable-use-policy"}	2026-12-07 15:44:01.129871+01
f6252751-6f53-45f7-9eea-50e6faca8871	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_CREATE	cms_page	cookie-policy	{"slug": "cookie-policy", "title": "Cookie Policy"}	2026-12-07 15:44:01.168809+01
7511c791-611e-470d-9c4d-1f88d2ca7941	11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	CMS_PAGE_PUBLISH	cms_page	cookie-policy	{"slug": "cookie-policy"}	2026-12-07 15:44:01.187646+01
\.


--
-- Data for Name: cms_contact_outbox; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_contact_outbox (id, recipient_email, subject, body_text, status, attempt_count, max_attempts, last_error, last_attempt_at, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: cms_footer; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_footer (group_key, config_json, updated_at, updated_by) FROM stdin;
\.


--
-- Data for Name: cms_media; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_media (id, storage_key, original_filename, content_type, size_bytes, sha256, alt_text, caption, uploaded_by, is_published, created_at) FROM stdin;
\.


--
-- Data for Name: cms_nav_items; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_nav_items (id, label, url, target, order_idx, parent_id, visible) FROM stdin;
\.


--
-- Data for Name: cms_page_media_refs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_page_media_refs (page_slug, media_storage_key, alt_override, caption_override) FROM stdin;
\.


--
-- Data for Name: cms_page_versions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_page_versions (id, page_slug, version_no, blocks_json, status, created_at, created_by) FROM stdin;
1ac241ec-1043-4927-9185-60d2514956b0	about	1	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:16:56.355057+01	11111111-1111-1111-1111-111111111111
590793d9-47af-48db-af78-62a729452c44	about	2	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:19:24.691555+01	11111111-1111-1111-1111-111111111111
4f06b8fb-f330-4e98-a18a-63e8b0a9af11	about	3	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:19:32.037271+01	11111111-1111-1111-1111-111111111111
19b9227a-60f8-4e82-95dd-ef14eb2f0815	about	4	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:30:29.795962+01	11111111-1111-1111-1111-111111111111
5e74e571-1032-43a6-ae3f-89ea834b7c9b	about	5	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:42:38.102486+01	11111111-1111-1111-1111-111111111111
b043404e-6b58-45ba-8c37-46656ffb77ae	about	6	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:42:48.99654+01	11111111-1111-1111-1111-111111111111
bff0c5bc-12ea-4a21-9f07-853eb99b9d6c	about	7	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:48:41.29466+01	11111111-1111-1111-1111-111111111111
b4e79c98-e63e-449a-9200-4dd232861c61	about	8	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	DRAFT	2026-12-06 21:48:48.965055+01	11111111-1111-1111-1111-111111111111
7559d50b-3fbf-4551-b6b0-25cd5f4948d5	about	9	[{"type": "hero", "heading": "About School OS", "subheading": "A smarter way to manage your school's academic and administrative activities."}]	ARCHIVED	2026-12-06 21:50:59.147922+01	11111111-1111-1111-1111-111111111111
bdaeb8c1-68ea-4411-a415-cd44c7764937	home	1	[{"type": "hero", "ctaUrl": "/product", "heading": "Your school. One organized system.", "ctaLabel": "Explore Features", "subheading": "School OS brings student records, academic work, fees, communication, and day-to-day administration into one platform built for school owners, administrators, teachers, and parents.", "secondaryUrl": "/pricing", "secondaryLabel": "View Pricing"}, {"type": "text", "content": "Running a school means keeping many moving parts aligned: student information, classes, attendance, results, bills, messages, and staff responsibilities. When these are spread across paper files, spreadsheets, and disconnected tools, important details get missed and routine work takes longer than it should. School OS gives schools one connected place to manage that work."}, {"text": "Built for the people who keep a school running", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "School owners and administrators", "description": "Set up your school structure, manage users and roles, oversee branches, and keep operational records in one place."}, {"title": "Teachers and academic staff", "description": "Work with classes, timetables, attendance, assessments, grading, assignments, and report-card workflows based on assigned permissions."}, {"title": "Parents and guardians", "description": "Stay connected to linked children through school communication, bills, and school-shared information available in the parent portal."}]}, {"text": "What School OS brings together", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Student and school records", "actionUrl": "/product/student-records", "actionLabel": "See student records", "description": "Keep student profiles, admissions details, guardians, staff records, and school settings organized and accessible to authorized users."}, {"title": "Academic operations", "actionUrl": "/product/academic-management", "actionLabel": "Explore academics", "description": "Manage sessions, terms, classes, subjects, timetables, attendance, assessments, grading, and report cards in connected workflows."}, {"title": "Fees and payments", "actionUrl": "/product/fees-finance", "actionLabel": "See fees and finance", "description": "Set up fee structures, generate bills, record and review payments, handle receipts, and view financial reports."}, {"title": "Communication", "actionUrl": "/product/communication", "actionLabel": "See communication", "description": "Share news and announcements, send messages, collect form responses, and manage notifications from within the school system."}, {"title": "Roles and branch control", "actionUrl": "/solutions", "actionLabel": "Learn about solutions", "description": "Use role-based permissions and branch-aware access so each person sees and manages what their responsibility requires."}, {"title": "Reports and accountability", "actionUrl": "/product", "actionLabel": "View product overview", "description": "Use reports, files, audit history, and support tools to keep school operations visible and traceable."}]}, {"text": "Create your school account, choose an available plan, and start setting up your school in School OS.", "type": "cta", "heading": "Ready to bring your school operations into one system?", "primaryUrl": "/pricing", "primaryLabel": "Get Started", "secondaryUrl": "/contact", "secondaryLabel": "Talk to us"}]	DRAFT	2026-12-07 13:38:55.259588+01	11111111-1111-1111-1111-111111111111
dc33d9fa-7b2a-4b26-971b-b194dd17d2a4	student-records	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Keep student information organized from admission onward", "ctaLabel": "View Pricing", "subheading": "School OS helps schools keep student profiles, admission details, guardian relationships, and related information in a structured system that authorized staff can access when needed.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Complete student profiles", "description": "Store and manage student details, admission information, and important records in one place."}, {"title": "Guardian relationships", "description": "Link parents and guardians to students so the school can manage contacts and family access appropriately."}, {"title": "School-aware records", "description": "Keep student information within the right school and branch context."}, {"title": "Connected to academics and finance", "description": "Use the same student record across attendance, classes, results, bills, and communication."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.368295+01	11111111-1111-1111-1111-111111111111
9859e27e-bdfa-4f77-bf76-3c1eab9bcffe	academic-management	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Build the academic structure your school runs on", "ctaLabel": "View Pricing", "subheading": "School OS helps schools set up the academic structure behind everyday teaching: sessions, terms, classes, subjects, and related assignments. This gives staff a consistent foundation for attendance, assessments, report cards, and scheduling.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Sessions and terms", "description": "Organize school calendars into academic sessions and terms."}, {"title": "Classes and subjects", "description": "Manage classes, class sections, and subjects so teaching activities are properly structured."}, {"title": "Teacher and class assignments", "description": "Assign teachers and subjects within the school's academic setup based on administrative workflows."}, {"title": "Connected downstream workflows", "description": "Use the same academic structure for timetables, attendance, assessments, assignments, and report cards."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.410783+01	11111111-1111-1111-1111-111111111111
864994a8-f165-480f-91ce-5e3dc2ab6efd	solutions	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "One platform, different responsibilities", "ctaLabel": "View Pricing", "subheading": "School OS gives each school team the tools they need, with access controlled by roles and permissions.", "secondaryUrl": "/product", "secondaryLabel": "Explore Product"}, {"text": "For school owners and proprietors", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Visibility across the school", "description": "Use dashboards, reports, and organized records to understand what is happening across administration, academics, and finance."}, {"title": "Control over access", "description": "Assign roles and permissions so staff can carry out their duties without exposing information they do not need."}, {"title": "Branch-aware management", "description": "Manage school branches within one system while keeping records and access scoped appropriately."}]}, {"text": "For administrators and principals", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Structured school setup", "description": "Manage sessions, terms, classes, subjects, users, and school settings from a central admin experience."}, {"title": "Day-to-day coordination", "description": "Support admissions, student records, timetables, attendance, communication, and reporting from connected modules."}, {"title": "Operational records", "description": "Keep files, reports, and audit history available for administrative follow-up."}]}, {"text": "For teachers and academic staff", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Teaching workflows", "description": "Access timetables, class information, attendance, assessments, grading, assignments, and report-card related tasks based on permissions."}, {"title": "Less manual repetition", "description": "Record academic work in the same system used by the school, reducing the need to move information between separate tools."}]}, {"text": "For bursars and accountants", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Fees and billing", "description": "Create fee structures, generate bills, and keep track of what students owe."}, {"title": "Payments and receipts", "description": "Record payments, review manual transfer proofs, verify or reject submitted payments, and issue receipts."}, {"title": "Financial reporting", "description": "View financial reports to understand collections and outstanding balances."}]}, {"text": "For parents and guardians", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Connected to the school", "description": "Parents can access information for linked children through the parent portal, including communication and billing-related information made available by the school."}, {"title": "Clear communication", "description": "News, announcements, messages, and forms help schools share information and collect responses."}]}, {"text": "Review available plans and start your School OS account.", "type": "cta", "heading": "Find the right setup for your school", "primaryUrl": "/pricing", "primaryLabel": "View Pricing", "secondaryUrl": "/contact", "secondaryLabel": "Contact us"}]	PUBLISHED	2026-12-07 13:38:55.318692+01	11111111-1111-1111-1111-111111111111
df68efdc-ba35-4f51-b7b1-d79574d17e73	attendance	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Make attendance records easier to keep and review", "ctaLabel": "View Pricing", "subheading": "Attendance needs to be recorded consistently and available when staff need it. School OS provides attendance workflows that help schools capture attendance records within the right class and school context.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Structured attendance records", "description": "Record attendance as part of the school's daily academic operations."}, {"title": "Class and term context", "description": "Keep attendance tied to the relevant school structure so records are easier to review."}, {"title": "Visible to authorized staff", "description": "Role-based access helps ensure attendance information is available to the right people."}, {"title": "Supports school follow-up", "description": "Use attendance records alongside student and academic information for better oversight."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.431794+01	11111111-1111-1111-1111-111111111111
af1e3387-ba5f-424b-9dec-410d99622dcb	assessments-grading	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Bring assessment records into a clear grading workflow", "ctaLabel": "View Pricing", "subheading": "School OS supports assessment and grading workflows so schools can manage academic results in a structured way. Authorized staff can record and review assessment-related information that contributes to student outcomes.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Assessment workflows", "description": "Manage assessments within the school's academic structure."}, {"title": "Grading records", "description": "Record and review grading information used for student results."}, {"title": "Connected to report cards", "description": "Use grading data as part of the school's report-card process."}, {"title": "Permission-based access", "description": "Control who can view, enter, or manage assessment and grading information."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.469169+01	11111111-1111-1111-1111-111111111111
4b564924-18af-444d-98dd-102ea34ae8b0	report-cards	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Turn academic records into structured report cards", "ctaLabel": "View Pricing", "subheading": "Report cards bring together important academic information for students and families. School OS supports report-card workflows connected to the school's classes, terms, assessments, and grading processes.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Connected academic data", "description": "Use existing academic records and grading workflows as the basis for report cards."}, {"title": "School workflow alignment", "description": "Prepare report cards within the school's term and class structure."}, {"title": "Controlled access", "description": "Permissions help determine who can work on or view report-card information."}, {"title": "Useful for school communication", "description": "Support clearer academic reporting to parents and guardians through school processes."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.48435+01	11111111-1111-1111-1111-111111111111
7541589d-228f-4fb7-b756-b5f783263701	fees-finance	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Handle school fees with clearer records", "ctaLabel": "View Pricing", "subheading": "School finances involve more than collecting money. School OS helps schools set up fees, generate bills, record payments, review transfer proofs, issue receipts, and understand financial activity through reports.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Fee structures", "description": "Create and manage the fees your school charges."}, {"title": "Bills", "description": "Generate bills for students based on school fee setups."}, {"title": "Payments and receipts", "description": "Record payments, review manual transfer submissions, verify or reject proofs, and issue receipts."}, {"title": "Financial reports", "description": "View reports that help school teams track collections and outstanding balances."}]}, {"type": "text", "content": "Schools can also configure payment-related settings used for manual transfer workflows, helping finance staff review submitted proofs with the right context."}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.500873+01	11111111-1111-1111-1111-111111111111
0b1c2989-2d84-4736-a6f0-de47c8f8b93f	parent-portal	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Keep parents connected to the right information", "ctaLabel": "View Pricing", "subheading": "School OS includes parent and guardian access so families can stay informed about linked children. Schools control what is shared and parents see information relevant to their relationship with the school.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Linked children", "description": "Parents and guardians can access information for students linked to them."}, {"title": "School communication", "description": "Receive school news, announcements, messages, and forms through the school's communication workflows."}, {"title": "Bills and payments context", "description": "Parents can view billing-related information made available by the school and follow supported payment instructions."}, {"title": "Role-appropriate access", "description": "Parent access is separate from staff administration and limited to relevant records."}]}, {"type": "text", "content": "School OS does not provide student accounts. Parent and guardian access is the way families view information shared by the school for linked children."}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.528653+01	11111111-1111-1111-1111-111111111111
297e30d4-8932-47a9-a5e4-4c1ff5cd60c5	communication	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Keep school communication organized", "ctaLabel": "View Pricing", "subheading": "Schools need clear ways to share information with staff, parents, and guardians. School OS includes communication tools for news, announcements, messages, forms, and notifications so important updates are easier to manage.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "News and announcements", "description": "Publish school updates and announcements for the appropriate audience."}, {"title": "Messages", "description": "Use in-system messaging workflows for school communication."}, {"title": "Forms", "description": "Create forms and collect responses for school information-gathering needs."}, {"title": "Notifications", "description": "Help users stay aware of relevant updates and actions in the system."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.548922+01	11111111-1111-1111-1111-111111111111
fd5cb082-817f-49ca-85f8-e46968ede111	assignments	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Manage assignments alongside class work", "ctaLabel": "View Pricing", "subheading": "School OS supports assignment workflows that help schools and teachers organize class work. Assignments can be managed within the school's academic structure and permissions.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Class-based assignments", "description": "Create assignments within the context of classes and subjects."}, {"title": "Teacher workflows", "description": "Support teachers with assignment management as part of their teaching responsibilities."}, {"title": "Organized academic records", "description": "Keep assignment information connected to the broader school academic system."}, {"title": "Permission-controlled", "description": "Access to assignment features depends on the user's role and permissions."}]}, {"type": "text", "content": "Students do not submit assignments through School OS student accounts. Assignment management is handled by authorized school users within the platform."}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.567463+01	11111111-1111-1111-1111-111111111111
e21d1d8a-8469-4582-9fa7-cade9793f949	library	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Keep library records in the same school system", "ctaLabel": "View Pricing", "subheading": "School OS includes library-related functionality so schools can manage library records as part of their wider operational system.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Library records", "description": "Manage library resources and related information in an organized way."}, {"title": "Connected school platform", "description": "Keep library operations alongside other school modules where appropriate."}, {"title": "Role-based access", "description": "Allow authorized staff to manage library information based on permissions."}]}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.587553+01	11111111-1111-1111-1111-111111111111
ae8a1cc5-0a04-4047-bc20-f4c335dd868c	multi-branch	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Manage more than one branch with clear boundaries", "ctaLabel": "View Pricing", "subheading": "For schools operating across more than one campus, School OS supports branch-aware management. Schools can structure records and access so people work within the right branch context.", "secondaryUrl": "/product", "secondaryLabel": "See all modules"}, {"text": "What this helps you do", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Branch structure", "description": "Organize school operations across multiple branches or campuses."}, {"title": "Branch-aware access", "description": "Use roles and permissions with branch context to control what users can see and manage."}, {"title": "Consistent workflows", "description": "Apply the same school processes across branches while keeping records organized."}, {"title": "Central oversight", "description": "Support school leadership with visibility across the school structure."}]}, {"type": "text", "content": "Branch availability and limits can depend on the school's selected plan and configuration."}, {"text": "Explore the full product or choose an available plan to get started.", "type": "cta", "heading": "See School OS in action", "primaryUrl": "/product", "primaryLabel": "Explore product", "secondaryUrl": "/pricing", "secondaryLabel": "Get Started"}]	DRAFT	2026-12-07 13:38:55.606597+01	11111111-1111-1111-1111-111111111111
f3e1e3bc-c5b4-4dd6-9645-98ef3ea13d64	faq	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Questions schools ask before getting started", "ctaLabel": "Contact us", "subheading": "Clear answers about how School OS is structured and how schools can begin.", "secondaryUrl": "/pricing", "secondaryLabel": "View Pricing"}, {"text": "Getting started", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "How do we start using School OS?", "description": "You can create a school account from the registration flow. After signing in, an administrator can set up the school structure, users, classes, and other modules."}, {"title": "Can we choose a plan during registration?", "description": "Yes. When you select an available plan on the pricing page, the plan selection is carried into the registration flow and validated by School OS."}, {"title": "Who can use School OS?", "description": "School OS is designed for school owners, administrators, principals, teachers, bursars or accountants, and parents or guardians. Access depends on roles and permissions."}]}, {"text": "Product and access", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Do students get School OS accounts?", "description": "No. Students do not have School OS accounts. Schools manage student records, and parents or guardians can access information for linked children through parent access."}, {"title": "Can we manage more than one branch?", "description": "School OS supports branch-aware school structures and permissions. Available branch capacity can depend on the selected plan and school setup."}, {"title": "Can we control what staff can see?", "description": "Yes. School OS uses roles and permissions so users can access the features and records relevant to their responsibilities."}]}, {"text": "Fees and plans", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "How is pricing shown?", "description": "The pricing page shows currently active public plans configured in School OS. If no public plans are available, the page shows an empty state and contact options."}, {"title": "Can we manage fees and payments?", "description": "Yes. School OS includes fee structures, billing, payment records, manual payment review, receipts, and financial reports."}]}, {"text": "Contact us and we will help you understand the right setup for your school.", "type": "cta", "heading": "Still have a question?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/pricing", "secondaryLabel": "View Pricing"}]	DRAFT	2026-12-07 13:38:55.62919+01	11111111-1111-1111-1111-111111111111
3d8556b5-aba3-4cbd-85cd-e5437eb3687e	downloads	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "School OS mobile access", "ctaLabel": "Contact us", "subheading": "Mobile access is being prepared for School OS users. This page will only list verified official downloads when they are available.", "secondaryUrl": "/pricing", "secondaryLabel": "Get started"}, {"text": "Current status", "type": "heading", "level": 2}, {"type": "text", "content": "School OS has a mobile application project in development (Kotlin Multiplatform for Android and iOS). Official store listings, APK downloads, and QR codes will be published here only when they are verified and publicly available. No public store or direct download links are listed at this time."}, {"type": "features", "items": [{"title": "Android", "description": "An Android app project exists in the School OS codebase. Public download availability will be listed here when an official release is published."}, {"title": "iOS", "description": "An iOS app project exists in the School OS codebase. App Store availability will be listed here only when an official listing is published."}, {"title": "Web access", "description": "School OS is also accessible through the web application for authorized users."}]}, {"text": "Use the web application or contact us for onboarding guidance.", "type": "cta", "heading": "Need access now?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/pricing", "secondaryLabel": "Create account"}]	DRAFT	2026-12-07 13:38:55.650805+01	11111111-1111-1111-1111-111111111111
36b5df9b-daaf-4283-a156-af54fd482b9e	security	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Security built around school responsibilities", "ctaLabel": "Contact us", "subheading": "School OS uses role-based access and school-scoped records to help protect sensitive school information.", "secondaryUrl": "/product", "secondaryLabel": "View Product"}, {"text": "Access controls", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Role-based permissions", "description": "Administrators can assign roles and permissions so users only access features and records relevant to their responsibilities."}, {"title": "School and branch context", "description": "School OS is designed as a multi-tenant system with school and branch-aware access controls."}, {"title": "Authentication and account controls", "description": "The platform includes authenticated access, password management flows, and administrative user controls."}]}, {"text": "Operational accountability", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Audit history", "description": "Audit and history features help schools review important actions recorded by the system."}, {"title": "Controlled administrative actions", "description": "Sensitive actions are limited by permissions and administrative roles."}]}, {"type": "text", "content": "For specific security questions or deployment details, contact the School OS team through the official contact channel."}, {"text": "Reach out to us for product and deployment questions.", "type": "cta", "heading": "Have a security question?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/our-story", "secondaryLabel": "Read our story"}]	DRAFT	2026-12-07 13:38:55.671434+01	11111111-1111-1111-1111-111111111111
359e2ff3-a5e3-47b3-a114-b137d502cc06	our-story	1	[{"type": "hero", "ctaUrl": "/product", "heading": "Why School OS exists", "ctaLabel": "Explore the product", "subheading": "School OS was built to help schools manage everyday operations with more clarity and less fragmentation.", "secondaryUrl": "/pricing", "secondaryLabel": "View Pricing"}, {"type": "text", "content": "Schools manage important work across administration, academics, finance, and communication. Too often, these tasks live in separate spreadsheets, paper records, and disconnected tools. That makes routine work harder and makes it difficult for school leaders to see the full picture."}, {"type": "text", "content": "School OS brings these workflows into one connected system. The goal is practical: help schools keep records organized, give staff the right access, support parents with relevant information, and make daily operations easier to manage."}, {"text": "The direction", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Practical school workflows", "description": "The product is shaped around real school activities such as admissions, classes, attendance, results, billing, and communication."}, {"title": "One connected system", "description": "Instead of treating each task as an isolated tool, School OS connects records across modules."}, {"title": "Built for school teams", "description": "Owners, administrators, teachers, bursars, and parents all have different responsibilities. School OS is designed to support those roles."}]}, {"text": "Explore product modules or view available plans.", "type": "cta", "heading": "See what School OS can manage", "primaryUrl": "/product", "primaryLabel": "View product", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	DRAFT	2026-12-07 13:38:55.690976+01	11111111-1111-1111-1111-111111111111
e0bdc68d-5cba-4113-9a73-ade420476316	about	10	[{"type": "hero", "ctaUrl": "/product", "heading": "Built to make school operations clearer", "ctaLabel": "See the product", "subheading": "School OS is a school management system designed to help schools run daily academic and administrative work from one organized platform."}, {"type": "text", "content": "Schools handle sensitive records and time-sensitive work every day. Student information, class schedules, attendance, assessments, fees, messages, and staff responsibilities all need to be accurate and easy to find. School OS brings these activities together so school teams can work with less confusion and better visibility."}, {"text": "What School OS stands for", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Clarity", "description": "Important school information should be easy to understand, easy to find, and available to the right people."}, {"title": "Structure", "description": "School work follows real workflows - admissions, classes, terms, attendance, billing, results, and communication. School OS is designed around those workflows."}, {"title": "Accountability", "description": "Role-based access, records, reports, and audit history help schools know who did what and when."}]}, {"text": "Who it is for", "type": "heading", "level": 2}, {"type": "text", "content": "School OS is designed for school owners, proprietors, principals, administrators, bursars, accountants, teachers, and parents or guardians. Each role can be given access that matches their responsibilities."}, {"text": "Explore the modules available in School OS or view current plans.", "type": "cta", "heading": "See how School OS fits your school", "primaryUrl": "/product", "primaryLabel": "Explore features", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	DRAFT	2026-12-07 14:13:48.598387+01	11111111-1111-1111-1111-111111111111
47fd0721-4986-4dfb-8b2e-affdff8befdc	about	11	[{"type": "hero", "ctaUrl": "/product", "heading": "Built to make school operations clearer", "ctaLabel": "See the product", "subheading": "School OS is a school management system designed to help schools run daily academic and administrative work from one organized platform."}, {"type": "text", "content": "Schools handle sensitive records and time-sensitive work every day. Student information, class schedules, attendance, assessments, fees, messages, and staff responsibilities all need to be accurate and easy to find. School OS brings these activities together so school teams can work with less confusion and better visibility."}, {"text": "What School OS stands for", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Clarity", "description": "Important school information should be easy to understand, easy to find, and available to the right people."}, {"title": "Structure", "description": "School work follows real workflows - admissions, classes, terms, attendance, billing, results, and communication. School OS is designed around those workflows."}, {"title": "Accountability", "description": "Role-based access, records, reports, and audit history help schools know who did what and when."}]}, {"text": "Who it is for", "type": "heading", "level": 2}, {"type": "text", "content": "School OS is designed for school owners, proprietors, principals, administrators, bursars, accountants, teachers, and parents or guardians. Each role can be given access that matches their responsibilities."}, {"text": "Explore the modules available in School OS or view current plans.", "type": "cta", "heading": "See how School OS fits your school", "primaryUrl": "/product", "primaryLabel": "Explore features", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	PUBLISHED	2026-12-07 14:15:59.897201+01	11111111-1111-1111-1111-111111111111
9b14e2e0-1c3c-4e7f-89bc-edf6572ae244	product	1	[{"type": "hero", "ctaUrl": "/pricing", "heading": "Everything your school manages, connected", "ctaLabel": "View Pricing", "subheading": "School OS organizes the core work of a school into clear modules that share the same records, permissions, and school structure.", "secondaryUrl": "/demo", "secondaryLabel": "Book a Demo"}, {"text": "Core modules", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Student records", "actionUrl": "/product/student-records", "actionLabel": "Learn more", "description": "Manage student profiles, admissions information, guardians, and linked records."}, {"title": "Academic management", "actionUrl": "/product/academic-management", "actionLabel": "Learn more", "description": "Set up sessions, terms, classes, subjects, and the academic structure behind daily teaching."}, {"title": "Attendance", "actionUrl": "/product/attendance", "actionLabel": "Learn more", "description": "Record and review attendance in a structured way for school teams."}, {"title": "Assessments and grading", "actionUrl": "/product/assessments-grading", "actionLabel": "Learn more", "description": "Manage assessment records and grading workflows used for student results."}, {"title": "Report cards", "actionUrl": "/product/report-cards", "actionLabel": "Learn more", "description": "Prepare report-card outputs based on the school's academic and result workflows."}, {"title": "Fees and finance", "actionUrl": "/product/fees-finance", "actionLabel": "Learn more", "description": "Handle fee structures, bills, payments, receipts, and financial reports."}, {"title": "Parent portal", "actionUrl": "/product/parent-portal", "actionLabel": "Learn more", "description": "Give parents and guardians access to information for linked children."}, {"title": "Communication", "actionUrl": "/product/communication", "actionLabel": "Learn more", "description": "Use news, announcements, messages, forms, and notifications to keep people informed."}, {"title": "Assignments", "actionUrl": "/product/assignments", "actionLabel": "Learn more", "description": "Create and manage assignments for classes and subjects as part of teaching workflows."}, {"title": "Library", "actionUrl": "/product/library", "actionLabel": "Learn more", "description": "Manage library resources and related school records."}, {"title": "Multi-branch management", "actionUrl": "/product/multi-branch", "actionLabel": "Learn more", "description": "Operate multiple school branches with branch-aware structure and access."}]}, {"text": "Plans are configured in School OS and shown on the pricing page when available.", "type": "cta", "heading": "Start with the plan that fits your school", "primaryUrl": "/pricing", "primaryLabel": "See Pricing", "secondaryUrl": "/contact", "secondaryLabel": "Contact us"}]	PUBLISHED	2026-12-07 13:38:55.346754+01	11111111-1111-1111-1111-111111111111
245104ad-0707-4126-9c94-35c9cda00606	security	2	[{"type": "hero", "ctaUrl": "/contact", "heading": "Security built around real school responsibilities", "ctaLabel": "Contact us", "subheading": "School OS is designed to protect sensitive school information by controlling who can access it, what they can do, and where their access applies. The platform combines role-based permissions, school and branch scoping, authenticated access, and activity records to support safe day-to-day operations.", "secondaryUrl": "/product", "secondaryLabel": "View Product"}, {"type": "text", "content": "Schools manage sensitive information every day: student records, family contacts, staff details, attendance, academic results, bills, payment records, messages, and internal documents. Security in School OS is designed around this reality. Instead of giving everyone the same access, the system helps schools assign the right level of access to the right person, within the right school and branch context."}, {"text": "Access controls", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Role-based permissions", "description": "Administrators can assign roles and permissions so users only access features and records relevant to their responsibilities. For example, a bursar can work with fees and payments, while a teacher can work with academic activities assigned to them."}, {"title": "School and branch scoping", "description": "School OS is built as a multi-tenant system. School data is scoped to the school, and where branches are used, access can be limited by branch context. This helps prevent users from seeing records outside their authorized scope."}, {"title": "Separate user experiences", "description": "The platform provides separate experiences for school staff and parents/guardians. Parent access is limited to information made available for linked children, while administrative tools remain available only to authorized staff users."}, {"title": "Controlled administrative actions", "description": "Sensitive actions are protected by permission checks. Administrative functions such as managing users, settings, CMS content, and operational records are limited to authorized roles."}]}, {"text": "Authentication and account protection", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Authenticated access", "description": "Users sign in before accessing protected areas of the system. Public website content is separate from authenticated school and admin areas."}, {"title": "Password and account recovery controls", "description": "School OS includes password management and account recovery flows so schools can handle normal account access issues without sharing accounts."}, {"title": "Administrative security options", "description": "Administrative accounts support additional security controls, including two-factor authentication settings where enabled for admin users."}]}, {"text": "Accountability and operational visibility", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Audit history", "description": "The system records important administrative and operational actions in audit/history views. This helps schools review who performed an action and when it happened."}, {"title": "Traceable records", "description": "Key workflows such as billing, payments, approvals, and content publishing keep records that support follow-up and accountability."}, {"title": "File and content controls", "description": "Uploaded files and CMS media are managed through system permissions. Public access is intended only for content or files that have been explicitly made public."}]}, {"text": "Responsible use by schools", "type": "heading", "level": 2}, {"type": "text", "content": "Technology controls work best when schools also follow good operational practices. We recommend assigning roles carefully, reviewing user access regularly, removing access when staff roles change, using strong passwords, and enabling available security options for administrative accounts. Schools should also confirm that the people using the system are trained to handle student and family data responsibly."}, {"type": "text", "content": "For specific security questions, deployment details, or data-handling requirements, contact the School OS team through the official contact channel. We can provide product and implementation information relevant to your school's setup."}, {"text": "Reach out to discuss access controls, deployment, or school data-handling requirements.", "type": "cta", "heading": "Have a security question?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/our-story", "secondaryLabel": "Read our story"}]	PUBLISHED	2026-12-07 15:41:15.214564+01	11111111-1111-1111-1111-111111111111
8c1a4322-aef4-48d1-acc1-ca4e6908fdd5	our-story	2	[{"type": "hero", "ctaUrl": "/product", "heading": "Why School OS exists", "ctaLabel": "Explore the product", "subheading": "School OS was built to help schools manage everyday operations with more clarity, less fragmentation, and better accountability. The goal is simple: give school teams one connected system for the work they already do every day.", "secondaryUrl": "/pricing", "secondaryLabel": "View Pricing"}, {"type": "text", "content": "Schools carry out important work across administration, academics, finance, and communication. A typical day can include admitting a new student, updating class lists, taking attendance, preparing results, issuing bills, confirming payments, answering parent questions, and sharing announcements. When these tasks live in separate spreadsheets, paper records, WhatsApp threads, and disconnected tools, routine work becomes harder than it should be."}, {"type": "text", "content": "Fragmented systems create practical problems. Staff enter the same information more than once. Records become difficult to verify. Parents do not always know where to get accurate information. School leaders struggle to see the full picture because academic, financial, and administrative data are stored in different places. School OS was created to solve that problem by bringing these workflows into one organized platform."}, {"text": "The problem we set out to solve", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Scattered school records", "description": "Student details, staff records, fee information, and academic data should not be difficult to find. School OS keeps these records connected so authorized users can work from the same source of information."}, {"title": "Manual, repetitive work", "description": "Schools often repeat the same tasks across multiple tools. By connecting modules such as admissions, classes, attendance, billing, and reporting, School OS reduces avoidable duplication."}, {"title": "Limited visibility", "description": "School owners and administrators need clear oversight. School OS supports this with structured records, reports, role-based access, and audit history for important actions."}]}, {"text": "What School OS is designed to do", "type": "heading", "level": 2}, {"type": "text", "content": "School OS is designed around real school workflows. It supports student and staff records, academic setup, attendance, assessments, grading, report cards, fees and payments, communication, parent access, files, and administrative controls. Each module is useful on its own, but the real value comes from how they work together. A student record can connect to class placement, attendance, results, bills, and parent communication without needing to rebuild the same information in different systems."}, {"type": "features", "items": [{"title": "Practical school workflows", "description": "The product is shaped around the daily activities schools actually manage: admissions, classes, attendance, results, billing, communication, and administration."}, {"title": "One connected system", "description": "Instead of treating each task as an isolated tool, School OS connects records across modules so school teams can work with better context."}, {"title": "Built for school teams", "description": "Owners, administrators, teachers, bursars, and parents have different responsibilities. School OS uses roles and permissions to support those differences."}, {"title": "Ready to grow with the school", "description": "From a single school setup to branch-aware operations, School OS is designed to give schools a structured foundation they can build on."}]}, {"text": "Where we are focused", "type": "heading", "level": 2}, {"type": "text", "content": "Our focus is to keep improving the everyday experience for schools: clearer workflows, better visibility, reliable records, and tools that help school teams do their work with confidence. As School OS grows, the priority remains the same - build practical software that fits how schools operate."}, {"text": "Explore the product modules, review available plans, or talk to us about your school setup.", "type": "cta", "heading": "See what School OS can manage", "primaryUrl": "/product", "primaryLabel": "View product", "secondaryUrl": "/pricing", "secondaryLabel": "View pricing"}]	PUBLISHED	2026-12-07 15:41:15.303869+01	11111111-1111-1111-1111-111111111111
c9404949-66ca-47a8-a407-ca28a4758434	privacy-policy	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Privacy Policy", "ctaLabel": "Contact us", "subheading": "This policy explains how School OS handles information when schools, staff, parents, guardians, and website visitors use our platform and website. It is intended to be clear and practical, and it reflects how the School OS product works.", "secondaryUrl": "/security", "secondaryLabel": "Security"}, {"type": "text", "content": "Last updated: 2026-12-07. School OS is a school management system used by schools to manage administrative, academic, financial, and communication workflows. The information handled in School OS depends on how a school uses the product and what information the school or its authorized users enter into the system."}, {"text": "Information we handle", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Account and profile information", "description": "When users create or are given accounts, School OS may handle names, email addresses, phone numbers, roles, school affiliation, branch affiliation, login credentials, and related account settings."}, {"title": "School and operational records", "description": "Schools may store information needed to run operations, including school profile details, staff records, student records, guardian contacts, class and academic records, attendance, assessments, grades, report-card data, fees, bills, payment records, and support records."}, {"title": "Communication and submitted content", "description": "The system may handle messages, announcements, news posts, form responses, support requests, and other content submitted by authorized users through School OS."}, {"title": "Files and uploads", "description": "Schools and users may upload files such as documents, images, payment proofs, and other records. Uploaded files are stored and made available according to system permissions and the school's use of the platform."}, {"title": "Technical and usage information", "description": "When the platform is used, we may process technical information needed to operate the service, such as device/browser requests, IP-related request data, authentication events, audit logs, and system activity records for security and troubleshooting."}]}, {"text": "How information is used", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Provide the service", "description": "We use information to operate School OS, authenticate users, display the right records to the right people, and support school workflows such as academics, billing, communication, and reporting."}, {"title": "Security and access control", "description": "Information is used to enforce role-based permissions, school and branch scoping, account protection, and audit/history records for important actions."}, {"title": "Support and communication", "description": "We may use contact details and submitted information to respond to support requests, service enquiries, onboarding questions, and important product or account communications."}, {"title": "Improvement and reliability", "description": "We may use operational and usage information to maintain, troubleshoot, and improve the reliability and usability of School OS."}]}, {"text": "How access is controlled", "type": "heading", "level": 2}, {"type": "text", "content": "School OS uses role-based access controls and school/branch scoping. This means users should only see information they are authorized to access. For example, parents/guardians are intended to access information for linked children made available by the school, while staff access depends on assigned roles and permissions. Schools are responsible for managing the roles and access they assign to their users."}, {"text": "Sharing of information", "type": "heading", "level": 2}, {"type": "text", "content": "School information entered into School OS is primarily managed by the school that uses the system. We do not sell personal information. Information may be accessed by authorized school users based on permissions, and by School OS personnel only as needed to provide support, maintain the service, or handle legitimate operational needs. Information may also be disclosed when required by applicable law or to protect the security and integrity of the service."}, {"text": "Data retention and school responsibility", "type": "heading", "level": 2}, {"type": "text", "content": "Schools control much of the data they enter into School OS, including student, staff, and operational records. Retention of records may depend on the school's configuration, operational needs, and legal obligations. Schools should review their own data-handling practices and ensure they have the right to collect and use the information they enter into the system."}, {"text": "Your choices and questions", "type": "heading", "level": 2}, {"type": "text", "content": "If you are a school user, parent, or guardian and have questions about information stored in School OS, you should first contact the school that manages the account or record. For questions about this policy or how School OS handles platform-level information, contact us through the official School OS contact channel."}, {"text": "Contact the School OS team for product and data-handling questions.", "type": "cta", "heading": "Questions about privacy?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/security", "secondaryLabel": "View security"}]	PUBLISHED	2026-12-07 15:44:00.926761+01	11111111-1111-1111-1111-111111111111
33e15ab7-dcde-4aea-a217-16dfa8a0237f	terms-of-service	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Terms of Service", "ctaLabel": "Contact us", "subheading": "These terms govern access to and use of the School OS website, applications, and school management platform. By using School OS, you agree to use the service responsibly and in accordance with these terms.", "secondaryUrl": "/privacy-policy", "secondaryLabel": "Privacy Policy"}, {"type": "text", "content": "Last updated: 2026-12-07. School OS provides software tools for school administration, academics, finance, communication, and related workflows. These terms apply to visitors to the public website and to authorized users of the School OS platform."}, {"text": "Using School OS", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Authorized use", "description": "You may use School OS only for lawful school-related and business-related purposes. You must have the authority to use the system on behalf of the school or organization you represent."}, {"title": "Accounts and credentials", "description": "Users are responsible for keeping login credentials secure and for activity that occurs under their accounts. Schools should assign accounts to individual users and avoid shared credentials where possible."}, {"title": "Accurate information", "description": "Schools and users are responsible for the accuracy of the information they enter into School OS, including student records, staff details, financial records, messages, and uploaded files."}, {"title": "Permissions and roles", "description": "School administrators are responsible for assigning appropriate roles and permissions to users and for reviewing access when responsibilities change."}]}, {"text": "School data and responsibilities", "type": "heading", "level": 2}, {"type": "text", "content": "Schools retain responsibility for the data they collect and manage in School OS. This includes obtaining any permissions or consents required to store student, guardian, staff, and other records in the system. Schools should use School OS in a way that aligns with their own policies and applicable obligations."}, {"text": "Acceptable use", "type": "heading", "level": 2}, {"type": "text", "content": "You must not misuse School OS. This includes attempting unauthorized access, interfering with the service, uploading malicious content, using the platform for unlawful purposes, or attempting to access data outside your authorized school, branch, or role scope. See our Acceptable Use Policy for more detail."}, {"text": "Service availability and changes", "type": "heading", "level": 2}, {"type": "text", "content": "We work to keep School OS reliable and useful, but the service may change over time. Features may be updated, improved, or modified. We may also perform maintenance or updates that temporarily affect availability. Public plan availability and pricing are managed through School OS and may change."}, {"text": "Intellectual property", "type": "heading", "level": 2}, {"type": "text", "content": "School OS, including its software, design, branding, and content provided by us, is owned by School OS or its licensors and is protected by applicable intellectual property laws. These terms do not give you ownership of the School OS platform."}, {"text": "Suspension or termination", "type": "heading", "level": 2}, {"type": "text", "content": "We may suspend or restrict access to School OS where necessary to protect the service, respond to misuse, address security concerns, or comply with legal requirements. Schools may stop using the service according to their agreement or account arrangements."}, {"text": "Disclaimers and limits", "type": "heading", "level": 2}, {"type": "text", "content": "School OS is provided as a software platform to support school operations. While we aim for accuracy and reliability, schools should review important records, reports, financial information, and communications before relying on them for official decisions. Nothing on the public website should be taken as legal, financial, or regulatory advice."}, {"text": "Contact", "type": "heading", "level": 2}, {"type": "text", "content": "If you have questions about these terms, contact the School OS team through the official contact channel."}, {"text": "Contact us if you have questions about using School OS.", "type": "cta", "heading": "Need clarification?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/acceptable-use-policy", "secondaryLabel": "Acceptable Use Policy"}]	PUBLISHED	2026-12-07 15:44:01.041851+01	11111111-1111-1111-1111-111111111111
0ecb7421-750d-4efb-aa91-31b2cf6968b4	acceptable-use-policy	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Acceptable Use Policy", "ctaLabel": "Contact us", "subheading": "School OS is used to manage sensitive school information and daily operations. This policy sets out the basic rules for using the platform safely, lawfully, and responsibly.", "secondaryUrl": "/terms-of-service", "secondaryLabel": "Terms of Service"}, {"type": "text", "content": "Last updated: 2026-12-07. This Acceptable Use Policy applies to all users of School OS, including school owners, administrators, staff, parents/guardians, and anyone accessing the public website or platform."}, {"text": "Expected use", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Use the platform for legitimate school operations", "description": "School OS should be used for school administration, academics, communication, finance, reporting, and related activities authorized by the school."}, {"title": "Protect account access", "description": "Keep your login details confidential, use strong passwords, and sign out on shared devices where appropriate. Do not share accounts unless the school has an approved operational reason and understands the risk."}, {"title": "Respect roles and permissions", "description": "Only access information and features you are authorized to use. Do not attempt to bypass role, school, or branch restrictions."}, {"title": "Handle student and family data carefully", "description": "Treat student, guardian, staff, and financial information as sensitive. Only upload, view, or share such information when there is a legitimate school purpose."}]}, {"text": "Prohibited activities", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Unauthorized access", "description": "Do not attempt to access accounts, records, files, or systems without permission. Do not probe, scan, or test the platform in a way that disrupts service or bypasses security."}, {"title": "Misuse of content or data", "description": "Do not upload unlawful, harmful, misleading, or infringing content. Do not use School OS to store or distribute malware, spam, or abusive material."}, {"title": "Interference with the service", "description": "Do not disrupt or attempt to disrupt the operation of School OS, including by overloading systems, altering requests, or exploiting vulnerabilities."}, {"title": "Improper use of school records", "description": "Do not export, copy, or share school records outside approved school processes. Schools are responsible for setting internal rules for data handling by their staff."}]}, {"text": "Reporting concerns", "type": "heading", "level": 2}, {"type": "text", "content": "If you believe an account has been compromised, notice unauthorized access, or find a security or misuse issue, contact the school administrator and the School OS team as soon as possible through the official contact channel."}, {"text": "Enforcement", "type": "heading", "level": 2}, {"type": "text", "content": "Violations of this policy may result in access restrictions, account suspension, investigation, or other actions needed to protect the school, users, and the School OS platform."}, {"text": "Contact us if you need to report misuse or a security concern.", "type": "cta", "heading": "Need to report an issue?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/security", "secondaryLabel": "Security"}]	PUBLISHED	2026-12-07 15:44:01.104698+01	11111111-1111-1111-1111-111111111111
c4834ab7-797e-4a66-98c9-b2c3a426fe6c	cookie-policy	1	[{"type": "hero", "ctaUrl": "/contact", "heading": "Cookie Policy", "ctaLabel": "Contact us", "subheading": "This policy explains how School OS uses cookies and similar technologies when you visit our website or use the platform.", "secondaryUrl": "/privacy-policy", "secondaryLabel": "Privacy Policy"}, {"type": "text", "content": "Last updated: 2026-12-07. Cookies are small pieces of data stored on your device by a website or application. Similar technologies may include local storage, session storage, and tokens used to keep you signed in or remember preferences."}, {"text": "How School OS uses cookies and similar technologies", "type": "heading", "level": 2}, {"type": "features", "items": [{"title": "Essential functionality", "description": "Some cookies or storage mechanisms are needed for the platform to work properly. For example, they may help keep you signed in, maintain a secure session, or remember basic application state."}, {"title": "Security", "description": "We may use cookies and related technologies to protect accounts, detect suspicious activity, and support secure authentication flows."}, {"title": "Preferences", "description": "Some settings may be stored to remember choices such as interface preferences or session-related options, where applicable."}, {"title": "Performance and reliability", "description": "Limited technical information may be processed to help us understand service performance, diagnose issues, and keep the platform reliable."}]}, {"text": "What you can do", "type": "heading", "level": 2}, {"type": "text", "content": "You can control cookies through your browser settings. If you disable certain cookies or storage, some parts of School OS may not work correctly, especially sign-in and other authenticated features."}, {"text": "Public website and platform", "type": "heading", "level": 2}, {"type": "text", "content": "The School OS public website and the authenticated platform may use different technologies depending on the feature you are using. Public pages are intended to provide product information, while authenticated areas use session-related technologies to protect access to school data."}, {"text": "Questions", "type": "heading", "level": 2}, {"type": "text", "content": "If you have questions about how cookies or similar technologies are used in School OS, contact us through the official contact channel."}, {"text": "Contact the School OS team for more information.", "type": "cta", "heading": "Questions about cookies?", "primaryUrl": "/contact", "primaryLabel": "Contact us", "secondaryUrl": "/terms-of-service", "secondaryLabel": "Terms of Service"}]	PUBLISHED	2026-12-07 15:44:01.163132+01	11111111-1111-1111-1111-111111111111
\.


--
-- Data for Name: cms_pages; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_pages (slug, title, status, seo_title, seo_meta_description, og_title, og_description, og_image, canonical_url, is_indexable, current_published_version_id, current_draft_version_id, published_at, updated_at, updated_by) FROM stdin;
report-cards	Report Cards	DRAFT	Report Cards | School OS	Prepare student report cards using School OS academic and grading workflows.	Report Cards | School OS	Turn academic records into structured report-card outputs within School OS.	\N	\N	t	\N	4b564924-18af-444d-98dd-102ea34ae8b0	\N	2026-12-07 13:38:55.486353+01	11111111-1111-1111-1111-111111111111
fees-finance	Fees & Finance	DRAFT	School Fees and Finance | School OS	Manage fee structures, bills, payments, receipts, and financial reports in School OS.	School Fees and Finance | School OS	Handle school fees, bills, payments, receipts, and financial reports in one connected system.	\N	\N	t	\N	7541589d-228f-4fb7-b756-b5f783263701	\N	2026-12-07 13:38:55.502415+01	11111111-1111-1111-1111-111111111111
parent-portal	Parent Portal	DRAFT	Parent Portal | School OS	Give parents and guardians access to linked student information and school communication in School OS.	Parent Portal | School OS	A parent-facing portal for linked children, school communication, and billing information shared by the school.	\N	\N	t	\N	0b1c2989-2d84-4736-a6f0-de47c8f8b93f	\N	2026-12-07 13:38:55.531173+01	11111111-1111-1111-1111-111111111111
communication	Communication	DRAFT	School Communication | School OS	Send news, announcements, messages, forms, and notifications with School OS.	School Communication | School OS	Keep school updates, messages, forms, and notifications organized in one system.	\N	\N	t	\N	297e30d4-8932-47a9-a5e4-4c1ff5cd60c5	\N	2026-12-07 13:38:55.550931+01	11111111-1111-1111-1111-111111111111
assignments	Assignments	DRAFT	Assignments | School OS	Create and manage school assignments as part of teaching workflows in School OS.	Assignments | School OS	Manage class assignments within the school's academic structure and permissions.	\N	\N	t	\N	fd5cb082-817f-49ca-85f8-e46968ede111	\N	2026-12-07 13:38:55.568458+01	11111111-1111-1111-1111-111111111111
library	Library	DRAFT	Library Management | School OS	Manage library resources and records in School OS.	Library Management | School OS	Keep library records connected to the same school system.	\N	\N	t	\N	e21d1d8a-8469-4582-9fa7-cade9793f949	\N	2026-12-07 13:38:55.589574+01	11111111-1111-1111-1111-111111111111
multi-branch	Multi-Branch Management	DRAFT	Multi-Branch School Management | School OS	Manage multiple school branches with branch-aware structure and access controls in School OS.	Multi-Branch School Management | School OS	Operate multiple school branches with clear boundaries, permissions, and consistent workflows.	\N	\N	t	\N	ae8a1cc5-0a04-4047-bc20-f4c335dd868c	\N	2026-12-07 13:38:55.607611+01	11111111-1111-1111-1111-111111111111
faq	Frequently Asked Questions	DRAFT	School OS FAQ | Common Questions	Answers to common questions about School OS, school setup, users, plans, and daily operations.	School OS FAQ | Common Questions	Common questions about getting started with School OS, access, plans, and school workflows.	\N	\N	t	\N	f3e1e3bc-c5b4-4dd6-9645-98ef3ea13d64	\N	2026-12-07 13:38:55.630213+01	11111111-1111-1111-1111-111111111111
downloads	Mobile Access	DRAFT	School OS Mobile Access | Downloads	Learn about School OS mobile access and available app downloads when official releases are published.	School OS Mobile Access | Downloads	Official School OS mobile download links will be listed here only when they are verified and publicly available.	\N	\N	t	\N	3d8556b5-aba3-4cbd-85cd-e5437eb3687e	\N	2026-12-07 13:38:55.652801+01	11111111-1111-1111-1111-111111111111
product	Product Overview	PUBLISHED	School OS Product | Modules for School Management	Explore School OS modules for student records, academics, attendance, grading, fees, communication, reports, and administration.	School OS Product | Modules for School Management	A connected set of modules for running school academics, administration, finance, and communication.	\N	\N	t	9b14e2e0-1c3c-4e7f-89bc-edf6572ae244	\N	2026-12-07 15:34:46.235626+01	2026-12-07 15:34:46.238628+01	11111111-1111-1111-1111-111111111111
home	School OS	DRAFT	School OS | School Management System for Modern Schools	School OS helps schools manage admissions, academics, attendance, fees, communication, and administration in one organized system.	School OS | School Management System for Modern Schools	Bring student records, academics, fees, communication, and school administration into one connected platform.	\N	\N	t	\N	bdaeb8c1-68ea-4411-a415-cd44c7764937	\N	2026-12-07 13:38:55.267544+01	11111111-1111-1111-1111-111111111111
about	About School OS	PUBLISHED	About School OS | One Organized System for Schools	Learn what School OS is built to do: help schools manage academic, administrative, financial, and communication work in one connected platform.	About School OS | One Organized System for Schools	A school management system built around real school workflows.	\N	\N	t	47fd0721-4986-4dfb-8b2e-affdff8befdc	\N	2026-12-07 14:23:33.994843+01	2026-12-07 14:23:33.995857+01	11111111-1111-1111-1111-111111111111
our-story	Our Story	PUBLISHED	Our Story | School OS	Learn why School OS was built and how it helps schools manage academics, administration, finance, and communication in one connected system.	Our Story | School OS	School OS was built to help schools replace fragmented tools with one organized system for daily school operations.	\N	\N	t	8c1a4322-aef4-48d1-acc1-ca4e6908fdd5	\N	2026-12-07 15:41:15.327462+01	2026-12-07 15:41:15.328439+01	11111111-1111-1111-1111-111111111111
student-records	Student Records	DRAFT	Student Records | School OS	Manage student profiles, admissions details, guardians, and school records in one place with School OS.	Student Records | School OS	Keep student profiles, admissions details, and guardian relationships organized in one system.	\N	\N	t	\N	dc33d9fa-7b2a-4b26-971b-b194dd17d2a4	\N	2026-12-07 13:38:55.370297+01	11111111-1111-1111-1111-111111111111
academic-management	Academic Management	DRAFT	Academic Management | School OS	Manage academic sessions, terms, classes, subjects, and school structure with School OS.	Academic Management | School OS	Set up the academic structure your school needs for classes, subjects, timetables, and results.	\N	\N	t	\N	9859e27e-bdfa-4f77-bf76-3c1eab9bcffe	\N	2026-12-07 13:38:55.412784+01	11111111-1111-1111-1111-111111111111
attendance	Attendance	DRAFT	Attendance Management | School OS	Record and review student attendance with structured school workflows in School OS.	Attendance Management | School OS	Capture and review attendance records in the right class and school context.	\N	\N	t	\N	df68efdc-ba35-4f51-b7b1-d79574d17e73	\N	2026-12-07 13:38:55.434579+01	11111111-1111-1111-1111-111111111111
assessments-grading	Assessments & Grading	DRAFT	Assessments and Grading | School OS	Manage assessments and grading workflows that feed into student results and report cards in School OS.	Assessments and Grading | School OS	Handle assessment records and grading in a structured workflow connected to report cards.	\N	\N	t	\N	af1e3387-ba5f-424b-9dec-410d99622dcb	\N	2026-12-07 13:38:55.471166+01	11111111-1111-1111-1111-111111111111
solutions	Solutions	PUBLISHED	School OS Solutions | Built for School Teams	See how School OS supports school owners, administrators, teachers, bursars, and parents with role-based school management workflows.	School OS Solutions | Built for School Teams	Role-based school management for owners, administrators, teachers, finance teams, and parents.	\N	\N	t	864994a8-f165-480f-91ce-5e3dc2ab6efd	\N	2026-12-07 13:49:46.324008+01	2026-12-07 13:49:46.325007+01	11111111-1111-1111-1111-111111111111
security	Security	PUBLISHED	School OS Security | Access, Roles, and Data Controls	See how School OS protects school information with role-based access, school and branch scoping, authentication controls, and audit history.	School OS Security | Access, Roles, and Data Controls	Practical security controls for school operations: permissions, scoped access, authentication, and accountability.	\N	\N	t	245104ad-0707-4126-9c94-35c9cda00606	\N	2026-12-07 15:41:15.245456+01	2026-12-07 15:41:15.246502+01	11111111-1111-1111-1111-111111111111
privacy-policy	Privacy Policy	PUBLISHED	Privacy Policy | School OS	Learn how School OS handles account, school, student, and usage information in the course of providing school management services.	Privacy Policy | School OS	How School OS collects, uses, and protects information used in school operations.	\N	\N	t	c9404949-66ca-47a8-a407-ca28a4758434	\N	2026-12-07 15:44:00.989675+01	2026-12-07 15:44:00.989675+01	11111111-1111-1111-1111-111111111111
terms-of-service	Terms of Service	PUBLISHED	Terms of Service | School OS	Read the terms that govern use of the School OS website, platform, and related services.	Terms of Service | School OS	The rules and responsibilities for using School OS.	\N	\N	t	33e15ab7-dcde-4aea-a217-16dfa8a0237f	\N	2026-12-07 15:44:01.067234+01	2026-12-07 15:44:01.067234+01	11111111-1111-1111-1111-111111111111
acceptable-use-policy	Acceptable Use Policy	PUBLISHED	Acceptable Use Policy | School OS	Rules for using School OS responsibly and protecting school data, users, and system integrity.	Acceptable Use Policy | School OS	Guidelines for responsible use of School OS by schools, staff, and authorized users.	\N	\N	t	0ecb7421-750d-4efb-aa91-31b2cf6968b4	\N	2026-12-07 15:44:01.12687+01	2026-12-07 15:44:01.12687+01	11111111-1111-1111-1111-111111111111
cookie-policy	Cookie Policy	PUBLISHED	Cookie Policy | School OS	Learn how School OS uses cookies and similar technologies for authentication, security, and site functionality.	Cookie Policy | School OS	How School OS uses cookies and similar technologies.	\N	\N	t	c4834ab7-797e-4a66-98c9-b2c3a426fe6c	\N	2026-12-07 15:44:01.18465+01	2026-12-07 15:44:01.185651+01	11111111-1111-1111-1111-111111111111
\.


--
-- Data for Name: cms_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cms_settings (key, value_json, updated_at, updated_by) FROM stdin;
\.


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
15	14	subscription plan resources	SQL	V14__subscription_plan_resources.sql	-684099112	postgres	2026-11-22 15:20:22.791975	76	t
16	15	subscription extra resources	SQL	V15__subscription_extra_resources.sql	-1207393903	postgres	2026-11-22 16:22:10.382887	53	t
17	16	subscription gateway platform settings	SQL	V16__subscription_gateway_platform_settings.sql	-2965636	postgres	2026-11-22 17:48:08.514359	13	t
18	17	docs publishing permissions	SQL	V17__docs_publishing_permissions.sql	751226563	postgres	2026-11-27 08:49:28.912984	25	t
19	18	subscription plan configuration	SQL	V18__subscription_plan_configuration.sql	-1801502506	postgres	2026-11-27 21:42:41.559122	50	t
20	19	subscription lifecycle	SQL	V19__subscription_lifecycle.sql	-1087576118	postgres	2026-11-27 21:42:41.645855	83	t
21	20	remove unimplemented entitlements	SQL	V20__remove_unimplemented_entitlements.sql	318543827	postgres	2026-11-28 09:53:09.89381	94	t
22	21	gate plan entitlement	SQL	V21__gate_plan_entitlement.sql	114753274	postgres	2026-12-01 17:33:38.058532	107	t
23	22	website cms	SQL	V22__website_cms.sql	-1589360079	postgres	2026-12-05 01:08:59.606948	317	t
24	23	cms contact outbox	SQL	V23__cms_contact_outbox.sql	-1353502489	postgres	2026-12-05 01:14:38.319825	208	t
25	24	grant cms permissions to super admin	SQL	V24__grant_cms_permissions_to_super_admin.sql	-1961320003	postgres	2026-12-06 20:53:34.231125	38	t
27	26	cms article permissions	SQL	V26__cms_article_permissions.sql	-1113993280	postgres	2026-12-06 23:21:38.346832	53	t
26	25	cms articles foundation	SQL	V25__cms_articles_foundation.sql	1256256176	postgres	2026-12-06 23:21:37.723827	515	t
28	27	school discovery	SQL	V27__school_discovery.sql	1242314441	postgres	2026-12-08 13:32:25.582714	337	t
\.


--
-- Data for Name: payments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.payments (id, organization_id, subscription_id, amount, currency, status, provider, provider_reference, payment_method, paid_at, metadata, created_at, updated_at) FROM stdin;
c237429b-da4b-4d92-ae2b-d2c8aefdaa73	10000000-0000-4000-8000-000000000001	0c4d88e4-6ab1-482a-aac9-39bc42b70375	180000.00	NGN	REFUNDED	MANUAL	SUB-8439F9E4-3A0D-4A5C-9E89-65574F1DBAAD	\N	2026-11-28 17:31:27.857254+01	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000001", "instalmentNumber": 1, "lastWebhookEvent": "manual.verify", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "0c4d88e4-6ab1-482a-aac9-39bc42b70375"}	2026-11-28 15:39:12.406906+01	2026-11-28 17:32:14.894996+01
7ddd4281-6e7a-42be-98be-2adb5d974398	10000000-0000-4000-8000-000000000001	aa2675b0-b246-4b4b-8c93-736c98b5ae25	180000.00	NGN	REFUNDED	MANUAL	SUB-A6FB10CB-E8D8-417C-BE67-3AB6DCE5FE55	\N	2026-11-28 17:31:39.334511+01	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000001", "instalmentNumber": 1, "lastWebhookEvent": "manual.verify", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "aa2675b0-b246-4b4b-8c93-736c98b5ae25"}	2026-11-28 15:38:53.992413+01	2026-11-28 17:32:26.159217+01
c10e2868-43b2-4320-8721-a1c1fe9cbaca	10000000-0000-4000-8000-000000000002	\N	180000.00	NGN	FAILED	MANUAL	SUB-E8FDC7B3-990A-48CC-A3E4-3FB800E00592	\N	\N	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002", "rejectionReason": "Just Testing rejection hehehe", "instalmentNumber": 1, "billingArrangement": "FULL_UPFRONT"}	2026-11-28 18:05:45.613833+01	2026-11-28 19:49:39.180565+01
dabd0f60-ca18-456b-9103-7182df0a5d10	10000000-0000-4000-8000-000000000002	c0eeb11d-a110-4b6a-a0fc-6cac010adf54	180000.00	NGN	SUCCESS	PAYSTACK	SUB-4248806F-9F7F-4164-8B58-2CEE3F3CDF3C	\N	2026-11-28 22:57:15.931179+01	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "checkoutUrl": "https://checkout.paystack.com/ukvhhb6yq10imlz", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002", "instalmentNumber": 1, "lastWebhookEvent": "charge.success", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "c0eeb11d-a110-4b6a-a0fc-6cac010adf54"}	2026-11-28 22:57:05.811753+01	2026-11-28 22:57:15.996108+01
23bc94cd-b466-4e60-9c26-9fad9d99f2af	10000000-0000-4000-8000-000000000002	f587b3e1-713b-4477-bf32-58279d98e6d6	180000.00	NGN	SUCCESS	PAYSTACK	SUB-948EDF97-33C2-45F9-9A53-4BB1A2C8F6C3	\N	2026-11-28 20:11:46.990701+01	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "checkoutUrl": "https://checkout.paystack.com/vgom55itbb1yyz0", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002", "instalmentNumber": 1, "lastWebhookEvent": "manual.verify", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "f587b3e1-713b-4477-bf32-58279d98e6d6", "manualVerificationNotes": "Retry after provider-code fix"}	2026-11-28 19:50:26.849805+01	2026-11-28 20:11:47.015722+01
05af2181-c85b-44f1-8e24-38855851cd9e	10000000-0000-4000-8000-000000000002	f1efd848-d67f-4132-8ce4-65fd1d0d5e89	180000.00	NGN	REFUNDED	PAYSTACK	SUB-C1FF86A1-9088-4460-9F52-9068B314960D	\N	2026-11-28 22:09:10.031101+01	{"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "checkoutUrl": "https://checkout.paystack.com/ng156bcdluvuom8", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002", "instalmentNumber": 1, "lastWebhookEvent": "manual.verify", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "f1efd848-d67f-4132-8ce4-65fd1d0d5e89"}	2026-11-28 22:07:52.05281+01	2026-11-28 22:09:40.039892+01
d799d9aa-46b9-481c-964d-2b4a8a843283	10000000-0000-4000-8000-000000000001	3217afc9-b898-49cd-a562-b4d148210d06	25000.00	NGN	SUCCESS	MANUAL	SUB-B6C66970-0A84-4B95-AA5C-1A404FFBFBC1	\N	2026-12-04 12:58:04.782044+01	{"kind": "SUBSCRIPTION", "planId": "ba33b1a3-3702-4a96-bb35-46309512af31", "durationMonths": 1, "organizationId": "10000000-0000-4000-8000-000000000001", "instalmentNumber": 1, "lastWebhookEvent": "callback.verify", "lastWebhookStatus": "success", "billingArrangement": "FULL_UPFRONT", "activatedSubscriptionId": "3217afc9-b898-49cd-a562-b4d148210d06"}	2026-12-04 12:58:03.21136+01	2026-12-04 12:58:04.804575+01
\.


--
-- Data for Name: plan_resource_assignments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.plan_resource_assignments (id, plan_id, resource_id, value, created_at, updated_at) FROM stdin;
97db6532-857c-4bd1-ab99-b193a15566d2	ba33b1a3-3702-4a96-bb35-46309512af31	053fe3be-d510-497f-a7c0-f1d51daec8ae	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
39dd3dca-3509-4f3b-968a-eb64814095cc	ba33b1a3-3702-4a96-bb35-46309512af31	419c6345-2a7d-4cec-a591-dfe1fccfd824	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
62fadda1-81f4-4c7e-9fd4-79fdf1a517d2	ba33b1a3-3702-4a96-bb35-46309512af31	34001cab-bf15-479b-b5ab-6f76651c4781	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
52ce302a-1f3b-4afd-923e-033a4c8ad06b	ba33b1a3-3702-4a96-bb35-46309512af31	3e548006-5ea6-460a-84d3-43c3ac954093	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
6f29ba6c-5425-4ea8-9d35-8ce8adb902a1	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	053fe3be-d510-497f-a7c0-f1d51daec8ae	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
ccc58bea-1fa5-421a-ad2a-9ea95b916768	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	419c6345-2a7d-4cec-a591-dfe1fccfd824	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
97853957-1026-4e2a-966a-75d098f42fc8	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	34001cab-bf15-479b-b5ab-6f76651c4781	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
75e3d593-3a00-4161-9c75-86e8fcc1ce56	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	3e548006-5ea6-460a-84d3-43c3ac954093	true	2026-11-22 16:38:52.921867+01	2026-11-22 16:38:52.921867+01
a69b6430-b45c-45bb-b1be-39ba98298f93	ba33b1a3-3702-4a96-bb35-46309512af31	0c73e353-4c41-4d6a-b32d-01b111b424cf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1f151f1a-00d3-4228-b545-fc0c13e776ab	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	0c73e353-4c41-4d6a-b32d-01b111b424cf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
aae5836d-c76e-4cac-a054-cd275c975a75	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	0c73e353-4c41-4d6a-b32d-01b111b424cf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b0ef4c77-8367-4d8e-9222-961e7bd88951	ba33b1a3-3702-4a96-bb35-46309512af31	633cf750-2695-4d87-bed7-800953953a65	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
fe2da931-8694-46bc-b918-9fbeb46ffff4	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	633cf750-2695-4d87-bed7-800953953a65	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
2451851d-b991-47f5-aab6-0f37b7b9dd4f	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	633cf750-2695-4d87-bed7-800953953a65	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
2b224790-8586-47bf-a91e-2ca3e8bdd352	ba33b1a3-3702-4a96-bb35-46309512af31	f8a02dec-392e-4787-b1b7-c686e11380e2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
28531457-fccd-4a6c-8a66-0ae2be81f401	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	f8a02dec-392e-4787-b1b7-c686e11380e2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1e9ca803-bf8d-49ec-b8c8-5cf0409a26f6	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	f8a02dec-392e-4787-b1b7-c686e11380e2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f66d9449-297c-4475-8bfe-97f16c138352	ba33b1a3-3702-4a96-bb35-46309512af31	695bc9f4-4b36-4e0a-9ace-9454c5baa5a2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d8e7c2e9-d14d-4f73-8f4f-451e20709f19	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	695bc9f4-4b36-4e0a-9ace-9454c5baa5a2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c6be4da5-d369-42e3-a65f-458f007a2b63	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	695bc9f4-4b36-4e0a-9ace-9454c5baa5a2	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a96e7d82-e06f-4174-9026-97592a1f4eef	ba33b1a3-3702-4a96-bb35-46309512af31	419aa498-e2f6-4b35-9802-5245dff3b50a	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
95a34be3-1db7-4400-b02d-a37250a38c14	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	419aa498-e2f6-4b35-9802-5245dff3b50a	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7074234f-e326-48fa-a95d-4c6a444570b0	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	419aa498-e2f6-4b35-9802-5245dff3b50a	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
916458f7-7e7d-48fb-9f70-e3fcc3f7a354	ba33b1a3-3702-4a96-bb35-46309512af31	e2387f94-0eb3-48d1-9ec0-980144ae2af6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e86c2604-d909-470e-971e-6fc34ddbffad	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	e2387f94-0eb3-48d1-9ec0-980144ae2af6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4044c1ea-e00a-47d8-9d30-0e4511ac747e	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	e2387f94-0eb3-48d1-9ec0-980144ae2af6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8c99f9a9-e11b-4da8-85d8-600f342101c1	ba33b1a3-3702-4a96-bb35-46309512af31	44acec13-03ae-454f-9e6f-662e9de8b48c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
778acaf8-98ff-403d-ada2-bc5ac7844463	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	44acec13-03ae-454f-9e6f-662e9de8b48c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
99e2080d-156e-4cdc-ae73-a048b5124e66	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	44acec13-03ae-454f-9e6f-662e9de8b48c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
16c648f5-bb9d-4b72-9f39-bf3b01eb4497	ba33b1a3-3702-4a96-bb35-46309512af31	79554571-dffb-4433-8965-939f049d26aa	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
dae3eeae-63e6-44d9-9786-50685a543d1c	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	79554571-dffb-4433-8965-939f049d26aa	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1c1d2e6e-2bcc-4166-b0dc-5dd3659a9c63	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	79554571-dffb-4433-8965-939f049d26aa	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
db0f4c8d-1fdf-41d1-b33e-0a82d375ef22	ba33b1a3-3702-4a96-bb35-46309512af31	625e74f8-91f0-4eee-ad5c-58cef90ba0c4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b44e5b0d-4d2b-4c1d-90d2-b8d9bbca71ca	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	625e74f8-91f0-4eee-ad5c-58cef90ba0c4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a7599c8a-0ca6-4693-8182-cb8ea80ffd3b	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	625e74f8-91f0-4eee-ad5c-58cef90ba0c4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
aa7ca048-ae97-49be-b902-86e9599b69f3	ba33b1a3-3702-4a96-bb35-46309512af31	7f32395e-a604-4fc1-a845-80681926a98f	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
95e28ed4-9b0d-490b-a411-77b64eb5e552	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	7f32395e-a604-4fc1-a845-80681926a98f	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a64155a5-8479-4937-8f42-d02e5ec0c978	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	7f32395e-a604-4fc1-a845-80681926a98f	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
51d56a34-7b90-4550-9426-7cabbf8f5bf2	ba33b1a3-3702-4a96-bb35-46309512af31	fab4a370-15c6-41ff-88c1-3e44e418bad1	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8011587a-f2d6-4ec6-814e-ea629897f7d0	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	fab4a370-15c6-41ff-88c1-3e44e418bad1	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7688ed23-d228-43d0-af38-ebad1c1cce2c	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	fab4a370-15c6-41ff-88c1-3e44e418bad1	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
501d5061-9bbc-4abc-abd2-b03a0ceeedce	ba33b1a3-3702-4a96-bb35-46309512af31	da7c4627-bf26-4523-bcb9-64afc6173df7	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
31b4d3c3-dc37-4caf-9e01-d3279e2747d5	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	da7c4627-bf26-4523-bcb9-64afc6173df7	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d350d272-504f-4375-9acc-0b187db45b96	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	da7c4627-bf26-4523-bcb9-64afc6173df7	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
af2a1b03-5f60-4302-9460-1d1c32fe65a4	ba33b1a3-3702-4a96-bb35-46309512af31	e822909b-f3d1-4a16-b683-6ab3934ccd7d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
14437208-9c04-4e4c-b7c3-cd268e6dbbfe	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	e822909b-f3d1-4a16-b683-6ab3934ccd7d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8143e03c-f87a-41c7-961e-4f822b76e675	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	e822909b-f3d1-4a16-b683-6ab3934ccd7d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8e9c99d7-06f5-49ba-8a96-c5662d16ce83	ba33b1a3-3702-4a96-bb35-46309512af31	673cad1b-e3ac-4d6e-93cd-af870b525ae4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9ec73a9b-9ac3-43e7-bcfe-250547d049df	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	673cad1b-e3ac-4d6e-93cd-af870b525ae4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
3e09f284-bdcb-4564-81da-5285096e9ac5	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	673cad1b-e3ac-4d6e-93cd-af870b525ae4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e37e1bc4-c692-4aa4-a6ef-c19ab9a3cb3a	ba33b1a3-3702-4a96-bb35-46309512af31	d559e99d-b089-4d1b-af1e-3715ffd08956	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
02618777-594e-41b8-92af-9d9be637ef23	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	d559e99d-b089-4d1b-af1e-3715ffd08956	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d3e5e9b6-756e-4065-8c91-8067503d5462	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	d559e99d-b089-4d1b-af1e-3715ffd08956	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
79ec9253-a0e3-410d-8393-474cf1b62bd0	ba33b1a3-3702-4a96-bb35-46309512af31	853955ea-a9b1-47f5-9203-26e57cd3519d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b977a56d-02f3-4704-b6a9-45aa25517ce1	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	853955ea-a9b1-47f5-9203-26e57cd3519d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
89e0ddb6-f8da-40c8-b28e-b898f9e6a718	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	853955ea-a9b1-47f5-9203-26e57cd3519d	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f5e62ddf-961c-40b9-833d-c210015247ce	ba33b1a3-3702-4a96-bb35-46309512af31	73a23f91-2637-4cbe-b091-5df7ae8f5ad9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
5274d3ec-1705-44dd-9ce3-79a80b2ba0f5	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	73a23f91-2637-4cbe-b091-5df7ae8f5ad9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4cba3111-f3a5-4889-a7d3-ca7614df06bb	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	73a23f91-2637-4cbe-b091-5df7ae8f5ad9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a02e5440-4d9a-40b9-b4d1-1e912499e4ba	ba33b1a3-3702-4a96-bb35-46309512af31	bc44809f-d63c-4acf-9abf-39ab3b6c3122	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4b26b59b-93a0-4ac5-be2d-44e146b08241	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	bc44809f-d63c-4acf-9abf-39ab3b6c3122	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
003bd81a-7ef6-4c22-8dae-a854b1b31696	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	bc44809f-d63c-4acf-9abf-39ab3b6c3122	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
78c98b64-c720-44ed-ac01-c1825e28f31d	ba33b1a3-3702-4a96-bb35-46309512af31	ee80c29b-921e-4632-82d0-305b39a92f74	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f83ca66a-e6fe-4b39-b93d-6f65e4492b9f	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	ee80c29b-921e-4632-82d0-305b39a92f74	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
096d3539-ed32-408b-ad88-f7a9dccaa200	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	ee80c29b-921e-4632-82d0-305b39a92f74	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f4e2e8d3-9274-48f7-8b00-6c9c1720551d	ba33b1a3-3702-4a96-bb35-46309512af31	e1a97d73-0faa-4ade-ba65-94b3f3a9a0bb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
617e5d49-a6a8-4746-9cc6-63f2cc4096c7	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	e1a97d73-0faa-4ade-ba65-94b3f3a9a0bb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
318542f3-08b3-46d3-9660-e2208db08035	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	e1a97d73-0faa-4ade-ba65-94b3f3a9a0bb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d201f625-3e76-4a89-97aa-84cfc88b708f	ba33b1a3-3702-4a96-bb35-46309512af31	8f562e33-0d3f-477b-a1bd-82cb60fc8e76	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c16cef6e-d83b-4f24-9574-79c795d12490	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	8f562e33-0d3f-477b-a1bd-82cb60fc8e76	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
59cec0aa-b904-449a-82cf-0e113da1b3ed	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	8f562e33-0d3f-477b-a1bd-82cb60fc8e76	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4eecf369-6485-4ce9-9b10-cddddd9b4cfb	ba33b1a3-3702-4a96-bb35-46309512af31	07a80dc9-e020-4a9f-bfd4-15c2ed809d4b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d6d56569-fce7-4dd2-8190-f606620c25ec	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	07a80dc9-e020-4a9f-bfd4-15c2ed809d4b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4d655bd3-fbfc-4e24-a353-9baa5accd6cf	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	07a80dc9-e020-4a9f-bfd4-15c2ed809d4b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9412883b-7cef-4d7d-8317-68647bf383cc	ba33b1a3-3702-4a96-bb35-46309512af31	9f89727d-26d5-4725-9ced-93dc5de52bbf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1abc3341-e9c1-455c-a2d4-c1037d657eea	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	9f89727d-26d5-4725-9ced-93dc5de52bbf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d48d2a3c-c4d2-429b-93b0-9422fba453fb	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	9f89727d-26d5-4725-9ced-93dc5de52bbf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
09d7d653-66c7-40de-8c62-5c5a38478e6f	ba33b1a3-3702-4a96-bb35-46309512af31	b1041a4b-ca22-42e1-96fd-0f30b578cf9e	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4c0aa964-b87f-4cae-837d-7d6c21744b56	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	b1041a4b-ca22-42e1-96fd-0f30b578cf9e	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e3cd987a-081d-4978-bb0d-c44359b777bd	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	b1041a4b-ca22-42e1-96fd-0f30b578cf9e	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c6f3f6dc-2633-45d2-ae8d-0ed1f5e75404	ba33b1a3-3702-4a96-bb35-46309512af31	2b7c95cf-c856-4f9c-882b-ace699da6d25	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e1936349-661d-429b-b57c-74ad3500a51e	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	2b7c95cf-c856-4f9c-882b-ace699da6d25	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
215578ba-d6f3-4cf3-bf3f-43b2354d9432	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	2b7c95cf-c856-4f9c-882b-ace699da6d25	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
77073a0a-f169-4674-9ec4-25992d83fc9f	ba33b1a3-3702-4a96-bb35-46309512af31	2a79fbc9-5c4c-4507-a916-a8a601a473e3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
05565bee-544e-4c9b-ba08-c3a7b48b2294	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	2a79fbc9-5c4c-4507-a916-a8a601a473e3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
12535016-a6e3-4897-82ba-18e552f08856	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	2a79fbc9-5c4c-4507-a916-a8a601a473e3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
ae37f987-7d14-4a56-957d-f0bee84eeee0	ba33b1a3-3702-4a96-bb35-46309512af31	9900715a-4fb7-4ca8-ae84-e05f2d1cca0b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e5807af9-5859-4eec-a48b-2becbddaf8b4	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	9900715a-4fb7-4ca8-ae84-e05f2d1cca0b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8b51c124-3d96-49cb-8c89-3b2e39c9f16c	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	9900715a-4fb7-4ca8-ae84-e05f2d1cca0b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a54e4dcb-f93a-4586-842b-1e5385a62d44	ba33b1a3-3702-4a96-bb35-46309512af31	7fe1bd64-e95a-4e33-a958-17dc012ae3cb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1387674e-d49c-497e-a299-7976aabf6f85	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	7fe1bd64-e95a-4e33-a958-17dc012ae3cb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
06d945d5-7753-4a18-924b-08023c17257c	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	7fe1bd64-e95a-4e33-a958-17dc012ae3cb	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b5f4bdd0-10ec-43cc-8974-dd5c69cd775d	ba33b1a3-3702-4a96-bb35-46309512af31	a8e4244b-29b5-40c1-b1d8-11b3b9abea26	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8e8b280d-ccc4-47a2-8ae9-10ccdf15119b	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	a8e4244b-29b5-40c1-b1d8-11b3b9abea26	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
257384dd-aa08-4316-b34a-fe79705231c2	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	a8e4244b-29b5-40c1-b1d8-11b3b9abea26	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1e465133-9f18-4265-be02-ba1c28c5a66d	ba33b1a3-3702-4a96-bb35-46309512af31	9e0ed49a-cd7b-48fd-9c09-3ef1fd88b586	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
1011f350-1011-4834-a567-4244ea7ce26c	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	9e0ed49a-cd7b-48fd-9c09-3ef1fd88b586	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
5535851a-b7a5-4ee7-8f90-746ad055fe7a	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	9e0ed49a-cd7b-48fd-9c09-3ef1fd88b586	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a53fc1bc-272e-4080-a784-cbc513595083	ba33b1a3-3702-4a96-bb35-46309512af31	f12379b4-7fd5-4cfd-a6b4-f2dbcf9749c9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f9196b52-dada-420e-b578-5f3c92e16084	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	f12379b4-7fd5-4cfd-a6b4-f2dbcf9749c9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
03246b9e-e1b7-46a2-9bed-0f6ab198fa40	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	f12379b4-7fd5-4cfd-a6b4-f2dbcf9749c9	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
56f9deb4-96e2-4170-b5b8-8d3bbd9547ea	ba33b1a3-3702-4a96-bb35-46309512af31	f9eba07a-0e51-40ee-a005-f0c2c00e70d6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4b211547-e9df-4f30-8ba0-7ae67c613762	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	f9eba07a-0e51-40ee-a005-f0c2c00e70d6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
4e535288-49d2-4710-9a83-e69fd07025d4	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	f9eba07a-0e51-40ee-a005-f0c2c00e70d6	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e521cd1f-0418-4db0-93a0-6f2773190fa7	ba33b1a3-3702-4a96-bb35-46309512af31	861d9f9b-b50d-439d-b9fa-2ea637d4c484	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
348bf0f5-28ad-483a-a7c6-17a6fffd01f0	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	861d9f9b-b50d-439d-b9fa-2ea637d4c484	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d130c7cb-cc0c-4108-8eed-8e68df598129	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	861d9f9b-b50d-439d-b9fa-2ea637d4c484	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f9a6ec7e-f6e3-48cf-b5ea-ea809748b4b0	ba33b1a3-3702-4a96-bb35-46309512af31	d33121f9-3b35-4fd7-9adc-473d9fc17e45	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
005cf9ca-5257-4ed4-8347-fa99c8e068fb	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	d33121f9-3b35-4fd7-9adc-473d9fc17e45	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
250836ed-113b-45a4-8134-a2270fa628ac	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	d33121f9-3b35-4fd7-9adc-473d9fc17e45	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
ed9fe283-9922-4ed7-9ff5-df4ff4ade3c9	ba33b1a3-3702-4a96-bb35-46309512af31	6590a4e9-b078-481a-8ce1-fd3e25c1262c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
3d352fd9-aec0-4616-9154-cf6ac9fefea9	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	6590a4e9-b078-481a-8ce1-fd3e25c1262c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
94f20a52-c9a1-46b1-b68b-3d913a9c1966	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	6590a4e9-b078-481a-8ce1-fd3e25c1262c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7a7149a7-cfa6-4a49-9d2e-613181366649	ba33b1a3-3702-4a96-bb35-46309512af31	044db839-6870-4533-a27b-c544cae863f3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
951884c7-ba57-4d71-a5a9-0f70c13f72f8	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	044db839-6870-4533-a27b-c544cae863f3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a3863c5f-f767-43ad-a1ec-46c3649335d5	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	044db839-6870-4533-a27b-c544cae863f3	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9315368a-8414-4d94-9108-c83d428f5d19	ba33b1a3-3702-4a96-bb35-46309512af31	9b5bd508-d39e-4067-be23-1e5622b5eac4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d749e1eb-9f9e-476b-b989-62699e01b7af	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	9b5bd508-d39e-4067-be23-1e5622b5eac4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c741340c-5676-4458-8cd4-b9834742e653	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	9b5bd508-d39e-4067-be23-1e5622b5eac4	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
49f0b50f-f756-458b-83fb-88da21de496c	ba33b1a3-3702-4a96-bb35-46309512af31	61e4ee02-ce3a-4cc1-b55c-fffbefd13661	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
40b002f0-6014-435c-9cef-2e8a2cabaaea	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	61e4ee02-ce3a-4cc1-b55c-fffbefd13661	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c9f85b8c-4093-42a2-99d7-98d58d0b15ee	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	61e4ee02-ce3a-4cc1-b55c-fffbefd13661	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
00666f40-5ed4-4289-92c8-f6f445ec30e3	ba33b1a3-3702-4a96-bb35-46309512af31	f60e63a7-39d6-4a43-a8e8-b5adc04c2d7c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
0765c95d-f14a-4b19-9ef9-43de915902a9	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	f60e63a7-39d6-4a43-a8e8-b5adc04c2d7c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c177cb60-0653-4fb4-86ed-1b513ea8a948	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	f60e63a7-39d6-4a43-a8e8-b5adc04c2d7c	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
78b8b6fe-de91-4cd1-b884-24adca6471a6	ba33b1a3-3702-4a96-bb35-46309512af31	62b76a10-5f62-48ee-9b1f-8b6ffb1cade0	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
2ad0601a-d7d5-4ad2-a3e3-7b0db53f9a71	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	62b76a10-5f62-48ee-9b1f-8b6ffb1cade0	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b93fa360-0744-4403-860f-5e6446a8cf4e	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	62b76a10-5f62-48ee-9b1f-8b6ffb1cade0	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9e2fd44c-6de9-4770-a80a-dac71e76c602	ba33b1a3-3702-4a96-bb35-46309512af31	28efcd6f-ec04-467a-904f-50132d55138b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b22d2df7-cd28-462d-becd-7695b118cd5a	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	28efcd6f-ec04-467a-904f-50132d55138b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e9e56e43-eefa-4ffb-beb9-ddeeb8627af4	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	28efcd6f-ec04-467a-904f-50132d55138b	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9ca4c831-c25f-42bc-b928-5ea9a2009299	ba33b1a3-3702-4a96-bb35-46309512af31	d9248156-876e-4357-8cbf-599adfba31bf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
6c26bbdb-589d-4896-a268-2d1f775d5e7e	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	d9248156-876e-4357-8cbf-599adfba31bf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b287b2c6-88d4-41c1-983f-7f1b56a12a31	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	d9248156-876e-4357-8cbf-599adfba31bf	true	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
3dbfe420-5102-4a96-b9da-0e6ee1136ee6	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	77df417c-a396-484f-9479-ecf09f20cfa9	10	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
29f5dc33-1d02-46a4-8013-77211cfb3093	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	9d2ab3bf-1716-4578-aa17-ccdc7d247db4	50	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
befe8da7-abe0-4fee-9bfe-005cf7e5b68c	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	e4c2b4d6-09df-4e14-9f09-908a0ae29e63	1	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7025ce30-332f-4a44-b0f4-13e609dd4b6c	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	5d1bd066-0c1f-4d0d-9bb2-3c5e7af3815e	100	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
31c3c80b-8b75-4668-94c5-708225f8b97c	ba33b1a3-3702-4a96-bb35-46309512af31	77df417c-a396-484f-9479-ecf09f20cfa9	20	2026-12-04 00:11:58.089275+01	2026-12-04 00:11:58.089275+01
eecbdd88-8c6c-49bd-9eb8-1074a5f20e1b	ba33b1a3-3702-4a96-bb35-46309512af31	e4c2b4d6-09df-4e14-9f09-908a0ae29e63	1	2026-12-04 00:11:58.121807+01	2026-12-04 00:11:58.121807+01
8329af04-390e-464a-90b0-8aaeef6a11cf	ba33b1a3-3702-4a96-bb35-46309512af31	9d2ab3bf-1716-4578-aa17-ccdc7d247db4	200	2026-12-04 00:11:58.12782+01	2026-12-04 00:11:58.12782+01
d7f8a04b-b912-4f72-9259-1282bc5f2192	ba33b1a3-3702-4a96-bb35-46309512af31	5d1bd066-0c1f-4d0d-9bb2-3c5e7af3815e	5120	2026-12-04 00:11:58.191898+01	2026-12-04 00:11:58.192902+01
532302d4-ed11-4409-a9fd-e782804eb3d2	ba33b1a3-3702-4a96-bb35-46309512af31	c499d9ce-469d-4f7b-b7b7-3ce5c07f497d	true	2026-12-01 17:33:38.244915+01	2026-12-01 17:33:38.244915+01
c5188adb-b48a-4882-81ff-5b2215954efa	ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	c499d9ce-469d-4f7b-b7b7-3ce5c07f497d	true	2026-12-01 17:33:38.244915+01	2026-12-01 17:33:38.244915+01
c0d2d354-f785-4302-ba2f-967740eaddc6	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	c499d9ce-469d-4f7b-b7b7-3ce5c07f497d	true	2026-12-01 17:33:38.244915+01	2026-12-01 17:33:38.244915+01
\.


--
-- Data for Name: plan_resources; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.plan_resources (id, code, name, type, unit, description, default_value, is_active, created_at, updated_at) FROM stdin;
77df417c-a396-484f-9479-ecf09f20cfa9	max_users	Maximum users	LIMIT	users	Total school user accounts allowed for a subscribed school.	\N	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
9d2ab3bf-1716-4578-aa17-ccdc7d247db4	max_students	Maximum students	LIMIT	students	Total student profiles allowed for a subscribed school.	\N	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
e4c2b4d6-09df-4e14-9f09-908a0ae29e63	max_branches	Maximum branches	LIMIT	branches	Total branches allowed for a subscribed school.	\N	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
5d1bd066-0c1f-4d0d-9bb2-3c5e7af3815e	storage_limit_mb	Storage limit	LIMIT	MB	Asset storage allowance in megabytes for a subscribed school.	\N	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
053fe3be-d510-497f-a7c0-f1d51daec8ae	report_card_generation	Report card generation	FLAG	\N	Allow generation and publishing of report cards.	true	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
419c6345-2a7d-4cec-a591-dfe1fccfd824	report_generation	Report generation	FLAG	\N	Allow creation of report jobs.	true	t	2026-11-22 13:41:56.247942+01	2026-11-22 13:41:56.247942+01
34001cab-bf15-479b-b5ab-6f76651c4781	student_bulk_import	Bulk student import	FLAG	\N	Allow uploading spreadsheets to import students in bulk.	true	t	2026-11-22 15:46:35.338024+01	2026-11-22 15:46:35.338024+01
3e548006-5ea6-460a-84d3-43c3ac954093	asset_upload	File uploads	FLAG	\N	Allow uploading files to the school media library.	true	t	2026-11-22 15:46:35.338024+01	2026-11-22 15:46:35.338024+01
0c73e353-4c41-4d6a-b32d-01b111b424cf	organization_settings	Organization settings	FLAG	\N	Edit school identity, appearance and document settings.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
633cf750-2695-4d87-bed7-800953953a65	branch_management	Branch management	FLAG	\N	Create and manage campuses.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f8a02dec-392e-4787-b1b7-c686e11380e2	user_management	User and staff management	FLAG	\N	Create and manage school accounts.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
695bc9f4-4b36-4e0a-9ace-9454c5baa5a2	roles_permissions	Roles and permissions	FLAG	\N	Create and assign school roles.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
419aa498-e2f6-4b35-9802-5245dff3b50a	custom_fields	Custom fields	FLAG	\N	Define extra fields for people and forms.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e2387f94-0eb3-48d1-9ec0-980144ae2af6	branding	Organization branding	FLAG	\N	Change the school logo, colours and product name.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
44acec13-03ae-454f-9e6f-662e9de8b48c	file_management	File management	FLAG	\N	Browse and manage uploaded school files.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
79554571-dffb-4433-8965-939f049d26aa	student_records	Student records	FLAG	\N	View and manage student profiles.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
625e74f8-91f0-4eee-ad5c-58cef90ba0c4	guardian_records	Guardian and parent records	FLAG	\N	View and manage parents and guardians.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7f32395e-a604-4fc1-a845-80681926a98f	admissions	Admissions	FLAG	\N	Record and process student admissions.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
fab4a370-15c6-41ff-88c1-3e44e418bad1	academic_sessions	Academic sessions and terms	FLAG	\N	Manage sessions and terms.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
da7c4627-bf26-4523-bcb9-64afc6173df7	classes_sections	Classes and class sections	FLAG	\N	Manage classes and sections.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e822909b-f3d1-4a16-b683-6ab3934ccd7d	subjects	Subjects	FLAG	\N	Manage the subject catalogue.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
673cad1b-e3ac-4d6e-93cd-af870b525ae4	teaching_assignments	Teaching assignments	FLAG	\N	Assign teachers to sections and subjects.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d559e99d-b089-4d1b-af1e-3715ffd08956	timetables	Timetables	FLAG	\N	Build and publish timetables.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
853955ea-a9b1-47f5-9203-26e57cd3519d	calendar	Calendar	FLAG	\N	Use the school calendar.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
73a23f91-2637-4cbe-b091-5df7ae8f5ad9	attendance	Attendance	FLAG	\N	Record and review attendance.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
bc44809f-d63c-4acf-9abf-39ab3b6c3122	assessments	Assessments and examinations	FLAG	\N	Create and schedule assessments.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
ee80c29b-921e-4632-82d0-305b39a92f74	score_entry	Score entry	FLAG	\N	Enter and submit student scores.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
e1a97d73-0faa-4ade-ba65-94b3f3a9a0bb	grading	Grading	FLAG	\N	Configure grading scales and weights.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
8f562e33-0d3f-477b-a1bd-82cb60fc8e76	result_finalization	Result finalization	FLAG	\N	Finalize term results.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
07a80dc9-e020-4a9f-bfd4-15c2ed809d4b	assignments_tracking	Assignments and completion tracking	FLAG	\N	Set assignments and track completion.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9f89727d-26d5-4725-9ced-93dc5de52bbf	fee_catalogue	Fee catalogue	FLAG	\N	Maintain fee structures.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
b1041a4b-ca22-42e1-96fd-0f30b578cf9e	student_billing	Student billing	FLAG	\N	Bill students and manage invoices.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
2b7c95cf-c856-4f9c-882b-ace699da6d25	mass_billing	Mass billing	FLAG	\N	Generate bills in bulk.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
2a79fbc9-5c4c-4507-a916-a8a601a473e3	payments	Payments	FLAG	\N	Record and verify payments.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9900715a-4fb7-4ca8-ae84-e05f2d1cca0b	receipts	Receipts	FLAG	\N	Generate and print receipts.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
7fe1bd64-e95a-4e33-a958-17dc012ae3cb	refunds	Refunds	FLAG	\N	Reverse or refund payments.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
a8e4244b-29b5-40c1-b1d8-11b3b9abea26	financial_reports	Financial reports	FLAG	\N	View and export financial reports.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9e0ed49a-cd7b-48fd-9c09-3ef1fd88b586	online_checkout	Online checkout	FLAG	\N	Use the configured online payment gateway.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f12379b4-7fd5-4cfd-a6b4-f2dbcf9749c9	news	News	FLAG	\N	Publish news posts.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f9eba07a-0e51-40ee-a005-f0c2c00e70d6	announcements	Announcements	FLAG	\N	Send announcements to groups.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
861d9f9b-b50d-439d-b9fa-2ea637d4c484	internal_messages	Internal messages	FLAG	\N	Use internal messaging.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d33121f9-3b35-4fd7-9adc-473d9fc17e45	forms	Forms	FLAG	\N	Build and fill in forms.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
6590a4e9-b078-481a-8ce1-fd3e25c1262c	in_app_notifications	In-app notifications	FLAG	\N	Receive and manage in-app notifications.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
044db839-6870-4533-a27b-c544cae863f3	external_notifications	External notification delivery	FLAG	\N	Deliver messages through configured external providers.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
9b5bd508-d39e-4067-be23-1e5622b5eac4	library	Library catalogue and operations	FLAG	\N	Use the library module.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
61e4ee02-ce3a-4cc1-b55c-fffbefd13661	reports	Reports	FLAG	\N	Create and download reports.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
f60e63a7-39d6-4a43-a8e8-b5adc04c2d7c	report_export	Report export	FLAG	\N	Download or print generated reports.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
62b76a10-5f62-48ee-9b1f-8b6ffb1cade0	audit_history	Audit history	FLAG	\N	View the audit log.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
28efcd6f-ec04-467a-904f-50132d55138b	parent_portal	Parent portal	FLAG	\N	Allow verified parent access.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
d9248156-876e-4357-8cbf-599adfba31bf	support	Support functionality	FLAG	\N	Create and view support tickets.	true	t	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01
c499d9ce-469d-4f7b-b7b7-3ce5c07f497d	gate	Gate and student safety	FLAG	\N	Manage student gate movements and child pickup safety.	true	t	2026-12-01 17:33:38.244915+01	2026-12-01 17:33:38.244915+01
\.


--
-- Data for Name: plans; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.plans (id, name, code, description, price, currency, billing_interval, max_users, max_branches, max_students, storage_limit_mb, ai_credits, is_active, is_public, created_at, updated_at, support_level, trial_eligible, prices, academic_session_months, billing_arrangement) FROM stdin;
ed24de8d-ca7b-4ecf-ac02-57eb3d008d3b	Trial	TRIAL	Configurable 30-day trial entitlements for new schools.	0.00	NGN	CUSTOM	\N	\N	\N	\N	\N	t	f	2026-11-27 21:42:41.584483+01	2026-11-27 21:42:41.584483+01	COMMUNITY	t	{}	1	FULL_UPFRONT
ba33b1a3-3702-4a96-bb35-46309512af31	Starter	STARTER	Essential school workspace	25000.00	NGN	MONTHLY	20	1	200	5120	100	t	t	2026-11-22 16:38:52.911343+01	2026-12-04 00:11:57.925943+01	STANDARD	f	{}	\N	FULL_UPFRONT
f9a49e0c-2985-4c5c-b2df-a4a402a6de14	Pro	PRO	Full school workspace with all features	15000.00	NGN	MONTHLY	\N	\N	\N	\N	500	t	t	2026-11-22 16:38:52.911343+01	2026-11-28 18:39:02.00783+01	STANDARD	f	{}	\N	FULL_UPFRONT
\.


--
-- Data for Name: platform_admin_notifications; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_admin_notifications (id, target_admin_id, title, message, audience_scope, is_read, created_at) FROM stdin;
167b3db4-b16f-4fe1-98fd-1c688a770ce6	22222222-2222-2222-2222-222222222222	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	ALL_TENANTS	f	2026-11-21 17:07:21.579696+01
78349506-1db8-4949-a7bd-a04575dcf7ae	11111111-1111-1111-1111-111111111111	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	ALL_TENANTS	t	2026-11-21 17:07:21.581694+01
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
a91526a3-fe0c-4b20-9738-7f0b08b299b7	aaaaaaaa-0000-0000-0000-000000000004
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
a91526a3-fe0c-4b20-9738-7f0b08b299b7	alex.vance@school-os.com	$2a$10$cyaNg/exA/InvM1sH7galeNCKkgO9n77xsc3KCeNIxQoBE.xbckjC	Alex	Vance	ACTIVE	2026-11-28 16:51:05.404785+01	2026-11-28 16:46:20.354586+01	2026-11-28 16:51:05.426168+01
11111111-1111-1111-1111-111111111111	super.admin@empuci.dev	$2a$10$VSDT5phG1eL6ePV7coZWcuRINZklqhpw94HDi4oo6pVq46DkNgoDy	Amina	Bello	ACTIVE	2026-12-07 17:43:17.78695+01	2026-10-09 22:19:24.66538+01	2026-12-07 17:43:17.804438+01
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
8bb02a30-471f-4725-a077-9edeb8d47af0	11111111-1111-1111-1111-111111111111	\N	\N	DOCS_DRAFT_SAVED	DOCS	\N	Saved a handbook draft with 0 articles	\N	\N	t	{"articles": 0}	2026-11-26 21:32:09.86467+01
ebbdc810-3a35-4ba0-ac04-6a04771f98aa	11111111-1111-1111-1111-111111111111	\N	\N	DOCS_DRAFT_SAVED	DOCS	\N	Saved a handbook draft with 1 articles	\N	\N	t	{"articles": 1}	2026-11-26 21:50:08.667123+01
178a337c-0805-4edb-a731-e0585770db94	11111111-1111-1111-1111-111111111111	\N	\N	DOCS_PUBLISHED	DOCS	\N	Published handbook version 41fc0908-98c5-4d17-86ff-d17934923f91	\N	\N	t	{"sha256": "96c222f33279378d5cfd9ef5fd6faaf847b66816f548096997aef725ee49c56a", "version": "41fc0908-98c5-4d17-86ff-d17934923f91"}	2026-11-26 21:50:33.41702+01
1559c5a4-4738-4a31-a504-cb2a130426aa	11111111-1111-1111-1111-111111111111	\N	\N	DOCS_FILE_SAVED	DOCS	\N	Saved handbook article welcome	\N	\N	t	{"slug": "welcome"}	2026-11-27 08:52:46.864222+01
ad7b812d-4204-43ad-8906-a8e88c251ddc	11111111-1111-1111-1111-111111111111	\N	\N	DOCS_FILE_SAVED	DOCS	\N	Saved handbook article welcome	\N	\N	t	{"slug": "welcome"}	2026-11-27 08:53:11.819906+01
83f7b5f8-3b94-40fb-bfc1-e466b215ed21	\N	10000000-0000-4000-8000-000000000001	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	7ddd4281-6e7a-42be-98be-2adb5d974398	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000001"}	2026-11-28 15:38:54.001468+01
4000bf78-4ad8-4467-ba59-56de80099f8b	\N	10000000-0000-4000-8000-000000000001	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	c237429b-da4b-4d92-ae2b-d2c8aefdaa73	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000001"}	2026-11-28 15:39:12.410908+01
b6dbc55e-de11-49ab-ad35-ad385b73165d	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	SUBSCRIPTION_PROVISIONED	SUBSCRIPTION	75834bf1-8a75-4af4-800b-fb35e9f38b42	Subscription provisioned on plan Pro	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "status": "ACTIVE"}	2026-11-28 16:11:38.08196+01
9c3fbf42-cd58-4f4e-9851-4a85fd9cd0fa	11111111-1111-1111-1111-111111111111	62efdf94-efb5-4af4-93d5-12ca880dcc77	\N	SUBSCRIPTION_PROVISIONED	SUBSCRIPTION	f642f978-8560-4de7-a178-e37d1ddbcdd0	Subscription provisioned on plan Starter	\N	\N	t	{"planId": "ba33b1a3-3702-4a96-bb35-46309512af31", "status": "ACTIVE"}	2026-11-28 16:13:15.052509+01
dd516387-3d4e-47bb-ab2b-e4947317de1c	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	ENTITLEMENT_OVERRIDE_CREATED	ENTITLEMENT_OVERRIDE	8b72f8ee-2519-4bf5-b7f4-5e8b3765769d	Entitlement override created for attendance	\N	\N	t	{"reason": "test", "resourceCode": "attendance"}	2026-11-28 16:34:54.807617+01
2cafdf41-d8d9-411b-a7f8-099a351c7111	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	PAYMENT_VERIFIED	PAYMENT	c237429b-da4b-4d92-ae2b-d2c8aefdaa73	Manual verification completed	\N	\N	t	{"status": "SUCCESS"}	2026-11-28 17:31:27.900098+01
2b4ed6a7-fd18-42b5-8a91-2df703594496	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	PAYMENT_VERIFIED	PAYMENT	7ddd4281-6e7a-42be-98be-2adb5d974398	Manual verification completed	\N	\N	t	{"status": "SUCCESS"}	2026-11-28 17:31:39.350232+01
54b1e8f5-f062-445d-8a7b-25813e8efa0d	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	PAYMENT_REFUNDED	PAYMENT	c237429b-da4b-4d92-ae2b-d2c8aefdaa73	Manual refund recorded	\N	\N	t	{"status": "REFUNDED"}	2026-11-28 17:32:14.890992+01
37d1db8e-15fc-47a2-a5f7-02e57228744a	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	PAYMENT_REFUNDED	PAYMENT	7ddd4281-6e7a-42be-98be-2adb5d974398	Manual refund recorded	\N	\N	t	{"status": "REFUNDED"}	2026-11-28 17:32:26.153606+01
f7f76069-64ef-438d-97b9-e6a612cd6287	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:19:38.123496+01
ff29c2f2-7bd0-49e0-8a09-5c590654d732	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	\N	ENTITLEMENT_OVERRIDE_REVOKED	ENTITLEMENT_OVERRIDE	8b72f8ee-2519-4bf5-b7f4-5e8b3765769d	Entitlement override revoked for attendance	\N	\N	t	{"reason": "test", "resourceCode": "attendance"}	2026-11-28 17:33:09.281475+01
148273b3-13c9-45af-aa61-1e83977323a7	\N	10000000-0000-4000-8000-000000000002	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	c10e2868-43b2-4320-8721-a1c1fe9cbaca	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002"}	2026-11-28 18:05:45.624512+01
ac0042d2-0efc-439a-9765-73d182ba2dfa	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_REJECTED	PAYMENT	c10e2868-43b2-4320-8721-a1c1fe9cbaca	Manual payment rejected	\N	\N	t	{"reason": "Just Testing rejection hehehe", "status": "FAILED"}	2026-11-28 19:49:39.174553+01
2725cc2a-7f05-4a30-8594-d579bf5f4645	\N	10000000-0000-4000-8000-000000000002	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	23bc94cd-b466-4e60-9c26-9fad9d99f2af	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002"}	2026-11-28 19:50:26.853866+01
6de03123-117b-4449-aba2-0eea3e17e576	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_VERIFIED	PAYMENT	23bc94cd-b466-4e60-9c26-9fad9d99f2af	Manual verification completed	\N	\N	t	{"status": "PENDING"}	2026-11-28 19:52:39.329399+01
010fbd17-6511-4d63-85bc-4ce395499317	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_VERIFIED	PAYMENT	23bc94cd-b466-4e60-9c26-9fad9d99f2af	Manual verification completed	\N	\N	t	{"status": "PENDING"}	2026-11-28 19:52:59.578509+01
226c9da4-fb84-4ff9-8118-dcfd72c53c14	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_VERIFIED	PAYMENT	23bc94cd-b466-4e60-9c26-9fad9d99f2af	Manual verification completed	\N	\N	t	{"status": "PENDING"}	2026-11-28 20:00:24.737673+01
72ddab99-9e21-4b66-b53b-2e798adb01fb	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_VERIFIED	PAYMENT	23bc94cd-b466-4e60-9c26-9fad9d99f2af	Manual verification completed	\N	\N	t	{"status": "SUCCESS"}	2026-11-28 20:11:47.012714+01
f2e7ecde-c823-471e-a6e2-5bd11d35ef9b	\N	10000000-0000-4000-8000-000000000002	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	05af2181-c85b-44f1-8e24-38855851cd9e	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002"}	2026-11-28 22:07:52.089288+01
365f325c-dd43-4259-bc64-28c640d54841	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_VERIFIED	PAYMENT	05af2181-c85b-44f1-8e24-38855851cd9e	Manual verification completed	\N	\N	t	{"status": "SUCCESS"}	2026-11-28 22:09:10.055636+01
7dae4391-b3f0-44ac-a7e4-d3c9b61db815	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000002	\N	PAYMENT_REFUNDED	PAYMENT	05af2181-c85b-44f1-8e24-38855851cd9e	Manual refund recorded	\N	\N	t	{"status": "REFUNDED"}	2026-11-28 22:09:40.038382+01
f30b0bd8-585b-4f08-8b4f-50db31325d11	\N	10000000-0000-4000-8000-000000000002	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	dabd0f60-ca18-456b-9103-7182df0a5d10	Started subscription checkout	\N	\N	t	{"planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002"}	2026-11-28 22:57:06.197887+01
3862b8d7-d43f-4219-826c-7a2ffdb438aa	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000009	VERIFY_EMAIL	USER	30000000-0000-4000-8000-000000000009	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-01 15:11:35.839412+01
2fd04eb7-0e0f-4bb6-8386-446e7a412f0e	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000009	UNVERIFY_EMAIL	USER	30000000-0000-4000-8000-000000000009	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-01 15:34:15.101998+01
26966a45-2c93-4116-98c9-de9ead46baeb	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000009	VERIFY_EMAIL	USER	30000000-0000-4000-8000-000000000009	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-01 15:34:19.698283+01
036eb040-8fb4-4d67-be18-b3c4afe81843	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	RESET_2FA	USER	30000000-0000-4000-8000-000000000011	Platform admin reset the user's two-factor authentication.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-01 15:50:23.666029+01
36d092e3-072f-41f7-8c8a-e07df0d27136	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	2309367d-eda7-4b73-a48c-2051f2f06f48	UNVERIFY_EMAIL	USER	2309367d-eda7-4b73-a48c-2051f2f06f48	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-03 18:01:58.365702+01
9d70f2e6-3fe2-4900-9377-8c21ee066397	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UNVERIFY_EMAIL	USER	30000000-0000-4000-8000-000000000011	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-03 18:08:19.111042+01
0f8bf2da-732e-4d1a-a8eb-9501da41ce86	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	2309367d-eda7-4b73-a48c-2051f2f06f48	VERIFY_EMAIL	USER	2309367d-eda7-4b73-a48c-2051f2f06f48	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-03 18:55:49.693922+01
fe8ec64d-f9a4-4a62-88e3-17de5c26ba96	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_UPDATED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Subscription plan updated: Starter	\N	\N	t	{"code": "STARTER"}	2026-12-04 00:11:58.192902+01
d5d3ac49-1448-4c7c-9ce7-2b9ac8350f3b	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set academic_sessions for plan STARTER	\N	\N	t	{"code": "academic_sessions", "value": "true", "previous": "true"}	2026-12-04 00:11:58.933745+01
70c3a5a0-c291-453d-ba80-2c9171beac0c	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set admissions for plan STARTER	\N	\N	t	{"code": "admissions", "value": "true", "previous": "true"}	2026-12-04 00:11:59.082937+01
1e339fd4-26c5-4e1d-97a2-697a8fee101f	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set announcements for plan STARTER	\N	\N	t	{"code": "announcements", "value": "true", "previous": "true"}	2026-12-04 00:11:59.205311+01
47d094a9-605a-4fd1-a960-a4852abd8ab9	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set assessments for plan STARTER	\N	\N	t	{"code": "assessments", "value": "true", "previous": "true"}	2026-12-04 00:11:59.331873+01
ef6797a3-c767-441a-8e67-3072e7378923	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set asset_upload for plan STARTER	\N	\N	t	{"code": "asset_upload", "value": "true", "previous": "true"}	2026-12-04 00:11:59.426503+01
38984f28-b6d1-44e9-9bc6-6e8b99eb78d2	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set assignments_tracking for plan STARTER	\N	\N	t	{"code": "assignments_tracking", "value": "true", "previous": "true"}	2026-12-04 00:11:59.511525+01
25ae63bf-dc35-477b-b70f-f9e62064cb3d	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set attendance for plan STARTER	\N	\N	t	{"code": "attendance", "value": "true", "previous": "true"}	2026-12-04 00:11:59.593647+01
5e24e886-eb21-4f8a-b4c5-4f03347e1fb9	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set audit_history for plan STARTER	\N	\N	t	{"code": "audit_history", "value": "true", "previous": "true"}	2026-12-04 00:11:59.688787+01
04dc9e49-14eb-41ed-b8b1-ace564bd16a3	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set branch_management for plan STARTER	\N	\N	t	{"code": "branch_management", "value": "true", "previous": "true"}	2026-12-04 00:11:59.78915+01
8cea2e91-ea7a-4b91-aae8-6bb15eaea3e4	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set branding for plan STARTER	\N	\N	t	{"code": "branding", "value": "true", "previous": "true"}	2026-12-04 00:11:59.918663+01
b413de13-f33c-4ac3-85d5-aa328c0a330c	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set calendar for plan STARTER	\N	\N	t	{"code": "calendar", "value": "true", "previous": "true"}	2026-12-04 00:11:59.989802+01
c27ccff0-d115-4098-8c73-be1ab5488275	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set classes_sections for plan STARTER	\N	\N	t	{"code": "classes_sections", "value": "true", "previous": "true"}	2026-12-04 00:12:00.076782+01
d22ddf3f-c060-49fe-a066-77dd37f9b8f5	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set external_notifications for plan STARTER	\N	\N	t	{"code": "external_notifications", "value": "true", "previous": "true"}	2026-12-04 00:12:00.251774+01
63985538-35aa-4887-94ed-a90d30b83120	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set fee_catalogue for plan STARTER	\N	\N	t	{"code": "fee_catalogue", "value": "true", "previous": "true"}	2026-12-04 00:12:00.324278+01
d23fa408-31c4-44ae-8cbb-442854a5d456	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set file_management for plan STARTER	\N	\N	t	{"code": "file_management", "value": "true", "previous": "true"}	2026-12-04 00:12:00.398095+01
36ebbb31-29e5-4b2e-bf76-d8339f347f47	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set financial_reports for plan STARTER	\N	\N	t	{"code": "financial_reports", "value": "true", "previous": "true"}	2026-12-04 00:12:00.499354+01
7d77aaf8-8210-4632-9851-fa97f39415d4	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set in_app_notifications for plan STARTER	\N	\N	t	{"code": "in_app_notifications", "value": "true", "previous": "true"}	2026-12-04 00:12:00.876923+01
6e4f5c60-5325-4a04-90e3-282ec499513f	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set internal_messages for plan STARTER	\N	\N	t	{"code": "internal_messages", "value": "true", "previous": "true"}	2026-12-04 00:12:00.96713+01
3a7310d3-8149-4b22-a469-1b0dc656885e	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set library for plan STARTER	\N	\N	t	{"code": "library", "value": "true", "previous": "true"}	2026-12-04 00:12:01.041548+01
abcd3676-bfdd-4f3b-839b-0adad7e96f8b	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set mass_billing for plan STARTER	\N	\N	t	{"code": "mass_billing", "value": "true", "previous": "true"}	2026-12-04 00:12:01.120249+01
734d1367-c632-4ddf-ae60-f0512f8aa643	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set news for plan STARTER	\N	\N	t	{"code": "news", "value": "true", "previous": "true"}	2026-12-04 00:12:01.336008+01
82859fd7-b23b-4170-b87d-3e8419a96752	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set online_checkout for plan STARTER	\N	\N	t	{"code": "online_checkout", "value": "true", "previous": "true"}	2026-12-04 00:12:01.466117+01
f995951b-08c0-4529-bb49-f56a74c3247e	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set organization_settings for plan STARTER	\N	\N	t	{"code": "organization_settings", "value": "true", "previous": "true"}	2026-12-04 00:12:01.540404+01
74d2b035-811d-48f9-90db-1a6a080c9679	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set parent_portal for plan STARTER	\N	\N	t	{"code": "parent_portal", "value": "true", "previous": "true"}	2026-12-04 00:12:01.630569+01
aa943554-52a8-4005-848c-53095aa79ba8	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set receipts for plan STARTER	\N	\N	t	{"code": "receipts", "value": "true", "previous": "true"}	2026-12-04 00:12:01.802966+01
872c90da-888c-45a3-9abc-9aeb53fb3800	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set refunds for plan STARTER	\N	\N	t	{"code": "refunds", "value": "true", "previous": "true"}	2026-12-04 00:12:01.882587+01
7176e7be-82d5-41eb-8f0d-4b71753ae840	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set report_card_generation for plan STARTER	\N	\N	t	{"code": "report_card_generation", "value": "true", "previous": "true"}	2026-12-04 00:12:01.972747+01
4200fbfa-380c-48f3-9158-9d4373247348	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set report_export for plan STARTER	\N	\N	t	{"code": "report_export", "value": "true", "previous": "true"}	2026-12-04 00:12:02.066817+01
53871714-21f9-4d10-9cfe-328f4442bd7b	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set report_generation for plan STARTER	\N	\N	t	{"code": "report_generation", "value": "true", "previous": "true"}	2026-12-04 00:12:02.142651+01
91a9eb73-f03f-41a0-afed-68f36ae0edde	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set reports for plan STARTER	\N	\N	t	{"code": "reports", "value": "true", "previous": "true"}	2026-12-04 00:12:02.223289+01
b43f4911-b754-4e50-86b0-170b93c4a1f5	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set result_finalization for plan STARTER	\N	\N	t	{"code": "result_finalization", "value": "true", "previous": "true"}	2026-12-04 00:12:02.30728+01
2f2030c7-5485-461c-8270-86ef02a37402	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set roles_permissions for plan STARTER	\N	\N	t	{"code": "roles_permissions", "value": "true", "previous": "true"}	2026-12-04 00:12:02.3978+01
0a0ff9c1-e11c-45f5-bf2f-886fcf4708e2	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set score_entry for plan STARTER	\N	\N	t	{"code": "score_entry", "value": "true", "previous": "true"}	2026-12-04 00:12:02.473414+01
5a201b0b-2462-427d-82de-4e6f20c7b6d6	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set student_bulk_import for plan STARTER	\N	\N	t	{"code": "student_bulk_import", "value": "true", "previous": "true"}	2026-12-04 00:12:02.623342+01
cec5b873-224b-49ec-a2ab-4da7b74e72d5	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set student_records for plan STARTER	\N	\N	t	{"code": "student_records", "value": "true", "previous": "true"}	2026-12-04 00:12:02.691435+01
917ee6c2-69d2-47da-803b-5ed72fd741c1	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set subjects for plan STARTER	\N	\N	t	{"code": "subjects", "value": "true", "previous": "true"}	2026-12-04 00:12:02.760526+01
134a805c-bf76-47ea-ba97-dfdcdbe360eb	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set support for plan STARTER	\N	\N	t	{"code": "support", "value": "true", "previous": "true"}	2026-12-04 00:12:02.827689+01
cc3c83d5-6141-4cee-aaa1-254fc77c4ae0	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set teaching_assignments for plan STARTER	\N	\N	t	{"code": "teaching_assignments", "value": "true", "previous": "true"}	2026-12-04 00:12:02.89333+01
2b1e9da3-0e8d-487b-9671-8c84cb1ae1cb	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set timetables for plan STARTER	\N	\N	t	{"code": "timetables", "value": "true", "previous": "true"}	2026-12-04 00:12:02.961946+01
0023020e-3dd6-46c8-b63c-41173c41448e	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set user_management for plan STARTER	\N	\N	t	{"code": "user_management", "value": "true", "previous": "true"}	2026-12-04 00:12:03.030011+01
0611feef-ab25-4943-aa9d-3706fd82260f	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set max_students for plan STARTER	\N	\N	t	{"code": "max_students", "value": "200", "previous": "200"}	2026-12-04 00:12:03.101665+01
e5ab19f9-41e7-4c98-b8dd-951062bea3c5	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set custom_fields for plan STARTER	\N	\N	t	{"code": "custom_fields", "value": "true", "previous": "true"}	2026-12-04 00:12:00.178912+01
7a8929b2-88c5-44d4-9aa2-64ea2b05d706	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set forms for plan STARTER	\N	\N	t	{"code": "forms", "value": "true", "previous": "true"}	2026-12-04 00:12:00.576523+01
493ab33e-a334-40bb-9ffe-1d1ed4345350	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set grading for plan STARTER	\N	\N	t	{"code": "grading", "value": "true", "previous": "true"}	2026-12-04 00:12:00.735365+01
6dd766cc-a8a8-4d9b-805e-63f33587ec7b	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set max_users for plan STARTER	\N	\N	t	{"code": "max_users", "value": "20", "previous": "20"}	2026-12-04 00:12:03.182273+01
85d8c00a-4160-4ab8-bcc4-a60965ac645f	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set gate for plan STARTER	\N	\N	t	{"code": "gate", "value": "true", "previous": "true"}	2026-12-04 00:12:00.657228+01
9b8605c1-a02c-4524-9031-6dd2f5ad9bd7	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set guardian_records for plan STARTER	\N	\N	t	{"code": "guardian_records", "value": "true", "previous": "true"}	2026-12-04 00:12:00.810335+01
562bf5e4-92df-40d1-8e4b-d762cf777ccb	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set payments for plan STARTER	\N	\N	t	{"code": "payments", "value": "true", "previous": "true"}	2026-12-04 00:12:01.734833+01
c0cd40b9-6868-4d48-99f7-e37d782423a9	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set student_billing for plan STARTER	\N	\N	t	{"code": "student_billing", "value": "true", "previous": "true"}	2026-12-04 00:12:02.550492+01
a0ecb1bb-8cb1-49cc-8ddf-3dda087d28a6	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set max_branches for plan STARTER	\N	\N	t	{"code": "max_branches", "value": "1", "previous": "1"}	2026-12-04 00:12:03.253485+01
969e565e-4d51-47ea-b92a-adf67ce131ac	11111111-1111-1111-1111-111111111111	\N	\N	PLAN_RESOURCE_ASSIGNED	PLAN	ba33b1a3-3702-4a96-bb35-46309512af31	Set storage_limit_mb for plan STARTER	\N	\N	t	{"code": "storage_limit_mb", "value": "5120", "previous": "5120"}	2026-12-04 00:12:03.309174+01
e54043e2-d285-43ec-b8dd-99e9bd7441f0	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VERIFY_EMAIL	USER	30000000-0000-4000-8000-000000000011	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-04 12:55:25.363041+01
83151e82-859c-49e6-b7c3-4b467f5bed3e	\N	10000000-0000-4000-8000-000000000001	\N	SUBSCRIPTION_CHECKOUT_STARTED	PAYMENT	d799d9aa-46b9-481c-964d-2b4a8a843283	Started subscription checkout	\N	\N	t	{"planId": "ba33b1a3-3702-4a96-bb35-46309512af31", "durationMonths": 1, "organizationId": "10000000-0000-4000-8000-000000000001"}	2026-12-04 12:58:03.212381+01
6275654b-343c-4d12-97f3-b42c1c044e87	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:33:58.399644+01
e59150ff-1533-4f45-9c56-342e0bddb21b	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-08 13:33:58.795184+01
5519a63f-a086-4ea0-91b9-a7f3771e9587	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-08 13:33:59.111729+01
7b545df1-87ec-4607-80af-6ed5c29dbaa4	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:36:21.510347+01
4290c1ff-ee32-47af-a109-851b2e0b03cd	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{}	2026-12-08 13:36:21.858962+01
25772efd-1edf-4aab-a3f0-2c419128136b	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:36:22.330019+01
4cbbbf9f-31f7-41a1-84f2-04c77ee487ed	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-08 13:36:22.39387+01
6a55588c-fe05-4e6d-b6b2-740898a3c54b	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-08 13:36:22.52236+01
9991a0b2-c33e-436a-881f-c4c7c031b576	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"schoolCount": 1}	2026-12-08 13:36:22.533505+01
04bb6ecf-4c76-4c0f-92af-053091433a1d	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:TfOks+eV+DPlaMpZe+Stj	qeWHkAN2ee6vzPU1ShIvuRC+73Dr0rAZdObCB70HOQo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:36:22.751237+01
36ab5ab1-93c6-40b8-94b7-ee09783dfab9	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:Se7jtt1ah6zl/RoGvrmNQ	LJ/nQHD4kwEhICPIiAxvzo+wSglP7tiY2CPxrFs6Q1M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:36:22.782987+01
c372facf-f7d3-41d7-8ac2-18eaa5bdf2d4	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 13:36:50.04891+01
b6215ecd-cd9e-4ff5-9d75-6b22d98be0fd	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-08 13:36:50.077044+01
dd8ea140-cca8-4e10-b7d5-90351e89e3c2	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-08 13:36:50.119351+01
46cf8ecc-c0c9-4650-ad82-b89d7fa55a6c	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 14:50:41.178767+01
fe388b54-8261-44de-81a0-41210069cf3f	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 14:55:05.96846+01
372853de-740b-4124-94d2-241a3f01100e	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 14:56:04.326638+01
feaf1cac-3d90-4b5b-96ce-cf6fb6feeb9a	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 14:56:04.451078+01
bf423cf9-e5de-4ac0-b552-52e3c2e54bfd	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 14:56:04.473715+01
d2caf864-be27-4ee2-9905-0921845d424a	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 14:56:15.17069+01
9c7046da-7a8b-417f-953a-dd79f50b39df	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:08:57.149233+01
d3069682-f69a-4501-81c7-aa89ad112621	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:11:13.67756+01
b0d30431-4729-4c0f-8afd-dc433f11f66c	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:18:07.912835+01
2863ba52-c6a1-436c-8d11-457ce5af44d5	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:18:24.057492+01
3fc6564e-1d0b-4fcf-8f40-8207fe6f4785	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:18:24.183858+01
48a05807-c22d-43f2-8413-1281a0be2be6	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 1}	2026-12-08 15:18:24.251346+01
a36f1b00-cbfd-497b-884c-a5a30c4c97cd	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 15:18:24.334624+01
891243c1-c4c1-4712-8e85-30fac5118e16	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:19:18.655522+01
2c31d5bf-7db9-465b-8881-a3f8a9fb537c	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:19:38.146743+01
d26b43eb-88ee-45a9-a355-fd5fe9fb6b91	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 1}	2026-12-08 15:19:38.153452+01
1750a7bd-d423-47e1-99df-087ac08ea8f8	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:32:27.625183+01
286eaec7-ac4d-4411-bc96-b697cae6ce66	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:32:45.743043+01
45d3b3ae-13e2-4ca0-97e0-339e961578a1	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:32:45.771816+01
aeb911d7-5587-42ad-8e18-facbd0ec4659	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 15:32:45.778867+01
c91a76cc-b938-4d02-bcc0-15222124bd1d	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "5d341369-4db2-4715-b320-af88032b233b"}	2026-12-08 15:32:49.808691+01
1792137f-3918-4efb-bfbe-02782f231762	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:39:39.628909+01
a427ef39-d3ea-45e9-84d6-3a9a8fea9cb1	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:39:57.566181+01
dd09f4fd-ff67-4923-879a-5027bddc9ee9	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:39:57.584312+01
05fc0669-52eb-476f-9fe5-85f92c0d84a1	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 15:39:57.589892+01
bebcb3ba-fc84-4c23-a2ba-89a2c2738fff	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 15:39:59.981257+01
08ec28ce-afea-4b7b-be0e-fe0b8975ed03	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 15:19:38.176001+01
9a02986e-5c4f-4d7e-aa32-9c4c2979de93	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 15:53:37.657892+01
c010a57a-7333-4917-83a8-8a8243884b5f	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:53:49.844006+01
81e7cdbc-71a2-4abd-9909-2342d3ce9c23	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 15:53:49.868635+01
bf39a91a-581f-421a-a410-cb69d485e1c1	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 15:53:49.875411+01
cd6095ce-0d72-417d-a082-6f95f2d592ca	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 15:53:51.685237+01
f08482a3-51c3-4121-9ce8-50d4cea1395b	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 16:01:49.516877+01
ea9f2af9-f302-4de0-a304-d6d2476f7c01	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 16:02:09.469891+01
f99bd4b9-b0bd-461e-b278-a2c1984f579d	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 16:02:09.606632+01
0a78c863-14db-4ab7-b76f-829c40620890	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 16:02:09.635372+01
4910aa7e-6d84-4d3f-8867-917f9b4fe8e4	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 16:02:12.020082+01
4fbcf4ef-cad7-4b79-9b8b-13285bcc08c4	11111111-1111-1111-1111-111111111111	5d341369-4db2-4715-b320-af88032b233b	511242aa-b376-4a20-b387-34c36b9c8581	UNVERIFY_EMAIL	USER	511242aa-b376-4a20-b387-34c36b9c8581	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-08 16:08:11.210372+01
f491d13b-806c-4d18-a68b-b2ffc994c62b	11111111-1111-1111-1111-111111111111	5d341369-4db2-4715-b320-af88032b233b	511242aa-b376-4a20-b387-34c36b9c8581	VERIFY_EMAIL	USER	511242aa-b376-4a20-b387-34c36b9c8581	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-08 16:09:12.025328+01
2de95a08-1720-45df-b9f6-bb682e249182	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	2309367d-eda7-4b73-a48c-2051f2f06f48	UNVERIFY_EMAIL	USER	2309367d-eda7-4b73-a48c-2051f2f06f48	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-08 16:09:20.510141+01
4939c7c6-227e-463b-a7e3-0b8f61096fe4	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	kQowpIwKdg5227X1X0lNDbRTHc1xZQB2vGuEdX+d5X8=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 16:51:15.910452+01
f004ba12-0981-4ffe-b740-9637603619f5	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	kQowpIwKdg5227X1X0lNDbRTHc1xZQB2vGuEdX+d5X8=	school-discovery	t	{}	2026-12-08 16:51:41.543282+01
9a09b1af-12d3-4469-9a99-7ac32b8468cb	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	kQowpIwKdg5227X1X0lNDbRTHc1xZQB2vGuEdX+d5X8=	school-discovery	t	{}	2026-12-08 16:51:41.776272+01
7107fdbf-4dcd-48f2-b024-919810b86dad	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	kQowpIwKdg5227X1X0lNDbRTHc1xZQB2vGuEdX+d5X8=	school-discovery	t	{"schoolCount": 1}	2026-12-08 16:51:41.811357+01
19225d6e-2b4f-4ef2-8aee-4147c50d8905	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	kQowpIwKdg5227X1X0lNDbRTHc1xZQB2vGuEdX+d5X8=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 16:51:41.908608+01
d9bd3e0d-2ac6-4f61-99cb-1e22ca43b536	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 17:34:34.251898+01
c80ca74e-69bb-42ad-a20f-e71d2941c7c7	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 17:35:02.995467+01
6cbad4a5-16c0-46c3-9695-11ee87b8535b	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 17:35:03.106009+01
987dcbb4-db1f-4bb3-8655-91a1539fec9f	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 1}	2026-12-08 17:35:03.160425+01
16cb4d09-cbec-4f36-8fe4-3a5bd8d4085a	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 17:35:03.220806+01
a7f3fce9-fcb1-4175-a9b7-9c71913479ee	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	2309367d-eda7-4b73-a48c-2051f2f06f48	UNVERIFY_EMAIL	USER	2309367d-eda7-4b73-a48c-2051f2f06f48	Platform admin marked the user's email as unverified.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-08 17:36:46.372603+01
079957c8-a51a-46ed-87f7-be4b318cb1f8	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 17:54:00.340183+01
b31f5e1d-6c6f-48f2-a3bb-f93323bf08f5	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 17:54:29.353395+01
e1ca5d04-bdde-42ab-8c6a-9a74ad30729a	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 17:54:29.473442+01
e728bf8c-58aa-48d1-99c3-eac3624a7dc3	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 2}	2026-12-08 17:54:29.53028+01
9837816e-a0e8-41e3-b925-6f1bdc95927c	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 17:54:36.43954+01
89b397fd-d2d9-47c9-bcd1-ce4bdbc47f7c	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	2309367d-eda7-4b73-a48c-2051f2f06f48	VERIFY_EMAIL	USER	2309367d-eda7-4b73-a48c-2051f2f06f48	Platform admin manually verified the user's email address.	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{}	2026-12-08 17:55:14.856054+01
90068aa7-b4ba-4115-8b01-cee4fff2f631	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-08 23:53:55.951312+01
8d0755ad-0632-444f-adff-99ea47372c30	\N	\N	\N	CODE_FAILED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	f	{"attempts": 1}	2026-12-08 23:54:14.599562+01
8c5fd20c-d5c4-4edd-909f-4a21249abb29	\N	\N	\N	CODE_FAILED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	f	{"attempts": 1}	2026-12-08 23:54:22.572048+01
78e0d072-6d9e-4e51-8a14-2f876073304a	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 23:54:59.512453+01
5d68234a-5093-4efe-8b5a-c9ed0eda928a	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-08 23:54:59.63899+01
1e84da40-ac6e-495e-acb1-f44843f71161	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 1}	2026-12-08 23:54:59.706873+01
aefa5edd-5c60-4605-8105-620a284ca7c1	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:AVdmZyfufc7qfUssJ16Db	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-08 23:54:59.886992+01
2f16f032-3c19-4fcd-863e-220696a7bd4a	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 19:54:59.605949+01
ba0f7270-38ca-4f7a-99bb-aa04156150da	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{}	2026-12-10 19:54:59.723393+01
b0f89179-0db1-4f45-9104-4471ff4e54ca	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 19:54:59.810118+01
d7f90301-0c63-43ef-ae09-fae16b3f61a5	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-10 19:54:59.838235+01
276fa289-55dd-41cf-86bf-85dc61e8fb35	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-10 19:54:59.892197+01
b3d14b19-b9bf-4166-8cea-04fea215b7fd	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"schoolCount": 1}	2026-12-10 19:54:59.90121+01
ad427e18-ed7c-4b33-aca6-f46f3422f1b4	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:TfOks+eV+DPlaMpZe+Stj	qeWHkAN2ee6vzPU1ShIvuRC+73Dr0rAZdObCB70HOQo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 19:54:59.960549+01
0b51918b-01f7-4378-b1e4-1e5a5b605c0b	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:Se7jtt1ah6zl/RoGvrmNQ	LJ/nQHD4kwEhICPIiAxvzo+wSglP7tiY2CPxrFs6Q1M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 19:54:59.980463+01
494eca7d-a4f6-44e1-ae3b-b0ef48b19be7	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 19:55:34.152505+01
e7bb39e5-54d3-4864-885e-06546af91727	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-10 19:55:34.174522+01
ea17730a-d74e-434c-bf89-fb4a682376e9	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-10 19:55:34.20548+01
d4463f3f-b61c-466e-bf94-eb589c2aaa47	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 20:31:43.967782+01
ac331e43-8a67-48f4-997e-e3f4e7898890	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{}	2026-12-10 20:31:44.173551+01
0484a248-b008-4d58-98af-227f0918447b	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 20:31:44.274045+01
c0859b5a-83cb-4081-94a8-6f4950d23967	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-10 20:31:44.297581+01
5fc61d71-b68e-470a-aa03-7f3a7f90ef3f	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-10 20:31:44.35804+01
1a64eae9-245d-4537-a317-471cf18b8d62	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"schoolCount": 1}	2026-12-10 20:31:44.36404+01
71fa4a45-2816-458a-83dc-2b8882bf19c7	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:TfOks+eV+DPlaMpZe+Stj	qeWHkAN2ee6vzPU1ShIvuRC+73Dr0rAZdObCB70HOQo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 20:31:44.415127+01
e173f862-8311-441b-983f-642ad4b2f759	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:Se7jtt1ah6zl/RoGvrmNQ	LJ/nQHD4kwEhICPIiAxvzo+wSglP7tiY2CPxrFs6Q1M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 20:31:44.436679+01
3529ceb5-736e-4e6a-83fe-2c1358315d64	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-10 20:32:15.420508+01
98dc92c2-9bdc-49ed-b1fc-da325c9905e7	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-10 20:32:15.440549+01
0e4f0d4d-30ef-42fd-8dc5-4a2f280bd3bf	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-10 20:32:15.467109+01
0bbc0187-4f73-4957-b6b8-247af26df26e	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:IMhxb5PnZZT+50fjpq6GH	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 16:10:17.510308+01
1b36cfb8-2078-4543-b750-71798fa3abf6	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:/5R2IZm4kWcYjlXUcjf1q	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 16:20:14.126988+01
d2fd0559-3ab0-4e9b-92d9-124ec09e5c0e	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 23:43:51.654562+01
fc1124c7-5649-4c2d-92a3-0c28b9b224a0	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:PF1iYvBhF/eAuFUfrg9YR	WE3Dp4dVddFSrUM7FOqoJxDHfxONAh20H4k0LJZXf3M=	school-discovery	t	{}	2026-12-11 23:43:51.708952+01
ad1c6210-8374-4f41-b497-aa206bfb37b8	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 23:43:51.745493+01
f426f166-1b1d-4fc2-9a4a-0ea5c74f4374	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-11 23:43:51.758593+01
7bfcd6ef-f060-4985-a9cc-4e0894e26c22	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{}	2026-12-11 23:43:51.784667+01
8092ddd2-8aee-4a08-bf50-98c4601e98b7	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:oMNJmZAdRk5mZOy1tyDcj	VJRP07iBE4GNygdgBIrslYgRoKHtQVavqhpf6R/qsZE=	school-discovery	t	{"schoolCount": 1}	2026-12-11 23:43:51.78767+01
71aebf1a-c28d-41ad-bf82-19e01e720af0	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:TfOks+eV+DPlaMpZe+Stj	qeWHkAN2ee6vzPU1ShIvuRC+73Dr0rAZdObCB70HOQo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 23:43:51.810757+01
b21da7d1-83f0-473a-8989-f80107285519	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:Se7jtt1ah6zl/RoGvrmNQ	LJ/nQHD4kwEhICPIiAxvzo+wSglP7tiY2CPxrFs6Q1M=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 23:43:51.828281+01
94420b26-1f83-409b-90e2-23533e18a87c	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-11 23:44:03.541785+01
b7b145ae-6a65-4365-a25b-3ab418653813	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-11 23:44:03.555799+01
e6a26700-e756-40ad-9774-824b3e687230	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:tAblEQB21L5vjG30fVX5v	KRzNRaGRPN2oTtfA9kdvsUpfJ2gUM4hlnklpsQozLqs=	school-discovery	t	{}	2026-12-11 23:44:03.571343+01
0453c9fd-dbd2-456c-8a6e-88153fc9adfd	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{"tokenType": "impersonation"}	2026-12-12 19:47:26.727191+01
0fefb580-3ee9-4bd6-8e8b-1830598abfa8	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{"tokenType": "impersonation"}	2026-12-12 19:53:25.744822+01
43970081-c1da-4c3e-87b7-b6b558f4cc32	\N	\N	\N	CODE_SENT	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"expiresInSeconds": 600}	2026-12-12 21:28:08.295304+01
e2d12671-c324-4e55-81ea-dfac18a4295b	\N	\N	\N	TOKEN_ISSUED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-12 21:28:37.022484+01
0d7659a1-8581-48b6-aa6a-a71de8cf256f	\N	\N	\N	TOKEN_CONSUMED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{}	2026-12-12 21:28:37.187322+01
ee27597a-8143-497a-af48-0e2a1dd34004	\N	\N	\N	SCHOOLS_DISCLOSED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolCount": 1}	2026-12-12 21:28:37.22439+01
0fb4f72e-c4eb-46a5-8a0a-4794858946b4	\N	\N	\N	SCHOOL_SELECTED	SCHOOL_DISCOVERY	\N	email_hmac=v1:nNUbDsZ4CxYmec61XFxyW	6N6+cKa7xOKN3e8dIkqH/x5vUyly7t3c1d8CGhfgmGo=	school-discovery	t	{"schoolId": "10000000-0000-4000-8000-000000000001"}	2026-12-12 21:28:37.622689+01
536ad095-f586-4aec-bdeb-11a081e02e8f	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{"tokenType": "impersonation"}	2026-12-12 21:29:16.364131+01
934c8b32-0d78-4dca-ae28-d9047f71a421	11111111-1111-1111-1111-111111111111	10000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	IMPERSONATION_STARTED	ORGANIZATION	10000000-0000-4000-8000-000000000001	Platform administrator started a tenant impersonation session	0:0:0:0:0:0:0:1	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	t	{"tokenType": "impersonation"}	2026-12-12 21:31:44.087011+01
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
4e47a0aa-eb68-4643-8266-04c7e2ba3a3d	PLATFORM_DOCS_VIEW	View the handbook draft and published version	2026-11-26 21:19:12.288892+01
127c7a0f-8bbc-4504-a05f-e3cbdac66860	PLATFORM_DOCS_MANAGE	Edit the handbook draft without publishing it	2026-11-26 21:19:12.288892+01
ebb3b58a-58fb-4470-be94-d131674dcd32	PLATFORM_DOCS_PUBLISH	Publish or roll back the handbook	2026-11-26 21:19:12.288892+01
d913dbd6-ebd2-47b0-a29e-f0cc52c82c9f	CMS_PAGE_VIEW	View website CMS pages	2026-12-05 01:08:59.675472+01
c5a4eb80-7e64-4129-852b-ec69b195f579	CMS_PAGE_CREATE	Create website CMS pages	2026-12-05 01:08:59.675472+01
9b54de40-f7de-49d0-9a07-ef0e4fd840b5	CMS_PAGE_EDIT	Edit website CMS page content	2026-12-05 01:08:59.675472+01
5667aaf0-3215-4317-8599-e1b2842dd3a9	CMS_PAGE_PUBLISH	Publish or unpublish website CMS pages	2026-12-05 01:08:59.675472+01
2f26d3af-7a0d-449e-a529-70c9b61deb8a	CMS_PAGE_DELETE	Archive or delete website CMS pages	2026-12-05 01:08:59.675472+01
57ab60d0-45f0-4342-819e-cfc54a150189	CMS_MEDIA_VIEW	View website CMS media library	2026-12-05 01:08:59.675472+01
7e970956-2b14-45f8-941a-0939db3e7247	CMS_MEDIA_UPLOAD	Upload or replace website CMS media	2026-12-05 01:08:59.675472+01
5d6a5f91-502b-4f0b-bd88-87fc6a1a0ebf	CMS_MEDIA_DELETE	Delete website CMS media	2026-12-05 01:08:59.675472+01
fb7b5999-b978-4f6a-851b-68f324085bfb	CMS_NAV_EDIT	Edit website navigation	2026-12-05 01:08:59.675472+01
ad843b9f-41cb-4523-8d68-d16ab1b5ae9a	CMS_SETTINGS_EDIT	Edit website global settings	2026-12-05 01:08:59.675472+01
5f64427f-8de0-42ce-8a5f-b7cea06fc893	CMS_REVISION_RESTORE	Restore previous website page versions	2026-12-05 01:08:59.675472+01
50c19019-6098-484e-a7f4-0f698ff0f732	CMS_ARTICLE_VIEW	View CMS articles and revisions	2026-12-06 23:21:38.362332+01
cabb29d1-2f82-47e7-b0e8-a37974f9e998	CMS_ARTICLE_CREATE	Create CMS articles	2026-12-06 23:21:38.362332+01
40d9f3fe-a96b-48c0-a365-9966d5d6eb6c	CMS_ARTICLE_EDIT	Edit CMS articles and drafts	2026-12-06 23:21:38.362332+01
7d67b0e6-65af-4882-b547-e1d1311b15fa	CMS_ARTICLE_PUBLISH	Publish, schedule, or unpublish CMS articles	2026-12-06 23:21:38.362332+01
607a49a4-d517-409e-a8c9-f41227f8fe3a	CMS_ARTICLE_ARCHIVE	Archive CMS articles	2026-12-06 23:21:38.362332+01
229d52d8-a794-4176-92fd-61299f7237a0	CMS_ARTICLE_HARD_DELETE	Permanently delete archived CMS articles	2026-12-06 23:21:38.362332+01
e300bb7a-bdab-4eac-8c23-404ddbd407a5	CMS_ARTICLE_REVISION_RESTORE	Restore CMS article revisions	2026-12-06 23:21:38.362332+01
c7080e5c-302d-4155-b457-b06aa61e7f5f	CMS_ARTICLE_CATEGORY_MANAGE	Manage CMS article categories	2026-12-06 23:21:38.362332+01
066e4792-a318-4c93-8fe7-4b084db8bc54	CMS_ARTICLE_TAG_MANAGE	Manage CMS article tags	2026-12-06 23:21:38.362332+01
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
8a6b7df2-bfca-4a07-9d65-f469fde62572	11111111-1111-1111-1111-111111111111	LuXa4TXWlprJtEORcYlL8Ra667m+JWpgHI/IL0xpuB8=	curl/8.22.0	2026-11-22 17:54:25.519708+01	2026-11-29 17:54:25+01	\N
f94e4170-8d04-4373-bb56-2b07d0a8a691	11111111-1111-1111-1111-111111111111	F/6Zfua35FeGgToZdA3YcRMVMaQRX/Q+Ul1JxEfIm/0=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-22 17:54:40.67229+01	2026-11-29 17:54:40+01	\N
2ae1ca2c-0ea7-478d-b3b3-e80deb5e23d9	11111111-1111-1111-1111-111111111111	kjfvZ3HN8v7ssy85qBQhoWORRpD3/v17oC89TxqqUzY=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-22 17:54:55.746364+01	2026-11-29 17:54:55+01	\N
1d5da433-ceb5-44b1-8bc5-eb4a12f8b2c6	11111111-1111-1111-1111-111111111111	Z4B6db67H7lTtueiWPnXbmx2GYhNJLK8LPgWlnf8mBk=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-22 17:55:11.109186+01	2026-11-29 17:55:11+01	\N
4d7093db-bbb1-4c5d-b7d7-c2c3a290f972	11111111-1111-1111-1111-111111111111	rV486c67hYhMrhuDFmFIecWESh+M4B+KzAYs8jUTkoY=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-22 17:55:29.137305+01	2026-11-29 17:55:29+01	\N
03de3b95-79b5-4a64-8188-4da199f037bb	11111111-1111-1111-1111-111111111111	LELZhCRLXG5J/xMJfc/5rZQh9uEZuxrW8xChoTiuyx0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-26 21:28:09.878792+01	2026-12-03 21:28:09+01	2026-11-27 09:09:53.5659+01
1b07505c-526e-4508-bad2-762a84431405	11111111-1111-1111-1111-111111111111	zdu+xduy276vcgiVdPmjK3C+eKUZtnQzdP/0gp1SENg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-27 09:09:56.616013+01	2026-12-04 09:09:56+01	2026-11-27 09:10:01.55685+01
2acff76d-9a9d-49b1-b14d-93ce21921627	11111111-1111-1111-1111-111111111111	PJuoVzDsBm1b/MMbvtT643UUzMKrSK7QG3HXg6tiXIU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-27 09:10:07.835884+01	2026-12-04 09:10:07+01	2026-11-27 09:10:57.570462+01
bcaeacfe-c553-4759-a38c-59573e1e8917	11111111-1111-1111-1111-111111111111	uotWo6dIXUud4dEhsN3RfNDmFCNt4fFBpAZzoIIM8Lw=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-27 09:11:00.357125+01	2026-12-04 09:11:00+01	2026-11-27 09:27:36.184697+01
804b06ac-484f-4856-9469-cb9a3b45c724	11111111-1111-1111-1111-111111111111	KFRzNmQtTEDz2KXtfVKfFhNJOFY2VjuXJ0FeRKzL4Gk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-27 09:27:38.39639+01	2026-12-04 09:27:38+01	2026-11-28 15:38:03.172533+01
db5f39c4-09a1-415f-a04f-e045392e1508	11111111-1111-1111-1111-111111111111	MnYmAox8+Ub7LZ47FTFCXfrClZjMWUIILHkkqCaKpIU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-28 15:38:05.474676+01	2026-12-05 15:38:05+01	2026-11-28 15:58:19.024293+01
7275d778-0851-4909-a555-812c23c4763b	11111111-1111-1111-1111-111111111111	tLo0VSVAlukgjCsMdDaY2waHE0wU+KvwU+4MqTwEq/Q=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-28 15:58:31.25752+01	2026-12-05 15:58:31+01	\N
640719c0-7b0b-4d22-af81-b961582f6b9e	11111111-1111-1111-1111-111111111111	lRsSdd1mFaFoftxWX1S5yVax/6w9qUFBj+XclKKQF5Q=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 16:04:52.090025+01	2026-12-05 16:04:52+01	\N
b5843fb8-f31f-40d2-a5b2-34caf02dec8c	11111111-1111-1111-1111-111111111111	XEWzGFhs3jjtbmU8NHl/wInTJdg0vPq4Md/XN+Bdi9I=	node	2026-11-28 16:05:59.74192+01	2026-12-05 16:05:59+01	\N
9cabcbff-7ec2-414c-a7a1-b2b53b1932a6	11111111-1111-1111-1111-111111111111	gaGLkUdZcfgkVUv2zgJJ4KKQa0mH08itDp6gQ/BIZmA=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 16:09:06.32926+01	2026-12-05 16:09:06+01	\N
03160099-eca5-4556-8233-ed7bf1ec397a	11111111-1111-1111-1111-111111111111	ytgSZD95gE66ER8EIKkHs32n7sjJVwsM/WK0Ge6/EUU=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 16:09:29.383338+01	2026-12-05 16:09:29+01	\N
4f265c87-b390-4581-a3ca-68cc68346844	11111111-1111-1111-1111-111111111111	3ohshDRuWSJz0dUOIfJQpmBCp4i1DGN9iSo+xrigIHc=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 16:14:46.014866+01	2026-12-05 16:14:46+01	\N
e88b9d6c-059e-4a54-9826-61ae7bd5c986	11111111-1111-1111-1111-111111111111	WQ7UI/QF17WyjxEg4iRWIQoW/O0DbASMDrRX4OU1XvI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-28 16:00:26.955101+01	2026-12-05 16:00:26+01	2026-11-28 16:51:00.380273+01
d120252b-5996-4f9d-9675-fde0250a0378	a91526a3-fe0c-4b20-9738-7f0b08b299b7	K1Gs23owLqbMZtnlsRWhDiq6Q3rvFer1j63q2YIcdQs=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-28 16:51:05.305968+01	2026-12-05 16:51:05+01	\N
84acf943-9ee0-4640-be2d-d01cd894dd3d	11111111-1111-1111-1111-111111111111	bGNg2WyZocF/O4JFl82QV5FDgizPj9JvDUKsm9YLaDA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-28 16:51:26.492538+01	2026-12-05 16:51:26+01	\N
a1bb4c41-824e-42b0-8656-4778ad78caa5	11111111-1111-1111-1111-111111111111	L/gR/eezYdx8tt+xO2odH61v83EEBBgqlSAqpw3N+Ko=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-28 17:17:03.461835+01	2026-12-05 17:17:03+01	\N
77404897-71ca-4d4a-95ed-a749c46fddf8	11111111-1111-1111-1111-111111111111	JnmlIBBjZlMvXFJvtVLt+7FiJsAOLPuEA5S1TRfwTow=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:17:50.756189+01	2026-12-05 17:17:50+01	\N
d6a26da2-9a8b-46f9-b7a0-0254bc8b8f64	11111111-1111-1111-1111-111111111111	NL1ichrk6+qrWf9IE8Lbyw3ytooO1jz0Dn/uzHnxw38=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:18:25.068392+01	2026-12-05 17:18:25+01	\N
dffaa35e-3d05-4609-83cb-ce4896f428fc	11111111-1111-1111-1111-111111111111	5qJ8VcaOHE3WdLifx5mpTFjj4/jV75cHHopKfm06RCY=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:20:29.565153+01	2026-12-05 17:20:29+01	\N
995e91e2-c8d6-4cf2-b664-9c2d7e10a4eb	11111111-1111-1111-1111-111111111111	9gzXag75T611lSoN+8ZGJJpBU3qJZqkLHOZ3weiuR/U=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:21:29.88263+01	2026-12-05 17:21:29+01	\N
3306e49c-54d7-41ba-aba0-9d3d05503f43	11111111-1111-1111-1111-111111111111	9mQfT7IXdVfCSK8XmXcSX4w0PZ/S7vKT10Emp/OemJM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:23:06.682467+01	2026-12-05 17:23:06+01	\N
9fbbec31-2ba0-41d6-900c-6e302a059c56	11111111-1111-1111-1111-111111111111	fAX8TMUU+LWZgVeryH45S5QVyvZaBdTEie54+OucNWM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:24:03.169292+01	2026-12-05 17:24:03+01	\N
59b85a12-bf98-41ff-9456-b99aa3163990	11111111-1111-1111-1111-111111111111	AfXl2hlwH7msyMwHGjgHlkkFpWBuYTeSMVa8nB1BmH4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:25:28.030709+01	2026-12-05 17:25:28+01	\N
effab5a2-9dfa-4597-bc5e-a871a87db9eb	11111111-1111-1111-1111-111111111111	i+ghkF2LLJV2W0PyVcMMU7OXKBRBNKKwt81fEucz6E0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:26:52.056195+01	2026-12-05 17:26:52+01	\N
ccc62a28-03c0-4d8f-ab4e-bc9fdde53db5	11111111-1111-1111-1111-111111111111	9JorOc2PedTfaecAe6qDauHm71XieouQDFVMW5g/Vhg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 17:29:40.510399+01	2026-12-05 17:29:40+01	\N
7c40cb05-5160-4281-be86-e4ff770199e5	11111111-1111-1111-1111-111111111111	+VkMVMcouH9jyACtReMUgXbHAphbV34uzgwgtSkYXRM=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 18:09:26.868486+01	2026-12-05 18:09:26+01	\N
d3c994f9-7b0a-4169-814f-102b30a7da8a	11111111-1111-1111-1111-111111111111	RA4tXoR13LnnzYY2FeCh6lfALN/kIhqYzgCOkSXvkeE=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 18:09:42.676147+01	2026-12-05 18:09:42+01	\N
73cf4c13-34f0-4a09-8531-b2d5a5d34644	11111111-1111-1111-1111-111111111111	vuzppwDpc9cippWneeHITJHISbEAT2c8Ft/dju7x2NU=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 18:13:38.639203+01	2026-12-05 18:13:38+01	\N
22e20633-9d32-435b-bd97-deb9ddc05fc7	11111111-1111-1111-1111-111111111111	DTd4KLIyyKZ0p7rJ59YCHsJpRPeAJFNKsU/eFdl/nRQ=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 18:17:53.40661+01	2026-12-05 18:17:53+01	\N
3117fff8-a76a-427b-8d4f-9763167ebde6	11111111-1111-1111-1111-111111111111	InwkbZTiXhQkZYfdfno2vEADZLRYrlFO11Ejj2QgoTI=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 18:22:04.505735+01	2026-12-05 18:22:04+01	\N
6c300ce3-a141-4476-b387-8bcb0d1f9aa3	11111111-1111-1111-1111-111111111111	yAOBnZkGlFMbpUmlnMr5bf20CQuU2toFqmEw6zxIiA4=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:04:26.368699+01	2026-12-05 20:04:26+01	\N
cab88f2b-41c8-4aed-b317-727197759fd1	11111111-1111-1111-1111-111111111111	Za6sIZ8xOTs/00uXNuIUNBp2akBtI/bpEl8/EbczgnQ=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:05:02.427099+01	2026-12-05 20:05:02+01	\N
dd047e55-2dc0-4566-8aee-530342113c9f	11111111-1111-1111-1111-111111111111	nFzSSnQy8VUSeHPC3JK5ELdKUAJM1FYpNkQieCYZQeU=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:05:48.666662+01	2026-12-05 20:05:48+01	\N
76392e86-2ace-4959-b68d-2cc8de35f8e9	11111111-1111-1111-1111-111111111111	sFgURIlNiCt5kQqrjnFLm2u0wlT0pIXVxQFNieJ0hWc=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:06:25.490057+01	2026-12-05 20:06:25+01	\N
63f6ceaa-14b2-44d8-af56-c487204abc9d	11111111-1111-1111-1111-111111111111	aUG2YZiCtFwFah1vnlM4ZhLWQsx6dCakRSxWIJoU1vk=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:11:44.778438+01	2026-12-05 20:11:44+01	\N
7681c898-52d9-4544-ab46-f04d9a55f81e	11111111-1111-1111-1111-111111111111	m9PBT7FZcj45N0hCwyHnbyTua04s3LMy5egByoyPb8E=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:12:05.448809+01	2026-12-05 20:12:05+01	\N
6c3f4352-a05e-446e-a87f-364ae3e71891	11111111-1111-1111-1111-111111111111	achYJDjacAvTzLw/DBGs71HFOFKm49lts8lzCWh8CvQ=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-28 20:12:22.175352+01	2026-12-05 20:12:22+01	\N
fe901341-344d-47cf-b7fb-773eae73ed1c	11111111-1111-1111-1111-111111111111	R8B1tQMRQ8V98EQXmrwqUaKKBqkqAmeHzL61sWkE2wc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-28 16:54:18.676153+01	2026-12-05 16:54:18+01	2026-11-28 23:20:06.842418+01
4974c9b4-4927-4191-8395-493aedf31098	11111111-1111-1111-1111-111111111111	ZUtcvGN7qA9OwPz7/Xh812C3GPrv6+XUc9aY5bOsX68=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-05 16:07:47.266881+01	2026-12-12 16:07:47+01	\N
9500e33b-426b-4748-8680-629ed2c2e30c	11111111-1111-1111-1111-111111111111	hazF98EhBEyTLd4ke+6Qt/XeWEeadANhDcJg8+krXp8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:03:45.260787+01	2026-12-13 20:03:45+01	\N
d39e4a73-fca7-4828-882c-e2201717011c	11111111-1111-1111-1111-111111111111	xW6B392RNaQeRTurV8moccm7Ts6QlA1XwiovkznEC4g=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:03:51.884543+01	2026-12-13 20:03:51+01	\N
09706314-5370-4249-887c-f5358fe5e9ef	11111111-1111-1111-1111-111111111111	n7+oX7eO/XRYAS7mY4EGT+acKjRtd+wFkSnskndBsdI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:04:20.067447+01	2026-12-13 20:04:20+01	\N
59c9851b-078c-466e-9bac-517b1b6265ed	11111111-1111-1111-1111-111111111111	Snh9QkWAQEUcU6BWltVQa19knYrrp4ko5Ai8NgoROdE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:04:29.210636+01	2026-12-13 20:04:29+01	\N
6ad0a8b0-4f3c-44cb-886a-c14d91be414e	11111111-1111-1111-1111-111111111111	ZIXVIFlorV2h/fRyn6vG1AYq2Jk67UUEQXEDnmok7SE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:06:38.775306+01	2026-12-13 20:06:38+01	\N
a097eab0-ce4c-4c97-9071-aff969c5b552	11111111-1111-1111-1111-111111111111	LG0UdJbSvM5v7h5GnIkyUdFRtO51nUxUMwPC7J+MnuI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:08:20.102452+01	2026-12-13 20:08:20+01	\N
a9bd194e-3b4c-4ff7-86d5-c814a315c112	11111111-1111-1111-1111-111111111111	wbHD2+YYWkX5Fq4EY/hqN9IRF3G1sFL4ojdoSBqzrro=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-06 20:38:04.727442+01	2026-12-13 20:38:04+01	2026-12-07 13:36:42.227095+01
b19c429e-d6e3-4d03-98c9-1fb94397749d	11111111-1111-1111-1111-111111111111	YCTcirV4lrrSzqb/4l9ELI5f0aaJIAkOE9dcgxutHbo=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 13:38:12.327295+01	2026-12-14 13:38:12+01	\N
cd74a087-ac65-4610-bbb8-1c21faade885	11111111-1111-1111-1111-111111111111	DnVMSwVYqSbWGKryUjXR6Je8iCa+8xRkKE5zDSr8z6M=	Python-urllib/3.14	2026-12-07 13:38:55.079216+01	2026-12-14 13:38:55+01	\N
77b9561e-94bc-4d36-b48d-e34ba1d7352f	11111111-1111-1111-1111-111111111111	yB8sRtleitGun7xPodoSDrt+a2Xs8I8jkfDRkOZeHFc=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 13:39:06.526419+01	2026-12-14 13:39:06+01	\N
ecda1a11-317b-45c7-a53e-c789b80fe050	11111111-1111-1111-1111-111111111111	MBHzeZRLEUHf7QStlmP117Xeelj2+I0hT8lreHFy8dA=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 13:46:44.683289+01	2026-12-14 13:46:44+01	\N
f5a354bf-6a77-4680-b399-d38c8cc4ddc9	11111111-1111-1111-1111-111111111111	Myq6fJzi5KQA3Ail4BqG4LWEtMvqujTPvwKUZOWvj/8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-07 13:48:46.165312+01	2026-12-14 13:48:46+01	\N
7bfb7fc4-7e72-4c44-8ce2-565cd8612046	11111111-1111-1111-1111-111111111111	MW4iodLGLN1G5nIPlvkxttENbl3e/jolr1scLojPLco=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 13:58:11.791454+01	2026-12-14 13:58:11+01	\N
e67072f8-7436-48a7-abfc-c9f1bce4df32	11111111-1111-1111-1111-111111111111	3MJjtF7zRzrz2LyXiM8B1C1IKuo45UzGkSYvPmPTw7Y=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:12:42.173506+01	2026-12-14 14:12:42+01	\N
252d46ef-0c2f-4f7d-9823-b2f44ca8ce75	11111111-1111-1111-1111-111111111111	+GuonClLJVtkdJXufM7w/B9y0xTEVIqkzty5JfwDBJY=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:12:50.79832+01	2026-12-14 14:12:50+01	\N
4ec0cea0-4246-49e2-b7ce-d61593591a8b	11111111-1111-1111-1111-111111111111	pTPERcvXZFboRmNZq07E1JtV6i8/w6RZOYz0vKXgIJw=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:12:57.411121+01	2026-12-14 14:12:57+01	\N
155266d4-098b-4e95-a803-a5efe7c3ffc6	11111111-1111-1111-1111-111111111111	NMf6zzBxPFNx78zl4jPtCIJjoSlmo07PQmuR17oq0FI=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:13:04.574176+01	2026-12-14 14:13:04+01	\N
c697c844-e725-4327-8891-0383f4c9bdbf	11111111-1111-1111-1111-111111111111	t8JMaVPAlwxb2QMUStAembnYJrl7vI0JgBKf9u3nYyA=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:13:11.797185+01	2026-12-14 14:13:11+01	\N
d9305495-8c7c-49cc-b38f-fc05eac54bd0	11111111-1111-1111-1111-111111111111	v0eSAqXRu5IlZ9T7JK78IHpKvTSWlNnFKr3pK22qqUw=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:13:48.421627+01	2026-12-14 14:13:48+01	\N
4adf3ecf-5cbb-401c-b8f8-f56a8fbf92a5	11111111-1111-1111-1111-111111111111	5zvRn9CfyQ1bDn2xWazy+R8gEn0fCYTMAU4QlvonHPI=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 14:13:58.419084+01	2026-12-14 14:13:58+01	\N
30ffa212-8436-4585-87c5-a02a8a17f6a1	11111111-1111-1111-1111-111111111111	3dg6eBihsjj2yvxR1ZfPbxXVYGmQHqJuM1YuQs1dMec=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 15:34:46.024751+01	2026-12-14 15:34:46+01	\N
75873099-4639-4de4-847a-6a851e7aeeae	11111111-1111-1111-1111-111111111111	dE4G/1OJ/ETQRnpkCH1JX4wXUS/1XZ4co6dIT6gCkeE=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 15:41:14.957008+01	2026-12-14 15:41:14+01	\N
c8c0aa01-2232-418d-a628-2474ea462b2e	11111111-1111-1111-1111-111111111111	5tbO2CM+3nP3vB5hZSJYrMEQGqnZtT/DxkSDmsy6Kgs=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-12-07 15:44:00.735282+01	2026-12-14 15:44:00+01	\N
aa837e7f-f227-44a3-87dd-be805d1349dd	11111111-1111-1111-1111-111111111111	d5WMi8/8BaoSF0UM4sMH5S07k+h5SRzZOT8L/2D0Q0c=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-12-07 17:43:17.688291+01	2026-12-14 17:43:17+01	\N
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
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	4e47a0aa-eb68-4643-8266-04c7e2ba3a3d
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	127c7a0f-8bbc-4504-a05f-e3cbdac66860
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	ebb3b58a-58fb-4470-be94-d131674dcd32
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	d913dbd6-ebd2-47b0-a29e-f0cc52c82c9f
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	c5a4eb80-7e64-4129-852b-ec69b195f579
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	9b54de40-f7de-49d0-9a07-ef0e4fd840b5
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	5667aaf0-3215-4317-8599-e1b2842dd3a9
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	2f26d3af-7a0d-449e-a529-70c9b61deb8a
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	57ab60d0-45f0-4342-819e-cfc54a150189
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	7e970956-2b14-45f8-941a-0939db3e7247
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	5d6a5f91-502b-4f0b-bd88-87fc6a1a0ebf
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	fb7b5999-b978-4f6a-851b-68f324085bfb
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	ad843b9f-41cb-4523-8d68-d16ab1b5ae9a
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	5f64427f-8de0-42ce-8a5f-b7cea06fc893
3d241419-14c2-4fb8-94a5-b9defb29a396	d913dbd6-ebd2-47b0-a29e-f0cc52c82c9f
3d241419-14c2-4fb8-94a5-b9defb29a396	c5a4eb80-7e64-4129-852b-ec69b195f579
3d241419-14c2-4fb8-94a5-b9defb29a396	9b54de40-f7de-49d0-9a07-ef0e4fd840b5
3d241419-14c2-4fb8-94a5-b9defb29a396	57ab60d0-45f0-4342-819e-cfc54a150189
3d241419-14c2-4fb8-94a5-b9defb29a396	7e970956-2b14-45f8-941a-0939db3e7247
3d241419-14c2-4fb8-94a5-b9defb29a396	fb7b5999-b978-4f6a-851b-68f324085bfb
3d241419-14c2-4fb8-94a5-b9defb29a396	ad843b9f-41cb-4523-8d68-d16ab1b5ae9a
3d241419-14c2-4fb8-94a5-b9defb29a396	5f64427f-8de0-42ce-8a5f-b7cea06fc893
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	d913dbd6-ebd2-47b0-a29e-f0cc52c82c9f
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	c5a4eb80-7e64-4129-852b-ec69b195f579
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	9b54de40-f7de-49d0-9a07-ef0e4fd840b5
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	5667aaf0-3215-4317-8599-e1b2842dd3a9
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	2f26d3af-7a0d-449e-a529-70c9b61deb8a
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	57ab60d0-45f0-4342-819e-cfc54a150189
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	7e970956-2b14-45f8-941a-0939db3e7247
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	5d6a5f91-502b-4f0b-bd88-87fc6a1a0ebf
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	fb7b5999-b978-4f6a-851b-68f324085bfb
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	ad843b9f-41cb-4523-8d68-d16ab1b5ae9a
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	5f64427f-8de0-42ce-8a5f-b7cea06fc893
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	50c19019-6098-484e-a7f4-0f698ff0f732
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	cabb29d1-2f82-47e7-b0e8-a37974f9e998
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	40d9f3fe-a96b-48c0-a365-9966d5d6eb6c
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	7d67b0e6-65af-4882-b547-e1d1311b15fa
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	607a49a4-d517-409e-a8c9-f41227f8fe3a
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	229d52d8-a794-4176-92fd-61299f7237a0
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	e300bb7a-bdab-4eac-8c23-404ddbd407a5
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	c7080e5c-302d-4155-b457-b06aa61e7f5f
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	066e4792-a318-4c93-8fe7-4b084db8bc54
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	50c19019-6098-484e-a7f4-0f698ff0f732
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	cabb29d1-2f82-47e7-b0e8-a37974f9e998
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	40d9f3fe-a96b-48c0-a365-9966d5d6eb6c
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	7d67b0e6-65af-4882-b547-e1d1311b15fa
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	607a49a4-d517-409e-a8c9-f41227f8fe3a
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	e300bb7a-bdab-4eac-8c23-404ddbd407a5
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	c7080e5c-302d-4155-b457-b06aa61e7f5f
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	066e4792-a318-4c93-8fe7-4b084db8bc54
3d241419-14c2-4fb8-94a5-b9defb29a396	50c19019-6098-484e-a7f4-0f698ff0f732
3d241419-14c2-4fb8-94a5-b9defb29a396	cabb29d1-2f82-47e7-b0e8-a37974f9e998
3d241419-14c2-4fb8-94a5-b9defb29a396	40d9f3fe-a96b-48c0-a365-9966d5d6eb6c
3d241419-14c2-4fb8-94a5-b9defb29a396	e300bb7a-bdab-4eac-8c23-404ddbd407a5
3d241419-14c2-4fb8-94a5-b9defb29a396	c7080e5c-302d-4155-b457-b06aa61e7f5f
3d241419-14c2-4fb8-94a5-b9defb29a396	066e4792-a318-4c93-8fe7-4b084db8bc54
\.


--
-- Data for Name: platform_roles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_roles (id, name, code, description, is_system_role, created_at, updated_at) FROM stdin;
bfd402f4-fb37-49e1-a4ad-f535f7e37ef6	Super Administrator	SUPER_ADMIN	Full platform administration access	t	2026-10-08 14:53:39.408633+01	2026-10-08 14:53:39.408633+01
aaaaaaaa-0000-0000-0000-000000000003	Support Admin	SUPPORT_ADMIN	Handles customer support tickets and read-only org data	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
aaaaaaaa-0000-0000-0000-000000000004	Read-Only Auditor	AUDITOR	Read-only access to all platform data for compliance review	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
aaaaaaaa-0000-0000-0000-000000000005	Feature Manager	FEATURE_MANAGER	Manages feature flags and rollouts	t	2026-10-09 23:12:53.253259+01	2026-10-09 23:12:53.253259+01
3d241419-14c2-4fb8-94a5-b9defb29a396	Website Editor	WEBSITE_EDITOR	Can create and edit website pages and media, but cannot publish.	t	2026-12-05 01:08:59.675472+01	2026-12-05 01:08:59.675472+01
22ce8ff2-cac0-4c5d-993c-d49f51619f2a	Website Publisher	WEBSITE_PUBLISHER	Can create, edit, publish and unpublish website pages and media.	t	2026-12-05 01:08:59.675472+01	2026-12-05 01:08:59.675472+01
\.


--
-- Data for Name: platform_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.platform_settings (setting_key, setting_value, description, is_sensitive, updated_by, created_at, updated_at) FROM stdin;
BILLING.DEFAULT_CURRENCY	NGN	Default currency for new subscriptions	f	\N	2026-10-09 22:19:25.407687+01	2026-10-09 22:19:25.407687+01
INTEGRATIONS.PAYSTACK.SECRET_KEY	REMOVED_TEST_PLACEHOLDER	Paystack secret key (never logged)	t	\N	2026-10-09 22:19:25.407687+01	2026-10-09 22:19:25.407687+01
RECAPTCHA.SITE_KEY		Google reCAPTCHA public site key	f	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
RECAPTCHA.SECRET_KEY		Google reCAPTCHA secret key	t	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
RECAPTCHA.MIN_SCORE	0.5	v3 score threshold (0.0–1.0)	f	\N	2026-10-25 00:56:52.008154+01	2026-10-25 00:56:52.008154+01
PLATFORM_THEME	{"productName":"School OS","primaryColor":"#039C88","accentColor":"#F59E0B","secondaryColor":"#10B981","backgroundColor":"#151B23","sidebarColor":"#FFFFFF","fontFamily":"Bricolage Grotesque"}	Platform theme configuration (JSON, non-sensitive)	f	\N	2026-11-21 13:33:58.364402+01	2026-11-21 13:39:08.966416+01
SUBSCRIPTION.PAYMENT_PROVIDER	\N	Default subscription payment provider code (MANUAL or PAYSTACK).	f	\N	2026-11-22 17:33:04.455127+01	2026-11-22 17:33:04.455127+01
SUBSCRIPTION.PAYSTACK.WEBHOOK_SECRET	\N	Paystack webhook secret for subscription events. Leave blank to keep the current key.	t	\N	2026-11-22 17:33:04.455127+01	2026-11-22 17:33:04.455127+01
SUBSCRIPTION.PAYMENT.CALLBACK_URL	\N	URL Paystack redirects to after a subscription checkout.	f	\N	2026-11-22 17:33:04.455127+01	2026-11-22 17:33:04.455127+01
SUBSCRIPTION.PAYSTACK.INITIALIZE_URL	\N	Optional override for the Paystack transaction initialize URL.	f	\N	2026-11-22 17:33:04.455127+01	2026-11-22 17:33:04.455127+01
SUBSCRIPTION.PAYSTACK.VERIFY_URL	\N	Optional override for the Paystack transaction verify URL.	f	\N	2026-11-22 17:33:04.455127+01	2026-11-22 17:33:04.455127+01
SUBSCRIPTION.PAYSTACK.SECRET_KEY	\N	Paystack secret key for subscription checkouts. Leave blank to keep the current key.	t	11111111-1111-1111-1111-111111111111	2026-11-22 17:33:04.455127+01	2026-11-22 17:55:42.850622+01
SUBSCRIPTION.PAYMENT.RETURN_URL	\N	Return URL shown after checkout.	f	11111111-1111-1111-1111-111111111111	2026-11-22 17:33:04.455127+01	2026-11-22 17:55:11.398256+01
PLATFORM.NAME	School OS	Public-facing platform name shown in emails and UI	f	11111111-1111-1111-1111-111111111111	2026-10-09 22:19:25.407687+01	2026-11-22 18:29:18.970751+01
DOCS.DRAFT	{"articles":[{"slug":"test-article","title":"Test Article","group":"help","order":999,"summary":"Read Test article","body":"<p>𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ We are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.</p>","evidence":"Verified against application source","tags":["school"]}]}	Handbook draft content (JSON, non-sensitive)	f	\N	2026-11-26 21:32:09.860673+01	2026-11-26 21:50:08.672633+01
DOCS.PUBLISHED	{"version":"41fc0908-98c5-4d17-86ff-d17934923f91","publishedAt":"2026-11-26T20:50:33.410502200Z","publishedBy":"platform-admin","sha256":"96c222f33279378d5cfd9ef5fd6faaf847b66816f548096997aef725ee49c56a","articles":[{"slug":"test-article","title":"Test Article","group":"help","order":999,"summary":"Read Test article","body":"<p>𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ We are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.</p>","evidence":"Verified against application source","tags":["school"]}]}	Published handbook snapshot (JSON, non-sensitive)	f	\N	2026-11-26 21:50:33.416022+01	2026-11-26 21:50:33.416022+01
\.


--
-- Data for Name: school_discovery_challenges; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.school_discovery_challenges (id, email_hmac, key_version, code_hmac, attempts, code_consumed_at, expires_at, revoked_at, last_sent_at, sends_day, sends_today, created_at, updated_at) FROM stdin;
12971105-db3b-4f2f-ba95-33e7f256fb4a	v1:AVdmZyfufc7qfUssJ16DbUjvydjdf5UX39MOlwxU6XM=	v1	uzlQGgPZpR434ZRlZpwY7E/IYI21pGHt3y2cHCmgHeM=	0	2026-12-08 23:54:59.468512+01	2026-12-09 00:03:55.57999+01	\N	2026-12-08 23:53:55.57999+01	2026-12-08	6	2026-12-08 14:50:41.097738+01	2026-12-08 23:54:59.525065+01
be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	v1	A36X/YBRqdiePzlePwqKty8ro+gUHQsg0iFkjS9c3yE=	0	\N	2026-12-11 16:20:17.306194+01	\N	2026-12-11 16:10:17.306194+01	2026-12-11	1	2026-12-08 14:55:05.961876+01	2026-12-11 16:10:17.587269+01
dc9eef96-f397-4b88-9a02-25f5adf9c5fe	v1:/5R2IZm4kWcYjlXUcjf1qd7sK8cZmmcClnbgSFW3zg8=	v1	12ZN00okoKAwEGBpF4rLX/EKMSFN7Crfre5Tw/RAlWw=	0	\N	2026-12-11 16:30:14.087594+01	\N	2026-12-11 16:20:14.087594+01	2026-12-11	1	2026-12-11 16:20:14.087594+01	2026-12-11 16:20:14.124991+01
8f9b8933-1515-4036-9a5e-8664a4312467	v1:PF1iYvBhF/eAuFUfrg9YRR9Kx7zc/uoYEfnxaB/MNrM=	v1	rflUMm08rTBiQTsDqoM/w5HrCRjTije7AqMn2Lye1/c=	0	2026-12-11 23:43:51.695124+01	2026-12-11 23:53:51.621013+01	\N	2026-12-11 23:43:51.621013+01	2026-12-11	1	2026-12-08 13:36:21.254897+01	2026-12-11 23:43:51.710951+01
733a09d6-0d4d-43dd-a4c9-76fd0f2db329	v1:oMNJmZAdRk5mZOy1tyDcj9YC/pUX/Xtv/HtaPye89sc=	v1	ANhHfhxaG5t41/aZCEAyqLM2EoxbAxrZou179+lLpnI=	0	2026-12-11 23:43:51.753596+01	2026-12-11 23:53:51.741491+01	\N	2026-12-11 23:43:51.741491+01	2026-12-11	1	2026-12-08 13:36:22.319849+01	2026-12-11 23:43:51.760591+01
493f5851-3708-4b6d-a524-a476a7451e83	v1:TfOks+eV+DPlaMpZe+StjtlOyzkUDMInp1IFxCkZTUk=	v1	bZsuKRLgPOA0EVxtw7seXe9+XN4bjIZOHm0T5aIToKk=	0	\N	2026-12-11 23:53:51.80673+01	\N	2026-12-11 23:43:51.80673+01	2026-12-11	1	2026-12-08 13:36:22.73824+01	2026-12-11 23:43:51.812745+01
93580089-faa8-4f84-90cb-6bd720780f0e	v1:Se7jtt1ah6zl/RoGvrmNQOHOpW0S1YvttveRBNmuh3s=	v1	cdenMcl4Nd/o/xqgW6/j5BlCYLs0GHFR/4Yhzjxf1xI=	0	\N	2026-12-11 23:53:51.822749+01	\N	2026-12-11 23:43:51.822749+01	2026-12-11	1	2026-12-08 13:36:22.772624+01	2026-12-11 23:43:51.829279+01
a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	v1	WqLYpaPxJYC7KumKldIXRTCf4VKJRldB6Vd1qhmemag=	0	2026-12-11 23:44:03.549798+01	2026-12-11 23:54:03.524741+01	\N	2026-12-11 23:44:03.524741+01	2026-12-11	1	2026-12-08 13:33:58.129169+01	2026-12-11 23:44:03.557795+01
1caf8397-e43b-490d-85ca-a13ff933103a	v1:nNUbDsZ4CxYmec61XFxyWszwH629BZ9FhWMFYPJGF4Y=	v1	lBhM1/Xk68jA/2vuJwS+NeRnHAGRwEJ3XNXwX0uF2Ls=	0	2026-12-12 21:28:36.921663+01	2026-12-12 21:38:08.115614+01	\N	2026-12-12 21:28:08.115614+01	2026-12-12	1	2026-12-08 15:11:13.673047+01	2026-12-12 21:28:37.031198+01
\.


--
-- Data for Name: school_discovery_sessions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.school_discovery_sessions (id, challenge_id, email_hmac, token_hash, expires_at, consumed_at, revoked_at, created_at) FROM stdin;
2a6eabee-520d-4235-9d55-823eeaab4ac0	a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	suZCoBkqG+6M+cx3b1V6V2+wjd2PxXYRVf6If7wptlI=	2026-12-08 13:46:50.062017+01	2026-12-08 13:36:50.111803+01	2026-12-10 19:55:34.127655+01	2026-12-08 13:36:50.062017+01
3c2dfdb0-1866-44f5-b9f3-b1e51b792abe	a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	AwVqB6Sp48ZbB5xLjcCFcDtub3/zu7gWcpP4DkdhPZc=	2026-12-08 13:43:58.514621+01	2026-12-08 13:33:59.094717+01	2026-12-08 13:36:50.010494+01	2026-12-08 13:33:58.514621+01
577f2971-8a9a-47f6-bf0b-e66bb160bca4	12971105-db3b-4f2f-ba95-33e7f256fb4a	v1:AVdmZyfufc7qfUssJ16DbUjvydjdf5UX39MOlwxU6XM=	HYlTwaUP+MMg2LnH6eTDbGqVIGXFwLYlnZQK63B2OZw=	2026-12-08 15:28:23.918715+01	2026-12-08 15:18:24.171253+01	2026-12-08 15:19:18.637195+01	2026-12-08 15:18:23.918715+01
99841e97-82ac-4238-8daa-73f850f850c7	8f9b8933-1515-4036-9a5e-8664a4312467	v1:PF1iYvBhF/eAuFUfrg9YRR9Kx7zc/uoYEfnxaB/MNrM=	vKNdTjLWRZCTNL9mk7+Jn2Hz8osVfDdJFxgvxu9yre0=	2026-12-10 20:04:59.696607+01	\N	2026-12-10 20:31:43.877045+01	2026-12-10 19:54:59.696607+01
70d7c2ff-b299-4822-8eba-d6d235a1b6bc	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	isud+fIjGS1Ku1q7Asgpq9D1OD5ryD3xdIfhLYERuZ0=	2026-12-08 15:06:03.358362+01	2026-12-08 14:56:04.436485+01	2026-12-08 15:32:27.576858+01	2026-12-08 14:56:03.358362+01
b5eea989-8bfd-4aec-87b8-35a9798d40da	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	tkKlp35roMsnyWNd1NnLxqpaad/zhx6rApGTSyckuvg=	2026-12-08 15:42:45.729873+01	2026-12-08 15:32:45.767703+01	2026-12-08 15:39:39.623869+01	2026-12-08 15:32:45.729873+01
98f7a543-d176-4bf3-a1a0-e5d579f45b03	733a09d6-0d4d-43dd-a4c9-76fd0f2db329	v1:oMNJmZAdRk5mZOy1tyDcj9YC/pUX/Xtv/HtaPye89sc=	TyKVjqmeXAYdPXRnC46m/Zlfb00PNuqRpt/r0aCP0eg=	2026-12-10 20:04:59.828184+01	2026-12-10 19:54:59.877185+01	2026-12-10 20:31:44.267048+01	2026-12-10 19:54:59.828184+01
b35c496c-4ab3-4853-b281-ec75954e1e78	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	99enV/U+t6nQrCGcql2Qpw71jVZGzIcxtsxi58mB7X8=	2026-12-08 15:49:57.560197+01	2026-12-08 15:39:57.581775+01	2026-12-08 15:53:37.639347+01	2026-12-08 15:39:57.560197+01
2a9bfcd9-ee1b-4ad9-a946-913c45a48f9d	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	vd98huvgXmp96n5xjCbVO7+cKLjLLRGwgNM5IVfE228=	2026-12-08 16:03:49.837884+01	2026-12-08 15:53:49.86462+01	2026-12-08 16:01:49.317088+01	2026-12-08 15:53:49.837884+01
379935c6-a97b-4c0d-9912-7b4ba79f71c9	12971105-db3b-4f2f-ba95-33e7f256fb4a	v1:AVdmZyfufc7qfUssJ16DbUjvydjdf5UX39MOlwxU6XM=	7UGXq2p7YFytV+HobUfUKxQFYAuWWggrN6hbQFkI2zo=	2026-12-08 15:29:38.117883+01	2026-12-08 15:19:38.141758+01	2026-12-08 16:51:15.863547+01	2026-12-08 15:19:38.117883+01
5286376e-9fb5-4433-8795-309e47a3a07f	a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	3OabZm3xo0/i8tr/Rh0Tmp+1lUzdki6victKQOz9vBo=	2026-12-10 20:05:34.163519+01	2026-12-10 19:55:34.20046+01	2026-12-10 20:32:15.393087+01	2026-12-10 19:55:34.163519+01
179e93b8-97d6-4b67-a643-ceceab91d1d1	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	8MrlxU5V945mhWmF84pTC4W/m60bcZt87d6xsjxDz88=	2026-12-08 16:12:09.360293+01	2026-12-08 16:02:09.59051+01	2026-12-08 17:54:00.196718+01	2026-12-08 16:02:09.360293+01
d19979aa-970e-49af-97b8-437a4edabb62	12971105-db3b-4f2f-ba95-33e7f256fb4a	v1:AVdmZyfufc7qfUssJ16DbUjvydjdf5UX39MOlwxU6XM=	K+0+XX5u2OlCyxoTpxk/E9A2874SkANxDLLayrnbFoY=	2026-12-08 17:01:41.520461+01	2026-12-08 16:51:41.770275+01	2026-12-08 23:53:55.57999+01	2026-12-08 16:51:41.520461+01
fafc9b2c-3dbe-45d6-b73a-9a74c1da5961	12971105-db3b-4f2f-ba95-33e7f256fb4a	v1:AVdmZyfufc7qfUssJ16DbUjvydjdf5UX39MOlwxU6XM=	RbdIVoZcF21oEHPyjsr1+WN7MQELQoRSfxICanPJqSM=	2026-12-09 00:04:59.468512+01	2026-12-08 23:54:59.628397+01	\N	2026-12-08 23:54:59.468512+01
84240aea-77b6-4076-ab56-916e379c45cd	8f9b8933-1515-4036-9a5e-8664a4312467	v1:PF1iYvBhF/eAuFUfrg9YRR9Kx7zc/uoYEfnxaB/MNrM=	t0hlD7f7zdTsfIo7YyNEsx3Nmp0wKMl65ipBClsXJH4=	2026-12-08 13:46:21.631206+01	\N	2026-12-10 19:54:59.532706+01	2026-12-08 13:36:21.631206+01
643f3fd2-a08d-4d9d-aa1a-a6a495bb5d5e	733a09d6-0d4d-43dd-a4c9-76fd0f2db329	v1:oMNJmZAdRk5mZOy1tyDcj9YC/pUX/Xtv/HtaPye89sc=	Mb4ShB6Dloq+GSLrXszrkx6fYyB/ER/WwaNss2DTXSQ=	2026-12-08 13:46:22.353593+01	2026-12-08 13:36:22.510617+01	2026-12-10 19:54:59.802573+01	2026-12-08 13:36:22.353593+01
0e42e58b-1176-4191-a141-ba5f9487774c	be7eed9a-5e28-48a4-9ce2-1562bee17aac	v1:IMhxb5PnZZT+50fjpq6GHPONa9ul+jtrGVj70GVVwmo=	npIjaO1s/KyfxDXJjdcOIgF3YIziBoJafz6BtQJ9SPI=	2026-12-08 18:04:29.136242+01	2026-12-08 17:54:29.465248+01	2026-12-11 16:10:17.306194+01	2026-12-08 17:54:29.136242+01
2618ea88-ae5a-48d8-94bc-4959beb21a5e	8f9b8933-1515-4036-9a5e-8664a4312467	v1:PF1iYvBhF/eAuFUfrg9YRR9Kx7zc/uoYEfnxaB/MNrM=	CJG28GTZsWU9d2kxbZm11f2Swu/KnVSFMFaGT35bee0=	2026-12-10 20:41:44.13215+01	\N	2026-12-11 23:43:51.621013+01	2026-12-10 20:31:44.13215+01
c344bc81-49ec-40d5-98d7-1311d7e41dc7	8f9b8933-1515-4036-9a5e-8664a4312467	v1:PF1iYvBhF/eAuFUfrg9YRR9Kx7zc/uoYEfnxaB/MNrM=	6nlYbTfrYEPSDg6+dfI90IRWliLfjXcVHlqzeLHVgwk=	2026-12-11 23:53:51.695124+01	\N	\N	2026-12-11 23:43:51.695124+01
339c68d6-9166-4778-9b52-26492a63c229	733a09d6-0d4d-43dd-a4c9-76fd0f2db329	v1:oMNJmZAdRk5mZOy1tyDcj9YC/pUX/Xtv/HtaPye89sc=	GdLQthy7Iy3fmjjHl2vAH64kHUc6IwZRKMNLgbI01Xw=	2026-12-10 20:41:44.289582+01	2026-12-10 20:31:44.348308+01	2026-12-11 23:43:51.741491+01	2026-12-10 20:31:44.289582+01
3514c53d-567b-4426-b0a5-3fb3b577f94d	733a09d6-0d4d-43dd-a4c9-76fd0f2db329	v1:oMNJmZAdRk5mZOy1tyDcj9YC/pUX/Xtv/HtaPye89sc=	9eIaBcFGB1K/7uU1Bx5pKVbW5SqKMQugB3S0rjzIf4w=	2026-12-11 23:53:51.753596+01	2026-12-11 23:43:51.780655+01	\N	2026-12-11 23:43:51.753596+01
bfd8baea-f993-4e5f-8778-86b64545c31f	a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	WxHxzWDNfuE5bSRF+P7vLBxmH5lC1qAUl25dLHbISjw=	2026-12-10 20:42:15.430412+01	2026-12-10 20:32:15.459885+01	2026-12-11 23:44:03.524741+01	2026-12-10 20:32:15.430412+01
0909bca8-4b63-4965-a0de-fa0362619a0f	a0ed091d-8b9e-40af-b200-e387de30c62d	v1:tAblEQB21L5vjG30fVX5v+6TASdSHl8gpQoDlHQ8Hyw=	O17CyWuX1AzuSDy6/2lXXUxXNHCkGUUD0xdn2o+AlNI=	2026-12-11 23:54:03.549798+01	2026-12-11 23:44:03.567321+01	\N	2026-12-11 23:44:03.549798+01
4dcd5ce3-56c7-4a9d-a523-f3e343596a1f	1caf8397-e43b-490d-85ca-a13ff933103a	v1:nNUbDsZ4CxYmec61XFxyWszwH629BZ9FhWMFYPJGF4Y=	J5Bn8/nNOiPG2oG3N4dBE9wmsLHldTFTSklMzqFVwkw=	2026-12-08 17:45:02.848428+01	2026-12-08 17:35:03.098931+01	2026-12-12 21:28:08.115614+01	2026-12-08 17:35:02.848428+01
718aae23-2951-424d-9a35-e0c1306a586c	1caf8397-e43b-490d-85ca-a13ff933103a	v1:nNUbDsZ4CxYmec61XFxyWszwH629BZ9FhWMFYPJGF4Y=	kNi6YM6X6iJDtUZ9S6wqOTfNzpZPJPXr+AismzU9xMs=	2026-12-12 21:38:36.921663+01	2026-12-12 21:28:37.166166+01	\N	2026-12-12 21:28:36.921663+01
\.


--
-- Data for Name: subscription_entitlement_overrides; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subscription_entitlement_overrides (id, organization_id, resource_code, value, reason, actor_admin_id, expires_at, active, created_at, updated_at) FROM stdin;
8b72f8ee-2519-4bf5-b7f4-5e8b3765769d	10000000-0000-4000-8000-000000000001	attendance	false	test	11111111-1111-1111-1111-111111111111	2026-11-28 16:36:00+01	f	2026-11-28 16:34:54.757786+01	2026-11-28 17:33:09.287481+01
\.


--
-- Data for Name: subscription_instalments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subscription_instalments (id, subscription_id, payment_id, sequence, due_date, amount, currency, status, paid_at, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: subscription_payment_events; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subscription_payment_events (id, provider, provider_reference, status, payload, processed_at, created_at) FROM stdin;
402e41c0-e701-43f4-b659-ec0f39d2a02f	MANUAL	SUB-8439F9E4-3A0D-4A5C-9E89-65574F1DBAAD	SUCCESS	{}	2026-11-28 17:31:27.873342+01	2026-11-28 17:31:27.892518+01
2492b72c-9d65-4118-b2d3-edc8cf36a593	MANUAL	SUB-A6FB10CB-E8D8-417C-BE67-3AB6DCE5FE55	SUCCESS	{}	2026-11-28 17:31:39.337552+01	2026-11-28 17:31:39.340566+01
4b31b1fe-074d-43ae-8c46-1cef0cc7664f	MANUAL	SUB-948EDF97-33C2-45F9-9A53-4BB1A2C8F6C3	IGNORED	{}	2026-11-28 19:52:39.324396+01	2026-11-28 19:52:39.329399+01
66bf8156-1fcc-4ff8-b882-0877e7c7fb8e	PAYSTACK	SUB-948EDF97-33C2-45F9-9A53-4BB1A2C8F6C3	SUCCESS	{}	2026-11-28 20:11:47.002054+01	2026-11-28 20:11:47.009672+01
5b64f83f-2a8d-4650-9f4e-91ebbbdda9f3	PAYSTACK	SUB-C1FF86A1-9088-4460-9F52-9068B314960D	SUCCESS	{}	2026-11-28 22:09:10.039625+01	2026-11-28 22:09:10.052636+01
718a8c30-e249-46ff-b6fc-273c51ccdca4	PAYSTACK	SUB-4248806F-9F7F-4164-8B58-2CEE3F3CDF3C	SUCCESS	{"data": {"id": 6810123312, "log": null, "fees": 200000, "plan": {}, "split": {}, "amount": 18000000, "domain": "test", "paidAt": "2026-11-28T21:57:14.000Z", "source": {"type": "api", "source": "merchant_api", "identifier": null, "entry_point": "transaction_initialize"}, "status": "success", "channel": "card", "message": null, "paid_at": "2026-11-28T21:57:14.000Z", "currency": "NGN", "customer": {"id": 398758494, "email": "elusieemmanuel@gmail.com", "phone": null, "metadata": null, "last_name": null, "first_name": null, "risk_action": "default", "customer_code": "CUS_28p12rv5t8o5afx", "international_format_phone": null}, "metadata": {"kind": "SUBSCRIPTION", "planId": "f9a49e0c-2985-4c5c-b2df-a4a402a6de14", "referrer": "http://localhost:5173/", "durationMonths": 12, "organizationId": "10000000-0000-4000-8000-000000000002", "instalmentNumber": 1, "billingArrangement": "FULL_UPFRONT"}, "order_id": null, "reference": "SUB-4248806F-9F7F-4164-8B58-2CEE3F3CDF3C", "created_at": "2026-11-28T21:57:05.000Z", "fees_split": null, "ip_address": "102.90.123.235", "subaccount": {}, "authorization": {"bin": "408408", "bank": "TEST BANK", "brand": "visa", "last4": "4081", "channel": "card", "exp_year": "2030", "reusable": true, "card_type": "visa ", "exp_month": "12", "signature": "SIG_JmUiAQ49rKBbg1cuosZ1", "account_name": null, "country_code": "NG", "receiver_bank": null, "authorization_code": "AUTH_766qtalot9", "receiver_bank_account_number": null}, "response_code": "00", "fees_breakdown": null, "gateway_response": "Successful", "requested_amount": 18000000, "pos_transaction_data": null, "gateway_response_code": "approved"}, "event": "charge.success"}	2026-11-28 22:57:15.952193+01	2026-11-28 22:57:15.9876+01
a74a7c5f-4335-4f27-9d7f-0633d7f96101	MANUAL	SUB-B6C66970-0A84-4B95-AA5C-1A404FFBFBC1	SUCCESS	{}	2026-12-04 12:58:04.787025+01	2026-12-04 12:58:04.790025+01
\.


--
-- Data for Name: subscriptions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subscriptions (id, organization_id, plan_id, status, start_date, end_date, auto_renew, external_subscription_id, created_at, updated_at, trial_started_at, trial_ends_at, billing_arrangement, instalment_count) FROM stdin;
3217afc9-b898-49cd-a562-b4d148210d06	10000000-0000-4000-8000-000000000001	ba33b1a3-3702-4a96-bb35-46309512af31	ACTIVE	2026-12-04 12:58:04.782044+01	2027-01-04 12:58:04.782044+01	t	SUB-B6C66970-0A84-4B95-AA5C-1A404FFBFBC1	2026-12-04 12:58:04.789025+01	2026-12-04 12:58:04.789025+01	\N	\N	FULL_UPFRONT	\N
aa2675b0-b246-4b4b-8c93-736c98b5ae25	10000000-0000-4000-8000-000000000001	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	EXPIRED	2026-11-28 17:31:39.334511+01	2026-12-04 12:58:04.785025+01	t	SUB-A6FB10CB-E8D8-417C-BE67-3AB6DCE5FE55[TopUp: +500 credits. Reason: Test Deposit]	2026-11-28 17:31:39.340566+01	2026-12-04 12:58:04.805539+01	\N	\N	FULL_UPFRONT	\N
f587b3e1-713b-4477-bf32-58279d98e6d6	10000000-0000-4000-8000-000000000002	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	EXPIRED	2026-11-28 20:11:46.990701+01	2026-11-28 22:09:10.037625+01	t	SUB-948EDF97-33C2-45F9-9A53-4BB1A2C8F6C3	2026-11-28 20:11:47.009672+01	2026-11-28 22:09:10.076177+01	\N	\N	FULL_UPFRONT	\N
c0eeb11d-a110-4b6a-a0fc-6cac010adf54	10000000-0000-4000-8000-000000000002	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	ACTIVE	2026-11-28 22:57:15.931179+01	2027-11-28 22:57:15.931179+01	t	SUB-4248806F-9F7F-4164-8B58-2CEE3F3CDF3C	2026-11-28 22:57:15.98408+01	2026-11-28 22:57:15.98408+01	\N	\N	FULL_UPFRONT	\N
f1efd848-d67f-4132-8ce4-65fd1d0d5e89	10000000-0000-4000-8000-000000000002	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	EXPIRED	2026-11-28 22:09:10.031101+01	2026-11-28 22:57:15.940233+01	t	SUB-C1FF86A1-9088-4460-9F52-9068B314960D	2026-11-28 22:09:10.046628+01	2026-11-28 22:57:16.037609+01	\N	\N	FULL_UPFRONT	\N
f642f978-8560-4de7-a178-e37d1ddbcdd0	62efdf94-efb5-4af4-93d5-12ca880dcc77	ba33b1a3-3702-4a96-bb35-46309512af31	ACTIVE	2026-11-28 16:13:15.042165+01	2027-11-28 16:13:15.042165+01	t	\N	2026-11-28 16:13:15.04517+01	2026-11-28 16:13:15.04517+01	\N	\N	FULL_UPFRONT	\N
75834bf1-8a75-4af4-800b-fb35e9f38b42	10000000-0000-4000-8000-000000000001	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	EXPIRED	2026-11-28 16:11:38.029218+01	2026-11-28 17:31:27.869812+01	t	\N	2026-11-28 16:11:38.048124+01	2026-11-28 17:31:27.910144+01	\N	\N	FULL_UPFRONT	\N
0c4d88e4-6ab1-482a-aac9-39bc42b70375	10000000-0000-4000-8000-000000000001	f9a49e0c-2985-4c5c-b2df-a4a402a6de14	EXPIRED	2026-11-28 17:31:27.857254+01	2026-11-28 17:31:39.33694+01	t	SUB-8439F9E4-3A0D-4A5C-9E89-65574F1DBAAD	2026-11-28 17:31:27.891514+01	2026-11-28 17:31:39.35628+01	\N	\N	FULL_UPFRONT	\N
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
-- Name: cms_article_categories cms_article_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_categories
    ADD CONSTRAINT cms_article_categories_pkey PRIMARY KEY (id);


--
-- Name: cms_article_category_map cms_article_category_map_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_category_map
    ADD CONSTRAINT cms_article_category_map_pkey PRIMARY KEY (article_id, category_id);


--
-- Name: cms_article_schedule_attempts cms_article_schedule_attempts_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_schedule_attempts
    ADD CONSTRAINT cms_article_schedule_attempts_pkey PRIMARY KEY (id);


--
-- Name: cms_article_slug_registry cms_article_slug_registry_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_slug_registry
    ADD CONSTRAINT cms_article_slug_registry_pkey PRIMARY KEY (slug);


--
-- Name: cms_article_tag_map cms_article_tag_map_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_tag_map
    ADD CONSTRAINT cms_article_tag_map_pkey PRIMARY KEY (article_id, tag_id);


--
-- Name: cms_article_tags cms_article_tags_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_tags
    ADD CONSTRAINT cms_article_tags_pkey PRIMARY KEY (id);


--
-- Name: cms_article_version_categories cms_article_version_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_categories
    ADD CONSTRAINT cms_article_version_categories_pkey PRIMARY KEY (article_version_id, category_slug);


--
-- Name: cms_article_version_media_refs cms_article_version_media_refs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_media_refs
    ADD CONSTRAINT cms_article_version_media_refs_pkey PRIMARY KEY (article_version_id, media_storage_key, usage);


--
-- Name: cms_article_version_tags cms_article_version_tags_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_tags
    ADD CONSTRAINT cms_article_version_tags_pkey PRIMARY KEY (article_version_id, tag_slug);


--
-- Name: cms_article_versions cms_article_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_versions
    ADD CONSTRAINT cms_article_versions_pkey PRIMARY KEY (id);


--
-- Name: cms_articles cms_articles_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_articles
    ADD CONSTRAINT cms_articles_pkey PRIMARY KEY (id);


--
-- Name: cms_audit_log cms_audit_log_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_audit_log
    ADD CONSTRAINT cms_audit_log_pkey PRIMARY KEY (id);


--
-- Name: cms_contact_outbox cms_contact_outbox_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_contact_outbox
    ADD CONSTRAINT cms_contact_outbox_pkey PRIMARY KEY (id);


--
-- Name: cms_footer cms_footer_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_footer
    ADD CONSTRAINT cms_footer_pkey PRIMARY KEY (group_key);


--
-- Name: cms_media cms_media_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_media
    ADD CONSTRAINT cms_media_pkey PRIMARY KEY (id);


--
-- Name: cms_media cms_media_storage_key_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_media
    ADD CONSTRAINT cms_media_storage_key_key UNIQUE (storage_key);


--
-- Name: cms_nav_items cms_nav_items_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_nav_items
    ADD CONSTRAINT cms_nav_items_pkey PRIMARY KEY (id);


--
-- Name: cms_page_media_refs cms_page_media_refs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_media_refs
    ADD CONSTRAINT cms_page_media_refs_pkey PRIMARY KEY (page_slug, media_storage_key);


--
-- Name: cms_page_versions cms_page_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_versions
    ADD CONSTRAINT cms_page_versions_pkey PRIMARY KEY (id);


--
-- Name: cms_pages cms_pages_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_pages
    ADD CONSTRAINT cms_pages_pkey PRIMARY KEY (slug);


--
-- Name: cms_settings cms_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_settings
    ADD CONSTRAINT cms_settings_pkey PRIMARY KEY (key);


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
-- Name: plan_resource_assignments plan_resource_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resource_assignments
    ADD CONSTRAINT plan_resource_assignments_pkey PRIMARY KEY (id);


--
-- Name: plan_resources plan_resources_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resources
    ADD CONSTRAINT plan_resources_pkey PRIMARY KEY (id);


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
-- Name: school_discovery_challenges school_discovery_challenges_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.school_discovery_challenges
    ADD CONSTRAINT school_discovery_challenges_pkey PRIMARY KEY (id);


--
-- Name: school_discovery_sessions school_discovery_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.school_discovery_sessions
    ADD CONSTRAINT school_discovery_sessions_pkey PRIMARY KEY (id);


--
-- Name: school_discovery_sessions school_discovery_sessions_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.school_discovery_sessions
    ADD CONSTRAINT school_discovery_sessions_token_hash_key UNIQUE (token_hash);


--
-- Name: subscription_entitlement_overrides subscription_entitlement_overrides_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_entitlement_overrides
    ADD CONSTRAINT subscription_entitlement_overrides_pkey PRIMARY KEY (id);


--
-- Name: subscription_instalments subscription_instalments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_instalments
    ADD CONSTRAINT subscription_instalments_pkey PRIMARY KEY (id);


--
-- Name: subscription_payment_events subscription_payment_events_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_payment_events
    ADD CONSTRAINT subscription_payment_events_pkey PRIMARY KEY (id);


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
-- Name: plan_resource_assignments uk_plan_resource_assignment; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resource_assignments
    ADD CONSTRAINT uk_plan_resource_assignment UNIQUE (plan_id, resource_id);


--
-- Name: plan_resources uk_plan_resources_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resources
    ADD CONSTRAINT uk_plan_resources_code UNIQUE (code);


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
-- Name: subscription_instalments uk_subscription_instalment_sequence; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_instalments
    ADD CONSTRAINT uk_subscription_instalment_sequence UNIQUE (subscription_id, sequence);


--
-- Name: subscription_payment_events uk_subscription_payment_event_reference; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_payment_events
    ADD CONSTRAINT uk_subscription_payment_event_reference UNIQUE (provider, provider_reference);


--
-- Name: cms_article_categories uq_cms_article_categories_slug; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_categories
    ADD CONSTRAINT uq_cms_article_categories_slug UNIQUE (slug);


--
-- Name: cms_article_schedule_attempts uq_cms_article_schedule_attempts_article_gen_attempt; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_schedule_attempts
    ADD CONSTRAINT uq_cms_article_schedule_attempts_article_gen_attempt UNIQUE (article_id, retry_generation, attempt_no);


--
-- Name: cms_article_tags uq_cms_article_tags_slug; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_tags
    ADD CONSTRAINT uq_cms_article_tags_slug UNIQUE (slug);


--
-- Name: cms_article_versions uq_cms_article_versions_article_no; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_versions
    ADD CONSTRAINT uq_cms_article_versions_article_no UNIQUE (article_id, version_no);


--
-- Name: cms_page_versions uq_cms_page_versions_slug_no; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_versions
    ADD CONSTRAINT uq_cms_page_versions_slug_no UNIQUE (page_slug, version_no);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_cms_article_categories_active; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_categories_active ON public.cms_article_categories USING btree (is_active, name);


--
-- Name: idx_cms_article_category_map_category; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_category_map_category ON public.cms_article_category_map USING btree (category_id);


--
-- Name: idx_cms_article_schedule_attempts_article; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_schedule_attempts_article ON public.cms_article_schedule_attempts USING btree (article_id, retry_generation, attempt_no DESC);


--
-- Name: idx_cms_article_schedule_attempts_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_schedule_attempts_status ON public.cms_article_schedule_attempts USING btree (status, lease_expires_at);


--
-- Name: idx_cms_article_slug_registry_article; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_slug_registry_article ON public.cms_article_slug_registry USING btree (article_id);


--
-- Name: idx_cms_article_slug_registry_published_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_slug_registry_published_version ON public.cms_article_slug_registry USING btree (published_version_id);


--
-- Name: idx_cms_article_slug_registry_scheduled_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_slug_registry_scheduled_version ON public.cms_article_slug_registry USING btree (scheduled_version_id);


--
-- Name: idx_cms_article_tag_map_tag; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_tag_map_tag ON public.cms_article_tag_map USING btree (tag_id);


--
-- Name: idx_cms_article_tags_active; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_tags_active ON public.cms_article_tags USING btree (is_active, name);


--
-- Name: idx_cms_article_version_categories_category; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_version_categories_category ON public.cms_article_version_categories USING btree (category_id);


--
-- Name: idx_cms_article_version_media_refs_media; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_version_media_refs_media ON public.cms_article_version_media_refs USING btree (media_storage_key);


--
-- Name: idx_cms_article_version_tags_tag; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_version_tags_tag ON public.cms_article_version_tags USING btree (tag_id);


--
-- Name: idx_cms_article_versions_article; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_versions_article ON public.cms_article_versions USING btree (article_id, version_no DESC);


--
-- Name: idx_cms_article_versions_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_article_versions_status ON public.cms_article_versions USING btree (status);


--
-- Name: idx_cms_articles_draft_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_draft_version ON public.cms_articles USING btree (current_draft_version_id);


--
-- Name: idx_cms_articles_published_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_published_at ON public.cms_articles USING btree (published_at DESC);


--
-- Name: idx_cms_articles_published_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_published_version ON public.cms_articles USING btree (current_published_version_id);


--
-- Name: idx_cms_articles_scheduled_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_scheduled_at ON public.cms_articles USING btree (scheduled_at) WHERE (scheduled_at IS NOT NULL);


--
-- Name: idx_cms_articles_scheduled_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_scheduled_version ON public.cms_articles USING btree (scheduled_version_id);


--
-- Name: idx_cms_articles_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_status ON public.cms_articles USING btree (status);


--
-- Name: idx_cms_articles_updated_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_articles_updated_at ON public.cms_articles USING btree (updated_at DESC);


--
-- Name: idx_cms_audit_log_admin; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_audit_log_admin ON public.cms_audit_log USING btree (admin_id, created_at DESC);


--
-- Name: idx_cms_audit_log_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_audit_log_created ON public.cms_audit_log USING btree (created_at DESC);


--
-- Name: idx_cms_contact_outbox_status_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_contact_outbox_status_created ON public.cms_contact_outbox USING btree (status, created_at);


--
-- Name: idx_cms_media_published; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_media_published ON public.cms_media USING btree (is_published, created_at DESC);


--
-- Name: idx_cms_nav_items_parent; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_nav_items_parent ON public.cms_nav_items USING btree (parent_id, order_idx);


--
-- Name: idx_cms_nav_items_visible; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_nav_items_visible ON public.cms_nav_items USING btree (visible, order_idx);


--
-- Name: idx_cms_page_versions_page; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_page_versions_page ON public.cms_page_versions USING btree (page_slug, version_no DESC);


--
-- Name: idx_cms_page_versions_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cms_page_versions_status ON public.cms_page_versions USING btree (status);


--
-- Name: idx_discovery_challenge_email; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_discovery_challenge_email ON public.school_discovery_challenges USING btree (email_hmac);


--
-- Name: idx_discovery_challenge_expiry; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_discovery_challenge_expiry ON public.school_discovery_challenges USING btree (expires_at);


--
-- Name: idx_discovery_session_email; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_discovery_session_email ON public.school_discovery_sessions USING btree (email_hmac);


--
-- Name: idx_discovery_session_expiry; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_discovery_session_expiry ON public.school_discovery_sessions USING btree (expires_at);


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
-- Name: idx_plan_resource_assignments_plan; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_plan_resource_assignments_plan ON public.plan_resource_assignments USING btree (plan_id);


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
-- Name: idx_subscription_instalments_due; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscription_instalments_due ON public.subscription_instalments USING btree (due_date) WHERE ((status)::text = 'PENDING'::text);


--
-- Name: idx_subscription_overrides_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscription_overrides_org ON public.subscription_entitlement_overrides USING btree (organization_id, resource_code) WHERE (active = true);


--
-- Name: idx_subscription_payment_events_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_subscription_payment_events_created ON public.subscription_payment_events USING btree (created_at DESC);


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
-- Name: uq_discovery_challenge_email; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_discovery_challenge_email ON public.school_discovery_challenges USING btree (email_hmac);


--
-- Name: uq_tenant_tombstones_open_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_tenant_tombstones_open_org ON public.tenant_tombstones USING btree (organization_id) WHERE (restored_at IS NULL);


--
-- Name: ux_cms_article_schedule_attempts_active_claim; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX ux_cms_article_schedule_attempts_active_claim ON public.cms_article_schedule_attempts USING btree (article_id) WHERE ((status)::text = 'CLAIMED'::text);


--
-- Name: cms_article_versions trg_cms_article_versions_immutable; Type: TRIGGER; Schema: public; Owner: postgres
--

CREATE TRIGGER trg_cms_article_versions_immutable BEFORE UPDATE ON public.cms_article_versions FOR EACH ROW EXECUTE FUNCTION public.cms_article_versions_immutable_guard();


--
-- Name: cms_article_category_map fk_cms_article_category_map_article; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_category_map
    ADD CONSTRAINT fk_cms_article_category_map_article FOREIGN KEY (article_id) REFERENCES public.cms_articles(id) ON DELETE CASCADE;


--
-- Name: cms_article_category_map fk_cms_article_category_map_category; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_category_map
    ADD CONSTRAINT fk_cms_article_category_map_category FOREIGN KEY (category_id) REFERENCES public.cms_article_categories(id) ON DELETE RESTRICT;


--
-- Name: cms_article_schedule_attempts fk_cms_article_schedule_attempts_article; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_schedule_attempts
    ADD CONSTRAINT fk_cms_article_schedule_attempts_article FOREIGN KEY (article_id) REFERENCES public.cms_articles(id) ON DELETE CASCADE;


--
-- Name: cms_article_schedule_attempts fk_cms_article_schedule_attempts_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_schedule_attempts
    ADD CONSTRAINT fk_cms_article_schedule_attempts_version FOREIGN KEY (scheduled_version_id) REFERENCES public.cms_article_versions(id) ON DELETE CASCADE;


--
-- Name: cms_article_slug_registry fk_cms_article_slug_registry_article; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_slug_registry
    ADD CONSTRAINT fk_cms_article_slug_registry_article FOREIGN KEY (article_id) REFERENCES public.cms_articles(id) ON DELETE CASCADE;


--
-- Name: cms_article_slug_registry fk_cms_article_slug_registry_published_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_slug_registry
    ADD CONSTRAINT fk_cms_article_slug_registry_published_version FOREIGN KEY (published_version_id) REFERENCES public.cms_article_versions(id) ON DELETE SET NULL;


--
-- Name: cms_article_slug_registry fk_cms_article_slug_registry_scheduled_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_slug_registry
    ADD CONSTRAINT fk_cms_article_slug_registry_scheduled_version FOREIGN KEY (scheduled_version_id) REFERENCES public.cms_article_versions(id) ON DELETE SET NULL;


--
-- Name: cms_article_tag_map fk_cms_article_tag_map_article; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_tag_map
    ADD CONSTRAINT fk_cms_article_tag_map_article FOREIGN KEY (article_id) REFERENCES public.cms_articles(id) ON DELETE CASCADE;


--
-- Name: cms_article_tag_map fk_cms_article_tag_map_tag; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_tag_map
    ADD CONSTRAINT fk_cms_article_tag_map_tag FOREIGN KEY (tag_id) REFERENCES public.cms_article_tags(id) ON DELETE RESTRICT;


--
-- Name: cms_article_version_categories fk_cms_article_version_categories_category; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_categories
    ADD CONSTRAINT fk_cms_article_version_categories_category FOREIGN KEY (category_id) REFERENCES public.cms_article_categories(id) ON DELETE SET NULL;


--
-- Name: cms_article_version_categories fk_cms_article_version_categories_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_categories
    ADD CONSTRAINT fk_cms_article_version_categories_version FOREIGN KEY (article_version_id) REFERENCES public.cms_article_versions(id) ON DELETE CASCADE;


--
-- Name: cms_article_version_media_refs fk_cms_article_version_media_refs_media; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_media_refs
    ADD CONSTRAINT fk_cms_article_version_media_refs_media FOREIGN KEY (media_storage_key) REFERENCES public.cms_media(storage_key) ON DELETE RESTRICT;


--
-- Name: cms_article_version_media_refs fk_cms_article_version_media_refs_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_media_refs
    ADD CONSTRAINT fk_cms_article_version_media_refs_version FOREIGN KEY (article_version_id) REFERENCES public.cms_article_versions(id) ON DELETE CASCADE;


--
-- Name: cms_article_version_tags fk_cms_article_version_tags_tag; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_tags
    ADD CONSTRAINT fk_cms_article_version_tags_tag FOREIGN KEY (tag_id) REFERENCES public.cms_article_tags(id) ON DELETE SET NULL;


--
-- Name: cms_article_version_tags fk_cms_article_version_tags_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_version_tags
    ADD CONSTRAINT fk_cms_article_version_tags_version FOREIGN KEY (article_version_id) REFERENCES public.cms_article_versions(id) ON DELETE CASCADE;


--
-- Name: cms_article_versions fk_cms_article_versions_article; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_versions
    ADD CONSTRAINT fk_cms_article_versions_article FOREIGN KEY (article_id) REFERENCES public.cms_articles(id) ON DELETE CASCADE;


--
-- Name: cms_article_versions fk_cms_article_versions_cover_media; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_article_versions
    ADD CONSTRAINT fk_cms_article_versions_cover_media FOREIGN KEY (cover_media_key) REFERENCES public.cms_media(storage_key) ON DELETE RESTRICT;


--
-- Name: cms_articles fk_cms_articles_draft_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_articles
    ADD CONSTRAINT fk_cms_articles_draft_version FOREIGN KEY (current_draft_version_id) REFERENCES public.cms_article_versions(id) ON DELETE SET NULL;


--
-- Name: cms_articles fk_cms_articles_published_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_articles
    ADD CONSTRAINT fk_cms_articles_published_version FOREIGN KEY (current_published_version_id) REFERENCES public.cms_article_versions(id) ON DELETE SET NULL;


--
-- Name: cms_articles fk_cms_articles_scheduled_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_articles
    ADD CONSTRAINT fk_cms_articles_scheduled_version FOREIGN KEY (scheduled_version_id) REFERENCES public.cms_article_versions(id) ON DELETE SET NULL;


--
-- Name: cms_nav_items fk_cms_nav_items_parent; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_nav_items
    ADD CONSTRAINT fk_cms_nav_items_parent FOREIGN KEY (parent_id) REFERENCES public.cms_nav_items(id) ON DELETE SET NULL;


--
-- Name: cms_page_media_refs fk_cms_page_media_refs_media; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_media_refs
    ADD CONSTRAINT fk_cms_page_media_refs_media FOREIGN KEY (media_storage_key) REFERENCES public.cms_media(storage_key) ON DELETE CASCADE;


--
-- Name: cms_page_media_refs fk_cms_page_media_refs_page; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_media_refs
    ADD CONSTRAINT fk_cms_page_media_refs_page FOREIGN KEY (page_slug) REFERENCES public.cms_pages(slug) ON DELETE CASCADE;


--
-- Name: cms_page_versions fk_cms_page_versions_page; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_page_versions
    ADD CONSTRAINT fk_cms_page_versions_page FOREIGN KEY (page_slug) REFERENCES public.cms_pages(slug) ON DELETE CASCADE;


--
-- Name: cms_pages fk_cms_pages_draft_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_pages
    ADD CONSTRAINT fk_cms_pages_draft_version FOREIGN KEY (current_draft_version_id) REFERENCES public.cms_page_versions(id) ON DELETE SET NULL;


--
-- Name: cms_pages fk_cms_pages_published_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cms_pages
    ADD CONSTRAINT fk_cms_pages_published_version FOREIGN KEY (current_published_version_id) REFERENCES public.cms_page_versions(id) ON DELETE SET NULL;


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
-- Name: plan_resource_assignments plan_resource_assignments_plan_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resource_assignments
    ADD CONSTRAINT plan_resource_assignments_plan_id_fkey FOREIGN KEY (plan_id) REFERENCES public.plans(id) ON DELETE CASCADE;


--
-- Name: plan_resource_assignments plan_resource_assignments_resource_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.plan_resource_assignments
    ADD CONSTRAINT plan_resource_assignments_resource_id_fkey FOREIGN KEY (resource_id) REFERENCES public.plan_resources(id) ON DELETE CASCADE;


--
-- Name: platform_admin_notifications platform_admin_notifications_target_admin_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.platform_admin_notifications
    ADD CONSTRAINT platform_admin_notifications_target_admin_id_fkey FOREIGN KEY (target_admin_id) REFERENCES public.platform_admins(id) ON DELETE CASCADE;


--
-- Name: school_discovery_sessions school_discovery_sessions_challenge_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.school_discovery_sessions
    ADD CONSTRAINT school_discovery_sessions_challenge_id_fkey FOREIGN KEY (challenge_id) REFERENCES public.school_discovery_challenges(id) ON DELETE CASCADE;


--
-- Name: subscription_entitlement_overrides subscription_entitlement_overrides_actor_admin_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_entitlement_overrides
    ADD CONSTRAINT subscription_entitlement_overrides_actor_admin_id_fkey FOREIGN KEY (actor_admin_id) REFERENCES public.platform_admins(id) ON DELETE SET NULL;


--
-- Name: subscription_instalments subscription_instalments_payment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_instalments
    ADD CONSTRAINT subscription_instalments_payment_id_fkey FOREIGN KEY (payment_id) REFERENCES public.payments(id) ON DELETE SET NULL;


--
-- Name: subscription_instalments subscription_instalments_subscription_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subscription_instalments
    ADD CONSTRAINT subscription_instalments_subscription_id_fkey FOREIGN KEY (subscription_id) REFERENCES public.subscriptions(id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--

\unrestrict XM7N3GFC7CFemomDbP0JuDlK6FafQzDYqYFVgMChRQ2PKr0IbxEJzK8IUIjYXD6

