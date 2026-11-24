--
-- PostgreSQL database dump
--

\restrict bjmWz33KMwnEnuKNmeGVmkyyoX96MciwN46Xd7LI71fOrUfDBgMgdl8aYg4gDfN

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
-- Name: uuid-ossp; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS "uuid-ossp" WITH SCHEMA public;


--
-- Name: EXTENSION "uuid-ossp"; Type: COMMENT; Schema: -; Owner: 
--

COMMENT ON EXTENSION "uuid-ossp" IS 'generate universally unique identifiers (UUIDs)';


--
-- Name: attendance_status_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.attendance_status_enum AS ENUM (
    'PRESENT',
    'ABSENT',
    'LATE',
    'EXCUSED'
);


ALTER TYPE public.attendance_status_enum OWNER TO postgres;

--
-- Name: enrollment_status_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.enrollment_status_enum AS ENUM (
    'ACTIVE',
    'GRADUATED',
    'WITHDRAWN',
    'SUSPENDED',
    'EXPELLED'
);


ALTER TYPE public.enrollment_status_enum OWNER TO postgres;

--
-- Name: gender_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.gender_enum AS ENUM (
    'MALE',
    'FEMALE',
    'OTHER'
);


ALTER TYPE public.gender_enum OWNER TO postgres;

--
-- Name: organization_lifecycle_status; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.organization_lifecycle_status AS ENUM (
    'ACTIVE',
    'PENDING_DELETION'
);


ALTER TYPE public.organization_lifecycle_status OWNER TO postgres;

--
-- Name: parent_relationship_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.parent_relationship_enum AS ENUM (
    'FATHER',
    'MOTHER',
    'GUARDIAN'
);


ALTER TYPE public.parent_relationship_enum OWNER TO postgres;

--
-- Name: payment_method_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.payment_method_enum AS ENUM (
    'CARD',
    'BANK_TRANSFER',
    'CASH',
    'USSD',
    'ONLINE'
);


ALTER TYPE public.payment_method_enum OWNER TO postgres;

--
-- Name: result_status_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.result_status_enum AS ENUM (
    'DRAFT',
    'FINALIZED'
);


ALTER TYPE public.result_status_enum OWNER TO postgres;

--
-- Name: subscription_tier_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.subscription_tier_enum AS ENUM (
    'BASIC',
    'PRO',
    'ENTERPRISE'
);


ALTER TYPE public.subscription_tier_enum OWNER TO postgres;

--
-- Name: term_status_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.term_status_enum AS ENUM (
    'ACTIVE',
    'SOFT_LOCKED',
    'ARCHIVED'
);


ALTER TYPE public.term_status_enum OWNER TO postgres;

--
-- Name: transaction_status_enum; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.transaction_status_enum AS ENUM (
    'PENDING',
    'SUCCESSFUL',
    'FAILED',
    'MANUALLY_VERIFIED'
);


ALTER TYPE public.transaction_status_enum OWNER TO postgres;

--
-- Name: legal_acceptances_append_only(); Type: FUNCTION; Schema: public; Owner: postgres
--

CREATE FUNCTION public.legal_acceptances_append_only() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' AND pg_trigger_depth() > 1 THEN
        RETURN OLD;                                   -- cascade of deleting a school or user
    END IF;
    RAISE EXCEPTION 'legal_acceptances is append-only (% rejected)', TG_OP;
END;
$$;


ALTER FUNCTION public.legal_acceptances_append_only() OWNER TO postgres;

--
-- Name: legal_versions_immutable(); Type: FUNCTION; Schema: public; Owner: postgres
--

CREATE FUNCTION public.legal_versions_immutable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' AND pg_trigger_depth() <= 1 THEN
            RAISE EXCEPTION 'A % legal document version cannot be deleted', OLD.status;
        END IF;
        RETURN OLD;
    END IF;
    IF OLD.status <> 'DRAFT' THEN
        IF NEW.content IS DISTINCT FROM OLD.content
           OR NEW.rendered_content IS DISTINCT FROM OLD.rendered_content
           OR NEW.content_hash IS DISTINCT FROM OLD.content_hash
           OR NEW.version_label IS DISTINCT FROM OLD.version_label
           OR NEW.effective_date IS DISTINCT FROM OLD.effective_date
           OR NEW.published_at IS DISTINCT FROM OLD.published_at
           OR NEW.document_id IS DISTINCT FROM OLD.document_id THEN
            RAISE EXCEPTION 'A published legal document version is immutable; publish a new version instead';
        END IF;
        IF OLD.status = 'RETIRED' AND NEW.status <> 'RETIRED' THEN
            RAISE EXCEPTION 'A retired legal document version cannot be published again';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


ALTER FUNCTION public.legal_versions_immutable() OWNER TO postgres;

--
-- Name: support_ticket_history_append_only(); Type: FUNCTION; Schema: public; Owner: postgres
--

CREATE FUNCTION public.support_ticket_history_append_only() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' AND pg_trigger_depth() > 1 THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'support_ticket_history is append-only (% rejected)', TG_OP;
END;
$$;


ALTER FUNCTION public.support_ticket_history_append_only() OWNER TO postgres;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: academic_sessions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.academic_sessions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    is_current boolean DEFAULT false NOT NULL,
    is_archived boolean DEFAULT false NOT NULL
);


ALTER TABLE public.academic_sessions OWNER TO postgres;

--
-- Name: announcement_broadcast_attachments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.announcement_broadcast_attachments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    broadcast_id uuid NOT NULL,
    file_name character varying(255) NOT NULL,
    content_type character varying(150) NOT NULL,
    size_bytes bigint NOT NULL,
    content bytea NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.announcement_broadcast_attachments OWNER TO postgres;

--
-- Name: announcement_broadcast_deliveries; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.announcement_broadcast_deliveries (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    broadcast_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    recipient character varying(320) NOT NULL,
    status character varying(16) DEFAULT 'PENDING'::character varying NOT NULL,
    attempt_count integer DEFAULT 0 NOT NULL,
    last_error text,
    provider character varying(40),
    sent_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_announcement_deliveries_channel CHECK (((channel)::text = ANY ((ARRAY['EMAIL'::character varying, 'SMS'::character varying, 'WHATSAPP'::character varying, 'IN_APP'::character varying])::text[]))),
    CONSTRAINT chk_announcement_deliveries_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SENT'::character varying, 'FAILED'::character varying])::text[])))
);


ALTER TABLE public.announcement_broadcast_deliveries OWNER TO postgres;

--
-- Name: announcement_broadcasts; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.announcement_broadcasts (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    created_by uuid NOT NULL,
    title character varying(255),
    message text NOT NULL,
    channel character varying(20) NOT NULL,
    email_template_name character varying(100),
    recipient_tokens jsonb DEFAULT '[]'::jsonb NOT NULL,
    template_variables jsonb DEFAULT '{}'::jsonb NOT NULL,
    attachments jsonb DEFAULT '[]'::jsonb NOT NULL,
    dispatch_status character varying(24) DEFAULT 'DRAFT'::character varying NOT NULL,
    dispatch_error text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    dispatched_at timestamp with time zone,
    claimed_at timestamp with time zone,
    claim_token uuid,
    attempt_count integer DEFAULT 0 NOT NULL,
    last_error text,
    delivery_started_at timestamp with time zone,
    next_attempt_at timestamp with time zone,
    custom_variables jsonb DEFAULT '{}'::jsonb NOT NULL,
    scheduled_for timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_announcement_broadcasts_channel CHECK (((channel)::text = ANY ((ARRAY['EMAIL'::character varying, 'SMS'::character varying, 'WHATSAPP'::character varying, 'IN_APP'::character varying, 'ALL'::character varying])::text[]))),
    CONSTRAINT chk_announcement_broadcasts_status CHECK (((dispatch_status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SCHEDULED'::character varying, 'PENDING'::character varying, 'PROCESSING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying, 'PARTIALLY_FAILED'::character varying])::text[])))
);


ALTER TABLE public.announcement_broadcasts OWNER TO postgres;

--
-- Name: announcements; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.announcements (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    created_by uuid NOT NULL,
    title character varying(255) NOT NULL,
    body text NOT NULL,
    audience_role character varying(50),
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    published_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.announcements OWNER TO postgres;

--
-- Name: assessment_candidates; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_candidates (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    session_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    source character varying(20) DEFAULT 'CLASS_DERIVED'::character varying NOT NULL,
    included boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assessment_candidates_source CHECK (((source)::text = ANY ((ARRAY['CLASS_DERIVED'::character varying, 'INDIVIDUAL'::character varying])::text[])))
);


ALTER TABLE public.assessment_candidates OWNER TO postgres;

--
-- Name: assessment_changes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_changes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assessment_id uuid NOT NULL,
    version_id uuid,
    actor_id uuid,
    change_type character varying(40) NOT NULL,
    details text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.assessment_changes OWNER TO postgres;

--
-- Name: assessment_class_sections; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_class_sections (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assessment_id uuid NOT NULL,
    class_section_id uuid NOT NULL
);


ALTER TABLE public.assessment_class_sections OWNER TO postgres;

--
-- Name: assessment_configs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_configs (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    branch_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    term_id uuid NOT NULL,
    subject_id uuid,
    class_id uuid,
    name character varying(100) NOT NULL,
    weight_percentage numeric(5,2) NOT NULL,
    max_score numeric(5,2) NOT NULL,
    sequence integer NOT NULL,
    is_locked boolean DEFAULT false NOT NULL,
    organization_id uuid NOT NULL
);


ALTER TABLE public.assessment_configs OWNER TO postgres;

--
-- Name: assessment_invigilators; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_invigilators (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    session_id uuid NOT NULL,
    user_id uuid NOT NULL,
    invigilator_role character varying(20) DEFAULT 'INVIGILATOR'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assessment_invigilators_role CHECK (((invigilator_role)::text = ANY ((ARRAY['CHIEF'::character varying, 'INVIGILATOR'::character varying])::text[])))
);


ALTER TABLE public.assessment_invigilators OWNER TO postgres;

--
-- Name: assessment_session_classes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_session_classes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    session_id uuid NOT NULL,
    class_section_id uuid NOT NULL
);


ALTER TABLE public.assessment_session_classes OWNER TO postgres;

--
-- Name: assessment_sessions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_sessions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    version_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    assessment_date date NOT NULL,
    start_time time without time zone NOT NULL,
    end_time time without time zone NOT NULL,
    venue_id uuid,
    status character varying(20) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    notes text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assessment_sessions_status CHECK (((status)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT chk_assessment_sessions_time CHECK ((end_time > start_time))
);


ALTER TABLE public.assessment_sessions OWNER TO postgres;

--
-- Name: assessment_versions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessment_versions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assessment_id uuid NOT NULL,
    version_number integer NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    validated_at timestamp with time zone,
    published_at timestamp with time zone,
    published_by uuid,
    superseded_at timestamp with time zone,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    row_version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_assessment_versions_number CHECK ((version_number > 0)),
    CONSTRAINT chk_assessment_versions_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'VALIDATED'::character varying, 'PUBLISHED'::character varying, 'SUPERSEDED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


ALTER TABLE public.assessment_versions OWNER TO postgres;

--
-- Name: assessments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assessments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    term_id uuid NOT NULL,
    name character varying(180) NOT NULL,
    assessment_type character varying(40) NOT NULL,
    description text,
    start_date date NOT NULL,
    end_date date NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assessments_dates CHECK ((end_date >= start_date)),
    CONSTRAINT chk_assessments_type CHECK (((assessment_type)::text = ANY ((ARRAY['QUIZ'::character varying, 'CONTINUOUS_ASSESSMENT'::character varying, 'TEST'::character varying, 'MID_TERM_EXAMINATION'::character varying, 'FINAL_EXAMINATION'::character varying, 'OTHER'::character varying])::text[])))
);


ALTER TABLE public.assessments OWNER TO postgres;

--
-- Name: assets; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assets (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    category character varying(20) NOT NULL,
    display_name character varying(200) NOT NULL,
    original_filename character varying(255) NOT NULL,
    storage_key character varying(255) NOT NULL,
    content_type character varying(100) NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 character varying(64) NOT NULL,
    uploaded_by uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assets_category CHECK (((category)::text = ANY ((ARRAY['LOGO'::character varying, 'DOCUMENT'::character varying, 'IMPORT_FILE'::character varying, 'IMAGE'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_assets_name_not_blank CHECK ((length(btrim((display_name)::text)) > 0)),
    CONSTRAINT chk_assets_size CHECK ((size_bytes > 0))
);


ALTER TABLE public.assets OWNER TO postgres;

--
-- Name: assignment_resource_scopes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.assignment_resource_scopes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    resource_type character varying(50) NOT NULL,
    resource_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.assignment_resource_scopes OWNER TO postgres;

--
-- Name: attendance_records; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.attendance_records (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    subject_id uuid,
    date date NOT NULL,
    status public.attendance_status_enum NOT NULL,
    recorded_by uuid NOT NULL,
    revision bigint DEFAULT 0 NOT NULL
);


ALTER TABLE public.attendance_records OWNER TO postgres;

--
-- Name: attendance_sync_operations; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.attendance_sync_operations (
    operation_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    attendance_date date NOT NULL,
    subject_id uuid,
    submitted_status public.attendance_status_enum NOT NULL,
    payload_fingerprint character(64) NOT NULL,
    attendance_record_id uuid NOT NULL,
    resulting_revision bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.attendance_sync_operations OWNER TO postgres;

--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.audit_logs (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    actor_id uuid,
    action character varying(80) NOT NULL,
    entity_type character varying(80) NOT NULL,
    entity_id uuid,
    details text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.audit_logs OWNER TO postgres;

--
-- Name: branches; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.branches (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    is_default boolean DEFAULT false NOT NULL,
    address text,
    timezone character varying(100) DEFAULT 'UTC'::character varying,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    code character varying(20),
    CONSTRAINT chk_branches_code_format CHECK (((code IS NULL) OR ((code)::text ~ '^[A-Z0-9-]+$'::text)))
);


ALTER TABLE public.branches OWNER TO postgres;

--
-- Name: calendar_events; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.calendar_events (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    name character varying(100) NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    is_school_closed boolean DEFAULT true,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.calendar_events OWNER TO postgres;

--
-- Name: class_section_subjects; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.class_section_subjects (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    class_section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    teacher_id uuid
);


ALTER TABLE public.class_section_subjects OWNER TO postgres;

--
-- Name: class_sections; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.class_sections (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    class_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    class_teacher_id uuid,
    capacity integer,
    is_active boolean DEFAULT true NOT NULL,
    organization_id uuid NOT NULL
);


ALTER TABLE public.class_sections OWNER TO postgres;

--
-- Name: classes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.classes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    sequence integer NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    section_category character varying(50) NOT NULL
);


ALTER TABLE public.classes OWNER TO postgres;

--
-- Name: custom_form_fields; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.custom_form_fields (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    form_id uuid NOT NULL,
    field_key character varying(64) NOT NULL,
    label character varying(200) NOT NULL,
    help_text character varying(500),
    field_type character varying(20) NOT NULL,
    is_required boolean DEFAULT false NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    is_sensitive boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    min_length integer,
    max_length integer,
    min_value numeric(24,6),
    max_value numeric(24,6),
    pattern character varying(200),
    options jsonb,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_custom_form_fields_key CHECK (((field_key)::text ~ '^[a-z][a-z0-9_]{0,63}$'::text)),
    CONSTRAINT chk_custom_form_fields_label CHECK ((length(btrim((label)::text)) > 0)),
    CONSTRAINT chk_custom_form_fields_lengths CHECK ((((min_length IS NULL) OR (min_length >= 0)) AND ((max_length IS NULL) OR (max_length >= 1)) AND ((min_length IS NULL) OR (max_length IS NULL) OR (min_length <= max_length)))),
    CONSTRAINT chk_custom_form_fields_options CHECK (((options IS NULL) OR (jsonb_typeof(options) = 'array'::text))),
    CONSTRAINT chk_custom_form_fields_type CHECK (((field_type)::text = ANY ((ARRAY['TEXT'::character varying, 'TEXTAREA'::character varying, 'NUMBER'::character varying, 'DATE'::character varying, 'BOOLEAN'::character varying, 'SELECT'::character varying, 'MULTI_SELECT'::character varying, 'EMAIL'::character varying, 'PHONE'::character varying, 'URL'::character varying])::text[]))),
    CONSTRAINT chk_custom_form_fields_values CHECK (((min_value IS NULL) OR (max_value IS NULL) OR (min_value <= max_value)))
);


ALTER TABLE public.custom_form_fields OWNER TO postgres;

--
-- Name: custom_form_submissions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.custom_form_submissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    form_id uuid NOT NULL,
    form_schema_version integer NOT NULL,
    branch_id uuid,
    submitted_by uuid,
    answers jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_custom_form_submissions_answers CHECK (((jsonb_typeof(answers) = 'object'::text) AND (octet_length((answers)::text) <= 16384)))
);


ALTER TABLE public.custom_form_submissions OWNER TO postgres;

--
-- Name: custom_forms; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.custom_forms (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    purpose character varying(30) NOT NULL,
    slug character varying(100) NOT NULL,
    title character varying(200) NOT NULL,
    description character varying(1000),
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    schema_version integer DEFAULT 1 NOT NULL,
    allow_multiple_submissions boolean DEFAULT true NOT NULL,
    opens_at timestamp with time zone,
    closes_at timestamp with time zone,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_custom_forms_purpose CHECK (((purpose)::text = ANY ((ARRAY['USER_REGISTRATION'::character varying, 'STUDENT_ONBOARDING'::character varying, 'STANDALONE'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'CLOSED'::character varying, 'ARCHIVED'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_title CHECK ((length(btrim((title)::text)) > 0)),
    CONSTRAINT chk_custom_forms_window CHECK (((opens_at IS NULL) OR (closes_at IS NULL) OR (closes_at > opens_at)))
);


ALTER TABLE public.custom_forms OWNER TO postgres;

--
-- Name: data_subject_request_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.data_subject_request_seq
    START WITH 1000
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.data_subject_request_seq OWNER TO postgres;

--
-- Name: data_subject_requests; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.data_subject_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    reference character varying(20) NOT NULL,
    organization_id uuid,
    user_id uuid,
    requester_name character varying(120) NOT NULL,
    requester_email character varying(254) NOT NULL,
    requester_phone character varying(40),
    relationship character varying(12) NOT NULL,
    school_name character varying(200),
    request_type character varying(15) NOT NULL,
    details text,
    status character varying(20) DEFAULT 'RECEIVED'::character varying NOT NULL,
    identity_verified boolean DEFAULT false NOT NULL,
    assigned_to uuid,
    resolution_note text,
    due_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    completed_at timestamp with time zone,
    CONSTRAINT chk_dsr_closed CHECK ((((status)::text <> ALL ((ARRAY['COMPLETED'::character varying, 'REJECTED'::character varying])::text[])) OR ((completed_at IS NOT NULL) AND (resolution_note IS NOT NULL)))),
    CONSTRAINT chk_dsr_relationship CHECK (((relationship)::text = ANY ((ARRAY['PARENT'::character varying, 'STUDENT'::character varying, 'STAFF'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_dsr_status CHECK (((status)::text = ANY ((ARRAY['RECEIVED'::character varying, 'IN_REVIEW'::character varying, 'FORWARDED_TO_SCHOOL'::character varying, 'COMPLETED'::character varying, 'REJECTED'::character varying])::text[]))),
    CONSTRAINT chk_dsr_type CHECK (((request_type)::text = ANY ((ARRAY['ACCESS'::character varying, 'CORRECTION'::character varying, 'DELETION'::character varying, 'RESTRICTION'::character varying, 'PORTABILITY'::character varying, 'OBJECTION'::character varying, 'OTHER'::character varying])::text[])))
);


ALTER TABLE public.data_subject_requests OWNER TO postgres;

--
-- Name: email_verification_tokens; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.email_verification_tokens (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.email_verification_tokens OWNER TO postgres;

--
-- Name: fee_structures; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.fee_structures (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    branch_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    term_id uuid,
    class_id uuid,
    name character varying(150) NOT NULL,
    amount numeric(10,2) NOT NULL,
    is_mandatory boolean DEFAULT true NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    organization_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.fee_structures OWNER TO postgres;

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
-- Name: grade_scales; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.grade_scales (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    min_score numeric(5,2) NOT NULL,
    max_score numeric(5,2) NOT NULL,
    grade_label character varying(10) NOT NULL,
    remark character varying(100)
);


ALTER TABLE public.grade_scales OWNER TO postgres;

--
-- Name: internal_notifications; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.internal_notifications (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    title character varying(255) NOT NULL,
    message text NOT NULL,
    is_read boolean DEFAULT false NOT NULL,
    target_role character varying(50),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    target_user_id uuid,
    target_permission character varying(100)
);


ALTER TABLE public.internal_notifications OWNER TO postgres;

--
-- Name: COLUMN internal_notifications.target_permission; Type: COMMENT; Schema: public; Owner: postgres
--

COMMENT ON COLUMN public.internal_notifications.target_permission IS 'Permission code required to receive this notification.';


--
-- Name: legal_acceptances; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.legal_acceptances (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    version_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    scope character varying(15) NOT NULL,
    content_hash character varying(64) NOT NULL,
    ip_address character varying(64),
    user_agent character varying(300),
    accepted_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_legal_acceptances_scope CHECK (((scope)::text = ANY ((ARRAY['USER'::character varying, 'ORGANIZATION'::character varying])::text[])))
);


ALTER TABLE public.legal_acceptances OWNER TO postgres;

--
-- Name: legal_document_versions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.legal_document_versions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    document_id uuid NOT NULL,
    version_label character varying(30) NOT NULL,
    status character varying(12) DEFAULT 'DRAFT'::character varying NOT NULL,
    content text NOT NULL,
    rendered_content text,
    content_hash character varying(64),
    change_summary character varying(1000),
    effective_date date,
    published_at timestamp with time zone,
    published_by uuid,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_legal_versions_content_not_blank CHECK ((length(btrim(content)) > 0)),
    CONSTRAINT chk_legal_versions_published CHECK ((((status)::text = 'DRAFT'::text) OR ((rendered_content IS NOT NULL) AND (content_hash IS NOT NULL) AND (published_at IS NOT NULL) AND (effective_date IS NOT NULL)))),
    CONSTRAINT chk_legal_versions_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'RETIRED'::character varying])::text[])))
);


ALTER TABLE public.legal_document_versions OWNER TO postgres;

--
-- Name: legal_documents; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.legal_documents (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    doc_key character varying(60) NOT NULL,
    title character varying(200) NOT NULL,
    description text,
    category character varying(30) NOT NULL,
    acceptance_scope character varying(15) DEFAULT 'NONE'::character varying NOT NULL,
    requires_acceptance boolean DEFAULT false NOT NULL,
    is_public boolean DEFAULT true NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_legal_documents_accept CHECK (((requires_acceptance = false) OR ((acceptance_scope)::text <> 'NONE'::text))),
    CONSTRAINT chk_legal_documents_key CHECK (((doc_key)::text ~ '^[A-Z][A-Z0-9_]{2,59}$'::text)),
    CONSTRAINT chk_legal_documents_scope CHECK (((acceptance_scope)::text = ANY ((ARRAY['USER'::character varying, 'ORGANIZATION'::character varying, 'NONE'::character varying])::text[])))
);


ALTER TABLE public.legal_documents OWNER TO postgres;

--
-- Name: legal_settings; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.legal_settings (
    setting_key character varying(60) NOT NULL,
    setting_value text,
    description character varying(400),
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_legal_settings_key CHECK (((setting_key)::text ~ '^[a-z][a-z0-9_]{1,59}$'::text))
);


ALTER TABLE public.legal_settings OWNER TO postgres;

--
-- Name: library_books; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.library_books (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    title character varying(255) NOT NULL,
    author character varying(100),
    isbn character varying(30),
    category character varying(100),
    published_year integer,
    total_copies integer NOT NULL,
    available_copies integer NOT NULL,
    archived boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT library_books_check CHECK (((available_copies >= 0) AND (available_copies <= total_copies))),
    CONSTRAINT library_books_total_copies_check CHECK ((total_copies > 0))
);


ALTER TABLE public.library_books OWNER TO postgres;

--
-- Name: library_loans; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.library_loans (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    book_id uuid NOT NULL,
    borrower_user_id uuid,
    issued_by uuid NOT NULL,
    returned_by uuid,
    issued_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    due_date date,
    returned_at timestamp with time zone,
    status character varying(20) DEFAULT 'ISSUED'::character varying NOT NULL,
    borrower_type character varying(20) DEFAULT 'USER'::character varying NOT NULL,
    borrower_student_id uuid,
    CONSTRAINT chk_library_loans_borrower CHECK (((((borrower_type)::text = 'USER'::text) AND (borrower_user_id IS NOT NULL) AND (borrower_student_id IS NULL)) OR (((borrower_type)::text = 'STUDENT'::text) AND (borrower_student_id IS NOT NULL) AND (borrower_user_id IS NULL)))),
    CONSTRAINT library_loans_status_check CHECK (((status)::text = ANY ((ARRAY['ISSUED'::character varying, 'RETURNED'::character varying])::text[])))
);


ALTER TABLE public.library_loans OWNER TO postgres;

--
-- Name: manual_payment_audits; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.manual_payment_audits (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    transaction_id uuid NOT NULL,
    accountant_user_id uuid NOT NULL,
    note text NOT NULL,
    logged_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.manual_payment_audits OWNER TO postgres;

--
-- Name: messages; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.messages (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    sender_id uuid NOT NULL,
    recipient_id uuid,
    audience_role character varying(50),
    subject character varying(255) NOT NULL,
    body text NOT NULL,
    sent_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    is_read boolean DEFAULT false NOT NULL
);


ALTER TABLE public.messages OWNER TO postgres;

--
-- Name: organization_branding; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.organization_branding (
    organization_id uuid NOT NULL,
    logo_asset_id uuid,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.organization_branding OWNER TO postgres;

--
-- Name: organization_notification_settings; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.organization_notification_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    setting_group character varying(50) NOT NULL,
    setting_key character varying(255) NOT NULL,
    setting_value text NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.organization_notification_settings OWNER TO postgres;

--
-- Name: organizations; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.organizations (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    name character varying(255) NOT NULL,
    slug character varying(100) NOT NULL,
    has_branches boolean DEFAULT false NOT NULL,
    default_branch_id uuid,
    branding_config jsonb,
    subscription_tier public.subscription_tier_enum DEFAULT 'BASIC'::public.subscription_tier_enum NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    email character varying(255),
    address character varying(500),
    phone character varying(50),
    lifecycle_status public.organization_lifecycle_status DEFAULT 'ACTIVE'::public.organization_lifecycle_status NOT NULL,
    deletion_requested_at timestamp with time zone,
    deletion_scheduled_for timestamp with time zone,
    deletion_requested_by uuid,
    deletion_reason character varying(500)
);


ALTER TABLE public.organizations OWNER TO postgres;

--
-- Name: parent_student_maps; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.parent_student_maps (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    parent_user_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    relationship public.parent_relationship_enum NOT NULL,
    is_primary_contact boolean DEFAULT false NOT NULL
);


ALTER TABLE public.parent_student_maps OWNER TO postgres;

--
-- Name: password_reset_tokens; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.password_reset_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    token character varying(500) NOT NULL,
    user_id uuid NOT NULL,
    expiry_date timestamp with time zone NOT NULL
);


ALTER TABLE public.password_reset_tokens OWNER TO postgres;

--
-- Name: payment_adjustments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.payment_adjustments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    transaction_id uuid NOT NULL,
    created_by uuid NOT NULL,
    type character varying(20) NOT NULL,
    amount numeric(12,2) NOT NULL,
    reason text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT payment_adjustments_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payment_adjustments_type_check CHECK (((type)::text = ANY ((ARRAY['REVERSAL'::character varying, 'REFUND'::character varying])::text[])))
);


ALTER TABLE public.payment_adjustments OWNER TO postgres;

--
-- Name: permissions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.permissions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    code character varying(100) NOT NULL,
    name character varying(150) NOT NULL,
    description character varying(500),
    module character varying(50) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.permissions OWNER TO postgres;

--
-- Name: refresh_tokens; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.refresh_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    token_hash character varying(512) NOT NULL,
    device_info character varying(255),
    issued_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone
);


ALTER TABLE public.refresh_tokens OWNER TO postgres;

--
-- Name: report_jobs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.report_jobs (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    requested_by uuid NOT NULL,
    report_type character varying(80) NOT NULL,
    parameters text,
    status character varying(20) DEFAULT 'QUEUED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    completed_at timestamp with time zone
);


ALTER TABLE public.report_jobs OWNER TO postgres;

--
-- Name: result_override_logs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.result_override_logs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    term_result_id uuid NOT NULL,
    overridden_by uuid NOT NULL,
    previous_total numeric(6,2) NOT NULL,
    new_total numeric(6,2) NOT NULL,
    reason text NOT NULL,
    logged_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.result_override_logs OWNER TO postgres;

--
-- Name: role_permissions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.role_permissions (
    role_id uuid NOT NULL,
    permission_id uuid NOT NULL
);


ALTER TABLE public.role_permissions OWNER TO postgres;

--
-- Name: roles; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.roles (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(500),
    is_system_role boolean DEFAULT false NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.roles OWNER TO postgres;

--
-- Name: schedule_public_settings; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.schedule_public_settings (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    public_timetable_enabled boolean DEFAULT false NOT NULL,
    public_show_teacher_names boolean DEFAULT false NOT NULL,
    public_show_room_names boolean DEFAULT false NOT NULL,
    public_timetable_search_engine_indexing boolean DEFAULT false CONSTRAINT schedule_public_settings_public_timetable_search_engin_not_null NOT NULL,
    public_assessments_enabled boolean DEFAULT false NOT NULL,
    public_assessments_show_invigilator_names boolean DEFAULT false CONSTRAINT schedule_public_settings_public_assessments_show_invig_not_null NOT NULL,
    public_assessments_show_venues boolean DEFAULT false CONSTRAINT schedule_public_settings_public_assessments_show_venue_not_null NOT NULL,
    public_assessments_search_engine_indexing boolean DEFAULT false CONSTRAINT schedule_public_settings_public_assessments_search_eng_not_null NOT NULL,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.schedule_public_settings OWNER TO postgres;

--
-- Name: score_override_logs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.score_override_logs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    student_score_id uuid NOT NULL,
    overridden_by uuid NOT NULL,
    previous_score numeric(5,2) NOT NULL,
    new_score numeric(5,2) NOT NULL,
    reason text NOT NULL,
    logged_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.score_override_logs OWNER TO postgres;

--
-- Name: student_bills; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.student_bills (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    total_amount numeric(10,2) NOT NULL,
    amount_paid numeric(10,2) DEFAULT 0.00 NOT NULL,
    balance_due numeric(10,2) NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.student_bills OWNER TO postgres;

--
-- Name: student_enrollment_histories; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.student_enrollment_histories (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    transferred_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.student_enrollment_histories OWNER TO postgres;

--
-- Name: student_profiles; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.student_profiles (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    branch_id uuid NOT NULL,
    admission_number character varying(100) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    date_of_birth date NOT NULL,
    gender public.gender_enum NOT NULL,
    current_class_section_id uuid,
    enrollment_status public.enrollment_status_enum DEFAULT 'ACTIVE'::public.enrollment_status_enum NOT NULL,
    admission_date date NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    other_names character varying(255),
    organization_id uuid NOT NULL,
    custom_fields jsonb DEFAULT '{}'::jsonb NOT NULL,
    CONSTRAINT chk_student_profiles_custom_fields CHECK (((jsonb_typeof(custom_fields) = 'object'::text) AND (octet_length((custom_fields)::text) <= 16384)))
);


ALTER TABLE public.student_profiles OWNER TO postgres;

--
-- Name: student_scores; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.student_scores (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    assessment_config_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    score_earned numeric(5,2) NOT NULL,
    recorded_by uuid NOT NULL,
    recorded_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    submitted boolean DEFAULT false NOT NULL
);


ALTER TABLE public.student_scores OWNER TO postgres;

--
-- Name: subjects; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.subjects (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    code character varying(50) NOT NULL,
    is_active boolean DEFAULT true NOT NULL
);


ALTER TABLE public.subjects OWNER TO postgres;

--
-- Name: support_ticket_attachments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.support_ticket_attachments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    ticket_id uuid NOT NULL,
    message_id uuid,
    uploaded_by_type character varying(20) NOT NULL,
    uploaded_by uuid NOT NULL,
    original_filename character varying(255) NOT NULL,
    storage_key character varying(255) NOT NULL,
    content_type character varying(100) NOT NULL,
    file_size bigint NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_support_attachments_size CHECK ((file_size > 0)),
    CONSTRAINT chk_support_attachments_uploader_type CHECK (((uploaded_by_type)::text = ANY ((ARRAY['SCHOOL_USER'::character varying, 'PLATFORM_ADMIN'::character varying])::text[])))
);


ALTER TABLE public.support_ticket_attachments OWNER TO postgres;

--
-- Name: support_ticket_history; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.support_ticket_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    ticket_id uuid NOT NULL,
    actor_type character varying(20) NOT NULL,
    actor_id uuid NOT NULL,
    action character varying(30) NOT NULL,
    old_value character varying(100),
    new_value character varying(100),
    note character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_support_history_action CHECK (((action)::text = ANY ((ARRAY['CREATED'::character varying, 'STATUS_CHANGED'::character varying, 'PRIORITY_CHANGED'::character varying, 'ASSIGNED'::character varying, 'UNASSIGNED'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying, 'REOPENED'::character varying])::text[]))),
    CONSTRAINT chk_support_history_actor_type CHECK (((actor_type)::text = ANY ((ARRAY['SCHOOL_USER'::character varying, 'PLATFORM_ADMIN'::character varying])::text[])))
);


ALTER TABLE public.support_ticket_history OWNER TO postgres;

--
-- Name: support_ticket_messages; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.support_ticket_messages (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    ticket_id uuid NOT NULL,
    sender_type character varying(20) NOT NULL,
    sender_id uuid NOT NULL,
    message text NOT NULL,
    is_internal boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_support_messages_internal_staff_only CHECK (((is_internal = false) OR ((sender_type)::text = 'PLATFORM_ADMIN'::text))),
    CONSTRAINT chk_support_messages_not_blank CHECK ((length(btrim(message)) > 0)),
    CONSTRAINT chk_support_messages_sender_type CHECK (((sender_type)::text = ANY ((ARRAY['SCHOOL_USER'::character varying, 'PLATFORM_ADMIN'::character varying])::text[])))
);


ALTER TABLE public.support_ticket_messages OWNER TO postgres;

--
-- Name: support_ticket_number_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.support_ticket_number_seq
    START WITH 1000
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.support_ticket_number_seq OWNER TO postgres;

--
-- Name: support_tickets; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.support_tickets (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    ticket_number character varying(30) NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    created_by uuid NOT NULL,
    assigned_to uuid,
    subject character varying(200) NOT NULL,
    description text NOT NULL,
    category character varying(30) NOT NULL,
    priority character varying(10) DEFAULT 'NORMAL'::character varying NOT NULL,
    status character varying(25) DEFAULT 'OPEN'::character varying NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    resolved_at timestamp with time zone,
    closed_at timestamp with time zone,
    CONSTRAINT chk_support_tickets_category CHECK (((category)::text = ANY ((ARRAY['TECHNICAL_ISSUE'::character varying, 'ACCOUNT_ACCESS'::character varying, 'BILLING'::character varying, 'STUDENT_RECORDS'::character varying, 'RESULTS_AND_GRADING'::character varying, 'ATTENDANCE'::character varying, 'FEATURE_REQUEST'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_support_tickets_closed_at CHECK ((((status)::text <> 'CLOSED'::text) OR (closed_at IS NOT NULL))),
    CONSTRAINT chk_support_tickets_description_not_blank CHECK ((length(btrim(description)) > 0)),
    CONSTRAINT chk_support_tickets_open_has_no_closure CHECK ((((status)::text <> ALL ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'WAITING_FOR_CUSTOMER'::character varying, 'WAITING_FOR_SUPPORT'::character varying])::text[])) OR (closed_at IS NULL))),
    CONSTRAINT chk_support_tickets_priority CHECK (((priority)::text = ANY ((ARRAY['LOW'::character varying, 'NORMAL'::character varying, 'HIGH'::character varying, 'URGENT'::character varying])::text[]))),
    CONSTRAINT chk_support_tickets_resolved_at CHECK ((((status)::text <> 'RESOLVED'::text) OR (resolved_at IS NOT NULL))),
    CONSTRAINT chk_support_tickets_status CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'WAITING_FOR_CUSTOMER'::character varying, 'WAITING_FOR_SUPPORT'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[]))),
    CONSTRAINT chk_support_tickets_subject_not_blank CHECK ((length(btrim((subject)::text)) > 0))
);


ALTER TABLE public.support_tickets OWNER TO postgres;

--
-- Name: term_results; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.term_results (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    term_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    total_score numeric(6,2) NOT NULL,
    average_score numeric(5,2) NOT NULL,
    "position" integer,
    gpa numeric(4,2),
    teacher_remark text,
    principal_remark text,
    grade_scale_id uuid,
    status public.result_status_enum DEFAULT 'DRAFT'::public.result_status_enum NOT NULL,
    generated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    coscholastic_metadata jsonb DEFAULT '{}'::jsonb,
    performance_metadata jsonb DEFAULT '{}'::jsonb
);


ALTER TABLE public.term_results OWNER TO postgres;

--
-- Name: terms; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.terms (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    academic_session_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    status public.term_status_enum DEFAULT 'ACTIVE'::public.term_status_enum NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    sequence integer NOT NULL
);


ALTER TABLE public.terms OWNER TO postgres;

--
-- Name: timetable_entries; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.timetable_entries (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    version_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    teacher_id uuid NOT NULL,
    venue_id uuid,
    day_of_week character varying(10) NOT NULL,
    start_period_id uuid NOT NULL,
    end_period_id uuid NOT NULL,
    group_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_timetable_entries_day CHECK (((day_of_week)::text = ANY ((ARRAY['MONDAY'::character varying, 'TUESDAY'::character varying, 'WEDNESDAY'::character varying, 'THURSDAY'::character varying, 'FRIDAY'::character varying, 'SATURDAY'::character varying, 'SUNDAY'::character varying])::text[])))
);


ALTER TABLE public.timetable_entries OWNER TO postgres;

--
-- Name: timetable_periods; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.timetable_periods (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    name character varying(50) NOT NULL,
    sequence integer NOT NULL,
    start_time time without time zone NOT NULL,
    end_time time without time zone NOT NULL,
    is_break boolean DEFAULT false NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_timetable_periods_sequence CHECK ((sequence > 0)),
    CONSTRAINT chk_timetable_periods_time CHECK ((end_time > start_time))
);


ALTER TABLE public.timetable_periods OWNER TO postgres;

--
-- Name: timetable_versions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.timetable_versions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    timetable_id uuid NOT NULL,
    version_number integer NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    period_snapshot jsonb DEFAULT '[]'::jsonb NOT NULL,
    validated_at timestamp with time zone,
    published_at timestamp with time zone,
    published_by uuid,
    superseded_at timestamp with time zone,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    row_version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_timetable_versions_number CHECK ((version_number > 0)),
    CONSTRAINT chk_timetable_versions_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'VALIDATED'::character varying, 'PUBLISHED'::character varying, 'SUPERSEDED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


ALTER TABLE public.timetable_versions OWNER TO postgres;

--
-- Name: timetables; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.timetables (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    term_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.timetables OWNER TO postgres;

--
-- Name: transaction_items; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.transaction_items (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    transaction_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    amount_allocated numeric(10,2) NOT NULL,
    student_bill_id uuid
);


ALTER TABLE public.transaction_items OWNER TO postgres;

--
-- Name: transactions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.transactions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    branch_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    amount numeric(10,2) NOT NULL,
    status public.transaction_status_enum DEFAULT 'PENDING'::public.transaction_status_enum NOT NULL,
    payment_method public.payment_method_enum NOT NULL,
    payment_reference character varying(100) NOT NULL,
    receipt_url text,
    paid_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    verified_at timestamp with time zone,
    organization_id uuid NOT NULL
);


ALTER TABLE public.transactions OWNER TO postgres;

--
-- Name: user_role_assignments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.user_role_assignments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    scope_type character varying(20) DEFAULT 'BRANCH'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_ura_scope_consistency CHECK (((((scope_type)::text = 'ORGANIZATION'::text) AND (branch_id IS NULL)) OR (((scope_type)::text = 'BRANCH'::text) AND (branch_id IS NOT NULL)))),
    CONSTRAINT chk_ura_scope_type CHECK (((scope_type)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'BRANCH'::character varying])::text[])))
);


ALTER TABLE public.user_role_assignments OWNER TO postgres;

--
-- Name: user_two_factor_auth; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.user_two_factor_auth (
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    secret_ciphertext text,
    pending_secret_ciphertext text,
    pending_expires_at timestamp with time zone,
    enabled boolean DEFAULT false NOT NULL,
    last_accepted_time_step bigint,
    enabled_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.user_two_factor_auth OWNER TO postgres;

--
-- Name: user_two_factor_challenges; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.user_two_factor_challenges (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    purpose character varying(20) NOT NULL,
    domain character varying(20) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    attempts integer DEFAULT 0 NOT NULL
);


ALTER TABLE public.user_two_factor_challenges OWNER TO postgres;

--
-- Name: user_two_factor_recovery_codes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.user_two_factor_recovery_codes (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    code_hash character varying(64) NOT NULL,
    salt character varying(64) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    consumed_at timestamp with time zone
);


ALTER TABLE public.user_two_factor_recovery_codes OWNER TO postgres;

--
-- Name: users; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.users (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(255) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    phone character varying(50),
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    last_login_at timestamp with time zone,
    other_names character varying(255),
    custom_fields jsonb DEFAULT '{}'::jsonb NOT NULL,
    email_verified_at timestamp with time zone,
    CONSTRAINT chk_users_custom_fields CHECK (((jsonb_typeof(custom_fields) = 'object'::text) AND (octet_length((custom_fields)::text) <= 16384)))
);


ALTER TABLE public.users OWNER TO postgres;

--
-- Name: venues; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.venues (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    venue_type character varying(30) DEFAULT 'CLASSROOM'::character varying NOT NULL,
    capacity integer,
    is_exam_venue boolean DEFAULT false NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_venues_capacity CHECK (((capacity IS NULL) OR (capacity > 0))),
    CONSTRAINT chk_venues_type CHECK (((venue_type)::text = ANY ((ARRAY['CLASSROOM'::character varying, 'EXAMINATION_HALL'::character varying, 'LABORATORY'::character varying, 'OTHER'::character varying])::text[])))
);


ALTER TABLE public.venues OWNER TO postgres;

--
-- Data for Name: academic_sessions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.academic_sessions (id, organization_id, name, start_date, end_date, is_current, is_archived) FROM stdin;
50000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	2026/2027	2026-09-07	2027-07-23	t	f
50000000-0000-4000-8000-000000000102	10000000-0000-4000-8000-000000000002	2026/2027	2026-09-07	2027-07-23	t	f
f77c6931-8566-4e1d-ae00-466deb3e89ac	10000000-0000-4000-8000-000000000001	2027/2028	2027-01-11	2027-03-29	f	f
\.


--
-- Data for Name: announcement_broadcast_attachments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.announcement_broadcast_attachments (id, broadcast_id, file_name, content_type, size_bytes, content, created_at) FROM stdin;
10889706-1d0a-4a3f-be0b-10d365e214ef	4b179f45-619d-4fbd-8335-25bb2989b27c	John Doe	John Doe	9	\\x584048345c1e6f19a5	2026-11-10 19:10:00.753424+01
392f05e5-a64e-4869-b4c4-42e37d4c95f6	71acff60-4315-472f-a222-f6d3c574b468	John Doe	John Doe	28	\\xb618ac868ba5767a2d7b18acb5a9dd868a5e7ee965ca2b708a5967a2	2026-11-10 19:10:02.031263+01
0101e9c0-548b-4b8d-b7c7-749e4e02596b	cdbf0d5d-d9c7-40c2-b65f-17576a549242	John Doe	c:/Windows/system.ini	5	\\x2688670e87	2026-11-10 19:10:07.148308+01
64a0a14a-9aa4-4618-b291-4ff60e023c18	c2172628-20b9-4ed0-b391-e9c8c7c91136	John Doe	../../../../../../../../../../../../../../../../Windows/system.ini	5	\\x2688670e87	2026-11-10 19:10:07.860472+01
1d27e9c9-2774-4b8d-9dfe-c1f989a64418	920d4615-7272-4ff6-852e-35fb755adb98	John Doe	c:\\Windows\\system.ini	5	\\x2688670e87	2026-11-10 19:10:08.049785+01
e527a3b8-e910-4512-84c5-d7438245a37d	d589e5fb-ad28-4af4-b599-0685c9d863db	John Doe	..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\..\\Windows\\system.ini	5	\\x2688670e87	2026-11-10 19:10:08.347565+01
09f20368-1c49-49e5-8116-182578715d72	512a15ed-5496-4201-97bc-a706c9fe9993	John Doe	/etc/passwd	5	\\x2688670e87	2026-11-10 19:10:08.468026+01
78eca030-e2c0-4a32-a367-0be45cfc27b8	d8c8f2e9-f0f6-4556-8b3d-5182427dd08c	John Doe	../../../../../../../../../../../../../../../../etc/passwd	5	\\x2688670e87	2026-11-10 19:10:08.58638+01
37a3cd1e-737f-4b5f-8103-ecc5336b3fb4	2f144919-14bd-4928-8ab9-688e7833d9ec	John Doe	/	5	\\x2688670e87	2026-11-10 19:10:09.855892+01
e373f296-5995-4ef5-a6e3-cc88dcbbd9f5	05fc9e73-adb2-4dbb-aacb-153c683d5e38	John Doe	../../../../../../../../../../../../../../../../	5	\\x2688670e87	2026-11-10 19:10:11.157635+01
ec035884-1422-44b6-b425-3f629346dc14	617da10a-1897-462c-be1a-8f306ead899e	John Doe	c:/	5	\\x2688670e87	2026-11-10 19:10:11.424028+01
3eeb0194-02cd-4ea4-b709-6548b0c7386d	39f3edc4-6bf8-4265-a8a8-a03078b15ed8	John Doe	c:\\	5	\\x2688670e87	2026-11-10 19:10:11.681139+01
d83b06fa-63fa-4302-910a-974599dfc220	877a37bc-0dc1-44f5-8b39-a483dd5e94d3	John Doe	WEB-INF/web.xml	5	\\x2688670e87	2026-11-10 19:10:11.784101+01
a74e051e-6676-4108-9ad2-00788a5cf772	b7819dc3-ae58-4c78-987f-7e5ce10b7e96	John Doe	WEB-INF\\web.xml	5	\\x2688670e87	2026-11-10 19:10:12.196821+01
7919a82c-1eb6-473d-a693-5ce9696ac311	6dc997c1-25ab-4d09-ac38-ab677c29d1f4	zj<p th:text="${2303*9148}"></p>zj	John Doe	5	\\x2688670e87	2026-11-10 19:35:01.908014+01
8ae21b4e-ffb4-4eb7-b9c3-d94308c7860f	50021346-b055-40fe-b3b6-5c318e033a83	zj{@math key="8033" method="multiply" operand="2962"/}zj	John Doe	5	\\x2688670e87	2026-11-10 19:35:01.991033+01
a874d420-4f4f-483d-9b8d-ca28b2818dff	b02d001d-4cbf-4159-8477-82083e807547	zj{{67050|add:18680}}zj	John Doe	5	\\x2688670e87	2026-11-10 19:35:02.050128+01
857538ef-cf20-4c09-b887-23a9cb399061	989b7396-ee29-4c37-aeea-e0c5de33fc8b	zj{{print "8708" "3893"}}zj	John Doe	5	\\x2688670e87	2026-11-10 19:35:02.116656+01
e76376f7-e653-4305-a1bb-b96fe4a74e61	736b744f-9e08-4a40-962a-cc0268e6103e	John Doe	John Doe	9	\\xce3dfadfde39e38ce3	2026-11-10 19:35:02.172661+01
fff3e0e7-7695-4143-b191-62fa23a59302	20e7f5b4-5665-40b6-9217-53c34dddd073	John Doe	John Doe	9	\\xce3e39df5db7e77ce3	2026-11-10 19:35:02.227218+01
38a3de7b-bfe3-44df-9076-c20870960639	fc13b851-d8ae-4a80-a10c-171427ab1a47	John Doe	John Doe	9	\\xce3f38e79d7bdb5ce3	2026-11-10 19:35:02.289228+01
b41067cb-df32-45dd-9866-b6dd62647bc1	4fc12a19-6701-44bf-a9d3-0d051c660d9a	John Doe	John Doe	9	\\xce3e77e7de74df6ce3	2026-11-10 19:35:02.343753+01
21371328-ebc9-4646-8d8b-1ce00c2effca	d94864e4-aeeb-455e-ac31-b2a6d9464950	John Doe	John Doe	9	\\xce3e3beb6e36e74ce3	2026-11-10 19:35:02.457325+01
bc9f79e5-3c48-47a6-9ab5-2fa430d80d08	289e041c-3b1a-4db7-9cd9-d74b7941029d	John Doe	John Doe	9	\\xce3d76f3def6e36ce3	2026-11-10 19:35:02.515834+01
a718a728-c6f2-4e76-80b8-11271816ae51	2fd0b94c-9098-4f7c-84cc-a4662bf2ba6a	John Doe	John Doe	9	\\xce3eb8d3def5eb9ce3	2026-11-10 19:35:02.575926+01
0cfd0522-c093-4481-a6ff-67a915933066	88852a3d-8e52-47fd-b4ad-e7feb86574ea	John Doe	zj 8355*9548 zj	5	\\x2688670e87	2026-11-10 19:35:02.887611+01
85f08446-e328-4eee-866a-dc4ffc492a9f	9bb01d08-a633-4502-bd23-e4f2f29361fa	John Doe	zj{1575*2267}zj	5	\\x2688670e87	2026-11-10 19:35:02.925133+01
981c291e-78d4-40b7-9b91-0d25d206c47c	877985bc-3607-47df-ae46-feaebb4133e0	John Doe	zj${5908*5840}zj	5	\\x2688670e87	2026-11-10 19:35:02.971137+01
267d4019-9e80-4ee9-bd3b-76dc41eb6526	717bc6d8-c1b3-4e2a-bab1-9cbe0806bf92	John Doe	zj#{8525*2961}zj	5	\\x2688670e87	2026-11-10 19:35:03.020681+01
2b37d59f-f057-4a6e-80bd-4c9933af08ad	6c3c5fe1-878f-4cfa-9734-e108648203fb	John Doe	zj{#2753*4460}zj	5	\\x2688670e87	2026-11-10 19:35:03.074685+01
56053129-e38a-4d48-9621-e9821cac0103	32ce919c-ceec-4167-8e85-d5d199171d09	John Doe	zj{@7085*3121}zj	5	\\x2688670e87	2026-11-10 19:35:03.137218+01
b8857b32-86d7-4c02-a069-bcf7e8f5fdcb	96fb6cd3-204f-473a-a5d2-ee2f35d978b1	John Doe	zj{{2285*8411}}zj	5	\\x2688670e87	2026-11-10 19:35:03.174217+01
c35a3bf8-3284-4df0-832c-8b46274ca401	e5344d51-7985-434e-83c7-534711d6229b	John Doe	zj{{=8641*6848}}zj	5	\\x2688670e87	2026-11-10 19:35:03.215748+01
76be24b8-029f-4e65-a15e-71d492fd09fa	0a66df87-2e08-462d-a29b-49a0d83a35d8	John Doe	zj<%=8081*5862%>zj	5	\\x2688670e87	2026-11-10 19:35:03.25875+01
\.


--
-- Data for Name: announcement_broadcast_deliveries; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.announcement_broadcast_deliveries (id, broadcast_id, channel, recipient, status, attempt_count, last_error, provider, sent_at, created_at, updated_at) FROM stdin;
0a359cfb-1eb8-4ae4-a5e1-15fd35744f51	99a77d6a-0352-4caa-ad55-54946583aed2	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-10-27 15:10:34.284919+01	2026-10-27 15:10:28.602203+01	2026-10-27 15:10:34.284919+01
e0239f12-890a-4982-bce8-1624e00c7e4c	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	sarah.udu@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:29.295209+01	2026-10-27 15:16:25.468388+01	2026-10-27 15:16:29.295209+01
e6c5f3a7-10c4-4ebf-ab51-34a145c2e029	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	parent2@example.com	SENT	1	\N	SMTP	2026-10-27 15:16:32.865419+01	2026-10-27 15:16:25.468388+01	2026-10-27 15:16:32.865419+01
502852f9-cf88-4458-894b-4d266c6faaea	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	parent3@example.com	SENT	1	\N	SMTP	2026-10-27 15:16:38.282209+01	2026-10-27 15:16:25.468388+01	2026-10-27 15:16:38.282209+01
748083e3-fa1d-429a-be06-7111b0937344	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	principal@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:41.602485+01	2026-10-27 15:16:25.468388+01	2026-10-27 15:16:41.602485+01
689a6a47-2330-41c0-a031-534923a66b45	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	peter.ali@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:44.721284+01	2026-10-27 15:16:25.468388+01	2026-10-27 15:16:44.721284+01
75e8d8ca-c13b-4f94-b85a-cbc69d0ddcf3	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	parent1@example.com	SENT	1	\N	SMTP	2026-10-27 15:16:47.669251+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:16:47.669251+01
de224743-7b1c-48ce-a30a-781a1b4df812	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	lionel.messi@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:51.141318+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:16:51.141318+01
b9b97447-26e6-4cee-88b9-f4ab4bb71bc5	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	admin@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:54.522306+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:16:54.522306+01
70f67d48-2c9a-440d-956e-2a934bd05fb1	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	mary.obi@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:16:58.625492+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:16:58.625492+01
507b42df-c27a-48f1-85d5-29c95f1c669a	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	michael.oke@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:17:02.856895+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:17:02.856895+01
87c6e9ae-e875-4adb-b252-0781c9bdaf86	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	john.ade@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:17:05.700837+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:17:05.700837+01
57705049-4d26-42bc-93b3-7428802b8494	cd885797-7423-4e64-82ba-07eabae3565a	EMAIL	super@greenfield.edu.ng	SENT	1	\N	SMTP	2026-10-27 15:17:08.386266+01	2026-10-27 15:16:25.469387+01	2026-10-27 15:17:08.386266+01
d0b2b902-7fc0-4784-a6af-46884ca195cf	4d8a3933-0299-434a-9718-76d0ababcd17	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-10-27 19:27:58.083364+01	2026-10-27 19:27:54.440769+01	2026-10-27 19:27:58.083364+01
647099da-01e7-4c4c-98d9-cfe44d85fe57	b2664d7b-9ad5-4dc4-af33-fba36eb51050	EMAIL	elusieemmanuel@gmail.com	SENT	4	\N	SMTP	2026-10-30 10:02:26.289433+01	2026-10-30 09:52:52.332433+01	2026-10-30 10:02:26.289433+01
7828b6e5-1b72-455f-8d4c-ef04ca9e9cb7	f0df5691-f48d-4936-9bf5-19cccf010fda	EMAIL	elusieemmanuel@gmail.com	SENT	6	\N	SMTP	2026-10-30 10:14:59.966959+01	2026-10-29 20:46:27.115816+01	2026-10-30 10:14:59.966959+01
06da33c6-c486-45fc-b822-73edfe8eedee	7ec594c0-2fee-436e-a5fe-242e7f94f065	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-10-30 11:36:04.299117+01	2026-10-30 11:36:00.109035+01	2026-10-30 11:36:04.299117+01
e7d1dbe7-b3f1-45a4-b971-7a2fd22d4448	9468af74-e699-43e5-b9bd-b372a37be9c2	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-10-30 11:44:35.875157+01	2026-10-30 11:44:32.688399+01	2026-10-30 11:44:35.875157+01
476b4049-5402-463c-8003-ece37a0fa430	ae87f8bb-7709-46f3-a6ae-aa8b2ce0e78e	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-10-30 12:08:03.189574+01	2026-10-30 12:08:00.454041+01	2026-10-30 12:08:03.189574+01
23716dbc-87cc-4290-a14f-bf24433cb10a	e9074c0c-9122-4592-8c38-da21a1948bb7	EMAIL	elusieemmanuel@gmail.com	SENT	1	\N	SMTP	2026-11-03 14:01:49.028028+01	2026-11-03 14:01:44.720472+01	2026-11-03 14:01:49.028028+01
\.


--
-- Data for Name: announcement_broadcasts; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.announcement_broadcasts (id, organization_id, branch_id, created_by, title, message, channel, email_template_name, recipient_tokens, template_variables, attachments, dispatch_status, dispatch_error, created_at, updated_at, dispatched_at, claimed_at, claim_token, attempt_count, last_error, delivery_started_at, next_attempt_at, custom_variables, scheduled_for) FROM stdin;
99a77d6a-0352-4caa-ad55-54946583aed2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Yello from there {{current_date}}	<p>I am in {{school_name}} School at {{school_address}}</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>I am in {{school_name}} School at {{school_address}}</p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-10-27 15:07:05.865042+01	2026-10-27 15:10:34.350952+01	2026-10-27 15:10:34.350952+01	\N	\N	1	\N	2026-10-27 15:10:28.154079+01	\N	{}	2026-10-30 11:10:11.715545
cd885797-7423-4e64-82ba-07eabae3565a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	School Announcement For Closure	<p>Chapter One: The Dream That Burns<br><br>The world was drowning in fire.<br>Ash fell like snow, painting the blackened earth in shades of red and despair. Lucien stood amidst the ruin, the wind howling through a city that had forgotten the sound of mercy. Skies tore apart in ribbons of crimson light, and in the distance, the cathedral bell tolled its final note — deep, cracked, mournful.<br><br>She was there.<br>Elara stood at the edge of the collapsing bridge, her hair whipping in the storm, her eyes wide and full of heartbreak. Her hands trembled as she reached out for him, whispering something he couldn’t hear — something lost between the roar of thunder and the screams of dying angels.<br><br>Lucien’s veins burned. His reflection shimmered in a broken puddle at his feet — no longer human. Horns curved from his temples like molten iron, his eyes bleeding gold and black. His father’s voice echoed through the chaos, a whisper sharp enough to cut through the flame.<br><br>&gt; “Three times, my son. You defy me thrice… and you will become what you fear.”</p>	EMAIL	custom-notification	["ROLE:ALL_EMAIL"]	{"actionButtonUrl": "https://google.com", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Chapter One: The Dream That Burns<br><br>The world was drowning in fire.<br>Ash fell like snow, painting the blackened earth in shades of red and despair. Lucien stood amidst the ruin, the wind howling through a city that had forgotten the sound of mercy. Skies tore apart in ribbons of crimson light, and in the distance, the cathedral bell tolled its final note — deep, cracked, mournful.<br><br>She was there.<br>Elara stood at the edge of the collapsing bridge, her hair whipping in the storm, her eyes wide and full of heartbreak. Her hands trembled as she reached out for him, whispering something he couldn’t hear — something lost between the roar of thunder and the screams of dying angels.<br><br>Lucien’s veins burned. His reflection shimmered in a broken puddle at his feet — no longer human. Horns curved from his temples like molten iron, his eyes bleeding gold and black. His father’s voice echoed through the chaos, a whisper sharp enough to cut through the flame.<br><br>&gt; “Three times, my son. You defy me thrice… and you will become what you fear.”</p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-10-26 11:10:10.10139+01	2026-10-27 15:17:08.395416+01	2026-10-27 15:17:08.395416+01	\N	\N	1	\N	2026-10-27 15:16:25.444118+01	\N	{}	2026-10-30 11:10:11.715545
4d8a3933-0299-434a-9718-76d0ababcd17	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Who's there? {{branch_name}}	<p>Hello there who&#39;s there? it is {{school_name}} from {{school_address}}</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Hello there who&#39;s there? it is {{school_name}} from {{school_address}}</p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-10-27 19:27:49.669374+01	2026-10-27 19:27:58.136348+01	2026-10-27 19:27:58.136348+01	\N	\N	1	\N	2026-10-27 19:27:53.149411+01	\N	{}	2026-10-30 11:10:11.715545
80ca4d71-cdac-4c1c-afda-ba47d8507458	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	YELLO WORLD!	<p>{{school_name}} {{branch_name}}</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>{{school_name}} {{branch_name}}</p>", "announcementHeader": "School Announcement"}	[]	DRAFT	\N	2026-10-26 17:44:46.191163+01	2026-10-27 19:31:33.615867+01	\N	\N	\N	0	\N	\N	\N	{}	2026-10-30 11:10:11.715545
f0df5691-f48d-4936-9bf5-19cccf010fda	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Who is Lionel Messi {{school_name}}	<p>Lionel Messi is the GOAT in {{school_name}} {{school_address}}</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Lionel Messi is the GOAT in {{school_name}} {{school_address}}</p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-10-29 20:46:02.853511+01	2026-10-30 10:14:59.974964+01	2026-10-30 10:14:59.974964+01	\N	\N	1	\N	2026-10-29 20:46:26.032306+01	\N	{}	2026-10-30 11:10:11.715545
50021346-b055-40fe-b3b6-5c318e033a83	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "zj{@math key=\\"8033\\" method=\\"multiply\\" operand=\\"2962\\"/}zj", "sizeBytes": 5, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:01.990033+01	2026-11-10 19:35:02.008549+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
b7819dc3-ae58-4c78-987f-7e5ce10b7e96	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "WEB-INF\\\\web.xml"}]	DRAFT	\N	2026-11-10 19:10:12.189105+01	2026-11-10 19:10:12.225433+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
6dc997c1-25ab-4d09-ac38-ab677c29d1f4	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "zj<p th:text=\\"${2303*9148}\\"></p>zj", "sizeBytes": 5, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:01.90702+01	2026-11-10 19:35:01.949023+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
4fc12a19-6701-44bf-a9d3-0d051c660d9a	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.342751+01	2026-11-10 19:35:02.419295+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
b02d001d-4cbf-4159-8477-82083e807547	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "zj{{67050|add:18680}}zj", "sizeBytes": 5, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.048126+01	2026-11-10 19:35:02.083136+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
20e7f5b4-5665-40b6-9217-53c34dddd073	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.226211+01	2026-11-10 19:35:02.237216+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
989b7396-ee29-4c37-aeea-e0c5de33fc8b	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "zj{{print \\"8708\\" \\"3893\\"}}zj", "sizeBytes": 5, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.115661+01	2026-11-10 19:35:02.134661+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
fc13b851-d8ae-4a80-a10c-171427ab1a47	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.289228+01	2026-11-10 19:35:02.308752+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
736b744f-9e08-4a40-962a-cc0268e6103e	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.171655+01	2026-11-10 19:35:02.197211+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
d94864e4-aeeb-455e-ac31-b2a6d9464950	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.457325+01	2026-11-10 19:35:02.482303+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
289e041c-3b1a-4db7-9cd9-d74b7941029d	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.514835+01	2026-11-10 19:35:02.524835+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
b2664d7b-9ad5-4dc4-af33-fba36eb51050	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Testing new SMTP settings	<p>Yello there we have just updated our notifications settings per tenant, it now means each school is responsible for how much the send based on their configuration settings</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Yello there we have just updated our notifications settings per tenant, it now means each school is responsible for how much the send based on their configuration settings</p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-10-30 09:52:50.585267+01	2026-10-30 10:02:26.315431+01	2026-10-30 10:02:26.315431+01	\N	\N	4	\N	2026-10-30 09:52:51.832823+01	\N	{}	2026-10-30 11:10:11.715545
7ec594c0-2fee-436e-a5fe-242e7f94f065	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	Live 10-Minute Polling Verification Test	Hello, this is a live dynamic text message confirming the multi-threaded background worker task picked up the scheduled payload right on time.	EMAIL	\N	["elusieemmanuel@gmail.com"]	{}	[]	COMPLETED	\N	2026-10-30 11:26:11.496429+01	2026-10-30 11:36:04.349173+01	2026-10-30 11:36:04.349173+01	\N	\N	1	\N	2026-10-30 11:36:00.063512+01	\N	{}	2026-10-30 10:36:00
9468af74-e699-43e5-b9bd-b372a37be9c2	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	Urgent Maintenance Notice	Hello, the school portal will be down for scheduled maintenance starting at midnight.	EMAIL	\N	["elusieemmanuel@gmail.com"]	{}	[]	COMPLETED	\N	2026-10-30 11:22:10.942711+01	2026-10-30 11:44:35.903086+01	2026-10-30 11:44:35.903086+01	\N	\N	1	\N	2026-10-30 11:44:32.108302+01	\N	{}	2026-11-05 10:00:00
ae87f8bb-7709-46f3-a6ae-aa8b2ce0e78e	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	Live 12:08 PM Scheduling Verification Test	Hello, this confirms that the background worker successfully transitioned this item from SCHEDULED straight into PROCESSING right on time at 12:08 PM.	EMAIL	\N	["elusieemmanuel@gmail.com"]	{}	[]	COMPLETED	\N	2026-10-30 11:58:39.238711+01	2026-10-30 12:08:03.220894+01	2026-10-30 12:08:03.220894+01	\N	\N	1	\N	2026-10-30 12:08:00.428036+01	\N	{}	2026-10-30 11:08:00
6ef5d9cd-43cb-4a7b-914a-97e777c41007	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Test mail	<p>Yello testing the announcement endpoint</p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Yello testing the announcement endpoint</p>", "announcementHeader": "School Announcement"}	[]	DRAFT	\N	2026-11-02 13:55:10.007693+01	2026-11-02 13:55:10.007693+01	\N	\N	\N	0	\N	\N	\N	{}	2026-11-02 12:55:10.007693
e9074c0c-9122-4592-8c38-da21a1948bb7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Yello Testing the mic	<p>Yello World </p>	EMAIL	custom-notification	["elusieemmanuel@gmail.com"]	{"actionButtonUrl": "", "actionButtonLabel": "Open School Portal", "customHtmlContent": "<p>Yello World </p>", "announcementHeader": "School Announcement"}	[]	COMPLETED	\N	2026-11-02 14:04:42.265512+01	2026-11-03 14:01:49.117784+01	2026-11-03 14:01:49.117784+01	\N	\N	1	\N	2026-11-03 14:01:43.559407+01	\N	{}	2026-11-03 09:00:00
617da10a-1897-462c-be1a-8f306ead899e	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "c:/"}]	DRAFT	\N	2026-11-10 19:10:11.423512+01	2026-11-10 19:10:11.4605+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
4b179f45-619d-4fbd-8335-25bb2989b27c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:10:00.720957+01	2026-11-10 19:10:01.045748+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
920d4615-7272-4ff6-852e-35fb755adb98	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "c:\\\\Windows\\\\system.ini"}]	DRAFT	\N	2026-11-10 19:10:08.047771+01	2026-11-10 19:10:08.105329+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
71acff60-4315-472f-a222-f6d3c574b468	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 28, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:10:02.028927+01	2026-11-10 19:10:02.134214+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
cdbf0d5d-d9c7-40c2-b65f-17576a549242	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "c:/Windows/system.ini"}]	DRAFT	\N	2026-11-10 19:10:07.147311+01	2026-11-10 19:10:07.184959+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
d8c8f2e9-f0f6-4556-8b3d-5182427dd08c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "../../../../../../../../../../../../../../../../etc/passwd"}]	DRAFT	\N	2026-11-10 19:10:08.585381+01	2026-11-10 19:10:08.703954+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
c2172628-20b9-4ed0-b391-e9c8c7c91136	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "../../../../../../../../../../../../../../../../Windows/system.ini"}]	DRAFT	\N	2026-11-10 19:10:07.859474+01	2026-11-10 19:10:07.897329+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
d589e5fb-ad28-4af4-b599-0685c9d863db	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\..\\\\Windows\\\\system.ini"}]	DRAFT	\N	2026-11-10 19:10:08.346587+01	2026-11-10 19:10:08.387438+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
512a15ed-5496-4201-97bc-a706c9fe9993	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "/etc/passwd"}]	DRAFT	\N	2026-11-10 19:10:08.463777+01	2026-11-10 19:10:08.498998+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
05fc9e73-adb2-4dbb-aacb-153c683d5e38	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "../../../../../../../../../../../../../../../../"}]	DRAFT	\N	2026-11-10 19:10:11.15501+01	2026-11-10 19:10:11.198768+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
2f144919-14bd-4928-8ab9-688e7833d9ec	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "/"}]	DRAFT	\N	2026-11-10 19:10:09.853864+01	2026-11-10 19:10:09.901135+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
39f3edc4-6bf8-4265-a8a8-a03078b15ed8	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "c:\\\\"}]	DRAFT	\N	2026-11-10 19:10:11.680139+01	2026-11-10 19:10:11.69714+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
877a37bc-0dc1-44f5-8b39-a483dd5e94d3	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "WEB-INF/web.xml"}]	DRAFT	\N	2026-11-10 19:10:11.784101+01	2026-11-10 19:10:11.823433+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
2fd0b94c-9098-4f7c-84cc-a4662bf2ba6a	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 9, "contentType": "John Doe"}]	DRAFT	\N	2026-11-10 19:35:02.574924+01	2026-11-10 19:35:02.584947+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
88852a3d-8e52-47fd-b4ad-e7feb86574ea	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj 8355*9548 zj"}]	DRAFT	\N	2026-11-10 19:35:02.886612+01	2026-11-10 19:35:02.897132+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
717bc6d8-c1b3-4e2a-bab1-9cbe0806bf92	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj#{8525*2961}zj"}]	DRAFT	\N	2026-11-10 19:35:03.019679+01	2026-11-10 19:35:03.029681+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
32ce919c-ceec-4167-8e85-d5d199171d09	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj{@7085*3121}zj"}]	DRAFT	\N	2026-11-10 19:35:03.137218+01	2026-11-10 19:35:03.147217+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
0a66df87-2e08-462d-a29b-49a0d83a35d8	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj<%=8081*5862%>zj"}]	DRAFT	\N	2026-11-10 19:35:03.256745+01	2026-11-10 19:35:03.273747+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
9bb01d08-a633-4502-bd23-e4f2f29361fa	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj{1575*2267}zj"}]	DRAFT	\N	2026-11-10 19:35:02.925133+01	2026-11-10 19:35:02.934137+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
877985bc-3607-47df-ae46-feaebb4133e0	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj${5908*5840}zj"}]	DRAFT	\N	2026-11-10 19:35:02.970139+01	2026-11-10 19:35:02.99115+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
6c3c5fe1-878f-4cfa-9734-e108648203fb	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj{#2753*4460}zj"}]	DRAFT	\N	2026-11-10 19:35:03.074685+01	2026-11-10 19:35:03.102216+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
96fb6cd3-204f-473a-a5d2-ee2f35d978b1	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj{{2285*8411}}zj"}]	DRAFT	\N	2026-11-10 19:35:03.173219+01	2026-11-10 19:35:03.181228+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
e5344d51-7985-434e-83c7-534711d6229b	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	IN_APP	John Doe	["John Doe"]	{"John Doe": "John Doe"}	[{"fileName": "John Doe", "sizeBytes": 5, "contentType": "zj{{=8641*6848}}zj"}]	DRAFT	\N	2026-11-10 19:35:03.213766+01	2026-11-10 19:35:03.223748+01	\N	\N	\N	0	\N	\N	\N	{"John Doe": "John Doe"}	1970-01-01 00:00:00.001
\.


--
-- Data for Name: announcements; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.announcements (id, organization_id, branch_id, created_by, title, body, audience_role, status, published_at, created_at, updated_at) FROM stdin;
1f69b813-dc37-4c10-aab3-4be04ff43431	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Test Note	Hello World	TEST SUPPORT	PUBLISHED	2026-10-21 00:39:40.576506+01	2026-10-21 00:37:04.463732+01	2026-10-21 00:39:40.576506+01
43db4b29-ca05-4fc4-a783-732a898df743	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Hello World	Hello World	SCHOOL_OWNER	PUBLISHED	2026-10-21 16:31:44.634129+01	2026-10-21 16:31:37.250017+01	2026-10-21 16:31:44.634129+01
fe4e48bd-4995-4ff8-9678-01f428437bcc	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	Yello	{{school_address}}	PRINCIPAL	DRAFT	\N	2026-10-26 13:33:23.667402+01	2026-10-26 13:33:23.667402+01
347aab65-a7aa-4c46-bd04-2ee318e55381	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	yello	Greenfield Academy	SCHOOL_OWNER	PUBLISHED	2026-10-28 07:29:44.964503+01	2026-10-26 14:08:54.108687+01	2026-10-28 07:29:44.964503+01
a2541f42-1963-4356-88a5-506f804ef79c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	THISHOULDNOTEXISTANDHOPEFULLYITWILLNOT	DRAFT	\N	2026-11-10 19:08:59.951976+01	2026-11-10 19:08:59.951976+01
55cc76c0-c7eb-4834-8d82-ec08819871ce	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	;	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:00.596446+01	2026-11-10 19:20:00.596446+01
f9ebea17-4213-42b8-9410-f528fb75d871	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe;	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.042278+01	2026-11-10 19:20:01.042278+01
ecb948de-0781-4481-8a5a-2e26a588350f	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	'(	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.59196+01	2026-11-10 19:20:01.59196+01
baa5d643-2e9e-4742-b5b6-02d439010cbe	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe'(	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.646952+01	2026-11-10 19:20:01.646952+01
23ea954b-792e-4c8d-bbc5-21ace9a4ef74	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.695752+01	2026-11-10 19:20:01.695752+01
57a01fcb-dea4-4b55-859d-2c389f350b8b	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.737464+01	2026-11-10 19:20:01.737464+01
21d9704b-bc9a-4cd0-aa3d-4ce99e21f195	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe AND 1=1 -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.780821+01	2026-11-10 19:20:01.780821+01
481a0346-4e40-41e7-a4d8-c60b99673380	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe' AND '1'='1' -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.835314+01	2026-11-10 19:20:01.835314+01
91f4fb7b-1363-4faf-8d8a-a77341e91671	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe" AND "1"="1" -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.890556+01	2026-11-10 19:20:01.890556+01
a6e0c1bb-a1eb-42be-a3f0-dba55e2ca7ce	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe AND 1=1	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:01.943657+01	2026-11-10 19:20:01.943657+01
8f6c2db4-d5f7-45a3-9964-5928dc72d2ba	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe' AND '1'='1	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:02.10657+01	2026-11-10 19:20:02.10657+01
532abb93-6748-4bdd-af32-09f7647a5d76	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe" AND "1"="1	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:02.168438+01	2026-11-10 19:20:02.168438+01
51fe19b5-4be5-49e6-b897-285e865727ba	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe UNION ALL select NULL -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:02.214671+01	2026-11-10 19:20:02.214671+01
d2000dc6-2b84-4781-bd47-59dfc1a0d582	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe' UNION ALL select NULL -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:02.277969+01	2026-11-10 19:20:02.277969+01
8f3c7a3b-b661-4e8c-b2d1-f6e7a7fde8ac	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe" UNION ALL select NULL -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:20:02.336963+01	2026-11-10 19:20:02.336963+01
b4d8ba09-0778-4c34-b212-e8230ead72f9	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	"; select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME' -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:00.422913+01	2026-11-10 19:25:00.422913+01
ea1f260e-127c-4e5a-932c-c3cec893a7a5	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	); select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME' -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:00.653469+01	2026-11-10 19:25:00.653469+01
ffd28e03-5c62-4730-84dd-cfc24a2ef8f7	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	"java.lang.Thread.sleep"(15000)	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:02.046046+01	2026-11-10 19:25:02.046046+01
ccaaa38c-27d8-4fa6-9b73-3c779b568a87	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe / "java.lang.Thread.sleep"(15000) 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:02.878449+01	2026-11-10 19:25:02.878449+01
1eccef69-3180-4663-abe0-6c43847d154f	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe' / "java.lang.Thread.sleep"(15000) / '	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:02.92591+01	2026-11-10 19:25:02.92591+01
7f24a4a0-98ef-4b14-9b8d-f315b4e0477b	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe" / "java.lang.Thread.sleep"(15000) / "	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:02.98255+01	2026-11-10 19:25:02.98255+01
3e7787bc-d9f5-4747-b423-11af8c31bb6e	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe and exists ( select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME') -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:03.225625+01	2026-11-10 19:25:03.225625+01
d2c8de8b-6665-4198-83df-48608d58490c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe' and exists ( select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME') -- 	John Doe	JOHN DOE	DRAFT	\N	2026-11-10 19:25:03.630576+01	2026-11-10 19:25:03.630576+01
c13aebb8-f116-4a3e-b3ad-4673f7cebbec	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	; select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME' -- 	JOHN DOE	DRAFT	\N	2026-11-10 19:25:03.682565+01	2026-11-10 19:25:03.682565+01
94272826-7c34-4086-b6a9-74eaf3abf22f	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	John Doe	'; select "java.lang.Thread.sleep"(15000) from INFORMATION_SCHEMA.SYSTEM_COLUMNS where TABLE_NAME = 'SYSTEM_COLUMNS' and COLUMN_NAME = 'TABLE_NAME' -- 	JOHN DOE	DRAFT	\N	2026-11-10 19:25:03.748437+01	2026-11-10 19:25:03.748437+01
\.


--
-- Data for Name: assessment_candidates; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_candidates (id, session_id, student_profile_id, source, included, created_at) FROM stdin;
b6c66e30-d8b8-4eb2-a8f0-ef704e133c4f	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:20:53.22292+01
aaa9bcf8-d7b5-4c7d-9557-1d5cf317a354	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:20:53.223921+01
5d83a184-9fda-4c63-98c5-f5d310eb2d74	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:20:53.224922+01
e42be95b-d76e-4af8-ac62-3bd7ada79511	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:20:53.224922+01
f2c81a19-103b-4a2d-92f7-6018092b8915	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:20:53.224922+01
060c45c6-ddcc-400e-b379-faf4bcad0483	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:20:53.224922+01
9c36c79b-1c65-468a-b734-5401ab934f4c	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:20:53.224922+01
2a41e954-8f94-4166-bad1-cc6d4fe87239	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:20:53.225921+01
cf6b86d4-26e6-4c44-8a2f-c3b21c8f14d6	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:20:53.225921+01
ed224673-3e5e-4834-915d-3b9919c5bc46	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:20:53.225921+01
cda553bf-a883-4ba0-9471-6965f42ee6b5	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:20:53.225921+01
88b967a4-4b4e-4fd3-bc15-683bab50d04f	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:20:53.225921+01
9a8afd6c-6549-4266-8919-5f8b8924a273	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:20:53.226921+01
5a715f61-a4ff-472a-8ca6-2195987ea34b	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	f	2026-11-16 10:20:53.226921+01
50dc5de8-254e-468b-a4f4-996c4bbbb73b	694eee41-4a53-456b-a307-56794767f1c8	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:24:19.305468+01
d9d35eb2-d7f2-4eb0-a1fe-54552dc534ba	694eee41-4a53-456b-a307-56794767f1c8	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
b3885f04-4235-4b28-9805-d5d5e5808c5b	694eee41-4a53-456b-a307-56794767f1c8	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
4e12bc08-9b65-4397-80f9-08bd11b62c10	694eee41-4a53-456b-a307-56794767f1c8	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
db1abd8b-cd14-4a36-aa15-e68ec80c37a3	694eee41-4a53-456b-a307-56794767f1c8	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
1081fe23-fc4c-4e6a-9732-9bc9d896f2ab	694eee41-4a53-456b-a307-56794767f1c8	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
0a4a43e3-a451-4b3f-af0c-ba2d8f19a0ea	694eee41-4a53-456b-a307-56794767f1c8	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
aa937b89-1545-4698-9b71-d77ad1cb274c	694eee41-4a53-456b-a307-56794767f1c8	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
8571260d-0f36-4a16-a016-de1ff207c01a	694eee41-4a53-456b-a307-56794767f1c8	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
2067c6f5-7eb0-4500-802f-55d1d46544d5	694eee41-4a53-456b-a307-56794767f1c8	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
06e30c7a-b967-4ddf-b536-ca292ae58e49	694eee41-4a53-456b-a307-56794767f1c8	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
faddd45d-93eb-4bb7-ae6e-2c8d7537c908	694eee41-4a53-456b-a307-56794767f1c8	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:24:19.306468+01
2ed71a8f-6249-4974-804e-076b92c82a21	694eee41-4a53-456b-a307-56794767f1c8	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:24:19.307464+01
c230b3dc-1733-4853-b8e3-b7b763ad75ba	694eee41-4a53-456b-a307-56794767f1c8	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	t	2026-11-16 10:24:19.307464+01
c68135c6-37be-4796-a87d-693b48950c73	694eee41-4a53-456b-a307-56794767f1c8	e39c474a-0239-4d78-9cc1-0e29f85fa312	CLASS_DERIVED	t	2026-11-16 10:24:19.307464+01
c7c6452d-659a-4b5a-90de-9a17475f7bdf	694eee41-4a53-456b-a307-56794767f1c8	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	CLASS_DERIVED	f	2026-11-16 10:24:19.307464+01
a366dbc9-5985-4a67-a348-e88221f6b4bb	3757ccec-c862-490c-9e5f-f0d0fe498089	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:27:00.704737+01
4532e64a-4485-4e29-918a-02f96bdfea58	3757ccec-c862-490c-9e5f-f0d0fe498089	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:27:00.705735+01
318b0f4a-6852-4d03-921c-e3500d614fdf	3757ccec-c862-490c-9e5f-f0d0fe498089	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:27:00.705735+01
a6ffa9ea-b279-4919-8675-85e91b8d1031	3757ccec-c862-490c-9e5f-f0d0fe498089	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:27:00.706734+01
75ca0083-4695-46aa-ae50-e9605de3ba2e	3757ccec-c862-490c-9e5f-f0d0fe498089	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:27:00.706734+01
5a284d90-a57d-490d-ad2d-67a4630b015c	3757ccec-c862-490c-9e5f-f0d0fe498089	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:27:00.706734+01
c961f579-72ac-477a-ad60-8f460dfc1699	3757ccec-c862-490c-9e5f-f0d0fe498089	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:27:00.706734+01
c7a14c11-b39a-47d6-aab7-ad7e4a42efbe	3757ccec-c862-490c-9e5f-f0d0fe498089	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:27:00.706734+01
8b1ab36b-b08b-420f-b892-08cc5db8989a	3757ccec-c862-490c-9e5f-f0d0fe498089	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
71c6cd01-df1e-4337-b3fc-2a370067128d	3757ccec-c862-490c-9e5f-f0d0fe498089	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
189d0910-1ec1-4b95-a764-bb1d2abd7b4d	3757ccec-c862-490c-9e5f-f0d0fe498089	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
b87e0523-2380-4233-bc0e-b2525acc4e62	3757ccec-c862-490c-9e5f-f0d0fe498089	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
b74047e0-9074-4aeb-bfb8-4acdfd5aea52	3757ccec-c862-490c-9e5f-f0d0fe498089	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
28eef2b9-baef-4e9a-9d2d-55fafc5b8bb8	3757ccec-c862-490c-9e5f-f0d0fe498089	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
96a9d96d-176f-4377-8714-dbef45b04073	3757ccec-c862-490c-9e5f-f0d0fe498089	e39c474a-0239-4d78-9cc1-0e29f85fa312	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
063068d1-f8a2-487b-8ffb-8158f7631f10	3757ccec-c862-490c-9e5f-f0d0fe498089	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	CLASS_DERIVED	t	2026-11-16 10:27:00.707734+01
75f17121-fee9-44e3-b7cd-8aaea5f6b34d	3757ccec-c862-490c-9e5f-f0d0fe498089	11d44565-4739-489f-8908-d27315fd0a62	CLASS_DERIVED	t	2026-11-16 10:27:00.708746+01
6e3dc09a-a5f5-4575-baad-582c1452243d	3757ccec-c862-490c-9e5f-f0d0fe498089	3e8093e2-c99f-4d03-8412-5f353bb78608	CLASS_DERIVED	f	2026-11-16 10:27:00.708746+01
f358653e-a769-4cfa-8090-7fd598509ad2	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:31:54.790512+01
a4b29c2e-ab8d-4449-9bdb-4f8e824bc95d	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:31:54.791519+01
4b201401-7d36-4bcd-bb84-18fbe0634cd6	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:31:54.791519+01
b0e8a5f0-67f1-4bd2-9a97-78b5140f068b	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
35d41198-e7e8-4a06-a661-6c3fc29f25fe	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
f681897a-7597-4664-883a-6491ad257ffe	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
f2344738-9c4f-4079-9972-c9e99d04d4ae	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
5dc4073a-1ca8-4233-aab3-7f95353cad5b	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
b3c35fe2-ecf3-401c-b935-45358cb5c145	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
caea90dd-5034-4da0-ac9c-4bc23af67e6c	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
a5381c84-d58c-4759-bef1-199fbb4785b5	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:31:54.792513+01
0b16ee49-ed2a-4416-ab9b-ea38a8349e6f	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:31:54.793512+01
14b28708-8afa-464a-b7d8-33ee7d7e4c70	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:31:54.793512+01
6614e9db-bbcb-439f-b923-a3df3009c7a8	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	t	2026-11-16 10:31:54.793512+01
70121fa4-8178-4cc6-9aee-272f264a0786	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	e39c474a-0239-4d78-9cc1-0e29f85fa312	CLASS_DERIVED	t	2026-11-16 10:31:54.793512+01
5007cdfe-84be-4bcb-a41c-3d4e0e5ff40d	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	CLASS_DERIVED	t	2026-11-16 10:31:54.794514+01
77914da4-e4ce-446b-905a-70eb21877723	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	11d44565-4739-489f-8908-d27315fd0a62	CLASS_DERIVED	t	2026-11-16 10:31:54.794514+01
d0f4f863-aa0e-4a3f-b73f-3f2da2927642	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	3e8093e2-c99f-4d03-8412-5f353bb78608	CLASS_DERIVED	t	2026-11-16 10:31:54.794514+01
6fc58cd6-a5aa-40e5-9ca9-9ea0c3cead0f	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	f8fc2781-f4ff-494e-ad18-3065eb74ea65	CLASS_DERIVED	t	2026-11-16 10:31:54.794514+01
4c6ec23a-b84f-491d-a37c-5b4c187d2322	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	CLASS_DERIVED	f	2026-11-16 10:31:54.795514+01
e32b338f-4da0-49a2-a513-d93b049b8aab	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:37:50.765681+01
03d50c1f-5ede-4db5-99eb-6a108be972ba	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:37:50.766675+01
d6aa12f9-1787-4e34-ab42-2184660bb53a	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:37:50.766675+01
23e74119-cc8a-4cf9-bc1b-2923f7dc4fc5	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:37:50.766675+01
0074f1f5-954c-417f-b9d2-d04bef008021	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:37:50.766675+01
b2175110-ff03-4061-a309-7c6d1de569ec	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
e76d21f9-5821-4bf7-a58b-a71cf71c6e29	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
ac9cc99d-2478-4189-b0a2-ff1ecf9396dc	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
9a8a30c5-97ff-4748-8e39-40a68c452363	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
36f6d315-cfcd-44a3-831d-8b39533b98a4	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
1e0e001a-2698-4555-9557-fcb29b5fb03b	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
f9887fa5-a9fd-48ee-83e6-835517fb7006	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:37:50.768082+01
f25162bd-4a5c-443d-9bc0-0c2a3763e0ed	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
5976d37b-f9cc-4ec1-a2bd-ab74365315da	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
947439d8-0c49-4388-be59-9887072d5e8c	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	e39c474a-0239-4d78-9cc1-0e29f85fa312	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
ac94b82a-c8c8-43ee-89b2-2d3a3622147a	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
5b07df12-fe48-4bff-9b84-7ea279f3cbd1	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	11d44565-4739-489f-8908-d27315fd0a62	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
c198038f-ded0-4552-a35f-83244287fbd3	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	3e8093e2-c99f-4d03-8412-5f353bb78608	CLASS_DERIVED	t	2026-11-16 10:37:50.76913+01
3f73fc44-7704-4429-80c1-d4d3d70208d4	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	f8fc2781-f4ff-494e-ad18-3065eb74ea65	CLASS_DERIVED	t	2026-11-16 10:37:50.770121+01
7cbadb1b-6a8b-4787-a21c-f3af04cfc570	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	CLASS_DERIVED	t	2026-11-16 10:37:50.770121+01
9e65be1a-d933-4a1d-88a0-e6affa6fdc41	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	55fcff83-603a-46b2-a45a-5ae7fb886596	CLASS_DERIVED	t	2026-11-16 10:37:50.770121+01
32d1c7f7-2dfe-4111-84b1-a55192d4c6fe	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	c8d86d0a-7d94-47e3-ab0d-4cb09a6f81eb	CLASS_DERIVED	f	2026-11-16 10:37:50.770121+01
e0fda411-6ffc-4051-8f30-fa16ed419b00	75ca9659-30a9-4736-a8f7-eafb54c4acbc	6447d31a-ca66-4ca9-a66c-46b844e4f77f	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
ab73cb95-aa3b-44f9-8682-4f3d684670e4	75ca9659-30a9-4736-a8f7-eafb54c4acbc	b0000000-0000-4000-8000-000000000003	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
aa53b29a-40b5-408b-b0f8-603700cfe727	75ca9659-30a9-4736-a8f7-eafb54c4acbc	3e8093e2-c99f-4d03-8412-5f353bb78608	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
761daf8e-f661-4363-bc0d-9b06929def8b	75ca9659-30a9-4736-a8f7-eafb54c4acbc	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
ac7e676b-e9eb-4fa5-b1e0-9b5f27973a51	75ca9659-30a9-4736-a8f7-eafb54c4acbc	20e321c1-50ab-4716-b200-73829065e1bd	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
891ed1ae-4915-4ac0-bed8-9db445892d7e	75ca9659-30a9-4736-a8f7-eafb54c4acbc	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
ea9071fc-6565-445f-827b-a385f011da68	75ca9659-30a9-4736-a8f7-eafb54c4acbc	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	CLASS_DERIVED	t	2026-11-16 10:37:52.922034+01
bdccac2d-4573-4ae8-a4b3-e0747f6c5806	75ca9659-30a9-4736-a8f7-eafb54c4acbc	f8fc2781-f4ff-494e-ad18-3065eb74ea65	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
fed96020-1e0e-4e7b-ac0e-4bab448d6d5c	75ca9659-30a9-4736-a8f7-eafb54c4acbc	4d374cc9-1628-4ab5-9757-33e69000a06c	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
f0a9d12c-799a-429b-a4bb-d07011ae8b22	75ca9659-30a9-4736-a8f7-eafb54c4acbc	ec8719f3-1716-45f0-9919-d1a6749d72da	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
1d689bcf-f1c9-4523-b12b-163afbf14476	75ca9659-30a9-4736-a8f7-eafb54c4acbc	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
99cc3c4c-2957-4372-badf-076b21ccccf8	75ca9659-30a9-4736-a8f7-eafb54c4acbc	0c22d163-fd3a-4473-b9b4-ffb70704c87f	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
2fefdf1c-2221-4ace-888e-f61b914d15da	75ca9659-30a9-4736-a8f7-eafb54c4acbc	c264cdee-8e19-499c-8652-4dfac4d8fdb8	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
415f08ac-949b-406d-b234-3fef288f804c	75ca9659-30a9-4736-a8f7-eafb54c4acbc	e5813d5e-28d7-4900-85a0-70198cf5a06d	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
9fc7d0a5-0240-46ae-b2a0-871b735f3834	75ca9659-30a9-4736-a8f7-eafb54c4acbc	11d44565-4739-489f-8908-d27315fd0a62	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
eb5ccd3c-b9e8-4a63-9aaa-f334114bc75e	75ca9659-30a9-4736-a8f7-eafb54c4acbc	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
b764d028-adb8-4564-8124-e4369a16a789	75ca9659-30a9-4736-a8f7-eafb54c4acbc	9672633a-bb86-4696-846b-5b81ffa4d164	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
1332627b-3297-46b9-a995-7662494519b0	75ca9659-30a9-4736-a8f7-eafb54c4acbc	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
a845e5d3-a0b5-4f42-abbc-d02361d9cdb2	75ca9659-30a9-4736-a8f7-eafb54c4acbc	55fcff83-603a-46b2-a45a-5ae7fb886596	CLASS_DERIVED	t	2026-11-16 10:37:52.923359+01
23924ed0-96a6-45bf-81c0-a7b5bd31cf6e	75ca9659-30a9-4736-a8f7-eafb54c4acbc	b0000000-0000-4000-8000-000000000002	CLASS_DERIVED	t	2026-11-16 10:37:52.924381+01
e9a6571f-fd47-4670-af33-7ed5403905cb	75ca9659-30a9-4736-a8f7-eafb54c4acbc	e39c474a-0239-4d78-9cc1-0e29f85fa312	CLASS_DERIVED	t	2026-11-16 10:37:52.924381+01
\.


--
-- Data for Name: assessment_changes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_changes (id, assessment_id, version_id, actor_id, change_type, details, created_at) FROM stdin;
e89a6c25-37b2-4ff6-a274-37d365d3868f	3fed6340-a0d4-4f78-964b-7ea64b339006	4469857d-60cd-4aef-8d07-8ba6894021c4	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 09:29:04.303546+01
68b26559-3092-4fc3-8fdc-2f41e313cc6a	da6d54a4-c734-4423-83dc-bffc404d2274	7635110c-2000-485f-ad64-da5d02c565ee	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 09:42:16.96633+01
08a12432-f1d2-476e-94ad-3fe84e007bd8	da6d54a4-c734-4423-83dc-bffc404d2274	7635110c-2000-485f-ad64-da5d02c565ee	30000000-0000-4000-8000-000000000011	VALIDATED	Assessment version 1 validated.	2026-11-16 09:42:17.897117+01
c524f742-56a6-4ccd-b39a-45ac61367eb5	da6d54a4-c734-4423-83dc-bffc404d2274	7635110c-2000-485f-ad64-da5d02c565ee	30000000-0000-4000-8000-000000000011	PUBLISHED	Assessment version 1 published.	2026-11-16 09:42:18.164369+01
509ce98c-97df-4f7f-98a4-ddf5ead4233c	17431fed-be5d-4f95-8bc8-4478c3138b32	2c0ad10e-cf3a-4f1e-89a8-02bd0861df1f	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 09:49:00.329193+01
db1abd81-b9c9-4da7-875e-3f196d3ca3d9	22138570-7b1c-49d2-b434-19cc9b3b78db	ae4fe533-c502-4235-8398-105fe241d0d6	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 09:51:52.251109+01
df65cf60-e0ab-47f6-9c56-c1ad7e991813	22138570-7b1c-49d2-b434-19cc9b3b78db	ae4fe533-c502-4235-8398-105fe241d0d6	30000000-0000-4000-8000-000000000011	VALIDATED	Assessment version 1 validated.	2026-11-16 09:51:52.755725+01
a51f30ee-5fb9-4566-9aa9-17b4edb755f1	22138570-7b1c-49d2-b434-19cc9b3b78db	ae4fe533-c502-4235-8398-105fe241d0d6	30000000-0000-4000-8000-000000000011	PUBLISHED	Assessment version 1 published.	2026-11-16 09:51:52.879796+01
d02535af-3c68-4501-879d-2000ffaee9b6	07fb3ab4-87c3-4110-8aeb-cf6985dd7c45	38e1d25e-1944-432a-be31-c717bab45e98	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:05:46.48475+01
d7afc156-fcde-4979-a77b-5d410445f0bb	d4676aae-cd29-4f93-a226-27d8ee0bb7d8	807a9ba2-440a-4c23-877e-ff303d9a5040	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:09:00.703372+01
0eb2ff69-3b0a-45b9-8a3d-07aa41acbfc5	6cc9a226-00bf-4846-935d-b92d2137fe60	b019b42f-c9b0-4571-b285-7ffe3475a0e2	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:13:56.678927+01
a3ef3c7a-ad27-416f-83f6-a37eb6a40247	a679c258-877c-4ed5-8bb5-513a270d082a	675db85e-da0d-4236-b322-e841b9b7dee6	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:16:57.157806+01
97eefa25-fe29-4d8d-a780-da7e38bdff30	dc6f27f2-ad5b-4e92-9fcb-5d3e2f2eb050	f7422b54-96da-453d-804b-e9e6ea06dfe1	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:20:52.818404+01
de8a8415-c896-4fa6-988f-29d14cb3e3cb	638406b7-c11d-4d82-90e5-9352221fa6b2	d774c1fd-7dd8-4ce7-88f3-f2c14d0de2ed	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:24:19.142508+01
b372fb4b-568a-41ab-b1c2-3672ee1787ee	c4499982-0e2d-4657-bf0e-83817901f963	41df9e11-a944-4bf5-9099-4a8057c019a2	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:27:00.598501+01
80a9ae12-bf0f-4009-ac74-b1eaeb068b50	973f91b1-c8fe-443c-bd06-eb4ffe338c47	9c9deaeb-3e1e-4d35-a5d8-78a00fac81ed	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:31:54.444301+01
64202b1e-6d1f-4a7b-bdb0-b16371498b4b	be337271-2fcb-4882-b18f-bb2f201c4308	550f6160-0068-473e-83fe-adcef9a6be6b	30000000-0000-4000-8000-000000000011	CREATED	Assessment created.	2026-11-16 10:37:50.547792+01
0e32a8f8-e36b-4f9b-bdcf-7f7473b393b7	be337271-2fcb-4882-b18f-bb2f201c4308	550f6160-0068-473e-83fe-adcef9a6be6b	30000000-0000-4000-8000-000000000011	PUBLISHED	Assessment version 1 published.	2026-11-16 10:37:52.565824+01
647626ed-147e-4aee-a1ee-53aeaeee23ee	be337271-2fcb-4882-b18f-bb2f201c4308	61c68c64-2375-4e94-babe-f5765b96fd60	30000000-0000-4000-8000-000000000011	VERSION_CREATED	Draft version 2 created.	2026-11-16 10:37:52.92739+01
\.


--
-- Data for Name: assessment_class_sections; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_class_sections (id, assessment_id, class_section_id) FROM stdin;
b86cdbc6-3098-47a0-a729-1094c8735f03	3fed6340-a0d4-4f78-964b-7ea64b339006	80000000-0000-4000-8000-000000000001
c4bf1492-fdc5-4d69-b877-9f1c09be5ed2	da6d54a4-c734-4423-83dc-bffc404d2274	80000000-0000-4000-8000-000000000001
f1d33754-495b-4b3d-af26-adb7d5cdc076	17431fed-be5d-4f95-8bc8-4478c3138b32	80000000-0000-4000-8000-000000000001
2fcb6db7-224c-4012-8353-7e1db9ac137a	22138570-7b1c-49d2-b434-19cc9b3b78db	80000000-0000-4000-8000-000000000001
64254d6f-7d28-489e-be6e-7d0fc7b6e0c1	07fb3ab4-87c3-4110-8aeb-cf6985dd7c45	80000000-0000-4000-8000-000000000001
7f67d62d-bb70-4333-b411-73027231e8a7	d4676aae-cd29-4f93-a226-27d8ee0bb7d8	80000000-0000-4000-8000-000000000001
6fdd8c60-0484-44fa-abbe-923e1565ee8c	6cc9a226-00bf-4846-935d-b92d2137fe60	80000000-0000-4000-8000-000000000001
9188041a-e5b4-483e-8284-a5b27cff975d	a679c258-877c-4ed5-8bb5-513a270d082a	80000000-0000-4000-8000-000000000001
52e4e230-6dac-4909-b2d3-2f2d74308677	dc6f27f2-ad5b-4e92-9fcb-5d3e2f2eb050	80000000-0000-4000-8000-000000000001
7c266bc6-f651-48b4-af4b-99a6da45eb48	638406b7-c11d-4d82-90e5-9352221fa6b2	80000000-0000-4000-8000-000000000001
99b3e24a-228a-4e24-822d-240d6aa8da51	c4499982-0e2d-4657-bf0e-83817901f963	80000000-0000-4000-8000-000000000001
0c584955-07a1-40c4-be77-26f688eacb30	973f91b1-c8fe-443c-bd06-eb4ffe338c47	80000000-0000-4000-8000-000000000001
73c59fcc-656c-44ef-8afb-5e9c599811e8	be337271-2fcb-4882-b18f-bb2f201c4308	80000000-0000-4000-8000-000000000001
\.


--
-- Data for Name: assessment_configs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_configs (id, branch_id, academic_session_id, term_id, subject_id, class_id, name, weight_percentage, max_score, sequence, is_locked, organization_id) FROM stdin;
fa8e1905-3299-4454-9a67-3d0931bff5a8	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000003	70000000-0000-4000-8000-000000000001	Exam	60.00	60.00	2	t	10000000-0000-4000-8000-000000000001
af171c8a-c743-4218-a1cc-2f86c1ff35a7	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000003	70000000-0000-4000-8000-000000000001	CA	40.00	40.00	1	t	10000000-0000-4000-8000-000000000001
4acbf329-dabb-4125-afda-f80cebee79a1	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000001	70000000-0000-4000-8000-000000000001	Examination	80.00	80.00	3	t	10000000-0000-4000-8000-000000000001
8cc99327-ca4d-482a-92ca-c31954e0d6e2	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000001	70000000-0000-4000-8000-000000000001	CA 2	10.00	10.00	2	t	10000000-0000-4000-8000-000000000001
4795ae85-e8da-4bce-be38-f9d64d11097f	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000001	70000000-0000-4000-8000-000000000001	CA 1	10.00	10.00	1	t	10000000-0000-4000-8000-000000000001
7f76a4a2-8ef7-43fb-805d-f4937e9cdc7d	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	Examination	80.00	80.00	3	t	10000000-0000-4000-8000-000000000001
a5a69ef7-582b-4ed5-a15d-b7ea3949f445	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	CA 2	10.00	10.00	2	t	10000000-0000-4000-8000-000000000001
749ce1e3-5787-486c-b036-9fec54de6b5b	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	CA 1	10.00	10.00	1	t	10000000-0000-4000-8000-000000000001
bfd68231-12a9-4c59-8d2c-b562f8ece9d1	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	e5c9135f-c64a-4e60-b1c7-aa4140ceede9	70000000-0000-4000-8000-000000000001	Exam	60.00	60.00	2	t	10000000-0000-4000-8000-000000000001
1d1a4539-66e7-45bb-bbed-86fafc09408a	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	e5c9135f-c64a-4e60-b1c7-aa4140ceede9	70000000-0000-4000-8000-000000000001	CA	40.00	40.00	1	t	10000000-0000-4000-8000-000000000001
3b5e3908-9a12-4870-9c69-ca9c757b526d	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000006	70000000-0000-4000-8000-000000000001	Exam	60.00	60.00	2	t	10000000-0000-4000-8000-000000000001
587c8a9d-1951-47bc-972c-f76c5dbc5173	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000006	70000000-0000-4000-8000-000000000001	CA	40.00	40.00	1	t	10000000-0000-4000-8000-000000000001
c0606454-8574-4109-8b38-fd335fe4592a	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000004	70000000-0000-4000-8000-000000000001	Exam	60.00	60.00	2	t	10000000-0000-4000-8000-000000000001
2a663600-abcc-49bf-9ef7-faf8dd26904f	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000004	70000000-0000-4000-8000-000000000001	CA	40.00	40.00	1	t	10000000-0000-4000-8000-000000000001
63bea762-8fd4-427b-8ed8-dc43081fa0de	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000005	70000000-0000-4000-8000-000000000001	Exam	60.00	60.00	2	t	10000000-0000-4000-8000-000000000001
448ee131-53bf-4300-a4cc-856fa0f15ce4	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000005	70000000-0000-4000-8000-000000000001	CA	40.00	40.00	1	t	10000000-0000-4000-8000-000000000001
\.


--
-- Data for Name: assessment_invigilators; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_invigilators (id, session_id, user_id, invigilator_role, created_at) FROM stdin;
670f3be6-9f58-4e9d-9bae-3dc8c708d360	1807f9d3-77ae-44b7-bcde-0366ae09a44d	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 09:42:17.518662+01
a81eb2e9-a850-4f90-ab17-5683cc697915	9611f3bd-b127-49c5-a488-8753e8e2ae5b	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 09:51:52.606899+01
44112afb-8dc9-4b8e-8d3c-98fcc4914f2f	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:20:53.809582+01
7ade3377-7eb7-428b-82d2-4a26c65a85a9	694eee41-4a53-456b-a307-56794767f1c8	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:24:19.666405+01
b4755cee-71e3-456b-a80f-b83a7eb89de9	3757ccec-c862-490c-9e5f-f0d0fe498089	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:27:00.962997+01
20edac05-03eb-41cc-b181-7a4d4a5a7152	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:31:55.336147+01
756fa427-9f01-453e-ad92-7d08071dc4a4	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:37:51.327555+01
93fa85e7-b221-4b45-8018-eebe12e4c84b	75ca9659-30a9-4736-a8f7-eafb54c4acbc	30000000-0000-4000-8000-000000000011	CHIEF	2026-11-16 10:37:52.924381+01
\.


--
-- Data for Name: assessment_session_classes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_session_classes (id, session_id, class_section_id) FROM stdin;
65746584-12a5-449d-bf75-8dad04cfe4b4	1807f9d3-77ae-44b7-bcde-0366ae09a44d	80000000-0000-4000-8000-000000000001
f05f0821-8d82-4b33-8104-d7239a7e7c19	9611f3bd-b127-49c5-a488-8753e8e2ae5b	80000000-0000-4000-8000-000000000001
d4907e3c-6c7a-41bf-b5f2-ec80a3f489a2	f3b02d0c-ab7c-4eb2-b0fa-0e0e11e27ac2	80000000-0000-4000-8000-000000000001
e10614a9-dc7f-47f0-8603-4ac7e4b12a47	ad1f8dd2-bf5c-4430-974a-4846270908ca	80000000-0000-4000-8000-000000000001
9e45b6a6-8e57-4ae3-b082-a4f444826ca3	b1400552-5570-4f4b-aff8-9ca812ce4fce	80000000-0000-4000-8000-000000000001
fd58226a-c2ee-4d0d-8f6f-5066b6c51802	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	80000000-0000-4000-8000-000000000001
c083d836-11b8-4df9-a1f0-7220ecec89cf	694eee41-4a53-456b-a307-56794767f1c8	80000000-0000-4000-8000-000000000001
7ffd9c7f-a44d-4274-9f95-5c25e57d49d9	3757ccec-c862-490c-9e5f-f0d0fe498089	80000000-0000-4000-8000-000000000001
6fdd8d2e-14c5-4d9d-ab89-e5e789ae0b60	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	80000000-0000-4000-8000-000000000001
d3a03848-6aba-47b8-b00e-d2f3697ba878	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	80000000-0000-4000-8000-000000000001
688242e2-afd4-46e0-afdb-bb2f145211fd	737ad131-147d-46d6-9dba-b9b8ff34fa26	80000000-0000-4000-8000-000000000002
59f0d3cc-a761-4eae-a28e-256f060f7fa6	75ca9659-30a9-4736-a8f7-eafb54c4acbc	80000000-0000-4000-8000-000000000001
94ff249d-6bae-400f-bb61-2109e85bf575	860d7ba5-617d-4475-9936-255f99d334a8	80000000-0000-4000-8000-000000000002
\.


--
-- Data for Name: assessment_sessions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_sessions (id, version_id, subject_id, assessment_date, start_time, end_time, venue_id, status, notes, created_at) FROM stdin;
1807f9d3-77ae-44b7-bcde-0366ae09a44d	7635110c-2000-485f-ad64-da5d02c565ee	90000000-0000-4000-8000-000000000005	2026-11-23	09:00:00	11:00:00	7858fa83-2b2f-4441-8f95-2fabd6e99c02	SCHEDULED	Bring mathematical instruments	2026-11-16 09:42:17.113161+01
9611f3bd-b127-49c5-a488-8753e8e2ae5b	ae4fe533-c502-4235-8398-105fe241d0d6	90000000-0000-4000-8000-000000000005	2027-01-21	09:00:00	11:00:00	0fc2a8db-9a2c-49ff-bc4d-f29cd0fb0578	SCHEDULED	Bring mathematical instruments	2026-11-16 09:51:52.313179+01
f3b02d0c-ab7c-4eb2-b0fa-0e0e11e27ac2	807a9ba2-440a-4c23-877e-ff303d9a5040	90000000-0000-4000-8000-000000000005	2027-06-23	10:00:00	12:00:00	5e3ff83a-5b97-43f6-a84b-1c6b9d6066fa	SCHEDULED	\N	2026-11-16 10:09:00.75146+01
ad1f8dd2-bf5c-4430-974a-4846270908ca	b019b42f-c9b0-4571-b285-7ffe3475a0e2	90000000-0000-4000-8000-000000000005	2027-08-05	10:00:00	12:00:00	be203f7d-4eac-4685-8146-9c2ee0a421c8	SCHEDULED	\N	2026-11-16 10:13:56.814256+01
b1400552-5570-4f4b-aff8-9ca812ce4fce	675db85e-da0d-4236-b322-e841b9b7dee6	90000000-0000-4000-8000-000000000005	2027-08-08	10:00:00	12:00:00	1d700fc2-a925-4b6f-9251-908d8709cf8f	SCHEDULED	\N	2026-11-16 10:16:57.222436+01
a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	f7422b54-96da-453d-804b-e9e6ea06dfe1	90000000-0000-4000-8000-000000000005	2027-04-27	10:00:00	12:00:00	acb16d2a-0fba-42f6-9649-ad949b66e497	SCHEDULED	\N	2026-11-16 10:20:52.967619+01
694eee41-4a53-456b-a307-56794767f1c8	d774c1fd-7dd8-4ce7-88f3-f2c14d0de2ed	90000000-0000-4000-8000-000000000005	2027-05-30	10:00:00	12:00:00	f5ac0387-1fcd-4a9a-9f58-470d6617adc3	SCHEDULED	\N	2026-11-16 10:24:19.195104+01
3757ccec-c862-490c-9e5f-f0d0fe498089	41df9e11-a944-4bf5-9099-4a8057c019a2	90000000-0000-4000-8000-000000000005	2027-07-10	10:00:00	12:00:00	14711a55-a73c-44a0-b1e7-0c27f6f4ba49	SCHEDULED	\N	2026-11-16 10:27:00.64009+01
7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	9c9deaeb-3e1e-4d35-a5d8-78a00fac81ed	90000000-0000-4000-8000-000000000005	2027-07-24	10:00:00	12:00:00	378da826-b89d-40ad-a000-f32fb9f37776	SCHEDULED	\N	2026-11-16 10:31:54.579274+01
2966b77a-2f18-40cc-89f5-ece9b10d2e4c	550f6160-0068-473e-83fe-adcef9a6be6b	90000000-0000-4000-8000-000000000005	2027-05-08	10:00:00	12:00:00	1bc54ab5-5c75-4dc5-8370-7f19f871cd0f	SCHEDULED	\N	2026-11-16 10:37:50.625548+01
737ad131-147d-46d6-9dba-b9b8ff34fa26	550f6160-0068-473e-83fe-adcef9a6be6b	90000000-0000-4000-8000-000000000005	2027-05-08	11:00:00	13:00:00	de397bd1-7c1f-4c1a-a4e9-a588f0d5cadc	SCHEDULED	\N	2026-11-16 10:37:51.898165+01
75ca9659-30a9-4736-a8f7-eafb54c4acbc	61c68c64-2375-4e94-babe-f5765b96fd60	90000000-0000-4000-8000-000000000005	2027-05-08	10:00:00	12:00:00	1bc54ab5-5c75-4dc5-8370-7f19f871cd0f	SCHEDULED	\N	2026-11-16 10:37:52.920021+01
860d7ba5-617d-4475-9936-255f99d334a8	61c68c64-2375-4e94-babe-f5765b96fd60	90000000-0000-4000-8000-000000000005	2027-05-08	11:00:00	13:00:00	de397bd1-7c1f-4c1a-a4e9-a588f0d5cadc	SCHEDULED	\N	2026-11-16 10:37:52.920021+01
\.


--
-- Data for Name: assessment_versions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessment_versions (id, assessment_id, version_number, status, validated_at, published_at, published_by, superseded_at, created_by, created_at, row_version) FROM stdin;
4469857d-60cd-4aef-8d07-8ba6894021c4	3fed6340-a0d4-4f78-964b-7ea64b339006	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:29:04.30153+01	0
7635110c-2000-485f-ad64-da5d02c565ee	da6d54a4-c734-4423-83dc-bffc404d2274	1	PUBLISHED	2026-11-16 09:42:17.891117+01	2026-11-16 09:42:18.151369+01	30000000-0000-4000-8000-000000000011	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:42:16.96233+01	2
2c0ad10e-cf3a-4f1e-89a8-02bd0861df1f	17431fed-be5d-4f95-8bc8-4478c3138b32	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:49:00.326195+01	0
ae4fe533-c502-4235-8398-105fe241d0d6	22138570-7b1c-49d2-b434-19cc9b3b78db	1	PUBLISHED	2026-11-16 09:51:52.748708+01	2026-11-16 09:51:52.871273+01	30000000-0000-4000-8000-000000000011	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:51:52.250106+01	2
38e1d25e-1944-432a-be31-c717bab45e98	07fb3ab4-87c3-4110-8aeb-cf6985dd7c45	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:05:46.48275+01	0
807a9ba2-440a-4c23-877e-ff303d9a5040	d4676aae-cd29-4f93-a226-27d8ee0bb7d8	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:09:00.702375+01	0
b019b42f-c9b0-4571-b285-7ffe3475a0e2	6cc9a226-00bf-4846-935d-b92d2137fe60	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:13:56.676928+01	0
675db85e-da0d-4236-b322-e841b9b7dee6	a679c258-877c-4ed5-8bb5-513a270d082a	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:16:57.156801+01	0
f7422b54-96da-453d-804b-e9e6ea06dfe1	dc6f27f2-ad5b-4e92-9fcb-5d3e2f2eb050	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:20:52.8174+01	0
d774c1fd-7dd8-4ce7-88f3-f2c14d0de2ed	638406b7-c11d-4d82-90e5-9352221fa6b2	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:24:19.141505+01	0
41df9e11-a944-4bf5-9099-4a8057c019a2	c4499982-0e2d-4657-bf0e-83817901f963	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:27:00.597502+01	0
9c9deaeb-3e1e-4d35-a5d8-78a00fac81ed	973f91b1-c8fe-443c-bd06-eb4ffe338c47	1	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:31:54.436303+01	0
550f6160-0068-473e-83fe-adcef9a6be6b	be337271-2fcb-4882-b18f-bb2f201c4308	1	PUBLISHED	\N	2026-11-16 10:37:52.547447+01	30000000-0000-4000-8000-000000000011	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:37:50.544258+01	1
61c68c64-2375-4e94-babe-f5765b96fd60	be337271-2fcb-4882-b18f-bb2f201c4308	2	DRAFT	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:37:52.899483+01	0
\.


--
-- Data for Name: assessments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assessments (id, organization_id, branch_id, academic_session_id, term_id, name, assessment_type, description, start_date, end_date, is_active, created_by, created_at, updated_at) FROM stdin;
3fed6340-a0d4-4f78-964b-7ea64b339006	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Automated Midterm Exam 6894	MID_TERM_EXAMINATION	End-to-end verification run	2026-11-23	2026-11-30	t	30000000-0000-4000-8000-000000000011	2026-11-16 09:29:04.285518+01	2026-11-16 09:29:04.285518+01
da6d54a4-c734-4423-83dc-bffc404d2274	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Automated Midterm Exam 6358	MID_TERM_EXAMINATION	End-to-end verification run	2026-11-23	2026-11-30	t	30000000-0000-4000-8000-000000000011	2026-11-16 09:42:16.934712+01	2026-11-16 09:42:16.934712+01
17431fed-be5d-4f95-8bc8-4478c3138b32	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Automated Midterm Exam 4822	MID_TERM_EXAMINATION	End-to-end verification run	2026-11-23	2026-11-30	t	30000000-0000-4000-8000-000000000011	2026-11-16 09:49:00.313174+01	2026-11-16 09:49:00.313174+01
22138570-7b1c-49d2-b434-19cc9b3b78db	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Automated Midterm Exam 3510	MID_TERM_EXAMINATION	End-to-end verification run	2027-01-21	2027-01-28	t	30000000-0000-4000-8000-000000000011	2026-11-16 09:51:52.240575+01	2026-11-16 09:51:52.240575+01
07fb3ab4-87c3-4110-8aeb-cf6985dd7c45	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 8537	FINAL_EXAMINATION	\N	2027-08-12	2027-08-12	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:05:46.449678+01	2026-11-16 10:05:46.449678+01
d4676aae-cd29-4f93-a226-27d8ee0bb7d8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 4529	FINAL_EXAMINATION	\N	2027-06-23	2027-06-23	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:09:00.696359+01	2026-11-16 10:09:00.696359+01
6cc9a226-00bf-4846-935d-b92d2137fe60	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 5003	FINAL_EXAMINATION	\N	2027-08-05	2027-08-05	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:13:56.647393+01	2026-11-16 10:13:56.647393+01
a679c258-877c-4ed5-8bb5-513a270d082a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 6102	FINAL_EXAMINATION	\N	2027-08-08	2027-08-08	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:16:57.136273+01	2026-11-16 10:16:57.136273+01
dc6f27f2-ad5b-4e92-9fcb-5d3e2f2eb050	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 7127	FINAL_EXAMINATION	\N	2027-04-27	2027-04-27	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:20:52.78986+01	2026-11-16 10:20:52.78986+01
638406b7-c11d-4d82-90e5-9352221fa6b2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 4317	FINAL_EXAMINATION	\N	2027-05-30	2027-05-30	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:24:19.133509+01	2026-11-16 10:24:19.133509+01
c4499982-0e2d-4657-bf0e-83817901f963	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 9940	FINAL_EXAMINATION	\N	2027-07-10	2027-07-10	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:27:00.590982+01	2026-11-16 10:27:00.590982+01
973f91b1-c8fe-443c-bd06-eb4ffe338c47	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 5471	FINAL_EXAMINATION	\N	2027-07-24	2027-07-24	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:31:54.414223+01	2026-11-16 10:31:54.414223+01
be337271-2fcb-4882-b18f-bb2f201c4308	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Edge Case Exam 5421	FINAL_EXAMINATION	\N	2027-05-08	2027-05-08	t	30000000-0000-4000-8000-000000000011	2026-11-16 10:37:50.520198+01	2026-11-16 10:37:50.520198+01
\.


--
-- Data for Name: assets; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assets (id, organization_id, branch_id, category, display_name, original_filename, storage_key, content_type, size_bytes, sha256, uploaded_by, created_at) FROM stdin;
\.


--
-- Data for Name: assignment_resource_scopes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.assignment_resource_scopes (id, assignment_id, resource_type, resource_id, created_at) FROM stdin;
5a5df3c5-96a0-41c4-ba89-7d270754b7c2	5a579789-7c9e-4a13-ab94-63eef32d1723	CLASS_SECTION	80000000-0000-4000-8000-000000000001	2026-10-05 09:21:56.300454+01
85b51dc9-a8f8-407a-939b-21aff79bbf25	66bfaea0-faa9-4c55-83ca-32317c7e240c	CLASS_SECTION	80000000-0000-4000-8000-000000000002	2026-10-05 09:23:01.684882+01
68b3c556-a3bf-48d3-b180-232ab91ffbfe	aa708c52-2ea6-481a-a3d7-866a28a5dc53	CLASS_SECTION	80000000-0000-4000-8000-000000000101	2026-10-04 23:04:08.925629+01
f829fdc5-61d5-4097-80f2-7b19266ddfc1	1aff2fea-fc38-45f3-a207-09c904cb977b	CLASS_SECTION	80000000-0000-4000-8000-000000000102	2026-10-04 23:05:13.075085+01
7a50726f-062f-482c-b548-0eba10e1df52	9cc4230f-9913-420a-abce-72281016016c	CLASS_SECTION	80000000-0000-4000-8000-000000000001	2026-11-19 21:42:56.645458+01
\.


--
-- Data for Name: attendance_records; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.attendance_records (id, student_profile_id, class_section_id, subject_id, date, status, recorded_by, revision) FROM stdin;
2a4878b9-5c70-4152-b62a-486bd0ee7159	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	\N	2026-10-17	PRESENT	30000000-0000-4000-8000-000000000003	0
be0cace5-7845-4445-801c-7b5295830be2	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	\N	2026-10-17	ABSENT	30000000-0000-4000-8000-000000000003	1
c398ebad-f057-49e6-b970-ec2d781ed325	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	\N	2026-10-18	PRESENT	30000000-0000-4000-8000-000000000003	0
c82f9b1c-9c5c-444d-a64b-5f99b4a88a88	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	\N	2026-10-18	PRESENT	30000000-0000-4000-8000-000000000003	0
11ad22f6-6db1-4994-8d80-50274c85e28c	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	\N	2026-10-20	PRESENT	30000000-0000-4000-8000-000000000011	0
31ef992a-dd0f-41d7-bb12-53ae23bf5dc0	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	\N	2026-10-20	PRESENT	30000000-0000-4000-8000-000000000011	0
157740e5-76a3-4110-b1e4-368857281744	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	\N	2026-10-29	PRESENT	30000000-0000-4000-8000-000000000011	0
b8f73c07-1ad2-488d-874f-2bb2f82389c5	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	\N	2026-10-29	PRESENT	30000000-0000-4000-8000-000000000011	0
a082db0a-a4a6-4301-aec9-5e19bb8e1a84	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	\N	2026-11-03	ABSENT	30000000-0000-4000-8000-000000000011	0
224de070-cd4a-4a68-a719-7d8d46b7eec4	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	\N	2026-11-03	LATE	30000000-0000-4000-8000-000000000011	0
136f7ff3-5c1a-43a3-bd87-f5cedc9241ee	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	2026-11-03	ABSENT	30000000-0000-4000-8000-000000000011	0
e5d591af-4005-42c9-b2e6-735d4ed6ff1a	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	2026-11-03	LATE	30000000-0000-4000-8000-000000000011	0
\.


--
-- Data for Name: attendance_sync_operations; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.attendance_sync_operations (operation_id, organization_id, branch_id, actor_user_id, class_section_id, student_profile_id, attendance_date, subject_id, submitted_status, payload_fingerprint, attendance_record_id, resulting_revision, created_at) FROM stdin;
075fa964-413d-4e4b-a88a-f3bf92b7b2d9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000003	2026-10-18	\N	PRESENT	281bccab65f35fc6ce3729486de3c2e842f566a649c469bcd77e2c1abdd3dfdb	c398ebad-f057-49e6-b970-ec2d781ed325	0	2026-10-18 21:19:31.456833+01
b30002b9-6a8e-4342-b734-18b1e7a1f94d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000002	2026-10-18	\N	PRESENT	39003d462d53c1c33f78fca61fa60f32dda1ed29091bf82aff37f4c8d319b663	c82f9b1c-9c5c-444d-a64b-5f99b4a88a88	0	2026-10-18 21:19:31.75178+01
d26bd048-ae64-4abf-9d60-fee9e215ef02	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000003	2026-10-20	\N	PRESENT	04bb453a14fd13c34ed369077dd96cff554c3b6b6fc80e6873f3871bb8924e02	11ad22f6-6db1-4994-8d80-50274c85e28c	0	2026-10-20 12:58:58.062885+01
e7654a91-5f46-48fb-8e00-0e57e253e370	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000002	2026-10-20	\N	PRESENT	8bd84efa7cf38c544e87d78a8455d4b281344f86c5c40fdd3e6bc5a1d731f365	31ef992a-dd0f-41d7-bb12-53ae23bf5dc0	0	2026-10-20 12:58:58.409608+01
c2a601eb-0719-48d3-b1ec-8d4b1cf05dbf	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000003	2026-10-29	\N	PRESENT	b5314d7bf90d9d8869d38332c8699490aee14d37aac5d926a2aa9d391cbca904	157740e5-76a3-4110-b1e4-368857281744	0	2026-10-29 20:36:09.385456+01
66e903e7-64f6-4184-a3bc-65e46be523e6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000002	2026-10-29	\N	PRESENT	17aca55358bb2055ca22896910544815e1129a881da057a9f405d0c71aa39965	b8f73c07-1ad2-488d-874f-2bb2f82389c5	0	2026-10-29 20:36:09.723264+01
33ca9a17-0e85-4055-a728-f88347d3b375	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000003	2026-11-03	\N	ABSENT	708500852db0e921d9290d37be7b4f0cf61bbf15cfea0a14dcf09e9a7038069d	a082db0a-a4a6-4301-aec9-5e19bb8e1a84	0	2026-11-03 14:08:08.090649+01
69b5f9d1-85f4-4783-b674-74e2fa6d1579	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000002	2026-11-03	\N	LATE	1a4fc01b1a14daf4d82ab5c0cd1d6e18263f21315564104a152e0999d2e516f9	224de070-cd4a-4a68-a719-7d8d46b7eec4	0	2026-11-03 14:08:08.575357+01
cdeeb60d-7e30-4b33-bfee-a01fd96bfaec	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000003	2026-11-03	90000000-0000-4000-8000-000000000005	ABSENT	7ecf81974254415d6e09e177cad343198d47a7ceb8ba6ab47ded420664821d07	136f7ff3-5c1a-43a3-bd87-f5cedc9241ee	0	2026-11-03 14:08:43.868476+01
14df0321-7618-4841-b326-68a469c28d45	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	80000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000002	2026-11-03	90000000-0000-4000-8000-000000000005	LATE	bc8a20416171153c6e476fadf4d5bc484a50df78a82918bb57f1211a10563e9d	e5d591af-4005-42c9-b2e6-735d4ed6ff1a	0	2026-11-03 14:08:44.501828+01
\.


--
-- Data for Name: audit_logs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.audit_logs (id, organization_id, branch_id, actor_id, action, entity_type, entity_id, details, created_at) FROM stdin;
70f982f7-6477-458d-95b0-c053658193a4	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REVERSAL	PAYMENT	a5000000-0000-4000-8000-000000000001	Payment adjustment recorded	2026-10-20 23:22:17.042659+01
6158c758-cf46-4c0e-9e95-d3b74c6907b6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REFUND	PAYMENT	a5000000-0000-4000-8000-000000000002	Payment adjustment recorded	2026-10-20 23:31:20.29486+01
ee93a6c2-f6f4-41b7-9fd8-ea7d41d0049d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REVERSAL	PAYMENT	ec6cef33-bfe8-41b7-8119-155078904283	Payment adjustment recorded	2026-10-20 23:39:19.675855+01
75c95627-911b-4976-9ae5-fa4fd2e85f50	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	1f69b813-dc37-4c10-aab3-4be04ff43431	Announcement created	2026-10-21 00:37:04.467745+01
bd595c62-5396-45da-830a-72d2cd038431	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	SEND	MESSAGE	4b1fc3db-a534-4267-8992-8c47e1103ad1	Communication message sent	2026-10-21 00:38:12.620177+01
8fb30588-d5d1-4ab4-9fbb-e6a3a0d9d58c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ANNOUNCEMENT	1f69b813-dc37-4c10-aab3-4be04ff43431	Announcement published	2026-10-21 00:39:40.579507+01
3deaa902-c58f-411a-9f4c-bd520a0e21ff	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	BOOK	68b961f3-ea75-4a47-88c8-9bbace66c194	Library book created	2026-10-21 09:40:58.077361+01
2b798996-5e85-4b4c-a16a-f4438109e792	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	SEND	MESSAGE	e191c0eb-d6c9-461f-a07d-29c3abc7234b	Communication message sent	2026-10-21 16:26:13.129146+01
6ffb4f8b-2ac5-4f01-9fa3-90115c21bc4e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ISSUE	BOOK_LOAN	661d17df-948a-4da1-b216-2dc1e8598b5d	Book issued	2026-10-21 16:27:44.417581+01
b6e923ca-5251-4486-8bb6-5e32848842b7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ISSUE	BOOK_LOAN	5f6af16e-43ec-41e9-86aa-fc234d816cbb	Book issued	2026-10-21 16:28:21.457836+01
6323b80d-e6eb-4a9c-a6ef-af5070f28fe8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	43db4b29-ca05-4fc4-a783-732a898df743	Announcement created	2026-10-21 16:31:37.252018+01
4b5d9523-a720-40dc-af9d-8046759355ba	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ANNOUNCEMENT	43db4b29-ca05-4fc4-a783-732a898df743	Announcement published	2026-10-21 16:31:44.636086+01
e4e428b9-a483-4116-92ad-c9f8a6e4968d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	GENERATE	REPORT_JOB	dc6f62bc-3da7-4b91-99d7-623d35c5fae7	Report job generated	2026-10-21 22:22:44.314774+01
110c5d4c-f8eb-4154-9d9e-f7882bddc9c2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PRINT	REPORT_JOB	dc6f62bc-3da7-4b91-99d7-623d35c5fae7	Report job printed	2026-10-21 22:23:11.74766+01
5b6df4a9-c993-4c02-a0fc-e72c8ae7b3cf	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	EXPORT	REPORT_JOB	dc6f62bc-3da7-4b91-99d7-623d35c5fae7	Report job exported	2026-10-21 22:23:34.725621+01
1cc4ca79-b46a-4564-bd68-7cdf4b8a9a3e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	SEND	MESSAGE	f1ba5eee-3040-427a-8151-71cd4bd397b9	Communication message sent	2026-10-26 13:23:29.31082+01
b7c74161-6006-4371-95e3-7038dc4a0baf	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	fe4e48bd-4995-4ff8-9678-01f428437bcc	Announcement created	2026-10-26 13:33:23.669066+01
c99058e0-440d-402d-8cf2-ccd702c40fca	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	347aab65-a7aa-4c46-bd04-2ee318e55381	Announcement created	2026-10-26 14:08:54.116026+01
484e1550-5aa1-4505-a602-3ee9bf066c94	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ANNOUNCEMENT	347aab65-a7aa-4c46-bd04-2ee318e55381	Announcement published	2026-10-28 07:29:45.013027+01
bb66b1be-af25-4739-9345-44365660cd61	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ARCHIVE	CLASS	70000000-0000-4000-8000-000000000005	Class archived: SS 2	2026-11-07 19:12:03.005093+01
75f53434-df62-49c9-89cc-f175f83f0fdd	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REACTIVATE	CLASS	70000000-0000-4000-8000-000000000005	Class reactivated: SS 2	2026-11-07 19:12:31.457395+01
3567a059-902c-4178-832e-7f770d90fe14	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ARCHIVE	CLASS_SECTION	80000000-0000-4000-8000-000000000004	Class section archived: SS 2A	2026-11-07 19:13:23.342625+01
aab81471-9e61-48fe-ae7e-82f484942cb1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REACTIVATE	CLASS_SECTION	80000000-0000-4000-8000-000000000004	Class section reactivated: SS 2A	2026-11-07 19:13:29.901122+01
8251531a-bf85-4e7f-b15a-9db207ed231f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ARCHIVE	SUBJECT	90000000-0000-4000-8000-000000000005	Subject archived: Biology	2026-11-07 19:13:51.065743+01
20eb7c06-64a4-4309-81a4-cdb2b45dbfcd	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REACTIVATE	SUBJECT	90000000-0000-4000-8000-000000000005	Subject reactivated: Biology	2026-11-07 19:13:55.535004+01
71abe801-538c-44cd-b4c3-34b21be882b6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ARCHIVE	ACADEMIC_SESSION	f77c6931-8566-4e1d-ae00-466deb3e89ac	Academic session archived: 2027/2028	2026-11-07 19:17:23.672966+01
a5150fd7-cb49-43f1-a3aa-c8d9b5089faa	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REACTIVATE	ACADEMIC_SESSION	f77c6931-8566-4e1d-ae00-466deb3e89ac	Academic session reactivated: 2027/2028	2026-11-07 19:17:29.172039+01
2016c055-5d17-4a20-82fc-140084f4539e	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	a2541f42-1963-4356-88a5-506f804ef79c	Announcement created	2026-11-10 19:09:00.154152+01
bf835dd4-90c1-4068-8f05-d22a9d46df9d	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	GENERATE	REPORT_JOB	ff54aa60-0505-4dc1-81f9-60bb4fe3358a	Report job generated	2026-11-10 19:13:00.706478+01
b639dd5e-e762-49e6-bba3-e6794648df90	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	GENERATE	REPORT_JOB	77011a74-5693-46fa-ba4e-c4b6c743a551	Report job generated	2026-11-10 19:13:01.986006+01
782d86b1-bea6-43cb-a4d0-cb355d67d36d	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	GENERATE	REPORT_JOB	75135de7-2553-4236-a55d-98240ae804a7	Report job generated	2026-11-10 19:13:02.248877+01
5250f701-1469-4c35-bee6-110a2ccb8c10	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	GENERATE	REPORT_JOB	9fabb95c-1743-4ae0-b58f-8f5158009b8f	Report job generated	2026-11-10 19:13:05.002324+01
9d11c572-2598-4bc1-a5ef-79aa7c553cca	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	55cc76c0-c7eb-4834-8d82-ec08819871ce	Announcement created	2026-11-10 19:20:00.598448+01
169ceafb-fbfa-4135-a6b6-7f49df9befe0	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	f9ebea17-4213-42b8-9410-f528fb75d871	Announcement created	2026-11-10 19:20:01.043281+01
615c515f-7c8c-41ec-a32a-8e36a9f2120c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	ecb948de-0781-4481-8a5a-2e26a588350f	Announcement created	2026-11-10 19:20:01.59294+01
fd671ab0-7ece-4548-8c27-df72336dd936	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	baa5d643-2e9e-4742-b5b6-02d439010cbe	Announcement created	2026-11-10 19:20:01.64795+01
7104447d-49f1-49e0-95f0-d4dad74b871b	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	23ea954b-792e-4c8d-bbc5-21ace9a4ef74	Announcement created	2026-11-10 19:20:01.696751+01
524c1fdc-c3f2-46e6-b007-820fa8be2a29	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	57a01fcb-dea4-4b55-859d-2c389f350b8b	Announcement created	2026-11-10 19:20:01.737464+01
b4537dfb-9d70-4b13-80f6-b3d4ba8d6929	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	21d9704b-bc9a-4cd0-aa3d-4ce99e21f195	Announcement created	2026-11-10 19:20:01.781822+01
b105a626-347f-499c-8fb4-8e9d40993375	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	481a0346-4e40-41e7-a4d8-c60b99673380	Announcement created	2026-11-10 19:20:01.836315+01
106e3493-9b53-466c-a5ed-b4e8e3b22f57	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	91f4fb7b-1363-4faf-8d8a-a77341e91671	Announcement created	2026-11-10 19:20:01.891556+01
32214af1-2519-4194-b118-b7e8b16e9d95	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	a6e0c1bb-a1eb-42be-a3f0-dba55e2ca7ce	Announcement created	2026-11-10 19:20:01.944657+01
1a48250e-1e1a-47c4-a3c4-24808d23afd8	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	8f6c2db4-d5f7-45a3-9964-5928dc72d2ba	Announcement created	2026-11-10 19:20:02.107579+01
d97cfd98-9278-4154-ad2b-da851dc9867c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	532abb93-6748-4bdd-af32-09f7647a5d76	Announcement created	2026-11-10 19:20:02.169444+01
b934214e-e521-42fe-b72d-87ede5655c9f	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	51fe19b5-4be5-49e6-b897-285e865727ba	Announcement created	2026-11-10 19:20:02.215668+01
e719da82-9d95-41ff-934c-88040b103c20	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	d2000dc6-2b84-4781-bd47-59dfc1a0d582	Announcement created	2026-11-10 19:20:02.278965+01
7ceea1d9-4838-4b40-b3e5-04c039148cd6	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	8f3c7a3b-b661-4e8c-b2d1-f6e7a7fde8ac	Announcement created	2026-11-10 19:20:02.337965+01
b81f1556-aa06-4611-80a9-db09d0401e12	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	b4d8ba09-0778-4c34-b212-e8230ead72f9	Announcement created	2026-11-10 19:25:00.423913+01
1c03593b-64ae-4e32-8045-73b096c10dc6	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	ea1f260e-127c-4e5a-932c-c3cec893a7a5	Announcement created	2026-11-10 19:25:00.654715+01
f374f116-bc51-4628-8b89-a9029e755ae5	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	ffd28e03-5c62-4730-84dd-cfc24a2ef8f7	Announcement created	2026-11-10 19:25:02.047049+01
d58a154e-2fa3-4a9d-bc1b-5a1880ca15dd	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	ccaaa38c-27d8-4fa6-9b73-3c779b568a87	Announcement created	2026-11-10 19:25:02.878449+01
a523e25c-2eb4-44d9-949c-9785c7d33909	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	1eccef69-3180-4663-abe0-6c43847d154f	Announcement created	2026-11-10 19:25:02.92591+01
37180ade-6158-482f-aa9e-36c3a220b88c	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	7f24a4a0-98ef-4b14-9b8d-f315b4e0477b	Announcement created	2026-11-10 19:25:02.984549+01
6b698d21-26d9-485d-b549-4c1a2c942057	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	d2c8de8b-6665-4198-83df-48608d58490c	Announcement created	2026-11-10 19:25:03.631577+01
aa0273ab-00b9-4a4b-a478-9a190b01b1e4	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	3e7787bc-d9f5-4747-b423-11af8c31bb6e	Announcement created	2026-11-10 19:25:03.226618+01
6b112700-d6f1-409a-8273-b72c8703179d	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	c13aebb8-f116-4a3e-b3ad-4673f7cebbec	Announcement created	2026-11-10 19:25:03.684582+01
573ca94b-409c-4664-aea0-9030316a8c11	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	CREATE	ANNOUNCEMENT	94272826-7c34-4086-b6a9-74eaf3abf22f	Announcement created	2026-11-10 19:25:03.749431+01
8b857a09-9a7d-4d50-8203-cee6b5e69f5c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	23ad6cb6-b7da-4c3d-8914-a64b36f9e40b	Venue created: Main Exam Hall 1863	2026-11-16 09:10:26.278351+01
aea266bd-3f52-4ea7-95b2-a939d1a9106e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_PERIOD	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	Period created: Period 1 (1863) (08:00-08:45)	2026-11-16 09:10:26.499903+01
b31e9498-caf7-4e5f-9c09-8f76c19f192e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_PERIOD	5b89b082-fd5d-4e1b-b36e-925f7a186354	Period created: Period 2 (1863) (08:45-09:30)	2026-11-16 09:10:26.558082+01
e9e2d7eb-1371-44c5-bb64-591b0e125a4f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Timetable created: Automated Test Timetable 1863	2026-11-16 09:10:26.658565+01
5e5762a0-2242-422f-a1e6-bf78637425d1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	5f8df6fc-7a01-40a3-8322-207e9b80c197	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:10:26.805485+01
c8c02328-0f99-4122-b660-b45572f75323	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	4b74ba44-82a7-464d-9bac-23f7d305ad2f	Timetable version 1 validated.	2026-11-16 09:10:27.018821+01
40bde3a6-f79b-48ef-9347-566ad12bf2ea	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	TIMETABLE_VERSION	4b74ba44-82a7-464d-9bac-23f7d305ad2f	Timetable version 1 published.	2026-11-16 09:10:27.124464+01
03ec79ac-66bb-4c4a-9342-8ce4f8ad97fb	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	a3dcf671-3451-4a0a-8cd8-baeafc3d4307	Venue created: Main Exam Hall 4278	2026-11-16 09:13:27.468042+01
e87c370f-4830-4cc6-90d2-8af27db9f141	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	178f7ce0-5809-4d9c-82d7-01305cf67b5b	Venue created: Main Exam Hall 5314	2026-11-16 09:17:35.007498+01
61b24a24-28fe-4cfb-b3a5-d02a26f4434d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 2 created.	2026-11-16 09:17:35.260914+01
c85c76da-9c35-4dec-8f7f-c4594f87e3f8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	8894120d-6d91-4639-8096-bf2013332f68	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 09:17:35.378549+01
a0e6ffc0-c09e-4247-9851-49ced8d64d8b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	a1960149-4295-43c4-9f94-353756e5f377	Venue created: Main Exam Hall 9911	2026-11-16 09:19:11.425382+01
19be93ea-2433-45c8-ac6d-ef8f0e35deba	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	98c6928d-08a7-4716-8417-00642f45c3e4	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:19:11.656231+01
98452861-3ff3-45ca-9c46-6e3a25293e54	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	958433ea-0764-45b7-a704-5ea203e45a8f	Timetable version 2 validated.	2026-11-16 09:19:11.758818+01
c593ca41-be7d-406b-abc0-034f8266479d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	688d115d-c1c1-4132-8d22-b441704c479e	Venue created: Main Exam Hall 6894	2026-11-16 09:29:02.328401+01
5aaaee26-0483-4061-a742-ace2e7cd7338	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 3 created.	2026-11-16 09:29:02.917128+01
22ff5b31-4bbf-4ed1-bb01-9db21ad98e8a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	d34f61c4-f867-4c95-9717-ffff6b98e4dc	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 09:29:03.272755+01
2162c30a-c1e5-404a-adbc-3d22f895df32	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	114eb1af-1a87-4e33-bdd9-a65fa09d1779	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:29:03.553667+01
b2408b70-a7ec-4db6-a468-d21cd0da9404	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	b02eb1ae-b941-415a-bc6c-dadc66462f59	Timetable version 3 validated.	2026-11-16 09:29:03.863795+01
54520f93-6b4d-4405-a5f7-2b76388415a3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	TIMETABLE_VERSION	b02eb1ae-b941-415a-bc6c-dadc66462f59	Timetable version 3 published.	2026-11-16 09:29:04.017138+01
2a7ec73f-4311-4eca-9a5c-31a41e44b1d1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 4 created.	2026-11-16 09:29:04.177305+01
a43e8a92-3d1a-4f40-936f-ccaa0b3c9a2d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	3fed6340-a0d4-4f78-964b-7ea64b339006	Assessment created: Automated Midterm Exam 6894	2026-11-16 09:29:04.299527+01
744bedf1-ad0d-4a64-bbf5-60e9faa9bc45	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	7858fa83-2b2f-4441-8f95-2fabd6e99c02	Venue created: Main Exam Hall 6358	2026-11-16 09:42:14.710008+01
afd87842-9a7b-4781-b392-3159685079c7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	e82f1a61-d73b-4223-9e36-f1df850fa603	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 09:42:15.922189+01
5fc3cd85-161f-4130-a96f-10361feb88a2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	de3afa9b-9667-4b5d-abaa-9bd00688c57d	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:42:16.121173+01
4b82b538-b50d-4422-b330-5013a15aa1ba	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	1621b647-fda8-4151-a54e-5fae9e50fa76	Timetable version 4 validated.	2026-11-16 09:42:16.367116+01
582dc687-a810-4284-9365-fa3ecd8743f3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	TIMETABLE_VERSION	1621b647-fda8-4151-a54e-5fae9e50fa76	Timetable version 4 published.	2026-11-16 09:42:16.495703+01
4b839955-8d5d-4aa3-8b33-3eb9d424523a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 5 created.	2026-11-16 09:42:16.806876+01
9aab51b3-e5ca-421d-b108-09a92ce90096	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	da6d54a4-c734-4423-83dc-bffc404d2274	Assessment created: Automated Midterm Exam 6358	2026-11-16 09:42:16.960335+01
82e3e41d-6925-4832-87a1-228c6bfc3726	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	1807f9d3-77ae-44b7-bcde-0366ae09a44d	Assessment session added: Automated Midterm Exam 6358	2026-11-16 09:42:17.30349+01
38860bd2-1d9b-47d7-8a33-7229e8336e43	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	1807f9d3-77ae-44b7-bcde-0366ae09a44d	Invigilator assigned to Automated Midterm Exam 6358.	2026-11-16 09:42:17.736676+01
57c22da9-7c4e-4441-80b9-df5adf54bf0c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	ASSESSMENT_VERSION	7635110c-2000-485f-ad64-da5d02c565ee	Assessment version validated: Automated Midterm Exam 6358	2026-11-16 09:42:17.89612+01
9a2a8930-4f1c-4749-ac3a-e3d914216fd5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ASSESSMENT_VERSION	7635110c-2000-485f-ad64-da5d02c565ee	Assessment published: Automated Midterm Exam 6358	2026-11-16 09:42:18.158371+01
0b3ba695-07d4-4441-bf4b-b2304ed4b9b5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	30d2c106-7f5f-41c2-a2b9-c2120934544c	Venue created: Main Exam Hall 4822	2026-11-16 09:48:59.651757+01
ebf10efa-b1c8-4737-a4ce-728f010a8f52	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	3a5f8bdd-e8c1-412a-8123-ae59bf2105e7	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 09:48:59.872274+01
445e6b01-b079-43ab-85e5-8e07647664a2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	28974c8f-a2a4-4e70-b991-06d927b51415	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:48:59.945372+01
7ef3c363-4911-4f4e-b4ea-34257379ff24	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	7c0e475a-856b-4974-a927-80768a883f05	Timetable version 5 validated.	2026-11-16 09:49:00.074775+01
5aac38c9-9c63-40fe-a449-ea5c97874869	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	TIMETABLE_VERSION	7c0e475a-856b-4974-a927-80768a883f05	Timetable version 5 published.	2026-11-16 09:49:00.152413+01
dd6b3adb-7540-4f99-9f88-dc0030b46590	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 6 created.	2026-11-16 09:49:00.261187+01
f7ae2cb1-dc3b-4eb2-85a5-ccfd96f32bb2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	17431fed-be5d-4f95-8bc8-4478c3138b32	Assessment created: Automated Midterm Exam 4822	2026-11-16 09:49:00.324192+01
a0752783-aa7c-4979-a8cf-1aab0a13ee51	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	0fc2a8db-9a2c-49ff-bc4d-f29cd0fb0578	Venue created: Main Exam Hall 3510	2026-11-16 09:51:51.549833+01
d13f4b2e-77ed-4126-a760-742de7acd16f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	b14a159a-e336-4530-8255-2d220fabf108	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 09:51:51.764191+01
386b0842-2a36-4089-ab60-fa58b0e4524b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	e41947a8-d9a0-40c8-a59f-5b6d70509bb1	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 09:51:51.818527+01
0def7f18-b3d5-44b7-851b-901d70dfc309	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	TIMETABLE_VERSION	a7606450-f3c9-41fd-90af-8460ddccb908	Timetable version 6 validated.	2026-11-16 09:51:51.944297+01
e1be1e27-cf5c-411c-a520-c807d0c550f9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	TIMETABLE_VERSION	a7606450-f3c9-41fd-90af-8460ddccb908	Timetable version 6 published.	2026-11-16 09:51:52.000726+01
e571fe74-654e-4833-a775-e4bec0cd5234	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE_VERSION	TIMETABLE	22440eb5-07a4-4d24-9819-b6880f024e85	Draft version 7 created.	2026-11-16 09:51:52.18298+01
66eba968-ec1b-4edc-a260-06b8f3bb6713	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	22138570-7b1c-49d2-b434-19cc9b3b78db	Assessment created: Automated Midterm Exam 3510	2026-11-16 09:51:52.249143+01
7b81e0bc-d69f-4df7-bd38-ba6e3ad68a0a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	9611f3bd-b127-49c5-a488-8753e8e2ae5b	Assessment session added: Automated Midterm Exam 3510	2026-11-16 09:51:52.415034+01
79169d2f-c18b-4776-a559-32c70e45e6c4	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	9611f3bd-b127-49c5-a488-8753e8e2ae5b	Invigilator assigned to Automated Midterm Exam 3510.	2026-11-16 09:51:52.657501+01
ed4ee4ab-4b86-48ad-8ed0-841ad48258fb	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	VALIDATE	ASSESSMENT_VERSION	ae4fe533-c502-4235-8398-105fe241d0d6	Assessment version validated: Automated Midterm Exam 3510	2026-11-16 09:51:52.75472+01
26638ba6-7b53-4e5f-a51a-1c5307d04d64	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ASSESSMENT_VERSION	ae4fe533-c502-4235-8398-105fe241d0d6	Assessment published: Automated Midterm Exam 3510	2026-11-16 09:51:52.875785+01
af9fed78-8dd5-4c6c-98d2-ef1a528ae610	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	TIMETABLE_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public timetable settings updated.	2026-11-16 09:51:53.170285+01
fa1a2e33-bb27-4428-9155-ae7005be231b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	ASSESSMENT_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public assessment settings updated.	2026-11-16 09:51:53.238945+01
3af31b71-09e8-4b9e-84f9-631ec70f6d6c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	TIMETABLE_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public timetable settings updated.	2026-11-16 09:51:53.388203+01
534f501e-e805-45a8-bd02-9d4512dd8261	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	ASSESSMENT_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public assessment settings updated.	2026-11-16 09:51:53.443312+01
384c781a-9498-426e-9a4c-b34585d4ffb5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	228e5d8f-8998-4c9f-8809-6e928a32df37	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:05:45.073781+01
44ebb629-d818-4f03-8844-35ea46dbfe7c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	d8a92292-9255-4c6a-b17f-20f11df030b7	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:05:45.25159+01
fb9f3cb4-3f34-468f-b0f2-7fa3159ef7b0	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	91a98f0b-016a-40c4-badb-994583ab5c91	Venue created: Tiny Room 8537	2026-11-16 10:05:45.936254+01
be2a74c9-55e7-4191-8fd8-65e9b438645d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	07fb3ab4-87c3-4110-8aeb-cf6985dd7c45	Assessment created: Edge Case Exam 8537	2026-11-16 10:05:46.479757+01
bc20ce37-16b2-499f-b80a-71a1e540194e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	d8a92292-9255-4c6a-b17f-20f11df030b7	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:09:00.217735+01
351c5378-e161-42c8-8bb5-acd7ff818896	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	c972bd30-4561-4133-b7e4-85f3454f8d52	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:09:00.294332+01
2dea51ae-195e-4fcb-ae33-d0b3a4cfcda3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	946e8cf1-bb4a-4e4b-bab9-09e8d64d5b38	Venue created: Tiny Room 4529	2026-11-16 10:09:00.474491+01
64cb91d7-bf64-4f6e-b020-eebc48fc8f22	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	5e3ff83a-5b97-43f6-a84b-1c6b9d6066fa	Venue created: Hall B 4529	2026-11-16 10:09:00.524558+01
aa1e1031-0a03-46b2-aa2f-9d2415a14424	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	d4676aae-cd29-4f93-a226-27d8ee0bb7d8	Assessment created: Edge Case Exam 4529	2026-11-16 10:09:00.701376+01
0ecd7a1d-e664-47f2-8681-b8a63f42be07	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	f3b02d0c-ab7c-4eb2-b0fa-0e0e11e27ac2	Assessment session added: Edge Case Exam 4529	2026-11-16 10:09:00.799526+01
969034f0-b20d-4712-8e64-fcb22324a41f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	c972bd30-4561-4133-b7e4-85f3454f8d52	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:13:55.403203+01
4e552ced-6017-4811-89a7-58b83baec61c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	2a647449-08b2-4c16-a3c7-f1fe480b291a	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:13:55.566096+01
bc7c14a0-d263-40bb-a3fc-d422e675614f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	be203f7d-4eac-4685-8146-9c2ee0a421c8	Venue created: Tiny Room 5003	2026-11-16 10:13:55.95522+01
200e6634-741e-46bc-ae91-612769343596	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	785c3ee4-ee1d-4a70-b477-333620d1209f	Venue created: Hall B 5003	2026-11-16 10:13:56.037929+01
691be4e6-6189-43da-9db1-cec5dd5ffe37	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	6cc9a226-00bf-4846-935d-b92d2137fe60	Assessment created: Edge Case Exam 5003	2026-11-16 10:13:56.67493+01
51ab8c7a-82df-434d-9660-39a7238e8065	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	ad1f8dd2-bf5c-4430-974a-4846270908ca	Assessment session added: Edge Case Exam 5003	2026-11-16 10:13:56.948525+01
3a63be0e-2eee-4590-92a1-d3b7a0aaddf3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	ASSESSMENT_SESSION	ad1f8dd2-bf5c-4430-974a-4846270908ca	Assessment session updated: Edge Case Exam 5003	2026-11-16 10:13:57.142407+01
eac61a0a-6317-4f8f-b629-cc4251c968f0	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	2a647449-08b2-4c16-a3c7-f1fe480b291a	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:16:56.58419+01
a8ee2922-77b4-478f-ba54-ccb9e0912771	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	cad1c463-b243-48b9-8857-8be4a0c59c09	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:16:56.653353+01
8ede89f4-6b38-410f-ba64-ce5254e52698	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	302d6bea-b380-460d-93d7-e87854687162	Venue created: Tiny Room 6102	2026-11-16 10:16:56.816624+01
ce63d14b-22c0-4076-8c2a-7a93413ee91a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	1d700fc2-a925-4b6f-9251-908d8709cf8f	Venue created: Hall B 6102	2026-11-16 10:16:56.862209+01
bd146d98-43c3-4a63-9298-35312b23e3a5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	a679c258-877c-4ed5-8bb5-513a270d082a	Assessment created: Edge Case Exam 6102	2026-11-16 10:16:57.154808+01
34b19daa-d54f-465c-a51c-57a5348b8ce2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	b1400552-5570-4f4b-aff8-9ca812ce4fce	Assessment session added: Edge Case Exam 6102	2026-11-16 10:16:57.280023+01
01fba0c7-d486-4fe9-9249-eeecf877b2cb	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	cad1c463-b243-48b9-8857-8be4a0c59c09	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:20:51.543114+01
1726574a-0b2c-4174-a1d5-07da6d28ed16	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	ddbd87c5-bd84-49d1-a22d-dfdac204f1fa	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:20:51.758999+01
56e57e4c-fe89-4d5b-9184-4318e58e7893	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	df31cedb-9cd4-4ba6-99bc-a19210dd57d5	Venue created: Tiny Room 7127	2026-11-16 10:20:52.049416+01
3c56c48d-dda0-48d7-9c1a-37f19b790ff1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	acb16d2a-0fba-42f6-9649-ad949b66e497	Venue created: Hall B 7127	2026-11-16 10:20:52.127401+01
8ee2c1c7-30e3-4e68-9070-4cd3233c3bf3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	dc6f27f2-ad5b-4e92-9fcb-5d3e2f2eb050	Assessment created: Edge Case Exam 7127	2026-11-16 10:20:52.8154+01
5e773cdf-b5c7-431e-9d5d-7915ece6114d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	Assessment session added: Edge Case Exam 7127	2026-11-16 10:20:53.089835+01
811ac291-9e42-4dbd-930c-40eee90bc099	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	14 candidates allocated to Edge Case Exam 7127.	2026-11-16 10:20:53.339578+01
9f2d6136-219e-4f01-a843-fa235c9bf19f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	13 candidates allocated to Edge Case Exam 7127.	2026-11-16 10:20:53.718127+01
d7f98b06-6c37-48e0-84d5-ad4d8bf01c1d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	a19120cc-e0c6-4a2a-9705-f9ea7c85b5e9	Invigilator assigned to Edge Case Exam 7127.	2026-11-16 10:20:53.917559+01
d60a4929-7930-4468-ac98-8b8265003ae2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	ddbd87c5-bd84-49d1-a22d-dfdac204f1fa	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:24:18.748477+01
32272724-1f9e-41b4-a60b-15a227faa6c7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	2a7f77fa-e165-4987-91e5-3543b318a0f9	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:24:18.797067+01
493c0119-05de-43db-88da-88bc0e8b42f8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	72db7d88-b5ef-4bc9-bcfe-d48fd66ca986	Venue created: Tiny Room 4317	2026-11-16 10:24:18.940059+01
da16682b-b0f3-4ac5-bb49-79b223f33866	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	f5ac0387-1fcd-4a9a-9f58-470d6617adc3	Venue created: Hall B 4317	2026-11-16 10:24:18.975036+01
03a056ea-17cb-4eb3-aefd-afdf5413c7c7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	638406b7-c11d-4d82-90e5-9352221fa6b2	Assessment created: Edge Case Exam 4317	2026-11-16 10:24:19.140509+01
f54eb255-c9d6-49cb-9e49-b7bd2c70ce5a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	694eee41-4a53-456b-a307-56794767f1c8	Assessment session added: Edge Case Exam 4317	2026-11-16 10:24:19.242791+01
5d1718ac-f4a5-4434-8cde-a2ba17beef02	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	694eee41-4a53-456b-a307-56794767f1c8	16 candidates allocated to Edge Case Exam 4317.	2026-11-16 10:24:19.372536+01
43443a56-b893-4bda-bba8-7d2865aa0dec	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	694eee41-4a53-456b-a307-56794767f1c8	15 candidates allocated to Edge Case Exam 4317.	2026-11-16 10:24:19.612348+01
5f9b55c2-085b-4441-aa4e-8f99a2c79eb2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	694eee41-4a53-456b-a307-56794767f1c8	Invigilator assigned to Edge Case Exam 4317.	2026-11-16 10:24:19.703016+01
9febc86a-3fe3-4fcd-afd5-64e965ce012b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	2a7f77fa-e165-4987-91e5-3543b318a0f9	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:27:00.26098+01
a5141378-2b61-4ebc-8fbe-687eea46f8c3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	757e9558-4765-4843-b369-846a883294ff	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:27:00.308588+01
1c0119dc-14cb-45a6-af9d-792d089cc75a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	ea4184d0-ada4-4ead-96b1-27cc8b6044e9	Venue created: Tiny Room 9940	2026-11-16 10:27:00.419766+01
14ef71e1-af70-4460-a329-24d976b4ccba	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	14711a55-a73c-44a0-b1e7-0c27f6f4ba49	Venue created: Hall B 9940	2026-11-16 10:27:00.456602+01
13a13dea-2276-4e51-b36f-f52067a69fb2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	c4499982-0e2d-4657-bf0e-83817901f963	Assessment created: Edge Case Exam 9940	2026-11-16 10:27:00.596487+01
6bff4fae-c8b9-4d52-80a4-3e2c5edddf0a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	3757ccec-c862-490c-9e5f-f0d0fe498089	Assessment session added: Edge Case Exam 9940	2026-11-16 10:27:00.652622+01
fa1eae5a-04cf-47c5-b837-173455281efe	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	3757ccec-c862-490c-9e5f-f0d0fe498089	18 candidates allocated to Edge Case Exam 9940.	2026-11-16 10:27:00.746294+01
3a3114ac-1593-4d8d-9f4c-474eb0ce1a79	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	3757ccec-c862-490c-9e5f-f0d0fe498089	17 candidates allocated to Edge Case Exam 9940.	2026-11-16 10:27:00.901861+01
b01e65c5-4886-468b-a610-2483983c2426	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	3757ccec-c862-490c-9e5f-f0d0fe498089	Invigilator assigned to Edge Case Exam 9940.	2026-11-16 10:27:00.994535+01
ad065ef1-187a-43ed-b6e7-759e2032cdb8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	757e9558-4765-4843-b369-846a883294ff	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:31:53.512697+01
b3158220-9180-458c-8767-708fb194bcf5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	fbc8f5b8-388f-40a4-8fd7-f5ab5608bf30	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:31:53.605047+01
9d1cf8aa-a7ea-4d4f-a019-4ea9bf181e9b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	32728f1d-d870-4795-bcb7-5c710d55eebb	Venue created: Tiny Room 5471	2026-11-16 10:31:53.933998+01
eba1ac9b-6c03-448d-9697-a5c793d30979	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	378da826-b89d-40ad-a000-f32fb9f37776	Venue created: Hall B 5471	2026-11-16 10:31:54.002668+01
29a469fc-0961-42ba-aa44-8c473b73362a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	973f91b1-c8fe-443c-bd06-eb4ffe338c47	Assessment created: Edge Case Exam 5471	2026-11-16 10:31:54.42727+01
5159486a-9bcc-4b7d-b10f-bab3457b497a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	Assessment session added: Edge Case Exam 5471	2026-11-16 10:31:54.678753+01
f294f3fd-ab9a-4e1e-a76a-def281df78db	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	20 candidates allocated to Edge Case Exam 5471.	2026-11-16 10:31:54.881401+01
57bf0a85-c057-4c3e-bd31-72ff1f6dbfed	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	19 candidates allocated to Edge Case Exam 5471.	2026-11-16 10:31:55.212471+01
86755680-eb03-476e-98fa-e3a7f9fd0b73	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	7b1d2c9d-8b5f-41c3-933c-91d3c58e44d6	Invigilator assigned to Edge Case Exam 5471.	2026-11-16 10:31:55.406072+01
532a7c50-d108-417f-a3ca-6a0198138d56	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	DELETE	TIMETABLE_ENTRY	fbc8f5b8-388f-40a4-8fd7-f5ab5608bf30	Lesson removed from timetable Automated Test Timetable 1863.	2026-11-16 10:37:49.835993+01
6c8f3f95-7c1d-4e91-9982-44c50737e590	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	TIMETABLE_ENTRY	5852a6be-dae6-4fee-af09-bcb5a684e500	Lesson added to timetable Automated Test Timetable 1863.	2026-11-16 10:37:49.912122+01
ee0b0910-1f8c-462f-854d-d979299df404	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	de397bd1-7c1f-4c1a-a4e9-a588f0d5cadc	Venue created: Tiny Room 5421	2026-11-16 10:37:50.154193+01
5f58ef74-85ba-4934-a465-5dfd5cb877ee	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	VENUE	1bc54ab5-5c75-4dc5-8370-7f19f871cd0f	Venue created: Hall B 5421	2026-11-16 10:37:50.23192+01
74afa6ea-207e-4b58-a827-a9ed52e7377f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT	be337271-2fcb-4882-b18f-bb2f201c4308	Assessment created: Edge Case Exam 5421	2026-11-16 10:37:50.533747+01
61410c1a-ed63-4b67-b794-032e624a1d72	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	Assessment session added: Edge Case Exam 5421	2026-11-16 10:37:50.648643+01
6b44e334-c003-466c-ad2b-947fd4074eb5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	22 candidates allocated to Edge Case Exam 5421.	2026-11-16 10:37:50.857971+01
157e4eeb-1b75-493c-ac33-91847c343b51	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ALLOCATE_CANDIDATES	ASSESSMENT_SESSION	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	21 candidates allocated to Edge Case Exam 5421.	2026-11-16 10:37:51.223914+01
c2b8b398-f0f3-40f5-8b3c-aca0f4d63347	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	ASSIGN_INVIGILATOR	ASSESSMENT_SESSION	2966b77a-2f18-40cc-89f5-ece9b10d2e4c	Invigilator assigned to Edge Case Exam 5421.	2026-11-16 10:37:51.420793+01
ffc76b4f-3060-4406-8a1e-3028d7ae4d0b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	CREATE	ASSESSMENT_SESSION	737ad131-147d-46d6-9dba-b9b8ff34fa26	Assessment session added: Edge Case Exam 5421	2026-11-16 10:37:51.991657+01
5bff0b37-8472-4e5f-9993-e0f4ac81d7a6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	PUBLISH	ASSESSMENT_VERSION	550f6160-0068-473e-83fe-adcef9a6be6b	Assessment published: Edge Case Exam 5421	2026-11-16 10:37:52.55854+01
7896de4c-c139-4e2a-a5fb-7cc8b2e3053b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	TIMETABLE_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public timetable settings updated.	2026-11-16 10:37:53.111301+01
16e471fc-e028-439c-a2bc-ef14054d5d2c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	UPDATE	TIMETABLE_PUBLIC_SETTINGS	369417b3-5b01-4c2c-970f-ad01410db662	Public timetable settings updated.	2026-11-16 10:37:53.306371+01
\.


--
-- Data for Name: branches; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.branches (id, organization_id, name, is_default, address, timezone, created_at, updated_at, code) FROM stdin;
20000000-0000-4000-8000-000000000101	10000000-0000-4000-8000-000000000002	Main Campus	t	8 Ogui Road, Enugu, Enugu State	Africa/Lagos	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N
20000000-0000-4000-8000-000000000001	10000000-0000-4000-8000-000000000001	Main Campus	t	12 Independence Avenue, Asaba, Delta State	Africa/Lagos	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	MAIN
20000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	Annex Campus	f	45 Okpanam Road, Asaba, Delta State	Africa/Lagos	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	ANNEX
\.


--
-- Data for Name: calendar_events; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.calendar_events (id, organization_id, branch_id, name, start_date, end_date, is_school_closed, created_at, updated_at) FROM stdin;
95d99e2c-d5ca-46dc-963f-755bd6065a4d	10000000-0000-4000-8000-000000000001	\N	Public Holiday	2026-10-22	2026-10-23	t	2026-10-21 00:11:06.022461+01	2026-10-21 00:11:06.022461+01
95e3e94f-6288-4789-84fe-06a689a5fbbb	10000000-0000-4000-8000-000000000001	\N	Test Event	2026-10-21	2026-10-22	t	2026-10-21 00:19:24.691804+01	2026-10-21 00:19:24.691804+01
\.


--
-- Data for Name: class_section_subjects; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.class_section_subjects (id, class_section_id, subject_id, teacher_id) FROM stdin;
a0000000-0000-4000-8000-000000000001	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000003
a0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000004
a0000000-0000-4000-8000-000000000004	80000000-0000-4000-8000-000000000003	90000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000003
a0000000-0000-4000-8000-000000000005	80000000-0000-4000-8000-000000000003	90000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000004
a0000000-0000-4000-8000-000000000006	80000000-0000-4000-8000-000000000003	90000000-0000-4000-8000-000000000003	30000000-0000-4000-8000-000000000005
a0000000-0000-4000-8000-000000000007	80000000-0000-4000-8000-000000000003	90000000-0000-4000-8000-000000000004	30000000-0000-4000-8000-000000000006
a0000000-0000-4000-8000-000000000101	80000000-0000-4000-8000-000000000101	90000000-0000-4000-8000-000000000101	30000000-0000-4000-8000-000000000103
a0000000-0000-4000-8000-000000000102	80000000-0000-4000-8000-000000000101	90000000-0000-4000-8000-000000000102	30000000-0000-4000-8000-000000000104
a0000000-0000-4000-8000-000000000103	80000000-0000-4000-8000-000000000102	90000000-0000-4000-8000-000000000103	30000000-0000-4000-8000-000000000103
a0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000006	30000000-0000-4000-8000-000000000003
437f9cf0-055d-40a7-ad8d-f23d3c56cac3	80000000-0000-4000-8000-000000000004	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000006
247571e5-2fdb-4c42-81b6-e8638c8a1a08	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011
30c3f57f-c1fb-4fb8-be61-0c26c33d75ad	80000000-0000-4000-8000-000000000002	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011
\.


--
-- Data for Name: class_sections; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.class_sections (id, class_id, branch_id, academic_session_id, name, class_teacher_id, capacity, is_active, organization_id) FROM stdin;
80000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	JSS 2A	30000000-0000-4000-8000-000000000004	35	t	10000000-0000-4000-8000-000000000001
80000000-0000-4000-8000-000000000003	70000000-0000-4000-8000-000000000004	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	SS 1A	30000000-0000-4000-8000-000000000006	30	t	10000000-0000-4000-8000-000000000001
80000000-0000-4000-8000-000000000005	70000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000002	50000000-0000-4000-8000-000000000002	JSS 1A	30000000-0000-4000-8000-000000000005	35	t	10000000-0000-4000-8000-000000000001
80000000-0000-4000-8000-000000000006	70000000-0000-4000-8000-000000000004	20000000-0000-4000-8000-000000000002	50000000-0000-4000-8000-000000000002	SS 1A	30000000-0000-4000-8000-000000000006	30	t	10000000-0000-4000-8000-000000000001
80000000-0000-4000-8000-000000000101	70000000-0000-4000-8000-000000000101	20000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	JSS 1A	30000000-0000-4000-8000-000000000103	35	t	10000000-0000-4000-8000-000000000002
80000000-0000-4000-8000-000000000102	70000000-0000-4000-8000-000000000102	20000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	SS 1A	30000000-0000-4000-8000-000000000104	30	t	10000000-0000-4000-8000-000000000002
80000000-0000-4000-8000-000000000001	70000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	JSS 1A	30000000-0000-4000-8000-000000000003	35	t	10000000-0000-4000-8000-000000000001
7dc65004-da2f-4363-a5e6-8c86edcc8b1f	70000000-0000-4000-8000-000000000003	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	A	30000000-0000-4000-8000-000000000005	35	t	10000000-0000-4000-8000-000000000001
05d5f795-591e-4001-bf5d-827044a197b4	70000000-0000-4000-8000-000000000006	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	A	30000000-0000-4000-8000-000000000007	40	t	10000000-0000-4000-8000-000000000001
80000000-0000-4000-8000-000000000004	70000000-0000-4000-8000-000000000005	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	SS 2A	30000000-0000-4000-8000-000000000003	30	t	10000000-0000-4000-8000-000000000001
\.


--
-- Data for Name: classes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.classes (id, organization_id, name, sequence, is_active, section_category) FROM stdin;
70000000-0000-4000-8000-000000000001	10000000-0000-4000-8000-000000000001	JSS 1	1	t	JUNIOR_SECONDARY
70000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	JSS 2	2	t	JUNIOR_SECONDARY
70000000-0000-4000-8000-000000000003	10000000-0000-4000-8000-000000000001	JSS 3	3	t	JUNIOR_SECONDARY
70000000-0000-4000-8000-000000000004	10000000-0000-4000-8000-000000000001	SS 1	4	t	SENIOR_SECONDARY
70000000-0000-4000-8000-000000000006	10000000-0000-4000-8000-000000000001	SS 3	6	t	SENIOR_SECONDARY
70000000-0000-4000-8000-000000000101	10000000-0000-4000-8000-000000000002	JSS 1	1	t	JUNIOR_SECONDARY
70000000-0000-4000-8000-000000000102	10000000-0000-4000-8000-000000000002	SS 1	4	t	SENIOR_SECONDARY
221768ad-4e1b-4508-a17e-dacb11881050	10000000-0000-4000-8000-000000000001	Primary	1	f	PRIMARY
70000000-0000-4000-8000-000000000005	10000000-0000-4000-8000-000000000001	SS 2	5	t	SENIOR_SECONDARY
\.


--
-- Data for Name: custom_form_fields; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.custom_form_fields (id, organization_id, form_id, field_key, label, help_text, field_type, is_required, is_active, is_sensitive, sort_order, min_length, max_length, min_value, max_value, pattern, options, created_at, updated_at) FROM stdin;
7ea6fd13-bb16-4708-82a6-41abb7931e5f	10000000-0000-4000-8000-000000000001	4b2b02ea-3413-4d1e-b5cc-de4f8609a19e	guardian_occupation	Guardian Occupation	\N	TEXT	t	t	f	1	\N	100	\N	\N	\N	\N	2026-11-16 09:59:55.409557+01	2026-11-16 09:59:55.409557+01
90c665b8-5479-48a2-9bcc-1faa1522c85a	10000000-0000-4000-8000-000000000001	4b2b02ea-3413-4d1e-b5cc-de4f8609a19e	medical_note	Confidential Medical Note	\N	TEXTAREA	f	t	t	2	\N	\N	\N	\N	\N	\N	2026-11-16 09:59:55.54381+01	2026-11-16 09:59:55.614291+01
70e2872e-bff3-47f4-97ee-3bacecd33f35	10000000-0000-4000-8000-000000000001	4b2b02ea-3413-4d1e-b5cc-de4f8609a19e	preferred_channel	Preferred Contact Channel	\N	SELECT	t	t	f	0	\N	\N	\N	\N	\N	["EMAIL", "WHATSAPP", "PHONE_CALL"]	2026-11-16 09:59:55.486204+01	2026-11-16 09:59:55.614291+01
2ddd45ad-2411-4c63-ab2d-9470a0386eec	10000000-0000-4000-8000-000000000001	9584f979-3714-4dd4-9bee-9c7bec0d23c2	test_badge_1336	Staff Badge Code (1336)	\N	TEXT	f	t	f	10	\N	\N	\N	\N	\N	\N	2026-11-16 09:59:57.141665+01	2026-11-16 09:59:57.141665+01
3272f75c-9e3a-4176-a87b-954ce85f93d2	10000000-0000-4000-8000-000000000001	9584f979-3714-4dd4-9bee-9c7bec0d23c2	test_alumni_1336	Is Alumni (1336)	\N	BOOLEAN	f	t	f	11	\N	\N	\N	\N	\N	\N	2026-11-16 09:59:57.186553+01	2026-11-16 09:59:57.186553+01
7dbeb24b-44e6-43ba-8d5b-809aa4ebbe2a	10000000-0000-4000-8000-000000000001	0d5a65e6-6b34-4959-bfba-c541a52e95b5	blood_group_1336	Blood Group (1336)	\N	SELECT	f	t	f	1	\N	\N	\N	\N	\N	["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"]	2026-11-16 09:59:57.726884+01	2026-11-16 09:59:57.726884+01
97945f3c-fb43-40c3-a6e5-8c68a250422e	10000000-0000-4000-8000-000000000001	d6411c6f-859c-4202-ac4a-b9aab551cb6a	guardian_occupation	Guardian Occupation	\N	TEXT	t	t	f	1	\N	100	\N	\N	\N	\N	2026-11-16 10:01:09.372734+01	2026-11-16 10:01:09.372734+01
45028494-621f-4d01-9a6a-aca4b5782bb7	10000000-0000-4000-8000-000000000001	d6411c6f-859c-4202-ac4a-b9aab551cb6a	preferred_channel	Preferred Contact Channel	\N	SELECT	t	t	f	0	\N	\N	\N	\N	\N	["EMAIL", "WHATSAPP", "PHONE_CALL"]	2026-11-16 10:01:09.405286+01	2026-11-16 10:01:09.503091+01
5d6e3875-8249-4b03-a35d-6af77991a23b	10000000-0000-4000-8000-000000000001	d6411c6f-859c-4202-ac4a-b9aab551cb6a	medical_note	Confidential Medical Note	\N	TEXTAREA	f	t	t	2	\N	\N	\N	\N	\N	\N	2026-11-16 10:01:09.447672+01	2026-11-16 10:01:09.504093+01
02ef0c6c-503b-4d5f-8093-afd8067e7697	10000000-0000-4000-8000-000000000001	9584f979-3714-4dd4-9bee-9c7bec0d23c2	test_badge_8430	Staff Badge Code (8430)	\N	TEXT	f	t	f	10	\N	\N	\N	\N	\N	\N	2026-11-16 10:01:09.955671+01	2026-11-16 10:01:09.955671+01
0c62f43b-df69-4e4f-a166-ee0284bf14fd	10000000-0000-4000-8000-000000000001	9584f979-3714-4dd4-9bee-9c7bec0d23c2	test_alumni_8430	Is Alumni (8430)	\N	BOOLEAN	f	t	f	11	\N	\N	\N	\N	\N	\N	2026-11-16 10:01:09.989769+01	2026-11-16 10:01:09.989769+01
e5577db2-2c69-4650-afc3-6d6150b12d3d	10000000-0000-4000-8000-000000000001	0d5a65e6-6b34-4959-bfba-c541a52e95b5	blood_group_8430	Blood Group (8430)	\N	SELECT	f	t	f	1	\N	\N	\N	\N	\N	["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"]	2026-11-16 10:01:10.317521+01	2026-11-16 10:01:10.317521+01
\.


--
-- Data for Name: custom_form_submissions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.custom_form_submissions (id, organization_id, form_id, form_schema_version, branch_id, submitted_by, answers, created_at) FROM stdin;
6b7847fb-f675-4e6f-9a04-eff56c8328ae	10000000-0000-4000-8000-000000000001	4b2b02ea-3413-4d1e-b5cc-de4f8609a19e	4	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	{"medical_note": "Mild peanut allergy", "preferred_channel": "WHATSAPP", "guardian_occupation": "Civil Engineer"}	2026-11-16 09:59:55.899092+01
dd6d4f9c-9551-47ea-b759-813c9d41cc82	10000000-0000-4000-8000-000000000001	d6411c6f-859c-4202-ac4a-b9aab551cb6a	4	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	{"medical_note": "Mild peanut allergy", "preferred_channel": "WHATSAPP", "guardian_occupation": "Civil Engineer"}	2026-11-16 10:01:09.678494+01
\.


--
-- Data for Name: custom_forms; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.custom_forms (id, organization_id, purpose, slug, title, description, status, schema_version, allow_multiple_submissions, opens_at, closes_at, created_by, created_at, updated_at) FROM stdin;
4b2b02ea-3413-4d1e-b5cc-de4f8609a19e	10000000-0000-4000-8000-000000000001	STANDALONE	pta-feedback-survey-1336	PTA Feedback Survey 1336	Automated end-to-end form test	ARCHIVED	4	t	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:59:55.29212+01	2026-11-16 09:59:57.058677+01
d6411c6f-859c-4202-ac4a-b9aab551cb6a	10000000-0000-4000-8000-000000000001	STANDALONE	pta-feedback-survey-8430	PTA Feedback Survey 8430	Automated end-to-end form test	ARCHIVED	4	t	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 10:01:09.334158+01	2026-11-16 10:01:09.881011+01
9584f979-3714-4dd4-9bee-9c7bec0d23c2	10000000-0000-4000-8000-000000000001	USER_REGISTRATION	user-registration	User Registration	\N	PUBLISHED	5	t	\N	\N	\N	2026-11-15 12:30:39.626117+01	2026-11-16 10:01:09.989769+01
0d5a65e6-6b34-4959-bfba-c541a52e95b5	10000000-0000-4000-8000-000000000001	STUDENT_ONBOARDING	student-onboarding	Student Onboarding	\N	PUBLISHED	3	t	\N	\N	\N	2026-11-15 12:30:39.668056+01	2026-11-16 10:01:10.318523+01
\.


--
-- Data for Name: data_subject_requests; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.data_subject_requests (id, reference, organization_id, user_id, requester_name, requester_email, requester_phone, relationship, school_name, request_type, details, status, identity_verified, assigned_to, resolution_note, due_at, created_at, updated_at, completed_at) FROM stdin;
2a490add-18f1-46ee-b10c-4597a4a48b10	DSR-001000	\N	\N	ZAP	zaproxy@example.com	9999999999	PARENT	John Doe	ACCESS	John Doe	RECEIVED	f	\N	\N	2026-12-11 19:40:04.08829+01	2026-11-11 19:40:04.104291+01	2026-11-11 19:40:04.104291+01	\N
91195fc5-e775-4d76-803a-6835f126fffc	DSR-001001	\N	\N	ZAP	zaproxy@example.com	9999999999	PARENT	John Doe	ACCESS	John Doe	RECEIVED	f	\N	\N	2026-12-11 19:44:12.696914+01	2026-11-11 19:44:12.697913+01	2026-11-11 19:44:12.697913+01	\N
2cbd919a-03fd-4476-a129-bb7e634f6a8e	DSR-001002	\N	\N	ZAP	zaproxy@example.com	9999999999	PARENT	John Doe	ACCESS	John Doe	RECEIVED	f	\N	\N	2026-12-11 19:52:28.0803+01	2026-11-11 19:52:28.0803+01	2026-11-11 19:52:28.0803+01	\N
\.


--
-- Data for Name: email_verification_tokens; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.email_verification_tokens (id, user_id, organization_id, token_hash, expires_at, consumed_at, created_at) FROM stdin;
\.


--
-- Data for Name: fee_structures; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.fee_structures (id, branch_id, academic_session_id, term_id, class_id, name, amount, is_mandatory, is_active, organization_id, created_at, updated_at) FROM stdin;
a4000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	Tuition Fee	120000.00	t	t	10000000-0000-4000-8000-000000000001	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01
a4000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	Development Levy	25000.00	t	t	10000000-0000-4000-8000-000000000001	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01
a4000000-0000-4000-8000-000000000003	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000004	Tuition Fee	180000.00	t	t	10000000-0000-4000-8000-000000000001	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01
a4000000-0000-4000-8000-000000000004	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000004	Laboratory Fee	30000.00	t	t	10000000-0000-4000-8000-000000000001	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01
a4000000-0000-4000-8000-000000000005	20000000-0000-4000-8000-000000000002	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	70000000-0000-4000-8000-000000000001	Tuition Fee	110000.00	t	t	10000000-0000-4000-8000-000000000001	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01
a4000000-0000-4000-8000-000000000101	20000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	60000000-0000-4000-8000-000000000102	70000000-0000-4000-8000-000000000101	Tuition Fee	95000.00	t	t	10000000-0000-4000-8000-000000000002	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01
a4000000-0000-4000-8000-000000000102	20000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	60000000-0000-4000-8000-000000000102	70000000-0000-4000-8000-000000000101	Development Levy	15000.00	t	t	10000000-0000-4000-8000-000000000002	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01
a4000000-0000-4000-8000-000000000103	20000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	60000000-0000-4000-8000-000000000102	70000000-0000-4000-8000-000000000102	Tuition Fee	130000.00	t	t	10000000-0000-4000-8000-000000000002	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01
\.


--
-- Data for Name: flyway_schema_history; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	1	init schema	SQL	V1__init_schema.sql	1789021451	postgres	2026-10-01 10:52:13.889158	359	t
2	2	create refresh tokens table	SQL	V2__create_refresh_tokens_table.sql	750369512	postgres	2026-10-01 10:52:14.31784	18	t
3	3	add transferred at to histories table	SQL	V3__add_transferred_at_to_histories_table.sql	1897674130	postgres	2026-10-01 10:52:14.354252	6	t
4	4	create score override log table	SQL	V4__create_score_override_log_table.sql	1918506464	postgres	2026-10-01 10:52:14.369595	14	t
5	5	create calendar events table	SQL	V5__create_calendar_events_table.sql	-1764534906	postgres	2026-10-01 10:52:14.395321	11	t
6	6	add student bills ledger	SQL	V6__add_student_bills_ledger.sql	-2120072363	postgres	2026-10-01 10:52:14.415995	17	t
7	7	add timestamps to calendar events	SQL	V7__add_timestamps_to_calendar_events.sql	322419395	postgres	2026-10-01 10:52:14.443127	9	t
8	8	add manual payments	SQL	V8__add_manual_payments.sql	1601871717	postgres	2026-10-01 10:52:14.462476	17	t
9	9	internal notifications ledger and add organization email column	SQL	V9__internal_notifications_ledger_and_add_organization_email_column.sql	-1742760906	postgres	2026-10-01 10:52:14.489388	18	t
10	10	alter fee structure table	SQL	V10__alter_fee_structure_table.sql	-449747713	postgres	2026-10-01 10:52:14.517878	13	t
11	11	add section category to classes	SQL	V11__add_section_category_to_classes.sql	1414537560	postgres	2026-10-01 10:52:14.550332	11	t
12	12	add contact fields to organizations	SQL	V12__add_contact_fields_to_organizations.sql	-1441464077	postgres	2026-10-01 10:52:14.577031	9	t
13	13	add coscholastic and performance to results	SQL	V13__add_coscholastic_and_performance_to_results.sql	97602977	postgres	2026-10-01 10:52:14.596845	11	t
14	14	add online to payment method	SQL	V14__add_online_to_payment_method.sql	1390241109	postgres	2026-10-01 10:52:14.61908	5	t
15	15	create password reset tokens table	SQL	V15__create_password_reset_tokens_table.sql	-140640906	postgres	2026-10-01 10:52:14.633485	18	t
16	16	add new enrollment status and drop user id in student profile	SQL	V16__add_new_enrollment_status_and_drop_user_id_in_student_profile.sql	-1581290968	postgres	2026-10-01 10:52:14.660712	5	t
17	17	add middle name to student profiles	SQL	V17__add_middle_name_to_student_profiles.sql	2034662026	postgres	2026-10-01 10:52:14.677022	8	t
18	18	updating gender to enum	SQL	V18__updating_gender_to_enum.sql	1680944258	postgres	2026-10-01 10:52:14.691149	22	t
19	19	add new user role	SQL	V19__add_new_user_role.sql	-1996218401	postgres	2026-10-01 10:52:14.730563	4	t
20	20	add organization id to branch scoped tables	SQL	V20__add_organization_id_to_branch_scoped_tables.sql	161967547	postgres	2026-10-01 10:52:14.741257	91	t
21	21	tenant uniqueness and indexes	SQL	V21__tenant_uniqueness_and_indexes.sql	-401056919	postgres	2026-10-01 10:52:14.846311	20	t
22	22	dynamic rbac	SQL	V22__dynamic_rbac.sql	207170449	postgres	2026-10-01 12:26:30.178613	617	t
23	23	add assignment resource scopes table	SQL	V23__add_assignment_resource_scopes_table.sql	1899516033	postgres	2026-10-03 10:01:53.534979	158	t
24	24	archive academic sessions	SQL	V24__archive_academic_sessions.sql	-81238235	postgres	2026-10-04 12:10:26.906788	111	t
25	25	phase2 score and operations	SQL	V25__phase2_score_and_operations.sql	1506630150	postgres	2026-10-04 12:29:24.551583	130	t
26	26	phase2 communication	SQL	V26__phase2_communication.sql	-1648163209	postgres	2026-10-04 12:29:24.724581	35	t
27	27	phase2 report jobs	SQL	V27__phase2_report_jobs.sql	721140349	postgres	2026-10-04 12:29:24.778024	24	t
28	28	phase3 library	SQL	V28__phase3_library.sql	2087894303	postgres	2026-10-04 12:42:06.18096	88	t
29	29	phase3 audit	SQL	V29__phase3_audit.sql	1012540861	postgres	2026-10-04 12:42:06.322185	21	t
30	30	result override audit	SQL	V30__result_override_audit.sql	-1039076547	postgres	2026-10-05 17:27:25.242603	187	t
31	31	add user other names	SQL	V31__add_user_other_names.sql	1811736535	postgres	2026-10-07 22:43:45.629207	37	t
32	32	adding necessary indexes for optimization	SQL	V32__adding_necessary_indexes_for_optimization.sql	-1930783745	postgres	2026-10-15 10:06:45.751669	209	t
33	33	offline attendance idempotency	SQL	V33__offline_attendance_idempotency.sql	917512571	postgres	2026-10-17 19:03:03.389602	303	t
34	34	new assessment config permissions	SQL	V34__new_assessment_config_permissions.sql	-845023416	postgres	2026-10-18 20:48:34.484288	115	t
35	35	teacher grading context read permissions	SQL	V35__teacher_grading_context_read_permissions.sql	-749346181	postgres	2026-10-19 00:17:02.914643	43	t
36	36	added borrowerStudent to bookloan	SQL	V36__added_borrowerStudent_to_bookloan.sql	-1550580774	postgres	2026-10-21 11:12:27.977082	140	t
37	37	create announcement broadcasts	SQL	V37__create_announcement_broadcasts.sql	-1239278871	postgres	2026-10-22 14:44:57.77069	155	t
38	38	add grade scale permissions	SQL	V38__add_grade_scale_permissions.sql	1587895660	postgres	2026-10-25 01:27:48.92415	126	t
39	39	adding more colums to announcement broadcasts	SQL	V39__adding_more_colums_to_announcement_broadcasts.sql	-2101097299	postgres	2026-10-27 12:05:59.759195	112	t
40	40	announcement worker lifecycle	SQL	V40__announcement_worker_lifecycle.sql	1978597251	postgres	2026-10-27 12:05:59.913229	69	t
41	41	create organization notification settings table	SQL	V41__create_organization_notification_settings_table.sql	736697613	postgres	2026-10-29 17:35:51.388074	54	t
42	42	support ticketing	SQL	V42__support_ticketing.sql	481894074	postgres	2026-10-30 09:25:45.137602	420	t
43	43	add scheduling to broadcasts	SQL	V43__add_scheduling_to_broadcasts.sql	933410220	postgres	2026-10-30 11:10:11.682439	71	t
44	44	update broadcasts status check constraint	SQL	V44__update_broadcasts_status_check_constraint.sql	-619661321	postgres	2026-10-30 11:55:18.683106	45	t
45	45	media assets	SQL	V45__media_assets.sql	-370061992	postgres	2026-10-30 22:35:21.299242	753	t
46	46	legal	SQL	V46__legal.sql	887388778	postgres	2026-11-02 14:45:03.444212	364	t
47	47	add notification target permission	SQL	V47__add_notification_target_permission.sql	1203599453	postgres	2026-11-12 14:24:05.626986	77	t
48	48	add notification admin manage permission	SQL	V48__add_notification_admin_manage_permission.sql	1618218662	postgres	2026-11-12 15:39:09.891337	250	t
49	49	add branch code	SQL	V49__add_branch_code.sql	1478954325	postgres	2026-11-14 13:22:34.230707	241	t
50	50	custom fields and forms	SQL	V50__custom_fields_and_forms.sql	-195071275	postgres	2026-11-15 11:16:33.881872	525	t
51	51	academic scheduling	SQL	V51__academic_scheduling.sql	-222356011	postgres	2026-11-15 14:08:19.786662	386	t
52	52	academic scheduling permissions	SQL	V52__academic_scheduling_permissions.sql	-1204087230	postgres	2026-11-15 14:08:20.242656	163	t
53	53	assessment schedule view permission	SQL	V53__assessment_schedule_view_permission.sql	1701267837	postgres	2026-11-16 08:43:10.166809	183	t
54	54	two factor authentication	SQL	V54__two_factor_authentication.sql	1645372219	postgres	2026-11-18 01:47:38.28967	375	t
55	55	add counter scope to admission config	SQL	V55__add_counter_scope_to_admission_config.sql	1131346526	postgres	2026-11-18 18:00:04.798578	34	t
56	56	tenant lifecycle and deletion	SQL	V56__tenant_lifecycle_and_deletion.sql	-882851827	postgres	2026-11-19 17:03:35.955073	354	t
57	57	school registration email verification	SQL	V57__school_registration_email_verification.sql	-1542368622	postgres	2026-11-21 13:00:44.814764	272	t
58	58	relationship scoped parent portal	SQL	V58__relationship_scoped_parent_portal.sql	-920046181	postgres	2026-11-21 17:45:08.871646	138	t
\.


--
-- Data for Name: grade_scales; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.grade_scales (id, organization_id, name, min_score, max_score, grade_label, remark) FROM stdin;
f0000000-0000-4000-8000-000000000001	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	80.00	100.00	A	Excellent
f0000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	70.00	79.99	B	Very Good
f0000000-0000-4000-8000-000000000003	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	60.00	69.99	C	Good
f0000000-0000-4000-8000-000000000004	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	50.00	59.99	D	Pass
f0000000-0000-4000-8000-000000000005	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	40.00	49.99	E	Weak
f0000000-0000-4000-8000-000000000006	10000000-0000-4000-8000-000000000001	Standard Nigerian Scale	0.00	39.99	F	Fail
f0000000-0000-4000-8000-000000000101	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	80.00	100.00	A	Excellent
f0000000-0000-4000-8000-000000000102	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	70.00	79.99	B	Very Good
f0000000-0000-4000-8000-000000000103	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	60.00	69.99	C	Good
f0000000-0000-4000-8000-000000000104	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	50.00	59.99	D	Pass
f0000000-0000-4000-8000-000000000105	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	40.00	49.99	E	Weak
f0000000-0000-4000-8000-000000000106	10000000-0000-4000-8000-000000000002	Standard Nigerian Scale	0.00	39.99	F	Fail
\.


--
-- Data for Name: internal_notifications; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.internal_notifications (id, organization_id, branch_id, title, message, is_read, target_role, created_at, target_user_id, target_permission) FROM stdin;
6921bef7-1e22-4538-a0be-c7a98a61ea54	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Child Linkage Removal Notification	Your child's linkage has been removed.	f	PARENT	2026-10-17 10:19:54.542716+01	\N	\N
3995bf86-a160-4683-9f4a-cc20aaf5b42b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Class Transfer Notification	Your child Tobi Nwosu has been transferred to a new class section: SS 1A. Please check the student portal for details.	f	PARENT	2026-10-17 13:13:50.904446+01	\N	\N
759430d9-b856-4a7e-bb24-811ef13f6a9b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Child Linkage Notification	You have been linked as a parent/guardian to the student profile: Amara Okafor. Please check the student portal for details.	f	PARENT	2026-10-17 17:10:36.213625+01	\N	\N
d837f3b6-3c07-4b69-a934-4c18b12bbaef	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Child Linkage Removal Notification	Your child's linkage has been removed.	f	PARENT	2026-10-17 17:32:16.960746+01	\N	\N
c4080a11-aed6-410f-b643-44e80da5be63	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Child Linkage Notification	You have been linked as a parent/guardian to the student profile: Amara Okafor. Please check the student portal for details.	f	PARENT	2026-10-17 17:32:25.6778+01	\N	\N
e1add799-e91f-43f0-a30b-1ebef9da8e79	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Student Absence Alert	Your child David Eze was marked absent on 2026-10-17. Please contact the school for more information.	f	PARENT	2026-10-17 19:34:24.377519+01	30000000-0000-4000-8000-000000000009	\N
aca7dd7f-d56e-4270-a001-b09124dc969f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Child Report Result Is Ready	Dear Parent, David's report card has been finalized. Please log in to view the detailed results.	f	PARENT	2026-10-19 22:07:46.489542+01	30000000-0000-4000-8000-000000000009	\N
81ce648a-08b8-4aaa-af54-1b5ee0285140	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Child Report Result Is Ready	Dear Parent, Chioma's report card has been finalized. Please log in to view the detailed results.	f	PARENT	2026-10-19 22:07:46.497545+01	30000000-0000-4000-8000-000000000009	\N
b53b1c44-1e69-45e0-a6a0-6afa804586e5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Child Linkage Notification	You have been linked as a parent/guardian to the student profile: Michael Okike. Please check the student portal for details.	f	PARENT	2026-10-20 16:36:45.503448+01	\N	\N
9bb48201-998a-46b3-adee-aa78177a9c8b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 120000.00 has been generated for student Chioma Okoro.	f	PARENT	2026-10-20 18:45:29.165346+01	\N	\N
3d83853c-a089-41bb-a2ba-e5f8984befcc	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 25000.00 has been generated for student Chioma Okoro.	f	PARENT	2026-10-20 18:45:29.224305+01	\N	\N
fda88616-dd4f-4f96-883c-33c5aec1254e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 120000.00 has been generated for student David Eze.	f	PARENT	2026-10-20 18:45:29.243715+01	\N	\N
151005db-182b-4365-8624-bc7456ee0a07	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 25000.00 has been generated for student David Eze.	f	PARENT	2026-10-20 18:45:29.268619+01	\N	\N
9b026d08-0826-4428-a172-d039199a8f30	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 30000.00 has been generated for student Tobi Nwosu.	t	PARENT	2026-10-20 18:45:29.422216+01	\N	\N
e93034bc-55d5-46ce-beb7-aadcf8bbc8f6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000002	New Student Admission	A new student Patrick Elusie has been admitted. Please check the student portal for details.	t	SCHOOL_OWNER	2026-10-05 19:45:18.958371+01	\N	\N
704b60f9-05ff-40e5-b573-5c985ea5a164	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 180000.00 has been generated for student Tobi Nwosu.	t	SCHOOL_OWNER	2026-10-20 18:45:29.40189+01	\N	\N
72bedff4-26ae-41c3-a153-ecaf70bf8e56	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Student Absence Alert	Your child David Eze was marked absent on 2026-11-03. Please contact the school for more information.	f	PARENT	2026-11-03 14:08:08.185463+01	30000000-0000-4000-8000-000000000009	\N
cf5680f7-7084-4585-9f42-f6170addce06	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:13:56.299611+01	\N	NOTIFICATION_ADMIN_MANAGE
87023a7c-2a38-4109-9765-984a9206a392	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:09:00.652295+01	\N	NOTIFICATION_ADMIN_MANAGE
8fb8cb06-e727-41d5-90f6-abfda4529f3c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:09:00.589171+01	\N	NOTIFICATION_ADMIN_MANAGE
88c8d26b-2e3a-46f0-b86f-544e800b7e73	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:05:46.331518+01	\N	NOTIFICATION_ADMIN_MANAGE
650a4a4e-0117-413c-90b6-2f5182e6aab9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:05:46.195294+01	\N	NOTIFICATION_ADMIN_MANAGE
31bded40-4203-46e2-8ff5-0c55620a6cd3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student Chinedu Eze has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:01:10.357187+01	\N	NOTIFICATION_ADMIN_MANAGE
6f19e4a3-39ca-4bfd-bf52-5caf0aec468c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student Chinedu Eze has been admitted. Please check the student portal for details.	t	\N	2026-11-16 09:59:57.914594+01	\N	NOTIFICATION_ADMIN_MANAGE
2065be12-addb-4c8d-9fb7-9d2d4ce82a8a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission (Bulk Import)	Student Wisdom Anele imported successfully.	t	ADMIN	2026-10-17 16:55:50.255992+01	\N	\N
6002b8f0-5b13-47c2-a57b-77af8421d86a	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission (Bulk Import)	Student Michael Okike imported successfully.	t	ADMIN	2026-10-17 16:55:50.208988+01	\N	\N
80973f03-b1d8-4eee-ba0c-9dca7c86f7b3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student Prestige Chuks has been admitted. Please check the student portal for details.	t	ADMIN	2026-10-17 12:58:37.308013+01	\N	\N
ab8a0b8e-fb31-470a-b011-a1c22407d587	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 30000.00 has been generated for student Amara Okafor.	t	PARENT	2026-10-20 18:45:29.374529+01	\N	\N
8a7b79a5-3da7-4832-a30c-3069a5c81214	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 30000.00 has been generated for student Samuel Obi.	t	PARENT	2026-10-20 18:45:29.325529+01	\N	\N
9cc5ef93-0f20-4f00-82d9-8d9471debe60	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 180000.00 has been generated for student Samuel Obi.	t	PARENT	2026-10-20 18:45:29.300193+01	\N	\N
ba26c2ab-b67f-4e95-92db-05c646f100d9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Fee Invoice Generated Successfully	A new fee invoice of 180000.00 has been generated for student Amara Okafor.	t	PARENT	2026-10-20 18:45:29.344528+01	\N	\N
fea741e8-404e-4f0c-9ebd-169adc7136a4	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Account Onboarding: Emmanuel Elusie	A new account for Emmanuel Elusie has been created. Please check email address for portal details.	t	\N	2026-11-19 21:42:56.651587+01	\N	NOTIFICATION_ADMIN_MANAGE
56b032eb-50d7-4f11-bfd8-3299ecda1bd6	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:37:50.429278+01	\N	NOTIFICATION_ADMIN_MANAGE
432205de-5be7-452a-bc4b-890a0137b16b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:37:50.329129+01	\N	NOTIFICATION_ADMIN_MANAGE
093a6093-2883-43aa-8c7b-6be28f2da58d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:31:54.23231+01	\N	NOTIFICATION_ADMIN_MANAGE
83491423-6dfc-4bad-8036-a962390f10f4	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:31:54.118588+01	\N	NOTIFICATION_ADMIN_MANAGE
815bb643-b1b8-4c51-9a57-7385933f15d1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:27:00.552415+01	\N	NOTIFICATION_ADMIN_MANAGE
c2e9c8f3-b205-4a6e-862b-c1436ec59a77	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:27:00.501744+01	\N	NOTIFICATION_ADMIN_MANAGE
ee54f3c2-4b93-4073-9836-1b10a2217867	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:24:19.087448+01	\N	NOTIFICATION_ADMIN_MANAGE
fd9ba76a-0f9b-40fc-8f76-78f2a40161d8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:24:19.02828+01	\N	NOTIFICATION_ADMIN_MANAGE
d7c97d5f-ae68-4b34-bb3a-c35f3a8c4727	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:20:52.582617+01	\N	NOTIFICATION_ADMIN_MANAGE
7802b84e-ccc8-4fea-9a97-8c39d25a423d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:20:52.418903+01	\N	NOTIFICATION_ADMIN_MANAGE
350a1ae1-74f0-426d-a9ba-b166989e8bd2	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:16:57.013049+01	\N	NOTIFICATION_ADMIN_MANAGE
93e7365a-8562-4051-95b9-4190a7f07841	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestOne Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:16:56.939436+01	\N	NOTIFICATION_ADMIN_MANAGE
be7efb7b-a22c-41dd-809c-97bab75b3e42	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	New Student Admission	A new student TestTwo Candidate has been admitted. Please check the student portal for details.	t	\N	2026-11-16 10:13:56.473449+01	\N	NOTIFICATION_ADMIN_MANAGE
764965b7-48bd-47f0-9964-2663a08bcdf8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	See me in my office	Hello, See me in my office now	f	TEACHER	2026-11-21 14:20:14.154975+01	\N	\N
07da7f5b-d3c8-45c4-a27c-772b4ba96cff	5d341369-4db2-4715-b320-af88032b233b	\N	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	f	\N	2026-11-21 17:07:21.537091+01	\N	\N
d06d5385-c770-4cb3-9bc1-9b012858cfe2	10000000-0000-4000-8000-000000000002	\N	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	f	\N	2026-11-21 17:07:21.537091+01	\N	\N
60b4da43-8f21-4bbd-8870-62c88c93a005	62efdf94-efb5-4af4-93d5-12ca880dcc77	\N	TEST NOTIFICATION FROM THE CREATOR	𝐈𝐍𝐕𝐄𝐒𝐓𝐌𝐄𝐍𝐓 𝐎𝐏𝐏𝐎𝐑𝐓𝐔𝐍𝐈𝐓𝐘 𝐅𝐎𝐑 𝐆𝐑𝐎𝐖𝐓𝐇-𝐎𝐑𝐈𝐄𝐍𝐓𝐄𝐃 𝐁𝐔𝐒𝐈𝐍𝐄𝐒𝐒𝐄𝐒⁣ ⁣ \nWe are a reputable group of investors based in Saudi Arabia, seeking to partner with innovative businesses and startups that demonstrate high growth potential.⁣ ⁣ If you're a founder or entrepreneur looking to scale your business, we invite you to submit your pitch deck to 𝐦𝐚𝐥𝐢𝐧𝐝𝐚.𝐫𝐨𝐬𝐞.𝐜𝐚𝐫𝐥𝐨𝐬@𝐠𝐦𝐚𝐢𝐥.𝐜𝐨𝐦 for consideration.⁣ ⁣ We offer significant investment capital and strategic support to help take your business to the next level.	f	\N	2026-11-21 17:07:21.5381+01	\N	\N
\.


--
-- Data for Name: legal_acceptances; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.legal_acceptances (id, version_id, organization_id, user_id, scope, content_hash, ip_address, user_agent, accepted_at) FROM stdin;
\.


--
-- Data for Name: legal_document_versions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.legal_document_versions (id, document_id, version_label, status, content, rendered_content, content_hash, change_summary, effective_date, published_at, published_by, created_by, created_at, updated_at) FROM stdin;
2f4b2111-e89b-4e1a-b755-84359aab3c9b	b5a272ad-803c-4cfd-9145-dbeae5907e6e	1.0	DRAFT	# Terms of Service\n\n**{{service_name}}** is operated by **{{company_name}}** ("we", "us", "our"){{company_registration_line}}, of {{company_address}}.\n\n**Effective date: {{effective_date}}**\n\nPlease read these Terms of Service ("Terms") carefully. By signing in to, or otherwise using, {{service_name}} (the "Service"), you agree to them. If you do not agree, do not use the Service.\n\n## 1. What the Service is\n{{service_name}} is a cloud-based school management platform. Each school ("School") has its own private workspace in which it manages, among other things: students and their guardians, staff, classes and academic sessions, attendance, assessments and results, fee billing and payments, announcements and messages, a document and logo library, and support requests to us.\n\n## 2. Who these Terms apply to\nThese Terms apply to every person who uses the Service: school owners and administrators, teachers and other staff, parents and guardians, and students ("Users").\n- **Schools** also sign our Master Service Agreement and Data Processing Agreement, which govern the School's account, fees and data. If these Terms conflict with the Master Service Agreement for a School, the Master Service Agreement prevails for that School.\n- **Your School decides who you are.** Your School creates your account and decides what you can see and do. We do not decide who may be a student, parent or staff member of a School.\n\n## 3. Accounts and security\n- You must give accurate information and keep it up to date.\n- Keep your password and any reset links private. You are responsible for activity under your account, unless it results from our failure to protect the Service.\n- Tell your School administrator, or us, immediately if you think your account has been used by someone else.\n- You must be at least 18 to hold your own account. Students under 18 use the Service only through the School and, where the School decides, with a parent or guardian's consent (see section 5).\n\n## 4. Roles: who is responsible for what\n- **The School is the "data controller"** of the student, parent, staff, academic, attendance and financial records it enters. The School decides why and how they are used.\n- **We act as the School's "data processor"** for those records, following the School's instructions as set out in the Data Processing Agreement.\n- **We are the data controller** only for account, billing, security, support and website information about our customers and Users, as described in our Privacy Policy.\n\n## 5. Children\nMost student records concern children. The School is responsible for having the lawful basis, and any parental or guardian consent required by law, before entering a child's information or sending a child's information to a parent, guardian or other recipient through the Service. We will not use children's information for advertising or profiling.\n\n## 6. What you may and may not do\nYou must not:\n- use the Service for anything unlawful, or to harass, threaten, defraud or discriminate against anyone;\n- access, or try to access, another School's workspace or data, or any account that is not yours;\n- probe, scan or test the Service's security, or bypass its limits (including rate limits), unless we have given written permission;\n- upload malware, or content that infringes someone's rights, is unlawful, or is sexually explicit or abusive. Files you upload to the document and logo library may be scanned and rejected;\n- use automated means (bots, scrapers) to extract data, or overload the Service;\n- copy, resell, reverse-engineer or build a competing service from the Service, except where the law allows it;\n- send announcements, SMS or WhatsApp messages that are spam, that you have no right to send, or that break the rules of the messaging providers or the law.\n\nWe may suspend or limit an account, or remove content, where we reasonably believe these rules have been broken or the Service or other Users are at risk. We will tell the School's administrator where we can.\n\n## 7. Announcements and messages\nSchools can send email, SMS, WhatsApp and in-app messages through the Service. The School is solely responsible for the content of its messages and for having the right to contact each recipient. Delivery depends on third-party carriers and providers and cannot be guaranteed; the Service records the delivery status of each message so the School can see what was sent and what failed.\n\n## 8. Fees and payments\n- **School subscription fees** are set out in the School's order form and Master Service Agreement. Our {{refund_policy_name}} explains refunds.\n- **School fees paid by parents or students** are payments to the School, not to us. We provide the tool that records and reconciles them. Card and bank payments are processed by our payment partner (Paystack, or any replacement we tell you about); we do not store full card numbers. Disputes about school fees, receipts or refunds are between the payer and the School.\n- Payment providers may charge their own fees; those are not refundable by us.\n\n## 9. Your content and our content\n- **Your content** (records, messages, files, logos) stays yours or your School's. You give us the limited permission needed to host, back up, process and display it to operate the Service.\n- **Our content** (the software, design, documentation and trademarks) belongs to us or our licensors. We give you a limited, non-exclusive, non-transferable right to use the Service under these Terms.\n- If you send us feedback, we may use it to improve the Service without owing you anything.\n\n## 10. Support\nYou can contact support through the Help & Support section of the Service. Support requests, and anything you attach, are stored in the Service and are visible to our support staff and, for their own School, to authorised people at that School. Please do not put passwords or card numbers in a support request.\n\n## 11. Availability and changes\nWe work to keep the Service available, but we do not promise it will be uninterrupted or error-free. We may maintain, change or discontinue features. If we make a change that materially reduces what a School paid for, the Master Service Agreement explains the School's options.\n\n## 12. Ending your use\n- You may stop using the Service at any time. A School may end its relationship with us as set out in its Master Service Agreement.\n- We may suspend or end access under section 6 or if these Terms are breached.\n- What happens to School data after the relationship ends is set out in the Data Processing Agreement and Master Service Agreement. Individual requests to correct or delete personal data are explained in the Privacy Policy.\n\n## 13. Our responsibility to you\n- The Service is provided "as is" and "as available". To the extent the law allows, we give no implied warranties.\n- To the extent the law allows, we are not liable for indirect or consequential loss, lost profits, or lost data caused by events outside our reasonable control, or for what Users or Schools do with the Service.\n- Nothing in these Terms limits liability that cannot lawfully be limited, including for fraud or for death or personal injury caused by negligence.\n- For Schools, the limits of liability in the Master Service Agreement apply.\n\n## 14. Changes to these Terms\nWe may update these Terms. If a change is important we will tell you in the Service or by email and, where the law or our process requires it, ask you to accept the new version. Using the Service after the effective date means you accept the updated Terms.\n\n## 15. Governing law and disputes\nThese Terms are governed by the laws of **{{governing_law}}**. The courts of **{{jurisdiction_city}}** have exclusive jurisdiction, subject to any dispute-resolution process in a School's Master Service Agreement and to any mandatory rights you have under consumer or data-protection law.\n\n## 16. Contact\n{{company_name}}, {{company_address}}. Email: {{legal_email}}. Support: {{support_email}}.\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.802247+01	2026-11-02 14:47:37.802247+01
f67ee537-afb1-47bc-9eed-0aa9d55f0cc6	4e6d7637-df97-4c00-a7fa-67472283ebe4	1.0	DRAFT	# Privacy Policy\n\n**Effective date: {{effective_date}}**\n\n{{company_name}} ("we", "us") runs {{service_name}}, a school management platform. This policy explains what personal data we handle, why, who we share it with, how long we keep it, and how you can access, correct or ask us to delete it. It follows the Nigeria Data Protection Act 2023 and applicable regulations of the Nigeria Data Protection Commission ("NDPC").\n\n## 1. Two different roles\n1. **For School records, we are a processor.** A School uses {{service_name}} to manage its students, parents or guardians, staff, classes, attendance, results, fees and messages. The **School decides why and how** that information is used (the School is the controller); we process it only on the School's instructions under a Data Processing Agreement. If you are a parent, guardian, student or teacher and your question is about your child's or your own *school record*, the School is your first point of contact, and we will help the School respond.\n2. **For our own purposes, we are the controller.** This covers: school-owner and administrator accounts and billing, sign-in and security records, support requests, the information people send us through our website or forms, and our own legal obligations.\n\n## 2. What we collect\n**About people in a School workspace (we process for the School):**\n- *Students:* admission number, name, date of birth, gender, enrolment status and history, class and branch, links to parents or guardians, attendance, assessments, results and report cards, fee bills, payments and receipts, library records.\n- *Parents and guardians:* name, email, phone, relationship to the student, fee payments made, messages received.\n- *Staff and users:* name, email, phone, role and permissions, last sign-in, actions recorded in audit logs.\n- *School content:* announcements, files and documents the School uploads (including its logo), and spreadsheets uploaded to import data.\n\n**About our customers and Users (we are the controller):**\n- *Account and security:* email, name, phone, password (stored only as a one-way hash), sign-in times, technical details such as IP address, device identifier and browser, and security and rate-limiting events.\n- *Billing:* School name, contact, invoices and payment status. Card and bank details are collected and held by our payment partner, not by us.\n- *Support:* the content of support tickets, attachments and our replies.\n- *Privacy requests:* the details you give us to make a request and our records of dealing with it.\n\nWe do not intend to collect special categories of personal data (for example health, religion or biometric data). Please tell your School not to enter such data unless it has a lawful basis and a specific need.\n\n## 3. Why we use it, and our lawful basis\n| Purpose | Basis |\n|---|---|\n| Provide and secure the Service to Schools and Users | Contract; our legitimate interests in security |\n| Process School records on a School's instructions | The School's lawful basis, as controller |\n| Take payments and keep financial records | Contract; legal obligation |\n| Send service messages (verification, password reset, notices) | Contract; legitimate interests |\n| Send messages a School asks us to send (announcements, SMS, WhatsApp, email) | The School's lawful basis, as controller |\n| Provide support and improve the Service | Legitimate interests |\n| Detect fraud, abuse and security incidents; keep audit logs | Legitimate interests; legal obligation |\n| Respond to your rights requests and to regulators | Legal obligation |\n\nWhere we rely on consent, you can withdraw it at any time without affecting what happened before.\n\n## 4. Children\nStudent records concern children. Schools must have the lawful basis and any parental or guardian consent that the law requires before adding a child's data. We do not use children's information for advertising or profiling, and we do not sell it.\n\n## 5. Who we share data with\nWe share data only as needed to run the Service:\n- **The School** that the data belongs to, and the people it authorises.\n- **Service providers (sub-processors)**, under written contracts: payment processing (Paystack); SMS and WhatsApp delivery (Termii, Sendchamp, Twilio, Africa's Talking, as selected for your messages); email delivery ({{email_provider}}); bot protection (Google reCAPTCHA, where enabled); and hosting and infrastructure ({{hosting_provider}}). The current list is in Annex C of our Data Processing Agreement.\n- **Authorities**, where the law requires it or to protect rights and safety.\n- **A successor**, if our business is sold or reorganised, under the same protections.\nWe do not sell personal data.\n\n## 6. International transfers\nSome providers process data outside Nigeria. We transfer personal data abroad only where the destination offers adequate protection or the law's other conditions are met, such as contractual safeguards.\n\n## 7. How long we keep data\n- **School records:** for as long as the School is our customer, then returned or deleted as set out in the Data Processing Agreement.\n- **Financial and tax records:** for {{retention_financial_years}} years, as the law requires.\n- **Security and audit logs:** for {{retention_log_months}} months.\n- **Support tickets:** for {{retention_support_months}} months after they are closed.\n- **Privacy request records:** for {{retention_requests_years}} years, to show we dealt with them.\n- **Backups:** deleted information drops out of backups within {{backup_purge_days}} days.\n\n## 8. Security\nWe use measures that include: strict separation between Schools' data; role-based permissions inside each School; passwords stored only as one-way hashes; time-limited sign-in tokens; rate limiting and anti-abuse controls; audit logging; private storage for uploaded files with checks on file type; and access controls for our staff. No system is perfectly secure. We will tell the affected School, and where required the NDPC and affected people, if a breach puts personal data at risk.\n\n## 9. Your rights\nSubject to the law, you may ask to: **access** your personal data; **correct** it; **delete** it; **restrict** or **object to** its use; and receive it in a **portable** format. You may also withdraw consent, and complain to the NDPC at any time.\n\n## 10. How to ask us to delete your data (or use any other right)\n**Choose any one of these routes:**\n1. **Signed in?** Open *Help & Support* or *Privacy* in the app and choose "Request my data" or "Delete my data".\n2. **Not signed in?** Use the public form at {{website_url}}/privacy/data-request. (It sends your request to our privacy team; you receive a reference number by email.)\n3. **By email:** write to **{{privacy_email}}** with the subject "Data request".\n\n**Please tell us:** your name and the email or phone number on the account; whether it concerns you, your child, or a student; the School concerned; what you want (access, correction, deletion, restriction, portability or objection); and any details that help us find the data.\n\n**What happens next**\n- We send you a **reference number** straight away.\n- We **check your identity** (and, for a child, that you are the parent or guardian) so that nobody can delete or see someone else's data. We may ask for more information.\n- We **reply within {{request_response_days}} days** of receiving your request, or tell you why we need longer and by when.\n- **If the data is School records,** we pass your request to the School, which decides, and we carry out the School's instruction. We will tell you we have done so.\n- **If the data is ours** (for example your account), we delete or anonymise it, and tell you when it is done.\n- **Some data cannot be deleted immediately:** records we must keep by law (for example financial records and certain security logs), data needed to defend a legal claim, and data in backups, which is removed on the normal backup cycle. We will tell you what we kept and why.\n- Requests are **free**, unless they are clearly unfounded or excessive, in which case the law allows us to charge a reasonable fee or refuse, and we will explain.\n- If you are unhappy with our answer, contact {{privacy_email}} or complain to the **Nigeria Data Protection Commission**.\n\n## 11. Cookies and similar technologies\nThe Service uses only what it needs to work, such as sign-in tokens and your chosen branch or school. {{cookie_statement}}\n\n## 12. Changes to this policy\nWe will post the updated policy with a new effective date, and tell you about important changes in the Service or by email.\n\n## 13. Contact\nData protection contact: {{dpo_name}}, {{privacy_email}}. {{company_name}}, {{company_address}}. {{ndpc_registration_line}}\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.834959+01	2026-11-02 14:47:37.834959+01
87c2c522-b2e9-4f55-86a5-5563d93e0f08	2f1ba949-53f0-4423-878d-40507c8c182d	1.0	DRAFT	# Data Processing Agreement\n\n**Effective date: {{effective_date}}**\n\nThis Data Processing Agreement ("DPA") is between the school that accepts it in {{service_name}} (the **"School"**, the **Controller**) and **{{company_name}}**{{company_registration_line}}, of {{company_address}} (the **"Provider"**, the **Processor**). It forms part of the Master Service Agreement and is entered into under the Nigeria Data Protection Act 2023 and applicable NDPC regulations (together, **"Data Protection Law"**).\n\n## 1. Definitions\nTerms such as *personal data*, *processing*, *controller*, *processor*, *data subject* and *personal data breach* have the meanings in Data Protection Law. **"School Personal Data"** means personal data that the School, its staff, parents or students enter into or generate through the Service, as described in Annex A.\n\n## 2. Roles and instructions\n2.1 The School is the controller of School Personal Data and the Provider is its processor.\n2.2 The Provider will process School Personal Data **only on the School's documented instructions**, which are: this DPA, the Master Service Agreement, and the School's use and configuration of the Service. The Provider will tell the School if it believes an instruction breaches Data Protection Law.\n2.3 The Provider will not use School Personal Data for its own purposes, for advertising, or for profiling, and will not sell it.\n2.4 The School is responsible for the lawfulness of the data it enters, for having a lawful basis and any consent required (including parental or guardian consent for children), and for the accuracy of its instructions.\n\n## 3. Confidentiality and personnel\nThe Provider will ensure that everyone who may access School Personal Data is bound by confidentiality, is trained on data protection, and has access only where their job requires it.\n\n## 4. Security\nThe Provider will keep the technical and organisational measures in **Annex B**, which it may update as long as protection does not materially decrease.\n\n## 5. Sub-processors\n5.1 The School gives general authorisation for the sub-processors in **Annex C**.\n5.2 The Provider will give at least **{{subprocessor_notice_days}} days' notice** (by email or in the Service) before adding or replacing a sub-processor. The School may object on reasonable data-protection grounds within that time; if the parties cannot resolve it, the School may end the affected part of the Service and receive a pro-rata refund of prepaid fees for it.\n5.3 The Provider will bind each sub-processor to obligations that are no less protective than this DPA and remains responsible for their performance.\n\n## 6. International transfers\nThe Provider will transfer School Personal Data outside Nigeria only where Data Protection Law allows it, for example to a country with adequate protection or with appropriate contractual safeguards, and will give the School information on request about the transfers made.\n\n## 7. Helping the School with data subject requests\n7.1 The Service lets the School access, correct, export and delete much of its data itself.\n7.2 If a data subject contacts the Provider about School Personal Data, the Provider will not answer on its own account except to say that the request has been passed to the School, and will forward it to the School promptly.\n7.3 The Provider will give reasonable help so the School can answer requests (access, correction, deletion, restriction, portability, objection) within the time the law allows. The School's instructions on a request will be carried out within **{{dsr_assistance_days}} days**.\n\n## 8. Personal data breaches\n8.1 The Provider will notify the School **without undue delay and within {{breach_notice_hours}} hours** after becoming aware of a personal data breach affecting School Personal Data.\n8.2 The notice will, as far as then known, describe the nature of the breach, the data and people affected, likely consequences, and the measures taken or proposed, and will be updated as more is learned.\n8.3 The School is responsible for deciding whether to notify the NDPC and data subjects, and the Provider will give the information and help it reasonably needs to do so within the time the law requires.\n\n## 9. Assistance and records\nThe Provider will assist the School, taking into account the nature of processing, with data protection impact assessments and with consultation of the regulator, and will keep records of its processing activities for the School.\n\n## 10. Audits\nThe Provider will give the School the information needed to show compliance and will allow audits, at the School's cost, no more than **once a year** (unless there has been a breach or a regulator requires it), on reasonable notice, during business hours, and subject to confidentiality and to protecting other customers' data.\n\n## 11. Return and deletion\n11.1 While the School's account is active, the School can export its data through the Service.\n11.2 When the Master Service Agreement ends, the Provider will, at the School's choice, **return** School Personal Data in a common format and then **delete** it, within **{{data_return_days}} days**, except where law requires the Provider to keep a copy, in which case the Provider will protect it and process it only for that purpose.\n11.3 Deleted data is removed from backups within **{{backup_purge_days}} days**.\n11.4 On request the Provider will confirm deletion in writing.\n\n## 12. Liability and term\nThis DPA lasts as long as the Provider processes School Personal Data. Liability under this DPA is subject to the limits in the Master Service Agreement, except where the law does not allow limitation.\n\n## 13. Order of precedence and governing law\nIf this DPA conflicts with the Master Service Agreement on the processing of personal data, this DPA prevails. This DPA is governed by the law of **{{governing_law}}**.\n\n---\n\n## Annex A - Description of the processing\n- **Subject matter and purpose:** providing the {{service_name}} school management platform to the School.\n- **Duration:** the term of the Master Service Agreement and the return/deletion period in section 11.\n- **Nature of processing:** hosting, storage, retrieval, display, transmission (including email, SMS and WhatsApp messages sent on the School's instruction), backup, and deletion.\n- **Categories of data subjects:** students; parents and guardians; teachers and other staff; school administrators and other users.\n- **Categories of personal data:**\n  - Students: admission number, name, date of birth, gender, enrolment status and history, class and branch, parent links, attendance, assessment results, fee bills and payments, library records.\n  - Parents and guardians: name, email, phone, relationship, payments made.\n  - Staff and users: name, email, phone, role and permissions, sign-in time, audit-log entries.\n  - School content: announcements, documents, images and logos, uploaded spreadsheets, support requests.\n- **Special categories:** none intended. The School must not enter them unless it has a lawful basis and has told the Provider in writing.\n- **Frequency:** continuous, for the duration of the Service.\n\n## Annex B - Security measures\n1. **Tenant isolation:** each School's data is logically separated, and every request is tied to the School of the signed-in user.\n2. **Access control:** role-based permissions inside each School; platform-staff access limited by separate permissions and recorded.\n3. **Authentication:** passwords stored only as one-way hashes; short-lived access tokens and refresh tokens; password-reset links that expire.\n4. **Abuse protection:** rate limiting by address and device, request validation, and optional bot protection.\n5. **Audit logging:** security-relevant and administrative actions are recorded.\n6. **Files:** uploaded files are stored privately (never in a public folder), served only through authorised requests, checked for file type, size and, where enabled, scanned for malware.\n7. **Data in transit and at rest:** {{encryption_statement}}\n8. **Backups and recovery:** {{backup_statement}}\n9. **Incident response:** documented procedure for detecting, containing and reporting incidents (section 8).\n10. **Personnel:** confidentiality commitments and access on a need-to-know basis.\n11. **Development:** database changes are versioned and reviewed; secrets are kept outside source code in production.\n\n## Annex C - Sub-processors\n| Sub-processor | Purpose | Location |\n|---|---|---|\n| Paystack | Card and bank payment processing for fees | {{paystack_location}} |\n| Termii / Sendchamp / Twilio / Africa's Talking | SMS and WhatsApp delivery (as configured for the School's messages) | {{messaging_location}} |\n| {{email_provider}} | Email delivery | {{email_location}} |\n| Google reCAPTCHA (where enabled) | Bot protection on forms | United States |\n| {{hosting_provider}} | Hosting, storage and backups | {{hosting_location}} |\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.856069+01	2026-11-02 14:47:37.856069+01
4f369f8d-b455-415c-a6ce-149eb24249a9	f1cffe51-b8b3-4005-b1e3-bc9b0245585b	1.0	DRAFT	# Refund Policy\n\n**Effective date: {{effective_date}}**\n\nThis policy explains when {{company_name}} refunds money paid for {{service_name}}. It covers two different kinds of payment, so please check which one applies to you.\n\n## Part A - School subscription fees (paid by a School to us)\n**1. Cooling-off period.** A School's first purchase of a subscription may be cancelled within **{{refund_window_days}} days** of the start date for a full refund of the subscription fee, provided the School has not sent messages or used pay-as-you-go credits (see 4).\n\n**2. After the cooling-off period.** Subscription fees for the current billing period ({{billing_cycle}}) are not refundable once the period has started, except where this policy or the law says otherwise. A School may cancel at any time; access continues to the end of the period already paid for and the subscription will not renew.\n\n**3. When we will refund (or credit) regardless of the cooling-off period:**\n- we charged you in error or twice;\n- the Service was unavailable for a material period, in line with the service levels in your Master Service Agreement (any service credit is applied as the Master Service Agreement says, and the refund is the remedy if credits cannot be used);\n- we removed or materially reduced a feature you rely on and you end the subscription as a result (a pro-rata refund for the unused period);\n- you object to a new sub-processor and end the affected Service under the Data Processing Agreement (a pro-rata refund).\n\n**4. Usage-based charges are not refundable once used.** SMS and WhatsApp messages, and any other pay-as-you-go credit, are bought from carriers on your behalf. Credit that has been used or sent is non-refundable, even if a message could not be delivered to a handset. Unused prepaid credit can be refunded within {{credit_refund_days}} days of purchase.\n\n**5. Setup, onboarding and data-migration fees** are non-refundable once the work has started.\n\n**6. Taxes and provider fees.** Taxes are refunded only as the tax authority allows. Fees charged by payment providers are not refundable by us.\n\n## Part B - School fees paid by parents or students (paid to the School)\n{{service_name}} records and reconciles fees, but **those payments are made to the School, not to us.** We are not responsible for deciding whether a school fee is refundable.\n- Ask the School for a refund of school fees, tuition, levies or other charges, using its own policy.\n- If the School agrees, it records the adjustment in the Service. Where the original payment was made through Paystack, refunds follow the payment provider's rules and timelines.\n- Payment-provider processing charges may not be recoverable.\n- If you think a payment was taken incorrectly (for example you were charged twice by mistake), contact the School first and, if you need help, {{support_email}} with the payment reference.\n\n## How to ask for a refund\nWrite to **{{billing_email}}** (School administrators can also use *Help & Support* in the Service), with the School name, invoice or payment reference, and the reason. We reply within **{{refund_response_days}} business days**.\n\n## How refunds are paid\nApproved refunds are paid to the original payment method, or by bank transfer if that is not possible, within **{{refund_payment_days}} business days** of approval, in the currency originally paid.\n\n## Chargebacks\nPlease contact us before disputing a charge with your bank; we can usually resolve it faster. We may suspend an account while a chargeback is open.\n\n## Changes\nWe may update this policy. A change applies to purchases made after its effective date.\n\nContact: {{company_name}}, {{company_address}}. {{billing_email}}.\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.869681+01	2026-11-02 14:47:37.869681+01
c17c033b-8cb9-47db-b345-4eb4a7817262	f85524ce-5850-4f37-8495-c7b58558faf2	1.0	DRAFT	# Master Service Agreement\n\n**Effective date: {{effective_date}}**\n\nThis Master Service Agreement ("MSA") is between **{{company_name}}**{{company_registration_line}}, of {{company_address}} (the **"Provider"**) and the school that accepts it in {{service_name}} (the **"School"**). The person who accepts it for the School confirms they are authorised to bind the School.\n\n## 1. The Service\n1.1 The Provider will give the School access to {{service_name}}, a cloud-based school management platform (the **"Service"**), as described in the applicable order form or plan.\n1.2 The Service may include: student, parent and staff management; academic sessions and classes; attendance; assessments and results; fee billing and payments; announcements by email, SMS, WhatsApp and in-app message; a document and logo library; support ticketing; and reports.\n1.3 The School's **order form** (or selected plan) lists the plan, number of branches or students, prices, billing cycle and term. If it conflicts with this MSA, the order form prevails on commercial terms and this MSA on everything else.\n\n## 2. Documents that form the agreement\nThis MSA, the order form, the **Data Processing Agreement**, the **Terms of Service** (which bind each User), and the **Refund Policy**. If they conflict, the order is: order form (commercial terms only), Data Processing Agreement (personal data), this MSA, the Refund Policy, then the Terms of Service.\n\n## 3. Term and renewal\nThe agreement starts on the effective date and continues for the initial term in the order form. It renews for successive periods of the same length unless either party gives **{{renewal_notice_days}} days' written notice** before the end of the current period.\n\n## 4. Fees and payment\n4.1 The School will pay the fees in the order form. Fees are invoiced in advance for each billing period ({{billing_cycle}}) unless the order form says otherwise, and are payable within **{{payment_terms_days}} days** of the invoice.\n4.2 Usage-based charges (for example SMS and WhatsApp credits) are charged as used or bought in advance, as the order form says.\n4.3 Amounts are exclusive of taxes, which the School will pay where applicable.\n4.4 If an undisputed invoice is more than **{{late_suspension_days}} days** overdue, the Provider may, after written notice, suspend the Service until payment, and may charge interest on late amounts at the rate allowed by law.\n4.5 The Provider may change prices for a renewal period by giving at least **{{price_change_notice_days}} days' notice** before renewal.\n4.6 Refunds are governed by the Refund Policy.\n\n## 5. Service levels and support\n5.1 The Provider will use reasonable efforts to make the Service available **{{uptime_percentage}}%** of each calendar month, excluding scheduled maintenance announced in advance, events outside its reasonable control, and problems caused by the School or its internet access.\n5.2 If availability falls below that level, the School's sole remedy is a service credit of **{{service_credit_percentage}}%** of that month's subscription fee for each full {{service_credit_step}} of shortfall, up to a maximum of 100% of that month's fee, claimed within 30 days of the month-end, unless the Refund Policy or law gives a better remedy.\n5.3 The School can raise support requests through *Help & Support* in the Service. The Provider will respond within the target times in the table below during {{support_hours}}:\n\n| Priority | Examples | First response target |\n|---|---|---|\n| Urgent | Service unavailable, data security incident | {{response_urgent}} |\n| High | Major feature unusable, no workaround | {{response_high}} |\n| Normal | Minor fault, question | {{response_normal}} |\n| Low | Request or suggestion | {{response_low}} |\n\n## 6. The School's responsibilities\nThe School will: keep its account details and administrators' access secure; make sure its Users follow the Terms of Service; enter accurate data and have the lawful basis and any consent required to do so (including for children); be responsible for the content of its announcements and messages; and tell the Provider promptly of any suspected unauthorised access.\n\n## 7. Data protection\nThe Data Processing Agreement applies to personal data that the Provider processes for the School. The School is the controller and the Provider is the processor of School data. The Provider will not access School data except to run, support, secure and improve the Service, to comply with law, or as the School instructs.\n\n## 8. Security and insurance\n8.1 The Provider will maintain the security measures described in the Data Processing Agreement.\n8.2 The Provider will maintain **cyber liability insurance** with cover of at least **{{insurance_cover_amount}}** per claim with a reputable insurer for the term of this MSA, and will give the School a certificate of insurance on reasonable request. See also the Provider's published *Cyber Liability Insurance and Security Assurance Statement*.\n\n## 9. Intellectual property\n9.1 The Provider owns the Service and all rights in it. The School gets a limited, non-exclusive, non-transferable right to use it during the term.\n9.2 The School owns its data and content. It gives the Provider the limited right needed to host, process and display it to provide the Service.\n9.3 Neither party gets any other right in the other's intellectual property.\n\n## 10. Confidentiality\nEach party will keep the other's non-public information confidential, use it only for this agreement, and protect it with at least reasonable care. This does not cover information that is public, already known, independently developed, or that must be disclosed by law (with notice where lawful). It continues for **{{confidentiality_years}} years** after the agreement ends.\n\n## 11. Warranties\n11.1 Each party confirms it has the authority to enter into this MSA.\n11.2 The Provider will provide the Service with reasonable skill and care.\n11.3 Except as stated, the Service is provided "as is" and the Provider disclaims all other warranties to the extent the law allows. It does not warrant that the Service will be uninterrupted or error-free, or that messages will be delivered by third-party networks.\n\n## 12. Indemnity\n12.1 **By the Provider:** the Provider will defend the School against a third-party claim that the Service, as supplied, infringes that third party's intellectual property rights, and pay damages and costs finally awarded or agreed, if the School gives prompt notice, lets the Provider control the defence, and cooperates.\n12.2 **By the School:** the School will defend the Provider against third-party claims arising from the School's data or content, or from the School's breach of its data-protection duties (including entering data without a lawful basis), on the same conditions.\n\n## 13. Limitation of liability\n13.1 Nothing limits liability that the law does not allow to be limited, including for fraud, death or personal injury caused by negligence.\n13.2 Neither party is liable for indirect or consequential loss, or loss of profit, revenue or goodwill.\n13.3 Each party's total liability under this agreement in any 12-month period is limited to **{{liability_cap_description}}**.\n13.4 The cap in 13.3 does not apply to the School's duty to pay fees, or to a party's breach of confidentiality, **except that** the Provider's liability for breach of the Data Processing Agreement or a personal data breach caused by its failure to meet its security obligations is capped at **{{data_breach_cap_description}}**.\n\n## 14. Termination\n14.1 Either party may terminate on written notice if the other: materially breaches and fails to fix it within **{{cure_period_days}} days** of notice; or becomes insolvent.\n14.2 The School may terminate for convenience at the end of any billing period by giving the notice in clause 3. Fees already paid are refunded only as the Refund Policy says.\n14.3 The Provider may suspend the Service immediately where needed to protect the Service, other customers or personal data, or to comply with law, and will restore it as soon as the risk ends.\n14.4 **On ending:** the School's access ends; the Provider will return and delete School data as the Data Processing Agreement says; clauses that by nature continue (including confidentiality, liability, indemnity and governing law) survive.\n\n## 15. General\n15.1 **Force majeure:** neither party is liable for failure caused by events beyond its reasonable control, including network or power failure, third-party provider failure, strikes, epidemics, war, or government action, but payment duties continue.\n15.2 **Assignment:** neither party may assign without the other's written consent, except to a successor to its business.\n15.3 **Notices:** in writing by email to the addresses in the order form (and, for the Provider, {{legal_email}}), and in the Service for operational notices.\n15.4 **Entire agreement; changes:** this is the entire agreement on its subject. Changes must be in writing, or accepted electronically through the Service. The Provider may update the standard terms for future renewals and will give reasonable notice.\n15.5 **Severability and waiver:** if a provision is unenforceable, the rest continues; a delay in enforcing a right is not a waiver.\n15.6 **Electronic acceptance:** the School agrees that clicking to accept in the Service is a valid signature. The Provider records who accepted, which version, when, and from which network address.\n15.7 **Publicity:** the Provider may name the School as a customer unless the School objects in writing.\n\n## 16. Governing law and disputes\nThis MSA is governed by the law of **{{governing_law}}**. The parties will first try in good faith to resolve a dispute through their senior representatives for **{{negotiation_days}} days**. If unresolved, the dispute will be settled by {{dispute_resolution_method}} seated in **{{jurisdiction_city}}**, and either party may seek urgent court relief to protect confidential information or intellectual property.\n\nContact: {{company_name}}, {{company_address}}. {{legal_email}}.\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.87934+01	2026-11-02 14:47:37.87934+01
da54d25a-2b71-43d9-8401-823273d19cba	65f72f5d-83f1-455a-803e-0a7aa57a6665	1.0	DRAFT	# Cyber Liability Insurance and Security Assurance Statement\n\n**Effective date: {{effective_date}}**\n\nSchools trust {{service_name}} with records about students, parents and staff. This statement tells our customers what financial protection and security practices stand behind that trust.\n\n## 1. Our cyber liability insurance\n{{company_name}} maintains a cyber liability insurance policy with the following details:\n\n| Item | Detail |\n|---|---|\n| Insurer | {{insurer_name}} |\n| Policy number | {{insurance_policy_number}} |\n| Limit of liability | {{insurance_cover_amount}} per claim and in the aggregate |\n| Policy period | {{insurance_policy_period}} |\n| Retroactive date | {{insurance_retro_date}} |\n\n**What the cover is intended to respond to**, subject to the policy's terms, conditions and exclusions: costs of investigating a data breach or security incident; legal costs and regulatory defence; notifying affected people and the regulator; credit or identity monitoring where appropriate; restoring systems and data; business interruption caused by a covered security event; and third-party claims arising from a covered privacy or security failure.\n\nInsurance does not replace good security, and this statement does not change the contractual rights in your Master Service Agreement. A certificate of insurance is available to customers on request from {{legal_email}}. We will tell customers if the policy lapses or the cover falls below the level promised in the Master Service Agreement.\n\n## 2. Security practices that stand behind it\n- Each school's data is separated from every other school's, and every request is tied to the signed-in user's school.\n- Role-based access inside each school; separate, recorded permissions for our own staff.\n- Passwords stored only as one-way hashes; short-lived access tokens; expiring reset links.\n- Rate limiting and abuse protection; auditing of administrative and security-relevant actions.\n- Uploaded files stored privately, type- and size-checked and, where enabled, scanned for malware.\n- {{encryption_statement}}\n- {{backup_statement}}\n- A documented incident-response procedure: we tell affected schools within {{breach_notice_hours}} hours of becoming aware of a breach affecting their data, and notify regulators where the law requires.\n\n## 3. Reporting a security concern\nIf you think you have found a vulnerability or a security incident, email **{{security_email}}**. We acknowledge reports promptly and will not take action against good-faith researchers who follow responsible disclosure.\n\n## 4. Contact\n{{company_name}}, {{company_address}}. {{legal_email}}.\n	\N	\N	Starter draft generated for this platform. It must be reviewed by a qualified lawyer and all legal settings filled in before it is published.	\N	\N	\N	\N	2026-11-02 14:47:37.889713+01	2026-11-02 14:47:37.889713+01
\.


--
-- Data for Name: legal_documents; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.legal_documents (id, doc_key, title, description, category, acceptance_scope, requires_acceptance, is_public, created_by, created_at, updated_at) FROM stdin;
b5a272ad-803c-4cfd-9145-dbeae5907e6e	TERMS_OF_SERVICE	Terms of Service	\N	TERMS	USER	t	t	\N	2026-11-02 14:47:37.789661+01	2026-11-02 14:47:37.789661+01
4e6d7637-df97-4c00-a7fa-67472283ebe4	PRIVACY_POLICY	Privacy Policy	\N	PRIVACY	USER	f	t	\N	2026-11-02 14:47:37.824366+01	2026-11-02 14:47:37.824366+01
2f1ba949-53f0-4423-878d-40507c8c182d	DATA_PROCESSING_AGREEMENT	Data Processing Agreement	\N	AGREEMENT	ORGANIZATION	t	t	\N	2026-11-02 14:47:37.852068+01	2026-11-02 14:47:37.852068+01
f1cffe51-b8b3-4005-b1e3-bc9b0245585b	REFUND_POLICY	Refund Policy	\N	POLICY	NONE	f	t	\N	2026-11-02 14:47:37.865807+01	2026-11-02 14:47:37.865807+01
f85524ce-5850-4f37-8495-c7b58558faf2	MASTER_SERVICE_AGREEMENT	Master Service Agreement	\N	AGREEMENT	ORGANIZATION	t	t	\N	2026-11-02 14:47:37.876803+01	2026-11-02 14:47:37.876803+01
65f72f5d-83f1-455a-803e-0a7aa57a6665	CYBER_INSURANCE_STATEMENT	Cyber Liability Insurance and Security Assurance Statement	\N	INSURANCE	NONE	f	t	\N	2026-11-02 14:47:37.886277+01	2026-11-02 14:47:37.886277+01
\.


--
-- Data for Name: legal_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.legal_settings (setting_key, setting_value, description, updated_by, updated_at) FROM stdin;
company_name	\N	Company's full legal name (as registered).	\N	2026-11-02 14:47:36.886506+01
company_registration_line	\N	Registration text including the leading comma, e.g. ", registered in Nigeria under RC number 1234567". Use an empty value if not applicable.	\N	2026-11-02 14:47:37.070119+01
company_address	\N	Registered office / business address.	\N	2026-11-02 14:47:37.077137+01
service_name	\N	Product name shown to users, e.g. the name of your platform.	\N	2026-11-02 14:47:37.084197+01
website_url	\N	Public website address, no trailing slash, e.g. https://example.com	\N	2026-11-02 14:47:37.096266+01
legal_email	\N	Email for legal notices.	\N	2026-11-02 14:47:37.104911+01
support_email	\N	Email for customer support.	\N	2026-11-02 14:47:37.111455+01
privacy_email	\N	Email of the privacy / data-protection contact (receives data requests).	\N	2026-11-02 14:47:37.118962+01
billing_email	\N	Email for billing and refund requests.	\N	2026-11-02 14:47:37.125054+01
security_email	\N	Email for security reports.	\N	2026-11-02 14:47:37.132105+01
dpo_name	\N	Name or title of the data protection contact / officer.	\N	2026-11-02 14:47:37.141159+01
ndpc_registration_line	\N	Text about your NDPC registration, e.g. "Registered with the NDPC as a data controller/processor of major importance, ref. XXXX." Empty value if not applicable.	\N	2026-11-02 14:47:37.148682+01
governing_law	\N	Governing law. Suggested: the Federal Republic of Nigeria.	\N	2026-11-02 14:47:37.156244+01
jurisdiction_city	\N	City whose courts / arbitration seat apply, e.g. Lagos.	\N	2026-11-02 14:47:37.166296+01
dispute_resolution_method	\N	e.g. "arbitration under the Arbitration and Mediation Act 2023" - confirm with your lawyer.	\N	2026-11-02 14:47:37.172359+01
negotiation_days	\N	Days of good-faith negotiation before formal dispute resolution. Suggested: 30.	\N	2026-11-02 14:47:37.178868+01
refund_policy_name	\N	How the Terms refer to the refund policy. Suggested: Refund Policy.	\N	2026-11-02 14:47:37.185212+01
refund_window_days	\N	Cooling-off period for a first purchase. Suggested: 14.	\N	2026-11-02 14:47:37.19228+01
credit_refund_days	\N	Days within which unused prepaid credit may be refunded. Suggested: 30.	\N	2026-11-02 14:47:37.197278+01
billing_cycle	\N	Billing period, e.g. termly, annual.	\N	2026-11-02 14:47:37.203868+01
refund_response_days	\N	Business days to reply to a refund request. Suggested: 5.	\N	2026-11-02 14:47:37.212413+01
refund_payment_days	\N	Business days to pay an approved refund. Suggested: 10.	\N	2026-11-02 14:47:37.225073+01
renewal_notice_days	\N	Days of notice needed to stop auto-renewal. Suggested: 30.	\N	2026-11-02 14:47:37.233125+01
payment_terms_days	\N	Days to pay an invoice. Suggested: 14.	\N	2026-11-02 14:47:37.240162+01
late_suspension_days	\N	Days overdue before the Service may be suspended. Suggested: 30.	\N	2026-11-02 14:47:37.247689+01
price_change_notice_days	\N	Days of notice before a renewal price change. Suggested: 60.	\N	2026-11-02 14:47:37.25424+01
uptime_percentage	\N	Monthly availability target as a number, e.g. 99.5 - only promise what you can deliver.	\N	2026-11-02 14:47:37.261285+01
service_credit_percentage	\N	Service credit percentage per shortfall step.	\N	2026-11-02 14:47:37.267285+01
service_credit_step	\N	Shortfall step wording, e.g. "0.5% of availability".	\N	2026-11-02 14:47:37.275351+01
support_hours	\N	Support hours, e.g. "Monday to Friday, 8am to 6pm West Africa Time".	\N	2026-11-02 14:47:37.289457+01
response_urgent	\N	First-response target for Urgent tickets, e.g. 2 hours.	\N	2026-11-02 14:47:37.295483+01
response_high	\N	First-response target for High tickets, e.g. 8 working hours.	\N	2026-11-02 14:47:37.307533+01
response_normal	\N	First-response target for Normal tickets, e.g. 2 working days.	\N	2026-11-02 14:47:37.316577+01
response_low	\N	First-response target for Low tickets, e.g. 5 working days.	\N	2026-11-02 14:47:37.324631+01
confidentiality_years	\N	Years confidentiality lasts after the agreement ends. Suggested: 3.	\N	2026-11-02 14:47:37.329647+01
liability_cap_description	\N	General liability cap, e.g. "the fees the School paid in the 12 months before the claim".	\N	2026-11-02 14:47:37.337205+01
data_breach_cap_description	\N	Higher cap for data-protection breaches, e.g. "twice the fees paid in the 12 months before the claim" - confirm with your lawyer and insurer.	\N	2026-11-02 14:47:37.343279+01
cure_period_days	\N	Days to fix a material breach. Suggested: 30.	\N	2026-11-02 14:47:37.354944+01
subprocessor_notice_days	\N	Days of notice before adding a sub-processor. Suggested: 30.	\N	2026-11-02 14:47:37.36099+01
dsr_assistance_days	\N	Days to carry out a school's instruction on a data request. Suggested: 14.	\N	2026-11-02 14:47:37.36699+01
breach_notice_hours	\N	Hours to tell a school about a breach. Suggested: 48 (NDPC reporting is 72 hours).	\N	2026-11-02 14:47:37.373047+01
data_return_days	\N	Days to return and delete school data after the agreement ends. Suggested: 30.	\N	2026-11-02 14:47:37.3801+01
backup_purge_days	\N	Days for deleted data to leave backups. Suggested: 35.	\N	2026-11-02 14:47:37.394186+01
request_response_days	\N	Days to answer a data request. Suggested: 30.	\N	2026-11-02 14:47:37.404248+01
retention_financial_years	\N	Years financial records are kept. Confirm with your accountant / lawyer (often 6).	\N	2026-11-02 14:47:37.415302+01
retention_log_months	\N	Months security and audit logs are kept.	\N	2026-11-02 14:47:37.426369+01
retention_support_months	\N	Months closed support tickets are kept.	\N	2026-11-02 14:47:37.435416+01
retention_requests_years	\N	Years privacy request records are kept.	\N	2026-11-02 14:47:37.4415+01
cookie_statement	\N	Sentence about cookies / analytics, e.g. "We do not use advertising cookies."	\N	2026-11-02 14:47:37.446496+01
email_provider	\N	Email delivery provider name.	\N	2026-11-02 14:47:37.45309+01
email_location	\N	Where the email provider processes data.	\N	2026-11-02 14:47:37.472196+01
hosting_provider	\N	Hosting provider name.	\N	2026-11-02 14:47:37.477201+01
hosting_location	\N	Where hosting and backups are located.	\N	2026-11-02 14:47:37.483277+01
paystack_location	\N	Where Paystack processes data (confirm with Paystack's documentation).	\N	2026-11-02 14:47:37.494864+01
messaging_location	\N	Where the SMS/WhatsApp providers in use process data.	\N	2026-11-02 14:47:37.500388+01
encryption_statement	\N	Honest sentence about encryption in transit and at rest, e.g. "Data is encrypted in transit with TLS; the database volume is encrypted at rest." Only state what is true.	\N	2026-11-02 14:47:37.506404+01
backup_statement	\N	Honest sentence about backups, e.g. "Daily encrypted backups kept for 35 days, restore-tested quarterly." Only state what is true.	\N	2026-11-02 14:47:37.515461+01
insurer_name	\N	Cyber insurer. Leave unset until a policy is in force.	\N	2026-11-02 14:47:37.521514+01
insurance_policy_number	\N	Policy number.	\N	2026-11-02 14:47:37.547291+01
insurance_cover_amount	\N	Limit of liability, e.g. "NGN 100,000,000".	\N	2026-11-02 14:47:37.553336+01
insurance_policy_period	\N	Policy period, e.g. "1 January 2026 to 31 December 2026".	\N	2026-11-02 14:47:37.558849+01
insurance_retro_date	\N	Retroactive date on the policy.	\N	2026-11-02 14:47:37.563408+01
\.


--
-- Data for Name: library_books; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.library_books (id, organization_id, branch_id, title, author, isbn, category, published_year, total_copies, available_copies, archived, created_at, updated_at) FROM stdin;
68b961f3-ea75-4a47-88c8-9bbace66c194	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Ashes of Eden	Alonsome Emosnola	\N	Dark Romance	2026	3	1	f	2026-10-21 09:40:58.073319+01	2026-10-21 16:28:21.456837+01
\.


--
-- Data for Name: library_loans; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.library_loans (id, organization_id, branch_id, book_id, borrower_user_id, issued_by, returned_by, issued_at, due_date, returned_at, status, borrower_type, borrower_student_id) FROM stdin;
661d17df-948a-4da1-b216-2dc1e8598b5d	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	68b961f3-ea75-4a47-88c8-9bbace66c194	\N	30000000-0000-4000-8000-000000000011	\N	2026-10-21 16:27:44.413582+01	2026-10-21	\N	ISSUED	STUDENT	b0000000-0000-4000-8000-000000000002
5f6af16e-43ec-41e9-86aa-fc234d816cbb	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	68b961f3-ea75-4a47-88c8-9bbace66c194	30000000-0000-4000-8000-000000000003	30000000-0000-4000-8000-000000000011	\N	2026-10-21 16:28:21.456837+01	2026-10-21	\N	ISSUED	USER	\N
\.


--
-- Data for Name: manual_payment_audits; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.manual_payment_audits (id, transaction_id, accountant_user_id, note, logged_at) FROM stdin;
3780333c-0842-4a56-b5b3-ae3e469c4dec	ec6cef33-bfe8-41b7-8119-155078904283	30000000-0000-4000-8000-000000000011	Received	2026-10-20 18:33:08.948263+01
\.


--
-- Data for Name: messages; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.messages (id, organization_id, branch_id, sender_id, recipient_id, audience_role, subject, body, sent_at, is_read) FROM stdin;
4b1fc3db-a534-4267-8992-8c47e1103ad1	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	\N	TEACHER	Test Note	Testing	2026-10-21 00:38:12.618181+01	f
e191c0eb-d6c9-461f-a07d-29c3abc7234b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	\N	SCHOOL_OWNER	Testing 123	Yello world	2026-10-21 16:26:13.126145+01	f
f1ba5eee-3040-427a-8151-71cd4bd397b9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	\N	PRINCIPAL	hello	{{school_name}}	2026-10-26 13:23:29.30441+01	f
\.


--
-- Data for Name: organization_branding; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.organization_branding (organization_id, logo_asset_id, updated_by, updated_at) FROM stdin;
\.


--
-- Data for Name: organization_notification_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.organization_notification_settings (id, organization_id, setting_group, setting_key, setting_value, created_at, updated_at) FROM stdin;
bb1ca630-87e6-4b12-ab19-7e887a922dac	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_HOST	smtp.gmail.com	2026-10-30 09:43:50.185109	2026-10-30 09:43:50.185109
39029508-b8ab-4115-863c-a53860531e76	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_PORT	465	2026-10-30 09:43:50.224763	2026-10-30 09:43:50.224763
2edfd49b-b2c0-4842-9d6b-f971b083885f	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_USERNAME	empuci@gmail.com	2026-10-30 09:43:50.233738	2026-10-30 09:43:50.233738
62e80296-4615-43d0-92a9-b04ecd649b68	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_PASSWORD	enc:v1:AVYUcT8MNnXfyfR1zJ4ryr9h3wfTlQJA8mTQJ8DAob74Lr1BfwROcEwDmXA8qhQx	2026-10-30 09:43:50.25538	2026-10-30 09:43:50.25538
d9b3fa43-66f3-44e9-b09a-ca0eb487b7ee	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_FROM_ADDRESS	empuci@gmail.com	2026-10-30 09:43:50.258235	2026-10-30 09:43:50.258235
913d5623-5252-4bdd-80e1-15dff3501d08	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_REPLY_TO_ADDRESS	empuci@gmail.com	2026-10-30 09:43:50.266234	2026-10-30 09:43:50.266234
a84a95af-1ab1-4031-9748-0e3aa486fc12	10000000-0000-4000-8000-000000000001	EMAIL	SMTP_ENCRYPTION_STRATEGY	SSL	2026-10-30 09:43:50.29629	2026-10-30 09:43:50.29629
06548063-ccba-44c4-a03c-e82149692ffc	10000000-0000-4000-8000-000000000001	EMAIL	TWILIO_API_KEY	enc:v1:AWEzi4mxYsXRdECbdtLYjwIW5XAzs0GcoffMwB/yFxD39dScMQrFnn7n/lDaFNJAi52NcWSZJC8=	2026-11-02 14:55:24.485309	2026-11-02 14:55:24.485309
f909628a-de24-4a71-91fc-b92ed504fefd	10000000-0000-4000-8000-000000000001	ZJ<%=7402*2978%>ZJ	John Doe	John Doe	2026-11-10 19:35:02.064131	2026-11-10 19:35:02.064131
605b35fb-76af-4e66-9d0d-45c08d884939	10000000-0000-4000-8000-000000000001	ZJ#SET($X=8791*2461)${X}ZJ	John Doe	John Doe	2026-11-10 19:35:02.10066	2026-11-10 19:35:02.101662
a0cba88c-ba4a-405f-8705-2b34f9a4d9b0	10000000-0000-4000-8000-000000000001	ZJ<P TH:TEXT="${5067*3068}"></P>ZJ	John Doe	John Doe	2026-11-10 19:35:02.138654	2026-11-10 19:35:02.138654
9819d49d-0ccb-4f63-9b1a-9cc200a16a56	10000000-0000-4000-8000-000000000001	ZJ{{16920|ADD:93490}}ZJ	John Doe	John Doe	2026-11-10 19:35:02.207212	2026-11-10 19:35:02.207212
47b90061-80ba-44f2-a586-f52c549d9e74	10000000-0000-4000-8000-000000000001	ZJ{{PRINT "8034" "7309"}}ZJ	John Doe	John Doe	2026-11-10 19:35:02.234224	2026-11-10 19:35:02.234224
2fe14257-108d-4260-9a33-033c9e937ece	10000000-0000-4000-8000-000000000001	JOHN DOE	John Doe	zj{{print "3286" "6544"}}zj	2026-11-10 19:35:02.262211	2026-11-10 19:35:02.76406
\.


--
-- Data for Name: organizations; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.organizations (id, name, slug, has_branches, default_branch_id, branding_config, subscription_tier, created_at, updated_at, email, address, phone, lifecycle_status, deletion_requested_at, deletion_scheduled_for, deletion_requested_by, deletion_reason) FROM stdin;
5d341369-4db2-4715-b320-af88032b233b	Madison High School	madison-high	f	\N	\N	BASIC	2026-10-07 23:00:11.992813+01	2026-10-07 23:00:11.992813+01	info@madison-high.edu	No. 23 Garrison Street off MacAllister Road, New York	+1 505 453 8080	ACTIVE	\N	\N	\N	\N
10000000-0000-4000-8000-000000000001	Greenfield Academy	greenfield-academy	t	20000000-0000-4000-8000-000000000001	{"theme": {"accentColor": "#f5b83d", "primaryColor": "#039c88", "sidebarColor": "#0f0f0f", "secondaryColor": "#0b1f1c", "backgroundColor": "#f4faf9"}, "assets": {"logo": null, "favicon": null, "watermark": ""}, "layout": {"sidebar": {"position": "left", "collapsible": true}}, "portal": {"showSchoolBranding": true}, "school": {"name": "Greenfield Academy", "motto": "", "shortName": ""}, "documents": {"reportCard": {"showLogo": true, "showWatermark": true, "showSchoolMotto": true}}, "typography": {"fontFamily": "Inter"}, "localization": {"locale": "en-NG", "currency": "NGN", "timezone": "Africa/Lagos", "dateFormat": "DD/MM/YYYY", "timeFormat": "24-hour", "currencySymbol": "₦"}, "admissionConfig": {"format": "{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}", "prefix": "SCH", "enabled": true, "separator": "-", "counterScope": "GLOBAL", "paddingLength": 4, "sequenceReset": "YEARLY", "lastSequenceYear": 2026, "currentSequenceCounter": 24}}	PRO	2026-10-01 10:57:34.529927+01	2026-11-21 12:02:53.99185+01	info@greenfield.edu.ng	12 Independence Avenue, Asaba, Delta State	+2348030000100	ACTIVE	\N	\N	\N	\N
10000000-0000-4000-8000-000000000002	Riverside College	riverside-college	f	20000000-0000-4000-8000-000000000101	{"theme": {"accentColor": "#f59e0b", "primaryColor": "#1e3a8a", "sidebarColor": "#0f172a", "secondaryColor": "#10b981", "backgroundColor": "#f1f5f9"}, "assets": {"logo": null, "favicon": null, "watermark": "GREENWICH ACADEMY OFFICIAL"}, "layout": {"sidebar": {"position": "left", "collapsible": true}}, "portal": {"showSchoolBranding": true}, "school": {"name": "Greenwich Academy", "motto": "Knowledge, Character, Excellence", "shortName": "GA"}, "documents": {"reportCard": {"showLogo": true, "showWatermark": true, "showSchoolMotto": true}}, "typography": {"fontFamily": "Inter"}, "localization": {"locale": "en-NG", "currency": "NGN", "timezone": "Africa/Lagos", "dateFormat": "DD/MM/YYYY", "timeFormat": "12-hour", "currencySymbol": "₦"}, "admissionConfig": {"format": "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}", "prefix": "GA", "enabled": true, "separator": "/", "counterScope": "GLOBAL", "paddingLength": 4, "sequenceReset": "YEARLY", "currentSequenceCounter": 1}}	BASIC	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	info@riverside.edu.ng	8 Ogui Road, Enugu, Enugu State	+2348040000100	ACTIVE	\N	\N	\N	\N
62efdf94-efb5-4af4-93d5-12ca880dcc77	Ekcela International School	ekcela-international-school	f	\N	{"theme": {"accentColor": "#f59e0b", "primaryColor": "#b40808", "sidebarColor": "#f8afaf", "secondaryColor": "#9a2323", "backgroundColor": "#97f48a"}, "assets": {"logo": null, "favicon": null, "watermark": ""}, "layout": {"sidebar": {"position": "left", "collapsible": true}}, "portal": {"showSchoolBranding": true}, "school": {"name": "Ekcela International School", "motto": "", "shortName": ""}, "documents": {"reportCard": {"showLogo": true, "showWatermark": true, "showSchoolMotto": true}}, "typography": {"fontFamily": "Bricolage Grotesque"}, "localization": {"locale": "en-NG", "currency": "NGN", "timezone": "Africa/Lagos", "dateFormat": "DD/MM/YYYY", "timeFormat": "24-hour", "currencySymbol": "₦"}, "admissionConfig": {"format": "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}", "prefix": "", "enabled": true, "separator": "/", "counterScope": "GLOBAL", "paddingLength": 4, "sequenceReset": "YEARLY", "lastSequenceYear": 0, "currentSequenceCounter": 1}}	BASIC	2026-11-21 11:29:52.315484+01	2026-11-21 11:52:40.129782+01	elusieemmanuel@outlook.com	CENTRAL ICHI UMUORU UMUODE VILLAGE OSISIOMA NGWA L.G.A ABA A	+2348139746712	ACTIVE	\N	\N	\N	\N
\.


--
-- Data for Name: parent_student_maps; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.parent_student_maps (id, parent_user_id, student_profile_id, relationship, is_primary_contact) FROM stdin;
d0000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000008	b0000000-0000-4000-8000-000000000001	FATHER	t
d0000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000009	b0000000-0000-4000-8000-000000000002	MOTHER	t
d0000000-0000-4000-8000-000000000003	30000000-0000-4000-8000-000000000009	b0000000-0000-4000-8000-000000000003	MOTHER	t
d0000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000009	b0000000-0000-4000-8000-000000000005	GUARDIAN	t
d0000000-0000-4000-8000-000000000006	30000000-0000-4000-8000-000000000010	b0000000-0000-4000-8000-000000000006	FATHER	t
d0000000-0000-4000-8000-000000000007	30000000-0000-4000-8000-000000000010	b0000000-0000-4000-8000-000000000007	GUARDIAN	t
d0000000-0000-4000-8000-000000000101	30000000-0000-4000-8000-000000000106	b0000000-0000-4000-8000-000000000101	FATHER	t
d0000000-0000-4000-8000-000000000102	30000000-0000-4000-8000-000000000107	b0000000-0000-4000-8000-000000000102	MOTHER	t
d0000000-0000-4000-8000-000000000103	30000000-0000-4000-8000-000000000106	b0000000-0000-4000-8000-000000000103	GUARDIAN	t
844306bd-df3f-4367-a304-81b31bb92684	30000000-0000-4000-8000-000000000008	b0000000-0000-4000-8000-000000000004	GUARDIAN	t
55e4634d-ad9d-4831-9567-6c73acaf79cb	30000000-0000-4000-8000-000000000008	e6d91f6c-cca9-40af-80ac-c0c239818f0e	FATHER	t
\.


--
-- Data for Name: password_reset_tokens; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.password_reset_tokens (id, token, user_id, expiry_date) FROM stdin;
7b0030e8-a0ac-4f53-920c-581185b63a6e	d00a45a5-445e-42dc-9224-d3ecf2b3835c-661bc575-fb4e-4985-849f-a99a845e049c	6ea99186-dd44-487c-adbf-b5d8cabcca52	2026-10-17 03:59:36.986415+01
9173895e-5328-4f82-93d8-420812526d3e	3a43dd58-62cf-436b-8c4a-1d1d448bb6af-61b25de0-5772-48ee-bed2-bfc110fe4c2b	30000000-0000-4000-8000-000000000004	2026-10-17 04:23:11.826824+01
c6aa8123-7658-4024-8aaf-1ef76a8db9ee	5707036b-af1f-456c-9f3a-930d29661958-5bc33ee3-7abd-49f1-9e53-7471f27b9800	30000000-0000-4000-8000-000000000011	2026-11-19 22:37:14.470343+01
53d12483-137d-4838-90c7-18bc0eeb82e1	fd4f5a21-0b22-4fc7-8044-28bf81a530cb-d5636fd9-da89-415f-bd2c-582a1dc0ed6f	2309367d-eda7-4b73-a48c-2051f2f06f48	2026-11-19 22:44:28.848505+01
\.


--
-- Data for Name: payment_adjustments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.payment_adjustments (id, organization_id, branch_id, transaction_id, created_by, type, amount, reason, created_at) FROM stdin;
173350bf-c975-48c5-bf16-a10e3ab64810	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	a5000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	REVERSAL	120000.00	Test	2026-10-20 23:22:17.035662+01
8c934e9b-1cbb-4ecc-9e33-a6638e5fdd48	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	a5000000-0000-4000-8000-000000000002	30000000-0000-4000-8000-000000000011	REFUND	210000.00	Test reverse	2026-10-20 23:31:20.292861+01
afcd3250-bd1d-43e0-9998-b40ea03b50c9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	ec6cef33-bfe8-41b7-8119-155078904283	30000000-0000-4000-8000-000000000011	REVERSAL	180000.00	Test 2	2026-10-20 23:39:19.673861+01
\.


--
-- Data for Name: permissions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.permissions (id, code, name, description, module, created_at) FROM stdin;
5e073cc4-d57a-48ed-8265-7fa20ecf6485	DASHBOARD_VIEW	View Dashboard	View dashboard and summary information	DASHBOARD	2026-10-01 12:26:30.268391+01
588cc2a9-8514-4799-a440-741f978e2664	STUDENT_VIEW	View Students	View student records	STUDENTS	2026-10-01 12:26:30.268391+01
3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64	STUDENT_CREATE	Create Students	Create student records	STUDENTS	2026-10-01 12:26:30.268391+01
e266f3a4-7752-4f19-a2b5-bdac839e8364	STUDENT_UPDATE	Update Students	Update student records	STUDENTS	2026-10-01 12:26:30.268391+01
cf20f346-8235-450f-892a-57e1491f7658	STUDENT_DELETE	Delete Students	Delete student records	STUDENTS	2026-10-01 12:26:30.268391+01
1bf77537-d7b3-4360-b889-16bdfe960fe3	STUDENT_EXPORT	Export Students	Export student data	STUDENTS	2026-10-01 12:26:30.268391+01
f36f36d1-80f1-4ae1-9cc7-5ab13160e69b	PARENT_VIEW	View Parents	View parent/guardian records	PARENTS	2026-10-01 12:26:30.268391+01
4e16ad27-e95b-4e5f-9012-67d66922a729	PARENT_CREATE	Create Parents	Create parent/guardian records	PARENTS	2026-10-01 12:26:30.268391+01
e4153411-e5de-4946-b489-7818b91a4833	PARENT_UPDATE	Update Parents	Update parent/guardian records	PARENTS	2026-10-01 12:26:30.268391+01
b1cf0ca6-e11b-403d-8706-77ef9d45f62d	PARENT_DELETE	Delete Parents	Delete parent/guardian records	PARENTS	2026-10-01 12:26:30.268391+01
18fe09d3-55b4-4dc0-a20a-e4bba4acc36b	STAFF_VIEW	View Staff	View staff records	STAFF	2026-10-01 12:26:30.268391+01
f32143eb-4f97-484c-8b2d-feebe4b945cb	STAFF_CREATE	Create Staff	Create staff records	STAFF	2026-10-01 12:26:30.268391+01
4fd16c61-b9aa-4e47-b004-11efed9d836e	STAFF_UPDATE	Update Staff	Update staff records	STAFF	2026-10-01 12:26:30.268391+01
5979d873-f135-43e0-817f-a3b69bd44799	STAFF_DELETE	Delete Staff	Delete staff records	STAFF	2026-10-01 12:26:30.268391+01
e84f1776-eee3-4252-ba72-9d58b39f8749	STAFF_ASSIGN_ROLE	Assign Staff Roles	Assign roles to staff users	STAFF	2026-10-01 12:26:30.268391+01
ad3c1798-a0b0-472e-818b-d033e7fdc513	STAFF_VIEW_SENSITIVE	View Sensitive Staff Data	View restricted staff information	STAFF	2026-10-01 12:26:30.268391+01
47f4e37d-cb3d-489c-89bb-eb13aaf30ce3	USER_VIEW	View Users	View user accounts	USERS	2026-10-01 12:26:30.268391+01
ee97bac0-7af1-4dfc-b902-93d2900cb19d	USER_CREATE	Create Users	Create user accounts	USERS	2026-10-01 12:26:30.268391+01
d6ae2b65-debd-4b40-bc36-db5eedb73214	USER_UPDATE	Update Users	Update user accounts	USERS	2026-10-01 12:26:30.268391+01
61bbfac2-438d-490a-899a-ac9ea1b725dc	USER_DISABLE	Disable Users	Disable user accounts	USERS	2026-10-01 12:26:30.268391+01
0c726c06-92ea-497b-a725-b663a96db909	USER_ENABLE	Enable Users	Enable user accounts	USERS	2026-10-01 12:26:30.268391+01
8a2a6ab3-f89f-4c3f-9859-958162bee50a	USER_RESET_PASSWORD	Reset User Password	Reset passwords for user accounts	USERS	2026-10-01 12:26:30.268391+01
c913cb4c-f389-481c-a8d9-b2d9676c828f	ROLE_VIEW	View Roles	View roles	RBAC	2026-10-01 12:26:30.268391+01
77fbb0d5-d7f9-4b6e-a493-f0fee2200435	ROLE_CREATE	Create Roles	Create custom roles	RBAC	2026-10-01 12:26:30.268391+01
47fe15ab-76e4-44ff-944c-667609bbfc4a	ROLE_UPDATE	Update Roles	Update custom roles	RBAC	2026-10-01 12:26:30.268391+01
63f6854e-a145-4ab5-b9fa-d4a883fb1ea2	ROLE_DELETE	Delete Roles	Delete custom roles	RBAC	2026-10-01 12:26:30.268391+01
9ee69519-c71f-4f98-b7f5-ff68d0e78fc2	ROLE_ASSIGN	Assign Roles	Assign roles to users	RBAC	2026-10-01 12:26:30.268391+01
b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc	ROLE_REVOKE	Revoke Roles	Remove roles from users	RBAC	2026-10-01 12:26:30.268391+01
a444c35b-f013-4226-a235-b4175924088b	PERMISSION_VIEW	View Permissions	View available permissions	RBAC	2026-10-01 12:26:30.268391+01
054e676c-a5c5-42f7-92f7-71da6934e2e4	ACADEMIC_SESSION_VIEW	View Academic Sessions	View academic sessions	ACADEMICS	2026-10-01 12:26:30.268391+01
0097851f-fb73-49b2-a930-592b200fdba2	ACADEMIC_SESSION_CREATE	Create Academic Sessions	Create academic sessions	ACADEMICS	2026-10-01 12:26:30.268391+01
3144113e-2e51-4ed5-90ed-ca25171fd7e8	ACADEMIC_SESSION_UPDATE	Update Academic Sessions	Update academic sessions	ACADEMICS	2026-10-01 12:26:30.268391+01
df34140e-43ba-4d6a-a252-e10c6d3a25bf	ACADEMIC_SESSION_DELETE	Delete Academic Sessions	Delete academic sessions	ACADEMICS	2026-10-01 12:26:30.268391+01
6b52df6a-f250-450f-93aa-47ee30c453fe	TERM_VIEW	View Terms	View academic terms	ACADEMICS	2026-10-01 12:26:30.268391+01
74b7be15-27cc-4529-9320-1a942877c689	TERM_CREATE	Create Terms	Create academic terms	ACADEMICS	2026-10-01 12:26:30.268391+01
b4088e06-6d44-4ea1-b96e-2104fdc79a28	TERM_UPDATE	Update Terms	Update academic terms	ACADEMICS	2026-10-01 12:26:30.268391+01
0fb3510a-8ab2-479f-bf7d-9be7931a25e3	TERM_DELETE	Delete Terms	Delete academic terms	ACADEMICS	2026-10-01 12:26:30.268391+01
9cc8ce3f-5570-4587-be2f-0ac41261139f	CLASS_VIEW	View Classes	View classes	ACADEMICS	2026-10-01 12:26:30.268391+01
24b25c48-6f65-439d-ab07-f326c8d3ab29	CLASS_CREATE	Create Classes	Create classes	ACADEMICS	2026-10-01 12:26:30.268391+01
e58b78d5-5c4f-438c-8990-fa41a3aecf32	CLASS_UPDATE	Update Classes	Update classes	ACADEMICS	2026-10-01 12:26:30.268391+01
b7fb8af9-1d6d-4238-b0b7-fa649df7aafd	CLASS_DELETE	Delete Classes	Delete classes	ACADEMICS	2026-10-01 12:26:30.268391+01
339c5c4e-61e3-4786-a0e2-c6857e34a0aa	CLASS_SECTION_VIEW	View Class Sections	View class sections	ACADEMICS	2026-10-01 12:26:30.268391+01
6474b6d6-ee78-46c8-9e81-3b35dd9c0e80	CLASS_SECTION_CREATE	Create Class Sections	Create class sections	ACADEMICS	2026-10-01 12:26:30.268391+01
3588e17a-b2ad-42ef-8275-ac0fc1165376	CLASS_SECTION_UPDATE	Update Class Sections	Update class sections	ACADEMICS	2026-10-01 12:26:30.268391+01
e29f6141-5fa9-4f9b-84b4-12bfbab4d66b	CLASS_SECTION_DELETE	Delete Class Sections	Delete class sections	ACADEMICS	2026-10-01 12:26:30.268391+01
efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf	SUBJECT_VIEW	View Subjects	View subjects	ACADEMICS	2026-10-01 12:26:30.268391+01
1efc9648-dca7-4f90-8247-84b8da8b0818	SUBJECT_CREATE	Create Subjects	Create subjects	ACADEMICS	2026-10-01 12:26:30.268391+01
c25f3cca-f4b1-4d50-8224-5876a3f3f417	SUBJECT_UPDATE	Update Subjects	Update subjects	ACADEMICS	2026-10-01 12:26:30.268391+01
9cbff8b5-d9c9-4d00-ac43-c97edd405e7b	SUBJECT_DELETE	Delete Subjects	Delete subjects	ACADEMICS	2026-10-01 12:26:30.268391+01
5da88a9e-1666-451d-9ebe-b0088ec04bd3	CURRICULUM_VIEW	View Curriculum	View curriculum configuration	ACADEMICS	2026-10-01 12:26:30.268391+01
c95e0d59-204f-4cf1-ba6f-2db866c35099	CURRICULUM_MANAGE	Manage Curriculum	Create and update curriculum configuration	ACADEMICS	2026-10-01 12:26:30.268391+01
72753be0-5af1-4b61-baac-66a6dfee8ef5	ASSESSMENT_VIEW	View Assessments	View assessment configuration	ASSESSMENTS	2026-10-01 12:26:30.268391+01
9b626855-d400-4b88-9b60-47758c79d753	ASSESSMENT_CREATE	Create Assessments	Create assessment configuration	ASSESSMENTS	2026-10-01 12:26:30.268391+01
139aa185-cd60-444c-86a5-02e6d7f80279	ASSESSMENT_UPDATE	Update Assessments	Update assessment configuration	ASSESSMENTS	2026-10-01 12:26:30.268391+01
0e3b495b-8c57-4f0f-99a3-385f65cadb9f	ASSESSMENT_DELETE	Delete Assessments	Delete assessment configuration	ASSESSMENTS	2026-10-01 12:26:30.268391+01
7d262efb-d4d6-4e23-a457-aa373b0378e6	ASSESSMENT_CONFIG_VIEW	View Assessment Configuration	View assessment setup	ASSESSMENTS	2026-10-01 12:26:30.268391+01
36875c72-121c-45c1-b3bf-98a2ca977c9c	ASSESSMENT_CONFIG_MANAGE	Manage Assessment Configuration	Create and update assessment setup	ASSESSMENTS	2026-10-01 12:26:30.268391+01
9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34	SCORE_VIEW	View Scores	View student scores	ASSESSMENTS	2026-10-01 12:26:30.268391+01
1ceef10b-b97c-416e-a32e-2ee68c120f07	SCORE_CREATE	Create Scores	Enter student scores	ASSESSMENTS	2026-10-01 12:26:30.268391+01
8be38951-6ab1-4b2d-a6ed-d9fe441d09ec	SCORE_UPLOAD	Upload Scores	Bulk upload student scores	ASSESSMENTS	2026-10-01 12:26:30.268391+01
3408793d-ab33-48e5-8c9b-8e5b6a437e08	SCORE_UPDATE	Update Scores	Update student scores	ASSESSMENTS	2026-10-01 12:26:30.268391+01
3a348e84-ac5e-4431-8d4f-680df392e7a1	SCORE_DELETE	Delete Scores	Delete student scores	ASSESSMENTS	2026-10-01 12:26:30.268391+01
03a647f9-4276-4ac0-815e-fc1589b4d3d5	SCORE_SUBMIT	Submit Scores	Submit scores for processing/finalization	ASSESSMENTS	2026-10-01 12:26:30.268391+01
96d5ff46-ddca-491c-b4f8-b003abb0156d	RESULT_VIEW	View Results	View student results	RESULTS	2026-10-01 12:26:30.268391+01
e2be6945-5b73-48d4-98b3-c9a3fa3932ce	RESULT_GENERATE	Generate Results	Generate report card/results	RESULTS	2026-10-01 12:26:30.268391+01
45d1df7b-7f7c-45dc-ab84-035f4df5ea5a	RESULT_UPDATE	Update Results	Update result data	RESULTS	2026-10-01 12:26:30.268391+01
a876a63a-8504-451f-9f53-80e6c5354d5f	RESULT_PUBLISH	Publish Results	Publish finalized results	RESULTS	2026-10-01 12:26:30.268391+01
79a0144d-290f-493e-8939-fe28757a47ff	RESULT_UNPUBLISH	Unpublish Results	Unpublish results	RESULTS	2026-10-01 12:26:30.268391+01
fe7bc175-9f89-4af8-830c-2a0fc792438f	RESULT_OVERRIDE	Override Results	Override result values	RESULTS	2026-10-01 12:26:30.268391+01
38f8ef44-1468-4b1a-aa91-36fe8cb89a17	RESULT_EXPORT	Export Results	Export results	RESULTS	2026-10-01 12:26:30.268391+01
9eccf5a3-efee-4569-95e4-2a6ab3c086d8	RESULT_PRINT	Print Results	Print results/report cards	RESULTS	2026-10-01 12:26:30.268391+01
2d3d7169-c033-4ffa-ade7-9381f14af5dd	ATTENDANCE_VIEW	View Attendance	View attendance records	ATTENDANCE	2026-10-01 12:26:30.268391+01
61ef951f-0490-4445-a48f-02d080c97b11	ATTENDANCE_MARK	Mark Attendance	Record attendance	ATTENDANCE	2026-10-01 12:26:30.268391+01
e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e	ATTENDANCE_UPDATE	Update Attendance	Update attendance records	ATTENDANCE	2026-10-01 12:26:30.268391+01
bcc041bb-71f6-4296-a4b6-cef85b1122c9	ATTENDANCE_DELETE	Delete Attendance	Delete attendance records	ATTENDANCE	2026-10-01 12:26:30.268391+01
d88664ab-7f12-4e63-bbad-19702b3e0c78	ATTENDANCE_REPORT	Attendance Reports	Generate attendance reports	ATTENDANCE	2026-10-01 12:26:30.268391+01
16e146e0-9329-40d0-aa3f-b77cf01cc169	ATTENDANCE_EXPORT	Export Attendance	Export attendance records	ATTENDANCE	2026-10-01 12:26:30.268391+01
3155363e-e988-4924-bc05-bd486e7e112a	FEE_VIEW	View Fees	View fee structures	FINANCE	2026-10-01 12:26:30.268391+01
54cd4d38-9ba3-4df1-9b97-b02309fbfef5	FEE_CREATE	Create Fees	Create fee structures	FINANCE	2026-10-01 12:26:30.268391+01
d1e6588a-2827-49ab-99b7-fb293dd74ec4	FEE_UPDATE	Update Fees	Update fee structures	FINANCE	2026-10-01 12:26:30.268391+01
d579a705-2fe8-4324-af0e-7900eea91e3f	FEE_DELETE	Delete Fees	Delete fee structures	FINANCE	2026-10-01 12:26:30.268391+01
77980af3-e142-452d-a4a9-528ed079f68a	FEE_STRUCTURE_VIEW	View Fee Structures	View fee structure configuration	FINANCE	2026-10-01 12:26:30.268391+01
4e8ed7d3-b143-4da6-93b7-dc757c5e66cc	FEE_STRUCTURE_MANAGE	Manage Fee Structures	Create and update fee structures	FINANCE	2026-10-01 12:26:30.268391+01
dc326194-a9f6-4fa8-9bb9-e17e853f2c64	PAYMENT_VIEW	View Payments	View payments and transactions	FINANCE	2026-10-01 12:26:30.268391+01
e0e953ea-7f04-4dee-9b98-89ddab0f7d59	PAYMENT_RECORD	Record Payments	Record manual payments	FINANCE	2026-10-01 12:26:30.268391+01
1ee805a1-36f1-4c81-b097-8ad3e1e04498	PAYMENT_UPDATE	Update Payments	Update payment records	FINANCE	2026-10-01 12:26:30.268391+01
48abc724-9328-4099-90e9-a9e461470768	PAYMENT_REVERSE	Reverse Payments	Reverse transactions	FINANCE	2026-10-01 12:26:30.268391+01
5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6	PAYMENT_REFUND	Refund Payments	Process refunds	FINANCE	2026-10-01 12:26:30.268391+01
fbc2e14a-40ed-47d4-99b4-e197f2662954	RECEIPT_VIEW	View Receipts	View payment receipts	FINANCE	2026-10-01 12:26:30.268391+01
685c8601-7a6e-415e-b3ee-44ca89042d78	RECEIPT_GENERATE	Generate Receipts	Generate receipts	FINANCE	2026-10-01 12:26:30.268391+01
2b00ed07-ccf8-41c2-9284-022528b93f72	RECEIPT_PRINT	Print Receipts	Print receipts	FINANCE	2026-10-01 12:26:30.268391+01
e718eaea-08ce-4800-9fc6-85d91e7a5b0c	FINANCIAL_REPORT_VIEW	View Financial Reports	View financial reports	FINANCE	2026-10-01 12:26:30.268391+01
c9507013-2538-4df7-be72-26675e8bdf5a	FINANCIAL_REPORT_GENERATE	Generate Financial Reports	Generate financial reports	FINANCE	2026-10-01 12:26:30.268391+01
81e401c2-addf-4c23-bec8-d75c16f0300e	FINANCIAL_REPORT_EXPORT	Export Financial Reports	Export financial reports	FINANCE	2026-10-01 12:26:30.268391+01
2e8b5582-cd4a-43ec-b51c-7ba47dc9388f	ANNOUNCEMENT_VIEW	View Announcements	View announcements	COMMUNICATION	2026-10-01 12:26:30.268391+01
575c6f77-4278-41ed-adcd-08d668fa14af	ANNOUNCEMENT_CREATE	Create Announcements	Create announcements	COMMUNICATION	2026-10-01 12:26:30.268391+01
cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e	ANNOUNCEMENT_UPDATE	Update Announcements	Update announcements	COMMUNICATION	2026-10-01 12:26:30.268391+01
b5565dcf-6fb0-42e7-90bb-5d5e923e376b	ANNOUNCEMENT_DELETE	Delete Announcements	Delete announcements	COMMUNICATION	2026-10-01 12:26:30.268391+01
41c22292-98af-4130-96ad-8ce659c09ba1	ANNOUNCEMENT_PUBLISH	Publish Announcements	Publish announcements	COMMUNICATION	2026-10-01 12:26:30.268391+01
cb3f4f15-9071-4117-81b9-0dae44362a8e	MESSAGE_VIEW	View Messages	View internal messages	COMMUNICATION	2026-10-01 12:26:30.268391+01
f6d780df-6fe3-499f-838c-e4e03e272cfa	MESSAGE_SEND	Send Messages	Send internal messages	COMMUNICATION	2026-10-01 12:26:30.268391+01
3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30	REPORT_VIEW	View Reports	View reports	REPORTS	2026-10-01 12:26:30.268391+01
5ea91f0b-8bde-451b-8655-e461f9a3a5ee	REPORT_GENERATE	Generate Reports	Generate reports	REPORTS	2026-10-01 12:26:30.268391+01
3b29dba0-5dc0-48f1-af3b-1cc18419c11b	REPORT_EXPORT	Export Reports	Export reports	REPORTS	2026-10-01 12:26:30.268391+01
d836900f-8d4d-4bba-af92-7f7ed137ac1f	REPORT_PRINT	Print Reports	Print reports	REPORTS	2026-10-01 12:26:30.268391+01
004b5ad5-9a51-4eab-bf45-b463c896f617	BOOK_VIEW	View Books	View library books	LIBRARY	2026-10-01 12:26:30.268391+01
1de3b599-d380-4b03-9db6-0b57ca587ab0	BOOK_CREATE	Create Books	Add library books	LIBRARY	2026-10-01 12:26:30.268391+01
d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8	BOOK_UPDATE	Update Books	Update library books	LIBRARY	2026-10-01 12:26:30.268391+01
3325d0e4-9594-46d5-9c31-a9263abac0fc	BOOK_DELETE	Delete Books	Delete library books	LIBRARY	2026-10-01 12:26:30.268391+01
551f4e9f-bbcd-4488-b332-880ab4ef8a96	BOOK_ISSUE	Issue Books	Issue books to users	LIBRARY	2026-10-01 12:26:30.268391+01
79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86	BOOK_RETURN	Return Books	Record returned books	LIBRARY	2026-10-01 12:26:30.268391+01
179da078-a1d4-4cb0-a361-ea05a72b5d66	LIBRARY_REPORT_VIEW	View Library Reports	View library reports	LIBRARY	2026-10-01 12:26:30.268391+01
e48fbbf7-b415-4210-b07f-a894e051c8ba	SCHOOL_VIEW	View School	View school information	SCHOOL	2026-10-01 12:26:30.268391+01
038f8cb8-d372-466d-99ec-54ebdf906387	SCHOOL_UPDATE	Update School	Update school information	SCHOOL	2026-10-01 12:26:30.268391+01
56b59e4a-df4e-4506-964f-827d4c903ad2	BRANCH_VIEW	View Branches	View school branches	SCHOOL	2026-10-01 12:26:30.268391+01
06dad4ad-5349-445d-bf25-95dfae174856	BRANCH_CREATE	Create Branches	Create school branches	SCHOOL	2026-10-01 12:26:30.268391+01
2776dad6-e862-46df-a753-4d3ff14ac35f	BRANCH_UPDATE	Update Branches	Update school branches	SCHOOL	2026-10-01 12:26:30.268391+01
0cca9c39-a2eb-445c-927d-6a3a95f7d47c	BRANCH_DELETE	Delete Branches	Delete school branches	SCHOOL	2026-10-01 12:26:30.268391+01
dfe1f9bc-a413-440b-8b3e-fd77531f9e24	SCHOOL_SETTINGS_VIEW	View School Settings	View school settings	SCHOOL	2026-10-01 12:26:30.268391+01
dae66dbb-8b49-4966-819b-71099a15a822	SCHOOL_SETTINGS_UPDATE	Update School Settings	Update school settings	SCHOOL	2026-10-01 12:26:30.268391+01
3b8b1665-cd61-4205-83a7-64136e4082ed	CALENDAR_VIEW	View Calendar	View school calendar	CALENDAR	2026-10-01 12:26:30.268391+01
a310e89f-ea52-4926-bdc2-f39baa6e805e	CALENDAR_CREATE	Create Calendar Events	Create calendar events	CALENDAR	2026-10-01 12:26:30.268391+01
ecb207b2-d893-438a-ac25-620f265ba09b	CALENDAR_UPDATE	Update Calendar Events	Update calendar events	CALENDAR	2026-10-01 12:26:30.268391+01
1cebcc14-726d-447b-bba1-bf6b842d4915	CALENDAR_DELETE	Delete Calendar Events	Delete calendar events	CALENDAR	2026-10-01 12:26:30.268391+01
3e580006-891e-4f0d-9405-090b326d4801	NOTIFICATION_VIEW	View Notifications	View notifications	NOTIFICATIONS	2026-10-01 12:26:30.268391+01
c148c76a-5ab5-44e0-a624-2474d0ad917e	NOTIFICATION_SEND	Send Notifications	Send notifications	NOTIFICATIONS	2026-10-01 12:26:30.268391+01
37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f	NOTIFICATION_MANAGE	Manage Notifications	Manage notification configuration	NOTIFICATIONS	2026-10-01 12:26:30.268391+01
96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4	AUDIT_LOG_VIEW	View Audit Logs	View system audit logs	AUDIT	2026-10-01 12:26:30.268391+01
d42335c2-4fcb-41f6-9d4f-0843fe3cce6f	ASSESSMENT_CONFIG_UPDATE	Update Assessment Configuration	Edit an assessment configuration (name, weight, max score, sequence) while it is not locked.	GRADING	2026-10-18 20:48:34.516641+01
7f8b4695-fd9f-48a6-8ba9-78dee7ff401d	ASSESSMENT_CONFIG_LOCK	Lock Assessment Configuration	Confirm an assessment configuration so its definition is finalized and it becomes eligible for score entry.	GRADING	2026-10-18 20:48:34.516641+01
165fb573-b2a5-4565-a679-ac68d89a559d	ASSESSMENT_CONFIG_UNLOCK	Unlock Assessment Configuration	Reopen a locked assessment configuration for editing. Sensitive: grant to a narrow set of roles only.	GRADING	2026-10-18 20:48:34.516641+01
c41ca6e7-de3d-4780-8f06-54f8fbfe0d79	GRADE_SCALE_VIEW	View Grade Scales	View the organization grade scales used to map scores to grade labels.	GRADING	2026-10-25 01:27:48.952676+01
b8171385-cf4e-4b04-abee-cdaec1a68c6c	GRADE_SCALE_MANAGE	Manage Grade Scales	Create, update, and delete grade scales for the organization.	GRADING	2026-10-25 01:27:48.952676+01
508ec53c-a46f-40d6-85cf-e5bd382b49ac	SUPPORT_TICKET_CREATE	Create Support Tickets	Open support tickets with the platform support team.	SUPPORT	2026-10-30 09:25:45.183965+01
481657ee-01a2-42f8-a2d1-7aed4a17d389	SUPPORT_TICKET_VIEW_OWN	View Own Support Tickets	View support tickets that the user opened.	SUPPORT	2026-10-30 09:25:45.183965+01
1845c509-6504-432d-8715-70af97451dd8	SUPPORT_TICKET_VIEW	View Support Tickets	View all support tickets of the organization (or the active branch).	SUPPORT	2026-10-30 09:25:45.183965+01
e58a399b-ee49-4c61-9a2d-9c2457009e43	SUPPORT_TICKET_REPLY	Reply To Support Tickets	Reply to and attach files on support tickets the user can access.	SUPPORT	2026-10-30 09:25:45.183965+01
ebf16c77-aa7e-4f46-82f4-66880cc21860	SUPPORT_TICKET_REOPEN	Reopen Support Tickets	Reopen resolved or closed support tickets the user can access.	SUPPORT	2026-10-30 09:25:45.183965+01
b2c39738-79bc-4109-a45d-cc908acc2811	ASSET_UPLOAD	Upload Assets	Upload logos and documents to the school media library.	MEDIA	2026-10-30 22:35:21.373976+01
79e3f601-2a4d-4cea-aa3f-76b96f7cd847	ASSET_VIEW	View Assets	List, view and download the school's uploaded assets.	MEDIA	2026-10-30 22:35:21.373976+01
cc9a2425-54d6-4d6f-88d9-1703a1d36132	ASSET_DELETE	Delete Assets	Delete assets from the school media library.	MEDIA	2026-10-30 22:35:21.373976+01
4906b6c8-442c-4677-b8c2-62efca9b205d	BRANDING_MANAGE	Manage Branding	Choose or remove the school logo.	MEDIA	2026-10-30 22:35:21.373976+01
e8047f99-0fb9-4e01-b4fd-0799fae7919e	LEGAL_VIEW	View Legal Acceptances	View which legal documents the school has accepted.	LEGAL	2026-11-02 14:45:03.478334+01
c46735b8-858a-407e-b658-5650e3e9f1cf	LEGAL_ACCEPT	Accept Legal Agreements	Accept agreements (Master Service Agreement, Data Processing Agreement) on behalf of the school.	LEGAL	2026-11-02 14:45:03.478334+01
aeaffec2-0a45-444b-8f8c-cbbbb25489e1	NOTIFICATION_ADMIN_MANAGE	Manage Administrative Notifications	Receive and manage administrative notifications, including account onboarding alerts.	NOTIFICATION	2026-11-12 15:39:09.928517+01
f13b0b0f-f0b0-41d3-864f-eea76c5247c7	FORM_VIEW	View Forms	View form definitions, including the custom fields of user registration and student onboarding.	FORMS	2026-11-15 11:16:33.961934+01
1795a3f7-0ae6-433b-8084-ec469beb8464	FORM_CREATE	Create Forms	Create standalone forms such as surveys and event forms.	FORMS	2026-11-15 11:16:33.961934+01
06034d66-0573-417e-81f5-75a32f629ca6	FORM_UPDATE	Update Forms	Edit forms and manage their fields, including the custom fields of user registration and student onboarding.	FORMS	2026-11-15 11:16:33.961934+01
0c232ed6-f06b-475c-8fc4-ea764ac94198	FORM_DELETE	Archive Forms	Archive standalone forms.	FORMS	2026-11-15 11:16:33.961934+01
a9fd29e0-a32d-419b-a60a-88fd1c261cb8	FORM_PUBLISH	Publish Forms	Publish, close and reopen standalone forms.	FORMS	2026-11-15 11:16:33.961934+01
d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36	FORM_SUBMIT	Submit Forms	Fill in and submit published forms.	FORMS	2026-11-15 11:16:33.961934+01
835ac7f0-354b-4958-bb8d-f5b6bdda9d00	FORM_SUBMISSION_VIEW	View Form Submissions	Read the responses submitted to forms.	FORMS	2026-11-15 11:16:33.961934+01
44401ef6-63ea-4062-90f5-0ee787ec99db	FORM_SUBMISSION_EXPORT	Export Form Submissions	Download form responses as a spreadsheet.	FORMS	2026-11-15 11:16:33.961934+01
40ae9887-69e6-4d1e-a6b5-db60d72c2734	FORM_SENSITIVE_VIEW	View Sensitive Form Fields	See the values of fields marked sensitive, in submissions and on user and student records.	FORMS	2026-11-15 11:16:33.961934+01
546bed54-fd94-4083-b07a-e4aebc330af8	TIMETABLE_VIEW	View Timetables	View regular weekly timetables and personal schedules.	TIMETABLE	2026-11-15 14:08:20.25495+01
1787210e-425a-4be2-8eca-c495d7b88216	TIMETABLE_CREATE	Create Timetables	Create a logical timetable for a branch, session and term.	TIMETABLE	2026-11-15 14:08:20.25495+01
b2a4a28e-d87e-43ff-b71e-9798156238d3	TIMETABLE_UPDATE	Update Timetables	Edit draft timetable versions and entries.	TIMETABLE	2026-11-15 14:08:20.25495+01
e8df783f-847a-4b96-ac63-8067c8a7c2f7	TIMETABLE_DELETE	Delete Timetables	Archive draft timetable versions.	TIMETABLE	2026-11-15 14:08:20.25495+01
f74ee505-49df-47de-b838-cf6c6c179886	TIMETABLE_PUBLISH	Publish Timetables	Validate and publish a timetable version.	TIMETABLE	2026-11-15 14:08:20.25495+01
87f0efd1-4424-4553-86a7-f65f96545632	TIMETABLE_MANAGE_PERIODS	Manage Timetable Periods	Create, edit, deactivate and reorder school periods.	TIMETABLE	2026-11-15 14:08:20.25495+01
46a833a2-7318-4a73-b7d9-ebda33fa1b7d	TIMETABLE_MANAGE_ROOMS	Manage Timetable Rooms	Create and maintain classrooms and examination venues.	TIMETABLE	2026-11-15 14:08:20.25495+01
788f3fe8-fa72-437d-8e63-34ecd792b4fb	TIMETABLE_VIEW_ALL	View All Timetables	View every class section timetable in the active branch.	TIMETABLE	2026-11-15 14:08:20.25495+01
b5767ac6-0737-499e-a334-7075703378c3	TIMETABLE_MANAGE_PUBLIC_ACCESS	Manage Public Timetable Access	Turn public timetable visibility and disclosure on or off.	TIMETABLE	2026-11-15 14:08:20.25495+01
bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91	ASSESSMENT_PUBLISH	Publish Assessments	Validate and publish an assessment schedule version.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f	ASSESSMENT_MANAGE_CANDIDATES	Manage Assessment Candidates	Derive, add, exclude and validate assessment candidates.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
4b152112-4890-4ed1-b9b3-5f1f40225d27	ASSESSMENT_MANAGE_INVIGILATORS	Manage Assessment Invigilators	Assign and remove assessment invigilators.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
04b2ccec-a651-4044-8b0e-079d12d59fdc	ASSESSMENT_MANAGE_VENUES	Manage Assessment Venues	Create and maintain assessment venues.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
478f9fea-420d-4c29-b1d5-7c8354356aac	ASSESSMENT_VIEW_ALL	View All Assessments	View every assessment in the active branch.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
76065d63-db05-44f2-93fb-2a1d5e6323a0	ASSESSMENT_MANAGE_PUBLIC_ACCESS	Manage Public Assessment Access	Turn public assessment visibility and disclosure on or off.	ASSESSMENTS	2026-11-15 14:08:20.25495+01
4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb	ASSESSMENT_SCHEDULE_VIEW	View Assessment Schedule	View published assessment and examination sessions relevant to the signed-in user or a linked child.	ASSESSMENTS	2026-11-16 08:43:10.201894+01
d74c34a7-9477-4d34-bf5b-7a4a612e03f1	SCHOOL_EXPORT	Export School Data	Download a complete, restorable copy of everything that belongs to this school.	SCHOOL	2026-11-19 17:03:35.989746+01
33fd7207-53b2-42d4-ae5d-a8e59b04c743	SCHOOL_DELETE	Delete School	Schedule the school and all of its data for permanent deletion after a grace period.	SCHOOL	2026-11-19 17:03:35.989746+01
c6d54f91-222c-4d3b-aa9c-e09581a6a16b	PARENT_PORTAL_VIEW	View Parent Portal	Access the parent portal and only the children linked to this account.	PARENTS	2026-11-21 17:45:08.912681+01
\.


--
-- Data for Name: refresh_tokens; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.refresh_tokens (id, user_id, token_hash, device_info, issued_at, expires_at, revoked_at) FROM stdin;
0c06fd4c-4f8b-48ff-81b6-2ef052501597	30000000-0000-4000-8000-000000000003	3mA1SqczmmLYo22k/RonkTipef0tIRhECHVgNswV5q0=		2026-10-08 12:40:44.117796+01	2026-10-15 12:40:44+01	\N
b7190669-c0b4-454d-bb49-606c232519e1	30000000-0000-4000-8000-000000000011	bMUXZENECcIFb0NZKx/iRVzlKGq+jp1cPiC2j9X/Y88=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36 Edg/154.0.0.0	2026-10-08 13:14:36.159905+01	2026-10-15 13:14:36+01	\N
4d3e7e6d-d98a-4851-b5c5-eda7cb8423d6	6ea99186-dd44-487c-adbf-b5d8cabcca52	EDm5aRr4gkyMevjyWqqxA9gkklAAcWZV3PJ400bqUjc=	ktor-client	2026-10-16 16:49:49.850966+01	2026-10-23 16:49:49+01	2026-10-16 16:50:00.204974+01
64658286-8d6f-440c-8e74-d208c0cb4d85	30000000-0000-4000-8000-000000000001	dwn3NvXKeKFiYyCXvnxS+c8w8fiPMMHOvn7H7AtW2EU=	ktor-client	2026-10-16 16:50:12.790204+01	2026-10-23 16:50:12+01	\N
8690595f-54cd-45a5-a885-02e867dff19a	30000000-0000-4000-8000-000000000011	S2+aTOmq9W2+PGhDjknBSbP1HwOlmr9X9Rkq2Xjzz/w=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36 Edg/154.0.0.0	2026-10-09 13:36:42.492106+01	2026-10-16 13:36:42+01	\N
d66cbcf4-46f8-420e-99e9-18a604aa9131	30000000-0000-4000-8000-000000000003	obMgPZ/mpRM49ZNVTj7bbKfuQzUroV3gT5e2/YlBAhs=		2026-10-10 11:46:01.496703+01	2026-10-17 11:46:01+01	\N
ed4787fd-cdd3-4cd5-9455-22f2d263487b	30000000-0000-4000-8000-000000000003	JJalNncSILeCrQU0f4FGiGy7y3a+z026oRCHiWyMD9I=	postman	2026-10-10 14:56:12.775153+01	2026-10-17 14:56:12+01	\N
95209ede-663a-43d6-babf-7ca4b906b77e	30000000-0000-4000-8000-000000000011	cCNbw2hgQNHGR3mTTZilEuDdc5Sk1c6eYjT3Q8HZfn8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:42:48.434213+01	2026-10-17 23:42:48+01	\N
7d36c7e3-5ac0-4047-a685-59ab3aebbb60	30000000-0000-4000-8000-000000000011	NdHOiDZAHe41/aVjDvLnkuHzUP9mIRvJXL+I11Sjn9s=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:43:22.319715+01	2026-10-17 23:43:22+01	\N
9d56b85b-76ad-4b2a-97fa-19f835ced08a	30000000-0000-4000-8000-000000000001	hTJSKopUQX+5ZwJPf5baAt/otLRwkzG+i2P/mQMyD/8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:43:30.197978+01	2026-10-17 23:43:30+01	\N
6793be48-debf-432c-b787-30d32d506fb6	30000000-0000-4000-8000-000000000001	g6uv4bHfkNvv7HyuPqAV3EJm1m/iI3fjY+7CTgWDeis=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:43:33.23026+01	2026-10-17 23:43:33+01	\N
b67e3590-404a-4c6e-914f-8ab6426fa414	30000000-0000-4000-8000-000000000001	WWzuZaXTzS4+q2mBj6IIzfJV+RLcv1NeTWaNq2TSTWk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:49:57.607621+01	2026-10-17 23:49:57+01	\N
0f285413-a0c7-4cc0-b70a-c97b29a283fb	30000000-0000-4000-8000-000000000101	wBJxBlYbN2Sv0A/1xo0np4TIxZldk7BPbfirmvbI4R4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:51:19.045988+01	2026-10-17 23:51:19+01	\N
a2a225da-95a2-4814-af47-c201e1497288	30000000-0000-4000-8000-000000000011	Zwtdzj+fd21zQ3gjgd6F6w1TNaGK7PDW9MJdvRUrcPI=		2026-10-10 23:52:46.111866+01	2026-10-17 23:52:46+01	\N
692ea3a5-0b38-4183-8586-d0e480caf9a9	30000000-0000-4000-8000-000000000011	67rV+/ZZ5DhYr0hdrPqdJjKlmfh8ZCdSVHyhmXZqIo0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-10 23:55:15.743233+01	2026-10-17 23:55:15+01	\N
20d9e34f-8f12-4934-99da-b6bad231c30e	30000000-0000-4000-8000-000000000011	HT/KapyKE//0vLRsIUrvfgiR+EVrL2dJscfpHWCh10c=	Mozilla/5.0 (Linux; Android 16; Pixel 10) AppleWebKit/537.36 (KHTML, like Gecko) Edg/155.0.0.0 Mobile Safari/537.36	2026-10-10 23:55:40.553266+01	2026-10-17 23:55:40+01	\N
122be8a5-ae7f-46fa-961d-fb305463f8cf	30000000-0000-4000-8000-000000000011	wjum/RclSSZtha3T+V1H66Mf4cVvloB3MNOnmQaFGwI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:00:06.063012+01	2026-10-18 00:00:06+01	\N
c945523f-26fe-499e-a625-9440e727dc6f	30000000-0000-4000-8000-000000000011	Y997u6IILSBFtSU0yHoXhoC3BggyxUInhn4h/3acJ/s=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:05:58.744217+01	2026-10-18 00:05:58+01	\N
f3751cdc-1800-4c97-b901-da42ccfd167e	30000000-0000-4000-8000-000000000011	A3cMWcFT3ElyzQSTfZofVGGuTqYf9f9Hp0I3vLwfJSU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:21:02.317131+01	2026-10-18 00:21:02+01	\N
feeaa266-4ecb-4013-ab5a-87f51d07f5b0	30000000-0000-4000-8000-000000000011	jlVnGg5zSWumQnF7qb+7d40v5Yrfu6+Ev9B8cClxyRc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:21:04.059187+01	2026-10-18 00:21:04+01	\N
fcf40e36-c5c5-4c9c-9596-a3fdd53dba31	30000000-0000-4000-8000-000000000011	IvT8uMsXfnLDU11Tm1phQ/Q/OOGatxsg6VgfImaIzJE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:21:06.075187+01	2026-10-18 00:21:06+01	\N
57939524-563b-42c4-8a97-b63cec0cb4d6	30000000-0000-4000-8000-000000000011	1xvR0KwkzTOpiAB8h7V7OBDC+tps/dvO5czb+K+5CJM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:30:57.218427+01	2026-10-18 00:30:57+01	\N
c4e74232-03c6-4c58-ac88-9104331c1fb1	30000000-0000-4000-8000-000000000011	sizoO8EspEyDeid78LCgehA6+zu092aiXMTz5brgVvU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:30:59.778651+01	2026-10-18 00:30:59+01	\N
1b09c597-f881-4f32-9a37-c29e4ca2c510	30000000-0000-4000-8000-000000000011	/BMpcJOza3VxN1Cv9OApbIQiDclnx62oQtMpg/7ckO0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:31:01.609556+01	2026-10-18 00:31:01+01	\N
36036737-e8a0-4739-b0a4-7d630b35a4c7	30000000-0000-4000-8000-000000000011	iLUJWUvyEV9WroAgvOlkzk/aKnxgIqRStbAh1uPObn4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:31:02.931821+01	2026-10-18 00:31:02+01	\N
28565ac6-b87a-48ce-b2be-ce7f22b89b4c	30000000-0000-4000-8000-000000000011	ResbZ+s6cxubNLMpBAArh4iWKRO5QtwKHpgGUAS1MLw=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:31:50.346855+01	2026-10-18 00:31:50+01	\N
cd716bfe-3044-4172-a2db-a45da3c76338	30000000-0000-4000-8000-000000000011	Gv4ryilZyZOz+CHjB4xAkQNybtksOnj95zpgpeFvrD8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:31:55.135348+01	2026-10-18 00:31:55+01	\N
149d72a4-d2b9-4a57-bd50-6da798e420f7	30000000-0000-4000-8000-000000000003	jmsL81YWUnAJb4Gmr7HETBMGxnzYom6hU6f3g2E49AQ=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:32:07.775761+01	2026-10-18 00:32:07+01	\N
98f08df5-2a3b-4dfb-8618-098f6e905e72	30000000-0000-4000-8000-000000000011	2CCifZ30B91PunlH4JPqg+W7qdJTv8zU6V/HdjwtGyo=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 00:32:11.712807+01	2026-10-18 00:32:11+01	\N
971bb0fa-4f91-495c-8be5-91c1a0c964ef	30000000-0000-4000-8000-000000000011	Y24tLxMavpSyYOAA+EoBGdiC093Q0JmiFhiUbUDwcZs=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36	2026-10-11 16:44:35.628702+01	2026-10-18 16:44:35+01	\N
7af18587-0233-4f11-a892-c4e6b11e4ec0	30000000-0000-4000-8000-000000000011	QT6Rh1GA+frX7zCd6t6hSkUkfFi9RVGRjof2d92WQZE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 20:30:41.760229+01	2026-10-18 20:30:41+01	\N
9afcdaeb-d101-4321-8e19-d75249e30571	30000000-0000-4000-8000-000000000011	KH0wFkRqSQYb6zJSZz7NICUt8rW2+4gpYgZVgDpeJP8=	Mozilla/5.0 (Linux; Android 16; Pixel 10) AppleWebKit/537.36 (KHTML, like Gecko) Edg/155.0.0.0 Mobile Safari/537.36	2026-10-11 20:30:54.070042+01	2026-10-18 20:30:54+01	\N
556d8ba9-c3db-4884-894d-7ce30de3ac7f	30000000-0000-4000-8000-000000000011	/Zws4miq5K6ANZjWXY+HSwyKf20WdBSr+IuqmSA/xck=	\N	2026-10-11 20:53:00.149701+01	2026-10-18 20:53:00+01	\N
20d3a445-b3cf-4c2b-9abb-9ad44a9165ac	30000000-0000-4000-8000-000000000011	G6n+ieKuEOotC0lGMtv6TjAbYpXGgFwV1wwbiFNGsLw=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 20:56:52.897318+01	2026-10-18 20:56:52+01	\N
91955cfc-52e1-4976-affd-50bb20dcc90e	30000000-0000-4000-8000-000000000011	TY5vI3rGSYOai2M27ZrrgHLh/FuK/mYSmlfcih+xfM0=	\N	2026-10-11 21:09:42.32886+01	2026-10-18 21:09:42+01	\N
4c62186c-14f0-49e1-a9a4-35460e42d0cb	30000000-0000-4000-8000-000000000011	wPXA8lEGEnxILjSvEqiJkF9n3Sbaq0AOiw+rMOZikQg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:41.491416+01	2026-10-18 21:21:41+01	\N
361d0a78-e85d-4360-882c-306d2ffbdc9c	30000000-0000-4000-8000-000000000011	WHWqT50bvjVbS8WuPat0XQSY5wbkKUr0XosNxqA/K6k=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:44.003327+01	2026-10-18 21:21:44+01	\N
e5ccc441-fa87-423c-b228-d1f05c502ce6	30000000-0000-4000-8000-000000000011	R3ZdPsej0yfaESefz8enprPpm/X8BvC4y0jp5XBPwsk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:45.295433+01	2026-10-18 21:21:45+01	\N
79a88121-a7af-48ab-a90f-69af1063722f	30000000-0000-4000-8000-000000000011	p6RnPvCo7tKKrgwkp3xrGYiZZ/95Mkm5frzFK4ebeV8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:46.406072+01	2026-10-18 21:21:46+01	\N
c3a6d836-54cb-4508-9570-69d020156c07	30000000-0000-4000-8000-000000000011	+omMjvs1JUX6wIGaXf2M3KcyUUyYckejaBO162gfLKE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:47.456596+01	2026-10-18 21:21:47+01	\N
17230573-ec02-48e3-911d-3e342ca9a975	30000000-0000-4000-8000-000000000011	ioQahzRyXgq0S2IYNlP9Ck2AQ8ypTSSQGvqbwZjiPX4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:21:48.538597+01	2026-10-18 21:21:48+01	\N
74b0328b-4e64-4491-a5ce-7ee47ef2f515	30000000-0000-4000-8000-000000000011	0akAmfMXxwqZMkNRkUBtJ2MEd3MNJkyQf9mJJUin8r0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:24:23.479275+01	2026-10-18 21:24:23+01	\N
cfd11c00-03cd-4e23-bb8c-3e3b94086011	30000000-0000-4000-8000-000000000011	qw5YyJOyiPxTz2baIaGOS6N5gwBCncQmEIVV0uYb5ps=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-11 21:35:48.970559+01	2026-10-18 21:35:48+01	\N
316daf37-1d6c-40ca-854e-7bfc45438cf3	30000000-0000-4000-8000-000000000011	XWmxDwvIAjrahPxY6CsXqutxI3DNYbaC3udH50TTxT0=	\N	2026-10-11 21:36:59.317824+01	2026-10-18 21:36:59+01	\N
3dddaeb4-cc2d-43a5-8c3e-b46a0bf1af82	30000000-0000-4000-8000-000000000011	jXenFSTpmDNCnBvSGZjP/GUc0fW58AqQJBrZD9mvAlY=		2026-10-13 13:53:58.715622+01	2026-10-20 13:53:58+01	\N
9cae1ead-17b1-40dc-88e5-784faa64ceec	30000000-0000-4000-8000-000000000011	7NVcMgvKPTP2aTY+UPoScK4D+pz8gKTZSLLc3DJoQW4=	ktor-client	2026-10-13 17:21:48.429556+01	2026-10-20 17:21:48+01	\N
56b2fe33-ab84-4a7d-88cb-c92af7b50506	30000000-0000-4000-8000-000000000011	pUCYhGGrtWNJw5RtOuACDyli3YJh+bj+iFalh2L+d8I=	ktor-client	2026-10-13 17:21:52.598833+01	2026-10-20 17:21:52+01	\N
5b53bc7e-6de9-4a8f-9618-d8601ba52457	30000000-0000-4000-8000-000000000011	nrkBAmjsD2RJ1ZeoBcL6EoYWOxJZyEn6DGdOfgvOAqI=	ktor-client	2026-10-13 17:22:11.679505+01	2026-10-20 17:22:11+01	\N
8d96c7ca-f877-41db-bb2e-3c836db44589	30000000-0000-4000-8000-000000000011	WWtpm2qZrINqInbhp+hygJCObEKqLlOhDWa8+FOnssI=	ktor-client	2026-10-13 17:22:14.066527+01	2026-10-20 17:22:14+01	\N
8adfc162-5130-47e5-ae0f-b10dea9cb8d1	30000000-0000-4000-8000-000000000011	ciG7ShsPkDOK+/hmmVNF6CRvnLq4FVHnHfV40bYdb7A=	ktor-client	2026-10-13 17:27:47.315396+01	2026-10-20 17:27:47+01	\N
bc1b6dbd-aa7d-4a5e-a9db-3b587c274d54	30000000-0000-4000-8000-000000000011	WumVy4fz1N4E/2fD35CG6ugHFcPAOXmIdYpNJt2UKV0=	ktor-client	2026-10-13 17:31:23.501696+01	2026-10-20 17:31:23+01	\N
4591d9bf-ea58-4474-b372-73f58a2658d5	30000000-0000-4000-8000-000000000011	a/RdtHxeeznXDaHculgD3BlG0qXwWgzZ2+DEaaI8POg=	ktor-client	2026-10-13 17:36:00.882881+01	2026-10-20 17:36:00+01	\N
baa1078e-1927-49ea-9483-895080872f68	30000000-0000-4000-8000-000000000011	BqZI9rN6CoLEDGnddBbUqjkbyvEsitHsk8JkBGNFKGU=	ktor-client	2026-10-14 04:44:57.038999+01	2026-10-21 04:44:57+01	\N
fb567f1c-7c49-4dea-a4cb-4ef9952d3bab	30000000-0000-4000-8000-000000000011	Dsu3DWsrPLFAJBLOtp1YeJxicmgQR848aqDAU0TKcNg=	ktor-client	2026-10-14 05:16:49.973597+01	2026-10-21 05:16:49+01	\N
5b409c9f-67ec-4206-9df2-c074ab3af222	30000000-0000-4000-8000-000000000011	dBFKGcT6kfBxO4eyAP13bbf3bDmZ04u8pXm/xUd7peo=	ktor-client	2026-10-14 06:45:00.106817+01	2026-10-21 06:45:00+01	\N
465ed05c-33a6-49a6-9c98-3a8badcc7e3c	30000000-0000-4000-8000-000000000011	OypKFGFu6suehWpqY1ITq/4Ng2XAfW0MLEKOHwpnxFA=	ktor-client	2026-10-14 07:20:18.931889+01	2026-10-21 07:20:18+01	\N
75721738-71a3-401a-ac7f-1637062c4d61	30000000-0000-4000-8000-000000000001	zBtG3rdsYosqL+j2Ij025ywIfOC5Ah6Is1P0LIxTesE=	ktor-client	2026-10-14 08:30:25.067174+01	2026-10-21 08:30:25+01	\N
61741fb8-92c1-4b1a-acee-820a4b9694e7	30000000-0000-4000-8000-000000000011	26Bqu469FlrYZVg1LijRgwjHuYP/w5Om7qsTtUt7m40=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36	2026-10-14 08:48:06.38881+01	2026-10-21 08:48:06+01	\N
6a653e17-d1a5-4a31-80f0-5ea06003de37	30000000-0000-4000-8000-000000000011	jBSyeMwTOdBTzyaWicVC1TpRj6TFDmtPoNXOPf2cTEU=		2026-10-14 08:51:22.753185+01	2026-10-21 08:51:22+01	\N
461ac77b-c456-4ad1-acff-48701086179a	30000000-0000-4000-8000-000000000011	9Hlhs16xWd5V9fRS21dW2OHTd1scauInGStiBe2IZBc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-14 17:29:01.172646+01	2026-10-21 17:29:01+01	\N
9e04d2d1-ab36-4728-a3f0-d8da93c34cb8	30000000-0000-4000-8000-000000000011	CaLtX/GqF6rPAyfRiwZERaWKI8SkqgPa48wXifkGWjs=	ktor-client	2026-10-14 18:15:46.971984+01	2026-10-21 18:15:46+01	\N
41aba815-838c-459c-ba6c-668a179bdc26	30000000-0000-4000-8000-000000000011	a2/OJnuG/DDTr/quhCv9qRxkfz3P6GrZ3BGH4i0awLg=	ktor-client	2026-10-15 10:12:18.470255+01	2026-10-22 10:12:18+01	2026-10-15 10:12:37.843829+01
29a02963-4dd8-4e32-a57c-78df79980c89	30000000-0000-4000-8000-000000000001	CQTw9tz0HhetZoDfGfj9J+5sITmT+AXSLanK32eOz9w=	ktor-client	2026-10-15 10:12:52.383278+01	2026-10-22 10:12:52+01	2026-10-15 10:13:47.818268+01
19a84e51-09a0-43e4-b16d-7caa7e1ccca6	30000000-0000-4000-8000-000000000003	vgp+96U/mx43HSRv226jzC7o6LitFQTqk5bMR8IXzTg=	ktor-client	2026-10-15 10:13:59.082+01	2026-10-22 10:13:59+01	\N
57714f20-595f-4529-9286-583b0d98bf5e	30000000-0000-4000-8000-000000000011	A/+Snkm45l9smx+pnZZbhYkUDxb/X7KwYcJ4FPSEkJo=	ktor-client	2026-10-16 10:52:17.527795+01	2026-10-23 10:52:17+01	2026-10-16 10:52:54.324302+01
b594f355-0962-4b23-8374-0ac0808cd01d	30000000-0000-4000-8000-000000000008	B5ygnGEIO1Rltb3gusW/sos88R9Ky9P7fK+laEHbt0c=	ktor-client	2026-10-16 10:53:05.246473+01	2026-10-23 10:53:05+01	\N
04a23dbc-d1be-439c-a99b-4f8cf0d40f93	30000000-0000-4000-8000-000000000008	cT5ozJhfEd4prD5AFsxhPNvl+AefcQdrT45ukxlokkA=		2026-10-16 11:15:08.990073+01	2026-10-23 11:15:08+01	\N
e3661c6c-49d4-4981-bcc3-fb99b957865b	30000000-0000-4000-8000-000000000011	mP4l/QbDSeRQe+guzw1usyC+9DDJ0hqkqMT90ULvIvM=	ktor-client	2026-10-16 14:38:31.3062+01	2026-10-23 14:38:31+01	2026-10-16 14:40:46.631073+01
cdd727b4-e327-4240-8a3b-7e3d387b6ea1	30000000-0000-4000-8000-000000000001	80A9JnKeqvLeVaukawwSMqKarIKqNcmpzBSqoRGfPnk=	ktor-client	2026-10-16 14:40:54.911086+01	2026-10-23 14:40:54+01	2026-10-16 14:53:28.381622+01
7e2cf88e-7afb-42bd-b4ee-5dcc69fbf450	30000000-0000-4000-8000-000000000011	xQ0+UkN29aLLRBsXYAffoIzjT+XCK3AwZT6EH/HkOA0=	ktor-client	2026-10-16 14:54:07.893006+01	2026-10-23 14:54:07+01	2026-10-16 15:04:07.466256+01
8d48b404-bd02-46ed-aaf7-24f8874c2f2e	30000000-0000-4000-8000-000000000001	8R2GgpsbhVEVQxSTysTaECi+1gK6EqeV2/0qHBn+oSs=	ktor-client	2026-10-16 15:04:37.767453+01	2026-10-23 15:04:37+01	\N
c5cc8ac4-a834-491f-9c42-bb1695b4784d	30000000-0000-4000-8000-000000000011	C91nMOYg88hDZbQcJuhitQzgl7U3YGjDFs4koPfVUVo=		2026-10-16 15:09:25.839826+01	2026-10-23 15:09:25+01	\N
7e7c5f94-6a01-40aa-b9be-51c39b2bd824	30000000-0000-4000-8000-000000000001	dWw91PFCh3vunXTsvqlJJPz7xqM9jUNZhAvvjsuzC0I=	ktor-client	2026-10-16 15:44:44.244925+01	2026-10-23 15:44:44+01	\N
d160c169-f2fa-4c81-ab0f-1b51d92fab3c	30000000-0000-4000-8000-000000000001	V/Nu4jQcKQxcH9KkWwJpMMOtgXGKj6GGQgbP8JX2d0I=	ktor-client	2026-10-16 16:30:36.229235+01	2026-10-23 16:30:36+01	2026-10-16 16:49:27.188076+01
207e889e-f031-4167-b6df-adb45281e30c	30000000-0000-4000-8000-000000000011	Z9t9iDoOjDcesuZll1TH9mstDPusx/xAD7w/BCNHrNk=	ktor-client	2026-10-17 02:17:04.832124+01	2026-10-24 02:17:04+01	2026-10-17 02:46:11.218043+01
dace2a80-ef60-4a4e-87fd-7ef26ebc2255	30000000-0000-4000-8000-000000000011	dQST8vpHL2Gc1D/8M+m4T4WPY0aAWiTOf0srAvnL3xc=	ktor-client	2026-10-17 02:46:37.212753+01	2026-10-24 02:46:37+01	\N
ac606eab-de80-4843-98a6-82de4cd45899	30000000-0000-4000-8000-000000000011	cDGH1GRYnXedw6wqElx7ogPt+aRXRuTdBAOR9eOjWbs=	ktor-client	2026-10-17 03:43:40.212774+01	2026-10-24 03:43:40+01	2026-10-17 03:51:58.710698+01
ded40d31-cc2f-42bf-b360-ba41cbb62376	30000000-0000-4000-8000-000000000001	Tqnsi3RWv7ak9zAgj7OaJWT1Bnv4g5xYdECFSrFCG9g=	ktor-client	2026-10-17 03:52:20.166326+01	2026-10-24 03:52:20+01	\N
1bafef34-dd53-4457-9ec6-341d04b60169	30000000-0000-4000-8000-000000000011	G+r5fkwsdqsSwFxolVUULdwz5+lm0cYywCu6YCwnXMk=	ktor-client	2026-10-17 04:32:27.910266+01	2026-10-24 04:32:27+01	2026-10-17 04:39:27.278349+01
2a726ea8-029d-46de-bd10-d0e8040d51f4	30000000-0000-4000-8000-000000000001	QUhJZcWlhPtmhINwpwvyS+IjNGwblbPSdbV/O28YNyA=	ktor-client	2026-10-17 04:39:35.415982+01	2026-10-24 04:39:35+01	2026-10-17 05:00:23.707734+01
ed763a5e-c04b-4eb4-bb3f-d7309ef179d2	30000000-0000-4000-8000-000000000011	LeDpPRmcqkJzqV2FcA9rZd4a1JeuDiEjZqcJYIgV408=	ktor-client	2026-10-17 05:01:00.878539+01	2026-10-24 05:01:00+01	\N
ac18c0f8-721b-4b63-9fe1-0b3d7d784b3b	30000000-0000-4000-8000-000000000011	Sj7oSUxfMJMWI0zstdinDvN2ZcE2V5BftsBf5Jrm5rc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-17 10:15:55.823772+01	2026-10-24 10:15:55+01	2026-10-17 10:24:57.765409+01
16be3ea6-fdaf-4e47-8fa0-f2ab1f27bfd3	30000000-0000-4000-8000-000000000008	4Lom8oJYOncAfjeCB1w8ZbotjxlMV7PKAyTOUggn5Ps=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-17 10:25:14.740722+01	2026-10-24 10:25:14+01	2026-10-17 10:29:14.922609+01
1f2f0496-6efb-4670-a992-62bd1f6e789d	30000000-0000-4000-8000-000000000011	eM9J4gxINjrnrTm5Cuyi5MDZSYagsj1xYCI7SMi9luw=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-17 10:29:18.04047+01	2026-10-24 10:29:18+01	\N
168cfbea-af16-46fc-8f87-95636d6a29d8	30000000-0000-4000-8000-000000000011	iwO8eeRG79wYdafQTGtp9yL80U1orLKSUWB+Jsd6b78=	ktor-client	2026-10-17 11:17:49.297677+01	2026-10-24 11:17:49+01	2026-10-17 11:42:05.574448+01
d31c9fba-a6a3-4f23-94cc-d24eef7f43b1	30000000-0000-4000-8000-000000000001	MTk8YaCZMnyy+4llAPk2KMI7SFgLsuir0aFkc/rUTMY=	ktor-client	2026-10-17 11:42:29.601907+01	2026-10-24 11:42:29+01	2026-10-17 11:58:41.784864+01
e988a2eb-a0e2-4a42-a7fc-f6b1f1578fe7	30000000-0000-4000-8000-000000000001	e2MGHcMP8pyBWPFUN82PYDaam0+xPQ+nJWB9Q7qaVfw=	ktor-client	2026-10-17 11:59:48.889079+01	2026-10-24 11:59:48+01	\N
c70fb665-e2e9-4fab-8f09-2a8b3a531e6b	30000000-0000-4000-8000-000000000001	k4Z9fRT/V38a9Vrg4g6bcR6N29c+ix0Bqkr23oH/HO8=	ktor-client	2026-10-17 12:39:33.958895+01	2026-10-24 12:39:33+01	\N
fcdad6dc-26c8-49ef-8dec-6337db3d6065	30000000-0000-4000-8000-000000000001	lo3CSBzV4ujp6QwQ4FVRuvTU9D9pzl0zijkxxRHuYR8=	ktor-client	2026-10-17 13:10:37.944445+01	2026-10-24 13:10:37+01	\N
bfed7510-46a0-43c8-83b7-ca46004870a2	30000000-0000-4000-8000-000000000001	vNNP1wj0xGs1KIfgRI4EOX75jgwUgbXPC9QG7va4Zq8=	ktor-client	2026-10-17 16:38:42.404754+01	2026-10-24 16:38:42+01	\N
5ce27bd6-63a2-44d9-bb9f-f5be89d8a53e	30000000-0000-4000-8000-000000000001	8js1/O1heVcoEXQ054Hf8vUjrlu019XTjiw3rxOaRyc=	ktor-client	2026-10-17 17:09:36.146765+01	2026-10-24 17:09:36+01	2026-10-17 17:17:46.365965+01
4ba74ecb-98f8-4b40-b264-4d9606e2fa28	30000000-0000-4000-8000-000000000011	v7sMQIzGdiCEDrVvqFO+Ja3fDcJtRFrhL9ZNd8XRYXs=	ktor-client	2026-10-17 17:17:54.987148+01	2026-10-24 17:17:54+01	2026-10-17 17:31:17.821069+01
a215cb55-bdc7-47d9-a4f5-d53ec5ada66a	30000000-0000-4000-8000-000000000001	2YtzeL1DvlWFA7AVapiu3WE3U+erYsxnIBvryrEQnvg=	ktor-client	2026-10-17 17:32:01.024925+01	2026-10-24 17:32:01+01	\N
347bdb27-f30e-48d8-a6e4-1ab317fb437a	30000000-0000-4000-8000-000000000011	jzpAUXJrS5ofN1fBEjNPSR4PZmk5jIL4UxND/+mPU/g=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-17 17:46:05.591508+01	2026-10-24 17:46:05+01	\N
58580896-5268-4259-93ce-70cbc0e2db91	30000000-0000-4000-8000-000000000003	qfP2UPyUNd1bHxPYipY/N3F2KpjWw/W2gEg3lFPXWws=	ktor-client	2026-10-17 19:25:04.108151+01	2026-10-24 19:25:04+01	\N
12387fe6-04db-4d66-915c-f459a8d78330	30000000-0000-4000-8000-000000000003	Hff0Vg56ly/NWV+6cSy26jlRIWcVYe3hCwpQWfMrvB8=	ktor-client	2026-10-17 20:21:54.299879+01	2026-10-24 20:21:54+01	2026-10-17 20:45:27.489662+01
653ff4fa-8301-4d18-8955-17e80add14ec	30000000-0000-4000-8000-000000000011	085sUnZSPqnJ4toAC7nHZyF4qx5s/4xkEK+SCwycB1o=	ktor-client	2026-10-17 20:46:13.182478+01	2026-10-24 20:46:13+01	2026-10-17 20:50:23.027962+01
822b88cd-ae34-414e-8c07-23252585c89f	30000000-0000-4000-8000-000000000003	mDeGwvUQd0QNlk7rrtLRyGRMUzY3FO4Tl6H+IeUj/B0=	ktor-client	2026-10-17 20:50:33.840481+01	2026-10-24 20:50:33+01	\N
04141e31-38ac-4143-8580-2cb1fd0b2365	30000000-0000-4000-8000-000000000011	k2PU/It6Zl25sKM6UCiRMyWPn3/5YxOhAWD5CbGgYhc=	ktor-client	2026-10-17 21:31:10.959971+01	2026-10-24 21:31:10+01	2026-10-17 21:33:00.185575+01
dbfb2cfe-855d-4304-b07a-8a5767c8ecc8	30000000-0000-4000-8000-000000000003	UWfuB0xTG57TQN1V+zbZmpzBKZ+aE7uK4h/yWfYpGVw=	ktor-client	2026-10-17 21:33:09.79714+01	2026-10-24 21:33:09+01	2026-10-17 21:52:45.15567+01
6ca119cc-1853-4fa8-a402-0dfab1532c1b	30000000-0000-4000-8000-000000000003	ZGgwBTIgYbGS04LSBKPI0vjwRfUb4WiHYQDD11EhnfM=	ktor-client	2026-10-17 21:52:48.040853+01	2026-10-24 21:52:48+01	2026-10-17 22:00:29.785197+01
de642e8f-134c-48c0-850a-dc0e90efaba1	30000000-0000-4000-8000-000000000001	ay02jJ0gix3WKBU6uwP3eUE/qPXRXbzDRdES/syxgNw=	ktor-client	2026-10-17 22:00:37.915839+01	2026-10-24 22:00:37+01	2026-10-17 22:30:13.41205+01
7636ce12-6f3c-46ba-82d0-5dd59be75d6f	30000000-0000-4000-8000-000000000001	looE8/b0ScVwWc1hFMPxS+5B0sNdEPrLVkvWH8Uza6A=	ktor-client	2026-10-17 22:30:16.012442+01	2026-10-24 22:30:16+01	2026-10-17 22:35:54.64248+01
e66dc276-11f7-4d77-86b4-c092106a26a8	30000000-0000-4000-8000-000000000001	UucMRBysk5/C/1bQL3AIAE9uA8yhCcSbF7kzR7Mu3hc=	ktor-client	2026-10-17 22:35:57.017717+01	2026-10-24 22:35:57+01	2026-10-17 22:40:46.442151+01
af8f0f4d-58c1-4f11-ace7-c713286da1de	30000000-0000-4000-8000-000000000003	F03CjtDeXyM0yvpvUmhB+mR7T5ajPqYv74VDT2fOgDE=	ktor-client	2026-10-17 22:43:51.346756+01	2026-10-24 22:43:51+01	2026-10-17 22:44:36.12462+01
5ab727c2-959b-4435-a246-b8b074108d9f	30000000-0000-4000-8000-000000000001	8Q1vMhSu0iQyxzHBpV7Dfy6igt/pmTS8NHjPYDt+Sh4=	ktor-client	2026-10-17 22:44:44.369716+01	2026-10-24 22:44:44+01	2026-10-17 22:46:08.555696+01
3548309f-c554-4302-b3f5-414cc8b89987	30000000-0000-4000-8000-000000000011	JOpyAz/zUfdUN3RagbwwTS6bGjwW/1WmKW6XYt24Cg4=	ktor-client	2026-10-17 22:46:16.627525+01	2026-10-24 22:46:16+01	2026-10-17 22:47:56.655811+01
cc7b0f6a-2238-43bd-bb07-0f7d493fa984	30000000-0000-4000-8000-000000000002	mRtCe1S7EYp0Xk63RiEi5bV8UUvM6y58aq3LAgZY7X8=	ktor-client	2026-10-17 22:48:08.752217+01	2026-10-24 22:48:08+01	2026-10-17 22:48:59.350826+01
7884d6e6-ebb4-4546-b238-5d8e778ea732	30000000-0000-4000-8000-000000000011	AzgK/JT+uxfeI6kiikwdKOgw6buwlr9ObY8WblIi3M4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-17 22:51:13.643009+01	2026-10-24 22:51:13+01	\N
2e94a88e-b04e-4bd7-b4c8-29ab40e73540	30000000-0000-4000-8000-000000000001	GxbwJAWmPMfoBxtB4FEkm8rF9VvLqHL7VkYfNXGx5hg=	ktor-client	2026-10-17 22:49:07.188382+01	2026-10-24 22:49:07+01	2026-10-17 23:03:26.717497+01
374068b0-c481-4ac7-ac2e-ef06b8d0d751	30000000-0000-4000-8000-000000000001	yH2A0f++rQkJxxIKsNPJMJGv3qrFcWL2CSakZnBXAhI=	ktor-client	2026-10-17 23:03:28.93714+01	2026-10-24 23:03:28+01	2026-10-17 23:12:29.987321+01
08eec514-5da9-4031-9070-b7a61539fcd5	30000000-0000-4000-8000-000000000011	uvKc7huTAIuybFAGeKotS/GfwXS2El7G2R22+oWhR5A=	ktor-client	2026-10-17 23:12:40.675956+01	2026-10-24 23:12:40+01	2026-10-17 23:14:14.013426+01
9d8e27a3-26df-452c-a6a0-9dd243e529cf	30000000-0000-4000-8000-000000000102	t7/5A8lALnuIz9Bt4X1J2Jdjb5MJJ+pwkHPbNSDg+zk=	ktor-client	2026-10-17 23:15:17.204298+01	2026-10-24 23:15:17+01	2026-10-17 23:16:06.441179+01
db5bad60-f902-4697-84eb-3a4992a92d93	30000000-0000-4000-8000-000000000011	uIBcj1hQx2onH6WlEe9AOapQEnvjwU0XCvxSnvMsoaY=	ktor-client	2026-10-17 23:18:37.025703+01	2026-10-24 23:18:37+01	2026-10-17 23:40:47.648789+01
327d0f9e-73e6-400e-a02b-762bf553d13a	30000000-0000-4000-8000-000000000003	SWsWVU1EbKAMiLpJZqKnvXUV2yZ5eeKzrsnAlyzwRqE=	ktor-client	2026-10-17 23:41:27.656911+01	2026-10-24 23:41:27+01	2026-10-17 23:42:08.443499+01
f71d120b-cf56-4207-806e-3ea17f8fdd87	30000000-0000-4000-8000-000000000001	NUofOyKPLKLkdOMTSZSMHQFSGK0lp1picLMHbJdM+/g=	ktor-client	2026-10-17 23:42:15.974739+01	2026-10-24 23:42:15+01	\N
9ce1bcb5-0bb9-4df7-89bd-c0654fb2ef05	30000000-0000-4000-8000-000000000011	w190AXR5SgmCUjI4NK57ikMRJ1oEgKlKVX7Ka5eP5lE=	ktor-client	2026-10-18 13:30:15.007345+01	2026-10-25 13:30:15+01	2026-10-18 13:35:03.841014+01
b0094147-b492-45d2-b6b4-bcb7d60f049d	30000000-0000-4000-8000-000000000003	4PR+RzHoXknwWTf2WdSityTvcr6jP9OF+8UXmD4cMBM=	ktor-client	2026-10-18 13:35:15.959397+01	2026-10-25 13:35:15+01	2026-10-18 13:35:38.227505+01
af6a210a-15a3-447a-bf3c-41f9a0b38ccf	30000000-0000-4000-8000-000000000001	eUi6fHtwr0TXy2vBrxi7lkOsuMqGUrveNozwhfymc2A=	ktor-client	2026-10-18 13:35:45.272624+01	2026-10-25 13:35:45+01	2026-10-18 13:50:45.141527+01
10fb4b3d-fc8d-47b5-a5e1-003aa40b338a	30000000-0000-4000-8000-000000000001	S01yCevNZKjCYSoRpzl9NwvtmBTJBcBdVA6v0Bi3mkk=	ktor-client	2026-10-18 13:50:47.282103+01	2026-10-25 13:50:47+01	\N
8f87174e-024f-4287-a464-cf04df1eb60d	30000000-0000-4000-8000-000000000001	Or3hD10zYVEqvhzsXCf90vdyPX8EVrqgK9mKz39qJvw=	ktor-client	2026-10-18 14:34:58.666661+01	2026-10-25 14:34:58+01	2026-10-18 14:37:38.315774+01
c6e33c64-e974-447c-b378-dbe965abfdc3	30000000-0000-4000-8000-000000000003	ZFeYauMuhCYPHDVhe3Nv0Mo91DXeThCKbm0gGbyaFBU=	ktor-client	2026-10-18 14:37:47.792299+01	2026-10-25 14:37:47+01	2026-10-18 14:39:29.878384+01
4c8972db-181c-4ee8-95ac-59adafa14247	30000000-0000-4000-8000-000000000001	fG85DyV+TB6sYrOAU7nyGYw4q2cPv+LJr9dPUBb/0tY=	ktor-client	2026-10-18 14:39:38.507331+01	2026-10-25 14:39:38+01	2026-10-18 14:40:24.794337+01
7cbbf9b2-e59c-494e-b9dd-9fbcdaac3b41	30000000-0000-4000-8000-000000000003	tm333tioMv/pO8wRp4F8ojfSj9wmuiR7ogJ6vhN0AH8=	ktor-client	2026-10-18 14:40:37.339786+01	2026-10-25 14:40:37+01	\N
4bc39940-c0f4-4fed-9023-aadf5450f0cb	30000000-0000-4000-8000-000000000001	gAPq5EnoIpELsahjiwvffFxx+oxt1KdlwObNWSYSPxk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-18 15:20:32.205847+01	2026-10-25 15:20:32+01	\N
6a091051-e189-44f5-b83a-b604e2152aa6	30000000-0000-4000-8000-000000000003	yq9vnHBIJn2+MIySyDQGpeFYLMYMYDtD8Tunrv0ut6c=	ktor-client	2026-10-18 15:46:08.58828+01	2026-10-25 15:46:08+01	2026-10-18 16:02:26.072065+01
2917636f-1d72-45ca-b5de-e792779f1de2	30000000-0000-4000-8000-000000000011	bfgXqa40SLqGdMV3V6J93YAVz9wggt+qzk4cisUN8nE=	ktor-client	2026-10-18 16:02:36.256246+01	2026-10-25 16:02:36+01	\N
ff3d94e5-b70f-4ee5-816a-2a646cb3d2d7	30000000-0000-4000-8000-000000000011	bopw02K7kk3rjB85G4zXUVkMf0uqsvggwvj+Oy2+TME=		2026-10-18 16:18:04.579203+01	2026-10-25 16:18:04+01	\N
be2eb4bc-e7ec-49e5-aa48-48823ab9db45	30000000-0000-4000-8000-000000000011	aLmfIJc+yDjHgOtmvfkJMgfknluEx5oYYUMQWjwzbaw=	ktor-client	2026-10-18 16:40:22.924806+01	2026-10-25 16:40:22+01	2026-10-18 17:01:31.26643+01
252f2462-9a45-46d2-ab66-68eded0955c2	30000000-0000-4000-8000-000000000004	QydwY8jqJIQLK62fCT9mzjtCWTVtRgFeuDjKHkNq1iY=	ktor-client	2026-10-18 17:01:53.612745+01	2026-10-25 17:01:53+01	2026-10-18 17:02:35.371753+01
bf4c26e5-227b-424d-af9e-f6a92a1ea028	30000000-0000-4000-8000-000000000003	IR+bZUOEMfQkd0j3BXBGmoTGbnm/NCOY8kjv2TbrRVI=	ktor-client	2026-10-18 17:02:50.751549+01	2026-10-25 17:02:50+01	2026-10-18 17:03:15.499252+01
9b903c45-f488-4e0b-8b98-36664bf675fc	30000000-0000-4000-8000-000000000001	3AWn/jOQNpVQFKGnGewdDlbNuhjBUdLod0Hz9w9KxXY=	ktor-client	2026-10-18 17:03:23.490428+01	2026-10-25 17:03:23+01	2026-10-18 17:04:33.039462+01
d8419bee-2d17-4761-9f7c-2425099901de	30000000-0000-4000-8000-000000000003	uopVP2lJm1y1oS5qLkNGUIaVuydzh1TOmFvrG/2J8S0=	ktor-client	2026-10-18 17:04:42.849535+01	2026-10-25 17:04:42+01	2026-10-18 17:19:55.835564+01
2dc32b67-4b24-40e8-a241-c4ced95411e7	30000000-0000-4000-8000-000000000011	S4sQ+/wdaPid+w+E4HDiWHABRNzNa3AD/Zjd1sGBGx0=	ktor-client	2026-10-18 17:20:40.621558+01	2026-10-25 17:20:40+01	\N
e9ed01c1-7e31-429d-bfbc-e75f4c194a0e	30000000-0000-4000-8000-000000000011	13nNzdYaZz3cXSjmTCwR+yKHYSZiOApozXPiJIHsGsA=		2026-10-18 17:25:19.512681+01	2026-10-25 17:25:19+01	\N
f01b4614-5a71-4ce6-bc86-54fbdb497109	30000000-0000-4000-8000-000000000003	o0pceZqzDobJqLQexveR0A/X2JiCjHMKQRHeHHcy6Ew=	ktor-client	2026-10-18 17:52:19.195708+01	2026-10-25 17:52:19+01	2026-10-18 17:53:21.92616+01
e33d2135-e47f-4d84-a1fd-bf336c2a0460	30000000-0000-4000-8000-000000000011	jEiNB62Ew0jG8G1GPkyVukcvl5rSGo8hbUAQheGbYss=	ktor-client	2026-10-18 17:54:09.974511+01	2026-10-25 17:54:09+01	\N
bce34ca3-a4ab-4f7c-982e-f4ba36aa543d	30000000-0000-4000-8000-000000000011	rO3hAbwhZSeXCiHpedlF5fouMGxhJrm7V0jaOjo1JOU=	ktor-client	2026-10-18 20:54:03.443384+01	2026-10-25 20:54:03+01	2026-10-18 21:17:31.138887+01
aace5bde-07b0-48df-9c95-f66ea9caa388	30000000-0000-4000-8000-000000000003	g/vlBE8snVgpCKjjykvruMEwh1fDUySsUZT7oMYQ+rA=	ktor-client	2026-10-18 21:18:07.92728+01	2026-10-25 21:18:07+01	2026-10-18 21:33:13.409163+01
b6091db6-d606-49d3-bba6-dd7f33c78084	30000000-0000-4000-8000-000000000005	vviXvdoqZe50DOs3+Tc/wjVw3+AdpavUL865DVrkyAM=	ktor-client	2026-10-18 21:34:10.959988+01	2026-10-25 21:34:10+01	2026-10-18 21:59:35.393804+01
71d8f899-1a1b-4bd9-980b-5ad46ea923f9	30000000-0000-4000-8000-000000000011	uo6PMyZ+pZE/RcssJxv4O2eUKR4Oba2rVr1T4UOh4oU=	ktor-client	2026-10-18 22:00:17.341788+01	2026-10-25 22:00:17+01	2026-10-18 22:22:12.582399+01
99ee4504-d7cf-47f4-823d-839548a01b3c	30000000-0000-4000-8000-000000000003	Fn8yb6Bd2ePOv9BXqBk//TQPxneqmYePQP4f3vCivb0=	ktor-client	2026-10-18 22:22:24.992735+01	2026-10-25 22:22:24+01	\N
8571b76a-f163-4ff3-a0ce-2da089029af1	30000000-0000-4000-8000-000000000011	yOt41DDc+scW9fRFJAgs1v/2Y3CZy6jUcmgJjBQlAis=	ktor-client	2026-10-19 00:11:41.66996+01	2026-10-26 00:11:41+01	2026-10-19 00:14:37.638561+01
b1c997c9-1dde-4c05-85ab-a1df9c2ca123	30000000-0000-4000-8000-000000000003	CCC5jgqm/lBhIuriqEXrmBA/EsyIRPWVlfV+fzkmR7o=	ktor-client	2026-10-19 00:14:47.604877+01	2026-10-26 00:14:47+01	2026-10-19 00:17:39.5009+01
e5296a27-1014-4895-8ba8-b2d3cb29b9fd	30000000-0000-4000-8000-000000000003	L2N6Raf23A6QWHWgs1VukFiqGXZ0EeimNJrpZoLomV0=	ktor-client	2026-10-19 00:18:11.594906+01	2026-10-26 00:18:11+01	2026-10-19 00:29:48.659355+01
42773de7-e89e-4847-869d-eab49dca9be7	30000000-0000-4000-8000-000000000001	WZjJm81XieHuNixml8lqbQNgOsTlURIVqVRgSEEqvkE=	ktor-client	2026-10-19 00:29:59.567253+01	2026-10-26 00:29:59+01	2026-10-19 00:34:39.404679+01
dd125c89-5b5b-462b-9311-70ae30dc04aa	30000000-0000-4000-8000-000000000003	XZggVabFMGubCONyGlRjHZ3fJikBY8M2xPvq6XDyoGA=	ktor-client	2026-10-19 00:35:22.336045+01	2026-10-26 00:35:22+01	2026-10-19 00:44:19.773289+01
756433e0-b0ec-4e12-9d74-49bd5bc9caec	30000000-0000-4000-8000-000000000003	7E6jFs7aweDY/XJ1zXVbhuQZJfZSzJohPJK4ay1E1Ww=	ktor-client	2026-10-19 00:45:10.274087+01	2026-10-26 00:45:10+01	2026-10-19 00:48:33.845011+01
a8b3a78d-dfd2-4bf4-8538-71cf0ccff621	30000000-0000-4000-8000-000000000003	km5G3REoI4lLqxQP7whlBHFniDkr0pJ8ILytvTPc7ZU=	ktor-client	2026-10-19 00:49:20.494379+01	2026-10-26 00:49:20+01	\N
03c6207a-426c-43a8-bea9-9eea2fa8891d	30000000-0000-4000-8000-000000000003	V9SheeMHkY7oojSpJg8oGwvjzJalFv3ZX5HUrZNloDY=		2026-10-19 01:17:02.774391+01	2026-10-26 01:17:02+01	\N
51559a04-7102-478e-879d-643297bfb485	30000000-0000-4000-8000-000000000003	am3K6I5XBDolSW169QT/NxNtWcgbFxttO/5jMiOou7I=	ktor-client	2026-10-19 01:22:27.306541+01	2026-10-26 01:22:27+01	2026-10-19 01:23:27.236798+01
2cb05d9c-38a5-4390-92b0-6622ae2addf4	30000000-0000-4000-8000-000000000003	JcXeWDPxZdW5H7Bh6gN/xa3zJnZRq3TorxhGhelqdpE=	ktor-client	2026-10-19 01:23:35.661078+01	2026-10-26 01:23:35+01	\N
2566cad4-a700-4d3f-aa82-75d09fca59cf	30000000-0000-4000-8000-000000000003	ASmxEccMyRDHC3kamu9OxLEmDJ37YpdKQzBiZNFJv1o=		2026-10-19 01:26:04.432462+01	2026-10-26 01:26:04+01	\N
4adc21de-0d7d-472e-ae69-f2a41aa35f89	30000000-0000-4000-8000-000000000003	vxxOrMUnNsHo7BktBBF2hZW6bt4nXtVucwnPbYrd3P8=	ktor-client	2026-10-19 12:56:19.579255+01	2026-10-26 12:56:19+01	\N
cbb6cf0f-efdb-494a-bcef-99d1a49ff0fd	30000000-0000-4000-8000-000000000003	xOBqwJMmc+DsPoJSKzNvHPugNCHONJBK9qzHYzLPoHE=	ktor-client	2026-10-19 14:20:20.786455+01	2026-10-26 14:20:20+01	\N
8869f3ae-a1fd-48f3-9846-8361afaaf596	30000000-0000-4000-8000-000000000003	iMae8jT2FgAgOwOmKbZ4gfuhyqXf8KxODox/E7hQ7t8=		2026-10-19 14:36:42.698332+01	2026-10-26 14:36:42+01	\N
96f1a15c-63a7-4f7c-97f2-45d54d966128	30000000-0000-4000-8000-000000000003	UNinDqRihjdhqV0HAlkJlH1Kj+l5WH2zX+XkNffqPYo=	ktor-client	2026-10-19 15:03:50.736314+01	2026-10-26 15:03:50+01	\N
13240c23-da2a-426b-bc21-9c2e17440902	30000000-0000-4000-8000-000000000003	I9S+rHMHMPVXJL09zC54VOroxVZuvxwk2TK9jG6YCzY=		2026-10-19 15:42:57.717853+01	2026-10-26 15:42:57+01	\N
a712f3a2-f18a-4fc7-ad17-c925c9a35714	30000000-0000-4000-8000-000000000003	XcbSNbdWB/EqpR8WP68NyHhYSzZsdxqqm0iID5S+eU0=		2026-10-19 16:19:54.991705+01	2026-10-26 16:19:54+01	\N
61b8d47e-b862-46bd-a12c-61644ed2e84d	30000000-0000-4000-8000-000000000003	f+E4atA4faavt57O20hKoCQWsi+bcLW0qiUOQTmpAXA=	ktor-client	2026-10-19 16:21:30.005075+01	2026-10-26 16:21:30+01	\N
ff6a5804-3a85-414c-b907-8c06c257715d	30000000-0000-4000-8000-000000000003	NcT9Kj+QK0sN4Ahubal9dekvz5eJiGFy2IIVwNtCKX8=	ktor-client	2026-10-19 16:53:06.862351+01	2026-10-26 16:53:06+01	2026-10-19 16:56:21.800943+01
56e7b997-b504-4a48-9d22-9bedf9622673	30000000-0000-4000-8000-000000000003	xfRiUVtcxp0aR3cQhcMp6NjuN2JyT7f5i7II6vj8gLU=	ktor-client	2026-10-19 16:56:23.776157+01	2026-10-26 16:56:23+01	2026-10-19 16:59:03.233946+01
45b2ce0d-2ebe-4d60-96b0-a13989991be3	30000000-0000-4000-8000-000000000011	mcwQ/uKMU4kNcmy25aVwlLK0gCXwSbvpHTTeqd5+QyY=	ktor-client	2026-10-19 16:59:36.501363+01	2026-10-26 16:59:36+01	2026-10-19 17:12:18.213724+01
b370eff4-eb12-46b0-92c8-8cc6f94ed1fd	30000000-0000-4000-8000-000000000003	dRu3MIZtHnyHDLw8mtLeFcqvG3aa0mhbMcWCwxI8qBo=	ktor-client	2026-10-19 17:12:27.507811+01	2026-10-26 17:12:27+01	2026-10-19 17:16:23.704655+01
c216adb1-2eed-44ca-9e7a-0dbd2eb65ac0	30000000-0000-4000-8000-000000000011	djiHQY4xmHzkksrc3/lsQ21Q6oxJbLj1OccZXQnZ9UI=	ktor-client	2026-10-19 17:17:08.647983+01	2026-10-26 17:17:08+01	2026-10-19 17:18:41.589009+01
07cf3bc0-0fee-427b-89a5-7c23799f6c15	30000000-0000-4000-8000-000000000003	Jx7MBFpq7zJ0srcERmu6q4CIAp3EyACD3/nl5qWCCmE=	ktor-client	2026-10-19 17:19:25.488865+01	2026-10-26 17:19:25+01	\N
0057a72b-fddf-4a03-b46c-34354227e008	30000000-0000-4000-8000-000000000003	WK9jk+UqoVUEJqteT1xdOtcEXgJE+7bi4ZqAEhD7f0U=		2026-10-19 17:25:29.733003+01	2026-10-26 17:25:29+01	\N
fd95d336-f566-4ce4-95bc-16069433b737	30000000-0000-4000-8000-000000000003	nunbZYOVzB1LBWEJYA5tq2Uv1gYa/bvsjSX1XNBuuxc=	ktor-client	2026-10-19 17:50:26.610462+01	2026-10-26 17:50:26+01	\N
5f98ff84-3397-4b7f-aefa-a2ddea315447	30000000-0000-4000-8000-000000000003	xB1VTgBTUbk4H4+MtMXOkW51OspPIZADKo7/NavMK5k=	ktor-client	2026-10-19 18:36:00.125871+01	2026-10-26 18:36:00+01	2026-10-19 18:36:45.899231+01
a91e1349-b2ac-491d-b146-3e8f6479c243	30000000-0000-4000-8000-000000000011	seZ68MFRsmVO6cFlqXogYCbBgKE3Bcu8TNa5ttpxu5o=	ktor-client	2026-10-19 18:36:56.863542+01	2026-10-26 18:36:56+01	\N
37435d52-5714-4ac9-a6f3-60e7f698a1ca	30000000-0000-4000-8000-000000000011	nz1NzbIYbRu7Oo/gG3WqW2roiJWeu5KqW7InqXuHXk4=	ktor-client	2026-10-19 19:51:00.61386+01	2026-10-26 19:51:00+01	\N
00f0afb9-e71d-4216-9426-479a6438159b	30000000-0000-4000-8000-000000000011	AJatt9LKSqG4BncafPbZw2mT8KoKDbXl7sOQQFo1d7Y=	ktor-client	2026-10-19 20:26:16.077742+01	2026-10-26 20:26:16+01	\N
8063b3ae-17d3-424a-98f7-3c26a30384ee	30000000-0000-4000-8000-000000000011	xwasKXbEhDc+kLUsp7WzEfpMRqb4MeH1Roj3+2X0qEs=		2026-10-19 21:07:34.157238+01	2026-10-26 21:07:34+01	\N
ab7ab5fb-76e9-41db-bd56-91d7b3ba7757	30000000-0000-4000-8000-000000000011	rvn4NHTWqXD0irJiI1crOwMBB+Vt4wRQKMk8UePwYsQ=	ktor-client	2026-10-19 20:55:46.725571+01	2026-10-26 20:55:46+01	2026-10-19 21:14:51.331856+01
2ebba6a8-0b78-4b2f-af3c-5dfba192f6a2	30000000-0000-4000-8000-000000000011	KeTa+mGLp8ZjuNNJamPB+09jktD5OINEwJMBnRjZnt0=	ktor-client	2026-10-19 21:14:53.864104+01	2026-10-26 21:14:53+01	\N
e6440c58-3289-4ef7-bf2e-93b1362bdf11	30000000-0000-4000-8000-000000000011	mUkH2dzXdc/93m4dVsSeuJEoFopr7EMOadjQbfSqmNw=	ktor-client	2026-10-19 21:59:49.269902+01	2026-10-26 21:59:49+01	\N
cdfb52c3-da27-42e1-8ac8-d31f26ab8391	30000000-0000-4000-8000-000000000011	3y/RNVOb2eoxWahjmeYvbK2219KFWK5fYG/+hHwTYEM=	ktor-client	2026-10-19 22:40:49.549222+01	2026-10-26 22:40:49+01	\N
8832d2e1-f74b-4792-98a4-934507565ba9	30000000-0000-4000-8000-000000000011	XM23O5APn/tz1tYtIewjLrSHKSRiPEH03+KU3KO4ll4=	ktor-client	2026-10-19 23:08:32.848358+01	2026-10-26 23:08:32+01	2026-10-19 23:19:18.095663+01
efd333ed-50b6-48cb-8561-9b6c3430a94f	30000000-0000-4000-8000-000000000011	O6zb8D8c4m7VSN3Hkxlxr/kwqIOHtCTIph+JN+rauGc=	ktor-client	2026-10-19 23:19:20.560622+01	2026-10-26 23:19:20+01	2026-10-19 23:41:39.785248+01
628c5bf3-1c9d-431d-824c-c155f434ba07	30000000-0000-4000-8000-000000000003	lKcbqqyMfOGJZFuNeCFm51ThaZx4wbydTYfirTr5kzE=	ktor-client	2026-10-19 23:41:50.705118+01	2026-10-26 23:41:50+01	2026-10-19 23:45:46.662811+01
cc42397f-d627-42ba-a9ab-f3411b93c993	30000000-0000-4000-8000-000000000011	JBlCchNj7CL/WqadBy4kc16Bf3u3w/fqwWDutXs8RVk=	ktor-client	2026-10-19 23:46:37.734162+01	2026-10-26 23:46:37+01	\N
c92ccfcc-ceff-42aa-926d-e77c6c79bccc	30000000-0000-4000-8000-000000000011	/j7Ug3OmkIMMejDxlswtcF184TVa5rraGs7KBvbD7XA=	ktor-client	2026-10-20 00:19:54.43367+01	2026-10-27 00:19:54+01	\N
891c657d-20b7-4b7a-bc07-a3ea36c9ffe7	30000000-0000-4000-8000-000000000011	GzXX27F6cj//aXFSmW3cNxUff4js8k9uys5kapILwzM=	ktor-client	2026-10-20 01:28:14.187359+01	2026-10-27 01:28:14+01	\N
f51fa34d-edba-4403-b9dc-f0aa66844321	30000000-0000-4000-8000-000000000011	zuk872xLfzkos3zdM71LVgLPF3vIruG5vGuWoUT2Fx8=	ktor-client	2026-10-20 02:19:49.149393+01	2026-10-27 02:19:49+01	\N
ead5c13a-117f-4fdc-a526-6ab1da598a46	30000000-0000-4000-8000-000000000011	HfsJF3/jsahU9PWBtbvYoYWvGhyYbQQF53RLqjOWcvU=	ktor-client	2026-10-20 12:56:28.306297+01	2026-10-27 12:56:28+01	\N
8ab81ea6-5281-4055-9dc1-8ec670ace817	30000000-0000-4000-8000-000000000011	UeG4Z/bhUv4Qlvs526JLmIWrADyYdCQ5gX0+NXqq0rE=	ktor-client	2026-10-20 14:13:24.173194+01	2026-10-27 14:13:24+01	\N
3ff565a9-2a27-4e11-9478-a0d1550344b1	30000000-0000-4000-8000-000000000011	AcMgSV5qAocau5nPGlD5vJ2CpirFfdiDZ4rljkT2yKk=	ktor-client	2026-10-20 14:44:47.660646+01	2026-10-27 14:44:47+01	\N
3b969173-7989-470e-aeba-ba468daa051d	30000000-0000-4000-8000-000000000011	3+WijbJbjSXkKWJsjxCANpmqqm4EvOyM8H3C3ta4kEc=	ktor-client	2026-10-20 16:13:44.044356+01	2026-10-27 16:13:44+01	\N
80ef91a5-3331-462b-a978-60162b4fa156	30000000-0000-4000-8000-000000000008	SEgsic/W/FcubaVYLNTxufD6Pf7xn1TsmIGcw3ZT4Yg=		2026-10-20 16:41:58.336855+01	2026-10-27 16:41:58+01	\N
9f6bf0f0-76d8-4531-bce0-778f0eaef3e4	30000000-0000-4000-8000-000000000008	BXNW1Bohm8V4w1wtstCOUyLxz/d1mSmHVEzI+ucbptc=	ktor-client	2026-10-20 17:07:06.616599+01	2026-10-27 17:07:06+01	2026-10-20 17:09:17.410387+01
ef068b46-0b40-4738-b5b2-427403708835	30000000-0000-4000-8000-000000000011	RP6kN02XNlDYfbPFDeHn4yTmyfq8vj/ek0sXspvkhFg=	ktor-client	2026-10-20 17:09:30.427514+01	2026-10-27 17:09:30+01	2026-10-20 17:35:56.156272+01
c165b6f6-2858-4de5-be0e-d3b36a476c7a	30000000-0000-4000-8000-000000000011	vFAnBz9xlzmTKMlUo7nI3QaUAUA+VvL0KZarAo12FjA=	ktor-client	2026-10-20 17:50:14.424465+01	2026-10-27 17:50:14+01	2026-10-20 18:04:11.218318+01
f31fa4f0-47ad-4ef7-92fa-8fbe091fd2e4	30000000-0000-4000-8000-000000000011	vgzJ+tmkHdS14lf7577DbG/UXljydMl40JHoWgGdPd0=	ktor-client	2026-10-20 18:04:14.616453+01	2026-10-27 18:04:14+01	\N
c4dd5fd5-5083-4c4d-ac4f-ac2a98989046	30000000-0000-4000-8000-000000000011	gqjCFUYp1O6TeZaNiNk7MXdykWmKrmJke4RHN0ffhFU=	ktor-client	2026-10-20 18:40:07.936588+01	2026-10-27 18:40:07+01	\N
c0ac14e3-5e81-4736-af94-e2afa66306f5	30000000-0000-4000-8000-000000000011	BhPIMuD7NgQ38GhStwn1EGzFHb/lqwuBGYcN57tj+78=	ktor-client	2026-10-20 19:15:13.065259+01	2026-10-27 19:15:13+01	\N
7b5bd77a-1788-40f6-bfac-a8465ea3dc65	30000000-0000-4000-8000-000000000011	9HEfPXwy88IAjlaThAkYb8nTUt3NpDIs9VH6Vqv3/24=	ktor-client	2026-10-20 23:16:47.245549+01	2026-10-27 23:16:47+01	\N
ddce204d-0ca9-4aac-b3d6-a76bd147c1a7	30000000-0000-4000-8000-000000000011	om4/VO/tw7UC0h4JccAy3bgHF9ntxtUL42Zciv5bE1s=	ktor-client	2026-10-21 00:00:12.504198+01	2026-10-28 00:00:12+01	\N
91aa3c7e-6b2b-4ee2-b081-d47d88a762e8	30000000-0000-4000-8000-000000000011	GUQXQE4+1J4BZ9hA+l/OrOe2m1a2NhQQbe5fAiMH2UI=	ktor-client	2026-10-21 00:30:55.465259+01	2026-10-28 00:30:55+01	\N
ac859788-dde6-44d1-9f79-3cc1fa22daa8	30000000-0000-4000-8000-000000000011	pYdcP8v8whBG6QAREl5aQQ7xKhCrO2FKgO+q4y7xF6c=	ktor-client	2026-10-21 09:38:18.557963+01	2026-10-28 09:38:18+01	2026-10-21 09:45:38.493435+01
be707194-5fd0-49bb-9a97-f5eb7a24d05b	30000000-0000-4000-8000-000000000011	4YnpnqQ7jPmT1Cx7w3uOjLtGIj/0ZV3sHQnI/yiaSBk=	ktor-client	2026-10-21 09:45:41.401429+01	2026-10-28 09:45:41+01	\N
2cce10c4-06b1-4c91-861d-c2983cc1bf6c	30000000-0000-4000-8000-000000000011	hIptR6q8yGNiF3NYqFpjJodVpOpr4gab9LJjWA93XqE=	ktor-client	2026-10-21 10:23:07.334895+01	2026-10-28 10:23:07+01	\N
bba50c4a-d80f-4bf1-a931-e89b524ab978	30000000-0000-4000-8000-000000000011	xWwUIYFhsqs5XvdMLilD+Gqp0FJf73A0qabdoPuYWHI=	ktor-client	2026-10-21 11:14:08.850042+01	2026-10-28 11:14:08+01	\N
214cf021-2059-418b-8ec6-12e89674af0f	30000000-0000-4000-8000-000000000011	J3RppFvghiINeYDFbc2Z9ThR/5LAlkqrxoOUkAmNEIM=	ktor-client	2026-10-21 16:22:47.075441+01	2026-10-28 16:22:47+01	2026-10-21 16:33:34.348156+01
2a2b881c-22dd-4450-af34-5faf00ea4940	30000000-0000-4000-8000-000000000008	mQsCE8gERIREVSAkTKqJnd+z0VRQp6771lQRBk4BDec=	ktor-client	2026-10-21 16:33:58.067619+01	2026-10-28 16:33:58+01	2026-10-21 16:35:38.118002+01
6907ad0a-5a82-40c8-8548-f2bff143319f	30000000-0000-4000-8000-000000000011	wrLnGrIq8eNawwt3QyNi+AMAYRrR2ZdnlA4UELsUNtE=	ktor-client	2026-10-21 16:35:57.411382+01	2026-10-28 16:35:57+01	\N
fb822aaa-9cc8-474a-b82b-c58393d69c1d	30000000-0000-4000-8000-000000000011	H4PIpg6jvrwXmiEVpDJNXZaoOVcmyB9MBEmcpXZrIB8=	Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Mobile Safari/537.36	2026-10-21 19:22:53.807427+01	2026-10-28 19:22:53+01	\N
caf79855-1c8e-4163-a348-131f198073b7	30000000-0000-4000-8000-000000000011	13UWT93lMEcPhxIKgYcNgfxiOWHSlH3LmO4uvRZHUQc=	Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Mobile Safari/537.36	2026-10-21 19:30:56.345301+01	2026-10-28 19:30:56+01	\N
08358d62-c5f0-4998-adef-4e739dab9ba0	30000000-0000-4000-8000-000000000011	GE3aCPoKb3IIg55dajdRgiBfyzGz7U0NLxOXCNs/f5w=	ktor-client	2026-10-21 19:56:56.227263+01	2026-10-28 19:56:56+01	\N
44ebf81a-912c-4fb1-9f53-fb9d5c6fce55	30000000-0000-4000-8000-000000000011	R/SlMkXCxzXhazrBZfGWoFghfxDKC4QnJT8iJI/diwQ=	ktor-client	2026-10-21 21:58:22.430025+01	2026-10-28 21:58:22+01	\N
a4d2172c-faea-44c9-8625-4e2cc5eb3640	30000000-0000-4000-8000-000000000011	GaaKavXK+ANWb07TAkoS7+P6ZvU5uNMUk0e8z22WIZA=	ktor-client	2026-10-21 23:22:06.299634+01	2026-10-28 23:22:06+01	\N
4456c21c-d1e6-43fc-abb7-f98d803b58a6	30000000-0000-4000-8000-000000000011	Uqxj5KbMznqj2/PMj/4/Xuq9u+i1CK/d4SeM68qGGhU=	ktor-client	2026-10-21 23:56:12.657516+01	2026-10-28 23:56:12+01	\N
9259f751-42b3-4da0-aaf1-3159c5823578	30000000-0000-4000-8000-000000000011	I/LoRdmOH/OS/wKuLA30XmQHKSMcNZWck2hv3ZP9Im0=	ktor-client	2026-10-22 00:32:56.138019+01	2026-10-29 00:32:56+01	\N
400ecd67-a1df-4273-b1f0-2e0ef161acaa	30000000-0000-4000-8000-000000000011	ld3t2VfikiiSk5Lswqqzr8HPOIgQIs5Pt4yqVUJ4KuA=	ktor-client	2026-10-22 16:07:59.145903+01	2026-10-29 16:07:59+01	\N
bf67876c-5b1a-4e10-975f-cbc0d140d105	30000000-0000-4000-8000-000000000011	e6crCZY9edx/3lrjnAVHb1u78+T7TFDF89NEq6yq7t0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36 Edg/155.0.0.0	2026-10-23 20:50:52.953109+01	2026-10-30 20:50:52+01	\N
a9cd5776-93ce-4ac5-8a77-cd706e998d66	30000000-0000-4000-8000-000000000011	aUxBlmFxrIAWZUzMHBWBleWbvj25ElmkWE0Qe33rdO8=	ktor-client	2026-10-23 21:02:54.484205+01	2026-10-30 21:02:54+01	2026-10-23 21:13:54.273427+01
57742ce8-17ac-433b-9b4a-16d42093f0c3	30000000-0000-4000-8000-000000000011	l4rgOmMhhhqSyg3NtKKpRubM9I7jNaaJAq+JR/v7d5M=	ktor-client	2026-10-23 21:14:31.78868+01	2026-10-30 21:14:31+01	\N
9d0626d4-cc12-4043-bdf3-875035fb822c	30000000-0000-4000-8000-000000000011	kpuSC/nzM2AE9w+U5yBbudXsGw1HfnfViI+SpSU1Jq0=	ktor-client	2026-10-25 14:15:00.741275+01	2026-11-01 14:15:00+01	2026-10-25 14:17:44.876571+01
10830f23-2dcb-473e-8636-b55dfebdd7f6	30000000-0000-4000-8000-000000000011	e7vxdwZL94Va7110Be8DpQG+DbzDWWWj6IBFYKxhrAY=	ktor-client	2026-10-25 14:20:00.438357+01	2026-11-01 14:20:00+01	\N
b6f5dd3d-5224-4835-a554-eeafd026267d	30000000-0000-4000-8000-000000000011	HPueWnXFWH/9va1O1t/p3/5PQphWEolmag8mzzINDEA=	ktor-client	2026-10-26 10:17:22.066849+01	2026-11-02 10:17:22+01	2026-10-26 10:38:49.958192+01
27f6e8c9-7724-4eab-b5f4-bb1610e53ad4	30000000-0000-4000-8000-000000000011	7hXcuQTQ0Rrl6WDT6vCk5gNxHlAmJnZ673Geyg8SnHo=	ktor-client	2026-10-26 10:45:23.362257+01	2026-11-02 10:45:23+01	2026-10-26 11:08:02.781106+01
6ce656f3-0cc1-4201-8c83-b3b88c635274	30000000-0000-4000-8000-000000000011	aCFIDUz0wojufz3l8Sjnn6rzMc+Y9z+I6KvBDT1R6Ik=	ktor-client	2026-10-26 11:08:17.214629+01	2026-11-02 11:08:17+01	\N
e81c3a70-4cd5-4ecf-a101-e69eda89455a	30000000-0000-4000-8000-000000000011	qr1FPxJ96YY5ZhEdPOLBxBja2MWYE+hkhzF5xvfwHVs=	ktor-client	2026-10-26 13:18:55.670296+01	2026-11-02 13:18:55+01	\N
c6974ad2-814c-4cc9-821c-a99e0c57c4ab	30000000-0000-4000-8000-000000000011	ZZaq1qHVuTdHjiRvn0O3bWZzOPu/J4XiYiJTuvoagD0=	ktor-client	2026-10-26 14:08:02.753367+01	2026-11-02 14:08:02+01	\N
c2c3b583-f49a-4287-902b-45542fa6a04a	30000000-0000-4000-8000-000000000011	YN5P+p4tn41H9VNvQfHeZ1uDeW91IwMn/vwDUp4KzJM=	ktor-client	2026-10-26 15:45:13.041452+01	2026-11-02 15:45:13+01	\N
2312c7df-3d7d-46ab-9416-a8f6285e430c	30000000-0000-4000-8000-000000000011	WdS08GuadHk9vMG67Y6KmJl/lNs2xH6bW/s1w5hpIcM=	ktor-client	2026-10-26 15:57:37.42208+01	2026-11-02 15:57:37+01	2026-10-26 16:21:08.136827+01
6cd643fb-b0aa-43dd-9018-178de67209fc	30000000-0000-4000-8000-000000000011	CJA4QwZPK0QSRApE1YVdUHa6aAhr5Yu2DqdyB69JJA4=	ktor-client	2026-10-26 16:21:19.531618+01	2026-11-02 16:21:19+01	\N
29ab5800-af02-48c5-80a2-e89433d98d5f	30000000-0000-4000-8000-000000000011	RPjYAk+wJcrIhJiuzRDtshQHAAzbaZQN/E33FIjHTiI=	ktor-client	2026-10-26 17:43:31.529565+01	2026-11-02 17:43:31+01	\N
0d2f04e9-3f76-4b1a-a1dc-20713f0f07d9	30000000-0000-4000-8000-000000000011	dJb2b/4t0gaHJnLRF4ycheUjM78wBX0qhqKq5RVO/g8=	ktor-client	2026-10-27 12:10:13.680742+01	2026-11-03 12:10:13+01	\N
98e7c31c-674d-4e2b-98a1-3d57aea5897e	30000000-0000-4000-8000-000000000011	usNi88AXzOpJFl2tOdz6w5duIBrnPIcMAPNyiSqsdQQ=	ktor-client	2026-10-27 13:48:36.326427+01	2026-11-03 13:48:36+01	\N
757f0ab0-d4d0-4f6b-af8d-92ad2757373b	30000000-0000-4000-8000-000000000011	zam6WNlDYqle7ZC4imQjsoT2OYAMSfMfspHGiu7G0jo=	ktor-client	2026-10-27 15:04:03.738034+01	2026-11-03 15:04:03+01	\N
8effe049-d77f-45fc-a46b-733a5cc0cbfd	30000000-0000-4000-8000-000000000011	UfjcmfYGbUk0sVrG7j1icTTCuoGCUR1HDqtCbmrfrm8=		2026-10-27 18:01:51.835308+01	2026-11-03 18:01:51+01	\N
a207156d-8edd-442e-9cbd-f701f6c4db26	30000000-0000-4000-8000-000000000011	c2SLSi7OEPqWFHdKj9hg7FIbLx5Xh7nzCX6b04zJyBM=		2026-10-27 19:12:08.188324+01	2026-11-03 19:12:08+01	\N
ee4b62df-5dd2-40e6-9429-de38464c9a77	30000000-0000-4000-8000-000000000011	1KfxIF5anA1FO5LuKNxjsZsOKHGwWqw+/Q+bi+rXMB4=	ktor-client	2026-10-27 19:25:24.235377+01	2026-11-03 19:25:24+01	\N
fff43179-0a9d-4d52-9eef-23a26a8ec566	30000000-0000-4000-8000-000000000011	JajpyZ8H83W7BWMBKxaXTNoA/i58F2dxlOiiyqor1Uk=	ktor-client	2026-10-27 20:02:15.555605+01	2026-11-03 20:02:15+01	\N
3c7db946-1aba-4abf-8ad3-a3208030f0d3	30000000-0000-4000-8000-000000000011	L65GX3Nt5YqrwxlQHKjNFGV+y+RutjfrOojGoCnUd3g=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36 Edg/156.0.0.0	2026-10-28 07:03:12.772324+01	2026-11-04 07:03:12+01	\N
1edd2121-f60d-47a6-a3b8-1f169db4153c	30000000-0000-4000-8000-000000000011	dcyhf9N+ncwFty4JBNzGIpvDg3ag+cwfYMTkeiGfA5k=	ktor-client	2026-10-28 07:37:36.930772+01	2026-11-04 07:37:36+01	\N
10946c7a-519f-439f-bc93-0edeba106bc9	30000000-0000-4000-8000-000000000011	Db18tRFdKyjJQdGf0JUPk3FQIaYgJmlrFdN9i9HtvjE=	ktor-client	2026-10-28 23:29:33.857503+01	2026-11-04 23:29:33+01	\N
ab14489a-7f2c-4e6c-b3fc-c279f0b69fad	30000000-0000-4000-8000-000000000011	SmJYCh/oTmUyTJPCk3pYvKald47ewy+yiM70fDph0Pk=	ktor-client	2026-10-29 00:08:37.543799+01	2026-11-05 00:08:37+01	\N
860bf038-9202-4cfd-a2a7-d83fedfb1cd0	30000000-0000-4000-8000-000000000011	XlXMzsHxRHAKynUiSesCXGGGXV4SGKqveqF0ZKh2JpQ=	ktor-client	2026-10-29 20:33:16.634252+01	2026-11-05 20:33:16+01	\N
6d68f2df-9674-452d-aa51-4ecc3e11e900	30000000-0000-4000-8000-000000000011	gohmFpmCDcUylZoyaUGulzrYZz+J5HGLWaxm8P/dJSE=	ktor-client	2026-10-30 09:26:59.131256+01	2026-11-06 09:26:59+01	\N
257c45b2-3aac-4343-8b04-a977f1d11af2	30000000-0000-4000-8000-000000000011	uwZiW6c0mRao7jYoB/SNDz9sRQP1q65sBoHLhfUG34g=		2026-10-30 09:38:35.531041+01	2026-11-06 09:38:35+01	\N
5f467daa-19a4-4952-84df-613c953bddd3	30000000-0000-4000-8000-000000000011	bsBxftM439vhmKGJ88/zUFy8k/uNaNSL8I+G/wOGBwU=		2026-10-30 09:43:06.986529+01	2026-11-06 09:43:06+01	\N
5f6ba2bc-6356-4bc2-8387-a3346643374c	30000000-0000-4000-8000-000000000011	TqJyy4AtiBlnGZFAK3fSlLGcgKAnDMj/nzai0uXvkqc=	ktor-client	2026-10-30 10:13:41.352645+01	2026-11-06 10:13:41+01	2026-10-30 10:17:02.160685+01
3c39fe07-1a4a-45fe-bf13-1c312958c040	30000000-0000-4000-8000-000000000011	jv2SljFGFQ79lXwd9i3Czehks3AJiXhfBQp8M1AEYuo=		2026-10-30 11:21:38.23865+01	2026-11-06 11:21:38+01	\N
f2fd62df-ea12-4a51-8747-9868425674b5	30000000-0000-4000-8000-000000000011	KQiUG7McMrDSWvE49TqyU9FtXqyQiqa1wZptRg3bC5w=	ktor-client	2026-10-30 11:27:14.973835+01	2026-11-06 11:27:14+01	\N
5dbc756a-c940-403f-84c2-5c2b6a810e73	30000000-0000-4000-8000-000000000011	XWI9NHTw2zV6H3mkJ71Vbfa09d2IIB6x1/8mCXk6R4w=		2026-10-30 11:46:44.336768+01	2026-11-06 11:46:44+01	\N
3c197afb-b00a-4c8c-a1c3-c49d45f29a60	30000000-0000-4000-8000-000000000011	hgeuQYJ7P9GnQXUR/Z9S4v4MKTtWxlzBnCbY/K9FwBQ=		2026-10-30 11:56:37.814843+01	2026-11-06 11:56:37+01	\N
f2d3ac07-6cf4-4133-8dff-b8b98364ba21	30000000-0000-4000-8000-000000000011	gaVXV8/jzEVIkoGuPv647WGKJyycwVwycDS669nyePM=	ktor-client	2026-10-30 11:59:09.934088+01	2026-11-06 11:59:09+01	\N
2e1c9691-53c3-4d3e-88d0-bca5dc97e5c6	30000000-0000-4000-8000-000000000011	s//92TkNFEQDm9kocxDLpgUOwZoG/qjlTwDz/Q3kCYc=	ktor-client	2026-10-31 09:40:41.362924+01	2026-11-07 09:40:41+01	\N
e9345fe2-372b-4a3a-85fe-4dad2f09e02e	30000000-0000-4000-8000-000000000011	vxdwX3tgcE/TXlSczZexu9+oF89sO4TC/BEUWQMIxto=	ktor-client	2026-11-02 13:50:33.810655+01	2026-11-09 13:50:33+01	\N
8a8b9b99-c4a1-448b-a010-5610e4c146b3	30000000-0000-4000-8000-000000000011	SB8cJovllhW1fBR2c5xG4DWQ1lXsxVRI1/FupCr0bV8=	ktor-client	2026-11-02 14:52:13.605003+01	2026-11-09 14:52:13+01	\N
ef88848a-0adb-4ffa-bb8f-300a37fefbaa	30000000-0000-4000-8000-000000000011	BY4OeP1KwNwpCrKrGk0mdJW9Ye/wIX1cm5XQmXOvy8Q=	ktor-client	2026-11-03 14:04:38.206115+01	2026-11-10 14:04:38+01	\N
3dba015c-3dc7-49ad-90ed-e23bdc5cb3ab	30000000-0000-4000-8000-000000000011	NsvMbNAWZ6X0ieg+U1d0g6NLmJRCxhTRimTbIl8f/dI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36 Edg/156.0.0.0	2026-11-03 14:38:35.996259+01	2026-11-10 14:38:35+01	2026-11-03 15:19:34.566348+01
d3cc2e2e-9ba6-4616-9f7f-5e82b8a96523	30000000-0000-4000-8000-000000000011	K1LJEhFfnoWyPX5ykxRj1XtG9z2n+726P7R+IJReMkE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36 Edg/156.0.0.0	2026-11-03 15:19:37.000014+01	2026-11-10 15:19:36+01	\N
6071803e-37f1-49b5-9b43-f3924f7d3dd9	30000000-0000-4000-8000-000000000011	onKvwe6JX7No+AQ6yKXIjTqrdsEM/4CcGTl/0oACeR4=	ktor-client	2026-11-04 23:24:21.25525+01	2026-11-11 23:24:21+01	\N
e7b68fb8-ce88-49b5-bb46-4a62ef2ae2b5	30000000-0000-4000-8000-000000000011	nQq6zM2v2nquck0WfWnQlCYZvkuy867vdS95Ltdz+TA=	ktor-client	2026-11-05 13:48:14.245595+01	2026-11-12 13:48:14+01	\N
875c7570-a499-49a9-9036-a1b45c836027	30000000-0000-4000-8000-000000000011	+p8bFHH09oeuW562XXUziwLuCL6xXpyFdO1UhNPq4l0=	ktor-client	2026-11-06 11:47:22.884715+01	2026-11-13 11:47:22+01	\N
4bb351ff-dfdc-4b40-9923-373076d1c954	30000000-0000-4000-8000-000000000011	Zv8zNhsBELk743JbrT12hyCTWA+Vq6izfbwEdZIYNsU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-07 18:55:32.773868+01	2026-11-14 18:55:32+01	\N
32b53daa-3d3f-4409-8661-0d9b0c5bee96	30000000-0000-4000-8000-000000000011	Vwph+k/8KmXFlWeQ3T/aSBSgd5u5x412OJk/S13y1Fg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-07 21:08:51.037397+01	2026-11-14 21:08:51+01	\N
cb45d1e7-b6f2-490d-88ef-53de9465da2a	30000000-0000-4000-8000-000000000011	Djdr4Cak6Fb6KwaVkRx0suYmF2FQwpDu9q2opUf40hY=		2026-11-10 13:45:20.604352+01	2026-11-17 13:45:20+01	\N
a698a163-9486-4e97-b64d-3e44ef08235f	30000000-0000-4000-8000-000000000011	7vua+tgMJXVtdf9wrrlEWxbEfYmor0AlrvtlgLZNlrs=		2026-11-10 13:59:11.581688+01	2026-11-17 13:59:11+01	\N
9ed0e567-1c83-43ce-81cb-c7f1fd633cde	30000000-0000-4000-8000-000000000011	7J9tDvrUjKzt9Ab32gI99fAeRB9F9Jg7bFUfyVKlYow=		2026-11-10 19:05:28.507356+01	2026-11-17 19:05:28+01	\N
92506fec-5bb9-44c9-a012-b9468318c1b2	87bbdc70-c54d-49b8-87f6-6b073ba5489d	JQUABA9BTgimKjyF2qkje7OvTawIDARVzoMhDSXlBNI=	"John Doe"	2026-11-11 17:16:23.230453+01	2026-11-18 17:16:23+01	\N
229382c0-e21d-4196-80c3-98c0e6acb2a7	30000000-0000-4000-8000-000000000011	yKlfQWYQV6uOhnoOk5MPqwpGH4gtrVxaP8onfUMFmaM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-11 17:18:54.059902+01	2026-11-18 17:18:54+01	2026-11-11 17:19:34.341542+01
9a6b0edb-282c-444f-bcaf-5a8578f0c4d2	30000000-0000-4000-8000-000000000011	DONb/2lmaQ9RWxBPSm8+WPDVutJVtAGxQsRwzfwQNQc=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-11 21:28:46.223376+01	2026-11-18 21:28:46+01	\N
da85e295-ea5c-4266-928f-c3d401bccc7d	30000000-0000-4000-8000-000000000011	s1e1om8TIl7S/AhbGc4iCiCPxTMYzj0NTOc2fG77HVA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-12 10:53:10.034109+01	2026-11-19 10:53:10+01	2026-11-12 11:03:26.290453+01
a420b5ba-89e9-4c11-93cf-8d3a02c55b61	30000000-0000-4000-8000-000000000101	p5R+tIS5+ZeJXzBO6FG/qEq3csyFVUd4nUq0W0Y8JP8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-12 11:12:50.977052+01	2026-11-19 11:12:50+01	2026-11-12 11:13:56.041103+01
ceeb5885-39e9-46c1-8fba-e32fc532589e	30000000-0000-4000-8000-000000000011	pLXM5xygRnOW47TNLtvhaG5NJVGWI1fcWchryIN47vU=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 11:18:26.75783+01	2026-11-19 11:18:26+01	\N
7973ec62-2050-47c4-bef0-fb53ec7ce13a	30000000-0000-4000-8000-000000000003	z4kuFVjW4CPX1ZXUkRuqqsjE+Z8buaO0msaXQUJcdI0=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 11:37:50.779849+01	2026-11-19 11:37:50+01	\N
123970ee-78f7-45cc-8fe6-e42d6238ae75	30000000-0000-4000-8000-000000000009	a5ph/A3XOgNfiJmNv4pIGs5in/44WcP+V8waw1/74uk=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 11:48:26.342416+01	2026-11-19 11:48:26+01	\N
dc6c17f7-f36f-46aa-b452-f26db3bda807	30000000-0000-4000-8000-000000000009	qiV8y5cKmyltIg8Fr0nXvKSCsgwGEn+YmvqqDSeQugs=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 11:50:22.002063+01	2026-11-19 11:50:22+01	\N
959a5a19-e6b0-4c55-83f7-2c1513359b76	30000000-0000-4000-8000-000000000011	VMLEw+APnPsEy5dXAWllFgUDe1/LwlTxsBxuEeb5gjQ=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 15:52:27.770277+01	2026-11-19 15:52:27+01	\N
c81e0640-8583-4bca-859e-7c46c54f1bfd	30000000-0000-4000-8000-000000000011	zh9MNUhrxPv+tGxlifRVyLSPyHhbbpvdznJZob8unq8=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-12 16:18:51.963316+01	2026-11-19 16:18:51+01	\N
6732c80b-f6de-45ca-bc39-6ede8f154ecf	30000000-0000-4000-8000-000000000011	K4hfJCj0T7ssrWKN6/j3XFYcmOXu4B3k+vBfH5woRL0=	ktor-client	2026-11-13 19:36:48.64428+01	2026-11-20 19:36:48+01	2026-11-13 19:37:36.104787+01
92121000-f09e-4bd2-b425-4ce5170e9cc9	30000000-0000-4000-8000-000000000011	Q6T6+h2jXd954XjKTmC1G01OUB/TNlui6LqJFrKZkIE=	school-mgt-zap-scan/1.0	2026-11-14 14:07:50.760358+01	2026-11-21 14:07:50+01	\N
5d7dc216-18d3-4c28-a8ed-d5203bc94166	30000000-0000-4000-8000-000000000011	arN+7B8JtGhj57Sfa2/gG2Ip6bCHGiTcnX5p4nhBtjY=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-14 14:44:34.378247+01	2026-11-21 14:44:34+01	\N
38e9c4b8-6d6b-4d84-9f7f-ad394815d21e	30000000-0000-4000-8000-000000000011	4c8hw0EfxfUpBwN7/j646E2i3EIwkWIjCiIoOj1qlQE=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.9	2026-11-14 14:48:39.819354+01	2026-11-21 14:48:39+01	\N
b0f05171-d742-4cf3-a7ef-80bcc7a3b032	30000000-0000-4000-8000-000000000011	ZCk+h8c9qtNmEC0SQXmUDK1VuB3ZQe9NgQk1R540vNI=	school-mgt-zap-scan/1.0	2026-11-14 15:02:25.904447+01	2026-11-21 15:02:25+01	\N
63e8b72f-aa22-4dd9-ab15-4a7840194a9a	30000000-0000-4000-8000-000000000011	sY73JN8ASPhNC2HiFcoM3f4sLKseQhjTI9vNDl0r80g=	school-mgt-zap-scan/1.0	2026-11-14 15:49:13.25441+01	2026-11-21 15:49:13+01	\N
538b5f15-f8b0-4880-b510-32e2b36f4f84	30000000-0000-4000-8000-000000000102	ZkUZnvdkWzQvt8sI+jppgcohu8MDsG0fjfGvqVXw4FE=	school-mgt-zap-scan/1.0	2026-11-14 15:49:14.016242+01	2026-11-21 15:49:14+01	\N
245ad554-4360-49a0-ac86-4e3d827e5435	30000000-0000-4000-8000-000000000011	ls1t20wJXSob9wmVNXpRsvZEklO91n02pHWcIuleCbQ=	school-mgt-zap-scan/1.0	2026-11-14 16:12:42.952845+01	2026-11-21 16:12:42+01	\N
ce75d34d-a522-4f22-a7d5-92f0d1ffc50e	30000000-0000-4000-8000-000000000102	uO2owMvgyzCUoD5Uz7RFyhG7G2UMOq+i2wNv6Nf02EE=	school-mgt-zap-scan/1.0	2026-11-14 16:12:43.601281+01	2026-11-21 16:12:43+01	\N
6282a3ec-4aab-40b6-ace8-eb8f710bdf0c	30000000-0000-4000-8000-000000000011	82ia1YXOd2sM4wdW55+VNAuvHG02e/VT5IwwDJb/TTs=	school-mgt-zap-scan/1.0	2026-11-14 16:44:24.376967+01	2026-11-21 16:44:24+01	\N
082b5517-963c-4f3b-a5b0-fb0902cb102b	30000000-0000-4000-8000-000000000102	mL1U8rPea6kAMiz7IZVjiPOJt9ttqozbjF9SrYC7BLc=	school-mgt-zap-scan/1.0	2026-11-14 16:44:25.159188+01	2026-11-21 16:44:25+01	\N
fe671ca7-b309-47d7-9d73-95897bbc239f	30000000-0000-4000-8000-000000000011	ncRsB0514nlCWRRB+PL8KR29Z0JzwiawGN0bmISWdgs=	school-mgt-zap-scan/1.0	2026-11-14 18:43:54.670867+01	2026-11-21 18:43:54+01	\N
43a2eb18-0371-41b6-8577-ca174d03b170	30000000-0000-4000-8000-000000000102	AuYLWCVOwMmvRnMRBzVwNTZLLHM1hg0qRED4ptU7RI8=	school-mgt-zap-scan/1.0	2026-11-14 18:43:55.299402+01	2026-11-21 18:43:55+01	\N
39893463-1989-4aa4-a07e-6568442e7e01	30000000-0000-4000-8000-000000000011	olHj8qYU8sJY4v4v/IqTLQ/eaYDai/UnzIM7MLZ7NhM=	school-mgt-zap-scan/1.0	2026-11-14 19:16:22.133904+01	2026-11-21 19:16:22+01	\N
fd276270-5e98-4533-9525-3104a25d89fd	30000000-0000-4000-8000-000000000102	gSCIhkZjJUZAy0iVA+iuWxHCzu85WmthG02W1or7Jk8=	school-mgt-zap-scan/1.0	2026-11-14 19:16:24.52189+01	2026-11-21 19:16:24+01	\N
c26c83dc-4de3-458d-a9d1-b2ae4a3b3b6d	30000000-0000-4000-8000-000000000011	vfN/kit3S4RC4FGvXyZ08KCfRxOy35Iw5qz35m99E3c=	school-mgt-zap-scan/1.0	2026-11-14 20:19:41.254383+01	2026-11-21 20:19:41+01	\N
fac5979d-9600-4655-b6b2-0b9c8a37e3f7	30000000-0000-4000-8000-000000000102	+mP7r7CG7vWHdLc6r3kFVJiufMmXK6XrmNA5TiNxTKI=	school-mgt-zap-scan/1.0	2026-11-14 20:19:41.897948+01	2026-11-21 20:19:41+01	\N
20332ab9-2a0e-43d9-b9d6-ad56b0f85fb9	30000000-0000-4000-8000-000000000011	7IzfTBNh3QqGuB5dfe0Gr1JJiHkmkm6Zj3RY1zZavfo=	school-mgt-zap-scan/1.0	2026-11-15 12:25:32.134786+01	2026-11-22 12:25:32+01	\N
36830200-aeec-4cb1-9dca-e9518c23a5c7	30000000-0000-4000-8000-000000000102	0iXD74kwWY7AaB8lP+RkR/R0GRfJBXw/E4S2quHay9M=	school-mgt-zap-scan/1.0	2026-11-15 12:25:32.760106+01	2026-11-22 12:25:32+01	\N
82e66c8b-677d-442b-99a7-9bba73f7f772	30000000-0000-4000-8000-000000000002	qX4FgCm35CFoHS5buaBTC0X4xzpvI/bS571GXm4GE0k=	school-mgt-zap-scan/1.0	2026-11-15 12:25:32.929009+01	2026-11-22 12:25:32+01	\N
dc4fede7-16d4-490f-b22a-444d841afb14	30000000-0000-4000-8000-000000000011	YYHYF6cFlAmGcDi9ugAuNWbuZpUkem80X+Q/uUijlsE=	school-mgt-zap-scan/1.0	2026-11-15 14:09:17.764345+01	2026-11-22 14:09:17+01	\N
ae42220b-f4bb-4834-ab1f-da3bbdbc3711	30000000-0000-4000-8000-000000000102	wP3GMdCY+zBvw+QaUnE0eo6PTA6ci8CJrJhs28orvuo=	school-mgt-zap-scan/1.0	2026-11-15 14:09:18.494153+01	2026-11-22 14:09:18+01	\N
0f3c4de5-4281-4210-8587-208300ccc228	30000000-0000-4000-8000-000000000002	8sjsBToRzJI+awDCDAarY9rjaWgF4reowPt1GWEjob0=	school-mgt-zap-scan/1.0	2026-11-15 14:09:18.667727+01	2026-11-22 14:09:18+01	\N
795efff3-ab66-4958-88a2-d3b46a09933e	30000000-0000-4000-8000-000000000011	oS1TRt6g/aUjNg92/xhOFLq9RXmcDxyCBFsvCsumbVQ=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:10:24.730181+01	2026-11-23 09:10:24+01	\N
88549a66-9d85-454d-9a0e-eba13dbe33bf	30000000-0000-4000-8000-000000000011	J0CS63O1E2kR6JpNlcLW0r0jb/xRDEaRCQWKteysqN0=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:13:27.1561+01	2026-11-23 09:13:27+01	\N
47a07d5f-2d88-4510-a92f-ec5b4a021726	30000000-0000-4000-8000-000000000011	EXHeQ8w3FgD2XhkxYCblbOiD40p/74CiU0CDrwm4HI4=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:17:34.687028+01	2026-11-23 09:17:34+01	\N
e1b1a5a9-e9ec-4e0c-8ae1-da22d98651f9	30000000-0000-4000-8000-000000000011	xi7kFn73yQVChxkR4jqtkat4Pj4ZYP5sCf8crM3I8bs=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:19:11.087777+01	2026-11-23 09:19:11+01	\N
ffba37b4-4ab2-4d21-90b3-a0b7511ab16f	30000000-0000-4000-8000-000000000011	9k7eV2lvQY/43alWKVsJ7PVmh4DzWzwyh892r9VYjHo=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:29:01.011841+01	2026-11-23 09:29:01+01	\N
3b488e16-7fc7-41c3-a526-a5f2bdf368b2	30000000-0000-4000-8000-000000000011	I8oV3MCODDLZ6is5ORXCKXBJAmv9pGnMtNvT4rGysbs=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:42:13.169107+01	2026-11-23 09:42:13+01	\N
1e01186b-dcd7-429b-84d7-bea664460d3b	30000000-0000-4000-8000-000000000011	F2uetEJKk9Vfo+6Edz/Pi7gExR3xeQwWdcHR6Gk7d8Y=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:48:59.336626+01	2026-11-23 09:48:59+01	\N
3ce2bc4f-9d73-4914-b6f7-d068ea1a9968	30000000-0000-4000-8000-000000000011	2K/3rsKaVI1p3bJlqv3zssEysUU/1TeN1+ahf3Mo+gM=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:51:51.290547+01	2026-11-23 09:51:51+01	\N
8413061f-3ccf-4939-a3f9-8a191c7b5509	30000000-0000-4000-8000-000000000011	Ng6b2UBV9nwQI/V46H0Io+Q65x2AFVdNG3Pez+eJ0gI=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 09:59:54.984255+01	2026-11-23 09:59:54+01	\N
906cc833-e941-4893-a493-e9953dd2fccd	30000000-0000-4000-8000-000000000011	afB4T7iNuD8kweXCzIeQzPFfUBq+xEF14QPTjUBlQUY=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:01:09.152115+01	2026-11-23 10:01:09+01	\N
fec7c21e-4471-4572-b541-9d4c93d513fc	30000000-0000-4000-8000-000000000011	P+8KJNCjGMbYZCR1QqxgisSnPDk2X5/SUfmeHGXtjW4=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:05:43.532099+01	2026-11-23 10:05:43+01	\N
68b45c8b-0afe-4f9c-a83a-8d2be3ecebac	30000000-0000-4000-8000-000000000011	ZQt1EuZzRcD+nCcNhkquVP7ezwJv6p8XWkJcdDR+wO0=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:08:59.763737+01	2026-11-23 10:08:59+01	\N
53d011d4-537f-4c30-87ce-ba1aa34f9f20	30000000-0000-4000-8000-000000000011	YI3xGnmJyhs2QxCoZlvHKQAwmCn0gs8mq5bIwMbwXis=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:13:54.012297+01	2026-11-23 10:13:54+01	\N
cf0c1eb8-b3c0-4213-b4db-727a73658e9e	30000000-0000-4000-8000-000000000011	TUx5b3PJCNuTtm2xtB/hJ+W94U2Lz2nX7YRwFdlfMq8=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:16:56.116558+01	2026-11-23 10:16:56+01	\N
380155ce-1c88-4a60-8031-d53a75e26020	30000000-0000-4000-8000-000000000011	6XZzDEZQDq6LvWF8vXwEMtd4lnDIcGCxtPd76r2GYaA=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:20:49.769987+01	2026-11-23 10:20:49+01	\N
4aa09941-7e7e-4c6e-811e-e5eafa42b827	30000000-0000-4000-8000-000000000011	uA3n5JPu8Mk8Ywp4W0e0rYzzNIzaC6VtcYw5LK8zthk=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:24:18.372605+01	2026-11-23 10:24:18+01	\N
b3a1b107-de4f-4e17-918a-0db6d61a7180	30000000-0000-4000-8000-000000000011	8o/MD/LMNJgT2mPXBIiBWulUeXbqEsC2cklNmLSVG7g=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:26:59.958662+01	2026-11-23 10:26:59+01	\N
d19e6371-a859-44af-9fc6-372c43687e3b	30000000-0000-4000-8000-000000000011	hBE5Nt7hGLHoCN/sCeKTEiAVS2oojfpuIwI9iI+Lonc=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:31:52.79883+01	2026-11-23 10:31:52+01	\N
2715c3a7-acce-4c80-8c0a-740ff0cd4594	30000000-0000-4000-8000-000000000011	O0sWXkmOV2QpAelBecnX2mJCv4fmhH8g6RlWdSjXefE=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.7.0	2026-11-16 10:37:49.186038+01	2026-11-23 10:37:49+01	\N
29a81d6e-da39-4eb8-b1a6-6da97eff984e	30000000-0000-4000-8000-000000000011	DlIpW/5mDeKl7uF5gyEbC+8fv07H6JkCTsAoHujIuxE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 12:54:33.907727+01	2026-11-24 12:54:33+01	\N
b979fb55-bcd3-482c-874f-b31d75fb4af6	30000000-0000-4000-8000-000000000011	3Zjr3KvCV/pX+2D3Fl8ji1KB4qtLv5pQtC6n8qO32Mo=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 15:39:38.917554+01	2026-11-24 15:39:38+01	2026-11-17 16:44:49.762749+01
aa0ad925-145f-4adc-8cbc-e35755c71673	30000000-0000-4000-8000-000000000011	eXOSOiSzob06oKFp2KlpDXiDd0b78h843rKZuwkO6OY=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-17 17:33:56.382172+01	2026-11-24 17:33:56+01	\N
bfead450-07de-4054-9a45-054aecf595e3	30000000-0000-4000-8000-000000000011	alz7AVFX4fuf0kE4H35hPua3P7k2jXx7rmfD4xgl6+U=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-18 10:44:31.591244+01	2026-11-25 10:44:31+01	2026-11-18 11:11:23.695296+01
71fd0944-2082-4733-b928-e5e816fa045b	30000000-0000-4000-8000-000000000011	1anDsea2qf8Nc6rIGZputKdJw2FcnqNWrnb23isYDE8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-18 11:11:37.331467+01	2026-11-25 11:11:37+01	2026-11-18 12:31:05.665345+01
c19e297b-66b7-4ac8-8c21-a5b39b1b53df	30000000-0000-4000-8000-000000000011	Qjyq1tiuvTs6Dr0GAD0wFjKYNcc2y71GP4N6ybgJAdU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-18 12:31:09.379425+01	2026-11-25 12:31:09+01	2026-11-18 14:06:54.483716+01
b55475b3-ae65-4769-9f12-6b862f524a28	30000000-0000-4000-8000-000000000011	xvfhi0xVcB0bCqR43cs5mVB0IVmE+blse5gUVhrZuYg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-18 14:06:56.613702+01	2026-11-25 14:06:56+01	\N
e31a01c9-5303-4514-93f7-c4ec0972a7ec	30000000-0000-4000-8000-000000000011	jn1O0Iu6SLW1PvYrPMY27FSee0wXKKh7NEug+aTjT/g=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 15:51:31.727248+01	2026-11-26 15:51:31+01	2026-11-19 15:51:40.246822+01
d2b44b21-9fe1-4f46-938f-be91fcf2620d	30000000-0000-4000-8000-000000000011	/2yAsEgcAQjZQQXsN0+ZeozEC3sa9iebkszGlW6Iz9I=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 15:54:42.007044+01	2026-11-26 15:54:42+01	2026-11-19 16:33:36.655016+01
31842732-5213-4075-81b0-e40f1e430f38	30000000-0000-4000-8000-000000000011	xUOm3cf99dZign/wb/ozkRyGvxljOG1WL4D9jvDSg1I=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 16:33:38.885402+01	2026-11-26 16:33:38+01	2026-11-19 16:34:43.28253+01
040d4ad5-9486-4429-ac5f-a6da5347c704	30000000-0000-4000-8000-000000000011	Ku1SOZAUs6bkW5o5sudppO7+whmpPH1cgcAM5WHvfec=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 17:51:40.410479+01	2026-11-26 17:51:40+01	\N
d6326cfd-57ef-4687-8b6c-436caf13ac47	30000000-0000-4000-8000-000000000011	jUrvcAZ9eCb1JDB9hpjrknqifSCVIuOPdXEJW08gNNo=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-19 21:40:17.424477+01	2026-11-26 21:40:17+01	2026-11-19 21:44:14.864986+01
22865391-243b-40d7-a831-341f7fb97d19	30000000-0000-4000-8000-000000000011	82tK36W7Tlb7SeZZ7w4SDCUNC0QM589/uupCcNLAKCc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-20 17:16:47.354591+01	2026-11-27 17:16:47+01	2026-11-20 18:06:01.44735+01
f6ae5049-91c8-432b-834f-75d88d91d0f0	30000000-0000-4000-8000-000000000011	z3Rw82VotUKdsZR8+03Sr+qSWe9+Yb8P7GqFpnx2DEA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36 Edg/157.0.0.0	2026-11-20 18:11:24.175871+01	2026-11-27 18:11:24+01	\N
0fc931ed-dc5a-4d52-893a-90fdea06342a	30000000-0000-4000-8000-000000000011	cNPPcMfIDOFeyC7biXTzfUVOebAnx7W+1XQbBGh4eoM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 10:53:28.533514+01	2026-11-28 10:53:28+01	2026-11-21 11:22:55.601832+01
269b7fe6-8591-4031-a9dd-73d54db008c1	30000000-0000-4000-8000-000000000101	Xo3oKVJyzZySkqguN8bfcjv864TSPuL+guvO2WFG4Dc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 11:23:21.383406+01	2026-11-28 11:23:21+01	2026-11-21 11:24:48.926676+01
77644005-5d51-4db7-98ab-877fd0a81806	868be16a-b44a-43a0-b4ee-f743942b1637	XXVdgMFnus2ZFzhwpY6cJav5n9xxfY6U+rOdlNDWMys=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 11:30:08.171414+01	2026-11-28 11:30:08+01	2026-11-21 11:53:03.503146+01
67762338-eff3-472d-90b2-131599082b3e	30000000-0000-4000-8000-000000000011	NhTnVhrIFPTTiTKUYR9rstNs9WmvzQ2xcql3PcNw9Xk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 11:53:23.074194+01	2026-11-28 11:53:23+01	2026-11-21 12:03:15.841821+01
03cf1f89-1735-40f9-b6e6-2f6a49daadfc	30000000-0000-4000-8000-000000000011	Bvk4EubXM5tvHeZ4kUrK8Xk45gZhOkjV+0f+uXb3Jn4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 12:04:04.72705+01	2026-11-28 12:04:04+01	2026-11-21 12:04:21.969875+01
e9303cbe-07e7-4370-9995-b061fde3dc58	30000000-0000-4000-8000-000000000011	DIF68e8dThiqFskWBAQvKl6H0qOjPOPO1Gd0kAWrmvo=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 13:28:58.258535+01	2026-11-28 13:28:58+01	2026-11-21 13:29:09.752485+01
59369358-9f4b-48c8-aa7d-3857f5088922	30000000-0000-4000-8000-000000000011	iqPHrO4vwu+D2smuxKLtIu8ykUhT69TNDCyGN/pObMU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 13:29:12.584453+01	2026-11-28 13:29:12+01	2026-11-21 13:29:20.893356+01
1fcc35ae-0d3a-4e2e-b42b-d3d5c9b706fd	868be16a-b44a-43a0-b4ee-f743942b1637	zSRhpLjDNz3DRD1sCfJUehV5uHjpDZ3M+pKsQxIeasA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 13:29:48.770127+01	2026-11-28 13:29:48+01	2026-11-21 13:40:01.098668+01
bbb03e2c-dd91-4379-84b6-b1a2d9b27d6f	30000000-0000-4000-8000-000000000011	F1fzlJUUMa7SSQYpqAmoeOQpyi9gL0xXD31P6UW/BQ8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 13:40:46.24221+01	2026-11-28 13:40:46+01	2026-11-21 13:41:26.684036+01
e12f5a44-4402-498c-9310-8fb5a0ba4836	30000000-0000-4000-8000-000000000101	yM+6JgssYtJJVYQgAoULYJGjMbG0o38rPJwoy3eCVuE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 13:41:46.784457+01	2026-11-28 13:41:46+01	2026-11-21 14:12:01.558766+01
7a292778-65f1-48c4-aa8a-4afc81342325	30000000-0000-4000-8000-000000000102	KnLiaBWPr1KOkrnx3qGElJHEbOBw+CEtAfpCHxg3aHE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 14:12:14.858002+01	2026-11-28 14:12:14+01	2026-11-21 14:13:10.868624+01
50c9998c-ba27-4790-b934-740eba80d6ad	30000000-0000-4000-8000-000000000011	tlVrurAnh7tXyaiU47mb01n5gD2TvF/i/9vVrPOYnho=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 14:13:22.926547+01	2026-11-28 14:13:22+01	2026-11-21 14:20:22.504947+01
6c21d774-5cc5-4655-9fe1-b83aa93c7f88	30000000-0000-4000-8000-000000000004	rND0nlfClln/FfEPUCBOYtP/PjiNE0sJaEJzLTVdbbk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 14:21:10.240119+01	2026-11-28 14:21:10+01	2026-11-21 14:22:47.750507+01
a16bc12b-9cfb-4204-a0f6-f400bf9228b2	30000000-0000-4000-8000-000000000008	t/WxAtyv2fzLOIj2PsSrlWMMjdrd3SoTeezbHu0cwi0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 14:22:56.9595+01	2026-11-28 14:22:56+01	2026-11-21 14:26:20.476383+01
3506509b-4911-424c-8da0-d88e19f8ec15	30000000-0000-4000-8000-000000000011	sLHjxerorFYI6eSykD90Tu6mBUyMln9VV1GrXEIoVSA=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0	2026-11-21 16:23:20.368795+01	2026-11-28 16:23:20+01	\N
85257a5c-8b12-4fc9-aa8d-eeff0bc6661e	30000000-0000-4000-8000-000000000011	S734TheBtyPhVspHmnm03yLV/NT52TbPVFgYV7xypC0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-21 14:27:19.369141+01	2026-11-28 14:27:19+01	2026-11-21 16:24:00.963516+01
aa4cd5a1-bb6e-4300-89da-db58e0a63750	30000000-0000-4000-8000-000000000008	o9Rq279a85ggo4PJ4BqU2LNMcDPuOkldqMePBT1JThY=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-21 16:24:13.667174+01	2026-11-28 16:24:13+01	2026-11-21 16:32:26.665514+01
cb2f97dc-2fbf-431a-9f65-e3e4c153886d	30000000-0000-4000-8000-000000000009	PFgb1bvvC8U9UYx87Xg1h1lmu8cLJ5AufD5apZJGmG0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-21 16:32:48.76507+01	2026-11-28 16:32:48+01	2026-11-21 17:50:04.563728+01
18bea43e-5972-4689-8ba1-c3b6b7d93ad9	30000000-0000-4000-8000-000000000008	Eh9qjiuG2blIdgyeTLSlDGIc1UVWfhTQRIQZnU5SsHc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36	2026-11-21 17:50:11.859159+01	2026-11-28 17:50:11+01	\N
54c1e8ee-1ea3-4d15-8d54-6ce0555c2e76	30000000-0000-4000-8000-000000000009	vZDpxFcpFfGaVPxB6+SN78fVHjiL7TJ8bvnhx/3jAWM=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-21 19:13:49.623619+01	2026-11-28 19:13:49+01	\N
1112ee56-f002-487a-846b-45d3a3b6696e	30000000-0000-4000-8000-000000000009	VsQ72BvsBKt5FGeplOn0b7j9BsSxBRf8rjzSm4YvJjM=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:18:34.326237+01	2026-11-28 19:18:34+01	\N
276d3907-e991-4726-b732-3f8292493556	30000000-0000-4000-8000-000000000009	F5Hpd0Uj6JWWA03fWouuLnzV9k8tSFy4mXIYlbtkHtk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:34:18.780264+01	2026-11-28 19:34:18+01	\N
95b982d0-8f80-4d7d-965d-eb4670c36e84	30000000-0000-4000-8000-000000000009	aMwdTku2DKlba2Ks5U2DEqoCJO3mom/638otUcquK7Y=	Mozilla/5.0 (Windows NT 10.0; Microsoft Windows 10.0.26200; en-GB) PowerShell/7.6.10	2026-11-21 19:34:36.349038+01	2026-11-28 19:34:36+01	\N
e809ce7c-863a-485e-8c79-37d88d4191b6	30000000-0000-4000-8000-000000000009	0L7zH60SIGMxznoR7u0cZRZr5yXkJA7DUZUa+toRAjI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:35:38.590905+01	2026-11-28 19:35:38+01	\N
9f5a7312-76fb-45c3-b86e-9813e53bce0d	30000000-0000-4000-8000-000000000009	CHrBx2vLHU624zRidkfo2loQy0t+HfJpG1yUxWe3yRc=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:36:24.113327+01	2026-11-28 19:36:24+01	\N
38554146-2ef7-4c56-bc4b-0a9eb951d194	30000000-0000-4000-8000-000000000011	Xf6SO1kWFmaBrFTUsYefWsm3kDaxfl8dO+1usirCYFY=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:57:32.290361+01	2026-11-28 19:57:32+01	\N
ed905944-66a9-4e00-ba16-e3058db2aa33	30000000-0000-4000-8000-000000000011	xP5ubKRzPtviAASWQu+TfZH04qWUVsUHeT3OnTRwYWI=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 19:58:58.660376+01	2026-11-28 19:58:58+01	\N
c67ae6ca-fb3e-49eb-aeda-1ce3a8df711e	30000000-0000-4000-8000-000000000011	1fWvAsd5b2f22sLMP1XrqIXim2MtEdslgW1Z2P+o73M=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:03:34.754947+01	2026-11-28 20:03:34+01	\N
3b083ceb-1008-4879-9abf-2e90f68c5cce	30000000-0000-4000-8000-000000000011	RUmKV0eYCR0x4H8tONRh6TJaEDSISoqHhsHRdSI4290=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:06:48.017945+01	2026-11-28 20:06:48+01	\N
b8689d66-1af5-4b21-9087-41f33541879f	30000000-0000-4000-8000-000000000011	cMIJxYFRTpe4sF+EEh+QPOYgWR8nLUeKF6r1d7tLs4E=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:08:55.661011+01	2026-11-28 20:08:55+01	\N
ef2704fb-f275-4569-a50e-f3e79f1d9e9d	30000000-0000-4000-8000-000000000011	Q6kuULw4dCYz1gW7BUg1qtuaJDM56W7bI9KfkNnKuF0=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:13:12.365734+01	2026-11-28 20:13:12+01	\N
9638166e-6ea5-4ac8-993b-a29bf9b6ab4f	30000000-0000-4000-8000-000000000011	Y/7KP5/jvb4rGoqTiZld3jd4XRh6Bi24tE37dKgEuFk=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:14:33.315366+01	2026-11-28 20:14:33+01	\N
8e07d1be-d720-40d4-865b-1937126ef930	30000000-0000-4000-8000-000000000011	o29u668Q6YRleKsg0CbiiO6y7VSHUIb9tYHlP+T0N+g=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:15:43.670225+01	2026-11-28 20:15:43+01	\N
e9551855-3d8e-477b-af91-472b790dcba7	30000000-0000-4000-8000-000000000011	mbbZqJpshQ7DajTx1G0AXqF5gMHYPe62qP6sAkFwVho=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:17:20.448938+01	2026-11-28 20:17:20+01	\N
f98c57d2-0ff4-4c9f-9c25-4d80315ad303	30000000-0000-4000-8000-000000000011	22jEkPxEj8RGrkUDCgcIiMfqwwYP+laLSwEHyqEPs30=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:18:39.899267+01	2026-11-28 20:18:39+01	\N
d2b73a4b-0a96-41f1-8fbc-0539b9f1988b	30000000-0000-4000-8000-000000000011	Tz9755OSTxjjYpY+jOVracXIguCj5TT8ZRIT/K3QAKg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:19:37.285475+01	2026-11-28 20:19:37+01	\N
aead262e-ac9f-424a-9987-fef17fd49fb5	30000000-0000-4000-8000-000000000011	3SXKY0jcBFm7r1E1IYeOAS4YVPMEZEZjt+YoSlJa9/4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:20:18.82029+01	2026-11-28 20:20:18+01	\N
3215050f-ccb3-4161-a177-75f119f2c7cd	30000000-0000-4000-8000-000000000011	SvGG99mTPV2Hx8GvUKFjDt4OISYccKHqPGazful0/bg=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:20:55.367011+01	2026-11-28 20:20:55+01	\N
e4605108-1632-459a-b5ea-f89f4dbeb593	30000000-0000-4000-8000-000000000011	V+144Vkk5SGCRO6qaSA5tAEtjdX9eWqZ8CGq8vxHM/A=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:21:31.522286+01	2026-11-28 20:21:31+01	\N
d607c6a8-2cd5-46cb-a10b-39231cd2fe6e	30000000-0000-4000-8000-000000000011	p6ow3YparwsrbyV/avUQdzRRGqajAShxH1ZUw6sWP7M=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:22:07.972159+01	2026-11-28 20:22:07+01	\N
1762b4e7-8291-48d1-8d9d-5166c5cfcfa5	30000000-0000-4000-8000-000000000011	AoJVZNdsIXFap9BkFVkm3A9l+z3EiWEpJpj3pdcmla8=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:27:18.952875+01	2026-11-28 20:27:18+01	\N
b2ad6562-7004-4456-8e4b-ff35fbb6618b	30000000-0000-4000-8000-000000000011	B1ws94jBSQbhSFZsVkfcg5GI5O6/EvDUYQGJrc1Rxu4=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:38:08.264697+01	2026-11-28 20:38:08+01	\N
f1999afb-0a04-4961-95b1-a465efc93508	30000000-0000-4000-8000-000000000011	gP3OfIfmxsE9kn4JJei6TUELlWpmwNoi161qeIYJIFU=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:39:05.252906+01	2026-11-28 20:39:05+01	\N
428546f2-446f-439c-ad1b-b56edda191a6	30000000-0000-4000-8000-000000000011	MAqylWbF3zl8tIkD8z0K7zDt4uIwXkaq2Y5/e1lq5rE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:40:07.633613+01	2026-11-28 20:40:07+01	\N
930a59f3-00fd-496e-af2e-e164dabacf56	30000000-0000-4000-8000-000000000011	DNuvtzGdjHmVpWji9ob5CPZtZiSf0tdf18UsA8PqDkE=	Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/158.0.0.0 Safari/537.36	2026-11-21 20:40:48.308004+01	2026-11-28 20:40:48+01	\N
\.


--
-- Data for Name: report_jobs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.report_jobs (id, organization_id, branch_id, requested_by, report_type, parameters, status, created_at, completed_at) FROM stdin;
dc6f62bc-3da7-4b91-99d7-623d35c5fae7	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	30000000-0000-4000-8000-000000000011	FINANCE	\N	COMPLETED	2026-10-21 22:22:44.309772+01	2026-10-21 22:22:44.309772+01
ff54aa60-0505-4dc1-81f9-60bb4fe3358a	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	JOHN DOE	http://www.google.com:80/search?q=ZAP	COMPLETED	2026-11-10 19:13:00.647699+01	2026-11-10 19:13:00.647699+01
77011a74-5693-46fa-ba4e-c4b6c743a551	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	JOHN DOE	www.google.com/	COMPLETED	2026-11-10 19:13:01.985006+01	2026-11-10 19:13:01.985006+01
75135de7-2553-4236-a55d-98240ae804a7	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	JOHN DOE	www.google.com:80/	COMPLETED	2026-11-10 19:13:02.248877+01	2026-11-10 19:13:02.248877+01
9fabb95c-1743-4ae0-b58f-8f5158009b8f	10000000-0000-4000-8000-000000000001	\N	30000000-0000-4000-8000-000000000011	JOHN DOE	www.google.com	COMPLETED	2026-11-10 19:13:05.000299+01	2026-11-10 19:13:05.000299+01
\.


--
-- Data for Name: result_override_logs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.result_override_logs (id, term_result_id, overridden_by, previous_total, new_total, reason, logged_at) FROM stdin;
\.


--
-- Data for Name: role_permissions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.role_permissions (role_id, permission_id) FROM stdin;
a8072f1b-93a4-4721-b6ce-679b0c716e6c	5e073cc4-d57a-48ed-8265-7fa20ecf6485
a8072f1b-93a4-4721-b6ce-679b0c716e6c	588cc2a9-8514-4799-a440-741f978e2664
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e266f3a4-7752-4f19-a2b5-bdac839e8364
a8072f1b-93a4-4721-b6ce-679b0c716e6c	cf20f346-8235-450f-892a-57e1491f7658
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1bf77537-d7b3-4360-b889-16bdfe960fe3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4e16ad27-e95b-4e5f-9012-67d66922a729
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e4153411-e5de-4946-b489-7818b91a4833
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	f32143eb-4f97-484c-8b2d-feebe4b945cb
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4fd16c61-b9aa-4e47-b004-11efed9d836e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	5979d873-f135-43e0-817f-a3b69bd44799
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e84f1776-eee3-4252-ba72-9d58b39f8749
a8072f1b-93a4-4721-b6ce-679b0c716e6c	ad3c1798-a0b0-472e-818b-d033e7fdc513
a8072f1b-93a4-4721-b6ce-679b0c716e6c	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	ee97bac0-7af1-4dfc-b902-93d2900cb19d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d6ae2b65-debd-4b40-bc36-db5eedb73214
a8072f1b-93a4-4721-b6ce-679b0c716e6c	61bbfac2-438d-490a-899a-ac9ea1b725dc
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0c726c06-92ea-497b-a725-b663a96db909
a8072f1b-93a4-4721-b6ce-679b0c716e6c	8a2a6ab3-f89f-4c3f-9859-958162bee50a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c913cb4c-f389-481c-a8d9-b2d9676c828f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
a8072f1b-93a4-4721-b6ce-679b0c716e6c	47fe15ab-76e4-44ff-944c-667609bbfc4a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	63f6854e-a145-4ab5-b9fa-d4a883fb1ea2
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
a8072f1b-93a4-4721-b6ce-679b0c716e6c	a444c35b-f013-4226-a235-b4175924088b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	054e676c-a5c5-42f7-92f7-71da6934e2e4
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0097851f-fb73-49b2-a930-592b200fdba2
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3144113e-2e51-4ed5-90ed-ca25171fd7e8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	df34140e-43ba-4d6a-a252-e10c6d3a25bf
a8072f1b-93a4-4721-b6ce-679b0c716e6c	6b52df6a-f250-450f-93aa-47ee30c453fe
a8072f1b-93a4-4721-b6ce-679b0c716e6c	74b7be15-27cc-4529-9320-1a942877c689
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b4088e06-6d44-4ea1-b96e-2104fdc79a28
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0fb3510a-8ab2-479f-bf7d-9be7931a25e3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9cc8ce3f-5570-4587-be2f-0ac41261139f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	24b25c48-6f65-439d-ab07-f326c8d3ab29
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e58b78d5-5c4f-438c-8990-fa41a3aecf32
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b7fb8af9-1d6d-4238-b0b7-fa649df7aafd
a8072f1b-93a4-4721-b6ce-679b0c716e6c	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
a8072f1b-93a4-4721-b6ce-679b0c716e6c	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3588e17a-b2ad-42ef-8275-ac0fc1165376
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e29f6141-5fa9-4f9b-84b4-12bfbab4d66b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1efc9648-dca7-4f90-8247-84b8da8b0818
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c25f3cca-f4b1-4d50-8224-5876a3f3f417
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9cbff8b5-d9c9-4d00-ac43-c97edd405e7b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	5da88a9e-1666-451d-9ebe-b0088ec04bd3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c95e0d59-204f-4cf1-ba6f-2db866c35099
a8072f1b-93a4-4721-b6ce-679b0c716e6c	72753be0-5af1-4b61-baac-66a6dfee8ef5
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9b626855-d400-4b88-9b60-47758c79d753
a8072f1b-93a4-4721-b6ce-679b0c716e6c	139aa185-cd60-444c-86a5-02e6d7f80279
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	7d262efb-d4d6-4e23-a457-aa373b0378e6
a8072f1b-93a4-4721-b6ce-679b0c716e6c	36875c72-121c-45c1-b3bf-98a2ca977c9c
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1ceef10b-b97c-416e-a32e-2ee68c120f07
a8072f1b-93a4-4721-b6ce-679b0c716e6c	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3408793d-ab33-48e5-8c9b-8e5b6a437e08
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3a348e84-ac5e-4431-8d4f-680df392e7a1
a8072f1b-93a4-4721-b6ce-679b0c716e6c	03a647f9-4276-4ac0-815e-fc1589b4d3d5
a8072f1b-93a4-4721-b6ce-679b0c716e6c	96d5ff46-ddca-491c-b4f8-b003abb0156d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
a8072f1b-93a4-4721-b6ce-679b0c716e6c	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	a876a63a-8504-451f-9f53-80e6c5354d5f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	79a0144d-290f-493e-8939-fe28757a47ff
a8072f1b-93a4-4721-b6ce-679b0c716e6c	fe7bc175-9f89-4af8-830c-2a0fc792438f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
a8072f1b-93a4-4721-b6ce-679b0c716e6c	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	2d3d7169-c033-4ffa-ade7-9381f14af5dd
a8072f1b-93a4-4721-b6ce-679b0c716e6c	61ef951f-0490-4445-a48f-02d080c97b11
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	bcc041bb-71f6-4296-a4b6-cef85b1122c9
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d88664ab-7f12-4e63-bbad-19702b3e0c78
a8072f1b-93a4-4721-b6ce-679b0c716e6c	16e146e0-9329-40d0-aa3f-b77cf01cc169
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3155363e-e988-4924-bc05-bd486e7e112a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d1e6588a-2827-49ab-99b7-fb293dd74ec4
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d579a705-2fe8-4324-af0e-7900eea91e3f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	77980af3-e142-452d-a4a9-528ed079f68a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
a8072f1b-93a4-4721-b6ce-679b0c716e6c	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1ee805a1-36f1-4c81-b097-8ad3e1e04498
a8072f1b-93a4-4721-b6ce-679b0c716e6c	48abc724-9328-4099-90e9-a9e461470768
a8072f1b-93a4-4721-b6ce-679b0c716e6c	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
a8072f1b-93a4-4721-b6ce-679b0c716e6c	fbc2e14a-40ed-47d4-99b4-e197f2662954
a8072f1b-93a4-4721-b6ce-679b0c716e6c	685c8601-7a6e-415e-b3ee-44ca89042d78
a8072f1b-93a4-4721-b6ce-679b0c716e6c	2b00ed07-ccf8-41c2-9284-022528b93f72
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c9507013-2538-4df7-be72-26675e8bdf5a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	81e401c2-addf-4c23-bec8-d75c16f0300e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	575c6f77-4278-41ed-adcd-08d668fa14af
a8072f1b-93a4-4721-b6ce-679b0c716e6c	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	41c22292-98af-4130-96ad-8ce659c09ba1
a8072f1b-93a4-4721-b6ce-679b0c716e6c	cb3f4f15-9071-4117-81b9-0dae44362a8e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	f6d780df-6fe3-499f-838c-e4e03e272cfa
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
a8072f1b-93a4-4721-b6ce-679b0c716e6c	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d836900f-8d4d-4bba-af92-7f7ed137ac1f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	004b5ad5-9a51-4eab-bf45-b463c896f617
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1de3b599-d380-4b03-9db6-0b57ca587ab0
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3325d0e4-9594-46d5-9c31-a9263abac0fc
a8072f1b-93a4-4721-b6ce-679b0c716e6c	551f4e9f-bbcd-4488-b332-880ab4ef8a96
a8072f1b-93a4-4721-b6ce-679b0c716e6c	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
a8072f1b-93a4-4721-b6ce-679b0c716e6c	179da078-a1d4-4cb0-a361-ea05a72b5d66
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e48fbbf7-b415-4210-b07f-a894e051c8ba
a8072f1b-93a4-4721-b6ce-679b0c716e6c	038f8cb8-d372-466d-99ec-54ebdf906387
a8072f1b-93a4-4721-b6ce-679b0c716e6c	56b59e4a-df4e-4506-964f-827d4c903ad2
a8072f1b-93a4-4721-b6ce-679b0c716e6c	06dad4ad-5349-445d-bf25-95dfae174856
a8072f1b-93a4-4721-b6ce-679b0c716e6c	2776dad6-e862-46df-a753-4d3ff14ac35f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0cca9c39-a2eb-445c-927d-6a3a95f7d47c
a8072f1b-93a4-4721-b6ce-679b0c716e6c	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
a8072f1b-93a4-4721-b6ce-679b0c716e6c	dae66dbb-8b49-4966-819b-71099a15a822
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3b8b1665-cd61-4205-83a7-64136e4082ed
a8072f1b-93a4-4721-b6ce-679b0c716e6c	a310e89f-ea52-4926-bdc2-f39baa6e805e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	ecb207b2-d893-438a-ac25-620f265ba09b
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1cebcc14-726d-447b-bba1-bf6b842d4915
a8072f1b-93a4-4721-b6ce-679b0c716e6c	3e580006-891e-4f0d-9405-090b326d4801
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c148c76a-5ab5-44e0-a624-2474d0ad917e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
5ead782a-3c12-45e1-9169-e1d7b61cf128	5e073cc4-d57a-48ed-8265-7fa20ecf6485
5ead782a-3c12-45e1-9169-e1d7b61cf128	588cc2a9-8514-4799-a440-741f978e2664
5ead782a-3c12-45e1-9169-e1d7b61cf128	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
5ead782a-3c12-45e1-9169-e1d7b61cf128	e266f3a4-7752-4f19-a2b5-bdac839e8364
5ead782a-3c12-45e1-9169-e1d7b61cf128	cf20f346-8235-450f-892a-57e1491f7658
5ead782a-3c12-45e1-9169-e1d7b61cf128	1bf77537-d7b3-4360-b889-16bdfe960fe3
5ead782a-3c12-45e1-9169-e1d7b61cf128	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
5ead782a-3c12-45e1-9169-e1d7b61cf128	4e16ad27-e95b-4e5f-9012-67d66922a729
5ead782a-3c12-45e1-9169-e1d7b61cf128	e4153411-e5de-4946-b489-7818b91a4833
5ead782a-3c12-45e1-9169-e1d7b61cf128	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
5ead782a-3c12-45e1-9169-e1d7b61cf128	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
5ead782a-3c12-45e1-9169-e1d7b61cf128	f32143eb-4f97-484c-8b2d-feebe4b945cb
5ead782a-3c12-45e1-9169-e1d7b61cf128	4fd16c61-b9aa-4e47-b004-11efed9d836e
5ead782a-3c12-45e1-9169-e1d7b61cf128	5979d873-f135-43e0-817f-a3b69bd44799
5ead782a-3c12-45e1-9169-e1d7b61cf128	e84f1776-eee3-4252-ba72-9d58b39f8749
5ead782a-3c12-45e1-9169-e1d7b61cf128	ad3c1798-a0b0-472e-818b-d033e7fdc513
5ead782a-3c12-45e1-9169-e1d7b61cf128	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
5ead782a-3c12-45e1-9169-e1d7b61cf128	ee97bac0-7af1-4dfc-b902-93d2900cb19d
5ead782a-3c12-45e1-9169-e1d7b61cf128	d6ae2b65-debd-4b40-bc36-db5eedb73214
5ead782a-3c12-45e1-9169-e1d7b61cf128	61bbfac2-438d-490a-899a-ac9ea1b725dc
5ead782a-3c12-45e1-9169-e1d7b61cf128	0c726c06-92ea-497b-a725-b663a96db909
5ead782a-3c12-45e1-9169-e1d7b61cf128	8a2a6ab3-f89f-4c3f-9859-958162bee50a
5ead782a-3c12-45e1-9169-e1d7b61cf128	c913cb4c-f389-481c-a8d9-b2d9676c828f
5ead782a-3c12-45e1-9169-e1d7b61cf128	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
5ead782a-3c12-45e1-9169-e1d7b61cf128	47fe15ab-76e4-44ff-944c-667609bbfc4a
5ead782a-3c12-45e1-9169-e1d7b61cf128	63f6854e-a145-4ab5-b9fa-d4a883fb1ea2
5ead782a-3c12-45e1-9169-e1d7b61cf128	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
5ead782a-3c12-45e1-9169-e1d7b61cf128	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
5ead782a-3c12-45e1-9169-e1d7b61cf128	a444c35b-f013-4226-a235-b4175924088b
5ead782a-3c12-45e1-9169-e1d7b61cf128	054e676c-a5c5-42f7-92f7-71da6934e2e4
5ead782a-3c12-45e1-9169-e1d7b61cf128	0097851f-fb73-49b2-a930-592b200fdba2
5ead782a-3c12-45e1-9169-e1d7b61cf128	3144113e-2e51-4ed5-90ed-ca25171fd7e8
5ead782a-3c12-45e1-9169-e1d7b61cf128	df34140e-43ba-4d6a-a252-e10c6d3a25bf
5ead782a-3c12-45e1-9169-e1d7b61cf128	6b52df6a-f250-450f-93aa-47ee30c453fe
5ead782a-3c12-45e1-9169-e1d7b61cf128	74b7be15-27cc-4529-9320-1a942877c689
5ead782a-3c12-45e1-9169-e1d7b61cf128	b4088e06-6d44-4ea1-b96e-2104fdc79a28
5ead782a-3c12-45e1-9169-e1d7b61cf128	0fb3510a-8ab2-479f-bf7d-9be7931a25e3
5ead782a-3c12-45e1-9169-e1d7b61cf128	9cc8ce3f-5570-4587-be2f-0ac41261139f
5ead782a-3c12-45e1-9169-e1d7b61cf128	24b25c48-6f65-439d-ab07-f326c8d3ab29
5ead782a-3c12-45e1-9169-e1d7b61cf128	e58b78d5-5c4f-438c-8990-fa41a3aecf32
5ead782a-3c12-45e1-9169-e1d7b61cf128	b7fb8af9-1d6d-4238-b0b7-fa649df7aafd
5ead782a-3c12-45e1-9169-e1d7b61cf128	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
5ead782a-3c12-45e1-9169-e1d7b61cf128	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
5ead782a-3c12-45e1-9169-e1d7b61cf128	3588e17a-b2ad-42ef-8275-ac0fc1165376
5ead782a-3c12-45e1-9169-e1d7b61cf128	e29f6141-5fa9-4f9b-84b4-12bfbab4d66b
5ead782a-3c12-45e1-9169-e1d7b61cf128	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
5ead782a-3c12-45e1-9169-e1d7b61cf128	1efc9648-dca7-4f90-8247-84b8da8b0818
5ead782a-3c12-45e1-9169-e1d7b61cf128	c25f3cca-f4b1-4d50-8224-5876a3f3f417
5ead782a-3c12-45e1-9169-e1d7b61cf128	9cbff8b5-d9c9-4d00-ac43-c97edd405e7b
5ead782a-3c12-45e1-9169-e1d7b61cf128	5da88a9e-1666-451d-9ebe-b0088ec04bd3
5ead782a-3c12-45e1-9169-e1d7b61cf128	c95e0d59-204f-4cf1-ba6f-2db866c35099
5ead782a-3c12-45e1-9169-e1d7b61cf128	72753be0-5af1-4b61-baac-66a6dfee8ef5
5ead782a-3c12-45e1-9169-e1d7b61cf128	9b626855-d400-4b88-9b60-47758c79d753
5ead782a-3c12-45e1-9169-e1d7b61cf128	139aa185-cd60-444c-86a5-02e6d7f80279
5ead782a-3c12-45e1-9169-e1d7b61cf128	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
5ead782a-3c12-45e1-9169-e1d7b61cf128	7d262efb-d4d6-4e23-a457-aa373b0378e6
5ead782a-3c12-45e1-9169-e1d7b61cf128	36875c72-121c-45c1-b3bf-98a2ca977c9c
5ead782a-3c12-45e1-9169-e1d7b61cf128	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
5ead782a-3c12-45e1-9169-e1d7b61cf128	1ceef10b-b97c-416e-a32e-2ee68c120f07
5ead782a-3c12-45e1-9169-e1d7b61cf128	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
5ead782a-3c12-45e1-9169-e1d7b61cf128	3408793d-ab33-48e5-8c9b-8e5b6a437e08
5ead782a-3c12-45e1-9169-e1d7b61cf128	3a348e84-ac5e-4431-8d4f-680df392e7a1
5ead782a-3c12-45e1-9169-e1d7b61cf128	03a647f9-4276-4ac0-815e-fc1589b4d3d5
5ead782a-3c12-45e1-9169-e1d7b61cf128	96d5ff46-ddca-491c-b4f8-b003abb0156d
5ead782a-3c12-45e1-9169-e1d7b61cf128	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
5ead782a-3c12-45e1-9169-e1d7b61cf128	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
5ead782a-3c12-45e1-9169-e1d7b61cf128	a876a63a-8504-451f-9f53-80e6c5354d5f
5ead782a-3c12-45e1-9169-e1d7b61cf128	79a0144d-290f-493e-8939-fe28757a47ff
5ead782a-3c12-45e1-9169-e1d7b61cf128	fe7bc175-9f89-4af8-830c-2a0fc792438f
5ead782a-3c12-45e1-9169-e1d7b61cf128	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
5ead782a-3c12-45e1-9169-e1d7b61cf128	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
5ead782a-3c12-45e1-9169-e1d7b61cf128	2d3d7169-c033-4ffa-ade7-9381f14af5dd
5ead782a-3c12-45e1-9169-e1d7b61cf128	61ef951f-0490-4445-a48f-02d080c97b11
5ead782a-3c12-45e1-9169-e1d7b61cf128	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
5ead782a-3c12-45e1-9169-e1d7b61cf128	bcc041bb-71f6-4296-a4b6-cef85b1122c9
5ead782a-3c12-45e1-9169-e1d7b61cf128	d88664ab-7f12-4e63-bbad-19702b3e0c78
5ead782a-3c12-45e1-9169-e1d7b61cf128	16e146e0-9329-40d0-aa3f-b77cf01cc169
5ead782a-3c12-45e1-9169-e1d7b61cf128	3155363e-e988-4924-bc05-bd486e7e112a
5ead782a-3c12-45e1-9169-e1d7b61cf128	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
5ead782a-3c12-45e1-9169-e1d7b61cf128	d1e6588a-2827-49ab-99b7-fb293dd74ec4
5ead782a-3c12-45e1-9169-e1d7b61cf128	d579a705-2fe8-4324-af0e-7900eea91e3f
5ead782a-3c12-45e1-9169-e1d7b61cf128	77980af3-e142-452d-a4a9-528ed079f68a
5ead782a-3c12-45e1-9169-e1d7b61cf128	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
5ead782a-3c12-45e1-9169-e1d7b61cf128	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
5ead782a-3c12-45e1-9169-e1d7b61cf128	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
5ead782a-3c12-45e1-9169-e1d7b61cf128	1ee805a1-36f1-4c81-b097-8ad3e1e04498
5ead782a-3c12-45e1-9169-e1d7b61cf128	48abc724-9328-4099-90e9-a9e461470768
5ead782a-3c12-45e1-9169-e1d7b61cf128	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
5ead782a-3c12-45e1-9169-e1d7b61cf128	fbc2e14a-40ed-47d4-99b4-e197f2662954
5ead782a-3c12-45e1-9169-e1d7b61cf128	685c8601-7a6e-415e-b3ee-44ca89042d78
5ead782a-3c12-45e1-9169-e1d7b61cf128	2b00ed07-ccf8-41c2-9284-022528b93f72
5ead782a-3c12-45e1-9169-e1d7b61cf128	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
5ead782a-3c12-45e1-9169-e1d7b61cf128	c9507013-2538-4df7-be72-26675e8bdf5a
5ead782a-3c12-45e1-9169-e1d7b61cf128	81e401c2-addf-4c23-bec8-d75c16f0300e
5ead782a-3c12-45e1-9169-e1d7b61cf128	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
5ead782a-3c12-45e1-9169-e1d7b61cf128	575c6f77-4278-41ed-adcd-08d668fa14af
5ead782a-3c12-45e1-9169-e1d7b61cf128	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
5ead782a-3c12-45e1-9169-e1d7b61cf128	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
5ead782a-3c12-45e1-9169-e1d7b61cf128	41c22292-98af-4130-96ad-8ce659c09ba1
5ead782a-3c12-45e1-9169-e1d7b61cf128	cb3f4f15-9071-4117-81b9-0dae44362a8e
5ead782a-3c12-45e1-9169-e1d7b61cf128	f6d780df-6fe3-499f-838c-e4e03e272cfa
5ead782a-3c12-45e1-9169-e1d7b61cf128	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
5ead782a-3c12-45e1-9169-e1d7b61cf128	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
5ead782a-3c12-45e1-9169-e1d7b61cf128	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
5ead782a-3c12-45e1-9169-e1d7b61cf128	d836900f-8d4d-4bba-af92-7f7ed137ac1f
5ead782a-3c12-45e1-9169-e1d7b61cf128	004b5ad5-9a51-4eab-bf45-b463c896f617
5ead782a-3c12-45e1-9169-e1d7b61cf128	1de3b599-d380-4b03-9db6-0b57ca587ab0
5ead782a-3c12-45e1-9169-e1d7b61cf128	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
5ead782a-3c12-45e1-9169-e1d7b61cf128	3325d0e4-9594-46d5-9c31-a9263abac0fc
5ead782a-3c12-45e1-9169-e1d7b61cf128	551f4e9f-bbcd-4488-b332-880ab4ef8a96
5ead782a-3c12-45e1-9169-e1d7b61cf128	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
5ead782a-3c12-45e1-9169-e1d7b61cf128	179da078-a1d4-4cb0-a361-ea05a72b5d66
5ead782a-3c12-45e1-9169-e1d7b61cf128	e48fbbf7-b415-4210-b07f-a894e051c8ba
5ead782a-3c12-45e1-9169-e1d7b61cf128	038f8cb8-d372-466d-99ec-54ebdf906387
5ead782a-3c12-45e1-9169-e1d7b61cf128	56b59e4a-df4e-4506-964f-827d4c903ad2
5ead782a-3c12-45e1-9169-e1d7b61cf128	06dad4ad-5349-445d-bf25-95dfae174856
5ead782a-3c12-45e1-9169-e1d7b61cf128	2776dad6-e862-46df-a753-4d3ff14ac35f
5ead782a-3c12-45e1-9169-e1d7b61cf128	0cca9c39-a2eb-445c-927d-6a3a95f7d47c
5ead782a-3c12-45e1-9169-e1d7b61cf128	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
5ead782a-3c12-45e1-9169-e1d7b61cf128	dae66dbb-8b49-4966-819b-71099a15a822
5ead782a-3c12-45e1-9169-e1d7b61cf128	3b8b1665-cd61-4205-83a7-64136e4082ed
5ead782a-3c12-45e1-9169-e1d7b61cf128	a310e89f-ea52-4926-bdc2-f39baa6e805e
5ead782a-3c12-45e1-9169-e1d7b61cf128	ecb207b2-d893-438a-ac25-620f265ba09b
5ead782a-3c12-45e1-9169-e1d7b61cf128	1cebcc14-726d-447b-bba1-bf6b842d4915
5ead782a-3c12-45e1-9169-e1d7b61cf128	3e580006-891e-4f0d-9405-090b326d4801
5ead782a-3c12-45e1-9169-e1d7b61cf128	c148c76a-5ab5-44e0-a624-2474d0ad917e
5ead782a-3c12-45e1-9169-e1d7b61cf128	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
5ead782a-3c12-45e1-9169-e1d7b61cf128	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
e65a6403-f86d-4204-a628-e09f6fb6f0a5	5e073cc4-d57a-48ed-8265-7fa20ecf6485
e65a6403-f86d-4204-a628-e09f6fb6f0a5	588cc2a9-8514-4799-a440-741f978e2664
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e266f3a4-7752-4f19-a2b5-bdac839e8364
e65a6403-f86d-4204-a628-e09f6fb6f0a5	cf20f346-8235-450f-892a-57e1491f7658
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1bf77537-d7b3-4360-b889-16bdfe960fe3
e65a6403-f86d-4204-a628-e09f6fb6f0a5	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4e16ad27-e95b-4e5f-9012-67d66922a729
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e4153411-e5de-4946-b489-7818b91a4833
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	f32143eb-4f97-484c-8b2d-feebe4b945cb
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4fd16c61-b9aa-4e47-b004-11efed9d836e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	5979d873-f135-43e0-817f-a3b69bd44799
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e84f1776-eee3-4252-ba72-9d58b39f8749
e65a6403-f86d-4204-a628-e09f6fb6f0a5	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
e65a6403-f86d-4204-a628-e09f6fb6f0a5	ee97bac0-7af1-4dfc-b902-93d2900cb19d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d6ae2b65-debd-4b40-bc36-db5eedb73214
e65a6403-f86d-4204-a628-e09f6fb6f0a5	61bbfac2-438d-490a-899a-ac9ea1b725dc
e65a6403-f86d-4204-a628-e09f6fb6f0a5	0c726c06-92ea-497b-a725-b663a96db909
e65a6403-f86d-4204-a628-e09f6fb6f0a5	8a2a6ab3-f89f-4c3f-9859-958162bee50a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c913cb4c-f389-481c-a8d9-b2d9676c828f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
e65a6403-f86d-4204-a628-e09f6fb6f0a5	47fe15ab-76e4-44ff-944c-667609bbfc4a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
e65a6403-f86d-4204-a628-e09f6fb6f0a5	a444c35b-f013-4226-a235-b4175924088b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	054e676c-a5c5-42f7-92f7-71da6934e2e4
e65a6403-f86d-4204-a628-e09f6fb6f0a5	0097851f-fb73-49b2-a930-592b200fdba2
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3144113e-2e51-4ed5-90ed-ca25171fd7e8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	6b52df6a-f250-450f-93aa-47ee30c453fe
e65a6403-f86d-4204-a628-e09f6fb6f0a5	74b7be15-27cc-4529-9320-1a942877c689
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b4088e06-6d44-4ea1-b96e-2104fdc79a28
e65a6403-f86d-4204-a628-e09f6fb6f0a5	9cc8ce3f-5570-4587-be2f-0ac41261139f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	24b25c48-6f65-439d-ab07-f326c8d3ab29
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e58b78d5-5c4f-438c-8990-fa41a3aecf32
e65a6403-f86d-4204-a628-e09f6fb6f0a5	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
e65a6403-f86d-4204-a628-e09f6fb6f0a5	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3588e17a-b2ad-42ef-8275-ac0fc1165376
e65a6403-f86d-4204-a628-e09f6fb6f0a5	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1efc9648-dca7-4f90-8247-84b8da8b0818
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c25f3cca-f4b1-4d50-8224-5876a3f3f417
e65a6403-f86d-4204-a628-e09f6fb6f0a5	5da88a9e-1666-451d-9ebe-b0088ec04bd3
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c95e0d59-204f-4cf1-ba6f-2db866c35099
e65a6403-f86d-4204-a628-e09f6fb6f0a5	72753be0-5af1-4b61-baac-66a6dfee8ef5
e65a6403-f86d-4204-a628-e09f6fb6f0a5	9b626855-d400-4b88-9b60-47758c79d753
e65a6403-f86d-4204-a628-e09f6fb6f0a5	139aa185-cd60-444c-86a5-02e6d7f80279
e65a6403-f86d-4204-a628-e09f6fb6f0a5	7d262efb-d4d6-4e23-a457-aa373b0378e6
e65a6403-f86d-4204-a628-e09f6fb6f0a5	36875c72-121c-45c1-b3bf-98a2ca977c9c
e65a6403-f86d-4204-a628-e09f6fb6f0a5	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
e65a6403-f86d-4204-a628-e09f6fb6f0a5	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3408793d-ab33-48e5-8c9b-8e5b6a437e08
e65a6403-f86d-4204-a628-e09f6fb6f0a5	03a647f9-4276-4ac0-815e-fc1589b4d3d5
e65a6403-f86d-4204-a628-e09f6fb6f0a5	96d5ff46-ddca-491c-b4f8-b003abb0156d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
e65a6403-f86d-4204-a628-e09f6fb6f0a5	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	a876a63a-8504-451f-9f53-80e6c5354d5f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	79a0144d-290f-493e-8939-fe28757a47ff
e65a6403-f86d-4204-a628-e09f6fb6f0a5	fe7bc175-9f89-4af8-830c-2a0fc792438f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
e65a6403-f86d-4204-a628-e09f6fb6f0a5	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	2d3d7169-c033-4ffa-ade7-9381f14af5dd
e65a6403-f86d-4204-a628-e09f6fb6f0a5	61ef951f-0490-4445-a48f-02d080c97b11
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d88664ab-7f12-4e63-bbad-19702b3e0c78
e65a6403-f86d-4204-a628-e09f6fb6f0a5	16e146e0-9329-40d0-aa3f-b77cf01cc169
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3155363e-e988-4924-bc05-bd486e7e112a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d1e6588a-2827-49ab-99b7-fb293dd74ec4
e65a6403-f86d-4204-a628-e09f6fb6f0a5	77980af3-e142-452d-a4a9-528ed079f68a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
e65a6403-f86d-4204-a628-e09f6fb6f0a5	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1ee805a1-36f1-4c81-b097-8ad3e1e04498
e65a6403-f86d-4204-a628-e09f6fb6f0a5	48abc724-9328-4099-90e9-a9e461470768
e65a6403-f86d-4204-a628-e09f6fb6f0a5	fbc2e14a-40ed-47d4-99b4-e197f2662954
e65a6403-f86d-4204-a628-e09f6fb6f0a5	685c8601-7a6e-415e-b3ee-44ca89042d78
e65a6403-f86d-4204-a628-e09f6fb6f0a5	2b00ed07-ccf8-41c2-9284-022528b93f72
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c9507013-2538-4df7-be72-26675e8bdf5a
e65a6403-f86d-4204-a628-e09f6fb6f0a5	81e401c2-addf-4c23-bec8-d75c16f0300e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	575c6f77-4278-41ed-adcd-08d668fa14af
e65a6403-f86d-4204-a628-e09f6fb6f0a5	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	41c22292-98af-4130-96ad-8ce659c09ba1
e65a6403-f86d-4204-a628-e09f6fb6f0a5	cb3f4f15-9071-4117-81b9-0dae44362a8e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	f6d780df-6fe3-499f-838c-e4e03e272cfa
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
e65a6403-f86d-4204-a628-e09f6fb6f0a5	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d836900f-8d4d-4bba-af92-7f7ed137ac1f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	004b5ad5-9a51-4eab-bf45-b463c896f617
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1de3b599-d380-4b03-9db6-0b57ca587ab0
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3325d0e4-9594-46d5-9c31-a9263abac0fc
e65a6403-f86d-4204-a628-e09f6fb6f0a5	551f4e9f-bbcd-4488-b332-880ab4ef8a96
e65a6403-f86d-4204-a628-e09f6fb6f0a5	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
e65a6403-f86d-4204-a628-e09f6fb6f0a5	179da078-a1d4-4cb0-a361-ea05a72b5d66
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e48fbbf7-b415-4210-b07f-a894e051c8ba
e65a6403-f86d-4204-a628-e09f6fb6f0a5	038f8cb8-d372-466d-99ec-54ebdf906387
e65a6403-f86d-4204-a628-e09f6fb6f0a5	56b59e4a-df4e-4506-964f-827d4c903ad2
e65a6403-f86d-4204-a628-e09f6fb6f0a5	06dad4ad-5349-445d-bf25-95dfae174856
e65a6403-f86d-4204-a628-e09f6fb6f0a5	2776dad6-e862-46df-a753-4d3ff14ac35f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
e65a6403-f86d-4204-a628-e09f6fb6f0a5	dae66dbb-8b49-4966-819b-71099a15a822
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3b8b1665-cd61-4205-83a7-64136e4082ed
e65a6403-f86d-4204-a628-e09f6fb6f0a5	a310e89f-ea52-4926-bdc2-f39baa6e805e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	ecb207b2-d893-438a-ac25-620f265ba09b
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1cebcc14-726d-447b-bba1-bf6b842d4915
e65a6403-f86d-4204-a628-e09f6fb6f0a5	3e580006-891e-4f0d-9405-090b326d4801
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c148c76a-5ab5-44e0-a624-2474d0ad917e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
77f7b59f-36cc-4532-a4e1-0fea878069cc	5e073cc4-d57a-48ed-8265-7fa20ecf6485
77f7b59f-36cc-4532-a4e1-0fea878069cc	588cc2a9-8514-4799-a440-741f978e2664
77f7b59f-36cc-4532-a4e1-0fea878069cc	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
77f7b59f-36cc-4532-a4e1-0fea878069cc	e266f3a4-7752-4f19-a2b5-bdac839e8364
77f7b59f-36cc-4532-a4e1-0fea878069cc	cf20f346-8235-450f-892a-57e1491f7658
77f7b59f-36cc-4532-a4e1-0fea878069cc	1bf77537-d7b3-4360-b889-16bdfe960fe3
77f7b59f-36cc-4532-a4e1-0fea878069cc	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
77f7b59f-36cc-4532-a4e1-0fea878069cc	4e16ad27-e95b-4e5f-9012-67d66922a729
77f7b59f-36cc-4532-a4e1-0fea878069cc	e4153411-e5de-4946-b489-7818b91a4833
77f7b59f-36cc-4532-a4e1-0fea878069cc	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
77f7b59f-36cc-4532-a4e1-0fea878069cc	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
77f7b59f-36cc-4532-a4e1-0fea878069cc	f32143eb-4f97-484c-8b2d-feebe4b945cb
77f7b59f-36cc-4532-a4e1-0fea878069cc	4fd16c61-b9aa-4e47-b004-11efed9d836e
77f7b59f-36cc-4532-a4e1-0fea878069cc	5979d873-f135-43e0-817f-a3b69bd44799
77f7b59f-36cc-4532-a4e1-0fea878069cc	e84f1776-eee3-4252-ba72-9d58b39f8749
77f7b59f-36cc-4532-a4e1-0fea878069cc	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
77f7b59f-36cc-4532-a4e1-0fea878069cc	ee97bac0-7af1-4dfc-b902-93d2900cb19d
77f7b59f-36cc-4532-a4e1-0fea878069cc	d6ae2b65-debd-4b40-bc36-db5eedb73214
77f7b59f-36cc-4532-a4e1-0fea878069cc	61bbfac2-438d-490a-899a-ac9ea1b725dc
77f7b59f-36cc-4532-a4e1-0fea878069cc	0c726c06-92ea-497b-a725-b663a96db909
77f7b59f-36cc-4532-a4e1-0fea878069cc	8a2a6ab3-f89f-4c3f-9859-958162bee50a
77f7b59f-36cc-4532-a4e1-0fea878069cc	c913cb4c-f389-481c-a8d9-b2d9676c828f
77f7b59f-36cc-4532-a4e1-0fea878069cc	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
77f7b59f-36cc-4532-a4e1-0fea878069cc	47fe15ab-76e4-44ff-944c-667609bbfc4a
77f7b59f-36cc-4532-a4e1-0fea878069cc	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
77f7b59f-36cc-4532-a4e1-0fea878069cc	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
77f7b59f-36cc-4532-a4e1-0fea878069cc	a444c35b-f013-4226-a235-b4175924088b
77f7b59f-36cc-4532-a4e1-0fea878069cc	054e676c-a5c5-42f7-92f7-71da6934e2e4
77f7b59f-36cc-4532-a4e1-0fea878069cc	0097851f-fb73-49b2-a930-592b200fdba2
77f7b59f-36cc-4532-a4e1-0fea878069cc	3144113e-2e51-4ed5-90ed-ca25171fd7e8
77f7b59f-36cc-4532-a4e1-0fea878069cc	6b52df6a-f250-450f-93aa-47ee30c453fe
77f7b59f-36cc-4532-a4e1-0fea878069cc	74b7be15-27cc-4529-9320-1a942877c689
77f7b59f-36cc-4532-a4e1-0fea878069cc	b4088e06-6d44-4ea1-b96e-2104fdc79a28
77f7b59f-36cc-4532-a4e1-0fea878069cc	9cc8ce3f-5570-4587-be2f-0ac41261139f
77f7b59f-36cc-4532-a4e1-0fea878069cc	24b25c48-6f65-439d-ab07-f326c8d3ab29
77f7b59f-36cc-4532-a4e1-0fea878069cc	e58b78d5-5c4f-438c-8990-fa41a3aecf32
77f7b59f-36cc-4532-a4e1-0fea878069cc	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
77f7b59f-36cc-4532-a4e1-0fea878069cc	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
77f7b59f-36cc-4532-a4e1-0fea878069cc	3588e17a-b2ad-42ef-8275-ac0fc1165376
77f7b59f-36cc-4532-a4e1-0fea878069cc	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
77f7b59f-36cc-4532-a4e1-0fea878069cc	1efc9648-dca7-4f90-8247-84b8da8b0818
77f7b59f-36cc-4532-a4e1-0fea878069cc	c25f3cca-f4b1-4d50-8224-5876a3f3f417
77f7b59f-36cc-4532-a4e1-0fea878069cc	5da88a9e-1666-451d-9ebe-b0088ec04bd3
77f7b59f-36cc-4532-a4e1-0fea878069cc	c95e0d59-204f-4cf1-ba6f-2db866c35099
77f7b59f-36cc-4532-a4e1-0fea878069cc	72753be0-5af1-4b61-baac-66a6dfee8ef5
77f7b59f-36cc-4532-a4e1-0fea878069cc	9b626855-d400-4b88-9b60-47758c79d753
77f7b59f-36cc-4532-a4e1-0fea878069cc	139aa185-cd60-444c-86a5-02e6d7f80279
77f7b59f-36cc-4532-a4e1-0fea878069cc	7d262efb-d4d6-4e23-a457-aa373b0378e6
77f7b59f-36cc-4532-a4e1-0fea878069cc	36875c72-121c-45c1-b3bf-98a2ca977c9c
77f7b59f-36cc-4532-a4e1-0fea878069cc	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
77f7b59f-36cc-4532-a4e1-0fea878069cc	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
77f7b59f-36cc-4532-a4e1-0fea878069cc	3408793d-ab33-48e5-8c9b-8e5b6a437e08
77f7b59f-36cc-4532-a4e1-0fea878069cc	03a647f9-4276-4ac0-815e-fc1589b4d3d5
77f7b59f-36cc-4532-a4e1-0fea878069cc	96d5ff46-ddca-491c-b4f8-b003abb0156d
77f7b59f-36cc-4532-a4e1-0fea878069cc	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
77f7b59f-36cc-4532-a4e1-0fea878069cc	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
77f7b59f-36cc-4532-a4e1-0fea878069cc	a876a63a-8504-451f-9f53-80e6c5354d5f
77f7b59f-36cc-4532-a4e1-0fea878069cc	79a0144d-290f-493e-8939-fe28757a47ff
77f7b59f-36cc-4532-a4e1-0fea878069cc	fe7bc175-9f89-4af8-830c-2a0fc792438f
77f7b59f-36cc-4532-a4e1-0fea878069cc	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
77f7b59f-36cc-4532-a4e1-0fea878069cc	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
77f7b59f-36cc-4532-a4e1-0fea878069cc	2d3d7169-c033-4ffa-ade7-9381f14af5dd
77f7b59f-36cc-4532-a4e1-0fea878069cc	61ef951f-0490-4445-a48f-02d080c97b11
77f7b59f-36cc-4532-a4e1-0fea878069cc	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
77f7b59f-36cc-4532-a4e1-0fea878069cc	d88664ab-7f12-4e63-bbad-19702b3e0c78
77f7b59f-36cc-4532-a4e1-0fea878069cc	16e146e0-9329-40d0-aa3f-b77cf01cc169
77f7b59f-36cc-4532-a4e1-0fea878069cc	3155363e-e988-4924-bc05-bd486e7e112a
77f7b59f-36cc-4532-a4e1-0fea878069cc	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
77f7b59f-36cc-4532-a4e1-0fea878069cc	d1e6588a-2827-49ab-99b7-fb293dd74ec4
77f7b59f-36cc-4532-a4e1-0fea878069cc	77980af3-e142-452d-a4a9-528ed079f68a
77f7b59f-36cc-4532-a4e1-0fea878069cc	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
77f7b59f-36cc-4532-a4e1-0fea878069cc	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
77f7b59f-36cc-4532-a4e1-0fea878069cc	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
77f7b59f-36cc-4532-a4e1-0fea878069cc	1ee805a1-36f1-4c81-b097-8ad3e1e04498
77f7b59f-36cc-4532-a4e1-0fea878069cc	48abc724-9328-4099-90e9-a9e461470768
77f7b59f-36cc-4532-a4e1-0fea878069cc	fbc2e14a-40ed-47d4-99b4-e197f2662954
77f7b59f-36cc-4532-a4e1-0fea878069cc	685c8601-7a6e-415e-b3ee-44ca89042d78
77f7b59f-36cc-4532-a4e1-0fea878069cc	2b00ed07-ccf8-41c2-9284-022528b93f72
77f7b59f-36cc-4532-a4e1-0fea878069cc	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
77f7b59f-36cc-4532-a4e1-0fea878069cc	c9507013-2538-4df7-be72-26675e8bdf5a
77f7b59f-36cc-4532-a4e1-0fea878069cc	81e401c2-addf-4c23-bec8-d75c16f0300e
77f7b59f-36cc-4532-a4e1-0fea878069cc	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
77f7b59f-36cc-4532-a4e1-0fea878069cc	575c6f77-4278-41ed-adcd-08d668fa14af
77f7b59f-36cc-4532-a4e1-0fea878069cc	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
77f7b59f-36cc-4532-a4e1-0fea878069cc	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
77f7b59f-36cc-4532-a4e1-0fea878069cc	41c22292-98af-4130-96ad-8ce659c09ba1
77f7b59f-36cc-4532-a4e1-0fea878069cc	cb3f4f15-9071-4117-81b9-0dae44362a8e
77f7b59f-36cc-4532-a4e1-0fea878069cc	f6d780df-6fe3-499f-838c-e4e03e272cfa
77f7b59f-36cc-4532-a4e1-0fea878069cc	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
77f7b59f-36cc-4532-a4e1-0fea878069cc	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
77f7b59f-36cc-4532-a4e1-0fea878069cc	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
77f7b59f-36cc-4532-a4e1-0fea878069cc	d836900f-8d4d-4bba-af92-7f7ed137ac1f
77f7b59f-36cc-4532-a4e1-0fea878069cc	004b5ad5-9a51-4eab-bf45-b463c896f617
77f7b59f-36cc-4532-a4e1-0fea878069cc	1de3b599-d380-4b03-9db6-0b57ca587ab0
77f7b59f-36cc-4532-a4e1-0fea878069cc	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
77f7b59f-36cc-4532-a4e1-0fea878069cc	3325d0e4-9594-46d5-9c31-a9263abac0fc
77f7b59f-36cc-4532-a4e1-0fea878069cc	551f4e9f-bbcd-4488-b332-880ab4ef8a96
77f7b59f-36cc-4532-a4e1-0fea878069cc	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
77f7b59f-36cc-4532-a4e1-0fea878069cc	179da078-a1d4-4cb0-a361-ea05a72b5d66
77f7b59f-36cc-4532-a4e1-0fea878069cc	e48fbbf7-b415-4210-b07f-a894e051c8ba
77f7b59f-36cc-4532-a4e1-0fea878069cc	038f8cb8-d372-466d-99ec-54ebdf906387
77f7b59f-36cc-4532-a4e1-0fea878069cc	56b59e4a-df4e-4506-964f-827d4c903ad2
77f7b59f-36cc-4532-a4e1-0fea878069cc	06dad4ad-5349-445d-bf25-95dfae174856
77f7b59f-36cc-4532-a4e1-0fea878069cc	2776dad6-e862-46df-a753-4d3ff14ac35f
77f7b59f-36cc-4532-a4e1-0fea878069cc	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
77f7b59f-36cc-4532-a4e1-0fea878069cc	dae66dbb-8b49-4966-819b-71099a15a822
77f7b59f-36cc-4532-a4e1-0fea878069cc	3b8b1665-cd61-4205-83a7-64136e4082ed
77f7b59f-36cc-4532-a4e1-0fea878069cc	a310e89f-ea52-4926-bdc2-f39baa6e805e
77f7b59f-36cc-4532-a4e1-0fea878069cc	ecb207b2-d893-438a-ac25-620f265ba09b
77f7b59f-36cc-4532-a4e1-0fea878069cc	1cebcc14-726d-447b-bba1-bf6b842d4915
77f7b59f-36cc-4532-a4e1-0fea878069cc	3e580006-891e-4f0d-9405-090b326d4801
77f7b59f-36cc-4532-a4e1-0fea878069cc	c148c76a-5ab5-44e0-a624-2474d0ad917e
77f7b59f-36cc-4532-a4e1-0fea878069cc	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
77f7b59f-36cc-4532-a4e1-0fea878069cc	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
db936cdc-98a9-4f7f-ad96-20d8c620ef00	5e073cc4-d57a-48ed-8265-7fa20ecf6485
db936cdc-98a9-4f7f-ad96-20d8c620ef00	588cc2a9-8514-4799-a440-741f978e2664
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e266f3a4-7752-4f19-a2b5-bdac839e8364
db936cdc-98a9-4f7f-ad96-20d8c620ef00	1bf77537-d7b3-4360-b889-16bdfe960fe3
db936cdc-98a9-4f7f-ad96-20d8c620ef00	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
db936cdc-98a9-4f7f-ad96-20d8c620ef00	4e16ad27-e95b-4e5f-9012-67d66922a729
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e4153411-e5de-4946-b489-7818b91a4833
db936cdc-98a9-4f7f-ad96-20d8c620ef00	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
db936cdc-98a9-4f7f-ad96-20d8c620ef00	ad3c1798-a0b0-472e-818b-d033e7fdc513
db936cdc-98a9-4f7f-ad96-20d8c620ef00	054e676c-a5c5-42f7-92f7-71da6934e2e4
db936cdc-98a9-4f7f-ad96-20d8c620ef00	6b52df6a-f250-450f-93aa-47ee30c453fe
db936cdc-98a9-4f7f-ad96-20d8c620ef00	9cc8ce3f-5570-4587-be2f-0ac41261139f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
db936cdc-98a9-4f7f-ad96-20d8c620ef00	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
db936cdc-98a9-4f7f-ad96-20d8c620ef00	5da88a9e-1666-451d-9ebe-b0088ec04bd3
db936cdc-98a9-4f7f-ad96-20d8c620ef00	72753be0-5af1-4b61-baac-66a6dfee8ef5
db936cdc-98a9-4f7f-ad96-20d8c620ef00	7d262efb-d4d6-4e23-a457-aa373b0378e6
db936cdc-98a9-4f7f-ad96-20d8c620ef00	36875c72-121c-45c1-b3bf-98a2ca977c9c
db936cdc-98a9-4f7f-ad96-20d8c620ef00	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3408793d-ab33-48e5-8c9b-8e5b6a437e08
db936cdc-98a9-4f7f-ad96-20d8c620ef00	03a647f9-4276-4ac0-815e-fc1589b4d3d5
db936cdc-98a9-4f7f-ad96-20d8c620ef00	96d5ff46-ddca-491c-b4f8-b003abb0156d
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
db936cdc-98a9-4f7f-ad96-20d8c620ef00	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
db936cdc-98a9-4f7f-ad96-20d8c620ef00	a876a63a-8504-451f-9f53-80e6c5354d5f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	79a0144d-290f-493e-8939-fe28757a47ff
db936cdc-98a9-4f7f-ad96-20d8c620ef00	fe7bc175-9f89-4af8-830c-2a0fc792438f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
db936cdc-98a9-4f7f-ad96-20d8c620ef00	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
db936cdc-98a9-4f7f-ad96-20d8c620ef00	2d3d7169-c033-4ffa-ade7-9381f14af5dd
db936cdc-98a9-4f7f-ad96-20d8c620ef00	d88664ab-7f12-4e63-bbad-19702b3e0c78
db936cdc-98a9-4f7f-ad96-20d8c620ef00	16e146e0-9329-40d0-aa3f-b77cf01cc169
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3155363e-e988-4924-bc05-bd486e7e112a
db936cdc-98a9-4f7f-ad96-20d8c620ef00	77980af3-e142-452d-a4a9-528ed079f68a
db936cdc-98a9-4f7f-ad96-20d8c620ef00	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
db936cdc-98a9-4f7f-ad96-20d8c620ef00	fbc2e14a-40ed-47d4-99b4-e197f2662954
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
db936cdc-98a9-4f7f-ad96-20d8c620ef00	c9507013-2538-4df7-be72-26675e8bdf5a
db936cdc-98a9-4f7f-ad96-20d8c620ef00	81e401c2-addf-4c23-bec8-d75c16f0300e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	575c6f77-4278-41ed-adcd-08d668fa14af
db936cdc-98a9-4f7f-ad96-20d8c620ef00	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	41c22292-98af-4130-96ad-8ce659c09ba1
db936cdc-98a9-4f7f-ad96-20d8c620ef00	cb3f4f15-9071-4117-81b9-0dae44362a8e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	f6d780df-6fe3-499f-838c-e4e03e272cfa
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
db936cdc-98a9-4f7f-ad96-20d8c620ef00	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
db936cdc-98a9-4f7f-ad96-20d8c620ef00	d836900f-8d4d-4bba-af92-7f7ed137ac1f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e48fbbf7-b415-4210-b07f-a894e051c8ba
db936cdc-98a9-4f7f-ad96-20d8c620ef00	56b59e4a-df4e-4506-964f-827d4c903ad2
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3b8b1665-cd61-4205-83a7-64136e4082ed
db936cdc-98a9-4f7f-ad96-20d8c620ef00	a310e89f-ea52-4926-bdc2-f39baa6e805e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	ecb207b2-d893-438a-ac25-620f265ba09b
db936cdc-98a9-4f7f-ad96-20d8c620ef00	3e580006-891e-4f0d-9405-090b326d4801
db936cdc-98a9-4f7f-ad96-20d8c620ef00	c148c76a-5ab5-44e0-a624-2474d0ad917e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
8edf598a-08e2-4909-8785-de7ccca710ae	5e073cc4-d57a-48ed-8265-7fa20ecf6485
8edf598a-08e2-4909-8785-de7ccca710ae	588cc2a9-8514-4799-a440-741f978e2664
8edf598a-08e2-4909-8785-de7ccca710ae	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
8edf598a-08e2-4909-8785-de7ccca710ae	e266f3a4-7752-4f19-a2b5-bdac839e8364
8edf598a-08e2-4909-8785-de7ccca710ae	1bf77537-d7b3-4360-b889-16bdfe960fe3
8edf598a-08e2-4909-8785-de7ccca710ae	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
8edf598a-08e2-4909-8785-de7ccca710ae	4e16ad27-e95b-4e5f-9012-67d66922a729
8edf598a-08e2-4909-8785-de7ccca710ae	e4153411-e5de-4946-b489-7818b91a4833
8edf598a-08e2-4909-8785-de7ccca710ae	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
8edf598a-08e2-4909-8785-de7ccca710ae	ad3c1798-a0b0-472e-818b-d033e7fdc513
8edf598a-08e2-4909-8785-de7ccca710ae	054e676c-a5c5-42f7-92f7-71da6934e2e4
8edf598a-08e2-4909-8785-de7ccca710ae	6b52df6a-f250-450f-93aa-47ee30c453fe
8edf598a-08e2-4909-8785-de7ccca710ae	9cc8ce3f-5570-4587-be2f-0ac41261139f
8edf598a-08e2-4909-8785-de7ccca710ae	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
8edf598a-08e2-4909-8785-de7ccca710ae	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
8edf598a-08e2-4909-8785-de7ccca710ae	5da88a9e-1666-451d-9ebe-b0088ec04bd3
8edf598a-08e2-4909-8785-de7ccca710ae	72753be0-5af1-4b61-baac-66a6dfee8ef5
8edf598a-08e2-4909-8785-de7ccca710ae	7d262efb-d4d6-4e23-a457-aa373b0378e6
8edf598a-08e2-4909-8785-de7ccca710ae	36875c72-121c-45c1-b3bf-98a2ca977c9c
8edf598a-08e2-4909-8785-de7ccca710ae	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
8edf598a-08e2-4909-8785-de7ccca710ae	3408793d-ab33-48e5-8c9b-8e5b6a437e08
8edf598a-08e2-4909-8785-de7ccca710ae	03a647f9-4276-4ac0-815e-fc1589b4d3d5
8edf598a-08e2-4909-8785-de7ccca710ae	96d5ff46-ddca-491c-b4f8-b003abb0156d
8edf598a-08e2-4909-8785-de7ccca710ae	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
8edf598a-08e2-4909-8785-de7ccca710ae	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
8edf598a-08e2-4909-8785-de7ccca710ae	a876a63a-8504-451f-9f53-80e6c5354d5f
8edf598a-08e2-4909-8785-de7ccca710ae	79a0144d-290f-493e-8939-fe28757a47ff
8edf598a-08e2-4909-8785-de7ccca710ae	fe7bc175-9f89-4af8-830c-2a0fc792438f
8edf598a-08e2-4909-8785-de7ccca710ae	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
8edf598a-08e2-4909-8785-de7ccca710ae	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
8edf598a-08e2-4909-8785-de7ccca710ae	2d3d7169-c033-4ffa-ade7-9381f14af5dd
8edf598a-08e2-4909-8785-de7ccca710ae	d88664ab-7f12-4e63-bbad-19702b3e0c78
8edf598a-08e2-4909-8785-de7ccca710ae	16e146e0-9329-40d0-aa3f-b77cf01cc169
8edf598a-08e2-4909-8785-de7ccca710ae	3155363e-e988-4924-bc05-bd486e7e112a
8edf598a-08e2-4909-8785-de7ccca710ae	77980af3-e142-452d-a4a9-528ed079f68a
8edf598a-08e2-4909-8785-de7ccca710ae	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
8edf598a-08e2-4909-8785-de7ccca710ae	fbc2e14a-40ed-47d4-99b4-e197f2662954
8edf598a-08e2-4909-8785-de7ccca710ae	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
8edf598a-08e2-4909-8785-de7ccca710ae	c9507013-2538-4df7-be72-26675e8bdf5a
8edf598a-08e2-4909-8785-de7ccca710ae	81e401c2-addf-4c23-bec8-d75c16f0300e
8edf598a-08e2-4909-8785-de7ccca710ae	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
8edf598a-08e2-4909-8785-de7ccca710ae	575c6f77-4278-41ed-adcd-08d668fa14af
8edf598a-08e2-4909-8785-de7ccca710ae	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
8edf598a-08e2-4909-8785-de7ccca710ae	41c22292-98af-4130-96ad-8ce659c09ba1
8edf598a-08e2-4909-8785-de7ccca710ae	cb3f4f15-9071-4117-81b9-0dae44362a8e
8edf598a-08e2-4909-8785-de7ccca710ae	f6d780df-6fe3-499f-838c-e4e03e272cfa
8edf598a-08e2-4909-8785-de7ccca710ae	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
8edf598a-08e2-4909-8785-de7ccca710ae	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
8edf598a-08e2-4909-8785-de7ccca710ae	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
8edf598a-08e2-4909-8785-de7ccca710ae	d836900f-8d4d-4bba-af92-7f7ed137ac1f
8edf598a-08e2-4909-8785-de7ccca710ae	e48fbbf7-b415-4210-b07f-a894e051c8ba
8edf598a-08e2-4909-8785-de7ccca710ae	56b59e4a-df4e-4506-964f-827d4c903ad2
8edf598a-08e2-4909-8785-de7ccca710ae	3b8b1665-cd61-4205-83a7-64136e4082ed
8edf598a-08e2-4909-8785-de7ccca710ae	a310e89f-ea52-4926-bdc2-f39baa6e805e
8edf598a-08e2-4909-8785-de7ccca710ae	ecb207b2-d893-438a-ac25-620f265ba09b
8edf598a-08e2-4909-8785-de7ccca710ae	3e580006-891e-4f0d-9405-090b326d4801
8edf598a-08e2-4909-8785-de7ccca710ae	c148c76a-5ab5-44e0-a624-2474d0ad917e
8edf598a-08e2-4909-8785-de7ccca710ae	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	5e073cc4-d57a-48ed-8265-7fa20ecf6485
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	588cc2a9-8514-4799-a440-741f978e2664
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	e266f3a4-7752-4f19-a2b5-bdac839e8364
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	1bf77537-d7b3-4360-b889-16bdfe960fe3
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	4e16ad27-e95b-4e5f-9012-67d66922a729
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	e4153411-e5de-4946-b489-7818b91a4833
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	054e676c-a5c5-42f7-92f7-71da6934e2e4
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	6b52df6a-f250-450f-93aa-47ee30c453fe
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	9cc8ce3f-5570-4587-be2f-0ac41261139f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	5da88a9e-1666-451d-9ebe-b0088ec04bd3
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	72753be0-5af1-4b61-baac-66a6dfee8ef5
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	7d262efb-d4d6-4e23-a457-aa373b0378e6
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3408793d-ab33-48e5-8c9b-8e5b6a437e08
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	03a647f9-4276-4ac0-815e-fc1589b4d3d5
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	96d5ff46-ddca-491c-b4f8-b003abb0156d
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	a876a63a-8504-451f-9f53-80e6c5354d5f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	2d3d7169-c033-4ffa-ade7-9381f14af5dd
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	d88664ab-7f12-4e63-bbad-19702b3e0c78
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	16e146e0-9329-40d0-aa3f-b77cf01cc169
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3155363e-e988-4924-bc05-bd486e7e112a
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	fbc2e14a-40ed-47d4-99b4-e197f2662954
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	575c6f77-4278-41ed-adcd-08d668fa14af
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	41c22292-98af-4130-96ad-8ce659c09ba1
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	cb3f4f15-9071-4117-81b9-0dae44362a8e
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	f6d780df-6fe3-499f-838c-e4e03e272cfa
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	d836900f-8d4d-4bba-af92-7f7ed137ac1f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3b8b1665-cd61-4205-83a7-64136e4082ed
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	a310e89f-ea52-4926-bdc2-f39baa6e805e
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	ecb207b2-d893-438a-ac25-620f265ba09b
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	3e580006-891e-4f0d-9405-090b326d4801
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	c148c76a-5ab5-44e0-a624-2474d0ad917e
9b49985c-6265-427d-9427-63f1cac74097	5e073cc4-d57a-48ed-8265-7fa20ecf6485
9b49985c-6265-427d-9427-63f1cac74097	588cc2a9-8514-4799-a440-741f978e2664
9b49985c-6265-427d-9427-63f1cac74097	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
9b49985c-6265-427d-9427-63f1cac74097	e266f3a4-7752-4f19-a2b5-bdac839e8364
9b49985c-6265-427d-9427-63f1cac74097	1bf77537-d7b3-4360-b889-16bdfe960fe3
9b49985c-6265-427d-9427-63f1cac74097	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
9b49985c-6265-427d-9427-63f1cac74097	4e16ad27-e95b-4e5f-9012-67d66922a729
9b49985c-6265-427d-9427-63f1cac74097	e4153411-e5de-4946-b489-7818b91a4833
9b49985c-6265-427d-9427-63f1cac74097	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
9b49985c-6265-427d-9427-63f1cac74097	054e676c-a5c5-42f7-92f7-71da6934e2e4
9b49985c-6265-427d-9427-63f1cac74097	6b52df6a-f250-450f-93aa-47ee30c453fe
9b49985c-6265-427d-9427-63f1cac74097	9cc8ce3f-5570-4587-be2f-0ac41261139f
9b49985c-6265-427d-9427-63f1cac74097	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
9b49985c-6265-427d-9427-63f1cac74097	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
9b49985c-6265-427d-9427-63f1cac74097	5da88a9e-1666-451d-9ebe-b0088ec04bd3
9b49985c-6265-427d-9427-63f1cac74097	72753be0-5af1-4b61-baac-66a6dfee8ef5
9b49985c-6265-427d-9427-63f1cac74097	7d262efb-d4d6-4e23-a457-aa373b0378e6
9b49985c-6265-427d-9427-63f1cac74097	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
9b49985c-6265-427d-9427-63f1cac74097	3408793d-ab33-48e5-8c9b-8e5b6a437e08
9b49985c-6265-427d-9427-63f1cac74097	03a647f9-4276-4ac0-815e-fc1589b4d3d5
9b49985c-6265-427d-9427-63f1cac74097	96d5ff46-ddca-491c-b4f8-b003abb0156d
9b49985c-6265-427d-9427-63f1cac74097	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
9b49985c-6265-427d-9427-63f1cac74097	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
9b49985c-6265-427d-9427-63f1cac74097	a876a63a-8504-451f-9f53-80e6c5354d5f
9b49985c-6265-427d-9427-63f1cac74097	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
9b49985c-6265-427d-9427-63f1cac74097	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
9b49985c-6265-427d-9427-63f1cac74097	2d3d7169-c033-4ffa-ade7-9381f14af5dd
9b49985c-6265-427d-9427-63f1cac74097	d88664ab-7f12-4e63-bbad-19702b3e0c78
9b49985c-6265-427d-9427-63f1cac74097	16e146e0-9329-40d0-aa3f-b77cf01cc169
9b49985c-6265-427d-9427-63f1cac74097	3155363e-e988-4924-bc05-bd486e7e112a
9b49985c-6265-427d-9427-63f1cac74097	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
9b49985c-6265-427d-9427-63f1cac74097	fbc2e14a-40ed-47d4-99b4-e197f2662954
9b49985c-6265-427d-9427-63f1cac74097	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
9b49985c-6265-427d-9427-63f1cac74097	575c6f77-4278-41ed-adcd-08d668fa14af
9b49985c-6265-427d-9427-63f1cac74097	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
9b49985c-6265-427d-9427-63f1cac74097	41c22292-98af-4130-96ad-8ce659c09ba1
9b49985c-6265-427d-9427-63f1cac74097	cb3f4f15-9071-4117-81b9-0dae44362a8e
9b49985c-6265-427d-9427-63f1cac74097	f6d780df-6fe3-499f-838c-e4e03e272cfa
9b49985c-6265-427d-9427-63f1cac74097	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
9b49985c-6265-427d-9427-63f1cac74097	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
9b49985c-6265-427d-9427-63f1cac74097	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
9b49985c-6265-427d-9427-63f1cac74097	d836900f-8d4d-4bba-af92-7f7ed137ac1f
9b49985c-6265-427d-9427-63f1cac74097	3b8b1665-cd61-4205-83a7-64136e4082ed
9b49985c-6265-427d-9427-63f1cac74097	a310e89f-ea52-4926-bdc2-f39baa6e805e
9b49985c-6265-427d-9427-63f1cac74097	ecb207b2-d893-438a-ac25-620f265ba09b
9b49985c-6265-427d-9427-63f1cac74097	3e580006-891e-4f0d-9405-090b326d4801
9b49985c-6265-427d-9427-63f1cac74097	c148c76a-5ab5-44e0-a624-2474d0ad917e
334c2430-ab3e-4e82-b052-d85fee8e1e69	5e073cc4-d57a-48ed-8265-7fa20ecf6485
334c2430-ab3e-4e82-b052-d85fee8e1e69	588cc2a9-8514-4799-a440-741f978e2664
334c2430-ab3e-4e82-b052-d85fee8e1e69	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
334c2430-ab3e-4e82-b052-d85fee8e1e69	9cc8ce3f-5570-4587-be2f-0ac41261139f
334c2430-ab3e-4e82-b052-d85fee8e1e69	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
334c2430-ab3e-4e82-b052-d85fee8e1e69	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
334c2430-ab3e-4e82-b052-d85fee8e1e69	72753be0-5af1-4b61-baac-66a6dfee8ef5
334c2430-ab3e-4e82-b052-d85fee8e1e69	7d262efb-d4d6-4e23-a457-aa373b0378e6
334c2430-ab3e-4e82-b052-d85fee8e1e69	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
334c2430-ab3e-4e82-b052-d85fee8e1e69	1ceef10b-b97c-416e-a32e-2ee68c120f07
334c2430-ab3e-4e82-b052-d85fee8e1e69	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
334c2430-ab3e-4e82-b052-d85fee8e1e69	3408793d-ab33-48e5-8c9b-8e5b6a437e08
334c2430-ab3e-4e82-b052-d85fee8e1e69	03a647f9-4276-4ac0-815e-fc1589b4d3d5
334c2430-ab3e-4e82-b052-d85fee8e1e69	96d5ff46-ddca-491c-b4f8-b003abb0156d
334c2430-ab3e-4e82-b052-d85fee8e1e69	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
334c2430-ab3e-4e82-b052-d85fee8e1e69	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
334c2430-ab3e-4e82-b052-d85fee8e1e69	2d3d7169-c033-4ffa-ade7-9381f14af5dd
334c2430-ab3e-4e82-b052-d85fee8e1e69	61ef951f-0490-4445-a48f-02d080c97b11
334c2430-ab3e-4e82-b052-d85fee8e1e69	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
334c2430-ab3e-4e82-b052-d85fee8e1e69	d88664ab-7f12-4e63-bbad-19702b3e0c78
334c2430-ab3e-4e82-b052-d85fee8e1e69	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
334c2430-ab3e-4e82-b052-d85fee8e1e69	cb3f4f15-9071-4117-81b9-0dae44362a8e
334c2430-ab3e-4e82-b052-d85fee8e1e69	f6d780df-6fe3-499f-838c-e4e03e272cfa
334c2430-ab3e-4e82-b052-d85fee8e1e69	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
334c2430-ab3e-4e82-b052-d85fee8e1e69	3e580006-891e-4f0d-9405-090b326d4801
9d574856-421a-49ad-abce-151ed4988d7e	5e073cc4-d57a-48ed-8265-7fa20ecf6485
9d574856-421a-49ad-abce-151ed4988d7e	588cc2a9-8514-4799-a440-741f978e2664
9d574856-421a-49ad-abce-151ed4988d7e	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
9d574856-421a-49ad-abce-151ed4988d7e	9cc8ce3f-5570-4587-be2f-0ac41261139f
9d574856-421a-49ad-abce-151ed4988d7e	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
9d574856-421a-49ad-abce-151ed4988d7e	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
9d574856-421a-49ad-abce-151ed4988d7e	72753be0-5af1-4b61-baac-66a6dfee8ef5
9d574856-421a-49ad-abce-151ed4988d7e	7d262efb-d4d6-4e23-a457-aa373b0378e6
9d574856-421a-49ad-abce-151ed4988d7e	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
9d574856-421a-49ad-abce-151ed4988d7e	1ceef10b-b97c-416e-a32e-2ee68c120f07
9d574856-421a-49ad-abce-151ed4988d7e	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
9d574856-421a-49ad-abce-151ed4988d7e	3408793d-ab33-48e5-8c9b-8e5b6a437e08
9d574856-421a-49ad-abce-151ed4988d7e	03a647f9-4276-4ac0-815e-fc1589b4d3d5
9d574856-421a-49ad-abce-151ed4988d7e	96d5ff46-ddca-491c-b4f8-b003abb0156d
9d574856-421a-49ad-abce-151ed4988d7e	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
9d574856-421a-49ad-abce-151ed4988d7e	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
9d574856-421a-49ad-abce-151ed4988d7e	2d3d7169-c033-4ffa-ade7-9381f14af5dd
9d574856-421a-49ad-abce-151ed4988d7e	61ef951f-0490-4445-a48f-02d080c97b11
9d574856-421a-49ad-abce-151ed4988d7e	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
9d574856-421a-49ad-abce-151ed4988d7e	d88664ab-7f12-4e63-bbad-19702b3e0c78
9d574856-421a-49ad-abce-151ed4988d7e	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
9d574856-421a-49ad-abce-151ed4988d7e	cb3f4f15-9071-4117-81b9-0dae44362a8e
9d574856-421a-49ad-abce-151ed4988d7e	f6d780df-6fe3-499f-838c-e4e03e272cfa
9d574856-421a-49ad-abce-151ed4988d7e	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
9d574856-421a-49ad-abce-151ed4988d7e	3e580006-891e-4f0d-9405-090b326d4801
ec7d618a-b841-47bc-8e46-d9de65d1f652	5e073cc4-d57a-48ed-8265-7fa20ecf6485
ec7d618a-b841-47bc-8e46-d9de65d1f652	588cc2a9-8514-4799-a440-741f978e2664
ec7d618a-b841-47bc-8e46-d9de65d1f652	e266f3a4-7752-4f19-a2b5-bdac839e8364
ec7d618a-b841-47bc-8e46-d9de65d1f652	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
ec7d618a-b841-47bc-8e46-d9de65d1f652	9cc8ce3f-5570-4587-be2f-0ac41261139f
ec7d618a-b841-47bc-8e46-d9de65d1f652	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
ec7d618a-b841-47bc-8e46-d9de65d1f652	3588e17a-b2ad-42ef-8275-ac0fc1165376
ec7d618a-b841-47bc-8e46-d9de65d1f652	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
ec7d618a-b841-47bc-8e46-d9de65d1f652	72753be0-5af1-4b61-baac-66a6dfee8ef5
ec7d618a-b841-47bc-8e46-d9de65d1f652	7d262efb-d4d6-4e23-a457-aa373b0378e6
ec7d618a-b841-47bc-8e46-d9de65d1f652	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
ec7d618a-b841-47bc-8e46-d9de65d1f652	1ceef10b-b97c-416e-a32e-2ee68c120f07
ec7d618a-b841-47bc-8e46-d9de65d1f652	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
ec7d618a-b841-47bc-8e46-d9de65d1f652	3408793d-ab33-48e5-8c9b-8e5b6a437e08
ec7d618a-b841-47bc-8e46-d9de65d1f652	03a647f9-4276-4ac0-815e-fc1589b4d3d5
ec7d618a-b841-47bc-8e46-d9de65d1f652	96d5ff46-ddca-491c-b4f8-b003abb0156d
ec7d618a-b841-47bc-8e46-d9de65d1f652	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
ec7d618a-b841-47bc-8e46-d9de65d1f652	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
ec7d618a-b841-47bc-8e46-d9de65d1f652	2d3d7169-c033-4ffa-ade7-9381f14af5dd
ec7d618a-b841-47bc-8e46-d9de65d1f652	61ef951f-0490-4445-a48f-02d080c97b11
ec7d618a-b841-47bc-8e46-d9de65d1f652	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
ec7d618a-b841-47bc-8e46-d9de65d1f652	d88664ab-7f12-4e63-bbad-19702b3e0c78
ec7d618a-b841-47bc-8e46-d9de65d1f652	16e146e0-9329-40d0-aa3f-b77cf01cc169
ec7d618a-b841-47bc-8e46-d9de65d1f652	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
ec7d618a-b841-47bc-8e46-d9de65d1f652	575c6f77-4278-41ed-adcd-08d668fa14af
ec7d618a-b841-47bc-8e46-d9de65d1f652	cb3f4f15-9071-4117-81b9-0dae44362a8e
ec7d618a-b841-47bc-8e46-d9de65d1f652	f6d780df-6fe3-499f-838c-e4e03e272cfa
ec7d618a-b841-47bc-8e46-d9de65d1f652	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
ec7d618a-b841-47bc-8e46-d9de65d1f652	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
ec7d618a-b841-47bc-8e46-d9de65d1f652	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
ec7d618a-b841-47bc-8e46-d9de65d1f652	3e580006-891e-4f0d-9405-090b326d4801
ec7d618a-b841-47bc-8e46-d9de65d1f652	c148c76a-5ab5-44e0-a624-2474d0ad917e
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	5e073cc4-d57a-48ed-8265-7fa20ecf6485
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	588cc2a9-8514-4799-a440-741f978e2664
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	e266f3a4-7752-4f19-a2b5-bdac839e8364
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	9cc8ce3f-5570-4587-be2f-0ac41261139f
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3588e17a-b2ad-42ef-8275-ac0fc1165376
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	72753be0-5af1-4b61-baac-66a6dfee8ef5
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	7d262efb-d4d6-4e23-a457-aa373b0378e6
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	1ceef10b-b97c-416e-a32e-2ee68c120f07
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3408793d-ab33-48e5-8c9b-8e5b6a437e08
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	03a647f9-4276-4ac0-815e-fc1589b4d3d5
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	96d5ff46-ddca-491c-b4f8-b003abb0156d
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	2d3d7169-c033-4ffa-ade7-9381f14af5dd
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	61ef951f-0490-4445-a48f-02d080c97b11
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	d88664ab-7f12-4e63-bbad-19702b3e0c78
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	16e146e0-9329-40d0-aa3f-b77cf01cc169
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	575c6f77-4278-41ed-adcd-08d668fa14af
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	cb3f4f15-9071-4117-81b9-0dae44362a8e
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	f6d780df-6fe3-499f-838c-e4e03e272cfa
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3e580006-891e-4f0d-9405-090b326d4801
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	c148c76a-5ab5-44e0-a624-2474d0ad917e
76744ec7-83bb-427e-b127-803da383777b	5e073cc4-d57a-48ed-8265-7fa20ecf6485
76744ec7-83bb-427e-b127-803da383777b	588cc2a9-8514-4799-a440-741f978e2664
76744ec7-83bb-427e-b127-803da383777b	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
76744ec7-83bb-427e-b127-803da383777b	3155363e-e988-4924-bc05-bd486e7e112a
76744ec7-83bb-427e-b127-803da383777b	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
76744ec7-83bb-427e-b127-803da383777b	d1e6588a-2827-49ab-99b7-fb293dd74ec4
76744ec7-83bb-427e-b127-803da383777b	77980af3-e142-452d-a4a9-528ed079f68a
76744ec7-83bb-427e-b127-803da383777b	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
76744ec7-83bb-427e-b127-803da383777b	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
76744ec7-83bb-427e-b127-803da383777b	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
76744ec7-83bb-427e-b127-803da383777b	1ee805a1-36f1-4c81-b097-8ad3e1e04498
76744ec7-83bb-427e-b127-803da383777b	48abc724-9328-4099-90e9-a9e461470768
76744ec7-83bb-427e-b127-803da383777b	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
76744ec7-83bb-427e-b127-803da383777b	fbc2e14a-40ed-47d4-99b4-e197f2662954
76744ec7-83bb-427e-b127-803da383777b	685c8601-7a6e-415e-b3ee-44ca89042d78
76744ec7-83bb-427e-b127-803da383777b	2b00ed07-ccf8-41c2-9284-022528b93f72
76744ec7-83bb-427e-b127-803da383777b	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
76744ec7-83bb-427e-b127-803da383777b	c9507013-2538-4df7-be72-26675e8bdf5a
76744ec7-83bb-427e-b127-803da383777b	81e401c2-addf-4c23-bec8-d75c16f0300e
76744ec7-83bb-427e-b127-803da383777b	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
76744ec7-83bb-427e-b127-803da383777b	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
76744ec7-83bb-427e-b127-803da383777b	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
76744ec7-83bb-427e-b127-803da383777b	d836900f-8d4d-4bba-af92-7f7ed137ac1f
76744ec7-83bb-427e-b127-803da383777b	3e580006-891e-4f0d-9405-090b326d4801
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	5e073cc4-d57a-48ed-8265-7fa20ecf6485
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	588cc2a9-8514-4799-a440-741f978e2664
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	3155363e-e988-4924-bc05-bd486e7e112a
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	d1e6588a-2827-49ab-99b7-fb293dd74ec4
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	77980af3-e142-452d-a4a9-528ed079f68a
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	1ee805a1-36f1-4c81-b097-8ad3e1e04498
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	48abc724-9328-4099-90e9-a9e461470768
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	fbc2e14a-40ed-47d4-99b4-e197f2662954
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	685c8601-7a6e-415e-b3ee-44ca89042d78
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	2b00ed07-ccf8-41c2-9284-022528b93f72
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	c9507013-2538-4df7-be72-26675e8bdf5a
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	81e401c2-addf-4c23-bec8-d75c16f0300e
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	d836900f-8d4d-4bba-af92-7f7ed137ac1f
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	3e580006-891e-4f0d-9405-090b326d4801
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	5e073cc4-d57a-48ed-8265-7fa20ecf6485
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	588cc2a9-8514-4799-a440-741f978e2664
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	e266f3a4-7752-4f19-a2b5-bdac839e8364
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	4e16ad27-e95b-4e5f-9012-67d66922a729
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	e4153411-e5de-4946-b489-7818b91a4833
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	9cc8ce3f-5570-4587-be2f-0ac41261139f
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	2d3d7169-c033-4ffa-ade7-9381f14af5dd
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	3155363e-e988-4924-bc05-bd486e7e112a
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	fbc2e14a-40ed-47d4-99b4-e197f2662954
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	685c8601-7a6e-415e-b3ee-44ca89042d78
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	2b00ed07-ccf8-41c2-9284-022528b93f72
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	575c6f77-4278-41ed-adcd-08d668fa14af
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	cb3f4f15-9071-4117-81b9-0dae44362a8e
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	f6d780df-6fe3-499f-838c-e4e03e272cfa
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	3e580006-891e-4f0d-9405-090b326d4801
41519a4a-1392-42c5-96ac-b6474213e230	5e073cc4-d57a-48ed-8265-7fa20ecf6485
41519a4a-1392-42c5-96ac-b6474213e230	588cc2a9-8514-4799-a440-741f978e2664
41519a4a-1392-42c5-96ac-b6474213e230	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
41519a4a-1392-42c5-96ac-b6474213e230	e266f3a4-7752-4f19-a2b5-bdac839e8364
41519a4a-1392-42c5-96ac-b6474213e230	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
41519a4a-1392-42c5-96ac-b6474213e230	4e16ad27-e95b-4e5f-9012-67d66922a729
41519a4a-1392-42c5-96ac-b6474213e230	e4153411-e5de-4946-b489-7818b91a4833
41519a4a-1392-42c5-96ac-b6474213e230	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
41519a4a-1392-42c5-96ac-b6474213e230	9cc8ce3f-5570-4587-be2f-0ac41261139f
41519a4a-1392-42c5-96ac-b6474213e230	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
41519a4a-1392-42c5-96ac-b6474213e230	2d3d7169-c033-4ffa-ade7-9381f14af5dd
41519a4a-1392-42c5-96ac-b6474213e230	3155363e-e988-4924-bc05-bd486e7e112a
41519a4a-1392-42c5-96ac-b6474213e230	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
41519a4a-1392-42c5-96ac-b6474213e230	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
41519a4a-1392-42c5-96ac-b6474213e230	fbc2e14a-40ed-47d4-99b4-e197f2662954
41519a4a-1392-42c5-96ac-b6474213e230	685c8601-7a6e-415e-b3ee-44ca89042d78
41519a4a-1392-42c5-96ac-b6474213e230	2b00ed07-ccf8-41c2-9284-022528b93f72
41519a4a-1392-42c5-96ac-b6474213e230	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
41519a4a-1392-42c5-96ac-b6474213e230	575c6f77-4278-41ed-adcd-08d668fa14af
41519a4a-1392-42c5-96ac-b6474213e230	cb3f4f15-9071-4117-81b9-0dae44362a8e
41519a4a-1392-42c5-96ac-b6474213e230	f6d780df-6fe3-499f-838c-e4e03e272cfa
41519a4a-1392-42c5-96ac-b6474213e230	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
41519a4a-1392-42c5-96ac-b6474213e230	3e580006-891e-4f0d-9405-090b326d4801
0951178d-e533-4055-9912-407e943d059e	5e073cc4-d57a-48ed-8265-7fa20ecf6485
0951178d-e533-4055-9912-407e943d059e	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
0951178d-e533-4055-9912-407e943d059e	f32143eb-4f97-484c-8b2d-feebe4b945cb
0951178d-e533-4055-9912-407e943d059e	4fd16c61-b9aa-4e47-b004-11efed9d836e
0951178d-e533-4055-9912-407e943d059e	5979d873-f135-43e0-817f-a3b69bd44799
0951178d-e533-4055-9912-407e943d059e	e84f1776-eee3-4252-ba72-9d58b39f8749
0951178d-e533-4055-9912-407e943d059e	ad3c1798-a0b0-472e-818b-d033e7fdc513
0951178d-e533-4055-9912-407e943d059e	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
0951178d-e533-4055-9912-407e943d059e	ee97bac0-7af1-4dfc-b902-93d2900cb19d
0951178d-e533-4055-9912-407e943d059e	d6ae2b65-debd-4b40-bc36-db5eedb73214
0951178d-e533-4055-9912-407e943d059e	61bbfac2-438d-490a-899a-ac9ea1b725dc
0951178d-e533-4055-9912-407e943d059e	0c726c06-92ea-497b-a725-b663a96db909
0951178d-e533-4055-9912-407e943d059e	8a2a6ab3-f89f-4c3f-9859-958162bee50a
0951178d-e533-4055-9912-407e943d059e	c913cb4c-f389-481c-a8d9-b2d9676c828f
0951178d-e533-4055-9912-407e943d059e	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
0951178d-e533-4055-9912-407e943d059e	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
0951178d-e533-4055-9912-407e943d059e	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
0951178d-e533-4055-9912-407e943d059e	cb3f4f15-9071-4117-81b9-0dae44362a8e
0951178d-e533-4055-9912-407e943d059e	f6d780df-6fe3-499f-838c-e4e03e272cfa
0951178d-e533-4055-9912-407e943d059e	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
0951178d-e533-4055-9912-407e943d059e	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
0951178d-e533-4055-9912-407e943d059e	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
0951178d-e533-4055-9912-407e943d059e	3e580006-891e-4f0d-9405-090b326d4801
0951178d-e533-4055-9912-407e943d059e	c148c76a-5ab5-44e0-a624-2474d0ad917e
0951178d-e533-4055-9912-407e943d059e	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
61346708-7028-40dc-aa80-63e8a0e0701b	5e073cc4-d57a-48ed-8265-7fa20ecf6485
61346708-7028-40dc-aa80-63e8a0e0701b	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
61346708-7028-40dc-aa80-63e8a0e0701b	f32143eb-4f97-484c-8b2d-feebe4b945cb
61346708-7028-40dc-aa80-63e8a0e0701b	4fd16c61-b9aa-4e47-b004-11efed9d836e
61346708-7028-40dc-aa80-63e8a0e0701b	5979d873-f135-43e0-817f-a3b69bd44799
61346708-7028-40dc-aa80-63e8a0e0701b	e84f1776-eee3-4252-ba72-9d58b39f8749
61346708-7028-40dc-aa80-63e8a0e0701b	ad3c1798-a0b0-472e-818b-d033e7fdc513
61346708-7028-40dc-aa80-63e8a0e0701b	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
61346708-7028-40dc-aa80-63e8a0e0701b	ee97bac0-7af1-4dfc-b902-93d2900cb19d
61346708-7028-40dc-aa80-63e8a0e0701b	d6ae2b65-debd-4b40-bc36-db5eedb73214
61346708-7028-40dc-aa80-63e8a0e0701b	61bbfac2-438d-490a-899a-ac9ea1b725dc
61346708-7028-40dc-aa80-63e8a0e0701b	0c726c06-92ea-497b-a725-b663a96db909
61346708-7028-40dc-aa80-63e8a0e0701b	8a2a6ab3-f89f-4c3f-9859-958162bee50a
61346708-7028-40dc-aa80-63e8a0e0701b	c913cb4c-f389-481c-a8d9-b2d9676c828f
61346708-7028-40dc-aa80-63e8a0e0701b	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
61346708-7028-40dc-aa80-63e8a0e0701b	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
61346708-7028-40dc-aa80-63e8a0e0701b	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
61346708-7028-40dc-aa80-63e8a0e0701b	cb3f4f15-9071-4117-81b9-0dae44362a8e
61346708-7028-40dc-aa80-63e8a0e0701b	f6d780df-6fe3-499f-838c-e4e03e272cfa
61346708-7028-40dc-aa80-63e8a0e0701b	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
61346708-7028-40dc-aa80-63e8a0e0701b	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
61346708-7028-40dc-aa80-63e8a0e0701b	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
61346708-7028-40dc-aa80-63e8a0e0701b	3e580006-891e-4f0d-9405-090b326d4801
61346708-7028-40dc-aa80-63e8a0e0701b	c148c76a-5ab5-44e0-a624-2474d0ad917e
61346708-7028-40dc-aa80-63e8a0e0701b	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
5d231e6d-984f-4269-82e8-2ddbb9dc4815	5e073cc4-d57a-48ed-8265-7fa20ecf6485
5d231e6d-984f-4269-82e8-2ddbb9dc4815	588cc2a9-8514-4799-a440-741f978e2664
5d231e6d-984f-4269-82e8-2ddbb9dc4815	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
5d231e6d-984f-4269-82e8-2ddbb9dc4815	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
5d231e6d-984f-4269-82e8-2ddbb9dc4815	cb3f4f15-9071-4117-81b9-0dae44362a8e
5d231e6d-984f-4269-82e8-2ddbb9dc4815	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
5d231e6d-984f-4269-82e8-2ddbb9dc4815	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
5d231e6d-984f-4269-82e8-2ddbb9dc4815	004b5ad5-9a51-4eab-bf45-b463c896f617
5d231e6d-984f-4269-82e8-2ddbb9dc4815	1de3b599-d380-4b03-9db6-0b57ca587ab0
5d231e6d-984f-4269-82e8-2ddbb9dc4815	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
5d231e6d-984f-4269-82e8-2ddbb9dc4815	3325d0e4-9594-46d5-9c31-a9263abac0fc
5d231e6d-984f-4269-82e8-2ddbb9dc4815	551f4e9f-bbcd-4488-b332-880ab4ef8a96
5d231e6d-984f-4269-82e8-2ddbb9dc4815	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
5d231e6d-984f-4269-82e8-2ddbb9dc4815	179da078-a1d4-4cb0-a361-ea05a72b5d66
5d231e6d-984f-4269-82e8-2ddbb9dc4815	3e580006-891e-4f0d-9405-090b326d4801
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	5e073cc4-d57a-48ed-8265-7fa20ecf6485
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	588cc2a9-8514-4799-a440-741f978e2664
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	cb3f4f15-9071-4117-81b9-0dae44362a8e
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	004b5ad5-9a51-4eab-bf45-b463c896f617
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	1de3b599-d380-4b03-9db6-0b57ca587ab0
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	3325d0e4-9594-46d5-9c31-a9263abac0fc
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	551f4e9f-bbcd-4488-b332-880ab4ef8a96
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	179da078-a1d4-4cb0-a361-ea05a72b5d66
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	3e580006-891e-4f0d-9405-090b326d4801
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	96d5ff46-ddca-491c-b4f8-b003abb0156d
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	2d3d7169-c033-4ffa-ade7-9381f14af5dd
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	3155363e-e988-4924-bc05-bd486e7e112a
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	fbc2e14a-40ed-47d4-99b4-e197f2662954
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	2b00ed07-ccf8-41c2-9284-022528b93f72
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	cb3f4f15-9071-4117-81b9-0dae44362a8e
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	f6d780df-6fe3-499f-838c-e4e03e272cfa
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	3e580006-891e-4f0d-9405-090b326d4801
4d106962-d7c6-4bc7-a0da-12baabdff2ea	96d5ff46-ddca-491c-b4f8-b003abb0156d
4d106962-d7c6-4bc7-a0da-12baabdff2ea	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
4d106962-d7c6-4bc7-a0da-12baabdff2ea	2d3d7169-c033-4ffa-ade7-9381f14af5dd
4d106962-d7c6-4bc7-a0da-12baabdff2ea	3155363e-e988-4924-bc05-bd486e7e112a
4d106962-d7c6-4bc7-a0da-12baabdff2ea	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
4d106962-d7c6-4bc7-a0da-12baabdff2ea	fbc2e14a-40ed-47d4-99b4-e197f2662954
4d106962-d7c6-4bc7-a0da-12baabdff2ea	2b00ed07-ccf8-41c2-9284-022528b93f72
4d106962-d7c6-4bc7-a0da-12baabdff2ea	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
4d106962-d7c6-4bc7-a0da-12baabdff2ea	cb3f4f15-9071-4117-81b9-0dae44362a8e
4d106962-d7c6-4bc7-a0da-12baabdff2ea	f6d780df-6fe3-499f-838c-e4e03e272cfa
4d106962-d7c6-4bc7-a0da-12baabdff2ea	3e580006-891e-4f0d-9405-090b326d4801
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	5e073cc4-d57a-48ed-8265-7fa20ecf6485
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	588cc2a9-8514-4799-a440-741f978e2664
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	96d5ff46-ddca-491c-b4f8-b003abb0156d
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	2d3d7169-c033-4ffa-ade7-9381f14af5dd
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	3155363e-e988-4924-bc05-bd486e7e112a
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	fbc2e14a-40ed-47d4-99b4-e197f2662954
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	2b00ed07-ccf8-41c2-9284-022528b93f72
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	cb3f4f15-9071-4117-81b9-0dae44362a8e
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	f6d780df-6fe3-499f-838c-e4e03e272cfa
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	3e580006-891e-4f0d-9405-090b326d4801
d6b96737-2121-4171-9d52-cee3b3792ffe	5e073cc4-d57a-48ed-8265-7fa20ecf6485
d6b96737-2121-4171-9d52-cee3b3792ffe	588cc2a9-8514-4799-a440-741f978e2664
d6b96737-2121-4171-9d52-cee3b3792ffe	96d5ff46-ddca-491c-b4f8-b003abb0156d
d6b96737-2121-4171-9d52-cee3b3792ffe	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
d6b96737-2121-4171-9d52-cee3b3792ffe	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
d6b96737-2121-4171-9d52-cee3b3792ffe	2d3d7169-c033-4ffa-ade7-9381f14af5dd
d6b96737-2121-4171-9d52-cee3b3792ffe	3155363e-e988-4924-bc05-bd486e7e112a
d6b96737-2121-4171-9d52-cee3b3792ffe	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
d6b96737-2121-4171-9d52-cee3b3792ffe	fbc2e14a-40ed-47d4-99b4-e197f2662954
d6b96737-2121-4171-9d52-cee3b3792ffe	2b00ed07-ccf8-41c2-9284-022528b93f72
d6b96737-2121-4171-9d52-cee3b3792ffe	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
d6b96737-2121-4171-9d52-cee3b3792ffe	cb3f4f15-9071-4117-81b9-0dae44362a8e
d6b96737-2121-4171-9d52-cee3b3792ffe	f6d780df-6fe3-499f-838c-e4e03e272cfa
d6b96737-2121-4171-9d52-cee3b3792ffe	3e580006-891e-4f0d-9405-090b326d4801
8f782415-9c62-4acf-a47b-25b327a07601	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
8f782415-9c62-4acf-a47b-25b327a07601	3588e17a-b2ad-42ef-8275-ac0fc1165376
8f782415-9c62-4acf-a47b-25b327a07601	63f6854e-a145-4ab5-b9fa-d4a883fb1ea2
8f782415-9c62-4acf-a47b-25b327a07601	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
8f782415-9c62-4acf-a47b-25b327a07601	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
8f782415-9c62-4acf-a47b-25b327a07601	e58b78d5-5c4f-438c-8990-fa41a3aecf32
8f782415-9c62-4acf-a47b-25b327a07601	cb3f4f15-9071-4117-81b9-0dae44362a8e
8f782415-9c62-4acf-a47b-25b327a07601	d1e6588a-2827-49ab-99b7-fb293dd74ec4
8f782415-9c62-4acf-a47b-25b327a07601	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
8f782415-9c62-4acf-a47b-25b327a07601	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
8f782415-9c62-4acf-a47b-25b327a07601	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
8f782415-9c62-4acf-a47b-25b327a07601	f6d780df-6fe3-499f-838c-e4e03e272cfa
8f782415-9c62-4acf-a47b-25b327a07601	5da88a9e-1666-451d-9ebe-b0088ec04bd3
8f782415-9c62-4acf-a47b-25b327a07601	685c8601-7a6e-415e-b3ee-44ca89042d78
8f782415-9c62-4acf-a47b-25b327a07601	038f8cb8-d372-466d-99ec-54ebdf906387
8f782415-9c62-4acf-a47b-25b327a07601	e29f6141-5fa9-4f9b-84b4-12bfbab4d66b
8f782415-9c62-4acf-a47b-25b327a07601	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
8f782415-9c62-4acf-a47b-25b327a07601	ecb207b2-d893-438a-ac25-620f265ba09b
8f782415-9c62-4acf-a47b-25b327a07601	7d262efb-d4d6-4e23-a457-aa373b0378e6
8f782415-9c62-4acf-a47b-25b327a07601	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
8f782415-9c62-4acf-a47b-25b327a07601	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
8f782415-9c62-4acf-a47b-25b327a07601	1ee805a1-36f1-4c81-b097-8ad3e1e04498
8f782415-9c62-4acf-a47b-25b327a07601	5979d873-f135-43e0-817f-a3b69bd44799
8f782415-9c62-4acf-a47b-25b327a07601	2d3d7169-c033-4ffa-ade7-9381f14af5dd
8f782415-9c62-4acf-a47b-25b327a07601	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
8f782415-9c62-4acf-a47b-25b327a07601	c9507013-2538-4df7-be72-26675e8bdf5a
8f782415-9c62-4acf-a47b-25b327a07601	48abc724-9328-4099-90e9-a9e461470768
8f782415-9c62-4acf-a47b-25b327a07601	24b25c48-6f65-439d-ab07-f326c8d3ab29
8f782415-9c62-4acf-a47b-25b327a07601	179da078-a1d4-4cb0-a361-ea05a72b5d66
8f782415-9c62-4acf-a47b-25b327a07601	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
8f782415-9c62-4acf-a47b-25b327a07601	0fb3510a-8ab2-479f-bf7d-9be7931a25e3
8f782415-9c62-4acf-a47b-25b327a07601	16e146e0-9329-40d0-aa3f-b77cf01cc169
8f782415-9c62-4acf-a47b-25b327a07601	4e16ad27-e95b-4e5f-9012-67d66922a729
8f782415-9c62-4acf-a47b-25b327a07601	0cca9c39-a2eb-445c-927d-6a3a95f7d47c
8f782415-9c62-4acf-a47b-25b327a07601	41c22292-98af-4130-96ad-8ce659c09ba1
8f782415-9c62-4acf-a47b-25b327a07601	61bbfac2-438d-490a-899a-ac9ea1b725dc
8f782415-9c62-4acf-a47b-25b327a07601	054e676c-a5c5-42f7-92f7-71da6934e2e4
8f782415-9c62-4acf-a47b-25b327a07601	004b5ad5-9a51-4eab-bf45-b463c896f617
8f782415-9c62-4acf-a47b-25b327a07601	d579a705-2fe8-4324-af0e-7900eea91e3f
8f782415-9c62-4acf-a47b-25b327a07601	b7fb8af9-1d6d-4238-b0b7-fa649df7aafd
8f782415-9c62-4acf-a47b-25b327a07601	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
8f782415-9c62-4acf-a47b-25b327a07601	d88664ab-7f12-4e63-bbad-19702b3e0c78
8f782415-9c62-4acf-a47b-25b327a07601	e48fbbf7-b415-4210-b07f-a894e051c8ba
8f782415-9c62-4acf-a47b-25b327a07601	c148c76a-5ab5-44e0-a624-2474d0ad917e
8f782415-9c62-4acf-a47b-25b327a07601	3408793d-ab33-48e5-8c9b-8e5b6a437e08
8f782415-9c62-4acf-a47b-25b327a07601	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
8f782415-9c62-4acf-a47b-25b327a07601	a310e89f-ea52-4926-bdc2-f39baa6e805e
8f782415-9c62-4acf-a47b-25b327a07601	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
8f782415-9c62-4acf-a47b-25b327a07601	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
8f782415-9c62-4acf-a47b-25b327a07601	3155363e-e988-4924-bc05-bd486e7e112a
8f782415-9c62-4acf-a47b-25b327a07601	2b00ed07-ccf8-41c2-9284-022528b93f72
8f782415-9c62-4acf-a47b-25b327a07601	1de3b599-d380-4b03-9db6-0b57ca587ab0
8f782415-9c62-4acf-a47b-25b327a07601	3325d0e4-9594-46d5-9c31-a9263abac0fc
8f782415-9c62-4acf-a47b-25b327a07601	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
8f782415-9c62-4acf-a47b-25b327a07601	df34140e-43ba-4d6a-a252-e10c6d3a25bf
8f782415-9c62-4acf-a47b-25b327a07601	ad3c1798-a0b0-472e-818b-d033e7fdc513
8f782415-9c62-4acf-a47b-25b327a07601	ee97bac0-7af1-4dfc-b902-93d2900cb19d
8f782415-9c62-4acf-a47b-25b327a07601	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
8f782415-9c62-4acf-a47b-25b327a07601	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
8f782415-9c62-4acf-a47b-25b327a07601	fe7bc175-9f89-4af8-830c-2a0fc792438f
8f782415-9c62-4acf-a47b-25b327a07601	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
8f782415-9c62-4acf-a47b-25b327a07601	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
8f782415-9c62-4acf-a47b-25b327a07601	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
8f782415-9c62-4acf-a47b-25b327a07601	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
8f782415-9c62-4acf-a47b-25b327a07601	06dad4ad-5349-445d-bf25-95dfae174856
8f782415-9c62-4acf-a47b-25b327a07601	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
8f782415-9c62-4acf-a47b-25b327a07601	81e401c2-addf-4c23-bec8-d75c16f0300e
8f782415-9c62-4acf-a47b-25b327a07601	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
8f782415-9c62-4acf-a47b-25b327a07601	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
8f782415-9c62-4acf-a47b-25b327a07601	47fe15ab-76e4-44ff-944c-667609bbfc4a
8f782415-9c62-4acf-a47b-25b327a07601	79a0144d-290f-493e-8939-fe28757a47ff
8f782415-9c62-4acf-a47b-25b327a07601	72753be0-5af1-4b61-baac-66a6dfee8ef5
8f782415-9c62-4acf-a47b-25b327a07601	588cc2a9-8514-4799-a440-741f978e2664
8f782415-9c62-4acf-a47b-25b327a07601	551f4e9f-bbcd-4488-b332-880ab4ef8a96
8f782415-9c62-4acf-a47b-25b327a07601	6b52df6a-f250-450f-93aa-47ee30c453fe
8f782415-9c62-4acf-a47b-25b327a07601	8a2a6ab3-f89f-4c3f-9859-958162bee50a
8f782415-9c62-4acf-a47b-25b327a07601	1ceef10b-b97c-416e-a32e-2ee68c120f07
8f782415-9c62-4acf-a47b-25b327a07601	e4153411-e5de-4946-b489-7818b91a4833
8f782415-9c62-4acf-a47b-25b327a07601	d836900f-8d4d-4bba-af92-7f7ed137ac1f
8f782415-9c62-4acf-a47b-25b327a07601	c25f3cca-f4b1-4d50-8224-5876a3f3f417
8f782415-9c62-4acf-a47b-25b327a07601	fbc2e14a-40ed-47d4-99b4-e197f2662954
8f782415-9c62-4acf-a47b-25b327a07601	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
8f782415-9c62-4acf-a47b-25b327a07601	dae66dbb-8b49-4966-819b-71099a15a822
8f782415-9c62-4acf-a47b-25b327a07601	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
8f782415-9c62-4acf-a47b-25b327a07601	77980af3-e142-452d-a4a9-528ed079f68a
8f782415-9c62-4acf-a47b-25b327a07601	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
8f782415-9c62-4acf-a47b-25b327a07601	5e073cc4-d57a-48ed-8265-7fa20ecf6485
8f782415-9c62-4acf-a47b-25b327a07601	e84f1776-eee3-4252-ba72-9d58b39f8749
8f782415-9c62-4acf-a47b-25b327a07601	0097851f-fb73-49b2-a930-592b200fdba2
8f782415-9c62-4acf-a47b-25b327a07601	f32143eb-4f97-484c-8b2d-feebe4b945cb
8f782415-9c62-4acf-a47b-25b327a07601	139aa185-cd60-444c-86a5-02e6d7f80279
8f782415-9c62-4acf-a47b-25b327a07601	74b7be15-27cc-4529-9320-1a942877c689
8f782415-9c62-4acf-a47b-25b327a07601	1bf77537-d7b3-4360-b889-16bdfe960fe3
8f782415-9c62-4acf-a47b-25b327a07601	3144113e-2e51-4ed5-90ed-ca25171fd7e8
8f782415-9c62-4acf-a47b-25b327a07601	b4088e06-6d44-4ea1-b96e-2104fdc79a28
8f782415-9c62-4acf-a47b-25b327a07601	2776dad6-e862-46df-a753-4d3ff14ac35f
8f782415-9c62-4acf-a47b-25b327a07601	61ef951f-0490-4445-a48f-02d080c97b11
8f782415-9c62-4acf-a47b-25b327a07601	3e580006-891e-4f0d-9405-090b326d4801
8f782415-9c62-4acf-a47b-25b327a07601	e266f3a4-7752-4f19-a2b5-bdac839e8364
8f782415-9c62-4acf-a47b-25b327a07601	4fd16c61-b9aa-4e47-b004-11efed9d836e
8f782415-9c62-4acf-a47b-25b327a07601	03a647f9-4276-4ac0-815e-fc1589b4d3d5
8f782415-9c62-4acf-a47b-25b327a07601	1efc9648-dca7-4f90-8247-84b8da8b0818
8f782415-9c62-4acf-a47b-25b327a07601	3a348e84-ac5e-4431-8d4f-680df392e7a1
8f782415-9c62-4acf-a47b-25b327a07601	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
8f782415-9c62-4acf-a47b-25b327a07601	56b59e4a-df4e-4506-964f-827d4c903ad2
8f782415-9c62-4acf-a47b-25b327a07601	a876a63a-8504-451f-9f53-80e6c5354d5f
8f782415-9c62-4acf-a47b-25b327a07601	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
8f782415-9c62-4acf-a47b-25b327a07601	9cbff8b5-d9c9-4d00-ac43-c97edd405e7b
8f782415-9c62-4acf-a47b-25b327a07601	0c726c06-92ea-497b-a725-b663a96db909
8f782415-9c62-4acf-a47b-25b327a07601	cf20f346-8235-450f-892a-57e1491f7658
8f782415-9c62-4acf-a47b-25b327a07601	9cc8ce3f-5570-4587-be2f-0ac41261139f
8f782415-9c62-4acf-a47b-25b327a07601	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
8f782415-9c62-4acf-a47b-25b327a07601	575c6f77-4278-41ed-adcd-08d668fa14af
8f782415-9c62-4acf-a47b-25b327a07601	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
8f782415-9c62-4acf-a47b-25b327a07601	96d5ff46-ddca-491c-b4f8-b003abb0156d
8f782415-9c62-4acf-a47b-25b327a07601	1cebcc14-726d-447b-bba1-bf6b842d4915
8f782415-9c62-4acf-a47b-25b327a07601	3b8b1665-cd61-4205-83a7-64136e4082ed
8f782415-9c62-4acf-a47b-25b327a07601	c95e0d59-204f-4cf1-ba6f-2db866c35099
8f782415-9c62-4acf-a47b-25b327a07601	36875c72-121c-45c1-b3bf-98a2ca977c9c
8f782415-9c62-4acf-a47b-25b327a07601	bcc041bb-71f6-4296-a4b6-cef85b1122c9
8f782415-9c62-4acf-a47b-25b327a07601	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
8f782415-9c62-4acf-a47b-25b327a07601	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
8f782415-9c62-4acf-a47b-25b327a07601	9b626855-d400-4b88-9b60-47758c79d753
8f782415-9c62-4acf-a47b-25b327a07601	d6ae2b65-debd-4b40-bc36-db5eedb73214
8f782415-9c62-4acf-a47b-25b327a07601	c913cb4c-f389-481c-a8d9-b2d9676c828f
8f782415-9c62-4acf-a47b-25b327a07601	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
8f782415-9c62-4acf-a47b-25b327a07601	a444c35b-f013-4226-a235-b4175924088b
8f782415-9c62-4acf-a47b-25b327a07601	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
db936cdc-98a9-4f7f-ad96-20d8c620ef00	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
5ead782a-3c12-45e1-9169-e1d7b61cf128	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
5ead782a-3c12-45e1-9169-e1d7b61cf128	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
77f7b59f-36cc-4532-a4e1-0fea878069cc	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
77f7b59f-36cc-4532-a4e1-0fea878069cc	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
8edf598a-08e2-4909-8785-de7ccca710ae	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
8edf598a-08e2-4909-8785-de7ccca710ae	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
8f782415-9c62-4acf-a47b-25b327a07601	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
8f782415-9c62-4acf-a47b-25b327a07601	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	165fb573-b2a5-4565-a679-ac68d89a559d
5ead782a-3c12-45e1-9169-e1d7b61cf128	165fb573-b2a5-4565-a679-ac68d89a559d
8f782415-9c62-4acf-a47b-25b327a07601	165fb573-b2a5-4565-a679-ac68d89a559d
334c2430-ab3e-4e82-b052-d85fee8e1e69	054e676c-a5c5-42f7-92f7-71da6934e2e4
334c2430-ab3e-4e82-b052-d85fee8e1e69	6b52df6a-f250-450f-93aa-47ee30c453fe
ec7d618a-b841-47bc-8e46-d9de65d1f652	054e676c-a5c5-42f7-92f7-71da6934e2e4
ec7d618a-b841-47bc-8e46-d9de65d1f652	6b52df6a-f250-450f-93aa-47ee30c453fe
9d574856-421a-49ad-abce-151ed4988d7e	054e676c-a5c5-42f7-92f7-71da6934e2e4
9d574856-421a-49ad-abce-151ed4988d7e	6b52df6a-f250-450f-93aa-47ee30c453fe
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	054e676c-a5c5-42f7-92f7-71da6934e2e4
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	6b52df6a-f250-450f-93aa-47ee30c453fe
334c2430-ab3e-4e82-b052-d85fee8e1e69	9b626855-d400-4b88-9b60-47758c79d753
334c2430-ab3e-4e82-b052-d85fee8e1e69	139aa185-cd60-444c-86a5-02e6d7f80279
334c2430-ab3e-4e82-b052-d85fee8e1e69	36875c72-121c-45c1-b3bf-98a2ca977c9c
334c2430-ab3e-4e82-b052-d85fee8e1e69	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
334c2430-ab3e-4e82-b052-d85fee8e1e69	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
ec7d618a-b841-47bc-8e46-d9de65d1f652	9b626855-d400-4b88-9b60-47758c79d753
ec7d618a-b841-47bc-8e46-d9de65d1f652	139aa185-cd60-444c-86a5-02e6d7f80279
ec7d618a-b841-47bc-8e46-d9de65d1f652	36875c72-121c-45c1-b3bf-98a2ca977c9c
ec7d618a-b841-47bc-8e46-d9de65d1f652	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
ec7d618a-b841-47bc-8e46-d9de65d1f652	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
9d574856-421a-49ad-abce-151ed4988d7e	9b626855-d400-4b88-9b60-47758c79d753
9d574856-421a-49ad-abce-151ed4988d7e	139aa185-cd60-444c-86a5-02e6d7f80279
9d574856-421a-49ad-abce-151ed4988d7e	36875c72-121c-45c1-b3bf-98a2ca977c9c
9d574856-421a-49ad-abce-151ed4988d7e	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
9d574856-421a-49ad-abce-151ed4988d7e	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	9b626855-d400-4b88-9b60-47758c79d753
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	139aa185-cd60-444c-86a5-02e6d7f80279
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	36875c72-121c-45c1-b3bf-98a2ca977c9c
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
334c2430-ab3e-4e82-b052-d85fee8e1e69	3a348e84-ac5e-4431-8d4f-680df392e7a1
ec7d618a-b841-47bc-8e46-d9de65d1f652	3a348e84-ac5e-4431-8d4f-680df392e7a1
9d574856-421a-49ad-abce-151ed4988d7e	3a348e84-ac5e-4431-8d4f-680df392e7a1
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	3a348e84-ac5e-4431-8d4f-680df392e7a1
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b8171385-cf4e-4b04-abee-cdaec1a68c6c
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b8171385-cf4e-4b04-abee-cdaec1a68c6c
db936cdc-98a9-4f7f-ad96-20d8c620ef00	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
db936cdc-98a9-4f7f-ad96-20d8c620ef00	b8171385-cf4e-4b04-abee-cdaec1a68c6c
5ead782a-3c12-45e1-9169-e1d7b61cf128	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
5ead782a-3c12-45e1-9169-e1d7b61cf128	b8171385-cf4e-4b04-abee-cdaec1a68c6c
77f7b59f-36cc-4532-a4e1-0fea878069cc	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
77f7b59f-36cc-4532-a4e1-0fea878069cc	b8171385-cf4e-4b04-abee-cdaec1a68c6c
8edf598a-08e2-4909-8785-de7ccca710ae	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
8edf598a-08e2-4909-8785-de7ccca710ae	b8171385-cf4e-4b04-abee-cdaec1a68c6c
8f782415-9c62-4acf-a47b-25b327a07601	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
8f782415-9c62-4acf-a47b-25b327a07601	b8171385-cf4e-4b04-abee-cdaec1a68c6c
a8072f1b-93a4-4721-b6ce-679b0c716e6c	508ec53c-a46f-40d6-85cf-e5bd382b49ac
e65a6403-f86d-4204-a628-e09f6fb6f0a5	508ec53c-a46f-40d6-85cf-e5bd382b49ac
db936cdc-98a9-4f7f-ad96-20d8c620ef00	508ec53c-a46f-40d6-85cf-e5bd382b49ac
5ead782a-3c12-45e1-9169-e1d7b61cf128	508ec53c-a46f-40d6-85cf-e5bd382b49ac
77f7b59f-36cc-4532-a4e1-0fea878069cc	508ec53c-a46f-40d6-85cf-e5bd382b49ac
8edf598a-08e2-4909-8785-de7ccca710ae	508ec53c-a46f-40d6-85cf-e5bd382b49ac
8f782415-9c62-4acf-a47b-25b327a07601	508ec53c-a46f-40d6-85cf-e5bd382b49ac
a8072f1b-93a4-4721-b6ce-679b0c716e6c	481657ee-01a2-42f8-a2d1-7aed4a17d389
e65a6403-f86d-4204-a628-e09f6fb6f0a5	481657ee-01a2-42f8-a2d1-7aed4a17d389
db936cdc-98a9-4f7f-ad96-20d8c620ef00	481657ee-01a2-42f8-a2d1-7aed4a17d389
5ead782a-3c12-45e1-9169-e1d7b61cf128	481657ee-01a2-42f8-a2d1-7aed4a17d389
77f7b59f-36cc-4532-a4e1-0fea878069cc	481657ee-01a2-42f8-a2d1-7aed4a17d389
8edf598a-08e2-4909-8785-de7ccca710ae	481657ee-01a2-42f8-a2d1-7aed4a17d389
8f782415-9c62-4acf-a47b-25b327a07601	481657ee-01a2-42f8-a2d1-7aed4a17d389
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1845c509-6504-432d-8715-70af97451dd8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1845c509-6504-432d-8715-70af97451dd8
db936cdc-98a9-4f7f-ad96-20d8c620ef00	1845c509-6504-432d-8715-70af97451dd8
5ead782a-3c12-45e1-9169-e1d7b61cf128	1845c509-6504-432d-8715-70af97451dd8
77f7b59f-36cc-4532-a4e1-0fea878069cc	1845c509-6504-432d-8715-70af97451dd8
8edf598a-08e2-4909-8785-de7ccca710ae	1845c509-6504-432d-8715-70af97451dd8
8f782415-9c62-4acf-a47b-25b327a07601	1845c509-6504-432d-8715-70af97451dd8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e58a399b-ee49-4c61-9a2d-9c2457009e43
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e58a399b-ee49-4c61-9a2d-9c2457009e43
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e58a399b-ee49-4c61-9a2d-9c2457009e43
5ead782a-3c12-45e1-9169-e1d7b61cf128	e58a399b-ee49-4c61-9a2d-9c2457009e43
77f7b59f-36cc-4532-a4e1-0fea878069cc	e58a399b-ee49-4c61-9a2d-9c2457009e43
8edf598a-08e2-4909-8785-de7ccca710ae	e58a399b-ee49-4c61-9a2d-9c2457009e43
8f782415-9c62-4acf-a47b-25b327a07601	e58a399b-ee49-4c61-9a2d-9c2457009e43
a8072f1b-93a4-4721-b6ce-679b0c716e6c	ebf16c77-aa7e-4f46-82f4-66880cc21860
e65a6403-f86d-4204-a628-e09f6fb6f0a5	ebf16c77-aa7e-4f46-82f4-66880cc21860
db936cdc-98a9-4f7f-ad96-20d8c620ef00	ebf16c77-aa7e-4f46-82f4-66880cc21860
5ead782a-3c12-45e1-9169-e1d7b61cf128	ebf16c77-aa7e-4f46-82f4-66880cc21860
77f7b59f-36cc-4532-a4e1-0fea878069cc	ebf16c77-aa7e-4f46-82f4-66880cc21860
8edf598a-08e2-4909-8785-de7ccca710ae	ebf16c77-aa7e-4f46-82f4-66880cc21860
8f782415-9c62-4acf-a47b-25b327a07601	ebf16c77-aa7e-4f46-82f4-66880cc21860
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b2c39738-79bc-4109-a45d-cc908acc2811
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b2c39738-79bc-4109-a45d-cc908acc2811
db936cdc-98a9-4f7f-ad96-20d8c620ef00	b2c39738-79bc-4109-a45d-cc908acc2811
5ead782a-3c12-45e1-9169-e1d7b61cf128	b2c39738-79bc-4109-a45d-cc908acc2811
77f7b59f-36cc-4532-a4e1-0fea878069cc	b2c39738-79bc-4109-a45d-cc908acc2811
8edf598a-08e2-4909-8785-de7ccca710ae	b2c39738-79bc-4109-a45d-cc908acc2811
8f782415-9c62-4acf-a47b-25b327a07601	b2c39738-79bc-4109-a45d-cc908acc2811
a8072f1b-93a4-4721-b6ce-679b0c716e6c	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
e65a6403-f86d-4204-a628-e09f6fb6f0a5	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
db936cdc-98a9-4f7f-ad96-20d8c620ef00	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
5ead782a-3c12-45e1-9169-e1d7b61cf128	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
77f7b59f-36cc-4532-a4e1-0fea878069cc	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
8edf598a-08e2-4909-8785-de7ccca710ae	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
8f782415-9c62-4acf-a47b-25b327a07601	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
a8072f1b-93a4-4721-b6ce-679b0c716e6c	cc9a2425-54d6-4d6f-88d9-1703a1d36132
e65a6403-f86d-4204-a628-e09f6fb6f0a5	cc9a2425-54d6-4d6f-88d9-1703a1d36132
db936cdc-98a9-4f7f-ad96-20d8c620ef00	cc9a2425-54d6-4d6f-88d9-1703a1d36132
5ead782a-3c12-45e1-9169-e1d7b61cf128	cc9a2425-54d6-4d6f-88d9-1703a1d36132
77f7b59f-36cc-4532-a4e1-0fea878069cc	cc9a2425-54d6-4d6f-88d9-1703a1d36132
8edf598a-08e2-4909-8785-de7ccca710ae	cc9a2425-54d6-4d6f-88d9-1703a1d36132
8f782415-9c62-4acf-a47b-25b327a07601	cc9a2425-54d6-4d6f-88d9-1703a1d36132
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4906b6c8-442c-4677-b8c2-62efca9b205d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4906b6c8-442c-4677-b8c2-62efca9b205d
db936cdc-98a9-4f7f-ad96-20d8c620ef00	4906b6c8-442c-4677-b8c2-62efca9b205d
5ead782a-3c12-45e1-9169-e1d7b61cf128	4906b6c8-442c-4677-b8c2-62efca9b205d
77f7b59f-36cc-4532-a4e1-0fea878069cc	4906b6c8-442c-4677-b8c2-62efca9b205d
8edf598a-08e2-4909-8785-de7ccca710ae	4906b6c8-442c-4677-b8c2-62efca9b205d
8f782415-9c62-4acf-a47b-25b327a07601	4906b6c8-442c-4677-b8c2-62efca9b205d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e8047f99-0fb9-4e01-b4fd-0799fae7919e
a8072f1b-93a4-4721-b6ce-679b0c716e6c	c46735b8-858a-407e-b658-5650e3e9f1cf
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e8047f99-0fb9-4e01-b4fd-0799fae7919e
e65a6403-f86d-4204-a628-e09f6fb6f0a5	c46735b8-858a-407e-b658-5650e3e9f1cf
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e8047f99-0fb9-4e01-b4fd-0799fae7919e
db936cdc-98a9-4f7f-ad96-20d8c620ef00	c46735b8-858a-407e-b658-5650e3e9f1cf
5ead782a-3c12-45e1-9169-e1d7b61cf128	e8047f99-0fb9-4e01-b4fd-0799fae7919e
5ead782a-3c12-45e1-9169-e1d7b61cf128	c46735b8-858a-407e-b658-5650e3e9f1cf
77f7b59f-36cc-4532-a4e1-0fea878069cc	e8047f99-0fb9-4e01-b4fd-0799fae7919e
77f7b59f-36cc-4532-a4e1-0fea878069cc	c46735b8-858a-407e-b658-5650e3e9f1cf
8edf598a-08e2-4909-8785-de7ccca710ae	e8047f99-0fb9-4e01-b4fd-0799fae7919e
8edf598a-08e2-4909-8785-de7ccca710ae	c46735b8-858a-407e-b658-5650e3e9f1cf
8f782415-9c62-4acf-a47b-25b327a07601	e8047f99-0fb9-4e01-b4fd-0799fae7919e
8f782415-9c62-4acf-a47b-25b327a07601	c46735b8-858a-407e-b658-5650e3e9f1cf
a8072f1b-93a4-4721-b6ce-679b0c716e6c	aeaffec2-0a45-444b-8f8c-cbbbb25489e1
5ead782a-3c12-45e1-9169-e1d7b61cf128	aeaffec2-0a45-444b-8f8c-cbbbb25489e1
8f782415-9c62-4acf-a47b-25b327a07601	aeaffec2-0a45-444b-8f8c-cbbbb25489e1
a8072f1b-93a4-4721-b6ce-679b0c716e6c	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
e65a6403-f86d-4204-a628-e09f6fb6f0a5	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
db936cdc-98a9-4f7f-ad96-20d8c620ef00	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
5ead782a-3c12-45e1-9169-e1d7b61cf128	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
77f7b59f-36cc-4532-a4e1-0fea878069cc	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
8edf598a-08e2-4909-8785-de7ccca710ae	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
8f782415-9c62-4acf-a47b-25b327a07601	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1795a3f7-0ae6-433b-8084-ec469beb8464
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1795a3f7-0ae6-433b-8084-ec469beb8464
db936cdc-98a9-4f7f-ad96-20d8c620ef00	1795a3f7-0ae6-433b-8084-ec469beb8464
5ead782a-3c12-45e1-9169-e1d7b61cf128	1795a3f7-0ae6-433b-8084-ec469beb8464
77f7b59f-36cc-4532-a4e1-0fea878069cc	1795a3f7-0ae6-433b-8084-ec469beb8464
8edf598a-08e2-4909-8785-de7ccca710ae	1795a3f7-0ae6-433b-8084-ec469beb8464
8f782415-9c62-4acf-a47b-25b327a07601	1795a3f7-0ae6-433b-8084-ec469beb8464
a8072f1b-93a4-4721-b6ce-679b0c716e6c	06034d66-0573-417e-81f5-75a32f629ca6
e65a6403-f86d-4204-a628-e09f6fb6f0a5	06034d66-0573-417e-81f5-75a32f629ca6
db936cdc-98a9-4f7f-ad96-20d8c620ef00	06034d66-0573-417e-81f5-75a32f629ca6
5ead782a-3c12-45e1-9169-e1d7b61cf128	06034d66-0573-417e-81f5-75a32f629ca6
77f7b59f-36cc-4532-a4e1-0fea878069cc	06034d66-0573-417e-81f5-75a32f629ca6
8edf598a-08e2-4909-8785-de7ccca710ae	06034d66-0573-417e-81f5-75a32f629ca6
8f782415-9c62-4acf-a47b-25b327a07601	06034d66-0573-417e-81f5-75a32f629ca6
a8072f1b-93a4-4721-b6ce-679b0c716e6c	0c232ed6-f06b-475c-8fc4-ea764ac94198
e65a6403-f86d-4204-a628-e09f6fb6f0a5	0c232ed6-f06b-475c-8fc4-ea764ac94198
db936cdc-98a9-4f7f-ad96-20d8c620ef00	0c232ed6-f06b-475c-8fc4-ea764ac94198
5ead782a-3c12-45e1-9169-e1d7b61cf128	0c232ed6-f06b-475c-8fc4-ea764ac94198
77f7b59f-36cc-4532-a4e1-0fea878069cc	0c232ed6-f06b-475c-8fc4-ea764ac94198
8edf598a-08e2-4909-8785-de7ccca710ae	0c232ed6-f06b-475c-8fc4-ea764ac94198
8f782415-9c62-4acf-a47b-25b327a07601	0c232ed6-f06b-475c-8fc4-ea764ac94198
a8072f1b-93a4-4721-b6ce-679b0c716e6c	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
db936cdc-98a9-4f7f-ad96-20d8c620ef00	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
5ead782a-3c12-45e1-9169-e1d7b61cf128	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
77f7b59f-36cc-4532-a4e1-0fea878069cc	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
8edf598a-08e2-4909-8785-de7ccca710ae	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
8f782415-9c62-4acf-a47b-25b327a07601	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
e65a6403-f86d-4204-a628-e09f6fb6f0a5	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
db936cdc-98a9-4f7f-ad96-20d8c620ef00	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
5ead782a-3c12-45e1-9169-e1d7b61cf128	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
77f7b59f-36cc-4532-a4e1-0fea878069cc	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
8edf598a-08e2-4909-8785-de7ccca710ae	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
8f782415-9c62-4acf-a47b-25b327a07601	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
a8072f1b-93a4-4721-b6ce-679b0c716e6c	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
e65a6403-f86d-4204-a628-e09f6fb6f0a5	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
db936cdc-98a9-4f7f-ad96-20d8c620ef00	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
5ead782a-3c12-45e1-9169-e1d7b61cf128	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
77f7b59f-36cc-4532-a4e1-0fea878069cc	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
8edf598a-08e2-4909-8785-de7ccca710ae	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
8f782415-9c62-4acf-a47b-25b327a07601	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
a8072f1b-93a4-4721-b6ce-679b0c716e6c	44401ef6-63ea-4062-90f5-0ee787ec99db
e65a6403-f86d-4204-a628-e09f6fb6f0a5	44401ef6-63ea-4062-90f5-0ee787ec99db
db936cdc-98a9-4f7f-ad96-20d8c620ef00	44401ef6-63ea-4062-90f5-0ee787ec99db
5ead782a-3c12-45e1-9169-e1d7b61cf128	44401ef6-63ea-4062-90f5-0ee787ec99db
77f7b59f-36cc-4532-a4e1-0fea878069cc	44401ef6-63ea-4062-90f5-0ee787ec99db
8edf598a-08e2-4909-8785-de7ccca710ae	44401ef6-63ea-4062-90f5-0ee787ec99db
8f782415-9c62-4acf-a47b-25b327a07601	44401ef6-63ea-4062-90f5-0ee787ec99db
a8072f1b-93a4-4721-b6ce-679b0c716e6c	40ae9887-69e6-4d1e-a6b5-db60d72c2734
e65a6403-f86d-4204-a628-e09f6fb6f0a5	40ae9887-69e6-4d1e-a6b5-db60d72c2734
db936cdc-98a9-4f7f-ad96-20d8c620ef00	40ae9887-69e6-4d1e-a6b5-db60d72c2734
5ead782a-3c12-45e1-9169-e1d7b61cf128	40ae9887-69e6-4d1e-a6b5-db60d72c2734
77f7b59f-36cc-4532-a4e1-0fea878069cc	40ae9887-69e6-4d1e-a6b5-db60d72c2734
8edf598a-08e2-4909-8785-de7ccca710ae	40ae9887-69e6-4d1e-a6b5-db60d72c2734
8f782415-9c62-4acf-a47b-25b327a07601	40ae9887-69e6-4d1e-a6b5-db60d72c2734
db936cdc-98a9-4f7f-ad96-20d8c620ef00	9b626855-d400-4b88-9b60-47758c79d753
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	9b626855-d400-4b88-9b60-47758c79d753
8edf598a-08e2-4909-8785-de7ccca710ae	9b626855-d400-4b88-9b60-47758c79d753
9b49985c-6265-427d-9427-63f1cac74097	9b626855-d400-4b88-9b60-47758c79d753
db936cdc-98a9-4f7f-ad96-20d8c620ef00	139aa185-cd60-444c-86a5-02e6d7f80279
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	139aa185-cd60-444c-86a5-02e6d7f80279
8edf598a-08e2-4909-8785-de7ccca710ae	139aa185-cd60-444c-86a5-02e6d7f80279
9b49985c-6265-427d-9427-63f1cac74097	139aa185-cd60-444c-86a5-02e6d7f80279
e65a6403-f86d-4204-a628-e09f6fb6f0a5	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
77f7b59f-36cc-4532-a4e1-0fea878069cc	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
8edf598a-08e2-4909-8785-de7ccca710ae	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
9b49985c-6265-427d-9427-63f1cac74097	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	546bed54-fd94-4083-b07a-e4aebc330af8
e65a6403-f86d-4204-a628-e09f6fb6f0a5	546bed54-fd94-4083-b07a-e4aebc330af8
db936cdc-98a9-4f7f-ad96-20d8c620ef00	546bed54-fd94-4083-b07a-e4aebc330af8
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	546bed54-fd94-4083-b07a-e4aebc330af8
5ead782a-3c12-45e1-9169-e1d7b61cf128	546bed54-fd94-4083-b07a-e4aebc330af8
77f7b59f-36cc-4532-a4e1-0fea878069cc	546bed54-fd94-4083-b07a-e4aebc330af8
8edf598a-08e2-4909-8785-de7ccca710ae	546bed54-fd94-4083-b07a-e4aebc330af8
9b49985c-6265-427d-9427-63f1cac74097	546bed54-fd94-4083-b07a-e4aebc330af8
8f782415-9c62-4acf-a47b-25b327a07601	546bed54-fd94-4083-b07a-e4aebc330af8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	1787210e-425a-4be2-8eca-c495d7b88216
e65a6403-f86d-4204-a628-e09f6fb6f0a5	1787210e-425a-4be2-8eca-c495d7b88216
db936cdc-98a9-4f7f-ad96-20d8c620ef00	1787210e-425a-4be2-8eca-c495d7b88216
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	1787210e-425a-4be2-8eca-c495d7b88216
5ead782a-3c12-45e1-9169-e1d7b61cf128	1787210e-425a-4be2-8eca-c495d7b88216
77f7b59f-36cc-4532-a4e1-0fea878069cc	1787210e-425a-4be2-8eca-c495d7b88216
8edf598a-08e2-4909-8785-de7ccca710ae	1787210e-425a-4be2-8eca-c495d7b88216
9b49985c-6265-427d-9427-63f1cac74097	1787210e-425a-4be2-8eca-c495d7b88216
8f782415-9c62-4acf-a47b-25b327a07601	1787210e-425a-4be2-8eca-c495d7b88216
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b2a4a28e-d87e-43ff-b71e-9798156238d3
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b2a4a28e-d87e-43ff-b71e-9798156238d3
db936cdc-98a9-4f7f-ad96-20d8c620ef00	b2a4a28e-d87e-43ff-b71e-9798156238d3
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	b2a4a28e-d87e-43ff-b71e-9798156238d3
5ead782a-3c12-45e1-9169-e1d7b61cf128	b2a4a28e-d87e-43ff-b71e-9798156238d3
77f7b59f-36cc-4532-a4e1-0fea878069cc	b2a4a28e-d87e-43ff-b71e-9798156238d3
8edf598a-08e2-4909-8785-de7ccca710ae	b2a4a28e-d87e-43ff-b71e-9798156238d3
9b49985c-6265-427d-9427-63f1cac74097	b2a4a28e-d87e-43ff-b71e-9798156238d3
8f782415-9c62-4acf-a47b-25b327a07601	b2a4a28e-d87e-43ff-b71e-9798156238d3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	e8df783f-847a-4b96-ac63-8067c8a7c2f7
e65a6403-f86d-4204-a628-e09f6fb6f0a5	e8df783f-847a-4b96-ac63-8067c8a7c2f7
db936cdc-98a9-4f7f-ad96-20d8c620ef00	e8df783f-847a-4b96-ac63-8067c8a7c2f7
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	e8df783f-847a-4b96-ac63-8067c8a7c2f7
5ead782a-3c12-45e1-9169-e1d7b61cf128	e8df783f-847a-4b96-ac63-8067c8a7c2f7
77f7b59f-36cc-4532-a4e1-0fea878069cc	e8df783f-847a-4b96-ac63-8067c8a7c2f7
8edf598a-08e2-4909-8785-de7ccca710ae	e8df783f-847a-4b96-ac63-8067c8a7c2f7
9b49985c-6265-427d-9427-63f1cac74097	e8df783f-847a-4b96-ac63-8067c8a7c2f7
8f782415-9c62-4acf-a47b-25b327a07601	e8df783f-847a-4b96-ac63-8067c8a7c2f7
a8072f1b-93a4-4721-b6ce-679b0c716e6c	f74ee505-49df-47de-b838-cf6c6c179886
e65a6403-f86d-4204-a628-e09f6fb6f0a5	f74ee505-49df-47de-b838-cf6c6c179886
db936cdc-98a9-4f7f-ad96-20d8c620ef00	f74ee505-49df-47de-b838-cf6c6c179886
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	f74ee505-49df-47de-b838-cf6c6c179886
5ead782a-3c12-45e1-9169-e1d7b61cf128	f74ee505-49df-47de-b838-cf6c6c179886
77f7b59f-36cc-4532-a4e1-0fea878069cc	f74ee505-49df-47de-b838-cf6c6c179886
8edf598a-08e2-4909-8785-de7ccca710ae	f74ee505-49df-47de-b838-cf6c6c179886
9b49985c-6265-427d-9427-63f1cac74097	f74ee505-49df-47de-b838-cf6c6c179886
8f782415-9c62-4acf-a47b-25b327a07601	f74ee505-49df-47de-b838-cf6c6c179886
a8072f1b-93a4-4721-b6ce-679b0c716e6c	87f0efd1-4424-4553-86a7-f65f96545632
e65a6403-f86d-4204-a628-e09f6fb6f0a5	87f0efd1-4424-4553-86a7-f65f96545632
db936cdc-98a9-4f7f-ad96-20d8c620ef00	87f0efd1-4424-4553-86a7-f65f96545632
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	87f0efd1-4424-4553-86a7-f65f96545632
5ead782a-3c12-45e1-9169-e1d7b61cf128	87f0efd1-4424-4553-86a7-f65f96545632
77f7b59f-36cc-4532-a4e1-0fea878069cc	87f0efd1-4424-4553-86a7-f65f96545632
8edf598a-08e2-4909-8785-de7ccca710ae	87f0efd1-4424-4553-86a7-f65f96545632
9b49985c-6265-427d-9427-63f1cac74097	87f0efd1-4424-4553-86a7-f65f96545632
8f782415-9c62-4acf-a47b-25b327a07601	87f0efd1-4424-4553-86a7-f65f96545632
a8072f1b-93a4-4721-b6ce-679b0c716e6c	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
e65a6403-f86d-4204-a628-e09f6fb6f0a5	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
db936cdc-98a9-4f7f-ad96-20d8c620ef00	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
5ead782a-3c12-45e1-9169-e1d7b61cf128	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
77f7b59f-36cc-4532-a4e1-0fea878069cc	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
8edf598a-08e2-4909-8785-de7ccca710ae	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
9b49985c-6265-427d-9427-63f1cac74097	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
8f782415-9c62-4acf-a47b-25b327a07601	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
a8072f1b-93a4-4721-b6ce-679b0c716e6c	788f3fe8-fa72-437d-8e63-34ecd792b4fb
e65a6403-f86d-4204-a628-e09f6fb6f0a5	788f3fe8-fa72-437d-8e63-34ecd792b4fb
db936cdc-98a9-4f7f-ad96-20d8c620ef00	788f3fe8-fa72-437d-8e63-34ecd792b4fb
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	788f3fe8-fa72-437d-8e63-34ecd792b4fb
5ead782a-3c12-45e1-9169-e1d7b61cf128	788f3fe8-fa72-437d-8e63-34ecd792b4fb
77f7b59f-36cc-4532-a4e1-0fea878069cc	788f3fe8-fa72-437d-8e63-34ecd792b4fb
8edf598a-08e2-4909-8785-de7ccca710ae	788f3fe8-fa72-437d-8e63-34ecd792b4fb
9b49985c-6265-427d-9427-63f1cac74097	788f3fe8-fa72-437d-8e63-34ecd792b4fb
8f782415-9c62-4acf-a47b-25b327a07601	788f3fe8-fa72-437d-8e63-34ecd792b4fb
a8072f1b-93a4-4721-b6ce-679b0c716e6c	b5767ac6-0737-499e-a334-7075703378c3
e65a6403-f86d-4204-a628-e09f6fb6f0a5	b5767ac6-0737-499e-a334-7075703378c3
db936cdc-98a9-4f7f-ad96-20d8c620ef00	b5767ac6-0737-499e-a334-7075703378c3
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	b5767ac6-0737-499e-a334-7075703378c3
5ead782a-3c12-45e1-9169-e1d7b61cf128	b5767ac6-0737-499e-a334-7075703378c3
77f7b59f-36cc-4532-a4e1-0fea878069cc	b5767ac6-0737-499e-a334-7075703378c3
8edf598a-08e2-4909-8785-de7ccca710ae	b5767ac6-0737-499e-a334-7075703378c3
9b49985c-6265-427d-9427-63f1cac74097	b5767ac6-0737-499e-a334-7075703378c3
8f782415-9c62-4acf-a47b-25b327a07601	b5767ac6-0737-499e-a334-7075703378c3
a8072f1b-93a4-4721-b6ce-679b0c716e6c	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
e65a6403-f86d-4204-a628-e09f6fb6f0a5	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
db936cdc-98a9-4f7f-ad96-20d8c620ef00	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
5ead782a-3c12-45e1-9169-e1d7b61cf128	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
77f7b59f-36cc-4532-a4e1-0fea878069cc	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
8edf598a-08e2-4909-8785-de7ccca710ae	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
9b49985c-6265-427d-9427-63f1cac74097	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
8f782415-9c62-4acf-a47b-25b327a07601	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
a8072f1b-93a4-4721-b6ce-679b0c716e6c	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
e65a6403-f86d-4204-a628-e09f6fb6f0a5	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
db936cdc-98a9-4f7f-ad96-20d8c620ef00	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
5ead782a-3c12-45e1-9169-e1d7b61cf128	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
77f7b59f-36cc-4532-a4e1-0fea878069cc	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
8edf598a-08e2-4909-8785-de7ccca710ae	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
9b49985c-6265-427d-9427-63f1cac74097	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
8f782415-9c62-4acf-a47b-25b327a07601	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4b152112-4890-4ed1-b9b3-5f1f40225d27
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4b152112-4890-4ed1-b9b3-5f1f40225d27
db936cdc-98a9-4f7f-ad96-20d8c620ef00	4b152112-4890-4ed1-b9b3-5f1f40225d27
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	4b152112-4890-4ed1-b9b3-5f1f40225d27
5ead782a-3c12-45e1-9169-e1d7b61cf128	4b152112-4890-4ed1-b9b3-5f1f40225d27
77f7b59f-36cc-4532-a4e1-0fea878069cc	4b152112-4890-4ed1-b9b3-5f1f40225d27
8edf598a-08e2-4909-8785-de7ccca710ae	4b152112-4890-4ed1-b9b3-5f1f40225d27
9b49985c-6265-427d-9427-63f1cac74097	4b152112-4890-4ed1-b9b3-5f1f40225d27
8f782415-9c62-4acf-a47b-25b327a07601	4b152112-4890-4ed1-b9b3-5f1f40225d27
a8072f1b-93a4-4721-b6ce-679b0c716e6c	04b2ccec-a651-4044-8b0e-079d12d59fdc
e65a6403-f86d-4204-a628-e09f6fb6f0a5	04b2ccec-a651-4044-8b0e-079d12d59fdc
db936cdc-98a9-4f7f-ad96-20d8c620ef00	04b2ccec-a651-4044-8b0e-079d12d59fdc
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	04b2ccec-a651-4044-8b0e-079d12d59fdc
5ead782a-3c12-45e1-9169-e1d7b61cf128	04b2ccec-a651-4044-8b0e-079d12d59fdc
77f7b59f-36cc-4532-a4e1-0fea878069cc	04b2ccec-a651-4044-8b0e-079d12d59fdc
8edf598a-08e2-4909-8785-de7ccca710ae	04b2ccec-a651-4044-8b0e-079d12d59fdc
9b49985c-6265-427d-9427-63f1cac74097	04b2ccec-a651-4044-8b0e-079d12d59fdc
8f782415-9c62-4acf-a47b-25b327a07601	04b2ccec-a651-4044-8b0e-079d12d59fdc
a8072f1b-93a4-4721-b6ce-679b0c716e6c	478f9fea-420d-4c29-b1d5-7c8354356aac
e65a6403-f86d-4204-a628-e09f6fb6f0a5	478f9fea-420d-4c29-b1d5-7c8354356aac
db936cdc-98a9-4f7f-ad96-20d8c620ef00	478f9fea-420d-4c29-b1d5-7c8354356aac
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	478f9fea-420d-4c29-b1d5-7c8354356aac
5ead782a-3c12-45e1-9169-e1d7b61cf128	478f9fea-420d-4c29-b1d5-7c8354356aac
77f7b59f-36cc-4532-a4e1-0fea878069cc	478f9fea-420d-4c29-b1d5-7c8354356aac
8edf598a-08e2-4909-8785-de7ccca710ae	478f9fea-420d-4c29-b1d5-7c8354356aac
9b49985c-6265-427d-9427-63f1cac74097	478f9fea-420d-4c29-b1d5-7c8354356aac
8f782415-9c62-4acf-a47b-25b327a07601	478f9fea-420d-4c29-b1d5-7c8354356aac
a8072f1b-93a4-4721-b6ce-679b0c716e6c	76065d63-db05-44f2-93fb-2a1d5e6323a0
e65a6403-f86d-4204-a628-e09f6fb6f0a5	76065d63-db05-44f2-93fb-2a1d5e6323a0
db936cdc-98a9-4f7f-ad96-20d8c620ef00	76065d63-db05-44f2-93fb-2a1d5e6323a0
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	76065d63-db05-44f2-93fb-2a1d5e6323a0
5ead782a-3c12-45e1-9169-e1d7b61cf128	76065d63-db05-44f2-93fb-2a1d5e6323a0
77f7b59f-36cc-4532-a4e1-0fea878069cc	76065d63-db05-44f2-93fb-2a1d5e6323a0
8edf598a-08e2-4909-8785-de7ccca710ae	76065d63-db05-44f2-93fb-2a1d5e6323a0
9b49985c-6265-427d-9427-63f1cac74097	76065d63-db05-44f2-93fb-2a1d5e6323a0
8f782415-9c62-4acf-a47b-25b327a07601	76065d63-db05-44f2-93fb-2a1d5e6323a0
334c2430-ab3e-4e82-b052-d85fee8e1e69	546bed54-fd94-4083-b07a-e4aebc330af8
ec7d618a-b841-47bc-8e46-d9de65d1f652	546bed54-fd94-4083-b07a-e4aebc330af8
9d574856-421a-49ad-abce-151ed4988d7e	546bed54-fd94-4083-b07a-e4aebc330af8
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	546bed54-fd94-4083-b07a-e4aebc330af8
76744ec7-83bb-427e-b127-803da383777b	546bed54-fd94-4083-b07a-e4aebc330af8
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	546bed54-fd94-4083-b07a-e4aebc330af8
0951178d-e533-4055-9912-407e943d059e	546bed54-fd94-4083-b07a-e4aebc330af8
5d231e6d-984f-4269-82e8-2ddbb9dc4815	546bed54-fd94-4083-b07a-e4aebc330af8
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	546bed54-fd94-4083-b07a-e4aebc330af8
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	546bed54-fd94-4083-b07a-e4aebc330af8
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	546bed54-fd94-4083-b07a-e4aebc330af8
41519a4a-1392-42c5-96ac-b6474213e230	546bed54-fd94-4083-b07a-e4aebc330af8
61346708-7028-40dc-aa80-63e8a0e0701b	546bed54-fd94-4083-b07a-e4aebc330af8
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	546bed54-fd94-4083-b07a-e4aebc330af8
4d106962-d7c6-4bc7-a0da-12baabdff2ea	546bed54-fd94-4083-b07a-e4aebc330af8
d6b96737-2121-4171-9d52-cee3b3792ffe	546bed54-fd94-4083-b07a-e4aebc330af8
a8072f1b-93a4-4721-b6ce-679b0c716e6c	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
e65a6403-f86d-4204-a628-e09f6fb6f0a5	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
db936cdc-98a9-4f7f-ad96-20d8c620ef00	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
334c2430-ab3e-4e82-b052-d85fee8e1e69	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
ec7d618a-b841-47bc-8e46-d9de65d1f652	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
5ead782a-3c12-45e1-9169-e1d7b61cf128	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
77f7b59f-36cc-4532-a4e1-0fea878069cc	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
8edf598a-08e2-4909-8785-de7ccca710ae	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
9b49985c-6265-427d-9427-63f1cac74097	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
9d574856-421a-49ad-abce-151ed4988d7e	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
4d106962-d7c6-4bc7-a0da-12baabdff2ea	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
d6b96737-2121-4171-9d52-cee3b3792ffe	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
8f782415-9c62-4acf-a47b-25b327a07601	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
a8072f1b-93a4-4721-b6ce-679b0c716e6c	d74c34a7-9477-4d34-bf5b-7a4a612e03f1
a8072f1b-93a4-4721-b6ce-679b0c716e6c	33fd7207-53b2-42d4-ae5d-a8e59b04c743
5ead782a-3c12-45e1-9169-e1d7b61cf128	d74c34a7-9477-4d34-bf5b-7a4a612e03f1
5ead782a-3c12-45e1-9169-e1d7b61cf128	33fd7207-53b2-42d4-ae5d-a8e59b04c743
8f782415-9c62-4acf-a47b-25b327a07601	d74c34a7-9477-4d34-bf5b-7a4a612e03f1
8f782415-9c62-4acf-a47b-25b327a07601	33fd7207-53b2-42d4-ae5d-a8e59b04c743
1c8044ec-bc28-456b-851b-28634690e1c0	e8047f99-0fb9-4e01-b4fd-0799fae7919e
1c8044ec-bc28-456b-851b-28634690e1c0	1787210e-425a-4be2-8eca-c495d7b88216
1c8044ec-bc28-456b-851b-28634690e1c0	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
1c8044ec-bc28-456b-851b-28634690e1c0	1efc9648-dca7-4f90-8247-84b8da8b0818
1c8044ec-bc28-456b-851b-28634690e1c0	139aa185-cd60-444c-86a5-02e6d7f80279
1c8044ec-bc28-456b-851b-28634690e1c0	2d3d7169-c033-4ffa-ade7-9381f14af5dd
1c8044ec-bc28-456b-851b-28634690e1c0	48abc724-9328-4099-90e9-a9e461470768
1c8044ec-bc28-456b-851b-28634690e1c0	63f6854e-a145-4ab5-b9fa-d4a883fb1ea2
1c8044ec-bc28-456b-851b-28634690e1c0	3a348e84-ac5e-4431-8d4f-680df392e7a1
1c8044ec-bc28-456b-851b-28634690e1c0	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
1c8044ec-bc28-456b-851b-28634690e1c0	aeaffec2-0a45-444b-8f8c-cbbbb25489e1
1c8044ec-bc28-456b-851b-28634690e1c0	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
1c8044ec-bc28-456b-851b-28634690e1c0	cc9a2425-54d6-4d6f-88d9-1703a1d36132
1c8044ec-bc28-456b-851b-28634690e1c0	e4153411-e5de-4946-b489-7818b91a4833
1c8044ec-bc28-456b-851b-28634690e1c0	1ceef10b-b97c-416e-a32e-2ee68c120f07
1c8044ec-bc28-456b-851b-28634690e1c0	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
1c8044ec-bc28-456b-851b-28634690e1c0	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
1c8044ec-bc28-456b-851b-28634690e1c0	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
1c8044ec-bc28-456b-851b-28634690e1c0	5e073cc4-d57a-48ed-8265-7fa20ecf6485
1c8044ec-bc28-456b-851b-28634690e1c0	179da078-a1d4-4cb0-a361-ea05a72b5d66
1c8044ec-bc28-456b-851b-28634690e1c0	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
1c8044ec-bc28-456b-851b-28634690e1c0	79a0144d-290f-493e-8939-fe28757a47ff
1c8044ec-bc28-456b-851b-28634690e1c0	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
1c8044ec-bc28-456b-851b-28634690e1c0	685c8601-7a6e-415e-b3ee-44ca89042d78
1c8044ec-bc28-456b-851b-28634690e1c0	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
1c8044ec-bc28-456b-851b-28634690e1c0	788f3fe8-fa72-437d-8e63-34ecd792b4fb
1c8044ec-bc28-456b-851b-28634690e1c0	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
1c8044ec-bc28-456b-851b-28634690e1c0	2b00ed07-ccf8-41c2-9284-022528b93f72
1c8044ec-bc28-456b-851b-28634690e1c0	06dad4ad-5349-445d-bf25-95dfae174856
1c8044ec-bc28-456b-851b-28634690e1c0	508ec53c-a46f-40d6-85cf-e5bd382b49ac
1c8044ec-bc28-456b-851b-28634690e1c0	3325d0e4-9594-46d5-9c31-a9263abac0fc
1c8044ec-bc28-456b-851b-28634690e1c0	1de3b599-d380-4b03-9db6-0b57ca587ab0
1c8044ec-bc28-456b-851b-28634690e1c0	44401ef6-63ea-4062-90f5-0ee787ec99db
1c8044ec-bc28-456b-851b-28634690e1c0	b4088e06-6d44-4ea1-b96e-2104fdc79a28
1c8044ec-bc28-456b-851b-28634690e1c0	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
1c8044ec-bc28-456b-851b-28634690e1c0	61bbfac2-438d-490a-899a-ac9ea1b725dc
1c8044ec-bc28-456b-851b-28634690e1c0	bcc041bb-71f6-4296-a4b6-cef85b1122c9
1c8044ec-bc28-456b-851b-28634690e1c0	cf20f346-8235-450f-892a-57e1491f7658
1c8044ec-bc28-456b-851b-28634690e1c0	fe7bc175-9f89-4af8-830c-2a0fc792438f
1c8044ec-bc28-456b-851b-28634690e1c0	77980af3-e142-452d-a4a9-528ed079f68a
1c8044ec-bc28-456b-851b-28634690e1c0	87f0efd1-4424-4553-86a7-f65f96545632
1c8044ec-bc28-456b-851b-28634690e1c0	9b626855-d400-4b88-9b60-47758c79d753
1c8044ec-bc28-456b-851b-28634690e1c0	b2c39738-79bc-4109-a45d-cc908acc2811
1c8044ec-bc28-456b-851b-28634690e1c0	e84f1776-eee3-4252-ba72-9d58b39f8749
1c8044ec-bc28-456b-851b-28634690e1c0	546bed54-fd94-4083-b07a-e4aebc330af8
1c8044ec-bc28-456b-851b-28634690e1c0	4b152112-4890-4ed1-b9b3-5f1f40225d27
1c8044ec-bc28-456b-851b-28634690e1c0	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
1c8044ec-bc28-456b-851b-28634690e1c0	d74c34a7-9477-4d34-bf5b-7a4a612e03f1
1c8044ec-bc28-456b-851b-28634690e1c0	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
1c8044ec-bc28-456b-851b-28634690e1c0	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
1c8044ec-bc28-456b-851b-28634690e1c0	fbc2e14a-40ed-47d4-99b4-e197f2662954
1c8044ec-bc28-456b-851b-28634690e1c0	4906b6c8-442c-4677-b8c2-62efca9b205d
1c8044ec-bc28-456b-851b-28634690e1c0	d88664ab-7f12-4e63-bbad-19702b3e0c78
1c8044ec-bc28-456b-851b-28634690e1c0	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
1c8044ec-bc28-456b-851b-28634690e1c0	06034d66-0573-417e-81f5-75a32f629ca6
1c8044ec-bc28-456b-851b-28634690e1c0	0fb3510a-8ab2-479f-bf7d-9be7931a25e3
1c8044ec-bc28-456b-851b-28634690e1c0	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
1c8044ec-bc28-456b-851b-28634690e1c0	e29f6141-5fa9-4f9b-84b4-12bfbab4d66b
1c8044ec-bc28-456b-851b-28634690e1c0	0c232ed6-f06b-475c-8fc4-ea764ac94198
1c8044ec-bc28-456b-851b-28634690e1c0	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
1c8044ec-bc28-456b-851b-28634690e1c0	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
1c8044ec-bc28-456b-851b-28634690e1c0	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
1c8044ec-bc28-456b-851b-28634690e1c0	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
1c8044ec-bc28-456b-851b-28634690e1c0	3144113e-2e51-4ed5-90ed-ca25171fd7e8
1c8044ec-bc28-456b-851b-28634690e1c0	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
1c8044ec-bc28-456b-851b-28634690e1c0	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
1c8044ec-bc28-456b-851b-28634690e1c0	575c6f77-4278-41ed-adcd-08d668fa14af
1c8044ec-bc28-456b-851b-28634690e1c0	054e676c-a5c5-42f7-92f7-71da6934e2e4
1c8044ec-bc28-456b-851b-28634690e1c0	3155363e-e988-4924-bc05-bd486e7e112a
1c8044ec-bc28-456b-851b-28634690e1c0	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
1c8044ec-bc28-456b-851b-28634690e1c0	76065d63-db05-44f2-93fb-2a1d5e6323a0
1c8044ec-bc28-456b-851b-28634690e1c0	33fd7207-53b2-42d4-ae5d-a8e59b04c743
1c8044ec-bc28-456b-851b-28634690e1c0	36875c72-121c-45c1-b3bf-98a2ca977c9c
1c8044ec-bc28-456b-851b-28634690e1c0	a310e89f-ea52-4926-bdc2-f39baa6e805e
1c8044ec-bc28-456b-851b-28634690e1c0	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
1c8044ec-bc28-456b-851b-28634690e1c0	c9507013-2538-4df7-be72-26675e8bdf5a
1c8044ec-bc28-456b-851b-28634690e1c0	3b8b1665-cd61-4205-83a7-64136e4082ed
1c8044ec-bc28-456b-851b-28634690e1c0	16e146e0-9329-40d0-aa3f-b77cf01cc169
1c8044ec-bc28-456b-851b-28634690e1c0	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
1c8044ec-bc28-456b-851b-28634690e1c0	3588e17a-b2ad-42ef-8275-ac0fc1165376
1c8044ec-bc28-456b-851b-28634690e1c0	2776dad6-e862-46df-a753-4d3ff14ac35f
1c8044ec-bc28-456b-851b-28634690e1c0	c46735b8-858a-407e-b658-5650e3e9f1cf
1c8044ec-bc28-456b-851b-28634690e1c0	b5767ac6-0737-499e-a334-7075703378c3
1c8044ec-bc28-456b-851b-28634690e1c0	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
1c8044ec-bc28-456b-851b-28634690e1c0	6b52df6a-f250-450f-93aa-47ee30c453fe
1c8044ec-bc28-456b-851b-28634690e1c0	40ae9887-69e6-4d1e-a6b5-db60d72c2734
1c8044ec-bc28-456b-851b-28634690e1c0	3408793d-ab33-48e5-8c9b-8e5b6a437e08
1c8044ec-bc28-456b-851b-28634690e1c0	74b7be15-27cc-4529-9320-1a942877c689
1c8044ec-bc28-456b-851b-28634690e1c0	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
1c8044ec-bc28-456b-851b-28634690e1c0	72753be0-5af1-4b61-baac-66a6dfee8ef5
1c8044ec-bc28-456b-851b-28634690e1c0	61ef951f-0490-4445-a48f-02d080c97b11
1c8044ec-bc28-456b-851b-28634690e1c0	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
1c8044ec-bc28-456b-851b-28634690e1c0	8a2a6ab3-f89f-4c3f-9859-958162bee50a
1c8044ec-bc28-456b-851b-28634690e1c0	56b59e4a-df4e-4506-964f-827d4c903ad2
1c8044ec-bc28-456b-851b-28634690e1c0	165fb573-b2a5-4565-a679-ac68d89a559d
1c8044ec-bc28-456b-851b-28634690e1c0	d6ae2b65-debd-4b40-bc36-db5eedb73214
1c8044ec-bc28-456b-851b-28634690e1c0	478f9fea-420d-4c29-b1d5-7c8354356aac
1c8044ec-bc28-456b-851b-28634690e1c0	f6d780df-6fe3-499f-838c-e4e03e272cfa
1c8044ec-bc28-456b-851b-28634690e1c0	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
1c8044ec-bc28-456b-851b-28634690e1c0	a876a63a-8504-451f-9f53-80e6c5354d5f
1c8044ec-bc28-456b-851b-28634690e1c0	1845c509-6504-432d-8715-70af97451dd8
1c8044ec-bc28-456b-851b-28634690e1c0	b8171385-cf4e-4b04-abee-cdaec1a68c6c
1c8044ec-bc28-456b-851b-28634690e1c0	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
1c8044ec-bc28-456b-851b-28634690e1c0	96d5ff46-ddca-491c-b4f8-b003abb0156d
1c8044ec-bc28-456b-851b-28634690e1c0	04b2ccec-a651-4044-8b0e-079d12d59fdc
1c8044ec-bc28-456b-851b-28634690e1c0	4e16ad27-e95b-4e5f-9012-67d66922a729
1c8044ec-bc28-456b-851b-28634690e1c0	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
1c8044ec-bc28-456b-851b-28634690e1c0	3e580006-891e-4f0d-9405-090b326d4801
1c8044ec-bc28-456b-851b-28634690e1c0	d836900f-8d4d-4bba-af92-7f7ed137ac1f
1c8044ec-bc28-456b-851b-28634690e1c0	9cbff8b5-d9c9-4d00-ac43-c97edd405e7b
1c8044ec-bc28-456b-851b-28634690e1c0	e58a399b-ee49-4c61-9a2d-9c2457009e43
1c8044ec-bc28-456b-851b-28634690e1c0	551f4e9f-bbcd-4488-b332-880ab4ef8a96
1c8044ec-bc28-456b-851b-28634690e1c0	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
1c8044ec-bc28-456b-851b-28634690e1c0	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
1c8044ec-bc28-456b-851b-28634690e1c0	ad3c1798-a0b0-472e-818b-d033e7fdc513
1c8044ec-bc28-456b-851b-28634690e1c0	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
1c8044ec-bc28-456b-851b-28634690e1c0	7d262efb-d4d6-4e23-a457-aa373b0378e6
1c8044ec-bc28-456b-851b-28634690e1c0	e58b78d5-5c4f-438c-8990-fa41a3aecf32
1c8044ec-bc28-456b-851b-28634690e1c0	ebf16c77-aa7e-4f46-82f4-66880cc21860
1c8044ec-bc28-456b-851b-28634690e1c0	b2a4a28e-d87e-43ff-b71e-9798156238d3
1c8044ec-bc28-456b-851b-28634690e1c0	dae66dbb-8b49-4966-819b-71099a15a822
1c8044ec-bc28-456b-851b-28634690e1c0	e8df783f-847a-4b96-ac63-8067c8a7c2f7
1c8044ec-bc28-456b-851b-28634690e1c0	f74ee505-49df-47de-b838-cf6c6c179886
1c8044ec-bc28-456b-851b-28634690e1c0	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
1c8044ec-bc28-456b-851b-28634690e1c0	c25f3cca-f4b1-4d50-8224-5876a3f3f417
1c8044ec-bc28-456b-851b-28634690e1c0	481657ee-01a2-42f8-a2d1-7aed4a17d389
1c8044ec-bc28-456b-851b-28634690e1c0	d579a705-2fe8-4324-af0e-7900eea91e3f
1c8044ec-bc28-456b-851b-28634690e1c0	0cca9c39-a2eb-445c-927d-6a3a95f7d47c
1c8044ec-bc28-456b-851b-28634690e1c0	0097851f-fb73-49b2-a930-592b200fdba2
1c8044ec-bc28-456b-851b-28634690e1c0	ee97bac0-7af1-4dfc-b902-93d2900cb19d
1c8044ec-bc28-456b-851b-28634690e1c0	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
1c8044ec-bc28-456b-851b-28634690e1c0	588cc2a9-8514-4799-a440-741f978e2664
1c8044ec-bc28-456b-851b-28634690e1c0	03a647f9-4276-4ac0-815e-fc1589b4d3d5
1c8044ec-bc28-456b-851b-28634690e1c0	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
1c8044ec-bc28-456b-851b-28634690e1c0	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
1c8044ec-bc28-456b-851b-28634690e1c0	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
1c8044ec-bc28-456b-851b-28634690e1c0	47fe15ab-76e4-44ff-944c-667609bbfc4a
1c8044ec-bc28-456b-851b-28634690e1c0	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
1c8044ec-bc28-456b-851b-28634690e1c0	1ee805a1-36f1-4c81-b097-8ad3e1e04498
1c8044ec-bc28-456b-851b-28634690e1c0	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
1c8044ec-bc28-456b-851b-28634690e1c0	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
1c8044ec-bc28-456b-851b-28634690e1c0	5979d873-f135-43e0-817f-a3b69bd44799
1c8044ec-bc28-456b-851b-28634690e1c0	e266f3a4-7752-4f19-a2b5-bdac839e8364
1c8044ec-bc28-456b-851b-28634690e1c0	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
1c8044ec-bc28-456b-851b-28634690e1c0	a444c35b-f013-4226-a235-b4175924088b
1c8044ec-bc28-456b-851b-28634690e1c0	5da88a9e-1666-451d-9ebe-b0088ec04bd3
1c8044ec-bc28-456b-851b-28634690e1c0	e48fbbf7-b415-4210-b07f-a894e051c8ba
1c8044ec-bc28-456b-851b-28634690e1c0	1bf77537-d7b3-4360-b889-16bdfe960fe3
1c8044ec-bc28-456b-851b-28634690e1c0	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
1c8044ec-bc28-456b-851b-28634690e1c0	f32143eb-4f97-484c-8b2d-feebe4b945cb
1c8044ec-bc28-456b-851b-28634690e1c0	4fd16c61-b9aa-4e47-b004-11efed9d836e
1c8044ec-bc28-456b-851b-28634690e1c0	9cc8ce3f-5570-4587-be2f-0ac41261139f
1c8044ec-bc28-456b-851b-28634690e1c0	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
1c8044ec-bc28-456b-851b-28634690e1c0	ecb207b2-d893-438a-ac25-620f265ba09b
1c8044ec-bc28-456b-851b-28634690e1c0	c148c76a-5ab5-44e0-a624-2474d0ad917e
1c8044ec-bc28-456b-851b-28634690e1c0	1cebcc14-726d-447b-bba1-bf6b842d4915
1c8044ec-bc28-456b-851b-28634690e1c0	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
1c8044ec-bc28-456b-851b-28634690e1c0	c95e0d59-204f-4cf1-ba6f-2db866c35099
1c8044ec-bc28-456b-851b-28634690e1c0	0c726c06-92ea-497b-a725-b663a96db909
1c8044ec-bc28-456b-851b-28634690e1c0	038f8cb8-d372-466d-99ec-54ebdf906387
1c8044ec-bc28-456b-851b-28634690e1c0	b7fb8af9-1d6d-4238-b0b7-fa649df7aafd
1c8044ec-bc28-456b-851b-28634690e1c0	004b5ad5-9a51-4eab-bf45-b463c896f617
1c8044ec-bc28-456b-851b-28634690e1c0	1795a3f7-0ae6-433b-8084-ec469beb8464
1c8044ec-bc28-456b-851b-28634690e1c0	24b25c48-6f65-439d-ab07-f326c8d3ab29
1c8044ec-bc28-456b-851b-28634690e1c0	cb3f4f15-9071-4117-81b9-0dae44362a8e
1c8044ec-bc28-456b-851b-28634690e1c0	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
1c8044ec-bc28-456b-851b-28634690e1c0	41c22292-98af-4130-96ad-8ce659c09ba1
1c8044ec-bc28-456b-851b-28634690e1c0	c913cb4c-f389-481c-a8d9-b2d9676c828f
1c8044ec-bc28-456b-851b-28634690e1c0	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
1c8044ec-bc28-456b-851b-28634690e1c0	81e401c2-addf-4c23-bec8-d75c16f0300e
1c8044ec-bc28-456b-851b-28634690e1c0	df34140e-43ba-4d6a-a252-e10c6d3a25bf
1c8044ec-bc28-456b-851b-28634690e1c0	d1e6588a-2827-49ab-99b7-fb293dd74ec4
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4b152112-4890-4ed1-b9b3-5f1f40225d27
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4e16ad27-e95b-4e5f-9012-67d66922a729
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e58a399b-ee49-4c61-9a2d-9c2457009e43
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	788f3fe8-fa72-437d-8e63-34ecd792b4fb
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e8df783f-847a-4b96-ac63-8067c8a7c2f7
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1ee805a1-36f1-4c81-b097-8ad3e1e04498
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	79a0144d-290f-493e-8939-fe28757a47ff
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b5565dcf-6fb0-42e7-90bb-5d5e923e376b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	a310e89f-ea52-4926-bdc2-f39baa6e805e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	cf20f346-8235-450f-892a-57e1491f7658
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4fd16c61-b9aa-4e47-b004-11efed9d836e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	f6d780df-6fe3-499f-838c-e4e03e272cfa
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	6474b6d6-ee78-46c8-9e81-3b35dd9c0e80
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	36875c72-121c-45c1-b3bf-98a2ca977c9c
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3b8b1665-cd61-4205-83a7-64136e4082ed
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	44401ef6-63ea-4062-90f5-0ee787ec99db
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	ebf16c77-aa7e-4f46-82f4-66880cc21860
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	481657ee-01a2-42f8-a2d1-7aed4a17d389
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1795a3f7-0ae6-433b-8084-ec469beb8464
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	ecb207b2-d893-438a-ac25-620f265ba09b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4906b6c8-442c-4677-b8c2-62efca9b205d
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	16e146e0-9329-40d0-aa3f-b77cf01cc169
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	77980af3-e142-452d-a4a9-528ed079f68a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d88664ab-7f12-4e63-bbad-19702b3e0c78
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b8171385-cf4e-4b04-abee-cdaec1a68c6c
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	a444c35b-f013-4226-a235-b4175924088b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	81e401c2-addf-4c23-bec8-d75c16f0300e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	a876a63a-8504-451f-9f53-80e6c5354d5f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1de3b599-d380-4b03-9db6-0b57ca587ab0
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	48abc724-9328-4099-90e9-a9e461470768
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	2b00ed07-ccf8-41c2-9284-022528b93f72
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b5767ac6-0737-499e-a334-7075703378c3
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3588e17a-b2ad-42ef-8275-ac0fc1165376
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	0097851f-fb73-49b2-a930-592b200fdba2
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e266f3a4-7752-4f19-a2b5-bdac839e8364
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e4153411-e5de-4946-b489-7818b91a4833
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3408793d-ab33-48e5-8c9b-8e5b6a437e08
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	72753be0-5af1-4b61-baac-66a6dfee8ef5
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1cebcc14-726d-447b-bba1-bf6b842d4915
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	6b52df6a-f250-450f-93aa-47ee30c453fe
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	f74ee505-49df-47de-b838-cf6c6c179886
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	588cc2a9-8514-4799-a440-741f978e2664
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c25f3cca-f4b1-4d50-8224-5876a3f3f417
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1845c509-6504-432d-8715-70af97451dd8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1bf77537-d7b3-4360-b889-16bdfe960fe3
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	2d3d7169-c033-4ffa-ade7-9381f14af5dd
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	0c726c06-92ea-497b-a725-b663a96db909
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3144113e-2e51-4ed5-90ed-ca25171fd7e8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	8a2a6ab3-f89f-4c3f-9859-958162bee50a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e8047f99-0fb9-4e01-b4fd-0799fae7919e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	cc9a2425-54d6-4d6f-88d9-1703a1d36132
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	06034d66-0573-417e-81f5-75a32f629ca6
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c95e0d59-204f-4cf1-ba6f-2db866c35099
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	06dad4ad-5349-445d-bf25-95dfae174856
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e84f1776-eee3-4252-ba72-9d58b39f8749
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	139aa185-cd60-444c-86a5-02e6d7f80279
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	87f0efd1-4424-4553-86a7-f65f96545632
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	5da88a9e-1666-451d-9ebe-b0088ec04bd3
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	03a647f9-4276-4ac0-815e-fc1589b4d3d5
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3325d0e4-9594-46d5-9c31-a9263abac0fc
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e48fbbf7-b415-4210-b07f-a894e051c8ba
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b1cf0ca6-e11b-403d-8706-77ef9d45f62d
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1787210e-425a-4be2-8eca-c495d7b88216
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c9507013-2538-4df7-be72-26675e8bdf5a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	f32143eb-4f97-484c-8b2d-feebe4b945cb
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	0c232ed6-f06b-475c-8fc4-ea764ac94198
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	9b626855-d400-4b88-9b60-47758c79d753
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	dfe1f9bc-a413-440b-8b3e-fd77531f9e24
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	61bbfac2-438d-490a-899a-ac9ea1b725dc
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e58b78d5-5c4f-438c-8990-fa41a3aecf32
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	9cc8ce3f-5570-4587-be2f-0ac41261139f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3e580006-891e-4f0d-9405-090b326d4801
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	76065d63-db05-44f2-93fb-2a1d5e6323a0
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	fe7bc175-9f89-4af8-830c-2a0fc792438f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	dae66dbb-8b49-4966-819b-71099a15a822
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	5979d873-f135-43e0-817f-a3b69bd44799
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3155363e-e988-4924-bc05-bd486e7e112a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	546bed54-fd94-4083-b07a-e4aebc330af8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	24b25c48-6f65-439d-ab07-f326c8d3ab29
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	004b5ad5-9a51-4eab-bf45-b463c896f617
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	40ae9887-69e6-4d1e-a6b5-db60d72c2734
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	47fe15ab-76e4-44ff-944c-667609bbfc4a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b2c39738-79bc-4109-a45d-cc908acc2811
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d6ae2b65-debd-4b40-bc36-db5eedb73214
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d1e6588a-2827-49ab-99b7-fb293dd74ec4
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	cb3f4f15-9071-4117-81b9-0dae44362a8e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	551f4e9f-bbcd-4488-b332-880ab4ef8a96
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	fbc2e14a-40ed-47d4-99b4-e197f2662954
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	41c22292-98af-4130-96ad-8ce659c09ba1
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b2a4a28e-d87e-43ff-b71e-9798156238d3
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	5e073cc4-d57a-48ed-8265-7fa20ecf6485
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b4088e06-6d44-4ea1-b96e-2104fdc79a28
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c46735b8-858a-407e-b658-5650e3e9f1cf
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c913cb4c-f389-481c-a8d9-b2d9676c828f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	61ef951f-0490-4445-a48f-02d080c97b11
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	478f9fea-420d-4c29-b1d5-7c8354356aac
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	37ae469d-1c9b-4ad4-9b9c-ac4c31d0754f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	575c6f77-4278-41ed-adcd-08d668fa14af
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	508ec53c-a46f-40d6-85cf-e5bd382b49ac
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	04b2ccec-a651-4044-8b0e-079d12d59fdc
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	d836900f-8d4d-4bba-af92-7f7ed137ac1f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	054e676c-a5c5-42f7-92f7-71da6934e2e4
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	7d262efb-d4d6-4e23-a457-aa373b0378e6
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	56b59e4a-df4e-4506-964f-827d4c903ad2
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	038f8cb8-d372-466d-99ec-54ebdf906387
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	74b7be15-27cc-4529-9320-1a942877c689
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	2776dad6-e862-46df-a753-4d3ff14ac35f
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	685c8601-7a6e-415e-b3ee-44ca89042d78
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	179da078-a1d4-4cb0-a361-ea05a72b5d66
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c148c76a-5ab5-44e0-a624-2474d0ad917e
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	96d5ff46-ddca-491c-b4f8-b003abb0156d
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	77fbb0d5-d7f9-4b6e-a493-f0fee2200435
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	1efc9648-dca7-4f90-8247-84b8da8b0818
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	ee97bac0-7af1-4dfc-b902-93d2900cb19d
690ccbb7-10d8-407e-867e-693ac8f474b6	6b52df6a-f250-450f-93aa-47ee30c453fe
690ccbb7-10d8-407e-867e-693ac8f474b6	139aa185-cd60-444c-86a5-02e6d7f80279
690ccbb7-10d8-407e-867e-693ac8f474b6	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
690ccbb7-10d8-407e-867e-693ac8f474b6	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
690ccbb7-10d8-407e-867e-693ac8f474b6	5da88a9e-1666-451d-9ebe-b0088ec04bd3
690ccbb7-10d8-407e-867e-693ac8f474b6	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
690ccbb7-10d8-407e-867e-693ac8f474b6	788f3fe8-fa72-437d-8e63-34ecd792b4fb
690ccbb7-10d8-407e-867e-693ac8f474b6	7d262efb-d4d6-4e23-a457-aa373b0378e6
690ccbb7-10d8-407e-867e-693ac8f474b6	4b152112-4890-4ed1-b9b3-5f1f40225d27
690ccbb7-10d8-407e-867e-693ac8f474b6	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
690ccbb7-10d8-407e-867e-693ac8f474b6	c46735b8-858a-407e-b658-5650e3e9f1cf
690ccbb7-10d8-407e-867e-693ac8f474b6	a876a63a-8504-451f-9f53-80e6c5354d5f
690ccbb7-10d8-407e-867e-693ac8f474b6	b8171385-cf4e-4b04-abee-cdaec1a68c6c
690ccbb7-10d8-407e-867e-693ac8f474b6	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
690ccbb7-10d8-407e-867e-693ac8f474b6	546bed54-fd94-4083-b07a-e4aebc330af8
690ccbb7-10d8-407e-867e-693ac8f474b6	81e401c2-addf-4c23-bec8-d75c16f0300e
690ccbb7-10d8-407e-867e-693ac8f474b6	e8047f99-0fb9-4e01-b4fd-0799fae7919e
690ccbb7-10d8-407e-867e-693ac8f474b6	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
690ccbb7-10d8-407e-867e-693ac8f474b6	9cc8ce3f-5570-4587-be2f-0ac41261139f
690ccbb7-10d8-407e-867e-693ac8f474b6	d836900f-8d4d-4bba-af92-7f7ed137ac1f
690ccbb7-10d8-407e-867e-693ac8f474b6	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
690ccbb7-10d8-407e-867e-693ac8f474b6	c41ca6e7-de3d-4780-8f06-54f8fbfe0d79
690ccbb7-10d8-407e-867e-693ac8f474b6	06034d66-0573-417e-81f5-75a32f629ca6
690ccbb7-10d8-407e-867e-693ac8f474b6	3408793d-ab33-48e5-8c9b-8e5b6a437e08
690ccbb7-10d8-407e-867e-693ac8f474b6	9b626855-d400-4b88-9b60-47758c79d753
690ccbb7-10d8-407e-867e-693ac8f474b6	16e146e0-9329-40d0-aa3f-b77cf01cc169
690ccbb7-10d8-407e-867e-693ac8f474b6	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
690ccbb7-10d8-407e-867e-693ac8f474b6	fe7bc175-9f89-4af8-830c-2a0fc792438f
690ccbb7-10d8-407e-867e-693ac8f474b6	fbc2e14a-40ed-47d4-99b4-e197f2662954
690ccbb7-10d8-407e-867e-693ac8f474b6	ad3c1798-a0b0-472e-818b-d033e7fdc513
690ccbb7-10d8-407e-867e-693ac8f474b6	a310e89f-ea52-4926-bdc2-f39baa6e805e
690ccbb7-10d8-407e-867e-693ac8f474b6	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
690ccbb7-10d8-407e-867e-693ac8f474b6	04b2ccec-a651-4044-8b0e-079d12d59fdc
690ccbb7-10d8-407e-867e-693ac8f474b6	3155363e-e988-4924-bc05-bd486e7e112a
690ccbb7-10d8-407e-867e-693ac8f474b6	c148c76a-5ab5-44e0-a624-2474d0ad917e
690ccbb7-10d8-407e-867e-693ac8f474b6	4906b6c8-442c-4677-b8c2-62efca9b205d
690ccbb7-10d8-407e-867e-693ac8f474b6	b2c39738-79bc-4109-a45d-cc908acc2811
690ccbb7-10d8-407e-867e-693ac8f474b6	79a0144d-290f-493e-8939-fe28757a47ff
690ccbb7-10d8-407e-867e-693ac8f474b6	96d5ff46-ddca-491c-b4f8-b003abb0156d
690ccbb7-10d8-407e-867e-693ac8f474b6	44401ef6-63ea-4062-90f5-0ee787ec99db
690ccbb7-10d8-407e-867e-693ac8f474b6	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
690ccbb7-10d8-407e-867e-693ac8f474b6	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
690ccbb7-10d8-407e-867e-693ac8f474b6	481657ee-01a2-42f8-a2d1-7aed4a17d389
690ccbb7-10d8-407e-867e-693ac8f474b6	f74ee505-49df-47de-b838-cf6c6c179886
690ccbb7-10d8-407e-867e-693ac8f474b6	a9fd29e0-a32d-419b-a60a-88fd1c261cb8
690ccbb7-10d8-407e-867e-693ac8f474b6	ecb207b2-d893-438a-ac25-620f265ba09b
690ccbb7-10d8-407e-867e-693ac8f474b6	e4153411-e5de-4946-b489-7818b91a4833
690ccbb7-10d8-407e-867e-693ac8f474b6	03a647f9-4276-4ac0-815e-fc1589b4d3d5
690ccbb7-10d8-407e-867e-693ac8f474b6	b2a4a28e-d87e-43ff-b71e-9798156238d3
690ccbb7-10d8-407e-867e-693ac8f474b6	b5767ac6-0737-499e-a334-7075703378c3
690ccbb7-10d8-407e-867e-693ac8f474b6	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
690ccbb7-10d8-407e-867e-693ac8f474b6	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
690ccbb7-10d8-407e-867e-693ac8f474b6	d7dd6eff-5ca5-41f5-8c8b-ca09c284ac36
690ccbb7-10d8-407e-867e-693ac8f474b6	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
690ccbb7-10d8-407e-867e-693ac8f474b6	36875c72-121c-45c1-b3bf-98a2ca977c9c
690ccbb7-10d8-407e-867e-693ac8f474b6	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
690ccbb7-10d8-407e-867e-693ac8f474b6	72753be0-5af1-4b61-baac-66a6dfee8ef5
690ccbb7-10d8-407e-867e-693ac8f474b6	d88664ab-7f12-4e63-bbad-19702b3e0c78
690ccbb7-10d8-407e-867e-693ac8f474b6	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
690ccbb7-10d8-407e-867e-693ac8f474b6	3b8b1665-cd61-4205-83a7-64136e4082ed
690ccbb7-10d8-407e-867e-693ac8f474b6	e266f3a4-7752-4f19-a2b5-bdac839e8364
690ccbb7-10d8-407e-867e-693ac8f474b6	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
690ccbb7-10d8-407e-867e-693ac8f474b6	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
690ccbb7-10d8-407e-867e-693ac8f474b6	f13b0b0f-f0b0-41d3-864f-eea76c5247c7
690ccbb7-10d8-407e-867e-693ac8f474b6	c9507013-2538-4df7-be72-26675e8bdf5a
690ccbb7-10d8-407e-867e-693ac8f474b6	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
690ccbb7-10d8-407e-867e-693ac8f474b6	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
690ccbb7-10d8-407e-867e-693ac8f474b6	0c232ed6-f06b-475c-8fc4-ea764ac94198
690ccbb7-10d8-407e-867e-693ac8f474b6	76065d63-db05-44f2-93fb-2a1d5e6323a0
690ccbb7-10d8-407e-867e-693ac8f474b6	40ae9887-69e6-4d1e-a6b5-db60d72c2734
690ccbb7-10d8-407e-867e-693ac8f474b6	1bf77537-d7b3-4360-b889-16bdfe960fe3
690ccbb7-10d8-407e-867e-693ac8f474b6	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
690ccbb7-10d8-407e-867e-693ac8f474b6	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
690ccbb7-10d8-407e-867e-693ac8f474b6	41c22292-98af-4130-96ad-8ce659c09ba1
690ccbb7-10d8-407e-867e-693ac8f474b6	1845c509-6504-432d-8715-70af97451dd8
690ccbb7-10d8-407e-867e-693ac8f474b6	79e3f601-2a4d-4cea-aa3f-76b96f7cd847
690ccbb7-10d8-407e-867e-693ac8f474b6	3e580006-891e-4f0d-9405-090b326d4801
690ccbb7-10d8-407e-867e-693ac8f474b6	87f0efd1-4424-4553-86a7-f65f96545632
690ccbb7-10d8-407e-867e-693ac8f474b6	835ac7f0-354b-4958-bb8d-f5b6bdda9d00
690ccbb7-10d8-407e-867e-693ac8f474b6	77980af3-e142-452d-a4a9-528ed079f68a
690ccbb7-10d8-407e-867e-693ac8f474b6	575c6f77-4278-41ed-adcd-08d668fa14af
690ccbb7-10d8-407e-867e-693ac8f474b6	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
690ccbb7-10d8-407e-867e-693ac8f474b6	cb3f4f15-9071-4117-81b9-0dae44362a8e
690ccbb7-10d8-407e-867e-693ac8f474b6	56b59e4a-df4e-4506-964f-827d4c903ad2
690ccbb7-10d8-407e-867e-693ac8f474b6	1787210e-425a-4be2-8eca-c495d7b88216
690ccbb7-10d8-407e-867e-693ac8f474b6	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
690ccbb7-10d8-407e-867e-693ac8f474b6	054e676c-a5c5-42f7-92f7-71da6934e2e4
690ccbb7-10d8-407e-867e-693ac8f474b6	508ec53c-a46f-40d6-85cf-e5bd382b49ac
690ccbb7-10d8-407e-867e-693ac8f474b6	f6d780df-6fe3-499f-838c-e4e03e272cfa
690ccbb7-10d8-407e-867e-693ac8f474b6	588cc2a9-8514-4799-a440-741f978e2664
690ccbb7-10d8-407e-867e-693ac8f474b6	e8df783f-847a-4b96-ac63-8067c8a7c2f7
690ccbb7-10d8-407e-867e-693ac8f474b6	4e16ad27-e95b-4e5f-9012-67d66922a729
690ccbb7-10d8-407e-867e-693ac8f474b6	1795a3f7-0ae6-433b-8084-ec469beb8464
690ccbb7-10d8-407e-867e-693ac8f474b6	e58a399b-ee49-4c61-9a2d-9c2457009e43
690ccbb7-10d8-407e-867e-693ac8f474b6	2d3d7169-c033-4ffa-ade7-9381f14af5dd
690ccbb7-10d8-407e-867e-693ac8f474b6	e48fbbf7-b415-4210-b07f-a894e051c8ba
690ccbb7-10d8-407e-867e-693ac8f474b6	cc9a2425-54d6-4d6f-88d9-1703a1d36132
690ccbb7-10d8-407e-867e-693ac8f474b6	5e073cc4-d57a-48ed-8265-7fa20ecf6485
690ccbb7-10d8-407e-867e-693ac8f474b6	ebf16c77-aa7e-4f46-82f4-66880cc21860
690ccbb7-10d8-407e-867e-693ac8f474b6	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
690ccbb7-10d8-407e-867e-693ac8f474b6	478f9fea-420d-4c29-b1d5-7c8354356aac
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	588cc2a9-8514-4799-a440-741f978e2664
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	054e676c-a5c5-42f7-92f7-71da6934e2e4
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	2d3d7169-c033-4ffa-ade7-9381f14af5dd
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	3a348e84-ac5e-4431-8d4f-680df392e7a1
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	6b52df6a-f250-450f-93aa-47ee30c453fe
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	72753be0-5af1-4b61-baac-66a6dfee8ef5
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	5e073cc4-d57a-48ed-8265-7fa20ecf6485
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	f6d780df-6fe3-499f-838c-e4e03e272cfa
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	3408793d-ab33-48e5-8c9b-8e5b6a437e08
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	139aa185-cd60-444c-86a5-02e6d7f80279
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	03a647f9-4276-4ac0-815e-fc1589b4d3d5
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	7d262efb-d4d6-4e23-a457-aa373b0378e6
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	61ef951f-0490-4445-a48f-02d080c97b11
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	36875c72-121c-45c1-b3bf-98a2ca977c9c
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	d88664ab-7f12-4e63-bbad-19702b3e0c78
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	9cc8ce3f-5570-4587-be2f-0ac41261139f
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	cb3f4f15-9071-4117-81b9-0dae44362a8e
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	1ceef10b-b97c-416e-a32e-2ee68c120f07
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	546bed54-fd94-4083-b07a-e4aebc330af8
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	9b626855-d400-4b88-9b60-47758c79d753
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	3e580006-891e-4f0d-9405-090b326d4801
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	96d5ff46-ddca-491c-b4f8-b003abb0156d
71f55d7a-890d-461c-b543-db84588e1536	2d3d7169-c033-4ffa-ade7-9381f14af5dd
71f55d7a-890d-461c-b543-db84588e1536	685c8601-7a6e-415e-b3ee-44ca89042d78
71f55d7a-890d-461c-b543-db84588e1536	3e580006-891e-4f0d-9405-090b326d4801
71f55d7a-890d-461c-b543-db84588e1536	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
71f55d7a-890d-461c-b543-db84588e1536	cb3f4f15-9071-4117-81b9-0dae44362a8e
71f55d7a-890d-461c-b543-db84588e1536	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
71f55d7a-890d-461c-b543-db84588e1536	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
71f55d7a-890d-461c-b543-db84588e1536	575c6f77-4278-41ed-adcd-08d668fa14af
71f55d7a-890d-461c-b543-db84588e1536	f6d780df-6fe3-499f-838c-e4e03e272cfa
71f55d7a-890d-461c-b543-db84588e1536	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
71f55d7a-890d-461c-b543-db84588e1536	fbc2e14a-40ed-47d4-99b4-e197f2662954
71f55d7a-890d-461c-b543-db84588e1536	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
71f55d7a-890d-461c-b543-db84588e1536	9cc8ce3f-5570-4587-be2f-0ac41261139f
71f55d7a-890d-461c-b543-db84588e1536	2b00ed07-ccf8-41c2-9284-022528b93f72
71f55d7a-890d-461c-b543-db84588e1536	e266f3a4-7752-4f19-a2b5-bdac839e8364
71f55d7a-890d-461c-b543-db84588e1536	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
71f55d7a-890d-461c-b543-db84588e1536	5e073cc4-d57a-48ed-8265-7fa20ecf6485
71f55d7a-890d-461c-b543-db84588e1536	e4153411-e5de-4946-b489-7818b91a4833
71f55d7a-890d-461c-b543-db84588e1536	4e16ad27-e95b-4e5f-9012-67d66922a729
71f55d7a-890d-461c-b543-db84588e1536	3155363e-e988-4924-bc05-bd486e7e112a
71f55d7a-890d-461c-b543-db84588e1536	588cc2a9-8514-4799-a440-741f978e2664
71f55d7a-890d-461c-b543-db84588e1536	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
71f55d7a-890d-461c-b543-db84588e1536	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
71f55d7a-890d-461c-b543-db84588e1536	546bed54-fd94-4083-b07a-e4aebc330af8
0769e103-3533-4755-99bb-bde604234a14	478f9fea-420d-4c29-b1d5-7c8354356aac
0769e103-3533-4755-99bb-bde604234a14	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
0769e103-3533-4755-99bb-bde604234a14	45d1df7b-7f7c-45dc-ab84-035f4df5ea5a
0769e103-3533-4755-99bb-bde604234a14	cf599028-a5a8-4dde-9b7b-45ac9bd3fe0e
0769e103-3533-4755-99bb-bde604234a14	5e073cc4-d57a-48ed-8265-7fa20ecf6485
0769e103-3533-4755-99bb-bde604234a14	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
0769e103-3533-4755-99bb-bde604234a14	0e3b495b-8c57-4f0f-99a3-385f65cadb9f
0769e103-3533-4755-99bb-bde604234a14	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
0769e103-3533-4755-99bb-bde604234a14	546bed54-fd94-4083-b07a-e4aebc330af8
0769e103-3533-4755-99bb-bde604234a14	2d3d7169-c033-4ffa-ade7-9381f14af5dd
0769e103-3533-4755-99bb-bde604234a14	3ff1ffb9-72ba-47a2-aec5-4e3da0d29a64
0769e103-3533-4755-99bb-bde604234a14	bbba8073-3ad4-48d9-ad51-f6c1ac0ecf91
0769e103-3533-4755-99bb-bde604234a14	96d5ff46-ddca-491c-b4f8-b003abb0156d
0769e103-3533-4755-99bb-bde604234a14	b5767ac6-0737-499e-a334-7075703378c3
0769e103-3533-4755-99bb-bde604234a14	a310e89f-ea52-4926-bdc2-f39baa6e805e
0769e103-3533-4755-99bb-bde604234a14	d88664ab-7f12-4e63-bbad-19702b3e0c78
0769e103-3533-4755-99bb-bde604234a14	3e580006-891e-4f0d-9405-090b326d4801
0769e103-3533-4755-99bb-bde604234a14	72753be0-5af1-4b61-baac-66a6dfee8ef5
0769e103-3533-4755-99bb-bde604234a14	04b2ccec-a651-4044-8b0e-079d12d59fdc
0769e103-3533-4755-99bb-bde604234a14	e266f3a4-7752-4f19-a2b5-bdac839e8364
0769e103-3533-4755-99bb-bde604234a14	4b152112-4890-4ed1-b9b3-5f1f40225d27
0769e103-3533-4755-99bb-bde604234a14	76065d63-db05-44f2-93fb-2a1d5e6323a0
0769e103-3533-4755-99bb-bde604234a14	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
0769e103-3533-4755-99bb-bde604234a14	1bf77537-d7b3-4360-b889-16bdfe960fe3
0769e103-3533-4755-99bb-bde604234a14	9b626855-d400-4b88-9b60-47758c79d753
0769e103-3533-4755-99bb-bde604234a14	3408793d-ab33-48e5-8c9b-8e5b6a437e08
0769e103-3533-4755-99bb-bde604234a14	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
0769e103-3533-4755-99bb-bde604234a14	3155363e-e988-4924-bc05-bd486e7e112a
0769e103-3533-4755-99bb-bde604234a14	139aa185-cd60-444c-86a5-02e6d7f80279
0769e103-3533-4755-99bb-bde604234a14	588cc2a9-8514-4799-a440-741f978e2664
0769e103-3533-4755-99bb-bde604234a14	e2be6945-5b73-48d4-98b3-c9a3fa3932ce
0769e103-3533-4755-99bb-bde604234a14	7d262efb-d4d6-4e23-a457-aa373b0378e6
0769e103-3533-4755-99bb-bde604234a14	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
0769e103-3533-4755-99bb-bde604234a14	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
0769e103-3533-4755-99bb-bde604234a14	b2a4a28e-d87e-43ff-b71e-9798156238d3
0769e103-3533-4755-99bb-bde604234a14	cb3f4f15-9071-4117-81b9-0dae44362a8e
0769e103-3533-4755-99bb-bde604234a14	16e146e0-9329-40d0-aa3f-b77cf01cc169
0769e103-3533-4755-99bb-bde604234a14	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
0769e103-3533-4755-99bb-bde604234a14	575c6f77-4278-41ed-adcd-08d668fa14af
0769e103-3533-4755-99bb-bde604234a14	f74ee505-49df-47de-b838-cf6c6c179886
0769e103-3533-4755-99bb-bde604234a14	03a647f9-4276-4ac0-815e-fc1589b4d3d5
0769e103-3533-4755-99bb-bde604234a14	fbc2e14a-40ed-47d4-99b4-e197f2662954
0769e103-3533-4755-99bb-bde604234a14	d836900f-8d4d-4bba-af92-7f7ed137ac1f
0769e103-3533-4755-99bb-bde604234a14	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
0769e103-3533-4755-99bb-bde604234a14	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
0769e103-3533-4755-99bb-bde604234a14	788f3fe8-fa72-437d-8e63-34ecd792b4fb
0769e103-3533-4755-99bb-bde604234a14	054e676c-a5c5-42f7-92f7-71da6934e2e4
0769e103-3533-4755-99bb-bde604234a14	a876a63a-8504-451f-9f53-80e6c5354d5f
0769e103-3533-4755-99bb-bde604234a14	4e16ad27-e95b-4e5f-9012-67d66922a729
0769e103-3533-4755-99bb-bde604234a14	5da88a9e-1666-451d-9ebe-b0088ec04bd3
0769e103-3533-4755-99bb-bde604234a14	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
0769e103-3533-4755-99bb-bde604234a14	3b8b1665-cd61-4205-83a7-64136e4082ed
0769e103-3533-4755-99bb-bde604234a14	ecb207b2-d893-438a-ac25-620f265ba09b
0769e103-3533-4755-99bb-bde604234a14	87f0efd1-4424-4553-86a7-f65f96545632
0769e103-3533-4755-99bb-bde604234a14	e4153411-e5de-4946-b489-7818b91a4833
0769e103-3533-4755-99bb-bde604234a14	f6d780df-6fe3-499f-838c-e4e03e272cfa
0769e103-3533-4755-99bb-bde604234a14	46a833a2-7318-4a73-b7d9-ebda33fa1b7d
0769e103-3533-4755-99bb-bde604234a14	6b52df6a-f250-450f-93aa-47ee30c453fe
0769e103-3533-4755-99bb-bde604234a14	c148c76a-5ab5-44e0-a624-2474d0ad917e
0769e103-3533-4755-99bb-bde604234a14	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
0769e103-3533-4755-99bb-bde604234a14	1787210e-425a-4be2-8eca-c495d7b88216
0769e103-3533-4755-99bb-bde604234a14	9cc8ce3f-5570-4587-be2f-0ac41261139f
0769e103-3533-4755-99bb-bde604234a14	e8df783f-847a-4b96-ac63-8067c8a7c2f7
0769e103-3533-4755-99bb-bde604234a14	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
0769e103-3533-4755-99bb-bde604234a14	41c22292-98af-4130-96ad-8ce659c09ba1
0769e103-3533-4755-99bb-bde604234a14	78ec5482-6cbc-4f1c-b8c7-0a2c7a33822f
1943eb9f-af8d-4663-b4e0-6e339fee5151	61ef951f-0490-4445-a48f-02d080c97b11
1943eb9f-af8d-4663-b4e0-6e339fee5151	8be38951-6ab1-4b2d-a6ed-d9fe441d09ec
1943eb9f-af8d-4663-b4e0-6e339fee5151	3a348e84-ac5e-4431-8d4f-680df392e7a1
1943eb9f-af8d-4663-b4e0-6e339fee5151	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
1943eb9f-af8d-4663-b4e0-6e339fee5151	c148c76a-5ab5-44e0-a624-2474d0ad917e
1943eb9f-af8d-4663-b4e0-6e339fee5151	efd90c49-fd9a-4c95-b1d7-4f8c3cd5bdbf
1943eb9f-af8d-4663-b4e0-6e339fee5151	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
1943eb9f-af8d-4663-b4e0-6e339fee5151	2d3d7169-c033-4ffa-ade7-9381f14af5dd
1943eb9f-af8d-4663-b4e0-6e339fee5151	16e146e0-9329-40d0-aa3f-b77cf01cc169
1943eb9f-af8d-4663-b4e0-6e339fee5151	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
1943eb9f-af8d-4663-b4e0-6e339fee5151	7f8b4695-fd9f-48a6-8ba9-78dee7ff401d
1943eb9f-af8d-4663-b4e0-6e339fee5151	575c6f77-4278-41ed-adcd-08d668fa14af
1943eb9f-af8d-4663-b4e0-6e339fee5151	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
1943eb9f-af8d-4663-b4e0-6e339fee5151	f6d780df-6fe3-499f-838c-e4e03e272cfa
1943eb9f-af8d-4663-b4e0-6e339fee5151	9d3d3ca5-9fbc-447f-aab9-ddf9e7bdcc34
1943eb9f-af8d-4663-b4e0-6e339fee5151	96d5ff46-ddca-491c-b4f8-b003abb0156d
1943eb9f-af8d-4663-b4e0-6e339fee5151	3e580006-891e-4f0d-9405-090b326d4801
1943eb9f-af8d-4663-b4e0-6e339fee5151	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
1943eb9f-af8d-4663-b4e0-6e339fee5151	6b52df6a-f250-450f-93aa-47ee30c453fe
1943eb9f-af8d-4663-b4e0-6e339fee5151	139aa185-cd60-444c-86a5-02e6d7f80279
1943eb9f-af8d-4663-b4e0-6e339fee5151	3408793d-ab33-48e5-8c9b-8e5b6a437e08
1943eb9f-af8d-4663-b4e0-6e339fee5151	d88664ab-7f12-4e63-bbad-19702b3e0c78
1943eb9f-af8d-4663-b4e0-6e339fee5151	1ceef10b-b97c-416e-a32e-2ee68c120f07
1943eb9f-af8d-4663-b4e0-6e339fee5151	03a647f9-4276-4ac0-815e-fc1589b4d3d5
1943eb9f-af8d-4663-b4e0-6e339fee5151	e266f3a4-7752-4f19-a2b5-bdac839e8364
1943eb9f-af8d-4663-b4e0-6e339fee5151	d42335c2-4fcb-41f6-9d4f-0843fe3cce6f
1943eb9f-af8d-4663-b4e0-6e339fee5151	588cc2a9-8514-4799-a440-741f978e2664
1943eb9f-af8d-4663-b4e0-6e339fee5151	546bed54-fd94-4083-b07a-e4aebc330af8
1943eb9f-af8d-4663-b4e0-6e339fee5151	054e676c-a5c5-42f7-92f7-71da6934e2e4
1943eb9f-af8d-4663-b4e0-6e339fee5151	e6c1b17f-fc17-4aea-ae2f-8a710bb67e9e
1943eb9f-af8d-4663-b4e0-6e339fee5151	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
1943eb9f-af8d-4663-b4e0-6e339fee5151	3588e17a-b2ad-42ef-8275-ac0fc1165376
1943eb9f-af8d-4663-b4e0-6e339fee5151	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
1943eb9f-af8d-4663-b4e0-6e339fee5151	7d262efb-d4d6-4e23-a457-aa373b0378e6
1943eb9f-af8d-4663-b4e0-6e339fee5151	72753be0-5af1-4b61-baac-66a6dfee8ef5
1943eb9f-af8d-4663-b4e0-6e339fee5151	339c5c4e-61e3-4786-a0e2-c6857e34a0aa
1943eb9f-af8d-4663-b4e0-6e339fee5151	5e073cc4-d57a-48ed-8265-7fa20ecf6485
1943eb9f-af8d-4663-b4e0-6e339fee5151	9b626855-d400-4b88-9b60-47758c79d753
1943eb9f-af8d-4663-b4e0-6e339fee5151	36875c72-121c-45c1-b3bf-98a2ca977c9c
1943eb9f-af8d-4663-b4e0-6e339fee5151	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
1943eb9f-af8d-4663-b4e0-6e339fee5151	9cc8ce3f-5570-4587-be2f-0ac41261139f
1943eb9f-af8d-4663-b4e0-6e339fee5151	cb3f4f15-9071-4117-81b9-0dae44362a8e
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	685c8601-7a6e-415e-b3ee-44ca89042d78
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	3155363e-e988-4924-bc05-bd486e7e112a
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	e0e953ea-7f04-4dee-9b98-89ddab0f7d59
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	54cd4d38-9ba3-4df1-9b97-b02309fbfef5
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	588cc2a9-8514-4799-a440-741f978e2664
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	c9507013-2538-4df7-be72-26675e8bdf5a
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	81e401c2-addf-4c23-bec8-d75c16f0300e
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	77980af3-e142-452d-a4a9-528ed079f68a
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	48abc724-9328-4099-90e9-a9e461470768
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	1ee805a1-36f1-4c81-b097-8ad3e1e04498
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	5ded06ed-cbe5-45f7-9ac1-a1465d87bbc6
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	546bed54-fd94-4083-b07a-e4aebc330af8
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	4e8ed7d3-b143-4da6-93b7-dc757c5e66cc
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	2b00ed07-ccf8-41c2-9284-022528b93f72
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	e718eaea-08ce-4800-9fc6-85d91e7a5b0c
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	d836900f-8d4d-4bba-af92-7f7ed137ac1f
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	fbc2e14a-40ed-47d4-99b4-e197f2662954
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	5e073cc4-d57a-48ed-8265-7fa20ecf6485
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	3e580006-891e-4f0d-9405-090b326d4801
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	d1e6588a-2827-49ab-99b7-fb293dd74ec4
30b0d69b-aca4-41a3-9e0d-008f01713c44	588cc2a9-8514-4799-a440-741f978e2664
30b0d69b-aca4-41a3-9e0d-008f01713c44	1de3b599-d380-4b03-9db6-0b57ca587ab0
30b0d69b-aca4-41a3-9e0d-008f01713c44	3325d0e4-9594-46d5-9c31-a9263abac0fc
baecd215-a32e-4aab-8420-c60757f39524	96ea1fa4-80b4-4d00-b43b-fbf3c8c213a4
baecd215-a32e-4aab-8420-c60757f39524	c148c76a-5ab5-44e0-a624-2474d0ad917e
baecd215-a32e-4aab-8420-c60757f39524	4fd16c61-b9aa-4e47-b004-11efed9d836e
baecd215-a32e-4aab-8420-c60757f39524	8a2a6ab3-f89f-4c3f-9859-958162bee50a
baecd215-a32e-4aab-8420-c60757f39524	9ee69519-c71f-4f98-b7f5-ff68d0e78fc2
baecd215-a32e-4aab-8420-c60757f39524	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
baecd215-a32e-4aab-8420-c60757f39524	3e580006-891e-4f0d-9405-090b326d4801
baecd215-a32e-4aab-8420-c60757f39524	c913cb4c-f389-481c-a8d9-b2d9676c828f
baecd215-a32e-4aab-8420-c60757f39524	18fe09d3-55b4-4dc0-a20a-e4bba4acc36b
baecd215-a32e-4aab-8420-c60757f39524	ee97bac0-7af1-4dfc-b902-93d2900cb19d
baecd215-a32e-4aab-8420-c60757f39524	5e073cc4-d57a-48ed-8265-7fa20ecf6485
baecd215-a32e-4aab-8420-c60757f39524	e84f1776-eee3-4252-ba72-9d58b39f8749
baecd215-a32e-4aab-8420-c60757f39524	546bed54-fd94-4083-b07a-e4aebc330af8
baecd215-a32e-4aab-8420-c60757f39524	61bbfac2-438d-490a-899a-ac9ea1b725dc
baecd215-a32e-4aab-8420-c60757f39524	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
baecd215-a32e-4aab-8420-c60757f39524	cb3f4f15-9071-4117-81b9-0dae44362a8e
baecd215-a32e-4aab-8420-c60757f39524	3b29dba0-5dc0-48f1-af3b-1cc18419c11b
baecd215-a32e-4aab-8420-c60757f39524	5979d873-f135-43e0-817f-a3b69bd44799
baecd215-a32e-4aab-8420-c60757f39524	b8ad0058-54b2-45d0-bfaf-1dbf9a73a1fc
baecd215-a32e-4aab-8420-c60757f39524	f32143eb-4f97-484c-8b2d-feebe4b945cb
baecd215-a32e-4aab-8420-c60757f39524	47f4e37d-cb3d-489c-89bb-eb13aaf30ce3
baecd215-a32e-4aab-8420-c60757f39524	0c726c06-92ea-497b-a725-b663a96db909
baecd215-a32e-4aab-8420-c60757f39524	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
baecd215-a32e-4aab-8420-c60757f39524	ad3c1798-a0b0-472e-818b-d033e7fdc513
baecd215-a32e-4aab-8420-c60757f39524	d6ae2b65-debd-4b40-bc36-db5eedb73214
baecd215-a32e-4aab-8420-c60757f39524	f6d780df-6fe3-499f-838c-e4e03e272cfa
30b0d69b-aca4-41a3-9e0d-008f01713c44	79a6fbd9-b64b-400b-a9d9-7db9bb9e4f86
30b0d69b-aca4-41a3-9e0d-008f01713c44	546bed54-fd94-4083-b07a-e4aebc330af8
30b0d69b-aca4-41a3-9e0d-008f01713c44	3e580006-891e-4f0d-9405-090b326d4801
30b0d69b-aca4-41a3-9e0d-008f01713c44	551f4e9f-bbcd-4488-b332-880ab4ef8a96
30b0d69b-aca4-41a3-9e0d-008f01713c44	179da078-a1d4-4cb0-a361-ea05a72b5d66
30b0d69b-aca4-41a3-9e0d-008f01713c44	f36f36d1-80f1-4ae1-9cc7-5ab13160e69b
30b0d69b-aca4-41a3-9e0d-008f01713c44	004b5ad5-9a51-4eab-bf45-b463c896f617
30b0d69b-aca4-41a3-9e0d-008f01713c44	cb3f4f15-9071-4117-81b9-0dae44362a8e
30b0d69b-aca4-41a3-9e0d-008f01713c44	3cc6a15e-2a39-4a12-8cb6-ba23b4e14f30
30b0d69b-aca4-41a3-9e0d-008f01713c44	5ea91f0b-8bde-451b-8655-e461f9a3a5ee
30b0d69b-aca4-41a3-9e0d-008f01713c44	d6c6afc7-d7c7-4312-a8a8-5cf33f29cef8
30b0d69b-aca4-41a3-9e0d-008f01713c44	5e073cc4-d57a-48ed-8265-7fa20ecf6485
30b0d69b-aca4-41a3-9e0d-008f01713c44	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	96d5ff46-ddca-491c-b4f8-b003abb0156d
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	2b00ed07-ccf8-41c2-9284-022528b93f72
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	3e580006-891e-4f0d-9405-090b326d4801
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	2d3d7169-c033-4ffa-ade7-9381f14af5dd
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	f6d780df-6fe3-499f-838c-e4e03e272cfa
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	fbc2e14a-40ed-47d4-99b4-e197f2662954
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	cb3f4f15-9071-4117-81b9-0dae44362a8e
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	546bed54-fd94-4083-b07a-e4aebc330af8
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	3155363e-e988-4924-bc05-bd486e7e112a
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
afdbe3af-7467-467f-b196-283fa780a43d	546bed54-fd94-4083-b07a-e4aebc330af8
afdbe3af-7467-467f-b196-283fa780a43d	3e580006-891e-4f0d-9405-090b326d4801
afdbe3af-7467-467f-b196-283fa780a43d	9eccf5a3-efee-4569-95e4-2a6ab3c086d8
afdbe3af-7467-467f-b196-283fa780a43d	2b00ed07-ccf8-41c2-9284-022528b93f72
afdbe3af-7467-467f-b196-283fa780a43d	2e8b5582-cd4a-43ec-b51c-7ba47dc9388f
afdbe3af-7467-467f-b196-283fa780a43d	dc326194-a9f6-4fa8-9bb9-e17e853f2c64
afdbe3af-7467-467f-b196-283fa780a43d	f6d780df-6fe3-499f-838c-e4e03e272cfa
afdbe3af-7467-467f-b196-283fa780a43d	38f8ef44-1468-4b1a-aa91-36fe8cb89a17
afdbe3af-7467-467f-b196-283fa780a43d	3155363e-e988-4924-bc05-bd486e7e112a
afdbe3af-7467-467f-b196-283fa780a43d	5e073cc4-d57a-48ed-8265-7fa20ecf6485
afdbe3af-7467-467f-b196-283fa780a43d	cb3f4f15-9071-4117-81b9-0dae44362a8e
afdbe3af-7467-467f-b196-283fa780a43d	4d6cedc2-8a19-47ef-bb2a-cd61ca50eaeb
afdbe3af-7467-467f-b196-283fa780a43d	96d5ff46-ddca-491c-b4f8-b003abb0156d
afdbe3af-7467-467f-b196-283fa780a43d	2d3d7169-c033-4ffa-ade7-9381f14af5dd
afdbe3af-7467-467f-b196-283fa780a43d	fbc2e14a-40ed-47d4-99b4-e197f2662954
afdbe3af-7467-467f-b196-283fa780a43d	588cc2a9-8514-4799-a440-741f978e2664
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	c6d54f91-222c-4d3b-aa9c-e09581a6a16b
4d106962-d7c6-4bc7-a0da-12baabdff2ea	c6d54f91-222c-4d3b-aa9c-e09581a6a16b
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	c6d54f91-222c-4d3b-aa9c-e09581a6a16b
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	054e676c-a5c5-42f7-92f7-71da6934e2e4
4d106962-d7c6-4bc7-a0da-12baabdff2ea	054e676c-a5c5-42f7-92f7-71da6934e2e4
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	054e676c-a5c5-42f7-92f7-71da6934e2e4
\.


--
-- Data for Name: roles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.roles (id, organization_id, name, description, is_system_role, is_active, created_at, updated_at) FROM stdin;
a8072f1b-93a4-4721-b6ce-679b0c716e6c	10000000-0000-4000-8000-000000000001	SCHOOL_OWNER	Full control over the organization and all school operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
e65a6403-f86d-4204-a628-e09f6fb6f0a5	10000000-0000-4000-8000-000000000001	SCHOOL_ADMINISTRATOR	Administrative and operational management of the school	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
db936cdc-98a9-4f7f-ad96-20d8c620ef00	10000000-0000-4000-8000-000000000001	PRINCIPAL	Academic and school-wide operational oversight	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
33c0d1dc-3fb7-4c91-a62c-270ef701d0fd	10000000-0000-4000-8000-000000000001	VICE_PRINCIPAL	Academic and operational management with delegated authority	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	TEACHER	Teaching, assessment, attendance and assigned academic operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
ec7d618a-b841-47bc-8e46-d9de65d1f652	10000000-0000-4000-8000-000000000001	CLASS_TEACHER	Teacher responsibilities plus class-level management	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
76744ec7-83bb-427e-b127-803da383777b	10000000-0000-4000-8000-000000000001	ACCOUNTANT	Fees, payments, receipts and financial reporting	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
c85471ae-f217-4468-8c3c-7a4f5d84b7a3	10000000-0000-4000-8000-000000000001	FRONT_DESK	Front-office student, parent and basic school operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
0951178d-e533-4055-9912-407e943d059e	10000000-0000-4000-8000-000000000001	HR_MANAGER	Staff and user administration	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
5d231e6d-984f-4269-82e8-2ddbb9dc4815	10000000-0000-4000-8000-000000000001	LIBRARIAN	Library operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	10000000-0000-4000-8000-000000000001	PARENT	Access to the parent's linked children and related information	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
f7c90f8d-39ec-4edb-8be5-9c6e163a4d12	10000000-0000-4000-8000-000000000001	STUDENT	Access to the student's own academic and school information	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
5ead782a-3c12-45e1-9169-e1d7b61cf128	10000000-0000-4000-8000-000000000002	SCHOOL_OWNER	Full control over the organization and all school operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
77f7b59f-36cc-4532-a4e1-0fea878069cc	10000000-0000-4000-8000-000000000002	SCHOOL_ADMINISTRATOR	Administrative and operational management of the school	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
8edf598a-08e2-4909-8785-de7ccca710ae	10000000-0000-4000-8000-000000000002	PRINCIPAL	Academic and school-wide operational oversight	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
9b49985c-6265-427d-9427-63f1cac74097	10000000-0000-4000-8000-000000000002	VICE_PRINCIPAL	Academic and operational management with delegated authority	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
9d574856-421a-49ad-abce-151ed4988d7e	10000000-0000-4000-8000-000000000002	TEACHER	Teaching, assessment, attendance and assigned academic operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
bbc7e005-7058-44ea-a2b1-7bff9947f4ba	10000000-0000-4000-8000-000000000002	CLASS_TEACHER	Teacher responsibilities plus class-level management	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
35a629c2-9dc2-477d-a1a4-3205e7bd28e0	10000000-0000-4000-8000-000000000002	ACCOUNTANT	Fees, payments, receipts and financial reporting	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
41519a4a-1392-42c5-96ac-b6474213e230	10000000-0000-4000-8000-000000000002	FRONT_DESK	Front-office student, parent and basic school operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
61346708-7028-40dc-aa80-63e8a0e0701b	10000000-0000-4000-8000-000000000002	HR_MANAGER	Staff and user administration	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
1dc07e38-e0fc-4e05-a06c-ee689d7513cd	10000000-0000-4000-8000-000000000002	LIBRARIAN	Library operations	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
4d106962-d7c6-4bc7-a0da-12baabdff2ea	10000000-0000-4000-8000-000000000002	PARENT	Access to the parent's linked children and related information	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
d6b96737-2121-4171-9d52-cee3b3792ffe	10000000-0000-4000-8000-000000000002	STUDENT	Access to the student's own academic and school information	t	t	2026-10-01 12:26:30.268391+01	2026-10-01 12:26:30.268391+01
8f782415-9c62-4acf-a47b-25b327a07601	5d341369-4db2-4715-b320-af88032b233b	SCHOOL_OWNER	Full control over this school and its users	t	t	2026-10-07 23:00:11.947104+01	2026-10-07 23:00:11.947104+01
1c8044ec-bc28-456b-851b-28634690e1c0	62efdf94-efb5-4af4-93d5-12ca880dcc77	SCHOOL_OWNER	Full control over this school and its users	t	t	2026-11-21 11:29:52.314488+01	2026-11-21 11:29:52.314488+01
fdd0b2bb-bc7a-4c88-bcb1-7796881757a3	62efdf94-efb5-4af4-93d5-12ca880dcc77	SCHOOL_ADMINISTRATOR	Administrative and operational management of the school	f	t	2026-11-21 11:30:30.81414+01	2026-11-21 11:30:30.81414+01
690ccbb7-10d8-407e-867e-693ac8f474b6	62efdf94-efb5-4af4-93d5-12ca880dcc77	PRINCIPAL	Academic and school-wide operational oversight	f	t	2026-11-21 11:30:31.040315+01	2026-11-21 11:30:31.040315+01
0769e103-3533-4755-99bb-bde604234a14	62efdf94-efb5-4af4-93d5-12ca880dcc77	VICE_PRINCIPAL	Academic and operational management with delegated authority	f	t	2026-11-21 11:30:31.129945+01	2026-11-21 11:30:31.129945+01
92ae0f4f-bf82-4cbd-ba26-60beffbb24c9	62efdf94-efb5-4af4-93d5-12ca880dcc77	TEACHER	Teaching, assessment, attendance and assigned academic operations	f	t	2026-11-21 11:30:31.271122+01	2026-11-21 11:30:31.271122+01
1943eb9f-af8d-4663-b4e0-6e339fee5151	62efdf94-efb5-4af4-93d5-12ca880dcc77	CLASS_TEACHER	Teacher responsibilities plus class-level management	f	t	2026-11-21 11:30:31.365355+01	2026-11-21 11:30:31.365355+01
1d0127b0-ab39-4bf9-96d6-4f6cb02efe7f	62efdf94-efb5-4af4-93d5-12ca880dcc77	ACCOUNTANT	Fees, payments, receipts and financial reporting	f	t	2026-11-21 11:30:31.426732+01	2026-11-21 11:30:31.426732+01
71f55d7a-890d-461c-b543-db84588e1536	62efdf94-efb5-4af4-93d5-12ca880dcc77	FRONT_DESK	Front-office student, parent and basic school operations	f	t	2026-11-21 11:30:31.481261+01	2026-11-21 11:30:31.481261+01
baecd215-a32e-4aab-8420-c60757f39524	62efdf94-efb5-4af4-93d5-12ca880dcc77	HR_MANAGER	Staff and user administration	f	t	2026-11-21 11:30:31.539931+01	2026-11-21 11:30:31.539931+01
30b0d69b-aca4-41a3-9e0d-008f01713c44	62efdf94-efb5-4af4-93d5-12ca880dcc77	LIBRARIAN	Library operations	f	t	2026-11-21 11:30:31.607927+01	2026-11-21 11:30:31.607927+01
4c0ad0e5-8b5b-43de-bdb2-f246bb4b71f9	62efdf94-efb5-4af4-93d5-12ca880dcc77	PARENT	Access to the parent's linked children and related information	f	t	2026-11-21 11:30:31.65509+01	2026-11-21 11:30:31.65509+01
afdbe3af-7467-467f-b196-283fa780a43d	62efdf94-efb5-4af4-93d5-12ca880dcc77	STUDENT	Access to the student's own academic and school information	f	t	2026-11-21 11:30:31.704759+01	2026-11-21 11:30:31.704759+01
\.


--
-- Data for Name: schedule_public_settings; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.schedule_public_settings (id, organization_id, branch_id, public_timetable_enabled, public_show_teacher_names, public_show_room_names, public_timetable_search_engine_indexing, public_assessments_enabled, public_assessments_show_invigilator_names, public_assessments_show_venues, public_assessments_search_engine_indexing, updated_by, updated_at) FROM stdin;
369417b3-5b01-4c2c-970f-ad01410db662	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	f	f	f	f	f	t	t	f	30000000-0000-4000-8000-000000000011	2026-11-16 10:37:53.30737+01
\.


--
-- Data for Name: score_override_logs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.score_override_logs (id, student_score_id, overridden_by, previous_score, new_score, reason, logged_at) FROM stdin;
\.


--
-- Data for Name: student_bills; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.student_bills (id, student_profile_id, fee_structure_id, total_amount, amount_paid, balance_due, status, created_at, updated_at) FROM stdin;
25715e59-2bad-4bce-90fe-c33a11525dd8	e6d91f6c-cca9-40af-80ac-c0c239818f0e	a4000000-0000-4000-8000-000000000004	30000.00	0.00	30000.00	PENDING	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01
7d8893eb-2988-49e5-b673-61a15254c78d	ba838d00-26cc-419f-beb7-721502733f6a	a4000000-0000-4000-8000-000000000003	180000.00	0.00	180000.00	PENDING	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01
e2cf7e0b-8f57-4312-bc32-45e1ab9e8a2a	ba838d00-26cc-419f-beb7-721502733f6a	a4000000-0000-4000-8000-000000000004	30000.00	0.00	30000.00	PENDING	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01
b73ba3e3-7f40-4b7e-953f-b71ecf31af13	e6d91f6c-cca9-40af-80ac-c0c239818f0e	a4000000-0000-4000-8000-000000000003	180000.00	180000.00	0.00	PAID	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01
2fbccab9-4731-4907-8b09-c07138b02487	b0000000-0000-4000-8000-000000000002	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
b204b63c-887f-414c-b981-24cd9ae3bc17	b0000000-0000-4000-8000-000000000002	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
fd95d61d-dddd-4114-ac27-f99ea3ae3927	b0000000-0000-4000-8000-000000000003	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
07d407d4-3603-4d8e-a066-dae91c86238c	b0000000-0000-4000-8000-000000000003	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
eebaae3d-085b-4b88-afd1-4141aadd0b2b	b0000000-0000-4000-8000-000000000005	a4000000-0000-4000-8000-000000000003	180000.00	0.00	180000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
84f7cad9-a028-463a-908a-af4f018988c2	b0000000-0000-4000-8000-000000000005	a4000000-0000-4000-8000-000000000004	30000.00	0.00	30000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
b52f6e5f-b4d4-4d38-89fa-c072ff74588e	b0000000-0000-4000-8000-000000000004	a4000000-0000-4000-8000-000000000003	180000.00	0.00	180000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
ac18f60b-21b0-4628-b3b1-60b0d243ff06	b0000000-0000-4000-8000-000000000004	a4000000-0000-4000-8000-000000000004	30000.00	0.00	30000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
0a599919-83a9-431f-9918-753ca7577f5c	b0000000-0000-4000-8000-000000000001	a4000000-0000-4000-8000-000000000003	180000.00	0.00	180000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
9747c593-a33b-4e58-8433-16bf4278cb96	b0000000-0000-4000-8000-000000000001	a4000000-0000-4000-8000-000000000004	30000.00	0.00	30000.00	PENDING	2026-10-20 18:45:28.989365+01	2026-10-20 18:45:28.989365+01
30d42198-c5bf-4be0-bc86-fc8e6b9e83e7	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 09:59:57.800777+01	2026-11-16 09:59:57.800777+01
5ab876a5-2d1d-43ec-ae82-e641086cba79	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 09:59:57.800777+01	2026-11-16 09:59:57.800777+01
532e549a-e39a-4be8-8649-80f9b01867b0	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:01:10.344278+01	2026-11-16 10:01:10.344278+01
d2140e1a-e06c-4bc3-9f78-1a5c72868ad6	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:01:10.344278+01	2026-11-16 10:01:10.344278+01
1787b0e4-d5c4-4512-9e0a-d66071256d5e	4d374cc9-1628-4ab5-9757-33e69000a06c	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:05:46.046869+01	2026-11-16 10:05:46.046869+01
dfe298fe-4dee-481e-affe-793b75d45a25	4d374cc9-1628-4ab5-9757-33e69000a06c	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:05:46.046869+01	2026-11-16 10:05:46.046869+01
7df544cf-0023-460d-adbd-ac1f1cd9d95f	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:05:46.303511+01	2026-11-16 10:05:46.303511+01
873dbd7c-afee-4938-a72a-91a4eea4bebb	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:05:46.303511+01	2026-11-16 10:05:46.303511+01
2a61c8fa-f1a9-4af3-a352-d098c8893b58	20e321c1-50ab-4716-b200-73829065e1bd	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:09:00.568446+01	2026-11-16 10:09:00.568446+01
da153064-68e0-4b2d-b11f-e94854de2ef9	20e321c1-50ab-4716-b200-73829065e1bd	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:09:00.568446+01	2026-11-16 10:09:00.568446+01
4518bc71-8c1c-405e-ab5c-94fbbf5d89ea	0c22d163-fd3a-4473-b9b4-ffb70704c87f	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:09:00.636294+01	2026-11-16 10:09:00.636294+01
770e6905-249b-4c8f-aab9-c86cd7950d7e	0c22d163-fd3a-4473-b9b4-ffb70704c87f	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:09:00.636294+01	2026-11-16 10:09:00.636294+01
04993b36-422f-4f6f-88b9-1c70cb972b69	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:13:56.143017+01	2026-11-16 10:13:56.143017+01
41d99107-9f96-4a69-a532-d49313bbab80	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:13:56.143017+01	2026-11-16 10:13:56.143017+01
a3a431f5-dc6c-4406-b505-72ef0c116eec	6447d31a-ca66-4ca9-a66c-46b844e4f77f	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:13:56.435917+01	2026-11-16 10:13:56.435917+01
83000379-e07e-4a68-9e8b-4a50c95d3e97	6447d31a-ca66-4ca9-a66c-46b844e4f77f	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:13:56.435917+01	2026-11-16 10:13:56.435917+01
9c55eba3-d4a0-4cd7-863f-7cacd079cd26	c264cdee-8e19-499c-8652-4dfac4d8fdb8	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:16:56.916012+01	2026-11-16 10:16:56.916012+01
3d9217e0-db8f-4a25-acf3-fac6cce95a5b	c264cdee-8e19-499c-8652-4dfac4d8fdb8	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:16:56.916012+01	2026-11-16 10:16:56.916012+01
3eeced26-9132-4a48-96a2-bc2b7c253829	e5813d5e-28d7-4900-85a0-70198cf5a06d	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:16:56.995329+01	2026-11-16 10:16:56.995329+01
410a1ecb-803f-4900-8ce3-ec0f9644946f	e5813d5e-28d7-4900-85a0-70198cf5a06d	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:16:56.995329+01	2026-11-16 10:16:56.995329+01
67978084-b55e-4bdb-aaa1-a6613438d17b	ec8719f3-1716-45f0-9919-d1a6749d72da	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:20:52.206738+01	2026-11-16 10:20:52.206738+01
85f84204-ca5e-45e5-a077-2d432d362c39	ec8719f3-1716-45f0-9919-d1a6749d72da	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:20:52.206738+01	2026-11-16 10:20:52.206738+01
0563ed03-5f66-43fc-a3c4-57bc6741e081	9672633a-bb86-4696-846b-5b81ffa4d164	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:20:52.545397+01	2026-11-16 10:20:52.545397+01
14fac9cb-9d5d-4cd5-96e8-8d4c76c55337	9672633a-bb86-4696-846b-5b81ffa4d164	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:20:52.545397+01	2026-11-16 10:20:52.545397+01
b80e8988-af39-4535-8fd1-3cbd5af31a3c	e39c474a-0239-4d78-9cc1-0e29f85fa312	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:24:19.010822+01	2026-11-16 10:24:19.010822+01
0b2454a8-23f7-482b-92a4-d823b3be77c4	e39c474a-0239-4d78-9cc1-0e29f85fa312	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:24:19.010822+01	2026-11-16 10:24:19.010822+01
af3f4be9-4e8a-4d10-aed0-e9f3ae754bca	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:24:19.071482+01	2026-11-16 10:24:19.071482+01
ea9653d3-b95f-49c7-9c55-9d3a4b172e0f	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:24:19.071482+01	2026-11-16 10:24:19.071482+01
710edb3c-1e0d-4891-8c86-02b5cbd01aeb	11d44565-4739-489f-8908-d27315fd0a62	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:27:00.488388+01	2026-11-16 10:27:00.488388+01
4ef4651f-2ac4-458d-b5e5-461f0add9ce7	11d44565-4739-489f-8908-d27315fd0a62	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:27:00.488388+01	2026-11-16 10:27:00.488388+01
be3c4c55-c823-48cd-b309-9532cb974c4d	3e8093e2-c99f-4d03-8412-5f353bb78608	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:27:00.538764+01	2026-11-16 10:27:00.538764+01
6e5be401-e95f-48b3-8a49-ce3799e87b1b	3e8093e2-c99f-4d03-8412-5f353bb78608	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:27:00.538764+01	2026-11-16 10:27:00.538764+01
3ceebe5a-396e-4794-b34b-d374581916c1	f8fc2781-f4ff-494e-ad18-3065eb74ea65	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:31:54.096102+01	2026-11-16 10:31:54.096102+01
6bc90b75-6e5c-46cc-8f11-6bf3608415e9	f8fc2781-f4ff-494e-ad18-3065eb74ea65	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:31:54.096102+01	2026-11-16 10:31:54.096102+01
76e973bd-ec55-4178-8660-0514cbb783d3	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:31:54.209597+01	2026-11-16 10:31:54.209597+01
d9bbd35f-464a-4480-a304-a54c3757110e	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:31:54.209597+01	2026-11-16 10:31:54.209597+01
ae62642b-feef-4271-9795-b54dc9695c8d	55fcff83-603a-46b2-a45a-5ae7fb886596	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:37:50.304944+01	2026-11-16 10:37:50.304944+01
a4c9aec9-382c-4bbb-86cf-a4e0ceec7e6e	55fcff83-603a-46b2-a45a-5ae7fb886596	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:37:50.304944+01	2026-11-16 10:37:50.304944+01
a1e752d2-3035-4302-a365-494d63e76189	c8d86d0a-7d94-47e3-ab0d-4cb09a6f81eb	a4000000-0000-4000-8000-000000000001	120000.00	0.00	120000.00	PENDING	2026-11-16 10:37:50.397591+01	2026-11-16 10:37:50.397591+01
72a1396e-62f2-48b6-9896-910c8dabdf52	c8d86d0a-7d94-47e3-ab0d-4cb09a6f81eb	a4000000-0000-4000-8000-000000000002	25000.00	0.00	25000.00	PENDING	2026-11-16 10:37:50.397591+01	2026-11-16 10:37:50.397591+01
\.


--
-- Data for Name: student_enrollment_histories; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.student_enrollment_histories (id, student_profile_id, class_section_id, academic_session_id, transferred_at) FROM stdin;
c0000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000001	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000002	b0000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000003	b0000000-0000-4000-8000-000000000003	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000004	b0000000-0000-4000-8000-000000000004	80000000-0000-4000-8000-000000000003	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000005	b0000000-0000-4000-8000-000000000005	80000000-0000-4000-8000-000000000003	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000006	b0000000-0000-4000-8000-000000000006	80000000-0000-4000-8000-000000000005	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000007	b0000000-0000-4000-8000-000000000007	80000000-0000-4000-8000-000000000006	50000000-0000-4000-8000-000000000002	2026-10-01 10:57:34.529927+01
c0000000-0000-4000-8000-000000000101	b0000000-0000-4000-8000-000000000101	80000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	2026-10-01 10:58:12.816934+01
c0000000-0000-4000-8000-000000000102	b0000000-0000-4000-8000-000000000102	80000000-0000-4000-8000-000000000101	50000000-0000-4000-8000-000000000102	2026-10-01 10:58:12.816934+01
c0000000-0000-4000-8000-000000000103	b0000000-0000-4000-8000-000000000103	80000000-0000-4000-8000-000000000102	50000000-0000-4000-8000-000000000102	2026-10-01 10:58:12.816934+01
b173b8ac-e984-46ef-8e7e-83e078d802d6	cadf195f-ed2c-4b10-a483-97502dce690f	80000000-0000-4000-8000-000000000006	50000000-0000-4000-8000-000000000002	2026-10-05 19:45:18.635358+01
b0a3d8d8-559a-4686-8003-59fb22d17b67	62a58593-29a0-49fe-856a-f93954e1d8bc	80000000-0000-4000-8000-000000000004	50000000-0000-4000-8000-000000000002	2026-10-17 12:58:37.293987+01
7b2404b1-8ee2-456d-9fc6-058062d788e5	b0000000-0000-4000-8000-000000000001	80000000-0000-4000-8000-000000000003	50000000-0000-4000-8000-000000000002	2026-10-17 13:13:50.902445+01
40dab8c6-c914-4156-9f50-49e8d703a3e7	e6d91f6c-cca9-40af-80ac-c0c239818f0e	80000000-0000-4000-8000-000000000003	50000000-0000-4000-8000-000000000002	2026-10-17 16:55:50.189988+01
0e4e5e4c-a0e6-4c11-87b6-c04f9171aecf	ba838d00-26cc-419f-beb7-721502733f6a	80000000-0000-4000-8000-000000000003	50000000-0000-4000-8000-000000000002	2026-10-17 16:55:50.251996+01
716d1bbd-892e-4ea0-9f1f-eec3ea0ae5db	0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 09:59:57.900061+01
d210b29a-c741-4ab4-bd14-f00bc3278d2d	b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:01:10.354187+01
ca6d9fa3-d9b7-4c0e-b0ea-b10ca9a372be	4d374cc9-1628-4ab5-9757-33e69000a06c	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:05:46.178246+01
35b23b97-fef0-4cb5-abaa-7b02422f5d97	6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:05:46.324987+01
5950f754-7215-4825-9a8a-941131fb116d	20e321c1-50ab-4716-b200-73829065e1bd	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:09:00.58517+01
cbc16af7-30e4-465a-a0ef-0eb8d3b15b22	0c22d163-fd3a-4473-b9b4-ffb70704c87f	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:09:00.650303+01
9165aba8-6a9e-44f5-bc20-3d7a44693a85	d9b6e671-6173-4399-b5e6-6ef0e88e0a51	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:13:56.277007+01
19af6d03-c052-426b-963a-141eb44a0e6f	6447d31a-ca66-4ca9-a66c-46b844e4f77f	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:13:56.468451+01
f27a2190-849b-490c-b60a-ce7af697eece	c264cdee-8e19-499c-8652-4dfac4d8fdb8	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:16:56.931887+01
a083f631-ef54-4977-bb1b-633dddc138ce	e5813d5e-28d7-4900-85a0-70198cf5a06d	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:16:57.009524+01
2b9e83c0-6766-4c61-b451-c2c21d3e3802	ec8719f3-1716-45f0-9919-d1a6749d72da	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:20:52.400888+01
03e58189-8d13-4306-8a02-d3a9c9ffaab7	9672633a-bb86-4696-846b-5b81ffa4d164	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:20:52.578618+01
706c0b90-aa68-453e-84ce-af42d500116f	e39c474a-0239-4d78-9cc1-0e29f85fa312	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:24:19.025286+01
767fd9b5-8758-45e4-9592-8377133e9c3b	1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:24:19.084449+01
4e2cab8e-94a0-412f-8e36-b2dd00323e6c	11d44565-4739-489f-8908-d27315fd0a62	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:27:00.499747+01
6279525c-689c-4050-addb-a3bd1e7741fd	3e8093e2-c99f-4d03-8412-5f353bb78608	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:27:00.550417+01
63297dd8-6295-4b1d-a5da-24ad9eead30f	f8fc2781-f4ff-494e-ad18-3065eb74ea65	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:31:54.113596+01
f55e03bd-162d-46ac-ada1-9345329505ab	aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:31:54.228309+01
45e48eb5-1835-4c01-87ca-79692fea21f9	55fcff83-603a-46b2-a45a-5ae7fb886596	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:37:50.324128+01
34646e9d-ccdb-4346-ad78-2d984a5731e8	c8d86d0a-7d94-47e3-ab0d-4cb09a6f81eb	80000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	2026-11-16 10:37:50.424279+01
\.


--
-- Data for Name: student_profiles; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.student_profiles (id, branch_id, admission_number, first_name, last_name, date_of_birth, gender, current_class_section_id, enrollment_status, admission_date, created_at, updated_at, other_names, organization_id, custom_fields) FROM stdin;
b0000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000001	GFA/2026/002	Chioma	Okoro	2014-07-22	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000003	20000000-0000-4000-8000-000000000001	GFA/2026/003	David	Eze	2014-01-09	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000006	20000000-0000-4000-8000-000000000002	GFA/A/2026/001	Daniel	Eze	2014-04-03	MALE	80000000-0000-4000-8000-000000000005	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000007	20000000-0000-4000-8000-000000000002	GFA/A/2026/002	Ada	Nnamani	2011-12-27	FEMALE	80000000-0000-4000-8000-000000000006	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000101	20000000-0000-4000-8000-000000000101	RSC/2026/001	Ifeanyi	Madu	2014-02-11	MALE	80000000-0000-4000-8000-000000000101	ACTIVE	2026-09-07	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	10000000-0000-4000-8000-000000000002	{}
b0000000-0000-4000-8000-000000000102	20000000-0000-4000-8000-000000000101	GFA/2026/001	Ngozi	Chukwu	2014-08-19	FEMALE	80000000-0000-4000-8000-000000000101	ACTIVE	2026-09-07	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	10000000-0000-4000-8000-000000000002	{}
b0000000-0000-4000-8000-000000000103	20000000-0000-4000-8000-000000000101	RSC/2026/003	Kelechi	Nwachukwu	2011-06-02	MALE	80000000-0000-4000-8000-000000000102	ACTIVE	2026-09-07	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	10000000-0000-4000-8000-000000000002	{}
cadf195f-ed2c-4b10-a483-97502dce690f	20000000-0000-4000-8000-000000000002	GA{SEPARATOR}2026{SEPARATOR}0001	Patrick	Elusie	2008-07-29	MALE	80000000-0000-4000-8000-000000000006	ACTIVE	2026-10-05	2026-10-05 19:45:17.721712+01	2026-10-05 19:45:17.721712+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000005	20000000-0000-4000-8000-000000000001	GFA/2026/005	Samuel	Obi	2011-05-30	MALE	80000000-0000-4000-8000-000000000003	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000004	20000000-0000-4000-8000-000000000001	GFA/2026/004	Amara	Okafor	2011-11-18	FEMALE	80000000-0000-4000-8000-000000000003	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
62a58593-29a0-49fe-856a-f93954e1d8bc	20000000-0000-4000-8000-000000000001	SCH-2026-0001	Prestige	Chuks	2001-03-16	MALE	80000000-0000-4000-8000-000000000004	ACTIVE	2026-10-17	2026-10-17 12:58:37.22526+01	2026-10-17 12:58:37.22526+01	\N	10000000-0000-4000-8000-000000000001	{}
b0000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	GFA/2026/001	Tobi	Nwosu	2014-03-14	MALE	80000000-0000-4000-8000-000000000003	ACTIVE	2026-09-07	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001	{}
e6d91f6c-cca9-40af-80ac-c0c239818f0e	20000000-0000-4000-8000-000000000001	SCH-2026-0002	Michael	Okike	2002-12-10	MALE	80000000-0000-4000-8000-000000000003	ACTIVE	2026-10-17	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01	Ikechukwu	10000000-0000-4000-8000-000000000001	{}
ba838d00-26cc-419f-beb7-721502733f6a	20000000-0000-4000-8000-000000000001	SCH-2026-0003	Wisdom	Anele	2001-12-04	MALE	80000000-0000-4000-8000-000000000003	ACTIVE	2026-10-17	2026-10-17 16:55:49.98224+01	2026-10-17 16:55:49.98224+01	Nwachinemelu	10000000-0000-4000-8000-000000000001	{}
0c40a9eb-52f8-4b7d-b0fd-779bbcd96f0c	20000000-0000-4000-8000-000000000001	SCH-2026-0004	Chinedu	Eze	2014-05-12	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 09:59:57.800777+01	2026-11-16 09:59:57.800777+01	\N	10000000-0000-4000-8000-000000000001	{"blood_group_1336": "O+"}
b84c88d3-fe5f-4085-ac39-5ff5d9343bd7	20000000-0000-4000-8000-000000000001	SCH-2026-0005	Chinedu	Eze	2014-05-12	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:01:10.344278+01	2026-11-16 10:01:10.344278+01	\N	10000000-0000-4000-8000-000000000001	{"blood_group_8430": "O+"}
4d374cc9-1628-4ab5-9757-33e69000a06c	20000000-0000-4000-8000-000000000001	SCH-2026-0006	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:05:46.046869+01	2026-11-16 10:05:46.046869+01	\N	10000000-0000-4000-8000-000000000001	{}
6c0c8751-cf8d-47a2-a7ed-52f8c8bae1a3	20000000-0000-4000-8000-000000000001	SCH-2026-0007	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:05:46.303511+01	2026-11-16 10:05:46.303511+01	\N	10000000-0000-4000-8000-000000000001	{}
20e321c1-50ab-4716-b200-73829065e1bd	20000000-0000-4000-8000-000000000001	SCH-2026-0008	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:09:00.568446+01	2026-11-16 10:09:00.568446+01	\N	10000000-0000-4000-8000-000000000001	{}
0c22d163-fd3a-4473-b9b4-ffb70704c87f	20000000-0000-4000-8000-000000000001	SCH-2026-0009	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:09:00.636294+01	2026-11-16 10:09:00.636294+01	\N	10000000-0000-4000-8000-000000000001	{}
d9b6e671-6173-4399-b5e6-6ef0e88e0a51	20000000-0000-4000-8000-000000000001	SCH-2026-0010	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:13:56.143017+01	2026-11-16 10:13:56.143017+01	\N	10000000-0000-4000-8000-000000000001	{}
6447d31a-ca66-4ca9-a66c-46b844e4f77f	20000000-0000-4000-8000-000000000001	SCH-2026-0011	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:13:56.435917+01	2026-11-16 10:13:56.435917+01	\N	10000000-0000-4000-8000-000000000001	{}
c264cdee-8e19-499c-8652-4dfac4d8fdb8	20000000-0000-4000-8000-000000000001	SCH-2026-0012	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:16:56.916012+01	2026-11-16 10:16:56.916012+01	\N	10000000-0000-4000-8000-000000000001	{}
e5813d5e-28d7-4900-85a0-70198cf5a06d	20000000-0000-4000-8000-000000000001	SCH-2026-0013	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:16:56.995329+01	2026-11-16 10:16:56.995329+01	\N	10000000-0000-4000-8000-000000000001	{}
ec8719f3-1716-45f0-9919-d1a6749d72da	20000000-0000-4000-8000-000000000001	SCH-2026-0014	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:20:52.206738+01	2026-11-16 10:20:52.206738+01	\N	10000000-0000-4000-8000-000000000001	{}
9672633a-bb86-4696-846b-5b81ffa4d164	20000000-0000-4000-8000-000000000001	SCH-2026-0015	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:20:52.545397+01	2026-11-16 10:20:52.545397+01	\N	10000000-0000-4000-8000-000000000001	{}
e39c474a-0239-4d78-9cc1-0e29f85fa312	20000000-0000-4000-8000-000000000001	SCH-2026-0016	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:24:19.010822+01	2026-11-16 10:24:19.010822+01	\N	10000000-0000-4000-8000-000000000001	{}
1e46c66b-2bfa-43fa-ac15-07f6699a4ed6	20000000-0000-4000-8000-000000000001	SCH-2026-0017	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:24:19.071482+01	2026-11-16 10:24:19.071482+01	\N	10000000-0000-4000-8000-000000000001	{}
11d44565-4739-489f-8908-d27315fd0a62	20000000-0000-4000-8000-000000000001	SCH-2026-0018	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:27:00.488388+01	2026-11-16 10:27:00.488388+01	\N	10000000-0000-4000-8000-000000000001	{}
3e8093e2-c99f-4d03-8412-5f353bb78608	20000000-0000-4000-8000-000000000001	SCH-2026-0019	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:27:00.538764+01	2026-11-16 10:27:00.538764+01	\N	10000000-0000-4000-8000-000000000001	{}
f8fc2781-f4ff-494e-ad18-3065eb74ea65	20000000-0000-4000-8000-000000000001	SCH-2026-0020	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:31:54.096102+01	2026-11-16 10:31:54.096102+01	\N	10000000-0000-4000-8000-000000000001	{}
aff7a3b8-5e8c-46c7-9e12-fdc4c6a4774f	20000000-0000-4000-8000-000000000001	SCH-2026-0021	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:31:54.209597+01	2026-11-16 10:31:54.209597+01	\N	10000000-0000-4000-8000-000000000001	{}
55fcff83-603a-46b2-a45a-5ae7fb886596	20000000-0000-4000-8000-000000000001	SCH-2026-0022	TestOne	Candidate	2014-01-01	MALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:37:50.304944+01	2026-11-16 10:37:50.304944+01	\N	10000000-0000-4000-8000-000000000001	{}
c8d86d0a-7d94-47e3-ab0d-4cb09a6f81eb	20000000-0000-4000-8000-000000000001	SCH-2026-0023	TestTwo	Candidate	2014-02-02	FEMALE	80000000-0000-4000-8000-000000000001	ACTIVE	2026-11-16	2026-11-16 10:37:50.397591+01	2026-11-16 10:37:50.397591+01	\N	10000000-0000-4000-8000-000000000001	{}
\.


--
-- Data for Name: student_scores; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.student_scores (id, student_profile_id, assessment_config_id, class_section_id, score_earned, recorded_by, recorded_at, updated_at, submitted) FROM stdin;
3f742f34-bcf6-401b-abde-11aa1e5a812e	b0000000-0000-4000-8000-000000000003	4795ae85-e8da-4bce-be38-f9d64d11097f	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:31.37812+01	t
198e96f4-53f4-4a73-bcb0-37f7d70d20f9	b0000000-0000-4000-8000-000000000003	8cc99327-ca4d-482a-92ca-c31954e0d6e2	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:31.685865+01	t
858dd087-265a-458b-9cff-d0e3aa4f11e8	b0000000-0000-4000-8000-000000000003	4acbf329-dabb-4125-afda-f80cebee79a1	80000000-0000-4000-8000-000000000001	70.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:31.841432+01	t
39976daf-07e1-438d-90b0-0a36ebbe944d	b0000000-0000-4000-8000-000000000002	4795ae85-e8da-4bce-be38-f9d64d11097f	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:31.957714+01	t
44ebc847-ca32-4aa0-bc0f-4bdcf7a4fe4c	b0000000-0000-4000-8000-000000000002	8cc99327-ca4d-482a-92ca-c31954e0d6e2	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:32.090742+01	t
553db599-76bd-44c3-a795-a1cc7a671f9b	b0000000-0000-4000-8000-000000000002	4acbf329-dabb-4125-afda-f80cebee79a1	80000000-0000-4000-8000-000000000001	75.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:28.815042+01	2026-10-19 20:59:32.21325+01	t
5897d22e-4468-4de5-b3f2-ebe080d95dce	b0000000-0000-4000-8000-000000000003	749ce1e3-5787-486c-b036-9fec54de6b5b	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 20:59:59.419692+01	t
b01b014a-8592-44a6-8ca9-937a316f9e99	b0000000-0000-4000-8000-000000000003	a5a69ef7-582b-4ed5-a15d-b7ea3949f445	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 20:59:59.782849+01	t
8fa30d71-8060-41a4-8fbd-c283c93ee6bc	b0000000-0000-4000-8000-000000000003	7f76a4a2-8ef7-43fb-805d-f4937e9cdc7d	80000000-0000-4000-8000-000000000001	70.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 20:59:59.931001+01	t
bd8aaaec-d315-44d5-bc2f-5206ca6ad6c7	b0000000-0000-4000-8000-000000000002	749ce1e3-5787-486c-b036-9fec54de6b5b	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 21:00:00.076397+01	t
07d9a31e-15fe-4bff-96eb-32ee2d078efa	b0000000-0000-4000-8000-000000000002	a5a69ef7-582b-4ed5-a15d-b7ea3949f445	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 21:00:00.182917+01	t
9fcb310d-2465-4839-b32e-149066698dbb	b0000000-0000-4000-8000-000000000002	7f76a4a2-8ef7-43fb-805d-f4937e9cdc7d	80000000-0000-4000-8000-000000000001	75.00	30000000-0000-4000-8000-000000000011	2026-10-19 20:59:56.356292+01	2026-10-19 21:00:00.325607+01	t
eb25c87d-6b1a-4eb9-810b-18c68a4ac1f2	b0000000-0000-4000-8000-000000000003	af171c8a-c743-4218-a1cc-2f86c1ff35a7	80000000-0000-4000-8000-000000000001	30.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:00:40.593514+01	2026-10-19 21:00:43.250052+01	t
eb8be512-d1ea-4764-a6d0-37949806aa22	b0000000-0000-4000-8000-000000000003	fa8e1905-3299-4454-9a67-3d0931bff5a8	80000000-0000-4000-8000-000000000001	50.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:00:40.593514+01	2026-10-19 21:00:43.362942+01	t
56e8f89f-868b-49b9-938c-b0921e6e9da6	b0000000-0000-4000-8000-000000000002	af171c8a-c743-4218-a1cc-2f86c1ff35a7	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:00:40.593514+01	2026-10-19 21:00:43.461086+01	t
7d41eb08-541d-4c51-9d0b-9621e8e63a72	b0000000-0000-4000-8000-000000000002	fa8e1905-3299-4454-9a67-3d0931bff5a8	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:00:40.593514+01	2026-10-19 21:00:43.569692+01	t
607d5a9a-c0c9-48e1-bed2-4f97f3694bde	b0000000-0000-4000-8000-000000000003	1d1a4539-66e7-45bb-bbed-86fafc09408a	80000000-0000-4000-8000-000000000001	20.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:04.760969+01	2026-10-19 21:01:06.904314+01	t
67801ed9-73d1-4b96-b047-0139b95e2e99	b0000000-0000-4000-8000-000000000003	bfd68231-12a9-4c59-8d2c-b562f8ece9d1	80000000-0000-4000-8000-000000000001	55.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:04.760969+01	2026-10-19 21:01:07.217246+01	t
8f9699b9-ea9e-492f-9707-3adb26d94c0a	b0000000-0000-4000-8000-000000000002	1d1a4539-66e7-45bb-bbed-86fafc09408a	80000000-0000-4000-8000-000000000001	25.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:04.760969+01	2026-10-19 21:01:07.341274+01	t
62129a97-c8f4-4274-ae19-c8e95240e5e4	b0000000-0000-4000-8000-000000000002	bfd68231-12a9-4c59-8d2c-b562f8ece9d1	80000000-0000-4000-8000-000000000001	50.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:04.760969+01	2026-10-19 21:01:07.462935+01	t
7f015b14-7264-47b6-9c64-a4ac84837117	b0000000-0000-4000-8000-000000000003	587c8a9d-1951-47bc-972c-f76c5dbc5173	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:19.910719+01	2026-10-19 21:01:22.47641+01	t
7bbb7b65-27e3-4ebf-be85-4f10362f3b6d	b0000000-0000-4000-8000-000000000003	3b5e3908-9a12-4870-9c69-ca9c757b526d	80000000-0000-4000-8000-000000000001	60.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:19.910719+01	2026-10-19 21:01:22.580603+01	t
01826af0-3557-4797-9612-ec1a2c410935	b0000000-0000-4000-8000-000000000002	587c8a9d-1951-47bc-972c-f76c5dbc5173	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:19.910719+01	2026-10-19 21:01:22.677611+01	t
a5bc7b91-b29b-4a2f-bbf3-19d1f81bfdc1	b0000000-0000-4000-8000-000000000002	3b5e3908-9a12-4870-9c69-ca9c757b526d	80000000-0000-4000-8000-000000000001	60.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:19.910719+01	2026-10-19 21:01:22.781458+01	t
feb928dc-b05e-4d6f-910b-0ea6bc1c6c8a	b0000000-0000-4000-8000-000000000003	2a663600-abcc-49bf-9ef7-faf8dd26904f	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:38.880181+01	2026-10-19 21:01:40.789033+01	t
69d4ed07-7360-4e80-a742-9f3618f5eadd	b0000000-0000-4000-8000-000000000003	c0606454-8574-4109-8b38-fd335fe4592a	80000000-0000-4000-8000-000000000001	30.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:38.880181+01	2026-10-19 21:01:41.069586+01	t
8b14093d-78f2-401a-987f-bee835e7ad35	b0000000-0000-4000-8000-000000000002	2a663600-abcc-49bf-9ef7-faf8dd26904f	80000000-0000-4000-8000-000000000001	30.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:38.880181+01	2026-10-19 21:01:41.208939+01	t
8dc49b67-3a98-420f-87d0-da5a1dc1f1b4	b0000000-0000-4000-8000-000000000002	c0606454-8574-4109-8b38-fd335fe4592a	80000000-0000-4000-8000-000000000001	10.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:01:38.880181+01	2026-10-19 21:01:41.322881+01	t
1abc0410-a669-4171-afde-95c0d9933533	b0000000-0000-4000-8000-000000000003	448ee131-53bf-4300-a4cc-856fa0f15ce4	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:02:12.518623+01	2026-10-19 21:02:14.481862+01	t
11a768d2-21ac-43b4-a498-0d800847c297	b0000000-0000-4000-8000-000000000003	63bea762-8fd4-427b-8ed8-dc43081fa0de	80000000-0000-4000-8000-000000000001	50.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:02:12.518623+01	2026-10-19 21:02:14.761475+01	t
4e2fd822-ea98-45be-8ec2-e75abbd44b0b	b0000000-0000-4000-8000-000000000002	448ee131-53bf-4300-a4cc-856fa0f15ce4	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:02:12.518623+01	2026-10-19 21:02:14.879839+01	t
18b6d48a-db81-4058-9aa8-da4091f5ea97	b0000000-0000-4000-8000-000000000002	63bea762-8fd4-427b-8ed8-dc43081fa0de	80000000-0000-4000-8000-000000000001	40.00	30000000-0000-4000-8000-000000000011	2026-10-19 21:02:12.518623+01	2026-10-19 21:02:15.000678+01	t
\.


--
-- Data for Name: subjects; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.subjects (id, organization_id, name, code, is_active) FROM stdin;
90000000-0000-4000-8000-000000000001	10000000-0000-4000-8000-000000000001	Mathematics	MTH	t
90000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	English Language	ENG	t
90000000-0000-4000-8000-000000000003	10000000-0000-4000-8000-000000000001	Physics	PHY	t
90000000-0000-4000-8000-000000000004	10000000-0000-4000-8000-000000000001	Chemistry	CHE	t
90000000-0000-4000-8000-000000000006	10000000-0000-4000-8000-000000000001	Computer Science	CSC	t
90000000-0000-4000-8000-000000000101	10000000-0000-4000-8000-000000000002	Mathematics	MTH	t
90000000-0000-4000-8000-000000000102	10000000-0000-4000-8000-000000000002	English Language	ENG	t
90000000-0000-4000-8000-000000000103	10000000-0000-4000-8000-000000000002	Physics	PHY	t
e5c9135f-c64a-4e60-b1c7-aa4140ceede9	10000000-0000-4000-8000-000000000001	Economics	ECONS	t
90000000-0000-4000-8000-000000000005	10000000-0000-4000-8000-000000000001	Biology	BIO	t
0fdf41fd-c344-45d7-9a91-f0faa50154eb	10000000-0000-4000-8000-000000000001	ZAP / case when cast(pg_sleep(15.0) as varchar) > '' then 0 else 1 end 	John Doe	t
\.


--
-- Data for Name: support_ticket_attachments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.support_ticket_attachments (id, ticket_id, message_id, uploaded_by_type, uploaded_by, original_filename, storage_key, content_type, file_size, created_at) FROM stdin;
\.


--
-- Data for Name: support_ticket_history; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.support_ticket_history (id, ticket_id, actor_type, actor_id, action, old_value, new_value, note, created_at) FROM stdin;
\.


--
-- Data for Name: support_ticket_messages; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.support_ticket_messages (id, ticket_id, sender_type, sender_id, message, is_internal, created_at) FROM stdin;
\.


--
-- Data for Name: support_tickets; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.support_tickets (id, ticket_number, organization_id, branch_id, created_by, assigned_to, subject, description, category, priority, status, version, created_at, updated_at, resolved_at, closed_at) FROM stdin;
\.


--
-- Data for Name: term_results; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.term_results (id, student_profile_id, term_id, class_section_id, total_score, average_score, "position", gpa, teacher_remark, principal_remark, grade_scale_id, status, generated_at, coscholastic_metadata, performance_metadata) FROM stdin;
a2e32470-04ac-416e-b111-07f6d2b9c493	b0000000-0000-4000-8000-000000000003	60000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	565.00	35.31	1	\N	\N	\N	f0000000-0000-4000-8000-000000000006	FINALIZED	2026-10-19 21:02:40.54348+01	\N	\N
29d48bb4-2f93-4adb-941b-b315aefdb0f3	b0000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	80000000-0000-4000-8000-000000000001	565.00	35.31	1	\N	\N	\N	f0000000-0000-4000-8000-000000000006	FINALIZED	2026-10-19 21:02:40.54348+01	\N	\N
\.


--
-- Data for Name: terms; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.terms (id, academic_session_id, name, status, start_date, end_date, sequence) FROM stdin;
60000000-0000-4000-8000-000000000002	50000000-0000-4000-8000-000000000002	First Term	ACTIVE	2026-09-07	2026-12-11	1
60000000-0000-4000-8000-000000000102	50000000-0000-4000-8000-000000000102	First Term	ACTIVE	2026-09-07	2026-12-11	1
\.


--
-- Data for Name: timetable_entries; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.timetable_entries (id, version_id, class_section_id, subject_id, teacher_id, venue_id, day_of_week, start_period_id, end_period_id, group_id, created_at) FROM stdin;
5f8df6fc-7a01-40a3-8322-207e9b80c197	4b74ba44-82a7-464d-9bac-23f7d305ad2f	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	23ad6cb6-b7da-4c3d-8914-a64b36f9e40b	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	6e8c9861-8672-46d4-a6be-d249aefbdc1e	2026-11-16 09:10:26.806485+01
98c6928d-08a7-4716-8417-00642f45c3e4	958433ea-0764-45b7-a704-5ea203e45a8f	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	a1960149-4295-43c4-9f94-353756e5f377	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0abfa03a-8a2e-4827-b883-99764fd45e39	2026-11-16 09:19:11.65727+01
114eb1af-1a87-4e33-bdd9-a65fa09d1779	b02eb1ae-b941-415a-bc6c-dadc66462f59	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	688d115d-c1c1-4132-8d22-b441704c479e	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	aa3e6995-4d55-4b91-a361-303fad6c6e63	2026-11-16 09:29:03.554668+01
de3afa9b-9667-4b5d-abaa-9bd00688c57d	1621b647-fda8-4151-a54e-5fae9e50fa76	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	7858fa83-2b2f-4441-8f95-2fabd6e99c02	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	9700bc8d-4412-4104-a936-13ea28cdcea5	2026-11-16 09:42:16.122175+01
28974c8f-a2a4-4e70-b991-06d927b51415	7c0e475a-856b-4974-a927-80768a883f05	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	30d2c106-7f5f-41c2-a2b9-c2120934544c	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	f0403dcf-71e5-44b3-b4f6-bbf6cbc5e349	2026-11-16 09:48:59.946371+01
e41947a8-d9a0-40c8-a59f-5b6d70509bb1	a7606450-f3c9-41fd-90af-8460ddccb908	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	0fc2a8db-9a2c-49ff-bc4d-f29cd0fb0578	MONDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	e71766ea-75d2-4441-9cb6-ec0645c63aa6	2026-11-16 09:51:51.820526+01
5852a6be-dae6-4fee-af09-bcb5a684e500	ec4cacd8-6366-4d40-89f2-7e3fefcd3228	80000000-0000-4000-8000-000000000001	90000000-0000-4000-8000-000000000005	30000000-0000-4000-8000-000000000011	\N	TUESDAY	0c3e3362-b6e5-44a6-80f3-81589ae81cc8	5b89b082-fd5d-4e1b-b36e-925f7a186354	6ce2ad00-f838-4198-a621-2c7960235015	2026-11-16 10:37:49.913127+01
\.


--
-- Data for Name: timetable_periods; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.timetable_periods (id, organization_id, branch_id, name, sequence, start_time, end_time, is_break, is_active, created_at, updated_at) FROM stdin;
0c3e3362-b6e5-44a6-80f3-81589ae81cc8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Period 1 (1863)	1	08:00:00	08:45:00	f	t	2026-11-16 09:10:26.500904+01	2026-11-16 09:10:26.500904+01
5b89b082-fd5d-4e1b-b36e-925f7a186354	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Period 2 (1863)	2	08:45:00	09:30:00	f	t	2026-11-16 09:10:26.558082+01	2026-11-16 09:10:26.558082+01
\.


--
-- Data for Name: timetable_versions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.timetable_versions (id, timetable_id, version_number, status, period_snapshot, validated_at, published_at, published_by, superseded_at, created_by, created_at, row_version) FROM stdin;
958433ea-0764-45b7-a704-5ea203e45a8f	22440eb5-07a4-4d24-9819-b6880f024e85	2	VALIDATED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:19:11.752803+01	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:17:35.24837+01	1
4b74ba44-82a7-464d-9bac-23f7d305ad2f	22440eb5-07a4-4d24-9819-b6880f024e85	1	SUPERSEDED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:10:27.013817+01	2026-11-16 09:10:27.113451+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:29:04.005132+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:10:26.660561+01	3
b02eb1ae-b941-415a-bc6c-dadc66462f59	22440eb5-07a4-4d24-9819-b6880f024e85	3	SUPERSEDED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:29:03.837935+01	2026-11-16 09:29:04.009141+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:42:16.482173+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:29:02.879076+01	3
1621b647-fda8-4151-a54e-5fae9e50fa76	22440eb5-07a4-4d24-9819-b6880f024e85	4	SUPERSEDED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:42:16.349592+01	2026-11-16 09:42:16.486176+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:49:00.140412+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:29:04.166662+01	3
7c0e475a-856b-4974-a927-80768a883f05	22440eb5-07a4-4d24-9819-b6880f024e85	5	SUPERSEDED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:49:00.06977+01	2026-11-16 09:49:00.14443+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:51:51.99171+01	30000000-0000-4000-8000-000000000011	2026-11-16 09:42:16.794354+01	3
a7606450-f3c9-41fd-90af-8460ddccb908	22440eb5-07a4-4d24-9819-b6880f024e85	6	PUBLISHED	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	2026-11-16 09:51:51.941295+01	2026-11-16 09:51:51.994704+01	30000000-0000-4000-8000-000000000011	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:49:00.25617+01	2
ec4cacd8-6366-4d40-89f2-7e3fefcd3228	22440eb5-07a4-4d24-9819-b6880f024e85	7	DRAFT	[{"id": "0c3e3362-b6e5-44a6-80f3-81589ae81cc8", "name": "Period 1 (1863)", "endTime": "08:45", "isBreak": false, "sequence": 1, "startTime": "08:00"}, {"id": "5b89b082-fd5d-4e1b-b36e-925f7a186354", "name": "Period 2 (1863)", "endTime": "09:30", "isBreak": false, "sequence": 2, "startTime": "08:45"}]	\N	\N	\N	\N	30000000-0000-4000-8000-000000000011	2026-11-16 09:51:52.176979+01	0
\.


--
-- Data for Name: timetables; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.timetables (id, organization_id, branch_id, academic_session_id, term_id, name, created_by, created_at, updated_at) FROM stdin;
22440eb5-07a4-4d24-9819-b6880f024e85	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	50000000-0000-4000-8000-000000000002	60000000-0000-4000-8000-000000000002	Automated Test Timetable 1863	30000000-0000-4000-8000-000000000011	2026-11-16 09:10:26.660561+01	2026-11-16 09:10:26.660561+01
\.


--
-- Data for Name: transaction_items; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.transaction_items (id, transaction_id, fee_structure_id, amount_allocated, student_bill_id) FROM stdin;
a6000000-0000-4000-8000-000000000001	a5000000-0000-4000-8000-000000000001	a4000000-0000-4000-8000-000000000001	120000.00	\N
a6000000-0000-4000-8000-000000000002	a5000000-0000-4000-8000-000000000002	a4000000-0000-4000-8000-000000000003	180000.00	\N
a6000000-0000-4000-8000-000000000003	a5000000-0000-4000-8000-000000000002	a4000000-0000-4000-8000-000000000004	30000.00	\N
a6000000-0000-4000-8000-000000000004	a5000000-0000-4000-8000-000000000003	a4000000-0000-4000-8000-000000000005	110000.00	\N
a6000000-0000-4000-8000-000000000101	a5000000-0000-4000-8000-000000000101	a4000000-0000-4000-8000-000000000101	95000.00	\N
90e35eb9-cf7a-411e-b9dd-3592c8819c0b	ec6cef33-bfe8-41b7-8119-155078904283	a4000000-0000-4000-8000-000000000003	180000.00	b73ba3e3-7f40-4b7e-953f-b71ecf31af13
65a14966-e099-4305-8629-3203dbfd8618	ac0d9ec2-7a3c-4218-abff-adb95e4b239d	a4000000-0000-4000-8000-000000000004	30000.00	25715e59-2bad-4bce-90fe-c33a11525dd8
11833e87-e900-4dbd-b16a-38e9ba41d79d	03779083-c913-4bb9-af66-6b358b9e2fc5	a4000000-0000-4000-8000-000000000003	180000.00	0a599919-83a9-431f-9918-753ca7577f5c
8119aeb6-b7fc-4305-9f31-0b29d8745e8f	751f13c1-a511-4b9a-9a7d-b49f4718c498	a4000000-0000-4000-8000-000000000003	180000.00	0a599919-83a9-431f-9918-753ca7577f5c
61cc9576-ee1c-47d8-95c0-09c00d4956ca	751f13c1-a511-4b9a-9a7d-b49f4718c498	a4000000-0000-4000-8000-000000000004	30000.00	9747c593-a33b-4e58-8433-16bf4278cb96
\.


--
-- Data for Name: transactions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.transactions (id, branch_id, student_profile_id, amount, status, payment_method, payment_reference, receipt_url, paid_by, created_at, verified_at, organization_id) FROM stdin;
a5000000-0000-4000-8000-000000000003	20000000-0000-4000-8000-000000000002	b0000000-0000-4000-8000-000000000006	110000.00	PENDING	USSD	GFA-TXN-2026-000003	\N	30000000-0000-4000-8000-000000000010	2026-10-01 10:57:34.529927+01	\N	10000000-0000-4000-8000-000000000001
a5000000-0000-4000-8000-000000000101	20000000-0000-4000-8000-000000000101	b0000000-0000-4000-8000-000000000101	95000.00	SUCCESSFUL	BANK_TRANSFER	RSC-TXN-2026-000001	\N	30000000-0000-4000-8000-000000000106	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	10000000-0000-4000-8000-000000000002
ac0d9ec2-7a3c-4218-abff-adb95e4b239d	20000000-0000-4000-8000-000000000001	e6d91f6c-cca9-40af-80ac-c0c239818f0e	30000.00	PENDING	ONLINE	SCH-FEE-C2CFFCDD-909F-47C5	\N	30000000-0000-4000-8000-000000000011	2026-10-20 18:41:24.123321+01	\N	10000000-0000-4000-8000-000000000001
a5000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000001	120000.00	SUCCESSFUL	BANK_TRANSFER	GFA-TXN-2026-000001	http://localhost:8080/receipts/gfa-txn-2026-000001	30000000-0000-4000-8000-000000000008	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	10000000-0000-4000-8000-000000000001
ec6cef33-bfe8-41b7-8119-155078904283	20000000-0000-4000-8000-000000000001	e6d91f6c-cca9-40af-80ac-c0c239818f0e	180000.00	MANUALLY_VERIFIED	CASH	SCH-FEE-B2B368D8-D67C-41A4	http://localhost:8080/receipts/sch-fee-b2b368d8-d67c-41a4	30000000-0000-4000-8000-000000000008	2026-10-20 16:42:30.73616+01	2026-10-20 18:33:08.927243+01	10000000-0000-4000-8000-000000000001
03779083-c913-4bb9-af66-6b358b9e2fc5	20000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000001	180000.00	PENDING	ONLINE	SCH-FEE-67BB70B7-A960-46FE	\N	30000000-0000-4000-8000-000000000011	2026-10-20 23:21:00.984587+01	\N	10000000-0000-4000-8000-000000000001
a5000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000004	210000.00	SUCCESSFUL	CARD	GFA-TXN-2026-000002	http://localhost:8080/receipts/gfa-txn-2026-000002	30000000-0000-4000-8000-000000000008	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	10000000-0000-4000-8000-000000000001
751f13c1-a511-4b9a-9a7d-b49f4718c498	20000000-0000-4000-8000-000000000001	b0000000-0000-4000-8000-000000000001	210000.00	PENDING	ONLINE	SCH-FEE-016DC2AA-677F-45F4	\N	30000000-0000-4000-8000-000000000011	2026-10-28 07:27:29.406833+01	\N	10000000-0000-4000-8000-000000000001
\.


--
-- Data for Name: user_role_assignments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.user_role_assignments (id, user_id, role_id, organization_id, branch_id, scope_type, created_at) FROM stdin;
ac72d4cd-b270-4496-abe3-eba7872642ae	30000000-0000-4000-8000-000000000001	e65a6403-f86d-4204-a628-e09f6fb6f0a5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
8ddd9769-a85c-4650-9958-beb0fe5f4d46	30000000-0000-4000-8000-000000000001	e65a6403-f86d-4204-a628-e09f6fb6f0a5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000002	BRANCH	2026-10-01 10:57:34.529927+01
a190f9a6-ce82-4c91-b527-db8f7b36fb5f	30000000-0000-4000-8000-000000000002	e65a6403-f86d-4204-a628-e09f6fb6f0a5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
5a579789-7c9e-4a13-ab94-63eef32d1723	30000000-0000-4000-8000-000000000003	334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
66bfaea0-faa9-4c55-83ca-32317c7e240c	30000000-0000-4000-8000-000000000004	334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
78010e96-8efb-4fbf-af3b-eef54281c5a5	30000000-0000-4000-8000-000000000005	334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
cbbd7c05-5ee2-4431-aa24-5c4d9b5e7505	30000000-0000-4000-8000-000000000006	334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
2d066ce0-85fe-4fc1-b09e-7d31eb83afdb	30000000-0000-4000-8000-000000000007	76744ec7-83bb-427e-b127-803da383777b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-10-01 10:57:34.529927+01
847592ab-7b0a-4eed-8130-40a4a0e03eaf	30000000-0000-4000-8000-000000000101	77f7b59f-36cc-4532-a4e1-0fea878069cc	10000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000101	BRANCH	2026-10-01 10:58:12.816934+01
aa708c52-2ea6-481a-a3d7-866a28a5dc53	30000000-0000-4000-8000-000000000103	9d574856-421a-49ad-abce-151ed4988d7e	10000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000101	BRANCH	2026-10-01 10:58:12.816934+01
1aff2fea-fc38-45f3-a207-09c904cb977b	30000000-0000-4000-8000-000000000104	9d574856-421a-49ad-abce-151ed4988d7e	10000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000101	BRANCH	2026-10-01 10:58:12.816934+01
8bf240a0-b4f8-49e9-8e12-5050a7b49d1a	30000000-0000-4000-8000-000000000105	35a629c2-9dc2-477d-a1a4-3205e7bd28e0	10000000-0000-4000-8000-000000000002	20000000-0000-4000-8000-000000000101	BRANCH	2026-10-01 10:58:12.816934+01
21e78a97-6a79-4719-8589-9a3606a3061f	30000000-0000-4000-8000-000000000011	a8072f1b-93a4-4721-b6ce-679b0c716e6c	10000000-0000-4000-8000-000000000001	\N	ORGANIZATION	2026-10-01 10:57:34.529927+01
bf14e2ea-0ed4-4ada-a080-224aef7ab9a9	511242aa-b376-4a20-b387-34c36b9c8581	8f782415-9c62-4acf-a47b-25b327a07601	5d341369-4db2-4715-b320-af88032b233b	\N	ORGANIZATION	2026-10-07 23:00:13.983814+01
f4dcf982-73b3-4e26-a06c-e696affac181	30000000-0000-4000-8000-000000000102	5ead782a-3c12-45e1-9169-e1d7b61cf128	10000000-0000-4000-8000-000000000002	\N	ORGANIZATION	2026-10-01 10:58:12.816934+01
9cc4230f-9913-420a-abce-72281016016c	2309367d-eda7-4b73-a48c-2051f2f06f48	334c2430-ab3e-4e82-b052-d85fee8e1e69	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	BRANCH	2026-11-19 21:42:56.728077+01
7ec9c86a-5daa-4ae4-98b2-b1c8ad691aa1	868be16a-b44a-43a0-b4ee-f743942b1637	1c8044ec-bc28-456b-851b-28634690e1c0	62efdf94-efb5-4af4-93d5-12ca880dcc77	\N	ORGANIZATION	2026-11-21 11:29:52.713128+01
27f78792-87cf-4429-a8b2-9bad6658132e	30000000-0000-4000-8000-000000000008	c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	10000000-0000-4000-8000-000000000001	\N	ORGANIZATION	2026-10-01 10:57:34.529927+01
af53c3e7-f85d-4f09-99a7-91315fe15aa3	30000000-0000-4000-8000-000000000009	c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	10000000-0000-4000-8000-000000000001	\N	ORGANIZATION	2026-10-01 10:57:34.529927+01
18ddb3de-a05a-4b52-a5de-a5492424ecc0	30000000-0000-4000-8000-000000000010	c640cf37-ed06-42d7-9cd1-b8d88bf6ac73	10000000-0000-4000-8000-000000000001	\N	ORGANIZATION	2026-10-01 10:57:34.529927+01
6287d7b1-2f33-4885-b81b-78b37dc29dd9	30000000-0000-4000-8000-000000000106	4d106962-d7c6-4bc7-a0da-12baabdff2ea	10000000-0000-4000-8000-000000000002	\N	ORGANIZATION	2026-10-01 10:58:12.816934+01
c210c218-4e00-46dc-9f2f-62246fd274e9	30000000-0000-4000-8000-000000000107	4d106962-d7c6-4bc7-a0da-12baabdff2ea	10000000-0000-4000-8000-000000000002	\N	ORGANIZATION	2026-10-01 10:58:12.816934+01
\.


--
-- Data for Name: user_two_factor_auth; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.user_two_factor_auth (user_id, organization_id, secret_ciphertext, pending_secret_ciphertext, pending_expires_at, enabled, last_accepted_time_step, enabled_at, created_at, updated_at) FROM stdin;
\.


--
-- Data for Name: user_two_factor_challenges; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.user_two_factor_challenges (id, user_id, organization_id, token_hash, purpose, domain, created_at, expires_at, consumed_at, attempts) FROM stdin;
50ff82ed-7e2a-414d-b6f1-2e4e033eb654	30000000-0000-4000-8000-000000000011	10000000-0000-4000-8000-000000000001	C+qL80ElE36Chkbg+cdnnis2tF9xM8xk3pECatTj/6E=	LOGIN	SCHOOL	2026-11-18 11:11:26.344967+01	2026-11-18 11:16:26.331969+01	2026-11-18 11:11:37.325468+01	0
\.


--
-- Data for Name: user_two_factor_recovery_codes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.user_two_factor_recovery_codes (id, user_id, code_hash, salt, created_at, consumed_at) FROM stdin;
\.


--
-- Data for Name: users; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.users (id, organization_id, email, password_hash, first_name, last_name, phone, is_active, created_at, updated_at, last_login_at, other_names, custom_fields, email_verified_at) FROM stdin;
30000000-0000-4000-8000-000000000006	10000000-0000-4000-8000-000000000001	sarah.udu@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Sarah	Udu	08030000006	t	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	\N	{}	2026-10-01 10:57:34.529927+01
30000000-0000-4000-8000-000000000010	10000000-0000-4000-8000-000000000001	parent3@example.com	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Chinedu	Eze	08030000010	t	2026-10-01 10:57:34.529927+01	2026-10-01 10:57:34.529927+01	\N	\N	{}	2026-10-01 10:57:34.529927+01
30000000-0000-4000-8000-000000000103	10000000-0000-4000-8000-000000000002	teacher1@riverside.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Ngozi	Ibe	08040000103	t	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	\N	{}	2026-10-01 10:58:12.816934+01
30000000-0000-4000-8000-000000000104	10000000-0000-4000-8000-000000000002	teacher2@riverside.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Tunde	Bello	08040000104	t	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	\N	{}	2026-10-01 10:58:12.816934+01
30000000-0000-4000-8000-000000000105	10000000-0000-4000-8000-000000000002	accountant@riverside.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Funmi	Adebayo	08040000105	t	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	\N	{}	2026-10-01 10:58:12.816934+01
30000000-0000-4000-8000-000000000106	10000000-0000-4000-8000-000000000002	parent1@riverside-parents.example	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Obinna	Madu	08040000106	t	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	\N	{}	2026-10-01 10:58:12.816934+01
30000000-0000-4000-8000-000000000107	10000000-0000-4000-8000-000000000002	parent2@riverside-parents.example	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Chiamaka	Chukwu	08040000107	t	2026-10-01 10:58:12.816934+01	2026-10-01 10:58:12.816934+01	\N	\N	{}	2026-10-01 10:58:12.816934+01
87bbdc70-c54d-49b8-87f6-6b073ba5489d	10000000-0000-4000-8000-000000000001	zaproxy@example.com	$2a$10$la2MDLsoa5b7unkdkXL9eOQsu3wCqYXTU1wQc2bskbhmRqL.Jsb2u	() { :;}; echo 'x-powered-by: ShellShock-Vulnerable'	John Doe	9999999999	t	2026-11-10 19:14:02.477016+01	2026-11-11 17:16:23.407385+01	2026-11-11 17:16:23.25045+01	John Doe	{}	2026-11-11 17:16:23.407385+01
593bbb82-499b-4f55-b611-c2b537cd92fb	10000000-0000-4000-8000-000000000001	cfuser.1336@greenfield.edu.ng	$2a$10$31Vetn2BhmKmuQgBSJgXf.hOObz4Y22rjBUrGVjYz/ZmCPk79.eUu	Adaeze	Okafor	\N	t	2026-11-16 09:59:57.517066+01	2026-11-16 09:59:57.644232+01	\N	\N	{"test_badge_1336": "BG-1336"}	2026-11-16 09:59:57.644232+01
2309367d-eda7-4b73-a48c-2051f2f06f48	10000000-0000-4000-8000-000000000001	elusieemmanuel@gmail.com	$2a$10$9eE8p56KsyKdmirgOZvrr.IRCLIJHsYEw9P6/9AqzGdXW3US4z0zO	Emmanuel	Elusie	08139746712	t	2026-11-19 21:41:19.41348+01	2026-11-19 21:41:19.41348+01	\N	\N	{}	2026-11-19 21:41:19.41348+01
30000000-0000-4000-8000-000000000005	10000000-0000-4000-8000-000000000001	peter.ali@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Peter	Ali	08030000005	t	2026-10-01 10:57:34.529927+01	2026-10-18 21:34:10.971981+01	2026-10-18 21:34:10.959988+01	\N	{}	2026-10-18 21:34:10.971981+01
30000000-0000-4000-8000-000000000002	10000000-0000-4000-8000-000000000001	principal@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Grace	Eze	08030000007	t	2026-10-01 10:57:34.529927+01	2026-11-15 14:09:18.689257+01	2026-11-15 14:09:18.668726+01	\N	{}	2026-11-15 14:09:18.689257+01
30000000-0000-4000-8000-000000000003	10000000-0000-4000-8000-000000000001	john.ade@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	John	Adeyemi	08030000003	t	2026-10-01 10:57:34.529927+01	2026-11-12 11:37:50.859235+01	2026-11-12 11:37:50.782107+01	\N	{}	2026-11-12 11:37:50.859235+01
e78150b8-2c4d-42d2-9e1e-983e8d7b456b	10000000-0000-4000-8000-000000000001	cfuser.8430@greenfield.edu.ng	$2a$10$uEVQsAbIRy0qiMgNcc5nQeG1lQD762gSonESCEZ7cdaGVLkWEWpyS	Adaeze	Okafor	\N	t	2026-11-16 10:01:10.17939+01	2026-11-16 10:01:10.256922+01	\N	\N	{"test_badge_8430": "BG-8430"}	2026-11-16 10:01:10.256922+01
6ea99186-dd44-487c-adbf-b5d8cabcca52	10000000-0000-4000-8000-000000000001	lionel.messi@greenfield.edu.ng	$2a$10$uSJ7EvFzR6uf.AyvGzqmdO725P.UhRTthgRJ0t4V49NpgIYhDd1GO	Lionel	Messi	\N	f	2026-10-16 16:48:31.644449+01	2026-10-17 23:13:09.718783+01	2026-10-16 16:49:49.851962+01	\N	{}	2026-10-17 23:13:09.718783+01
30000000-0000-4000-8000-000000000001	10000000-0000-4000-8000-000000000001	admin@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Daniel	Okafor	08030000001	t	2026-10-01 10:57:34.529927+01	2026-10-19 00:29:59.725236+01	2026-10-19 00:29:59.572251+01	\N	{}	2026-10-19 00:29:59.725236+01
30000000-0000-4000-8000-000000000007	10000000-0000-4000-8000-000000000001	michael.oke@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Michael	Oke	08030000007	t	2026-10-01 10:57:34.529927+01	2026-10-14 17:24:21.627376+01	2026-10-14 17:24:21.598746+01	\N	{}	2026-10-14 17:24:21.627376+01
511242aa-b376-4a20-b387-34c36b9c8581	5d341369-4db2-4715-b320-af88032b233b	elusieemmanuel@gmail.com	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Emmanuel	Elusie	+1 505 354 9090	t	2026-10-07 23:00:13.754818+01	2026-10-07 23:00:13.754818+01	\N	\N	{}	2026-10-07 23:00:13.754818+01
30000000-0000-4000-8000-000000000008	10000000-0000-4000-8000-000000000001	parent1@example.com	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Emeka	Nwosu	08030000008	t	2026-10-01 10:57:34.529927+01	2026-11-21 17:50:11.930272+01	2026-11-21 17:50:11.877808+01	\N	{}	2026-10-21 16:33:58.07958+01
868be16a-b44a-43a0-b4ee-f743942b1637	62efdf94-efb5-4af4-93d5-12ca880dcc77	elusieemmanuel@outlook.com	$2a$10$Tw00ly.t1Bc7dC6xke8DTOzl8vGqLOgWUd7d50hOtQKt5lONGwRim	Emmanuel	Elusie	08139746712	t	2026-11-21 11:29:52.648514+01	2026-11-21 13:29:48.826392+01	2026-11-21 13:29:48.776242+01	\N	{}	2026-11-21 11:30:08.199941+01
30000000-0000-4000-8000-000000000101	10000000-0000-4000-8000-000000000002	admin@riverside.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Ada	Nwankwo	08040000101	t	2026-10-01 10:58:12.816934+01	2026-11-21 13:41:46.827431+01	2026-11-21 13:41:46.786681+01	\N	{}	2026-11-21 11:23:21.411759+01
30000000-0000-4000-8000-000000000102	10000000-0000-4000-8000-000000000002	super@riverside.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Samuel	Okeke	08040000102	t	2026-10-01 10:58:12.816934+01	2026-11-21 14:12:14.948437+01	2026-11-21 14:12:14.86133+01	\N	{}	2026-11-15 14:09:18.533699+01
30000000-0000-4000-8000-000000000011	10000000-0000-4000-8000-000000000001	super@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Victor	Anozie	08030000011	t	2026-10-01 10:57:34.529927+01	2026-11-21 20:40:48.341773+01	2026-11-21 20:40:48.309002+01	\N	{}	2026-11-21 12:04:04.757109+01
30000000-0000-4000-8000-000000000004	10000000-0000-4000-8000-000000000001	mary.obi@greenfield.edu.ng	$2a$10$G1ZVlL6ayhLgD7z9bGxxZuMSEZfVkvGElFwovVStAlQUP/RojLT6i	Mary	Obi	08030000005	t	2026-10-01 10:57:34.529927+01	2026-11-21 14:21:10.253126+01	2026-11-21 14:21:10.241117+01	\N	{}	2026-10-18 17:01:53.693092+01
30000000-0000-4000-8000-000000000009	10000000-0000-4000-8000-000000000001	parent2@example.com	\\\\\\/RojLT6i	Amaka	Okoro	08030000009	t	2026-10-01 10:57:34.529927+01	2026-11-12 11:50:22.016061+01	2026-11-12 11:50:22.004062+01	\N	{}	\N
\.


--
-- Data for Name: venues; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.venues (id, organization_id, branch_id, name, venue_type, capacity, is_exam_venue, is_active, created_at, updated_at) FROM stdin;
23ad6cb6-b7da-4c3d-8914-a64b36f9e40b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 1863	EXAMINATION_HALL	120	t	t	2026-11-16 09:10:26.279353+01	2026-11-16 09:10:26.279353+01
a3dcf671-3451-4a0a-8cd8-baeafc3d4307	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 4278	EXAMINATION_HALL	120	t	t	2026-11-16 09:13:27.470042+01	2026-11-16 09:13:27.470042+01
178f7ce0-5809-4d9c-82d7-01305cf67b5b	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 5314	EXAMINATION_HALL	120	t	t	2026-11-16 09:17:35.008516+01	2026-11-16 09:17:35.008516+01
a1960149-4295-43c4-9f94-353756e5f377	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 9911	EXAMINATION_HALL	120	t	t	2026-11-16 09:19:11.426384+01	2026-11-16 09:19:11.426384+01
688d115d-c1c1-4132-8d22-b441704c479e	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 6894	EXAMINATION_HALL	120	t	t	2026-11-16 09:29:02.333401+01	2026-11-16 09:29:02.333401+01
7858fa83-2b2f-4441-8f95-2fabd6e99c02	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 6358	EXAMINATION_HALL	120	t	t	2026-11-16 09:42:14.712031+01	2026-11-16 09:42:14.712031+01
30d2c106-7f5f-41c2-a2b9-c2120934544c	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 4822	EXAMINATION_HALL	120	t	t	2026-11-16 09:48:59.651756+01	2026-11-16 09:48:59.651756+01
0fc2a8db-9a2c-49ff-bc4d-f29cd0fb0578	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Main Exam Hall 3510	EXAMINATION_HALL	120	t	t	2026-11-16 09:51:51.549833+01	2026-11-16 09:51:51.549833+01
91a98f0b-016a-40c4-badb-994583ab5c91	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 8537	CLASSROOM	1	t	t	2026-11-16 10:05:45.937254+01	2026-11-16 10:05:45.937254+01
946e8cf1-bb4a-4e4b-bab9-09e8d64d5b38	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 4529	CLASSROOM	1	t	t	2026-11-16 10:09:00.475512+01	2026-11-16 10:09:00.475512+01
5e3ff83a-5b97-43f6-a84b-1c6b9d6066fa	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 4529	EXAMINATION_HALL	50	t	t	2026-11-16 10:09:00.525557+01	2026-11-16 10:09:00.525557+01
be203f7d-4eac-4685-8146-9c2ee0a421c8	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 5003	CLASSROOM	1	t	t	2026-11-16 10:13:55.956216+01	2026-11-16 10:13:55.956216+01
785c3ee4-ee1d-4a70-b477-333620d1209f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 5003	EXAMINATION_HALL	50	t	t	2026-11-16 10:13:56.038938+01	2026-11-16 10:13:56.038938+01
302d6bea-b380-460d-93d7-e87854687162	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 6102	CLASSROOM	1	t	t	2026-11-16 10:16:56.816624+01	2026-11-16 10:16:56.816624+01
1d700fc2-a925-4b6f-9251-908d8709cf8f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 6102	EXAMINATION_HALL	50	t	t	2026-11-16 10:16:56.863206+01	2026-11-16 10:16:56.863206+01
df31cedb-9cd4-4ba6-99bc-a19210dd57d5	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 7127	CLASSROOM	1	t	t	2026-11-16 10:20:52.050418+01	2026-11-16 10:20:52.050418+01
acb16d2a-0fba-42f6-9649-ad949b66e497	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 7127	EXAMINATION_HALL	50	t	t	2026-11-16 10:20:52.128402+01	2026-11-16 10:20:52.128402+01
72db7d88-b5ef-4bc9-bcfe-d48fd66ca986	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 4317	CLASSROOM	1	t	t	2026-11-16 10:24:18.940059+01	2026-11-16 10:24:18.940059+01
f5ac0387-1fcd-4a9a-9f58-470d6617adc3	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 4317	EXAMINATION_HALL	50	t	t	2026-11-16 10:24:18.976034+01	2026-11-16 10:24:18.976034+01
ea4184d0-ada4-4ead-96b1-27cc8b6044e9	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 9940	CLASSROOM	1	t	t	2026-11-16 10:27:00.420765+01	2026-11-16 10:27:00.420765+01
14711a55-a73c-44a0-b1e7-0c27f6f4ba49	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 9940	EXAMINATION_HALL	50	t	t	2026-11-16 10:27:00.456602+01	2026-11-16 10:27:00.456602+01
32728f1d-d870-4795-bcb7-5c710d55eebb	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 5471	CLASSROOM	1	t	t	2026-11-16 10:31:53.934994+01	2026-11-16 10:31:53.934994+01
378da826-b89d-40ad-a000-f32fb9f37776	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 5471	EXAMINATION_HALL	50	t	t	2026-11-16 10:31:54.002667+01	2026-11-16 10:31:54.002667+01
de397bd1-7c1f-4c1a-a4e9-a588f0d5cadc	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Tiny Room 5421	CLASSROOM	1	t	t	2026-11-16 10:37:50.156211+01	2026-11-16 10:37:50.156211+01
1bc54ab5-5c75-4dc5-8370-7f19f871cd0f	10000000-0000-4000-8000-000000000001	20000000-0000-4000-8000-000000000001	Hall B 5421	EXAMINATION_HALL	50	t	t	2026-11-16 10:37:50.232903+01	2026-11-16 10:37:50.232903+01
\.


--
-- Name: data_subject_request_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.data_subject_request_seq', 1002, true);


--
-- Name: support_ticket_number_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.support_ticket_number_seq', 1000, false);


--
-- Name: academic_sessions academic_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT academic_sessions_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_attachments announcement_broadcast_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcast_attachments
    ADD CONSTRAINT announcement_broadcast_attachments_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_deliveries announcement_broadcast_deliveries_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT announcement_broadcast_deliveries_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcasts announcement_broadcasts_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT announcement_broadcasts_pkey PRIMARY KEY (id);


--
-- Name: announcements announcements_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_pkey PRIMARY KEY (id);


--
-- Name: assessment_candidates assessment_candidates_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_pkey PRIMARY KEY (id);


--
-- Name: assessment_changes assessment_changes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_pkey PRIMARY KEY (id);


--
-- Name: assessment_class_sections assessment_class_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_pkey PRIMARY KEY (id);


--
-- Name: assessment_configs assessment_configs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_pkey PRIMARY KEY (id);


--
-- Name: assessment_invigilators assessment_invigilators_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_pkey PRIMARY KEY (id);


--
-- Name: assessment_session_classes assessment_session_classes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_pkey PRIMARY KEY (id);


--
-- Name: assessment_sessions assessment_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_pkey PRIMARY KEY (id);


--
-- Name: assessment_versions assessment_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_pkey PRIMARY KEY (id);


--
-- Name: assessments assessments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_pkey PRIMARY KEY (id);


--
-- Name: assets assets_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT assets_pkey PRIMARY KEY (id);


--
-- Name: assignment_resource_scopes assignment_resource_scopes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT assignment_resource_scopes_pkey PRIMARY KEY (id);


--
-- Name: attendance_records attendance_records_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_pkey PRIMARY KEY (id);


--
-- Name: attendance_sync_operations attendance_sync_operations_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_pkey PRIMARY KEY (operation_id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);


--
-- Name: branches branches_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_pkey PRIMARY KEY (id);


--
-- Name: calendar_events calendar_events_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_pkey PRIMARY KEY (id);


--
-- Name: class_section_subjects class_section_subjects_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_pkey PRIMARY KEY (id);


--
-- Name: class_sections class_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_pkey PRIMARY KEY (id);


--
-- Name: classes classes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT classes_pkey PRIMARY KEY (id);


--
-- Name: custom_form_fields custom_form_fields_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT custom_form_fields_pkey PRIMARY KEY (id);


--
-- Name: custom_form_submissions custom_form_submissions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT custom_form_submissions_pkey PRIMARY KEY (id);


--
-- Name: custom_forms custom_forms_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT custom_forms_pkey PRIMARY KEY (id);


--
-- Name: data_subject_requests data_subject_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT data_subject_requests_pkey PRIMARY KEY (id);


--
-- Name: email_verification_tokens email_verification_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_pkey PRIMARY KEY (id);


--
-- Name: email_verification_tokens email_verification_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: fee_structures fee_structures_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: grade_scales grade_scales_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.grade_scales
    ADD CONSTRAINT grade_scales_pkey PRIMARY KEY (id);


--
-- Name: internal_notifications internal_notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_pkey PRIMARY KEY (id);


--
-- Name: legal_acceptances legal_acceptances_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT legal_acceptances_pkey PRIMARY KEY (id);


--
-- Name: legal_document_versions legal_document_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT legal_document_versions_pkey PRIMARY KEY (id);


--
-- Name: legal_documents legal_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_documents
    ADD CONSTRAINT legal_documents_pkey PRIMARY KEY (id);


--
-- Name: legal_settings legal_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_settings
    ADD CONSTRAINT legal_settings_pkey PRIMARY KEY (setting_key);


--
-- Name: library_books library_books_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_pkey PRIMARY KEY (id);


--
-- Name: library_loans library_loans_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_pkey PRIMARY KEY (id);


--
-- Name: manual_payment_audits manual_payment_audits_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_pkey PRIMARY KEY (id);


--
-- Name: messages messages_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_pkey PRIMARY KEY (id);


--
-- Name: organization_branding organization_branding_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT organization_branding_pkey PRIMARY KEY (organization_id);


--
-- Name: organization_notification_settings organization_notification_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organization_notification_settings
    ADD CONSTRAINT organization_notification_settings_pkey PRIMARY KEY (id);


--
-- Name: organizations organizations_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT organizations_pkey PRIMARY KEY (id);


--
-- Name: organizations organizations_slug_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT organizations_slug_key UNIQUE (slug);


--
-- Name: parent_student_maps parent_student_maps_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_token_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_token_key UNIQUE (token);


--
-- Name: payment_adjustments payment_adjustments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_pkey PRIMARY KEY (id);


--
-- Name: permissions permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT permissions_pkey PRIMARY KEY (id);


--
-- Name: refresh_tokens refresh_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);


--
-- Name: refresh_tokens refresh_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: report_jobs report_jobs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_pkey PRIMARY KEY (id);


--
-- Name: result_override_logs result_override_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_pkey PRIMARY KEY (id);


--
-- Name: role_permissions role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT role_permissions_pkey PRIMARY KEY (role_id, permission_id);


--
-- Name: roles roles_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (id);


--
-- Name: schedule_public_settings schedule_public_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_pkey PRIMARY KEY (id);


--
-- Name: score_override_logs score_override_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT score_override_logs_pkey PRIMARY KEY (id);


--
-- Name: student_bills student_bills_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_pkey PRIMARY KEY (id);


--
-- Name: student_enrollment_histories student_enrollment_histories_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_pkey PRIMARY KEY (id);


--
-- Name: student_profiles student_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_pkey PRIMARY KEY (id);


--
-- Name: student_scores student_scores_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_pkey PRIMARY KEY (id);


--
-- Name: subjects subjects_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT subjects_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_attachments support_ticket_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT support_ticket_attachments_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_history support_ticket_history_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_history
    ADD CONSTRAINT support_ticket_history_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_messages support_ticket_messages_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_messages
    ADD CONSTRAINT support_ticket_messages_pkey PRIMARY KEY (id);


--
-- Name: support_tickets support_tickets_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT support_tickets_pkey PRIMARY KEY (id);


--
-- Name: term_results term_results_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_pkey PRIMARY KEY (id);


--
-- Name: terms terms_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.terms
    ADD CONSTRAINT terms_pkey PRIMARY KEY (id);


--
-- Name: timetable_entries timetable_entries_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_pkey PRIMARY KEY (id);


--
-- Name: timetable_periods timetable_periods_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_pkey PRIMARY KEY (id);


--
-- Name: timetable_versions timetable_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_pkey PRIMARY KEY (id);


--
-- Name: timetables timetables_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_pkey PRIMARY KEY (id);


--
-- Name: transaction_items transaction_items_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_pkey PRIMARY KEY (id);


--
-- Name: transactions transactions_payment_reference_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_payment_reference_key UNIQUE (payment_reference);


--
-- Name: transactions transactions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_deliveries uk_announcement_deliveries_target; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT uk_announcement_deliveries_target UNIQUE (broadcast_id, channel, recipient);


--
-- Name: academic_sessions uq_academic_sessions_org_name; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT uq_academic_sessions_org_name UNIQUE (organization_id, name);


--
-- Name: assessment_candidates uq_assessment_candidates_session_student; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT uq_assessment_candidates_session_student UNIQUE (session_id, student_profile_id);


--
-- Name: assessment_class_sections uq_assessment_class_sections; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT uq_assessment_class_sections UNIQUE (assessment_id, class_section_id);


--
-- Name: assessment_invigilators uq_assessment_invigilators_session_user; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT uq_assessment_invigilators_session_user UNIQUE (session_id, user_id);


--
-- Name: assessment_session_classes uq_assessment_session_classes; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT uq_assessment_session_classes UNIQUE (session_id, class_section_id);


--
-- Name: assessment_versions uq_assessment_versions_number; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT uq_assessment_versions_number UNIQUE (assessment_id, version_number);


--
-- Name: assessments uq_assessments_branch_term_name; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT uq_assessments_branch_term_name UNIQUE (branch_id, term_id, name);


--
-- Name: assets uq_assets_org_id; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT uq_assets_org_id UNIQUE (organization_id, id);


--
-- Name: assets uq_assets_storage_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT uq_assets_storage_key UNIQUE (storage_key);


--
-- Name: assignment_resource_scopes uq_assignment_resource_scope; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT uq_assignment_resource_scope UNIQUE (assignment_id, resource_type, resource_id);


--
-- Name: student_profiles uq_branch_admission; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT uq_branch_admission UNIQUE (branch_id, admission_number);


--
-- Name: branches uq_branches_id_org; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT uq_branches_id_org UNIQUE (id, organization_id);


--
-- Name: branches uq_branches_organization_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT uq_branches_organization_code UNIQUE (organization_id, code);


--
-- Name: classes uq_classes_org_name; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT uq_classes_org_name UNIQUE (organization_id, name);


--
-- Name: custom_form_fields uq_custom_form_fields_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT uq_custom_form_fields_key UNIQUE (form_id, field_key);


--
-- Name: custom_forms uq_custom_forms_org_id; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT uq_custom_forms_org_id UNIQUE (organization_id, id);


--
-- Name: custom_forms uq_custom_forms_org_slug; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT uq_custom_forms_org_slug UNIQUE (organization_id, slug);


--
-- Name: data_subject_requests uq_dsr_reference; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT uq_dsr_reference UNIQUE (reference);


--
-- Name: legal_documents uq_legal_documents_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_documents
    ADD CONSTRAINT uq_legal_documents_key UNIQUE (doc_key);


--
-- Name: legal_document_versions uq_legal_versions_label; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT uq_legal_versions_label UNIQUE (document_id, version_label);


--
-- Name: organization_notification_settings uq_organization_notification_setting; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organization_notification_settings
    ADD CONSTRAINT uq_organization_notification_setting UNIQUE (organization_id, setting_group, setting_key);


--
-- Name: parent_student_maps uq_parent_student; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT uq_parent_student UNIQUE (parent_user_id, student_profile_id);


--
-- Name: payment_adjustments uq_payment_adjustment_type; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT uq_payment_adjustment_type UNIQUE (transaction_id, type);


--
-- Name: permissions uq_permissions_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT uq_permissions_code UNIQUE (code);


--
-- Name: roles uq_roles_org_name; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT uq_roles_org_name UNIQUE (organization_id, name);


--
-- Name: schedule_public_settings uq_schedule_public_settings_branch; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT uq_schedule_public_settings_branch UNIQUE (organization_id, branch_id);


--
-- Name: class_section_subjects uq_section_subject; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT uq_section_subject UNIQUE (class_section_id, subject_id);


--
-- Name: student_scores uq_student_assessment; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT uq_student_assessment UNIQUE (student_profile_id, assessment_config_id);


--
-- Name: student_bills uq_student_bill_item; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT uq_student_bill_item UNIQUE (student_profile_id, fee_structure_id);


--
-- Name: term_results uq_student_term_result; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT uq_student_term_result UNIQUE (student_profile_id, term_id);


--
-- Name: subjects uq_subjects_org_code; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT uq_subjects_org_code UNIQUE (organization_id, code);


--
-- Name: support_ticket_attachments uq_support_attachments_storage_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT uq_support_attachments_storage_key UNIQUE (storage_key);


--
-- Name: support_tickets uq_support_tickets_number; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT uq_support_tickets_number UNIQUE (ticket_number);


--
-- Name: timetable_entries uq_timetable_entries_section_slot; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT uq_timetable_entries_section_slot UNIQUE (version_id, class_section_id, day_of_week, start_period_id);


--
-- Name: timetable_periods uq_timetable_periods_branch_sequence; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT uq_timetable_periods_branch_sequence UNIQUE (branch_id, sequence);


--
-- Name: timetable_versions uq_timetable_versions_number; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT uq_timetable_versions_number UNIQUE (timetable_id, version_number);


--
-- Name: timetables uq_timetables_logical; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT uq_timetables_logical UNIQUE (organization_id, branch_id, academic_session_id, term_id);


--
-- Name: users uq_users_org_email; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT uq_users_org_email UNIQUE (organization_id, email);


--
-- Name: venues uq_venues_branch_name; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT uq_venues_branch_name UNIQUE (branch_id, name);


--
-- Name: user_role_assignments user_role_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_pkey PRIMARY KEY (id);


--
-- Name: user_two_factor_auth user_two_factor_auth_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT user_two_factor_auth_pkey PRIMARY KEY (user_id);


--
-- Name: user_two_factor_challenges user_two_factor_challenges_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT user_two_factor_challenges_pkey PRIMARY KEY (id);


--
-- Name: user_two_factor_recovery_codes user_two_factor_recovery_codes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_recovery_codes
    ADD CONSTRAINT user_two_factor_recovery_codes_pkey PRIMARY KEY (id);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: venues venues_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_announcement_attachments_broadcast; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_attachments_broadcast ON public.announcement_broadcast_attachments USING btree (broadcast_id);


--
-- Name: idx_announcement_broadcasts_branch_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_branch_created ON public.announcement_broadcasts USING btree (organization_id, branch_id, created_at DESC);


--
-- Name: idx_announcement_broadcasts_org_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_org_created ON public.announcement_broadcasts USING btree (organization_id, created_at DESC);


--
-- Name: idx_announcement_broadcasts_pending; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_pending ON public.announcement_broadcasts USING btree (next_attempt_at, created_at) WHERE ((dispatch_status)::text = 'PENDING'::text);


--
-- Name: idx_announcement_broadcasts_polling_v2; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_polling_v2 ON public.announcement_broadcasts USING btree (dispatch_status, scheduled_for, next_attempt_at);


--
-- Name: idx_announcement_broadcasts_processing; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_processing ON public.announcement_broadcasts USING btree (claimed_at) WHERE ((dispatch_status)::text = 'PROCESSING'::text);


--
-- Name: idx_announcement_broadcasts_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_broadcasts_status ON public.announcement_broadcasts USING btree (dispatch_status);


--
-- Name: idx_announcement_deliveries_broadcast_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcement_deliveries_broadcast_status ON public.announcement_broadcast_deliveries USING btree (broadcast_id, status);


--
-- Name: idx_announcements_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_announcements_scope ON public.announcements USING btree (organization_id, branch_id, status);


--
-- Name: idx_ars_assignment; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ars_assignment ON public.assignment_resource_scopes USING btree (assignment_id);


--
-- Name: idx_ars_resource; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ars_resource ON public.assignment_resource_scopes USING btree (resource_type, resource_id);


--
-- Name: idx_assessment_candidates_session; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_candidates_session ON public.assessment_candidates USING btree (session_id, included);


--
-- Name: idx_assessment_candidates_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_candidates_student ON public.assessment_candidates USING btree (student_profile_id, included);


--
-- Name: idx_assessment_changes_assessment; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_changes_assessment ON public.assessment_changes USING btree (assessment_id, created_at);


--
-- Name: idx_assessment_class_sections_section; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_class_sections_section ON public.assessment_class_sections USING btree (class_section_id);


--
-- Name: idx_assessment_configs_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_configs_branch ON public.assessment_configs USING btree (branch_id);


--
-- Name: idx_assessment_configs_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_configs_org ON public.assessment_configs USING btree (organization_id);


--
-- Name: idx_assessment_invigilators_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_invigilators_user ON public.assessment_invigilators USING btree (user_id);


--
-- Name: idx_assessment_session_classes_section; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_session_classes_section ON public.assessment_session_classes USING btree (class_section_id);


--
-- Name: idx_assessment_sessions_subject; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_sessions_subject ON public.assessment_sessions USING btree (subject_id);


--
-- Name: idx_assessment_sessions_venue_slot; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_sessions_venue_slot ON public.assessment_sessions USING btree (venue_id, assessment_date, start_time);


--
-- Name: idx_assessment_sessions_version_date; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_sessions_version_date ON public.assessment_sessions USING btree (version_id, assessment_date);


--
-- Name: idx_assessment_versions_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessment_versions_status ON public.assessment_versions USING btree (assessment_id, status);


--
-- Name: idx_assessments_branch_dates; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessments_branch_dates ON public.assessments USING btree (branch_id, start_date, end_date);


--
-- Name: idx_assessments_branch_type; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessments_branch_type ON public.assessments USING btree (branch_id, assessment_type);


--
-- Name: idx_assessments_term; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assessments_term ON public.assessments USING btree (term_id);


--
-- Name: idx_assets_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assets_branch ON public.assets USING btree (branch_id) WHERE (branch_id IS NOT NULL);


--
-- Name: idx_assets_org_category; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assets_org_category ON public.assets USING btree (organization_id, category);


--
-- Name: idx_assets_org_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_assets_org_created ON public.assets USING btree (organization_id, created_at DESC);


--
-- Name: idx_audit_logs_entity; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_audit_logs_entity ON public.audit_logs USING btree (organization_id, entity_type, entity_id);


--
-- Name: idx_audit_logs_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_audit_logs_scope ON public.audit_logs USING btree (organization_id, branch_id, created_at);


--
-- Name: idx_branches_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_branches_org ON public.branches USING btree (organization_id);


--
-- Name: idx_calendar_events_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_calendar_events_lookup ON public.calendar_events USING btree (organization_id, start_date, end_date);


--
-- Name: idx_class_sections_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_class_sections_branch ON public.class_sections USING btree (branch_id);


--
-- Name: idx_class_sections_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_class_sections_org ON public.class_sections USING btree (organization_id);


--
-- Name: idx_classes_section_category; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_classes_section_category ON public.classes USING btree (section_category);


--
-- Name: idx_custom_form_fields_form; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_custom_form_fields_form ON public.custom_form_fields USING btree (organization_id, form_id, sort_order);


--
-- Name: idx_custom_form_submissions_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_custom_form_submissions_branch ON public.custom_form_submissions USING btree (organization_id, form_id, branch_id, created_at DESC);


--
-- Name: idx_custom_form_submissions_form; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_custom_form_submissions_form ON public.custom_form_submissions USING btree (organization_id, form_id, created_at DESC);


--
-- Name: idx_custom_form_submissions_submitter; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_custom_form_submissions_submitter ON public.custom_form_submissions USING btree (organization_id, form_id, submitted_by) WHERE (submitted_by IS NOT NULL);


--
-- Name: idx_custom_forms_org_purpose_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_custom_forms_org_purpose_status ON public.custom_forms USING btree (organization_id, purpose, status);


--
-- Name: idx_dsr_email; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_dsr_email ON public.data_subject_requests USING btree (lower((requester_email)::text), created_at DESC);


--
-- Name: idx_dsr_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_dsr_org ON public.data_subject_requests USING btree (organization_id) WHERE (organization_id IS NOT NULL);


--
-- Name: idx_dsr_status_due; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_dsr_status_due ON public.data_subject_requests USING btree (status, due_at);


--
-- Name: idx_email_verification_tokens_organization_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_email_verification_tokens_organization_id ON public.email_verification_tokens USING btree (organization_id);


--
-- Name: idx_email_verification_tokens_user_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_email_verification_tokens_user_id ON public.email_verification_tokens USING btree (user_id);


--
-- Name: idx_fee_structures_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_fee_structures_lookup ON public.fee_structures USING btree (branch_id, academic_session_id, is_active);


--
-- Name: idx_grade_scales_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_grade_scales_org ON public.grade_scales USING btree (organization_id);


--
-- Name: idx_internal_notifications_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_internal_notifications_lookup ON public.internal_notifications USING btree (branch_id, is_read);


--
-- Name: idx_internal_notifications_target_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_internal_notifications_target_user ON public.internal_notifications USING btree (target_user_id);


--
-- Name: idx_legal_acceptances_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_legal_acceptances_org ON public.legal_acceptances USING btree (organization_id, accepted_at DESC);


--
-- Name: idx_legal_versions_document; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_legal_versions_document ON public.legal_document_versions USING btree (document_id, created_at DESC);


--
-- Name: idx_library_books_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_library_books_scope ON public.library_books USING btree (organization_id, branch_id, archived);


--
-- Name: idx_library_loans_borrower_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_library_loans_borrower_student ON public.library_loans USING btree (borrower_student_id) WHERE (borrower_student_id IS NOT NULL);


--
-- Name: idx_library_loans_borrower_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_library_loans_borrower_user ON public.library_loans USING btree (borrower_user_id) WHERE (borrower_user_id IS NOT NULL);


--
-- Name: idx_library_loans_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_library_loans_scope ON public.library_loans USING btree (organization_id, branch_id, status);


--
-- Name: idx_messages_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_messages_scope ON public.messages USING btree (organization_id, branch_id, sent_at);


--
-- Name: idx_mpa_transaction; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_mpa_transaction ON public.manual_payment_audits USING btree (transaction_id);


--
-- Name: idx_organization_notification_settings_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_organization_notification_settings_org ON public.organization_notification_settings USING btree (organization_id);


--
-- Name: idx_organizations_contact_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_organizations_contact_lookup ON public.organizations USING btree (phone);


--
-- Name: idx_organizations_deletion_due; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_organizations_deletion_due ON public.organizations USING btree (deletion_scheduled_for) WHERE (lifecycle_status = 'PENDING_DELETION'::public.organization_lifecycle_status);


--
-- Name: idx_organizations_email; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_organizations_email ON public.organizations USING btree (email);


--
-- Name: idx_password_reset_token_lookup; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_password_reset_token_lookup ON public.password_reset_tokens USING btree (token);


--
-- Name: idx_payment_adjustments_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_payment_adjustments_branch ON public.payment_adjustments USING btree (organization_id, branch_id);


--
-- Name: idx_refresh_tokens_hash; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_refresh_tokens_hash ON public.refresh_tokens USING btree (token_hash);


--
-- Name: idx_refresh_tokens_user_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_refresh_tokens_user_id ON public.refresh_tokens USING btree (user_id);


--
-- Name: idx_report_jobs_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_report_jobs_scope ON public.report_jobs USING btree (organization_id, branch_id, created_at);


--
-- Name: idx_result_override_logs_result; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_result_override_logs_result ON public.result_override_logs USING btree (term_result_id, logged_at DESC);


--
-- Name: idx_role_permissions_permission; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_role_permissions_permission ON public.role_permissions USING btree (permission_id);


--
-- Name: idx_roles_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_roles_organization ON public.roles USING btree (organization_id);


--
-- Name: idx_seh_transferred_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_seh_transferred_at ON public.student_enrollment_histories USING btree (transferred_at);


--
-- Name: idx_seh_updated_at; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_seh_updated_at ON public.student_scores USING btree (updated_at);


--
-- Name: idx_student_bills_profile; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_bills_profile ON public.student_bills USING btree (student_profile_id);


--
-- Name: idx_student_profiles_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_profiles_branch ON public.student_profiles USING btree (branch_id);


--
-- Name: idx_student_profiles_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_profiles_org ON public.student_profiles USING btree (organization_id);


--
-- Name: idx_student_scores_config; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_scores_config ON public.student_scores USING btree (assessment_config_id);


--
-- Name: idx_student_scores_section_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_scores_section_student ON public.student_scores USING btree (class_section_id, student_profile_id);


--
-- Name: idx_student_scores_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_student_scores_student ON public.student_scores USING btree (student_profile_id);


--
-- Name: idx_students_section_branch_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_students_section_branch_org ON public.student_profiles USING btree (current_class_section_id, branch_id, organization_id);


--
-- Name: idx_support_attachments_message; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_attachments_message ON public.support_ticket_attachments USING btree (message_id) WHERE (message_id IS NOT NULL);


--
-- Name: idx_support_attachments_ticket; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_attachments_ticket ON public.support_ticket_attachments USING btree (ticket_id, created_at);


--
-- Name: idx_support_history_ticket_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_history_ticket_created ON public.support_ticket_history USING btree (ticket_id, created_at, id);


--
-- Name: idx_support_messages_ticket_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_messages_ticket_created ON public.support_ticket_messages USING btree (ticket_id, created_at, id);


--
-- Name: idx_support_tickets_assigned; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_assigned ON public.support_tickets USING btree (assigned_to) WHERE (assigned_to IS NOT NULL);


--
-- Name: idx_support_tickets_branch_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_branch_created ON public.support_tickets USING btree (branch_id, created_at DESC) WHERE (branch_id IS NOT NULL);


--
-- Name: idx_support_tickets_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_created ON public.support_tickets USING btree (created_at DESC);


--
-- Name: idx_support_tickets_creator; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_creator ON public.support_tickets USING btree (organization_id, created_by, created_at DESC);


--
-- Name: idx_support_tickets_org_created; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_org_created ON public.support_tickets USING btree (organization_id, created_at DESC);


--
-- Name: idx_support_tickets_status_priority; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_support_tickets_status_priority ON public.support_tickets USING btree (status, priority);


--
-- Name: idx_term_results_section_term_average; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_term_results_section_term_average ON public.term_results USING btree (class_section_id, term_id, average_score DESC);


--
-- Name: idx_term_results_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_term_results_student ON public.term_results USING btree (student_profile_id);


--
-- Name: idx_terms_session; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_terms_session ON public.terms USING btree (academic_session_id);


--
-- Name: idx_timetable_entries_group; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_entries_group ON public.timetable_entries USING btree (version_id, group_id);


--
-- Name: idx_timetable_entries_section; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_entries_section ON public.timetable_entries USING btree (class_section_id, day_of_week);


--
-- Name: idx_timetable_entries_teacher; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_entries_teacher ON public.timetable_entries USING btree (teacher_id, day_of_week);


--
-- Name: idx_timetable_entries_venue; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_entries_venue ON public.timetable_entries USING btree (venue_id, day_of_week);


--
-- Name: idx_timetable_entries_version; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_entries_version ON public.timetable_entries USING btree (version_id);


--
-- Name: idx_timetable_periods_branch_active; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_periods_branch_active ON public.timetable_periods USING btree (branch_id, is_active, sequence);


--
-- Name: idx_timetable_periods_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_periods_org ON public.timetable_periods USING btree (organization_id);


--
-- Name: idx_timetable_versions_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetable_versions_status ON public.timetable_versions USING btree (timetable_id, status);


--
-- Name: idx_timetables_branch_term; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_timetables_branch_term ON public.timetables USING btree (branch_id, term_id);


--
-- Name: idx_transactions_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_transactions_branch ON public.transactions USING btree (branch_id);


--
-- Name: idx_transactions_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_transactions_org ON public.transactions USING btree (organization_id);


--
-- Name: idx_transactions_student; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_transactions_student ON public.transactions USING btree (student_profile_id);


--
-- Name: idx_ura_branch; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ura_branch ON public.user_role_assignments USING btree (branch_id);


--
-- Name: idx_ura_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ura_org ON public.user_role_assignments USING btree (organization_id);


--
-- Name: idx_ura_role; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ura_role ON public.user_role_assignments USING btree (role_id);


--
-- Name: idx_ura_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_ura_user ON public.user_role_assignments USING btree (user_id);


--
-- Name: idx_user_2fa_auth_organization; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_user_2fa_auth_organization ON public.user_two_factor_auth USING btree (organization_id);


--
-- Name: idx_user_2fa_challenge_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_user_2fa_challenge_user ON public.user_two_factor_challenges USING btree (user_id);


--
-- Name: idx_user_2fa_recovery_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_user_2fa_recovery_user ON public.user_two_factor_recovery_codes USING btree (user_id);


--
-- Name: idx_users_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_users_org ON public.users USING btree (organization_id);


--
-- Name: idx_venues_branch_active; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_venues_branch_active ON public.venues USING btree (branch_id, is_active);


--
-- Name: idx_venues_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_venues_org ON public.venues USING btree (organization_id);


--
-- Name: ix_attendance_sync_actor; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX ix_attendance_sync_actor ON public.attendance_sync_operations USING btree (organization_id, actor_user_id, created_at);


--
-- Name: ix_attendance_sync_record; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX ix_attendance_sync_record ON public.attendance_sync_operations USING btree (attendance_record_id, created_at);


--
-- Name: uk_user_2fa_challenge_token_hash; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uk_user_2fa_challenge_token_hash ON public.user_two_factor_challenges USING btree (token_hash);


--
-- Name: uq_assessment_versions_one_published; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_assessment_versions_one_published ON public.assessment_versions USING btree (assessment_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_attendance_daily; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_attendance_daily ON public.attendance_records USING btree (student_profile_id, date) WHERE (subject_id IS NULL);


--
-- Name: uq_attendance_subject; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_attendance_subject ON public.attendance_records USING btree (student_profile_id, date, subject_id) WHERE (subject_id IS NOT NULL);


--
-- Name: uq_custom_forms_built_in; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_custom_forms_built_in ON public.custom_forms USING btree (organization_id, purpose) WHERE ((purpose)::text <> 'STANDALONE'::text);


--
-- Name: uq_legal_acceptance_org; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_legal_acceptance_org ON public.legal_acceptances USING btree (version_id, organization_id) WHERE ((scope)::text = 'ORGANIZATION'::text);


--
-- Name: uq_legal_acceptance_user; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_legal_acceptance_user ON public.legal_acceptances USING btree (version_id, user_id) WHERE ((scope)::text = 'USER'::text);


--
-- Name: uq_legal_one_published; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_legal_one_published ON public.legal_document_versions USING btree (document_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_timetable_versions_one_published; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_timetable_versions_one_published ON public.timetable_versions USING btree (timetable_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_user_role_assignment_scope; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_user_role_assignment_scope ON public.user_role_assignments USING btree (user_id, role_id, branch_id) NULLS NOT DISTINCT;


--
-- Name: legal_acceptances trg_legal_acceptances_append_only; Type: TRIGGER; Schema: public; Owner: postgres
--

CREATE TRIGGER trg_legal_acceptances_append_only BEFORE DELETE OR UPDATE ON public.legal_acceptances FOR EACH ROW EXECUTE FUNCTION public.legal_acceptances_append_only();


--
-- Name: legal_document_versions trg_legal_versions_immutable; Type: TRIGGER; Schema: public; Owner: postgres
--

CREATE TRIGGER trg_legal_versions_immutable BEFORE DELETE OR UPDATE ON public.legal_document_versions FOR EACH ROW EXECUTE FUNCTION public.legal_versions_immutable();


--
-- Name: support_ticket_history trg_support_history_append_only; Type: TRIGGER; Schema: public; Owner: postgres
--

CREATE TRIGGER trg_support_history_append_only BEFORE DELETE OR UPDATE ON public.support_ticket_history FOR EACH ROW EXECUTE FUNCTION public.support_ticket_history_append_only();


--
-- Name: academic_sessions academic_sessions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT academic_sessions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: assessment_candidates assessment_candidates_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_candidates assessment_candidates_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: assessment_changes assessment_changes_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessment_changes assessment_changes_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_changes assessment_changes_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.assessment_versions(id) ON DELETE SET NULL;


--
-- Name: assessment_class_sections assessment_class_sections_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_class_sections assessment_class_sections_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: assessment_invigilators assessment_invigilators_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_invigilators assessment_invigilators_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: assessment_session_classes assessment_session_classes_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: assessment_session_classes assessment_session_classes_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_sessions assessment_sessions_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: assessment_sessions assessment_sessions_venue_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE RESTRICT;


--
-- Name: assessment_sessions assessment_sessions_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.assessment_versions(id) ON DELETE CASCADE;


--
-- Name: assessment_versions assessment_versions_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_versions assessment_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessment_versions assessment_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessments assessments_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessments assessments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: attendance_sync_operations attendance_sync_operations_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_attendance_record_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_attendance_record_id_fkey FOREIGN KEY (attendance_record_id) REFERENCES public.attendance_records(id) ON DELETE RESTRICT;


--
-- Name: attendance_sync_operations attendance_sync_operations_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id);


--
-- Name: audit_logs audit_logs_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: audit_logs audit_logs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: audit_logs audit_logs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: branches branches_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: class_section_subjects class_section_subjects_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: class_section_subjects class_section_subjects_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: class_section_subjects class_section_subjects_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: class_sections class_sections_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_class_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_class_teacher_id_fkey FOREIGN KEY (class_teacher_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: classes classes_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT classes_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: email_verification_tokens email_verification_tokens_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: email_verification_tokens email_verification_tokens_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: fee_structures fee_structures_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcast_attachments fk_announcement_attachments_broadcast; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcast_attachments
    ADD CONSTRAINT fk_announcement_attachments_broadcast FOREIGN KEY (broadcast_id) REFERENCES public.announcement_broadcasts(id) ON DELETE CASCADE;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_created_by; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcast_deliveries fk_announcement_deliveries_broadcast; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT fk_announcement_deliveries_broadcast FOREIGN KEY (broadcast_id) REFERENCES public.announcement_broadcasts(id) ON DELETE CASCADE;


--
-- Name: assignment_resource_scopes fk_ars_assignment; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT fk_ars_assignment FOREIGN KEY (assignment_id) REFERENCES public.user_role_assignments(id) ON DELETE CASCADE;


--
-- Name: assessment_configs fk_assessment_configs_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT fk_assessment_configs_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: assets fk_assets_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: assets fk_assets_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: assets fk_assets_uploader; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_uploader FOREIGN KEY (uploaded_by) REFERENCES public.users(id);


--
-- Name: organization_branding fk_branding_logo_same_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT fk_branding_logo_same_org FOREIGN KEY (organization_id, logo_asset_id) REFERENCES public.assets(organization_id, id);


--
-- Name: organization_branding fk_branding_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT fk_branding_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_events fk_ce_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT fk_ce_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE CASCADE;


--
-- Name: calendar_events fk_ce_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT fk_ce_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: class_sections fk_class_sections_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT fk_class_sections_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: custom_form_fields fk_custom_form_fields_form; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT fk_custom_form_fields_form FOREIGN KEY (organization_id, form_id) REFERENCES public.custom_forms(organization_id, id) ON DELETE CASCADE;


--
-- Name: custom_form_submissions fk_custom_form_submissions_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_branch FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: custom_form_submissions fk_custom_form_submissions_form; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_form FOREIGN KEY (organization_id, form_id) REFERENCES public.custom_forms(organization_id, id) ON DELETE CASCADE;


--
-- Name: custom_form_submissions fk_custom_form_submissions_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_user FOREIGN KEY (submitted_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_forms fk_custom_forms_creator; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT fk_custom_forms_creator FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_forms fk_custom_forms_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT fk_custom_forms_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: data_subject_requests fk_dsr_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT fk_dsr_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE SET NULL;


--
-- Name: data_subject_requests fk_dsr_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT fk_dsr_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: fee_structures fk_fee_structures_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fk_fee_structures_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: internal_notifications fk_internal_notifications_target_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT fk_internal_notifications_target_user FOREIGN KEY (target_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_version; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_version FOREIGN KEY (version_id) REFERENCES public.legal_document_versions(id);


--
-- Name: legal_document_versions fk_legal_versions_document; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT fk_legal_versions_document FOREIGN KEY (document_id) REFERENCES public.legal_documents(id) ON DELETE CASCADE;


--
-- Name: organizations fk_organizations_default_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT fk_organizations_default_branch FOREIGN KEY (default_branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: password_reset_tokens fk_password_reset_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: refresh_tokens fk_refresh_tokens_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: role_permissions fk_role_permissions_permission; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_id) REFERENCES public.permissions(id) ON DELETE CASCADE;


--
-- Name: role_permissions fk_role_permissions_role; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;


--
-- Name: roles fk_roles_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT fk_roles_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: score_override_logs fk_sol_admin; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT fk_sol_admin FOREIGN KEY (overridden_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: score_override_logs fk_sol_score; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT fk_sol_score FOREIGN KEY (student_score_id) REFERENCES public.student_scores(id) ON DELETE CASCADE;


--
-- Name: student_profiles fk_student_profiles_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT fk_student_profiles_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: support_ticket_attachments fk_support_attachments_message; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT fk_support_attachments_message FOREIGN KEY (message_id) REFERENCES public.support_ticket_messages(id) ON DELETE SET NULL;


--
-- Name: support_ticket_attachments fk_support_attachments_ticket; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT fk_support_attachments_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_ticket_history fk_support_history_ticket; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_history
    ADD CONSTRAINT fk_support_history_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_ticket_messages fk_support_messages_ticket; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_ticket_messages
    ADD CONSTRAINT fk_support_messages_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_tickets fk_support_tickets_branch; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: support_tickets fk_support_tickets_creator; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_creator FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: support_tickets fk_support_tickets_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: transactions fk_transactions_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT fk_transactions_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: user_role_assignments fk_ura_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_role; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_auth fk_user_2fa_auth_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT fk_user_2fa_auth_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_auth fk_user_2fa_auth_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT fk_user_2fa_auth_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_challenges fk_user_2fa_challenge_organization; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT fk_user_2fa_challenge_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_challenges fk_user_2fa_challenge_user; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT fk_user_2fa_challenge_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_recovery_codes fk_user_2fa_recovery_auth; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.user_two_factor_recovery_codes
    ADD CONSTRAINT fk_user_2fa_recovery_auth FOREIGN KEY (user_id) REFERENCES public.user_two_factor_auth(user_id) ON DELETE CASCADE;


--
-- Name: grade_scales grade_scales_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.grade_scales
    ADD CONSTRAINT grade_scales_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: internal_notifications internal_notifications_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: internal_notifications internal_notifications_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_books library_books_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: library_books library_books_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_book_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_book_id_fkey FOREIGN KEY (book_id) REFERENCES public.library_books(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_borrower_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_borrower_id_fkey FOREIGN KEY (borrower_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_borrower_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_borrower_student_id_fkey FOREIGN KEY (borrower_student_id) REFERENCES public.student_profiles(id);


--
-- Name: library_loans library_loans_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_issued_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_issued_by_fkey FOREIGN KEY (issued_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_returned_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_returned_by_fkey FOREIGN KEY (returned_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: manual_payment_audits manual_payment_audits_accountant_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_accountant_user_id_fkey FOREIGN KEY (accountant_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: manual_payment_audits manual_payment_audits_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: messages messages_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: messages messages_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: messages messages_recipient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: messages messages_sender_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_sender_id_fkey FOREIGN KEY (sender_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: parent_student_maps parent_student_maps_parent_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_parent_user_id_fkey FOREIGN KEY (parent_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: parent_student_maps parent_student_maps_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: report_jobs report_jobs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: report_jobs report_jobs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: report_jobs report_jobs_requested_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_requested_by_fkey FOREIGN KEY (requested_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: result_override_logs result_override_logs_overridden_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_overridden_by_fkey FOREIGN KEY (overridden_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: result_override_logs result_override_logs_term_result_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_term_result_id_fkey FOREIGN KEY (term_result_id) REFERENCES public.term_results(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: student_bills student_bills_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structures(id) ON DELETE RESTRICT;


--
-- Name: student_bills student_bills_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: student_profiles student_profiles_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: student_profiles student_profiles_current_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_current_class_section_id_fkey FOREIGN KEY (current_class_section_id) REFERENCES public.class_sections(id) ON DELETE SET NULL;


--
-- Name: student_scores student_scores_assessment_config_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_assessment_config_id_fkey FOREIGN KEY (assessment_config_id) REFERENCES public.assessment_configs(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: subjects subjects_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT subjects_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_grade_scale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_grade_scale_id_fkey FOREIGN KEY (grade_scale_id) REFERENCES public.grade_scales(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: terms terms_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.terms
    ADD CONSTRAINT terms_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_end_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_end_period_id_fkey FOREIGN KEY (end_period_id) REFERENCES public.timetable_periods(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_start_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_start_period_id_fkey FOREIGN KEY (start_period_id) REFERENCES public.timetable_periods(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_venue_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.timetable_versions(id) ON DELETE CASCADE;


--
-- Name: timetable_periods timetable_periods_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: timetable_periods timetable_periods_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: timetable_versions timetable_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetable_versions timetable_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetable_versions timetable_versions_timetable_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_timetable_id_fkey FOREIGN KEY (timetable_id) REFERENCES public.timetables(id) ON DELETE CASCADE;


--
-- Name: timetables timetables_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetables timetables_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structures(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_student_bill_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_student_bill_id_fkey FOREIGN KEY (student_bill_id) REFERENCES public.student_bills(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: transactions transactions_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: transactions transactions_paid_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_paid_by_fkey FOREIGN KEY (paid_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: transactions transactions_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: users users_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: venues venues_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: venues venues_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- PostgreSQL database dump complete
--

\unrestrict bjmWz33KMwnEnuKNmeGVmkyyoX96MciwN46Xd7LI71fOrUfDBgMgdl8aYg4gDfN

