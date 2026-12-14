--
-- PostgreSQL database dump
--

\restrict OamnP5q066i8S6M8hrVgzRiPkx80AbUXsLhm6muhWDg5bhw0Xv0bivihHDBugks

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
-- Name: EXTENSION "uuid-ossp"; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION "uuid-ossp" IS 'generate universally unique identifiers (UUIDs)';


--
-- Name: attendance_status_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.attendance_status_enum AS ENUM (
    'PRESENT',
    'ABSENT',
    'LATE',
    'EXCUSED'
);


--
-- Name: enrollment_status_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.enrollment_status_enum AS ENUM (
    'ACTIVE',
    'GRADUATED',
    'WITHDRAWN',
    'SUSPENDED',
    'EXPELLED'
);


--
-- Name: gender_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.gender_enum AS ENUM (
    'MALE',
    'FEMALE',
    'OTHER'
);


--
-- Name: organization_lifecycle_status; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.organization_lifecycle_status AS ENUM (
    'ACTIVE',
    'PENDING_DELETION'
);


--
-- Name: parent_relationship_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.parent_relationship_enum AS ENUM (
    'FATHER',
    'MOTHER',
    'GUARDIAN'
);


--
-- Name: payment_method_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.payment_method_enum AS ENUM (
    'CARD',
    'BANK_TRANSFER',
    'CASH',
    'USSD',
    'ONLINE'
);


--
-- Name: result_status_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.result_status_enum AS ENUM (
    'DRAFT',
    'FINALIZED'
);


--
-- Name: subscription_tier_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.subscription_tier_enum AS ENUM (
    'BASIC',
    'PRO',
    'ENTERPRISE'
);


--
-- Name: term_status_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.term_status_enum AS ENUM (
    'ACTIVE',
    'SOFT_LOCKED',
    'ARCHIVED'
);


--
-- Name: transaction_status_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.transaction_status_enum AS ENUM (
    'PENDING',
    'SUCCESSFUL',
    'FAILED',
    'MANUALLY_VERIFIED'
);


--
-- Name: legal_acceptances_append_only(); Type: FUNCTION; Schema: public; Owner: -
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


--
-- Name: legal_versions_immutable(); Type: FUNCTION; Schema: public; Owner: -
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


--
-- Name: support_ticket_history_append_only(); Type: FUNCTION; Schema: public; Owner: -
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


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: academic_sessions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: announcement_broadcast_attachments; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: announcement_broadcast_deliveries; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: announcement_broadcasts; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: announcements; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessment_candidates; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessment_changes; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessment_class_sections; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assessment_class_sections (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assessment_id uuid NOT NULL,
    class_section_id uuid NOT NULL
);


--
-- Name: assessment_configs; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessment_invigilators; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assessment_invigilators (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    session_id uuid NOT NULL,
    user_id uuid NOT NULL,
    invigilator_role character varying(20) DEFAULT 'INVIGILATOR'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assessment_invigilators_role CHECK (((invigilator_role)::text = ANY ((ARRAY['CHIEF'::character varying, 'INVIGILATOR'::character varying])::text[])))
);


--
-- Name: assessment_session_classes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assessment_session_classes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    session_id uuid NOT NULL,
    class_section_id uuid NOT NULL
);


--
-- Name: assessment_sessions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessment_versions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assessments; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assets; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: assignment_attachments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_attachments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    asset_id uuid NOT NULL
);


--
-- Name: assignment_recipients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_recipients (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    source character varying(20) DEFAULT 'DERIVED'::character varying NOT NULL,
    included boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assignment_recipients_source CHECK (((source)::text = ANY ((ARRAY['DERIVED'::character varying, 'INDIVIDUAL'::character varying])::text[])))
);


--
-- Name: assignment_resource_scopes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_resource_scopes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    resource_type character varying(50) NOT NULL,
    resource_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    source character varying(20) DEFAULT 'MANUAL'::character varying NOT NULL,
    CONSTRAINT chk_assignment_resource_scopes_source CHECK (((source)::text = ANY ((ARRAY['MANUAL'::character varying, 'DERIVED'::character varying])::text[])))
);


--
-- Name: assignment_targets; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_targets (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    target_type character varying(30) NOT NULL,
    target_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_assignment_targets_type CHECK (((target_type)::text = ANY ((ARRAY['BRANCH'::character varying, 'CLASS'::character varying, 'CLASS_SECTION'::character varying, 'SUBJECT'::character varying, 'STUDENT'::character varying])::text[])))
);


--
-- Name: assignment_tracking; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_tracking (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    assignment_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    awarded_score numeric(8,2),
    feedback text,
    recorded_by uuid,
    recorded_at timestamp with time zone,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    row_version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_assignment_tracking_score CHECK (((awarded_score IS NULL) OR (awarded_score >= (0)::numeric))),
    CONSTRAINT chk_assignment_tracking_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SUBMITTED'::character varying])::text[])))
);


--
-- Name: assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    academic_session_id uuid NOT NULL,
    subject_id uuid,
    created_by uuid NOT NULL,
    title character varying(200) NOT NULL,
    description text,
    assignment_type character varying(30) NOT NULL,
    audience character varying(30) NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    assigned_date date NOT NULL,
    due_date date,
    allotted_marks numeric(8,2),
    published_at timestamp with time zone,
    published_by uuid,
    archived_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    row_version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_assignments_audience CHECK (((audience)::text = ANY ((ARRAY['SCHOOL'::character varying, 'BRANCH'::character varying, 'CLASS'::character varying, 'CLASS_SECTION'::character varying, 'SUBJECT'::character varying, 'CLASS_SECTIONS'::character varying, 'STUDENTS'::character varying])::text[]))),
    CONSTRAINT chk_assignments_due_date CHECK (((due_date IS NULL) OR (due_date >= assigned_date))),
    CONSTRAINT chk_assignments_marks CHECK (((allotted_marks IS NULL) OR (allotted_marks >= (0)::numeric))),
    CONSTRAINT chk_assignments_published CHECK (((((status)::text = 'PUBLISHED'::text) AND (published_at IS NOT NULL)) OR (((status)::text <> 'PUBLISHED'::text) AND (published_at IS NULL)))),
    CONSTRAINT chk_assignments_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'ARCHIVED'::character varying])::text[]))),
    CONSTRAINT chk_assignments_title CHECK ((length(btrim((title)::text)) > 0)),
    CONSTRAINT chk_assignments_type CHECK (((assignment_type)::text = ANY ((ARRAY['HOMEWORK'::character varying, 'CLASSWORK'::character varying, 'PROJECT'::character varying, 'HOLIDAY_PROJECT'::character varying, 'RESEARCH'::character varying, 'REVISION'::character varying, 'OTHER'::character varying])::text[])))
);


--
-- Name: attendance_records; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: attendance_sync_operations; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: authorized_collectors; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.authorized_collectors (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    parent_user_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    collector_name character varying(150) NOT NULL,
    collector_relationship character varying(80) NOT NULL,
    collector_phone character varying(40),
    authorization_id uuid NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    valid_from timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_authorized_collectors_expires CHECK (((expires_at IS NOT NULL) AND (expires_at > valid_from))),
    CONSTRAINT chk_authorized_collectors_relationship_not_blank CHECK ((length(btrim((collector_relationship)::text)) > 0))
);


--
-- Name: branches; Type: TABLE; Schema: public; Owner: -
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
    is_archived boolean DEFAULT false NOT NULL,
    CONSTRAINT chk_branches_code_format CHECK (((code IS NULL) OR ((code)::text ~ '^[A-Z0-9-]+$'::text)))
);


--
-- Name: calendar_events; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: career_application; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_application (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    vacancy_id uuid NOT NULL,
    candidate_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    status character varying(40) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    cover_letter text,
    phone_snapshot character varying(50),
    cv_document_id uuid,
    submitted_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    withdrawn_at timestamp without time zone,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_career_application_status CHECK (((status)::text = ANY ((ARRAY['SUBMITTED'::character varying, 'UNDER_REVIEW'::character varying, 'SHORTLISTED'::character varying, 'INTERVIEW'::character varying, 'OFFERED'::character varying, 'HIRED'::character varying, 'REJECTED'::character varying, 'WITHDRAWN'::character varying])::text[])))
);


--
-- Name: career_application_document; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_application_document (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    application_id uuid NOT NULL,
    candidate_id uuid NOT NULL,
    document_type character varying(50) NOT NULL,
    original_file_name character varying(255) NOT NULL,
    content_type character varying(120) NOT NULL,
    file_size_bytes bigint NOT NULL,
    storage_key character varying(500) NOT NULL,
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_application_note; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_application_note (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    application_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    author_id uuid,
    note text NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_application_review; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_application_review (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    application_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    reviewer_id uuid,
    recommendation character varying(40),
    feedback text NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_application_status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_application_status_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    application_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    from_status character varying(40),
    to_status character varying(40) NOT NULL,
    changed_by uuid,
    note character varying(1000),
    changed_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_candidate_account; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_account (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    email_normalized character varying(320) NOT NULL,
    password_hash character varying(255) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    phone character varying(50),
    email_verified_at timestamp without time zone,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_candidate_document; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_document (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    candidate_id uuid NOT NULL,
    document_type character varying(50) NOT NULL,
    original_file_name character varying(255) NOT NULL,
    content_type character varying(120) NOT NULL,
    file_size_bytes bigint NOT NULL,
    storage_key character varying(500) NOT NULL,
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_career_candidate_document_type CHECK (((document_type)::text = ANY ((ARRAY['CV'::character varying, 'RESUME'::character varying, 'SUPPORTING_DOCUMENT'::character varying])::text[])))
);


--
-- Name: career_candidate_email_verification_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_email_verification_token (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    candidate_id uuid NOT NULL,
    token_hash character varying(255) NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    consumed_at timestamp without time zone,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_candidate_password_reset_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_password_reset_token (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    candidate_id uuid NOT NULL,
    token_hash character varying(255) NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    consumed_at timestamp without time zone,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_candidate_profile; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_profile (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    candidate_id uuid NOT NULL,
    headline character varying(255),
    location character varying(255),
    bio text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_candidate_refresh_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_candidate_refresh_token (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    candidate_id uuid NOT NULL,
    token_hash character varying(512) NOT NULL,
    token_family uuid NOT NULL,
    issued_at timestamp without time zone NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    revoked_at timestamp without time zone,
    replaced_by_token_id uuid,
    device_info character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: career_evaluation_criterion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_evaluation_criterion (
    id uuid NOT NULL,
    template_version_id uuid NOT NULL,
    label character varying(500) NOT NULL,
    description text,
    display_order integer NOT NULL,
    required boolean DEFAULT true NOT NULL,
    weight numeric(7,4),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_evaluation_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_evaluation_template (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    name character varying(255) NOT NULL,
    description text,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_by uuid,
    updated_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_evaluation_template_version; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_evaluation_template_version (
    id uuid NOT NULL,
    template_id uuid NOT NULL,
    version_number integer NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    scoring_scale_min integer NOT NULL,
    scoring_scale_max integer NOT NULL,
    locked_at timestamp with time zone,
    locked_by uuid,
    published_at timestamp with time zone,
    published_by uuid,
    created_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_career_eval_scale CHECK ((scoring_scale_min < scoring_scale_max))
);


--
-- Name: career_interview; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_interview (
    id uuid NOT NULL,
    application_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    mode character varying(30) NOT NULL,
    status character varying(40) NOT NULL,
    scheduled_start_at timestamp with time zone NOT NULL,
    scheduled_end_at timestamp with time zone NOT NULL,
    timezone character varying(100) NOT NULL,
    location text,
    meeting_url text,
    meeting_details text,
    instructions_for_candidate text,
    internal_notes text,
    created_by uuid,
    updated_by uuid,
    cancelled_at timestamp with time zone,
    cancellation_reason_internal text,
    cancellation_message_for_candidate text,
    completed_at timestamp with time zone,
    attendance_outcome character varying(40),
    candidate_confirmed_at timestamp with time zone,
    reminder_scheduled_at timestamp with time zone,
    reminder_sent_at timestamp with time zone,
    superseded_by_interview_id uuid,
    supersedes_interview_id uuid,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    reminder_status character varying(20),
    reminder_claimed_at timestamp with time zone,
    reminder_dispatched_at timestamp with time zone,
    reminder_failed_at timestamp with time zone,
    reminder_last_error text,
    reminder_attempt_count integer DEFAULT 0 NOT NULL,
    reminder_claim_token character varying(64),
    evaluation_template_version_id uuid
);


--
-- Name: career_interview_evaluation; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_interview_evaluation (
    id uuid NOT NULL,
    interview_id uuid NOT NULL,
    application_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    template_id uuid NOT NULL,
    template_version_id uuid NOT NULL,
    assessor_user_id uuid NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    overall_comment text,
    overall_score_computed numeric(10,4),
    overall_score_method character varying(30),
    submitted_at timestamp with time zone,
    submitted_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_interview_evaluation_score; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_interview_evaluation_score (
    id uuid NOT NULL,
    evaluation_id uuid NOT NULL,
    criterion_id uuid NOT NULL,
    score numeric(10,4) NOT NULL,
    comment text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_interview_interviewer; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_interview_interviewer (
    id uuid NOT NULL,
    interview_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role character varying(50),
    created_at timestamp with time zone NOT NULL
);


--
-- Name: career_interview_status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_interview_status_history (
    id uuid NOT NULL,
    interview_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    from_status character varying(40),
    to_status character varying(40) NOT NULL,
    changed_by uuid,
    note text,
    changed_at timestamp with time zone NOT NULL
);


--
-- Name: career_offer; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_offer (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    application_id uuid NOT NULL,
    vacancy_id uuid NOT NULL,
    created_by_user_id uuid,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    role_title_snapshot character varying(255) NOT NULL,
    employment_type character varying(80) NOT NULL,
    compensation_amount numeric(14,2) NOT NULL,
    currency character varying(10) NOT NULL,
    payment_frequency character varying(80) NOT NULL,
    proposed_start_date date NOT NULL,
    expiry_date date NOT NULL,
    candidate_terms text NOT NULL,
    internal_notes text,
    sent_at timestamp with time zone,
    sent_by_user_id uuid,
    responded_at timestamp with time zone,
    accepted_at timestamp with time zone,
    declined_at timestamp with time zone,
    revoked_at timestamp with time zone,
    revoked_by_user_id uuid,
    expiry_processed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_career_offer_amount_nonneg CHECK ((compensation_amount >= (0)::numeric)),
    CONSTRAINT chk_career_offer_expiry_after_start CHECK (((expiry_date >= proposed_start_date) OR (expiry_date IS NOT NULL)))
);


--
-- Name: career_offer_status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_offer_status_history (
    id uuid NOT NULL,
    offer_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    from_status character varying(30),
    to_status character varying(30) NOT NULL,
    changed_by_user_id uuid,
    note text,
    changed_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_onboarding_evidence; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_evidence (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    handoff_id uuid NOT NULL,
    handoff_item_id uuid,
    candidate_document_id uuid,
    storage_key character varying(1024),
    original_file_name character varying(512),
    content_type character varying(255),
    file_size_bytes bigint,
    uploaded_by_user_id uuid,
    uploaded_at timestamp with time zone DEFAULT now() NOT NULL,
    verified_at timestamp with time zone,
    verified_by_user_id uuid,
    verification_note text,
    superseded_at timestamp with time zone,
    superseded_by_user_id uuid,
    superseded_reason text
);


--
-- Name: career_onboarding_handoff; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_handoff (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    offer_id uuid NOT NULL,
    application_id uuid NOT NULL,
    candidate_id uuid NOT NULL,
    template_id uuid NOT NULL,
    template_version_id uuid NOT NULL,
    status character varying(40) DEFAULT 'PENDING'::character varying NOT NULL,
    snapshot_role_title character varying(255) NOT NULL,
    snapshot_employment_type character varying(80) NOT NULL,
    snapshot_compensation_amount numeric(14,2) NOT NULL,
    snapshot_currency character varying(10) NOT NULL,
    snapshot_payment_frequency character varying(80) NOT NULL,
    snapshot_proposed_start_date date NOT NULL,
    snapshot_candidate_terms text NOT NULL,
    cancelled_reason text,
    cancelled_at timestamp with time zone,
    cancelled_by_user_id uuid,
    approved_at timestamp with time zone,
    approved_by_user_id uuid,
    approval_notes text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_onboarding_handoff_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_handoff_category (
    id uuid NOT NULL,
    handoff_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    template_category_id uuid,
    name character varying(255) NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL
);


--
-- Name: career_onboarding_handoff_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_handoff_item (
    id uuid NOT NULL,
    handoff_id uuid NOT NULL,
    category_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    template_item_id uuid,
    title character varying(500) NOT NULL,
    description text,
    required boolean DEFAULT true NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    completed_at timestamp with time zone,
    completed_by_user_id uuid,
    waived_at timestamp with time zone,
    waived_by_user_id uuid,
    waive_reason text
);


--
-- Name: career_onboarding_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_template (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    archived boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: career_onboarding_template_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_template_category (
    id uuid NOT NULL,
    template_version_id uuid CONSTRAINT career_onboarding_template_categor_template_version_id_not_null NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL
);


--
-- Name: career_onboarding_template_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_template_item (
    id uuid NOT NULL,
    category_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    title character varying(500) NOT NULL,
    description text,
    required boolean DEFAULT true NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    archived boolean DEFAULT false NOT NULL
);


--
-- Name: career_onboarding_template_version; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_onboarding_template_version (
    id uuid NOT NULL,
    template_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    version_number integer NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    published_at timestamp with time zone
);


--
-- Name: career_vacancy; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.career_vacancy (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    title character varying(200) NOT NULL,
    department character varying(120),
    job_category character varying(120),
    employment_type character varying(50) NOT NULL,
    work_mode character varying(30),
    location character varying(200),
    summary character varying(500),
    description text NOT NULL,
    requirements text,
    responsibilities text,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    published_at timestamp without time zone,
    closes_at timestamp without time zone,
    archived_at timestamp without time zone,
    created_by uuid,
    updated_by uuid,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_career_vacancy_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'CLOSED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


--
-- Name: class_section_subjects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.class_section_subjects (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    class_section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    teacher_id uuid
);


--
-- Name: class_sections; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: classes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.classes (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    sequence integer NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    section_category character varying(50) NOT NULL
);


--
-- Name: custom_form_fields; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: custom_form_submissions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: custom_forms; Type: TABLE; Schema: public; Owner: -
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
    access_mode character varying(20) DEFAULT 'PRIVATE'::character varying NOT NULL,
    audience_mode character varying(20) DEFAULT 'ALL'::character varying NOT NULL,
    CONSTRAINT chk_custom_forms_access_mode CHECK (((access_mode)::text = ANY ((ARRAY['PUBLIC'::character varying, 'PRIVATE'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_audience_mode CHECK (((audience_mode)::text = ANY ((ARRAY['ALL'::character varying, 'SELECTED'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_purpose CHECK (((purpose)::text = ANY ((ARRAY['USER_REGISTRATION'::character varying, 'STUDENT_ONBOARDING'::character varying, 'STANDALONE'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'CLOSED'::character varying, 'ARCHIVED'::character varying])::text[]))),
    CONSTRAINT chk_custom_forms_title CHECK ((length(btrim((title)::text)) > 0)),
    CONSTRAINT chk_custom_forms_window CHECK (((opens_at IS NULL) OR (closes_at IS NULL) OR (closes_at > opens_at)))
);


--
-- Name: data_subject_request_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.data_subject_request_seq
    START WITH 1000
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: data_subject_requests; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: email_verification_tokens; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: fee_structures; Type: TABLE; Schema: public; Owner: -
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
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fee_category character varying(32) DEFAULT 'SCHOOL_FEES'::character varying NOT NULL,
    CONSTRAINT chk_fee_structures_fee_category CHECK (((fee_category)::text = ANY ((ARRAY['SCHOOL_FEES'::character varying, 'OTHER_FEES'::character varying])::text[])))
);


--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: form_target_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_target_roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    form_id uuid NOT NULL,
    role_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: gate_configurations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.gate_configurations (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    arrival_start_time time without time zone NOT NULL,
    expected_arrival_time time without time zone NOT NULL,
    grace_period_minutes integer DEFAULT 15 NOT NULL,
    dismissal_time time without time zone NOT NULL,
    early_departure_minutes integer DEFAULT 60 NOT NULL,
    pickup_verification_required boolean DEFAULT true NOT NULL,
    pickup_credential_ttl_minutes integer DEFAULT 30 NOT NULL,
    collector_verification_required boolean DEFAULT true NOT NULL,
    parent_notifications_enabled boolean DEFAULT true NOT NULL,
    exceptional_release_policy character varying(20) DEFAULT 'STAFF_ONLY'::character varying NOT NULL,
    school_day_start_time time without time zone DEFAULT '07:00:00'::time without time zone NOT NULL,
    school_day_end_time time without time zone DEFAULT '15:00:00'::time without time zone NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: gate_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.gate_events (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    event_type character varying(20) NOT NULL,
    event_time timestamp with time zone NOT NULL,
    recorded_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    gate_location_id uuid,
    recorded_by uuid,
    method character varying(20) DEFAULT 'MANUAL'::character varying NOT NULL,
    classification character varying(30),
    notes text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_gate_events_classification CHECK (((classification IS NULL) OR ((classification)::text = ANY ((ARRAY['ON_TIME'::character varying, 'LATE'::character varying, 'EARLY_DEPARTURE'::character varying])::text[])))),
    CONSTRAINT chk_gate_events_method CHECK (((method)::text = ANY ((ARRAY['MANUAL'::character varying, 'QR'::character varying, 'CARD'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_gate_events_type CHECK (((event_type)::text = ANY ((ARRAY['ARRIVAL'::character varying, 'DEPARTURE'::character varying, 'EXCEPTIONAL_RELEASE'::character varying])::text[])))
);


--
-- Name: gate_locations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.gate_locations (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    code character varying(50) NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_gate_locations_code_not_blank CHECK ((length(btrim((code)::text)) > 0))
);


--
-- Name: grade_scales; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: internal_notifications; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: COLUMN internal_notifications.target_permission; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.internal_notifications.target_permission IS 'Permission code required to receive this notification.';


--
-- Name: legal_acceptances; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: legal_document_versions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: legal_documents; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: legal_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.legal_settings (
    setting_key character varying(60) NOT NULL,
    setting_value text,
    description character varying(400),
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_legal_settings_key CHECK (((setting_key)::text ~ '^[a-z][a-z0-9_]{1,59}$'::text))
);


--
-- Name: library_books; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: library_loans; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: manual_payment_audits; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.manual_payment_audits (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    transaction_id uuid NOT NULL,
    accountant_user_id uuid NOT NULL,
    note text NOT NULL,
    logged_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: messages; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: organization_branding; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.organization_branding (
    organization_id uuid NOT NULL,
    logo_asset_id uuid,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    stamp_asset_id uuid,
    student_id_card_config jsonb
);


--
-- Name: organization_notification_settings; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: organizations; Type: TABLE; Schema: public; Owner: -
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
    deletion_reason character varying(500),
    recaptcha_enabled boolean DEFAULT false NOT NULL
);


--
-- Name: parent_student_maps; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.parent_student_maps (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    parent_user_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    relationship public.parent_relationship_enum NOT NULL,
    is_primary_contact boolean DEFAULT false NOT NULL
);


--
-- Name: password_reset_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.password_reset_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    token character varying(500) NOT NULL,
    user_id uuid NOT NULL,
    expiry_date timestamp with time zone NOT NULL
);


--
-- Name: payment_adjustments; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permissions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    code character varying(100) NOT NULL,
    name character varying(150) NOT NULL,
    description character varying(500),
    module character varying(50) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: pickup_authorizations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pickup_authorizations (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    parent_user_id uuid NOT NULL,
    authorization_type character varying(20) NOT NULL,
    collector_name character varying(150) NOT NULL,
    collector_relationship character varying(80),
    collector_phone character varying(40),
    authorization_status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    valid_from timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    cancelled_at timestamp with time zone,
    cancelled_reason character varying(300),
    created_by uuid,
    CONSTRAINT chk_pickup_authorizations_expires CHECK (((expires_at IS NOT NULL) AND (expires_at > valid_from))),
    CONSTRAINT chk_pickup_authorizations_status CHECK (((authorization_status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying, 'EXPIRED'::character varying])::text[]))),
    CONSTRAINT chk_pickup_authorizations_type CHECK (((authorization_type)::text = ANY ((ARRAY['SELF'::character varying, 'DELEGATED'::character varying])::text[])))
);


--
-- Name: pickup_credentials; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pickup_credentials (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    credential_type character varying(20) NOT NULL,
    token_hash character varying(128) NOT NULL,
    token_algorithm character varying(20) NOT NULL,
    credential_id character varying(80) NOT NULL,
    authorization_id uuid NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    attempts integer DEFAULT 0 NOT NULL,
    last_attempt_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_pickup_credentials_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'REVOKED'::character varying, 'CONSUMED'::character varying, 'EXPIRED'::character varying])::text[]))),
    CONSTRAINT chk_pickup_credentials_type CHECK (((credential_type)::text = ANY ((ARRAY['PICKUP_CODE'::character varying, 'PICKUP_QR'::character varying])::text[])))
);


--
-- Name: pickup_release_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pickup_release_records (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    gate_event_id uuid NOT NULL,
    authorization_id uuid NOT NULL,
    collector_id uuid NOT NULL,
    collector_name character varying(150) NOT NULL,
    collector_verification_method character varying(30) NOT NULL,
    release_method character varying(20) DEFAULT 'PICKUP_CODE'::character varying NOT NULL,
    release_time timestamp with time zone NOT NULL,
    recording_staff_id uuid NOT NULL,
    notes text,
    status character varying(20) DEFAULT 'COMPLETED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_pickup_release_records_method CHECK (((release_method)::text = ANY ((ARRAY['PICKUP_CODE'::character varying, 'PICKUP_QR'::character varying, 'STAFF_OVERRIDE'::character varying])::text[]))),
    CONSTRAINT chk_pickup_release_records_status CHECK (((status)::text = ANY ((ARRAY['COMPLETED'::character varying, 'EXCEPTIONAL'::character varying])::text[]))),
    CONSTRAINT chk_pickup_release_records_verification CHECK (((collector_verification_method IS NOT NULL) AND (length(btrim((collector_verification_method)::text)) > 0)))
);


--
-- Name: rc_custom_sections; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_custom_sections (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    heading character varying(160),
    description character varying(500),
    scope_type character varying(20) NOT NULL,
    fields jsonb NOT NULL,
    sequence integer DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_custom_scope CHECK (((scope_type)::text = ANY ((ARRAY['STATIC'::character varying, 'TERM'::character varying, 'STUDENT'::character varying])::text[])))
);


--
-- Name: rc_custom_values; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_custom_values (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    section_id uuid NOT NULL,
    scope_type character varying(20) NOT NULL,
    template_version_id uuid,
    term_id uuid,
    student_profile_id uuid,
    "values" jsonb NOT NULL,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_custom_value_scope CHECK (((scope_type)::text = ANY ((ARRAY['STATIC'::character varying, 'TERM'::character varying, 'STUDENT'::character varying])::text[]))),
    CONSTRAINT chk_rc_custom_value_target CHECK (((((scope_type)::text = 'STATIC'::text) AND (template_version_id IS NOT NULL)) OR (((scope_type)::text = 'TERM'::text) AND (term_id IS NOT NULL)) OR (((scope_type)::text = 'STUDENT'::text) AND (student_profile_id IS NOT NULL) AND (term_id IS NOT NULL))))
);


--
-- Name: rc_fee_access_policies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_fee_access_policies (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    allow_part_payment_access boolean DEFAULT true NOT NULL,
    allow_owing_school_fees boolean DEFAULT true NOT NULL,
    allow_owing_other_fees boolean DEFAULT true NOT NULL,
    updated_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: rc_rating_scales; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_rating_scales (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(300),
    kind character varying(20) DEFAULT 'DESCRIPTIVE'::character varying NOT NULL,
    version_number integer DEFAULT 1 NOT NULL,
    "values" jsonb NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_scale_kind CHECK (((kind)::text = ANY ((ARRAY['NUMERIC'::character varying, 'LETTER'::character varying, 'DESCRIPTIVE'::character varying])::text[])))
);


--
-- Name: rc_template_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_template_assignments (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid,
    scope_type character varying(20) NOT NULL,
    class_id uuid,
    class_section_id uuid,
    template_id uuid NOT NULL,
    priority integer DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_assignment_scope CHECK (((scope_type)::text = ANY ((ARRAY['SCHOOL'::character varying, 'BRANCH'::character varying, 'CLASS'::character varying, 'CLASS_SECTION'::character varying])::text[]))),
    CONSTRAINT chk_rc_assignment_target CHECK ((((scope_type)::text = 'SCHOOL'::text) OR (((scope_type)::text = 'BRANCH'::text) AND (branch_id IS NOT NULL)) OR (((scope_type)::text = 'CLASS'::text) AND (class_id IS NOT NULL)) OR (((scope_type)::text = 'CLASS_SECTION'::text) AND (class_section_id IS NOT NULL))))
);


--
-- Name: rc_template_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_template_versions (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    template_id uuid NOT NULL,
    version_number integer NOT NULL,
    status character varying(16) DEFAULT 'DRAFT'::character varying NOT NULL,
    config jsonb NOT NULL,
    published_at timestamp with time zone,
    published_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_template_version_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


--
-- Name: rc_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_templates (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    description character varying(500),
    built_in_key character varying(60),
    base_key character varying(60),
    active boolean DEFAULT false NOT NULL,
    draft_version_number integer DEFAULT 0 NOT NULL,
    active_version_number integer DEFAULT 0 NOT NULL,
    created_by uuid,
    updated_by uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: rc_trait_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_trait_categories (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    kind character varying(20) NOT NULL,
    description character varying(300),
    sequence integer DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_category_kind CHECK (((kind)::text = ANY ((ARRAY['AFFECTIVE'::character varying, 'PSYCHOMOTOR'::character varying, 'CUSTOM'::character varying])::text[])))
);


--
-- Name: rc_trait_scores; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_trait_scores (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    term_id uuid NOT NULL,
    trait_id uuid NOT NULL,
    scale_id uuid NOT NULL,
    rating_value character varying(40) NOT NULL,
    remark character varying(500),
    recorded_by uuid NOT NULL,
    recorded_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: rc_traits; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rc_traits (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    category_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    sequence integer DEFAULT 0 NOT NULL,
    applicable_levels jsonb,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: refresh_tokens; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: report_card_branch_signatories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.report_card_branch_signatories (
    branch_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    head_teacher_user_id uuid,
    title character varying(80) DEFAULT 'Principal'::character varying NOT NULL,
    signature_mode character varying(12) DEFAULT 'DEFAULT'::character varying NOT NULL,
    signature_asset_id uuid,
    configuration_version bigint DEFAULT 1 NOT NULL,
    is_locked boolean DEFAULT false NOT NULL,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_signatory_custom_asset CHECK ((((signature_mode)::text <> 'CUSTOM'::text) OR (signature_asset_id IS NOT NULL))),
    CONSTRAINT chk_rc_signatory_mode CHECK (((signature_mode)::text = ANY ((ARRAY['DEFAULT'::character varying, 'CUSTOM'::character varying])::text[])))
);


--
-- Name: report_card_user_signatures; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.report_card_user_signatures (
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    signature_mode character varying(12) DEFAULT 'DEFAULT'::character varying NOT NULL,
    signature_asset_id uuid,
    configuration_version bigint DEFAULT 1 NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_rc_user_signature_custom_asset CHECK ((((signature_mode)::text <> 'CUSTOM'::text) OR (signature_asset_id IS NOT NULL))),
    CONSTRAINT chk_rc_user_signature_mode CHECK (((signature_mode)::text = ANY ((ARRAY['DEFAULT'::character varying, 'CUSTOM'::character varying])::text[])))
);


--
-- Name: report_jobs; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: result_override_logs; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: role_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_permissions (
    role_id uuid NOT NULL,
    permission_id uuid NOT NULL
);


--
-- Name: roles; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: schedule_public_settings; Type: TABLE; Schema: public; Owner: -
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
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    public_forms_enabled boolean DEFAULT false NOT NULL
);


--
-- Name: school_payment_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.school_payment_settings (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    manual_payment_enabled boolean DEFAULT true NOT NULL,
    bank_name character varying(150),
    account_name character varying(200),
    account_number character varying(60),
    payment_instructions text,
    payment_provider character varying(30) DEFAULT 'PAYSTACK'::character varying NOT NULL,
    paystack_secret_key text,
    paystack_public_key character varying(200),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    bank_details text
);


--
-- Name: score_override_logs; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: student_bills; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: student_enrollment_histories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_enrollment_histories (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    student_profile_id uuid NOT NULL,
    class_section_id uuid NOT NULL,
    academic_session_id uuid NOT NULL,
    transferred_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: student_id_cards; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_id_cards (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    student_profile_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    card_version integer NOT NULL,
    issued_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    issued_by uuid NOT NULL,
    revoked_at timestamp with time zone,
    revoked_by uuid,
    encrypted_token character varying(512),
    CONSTRAINT chk_student_id_card_version CHECK ((card_version > 0))
);


--
-- Name: student_profiles; Type: TABLE; Schema: public; Owner: -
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
    is_archived boolean DEFAULT false NOT NULL,
    profile_photo_asset_id uuid,
    CONSTRAINT chk_student_profiles_custom_fields CHECK (((jsonb_typeof(custom_fields) = 'object'::text) AND (octet_length((custom_fields)::text) <= 16384)))
);


--
-- Name: student_scores; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: subjects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.subjects (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    code character varying(50) NOT NULL,
    is_active boolean DEFAULT true NOT NULL
);


--
-- Name: support_ticket_attachments; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: support_ticket_history; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: support_ticket_messages; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: support_ticket_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.support_ticket_number_seq
    START WITH 1000
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: support_tickets; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: term_results; Type: TABLE; Schema: public; Owner: -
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
    performance_metadata jsonb DEFAULT '{}'::jsonb,
    signatory_snapshot jsonb,
    teacher_signature_asset_id uuid,
    head_teacher_signature_asset_id uuid,
    school_stamp_asset_id uuid,
    template_version_id uuid,
    template_snapshot jsonb
);


--
-- Name: terms; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: timetable_entries; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: timetable_periods; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: timetable_versions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: timetables; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: transaction_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.transaction_items (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    transaction_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    amount_allocated numeric(10,2) NOT NULL,
    student_bill_id uuid
);


--
-- Name: transactions; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: user_role_assignments; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: user_two_factor_auth; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: user_two_factor_challenges; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: user_two_factor_recovery_codes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_two_factor_recovery_codes (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    code_hash character varying(64) NOT NULL,
    salt character varying(64) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    consumed_at timestamp with time zone
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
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
    is_archived boolean DEFAULT false NOT NULL,
    CONSTRAINT chk_users_custom_fields CHECK (((jsonb_typeof(custom_fields) = 'object'::text) AND (octet_length((custom_fields)::text) <= 16384)))
);


--
-- Name: venues; Type: TABLE; Schema: public; Owner: -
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


--
-- Name: academic_sessions academic_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT academic_sessions_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_attachments announcement_broadcast_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcast_attachments
    ADD CONSTRAINT announcement_broadcast_attachments_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_deliveries announcement_broadcast_deliveries_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT announcement_broadcast_deliveries_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcasts announcement_broadcasts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT announcement_broadcasts_pkey PRIMARY KEY (id);


--
-- Name: announcements announcements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_pkey PRIMARY KEY (id);


--
-- Name: assessment_candidates assessment_candidates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_pkey PRIMARY KEY (id);


--
-- Name: assessment_changes assessment_changes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_pkey PRIMARY KEY (id);


--
-- Name: assessment_class_sections assessment_class_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_pkey PRIMARY KEY (id);


--
-- Name: assessment_configs assessment_configs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_pkey PRIMARY KEY (id);


--
-- Name: assessment_invigilators assessment_invigilators_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_pkey PRIMARY KEY (id);


--
-- Name: assessment_session_classes assessment_session_classes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_pkey PRIMARY KEY (id);


--
-- Name: assessment_sessions assessment_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_pkey PRIMARY KEY (id);


--
-- Name: assessment_versions assessment_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_pkey PRIMARY KEY (id);


--
-- Name: assessments assessments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_pkey PRIMARY KEY (id);


--
-- Name: assets assets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT assets_pkey PRIMARY KEY (id);


--
-- Name: assignment_attachments assignment_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_attachments
    ADD CONSTRAINT assignment_attachments_pkey PRIMARY KEY (id);


--
-- Name: assignment_recipients assignment_recipients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_recipients
    ADD CONSTRAINT assignment_recipients_pkey PRIMARY KEY (id);


--
-- Name: assignment_resource_scopes assignment_resource_scopes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT assignment_resource_scopes_pkey PRIMARY KEY (id);


--
-- Name: assignment_targets assignment_targets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_targets
    ADD CONSTRAINT assignment_targets_pkey PRIMARY KEY (id);


--
-- Name: assignment_tracking assignment_tracking_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_tracking
    ADD CONSTRAINT assignment_tracking_pkey PRIMARY KEY (id);


--
-- Name: assignments assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_pkey PRIMARY KEY (id);


--
-- Name: attendance_records attendance_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_pkey PRIMARY KEY (id);


--
-- Name: attendance_sync_operations attendance_sync_operations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_pkey PRIMARY KEY (operation_id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);


--
-- Name: authorized_collectors authorized_collectors_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_pkey PRIMARY KEY (id);


--
-- Name: branches branches_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_pkey PRIMARY KEY (id);


--
-- Name: calendar_events calendar_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_pkey PRIMARY KEY (id);


--
-- Name: career_application_document career_application_document_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_document
    ADD CONSTRAINT career_application_document_pkey PRIMARY KEY (id);


--
-- Name: career_application_note career_application_note_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_note
    ADD CONSTRAINT career_application_note_pkey PRIMARY KEY (id);


--
-- Name: career_application career_application_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT career_application_pkey PRIMARY KEY (id);


--
-- Name: career_application_review career_application_review_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_review
    ADD CONSTRAINT career_application_review_pkey PRIMARY KEY (id);


--
-- Name: career_application_status_history career_application_status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_status_history
    ADD CONSTRAINT career_application_status_history_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_account career_candidate_account_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_account
    ADD CONSTRAINT career_candidate_account_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_document career_candidate_document_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_document
    ADD CONSTRAINT career_candidate_document_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_email_verification_token career_candidate_email_verification_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_email_verification_token
    ADD CONSTRAINT career_candidate_email_verification_token_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_password_reset_token career_candidate_password_reset_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_password_reset_token
    ADD CONSTRAINT career_candidate_password_reset_token_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_profile career_candidate_profile_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_profile
    ADD CONSTRAINT career_candidate_profile_pkey PRIMARY KEY (id);


--
-- Name: career_candidate_refresh_token career_candidate_refresh_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_refresh_token
    ADD CONSTRAINT career_candidate_refresh_token_pkey PRIMARY KEY (id);


--
-- Name: career_evaluation_criterion career_evaluation_criterion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_criterion
    ADD CONSTRAINT career_evaluation_criterion_pkey PRIMARY KEY (id);


--
-- Name: career_evaluation_template career_evaluation_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template
    ADD CONSTRAINT career_evaluation_template_pkey PRIMARY KEY (id);


--
-- Name: career_evaluation_template_version career_evaluation_template_version_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT career_evaluation_template_version_pkey PRIMARY KEY (id);


--
-- Name: career_interview_evaluation career_interview_evaluation_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_pkey PRIMARY KEY (id);


--
-- Name: career_interview_evaluation_score career_interview_evaluation_score_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation_score
    ADD CONSTRAINT career_interview_evaluation_score_pkey PRIMARY KEY (id);


--
-- Name: career_interview_interviewer career_interview_interviewer_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_interviewer
    ADD CONSTRAINT career_interview_interviewer_pkey PRIMARY KEY (id);


--
-- Name: career_interview career_interview_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_pkey PRIMARY KEY (id);


--
-- Name: career_interview_status_history career_interview_status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_status_history
    ADD CONSTRAINT career_interview_status_history_pkey PRIMARY KEY (id);


--
-- Name: career_offer career_offer_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_pkey PRIMARY KEY (id);


--
-- Name: career_offer_status_history career_offer_status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer_status_history
    ADD CONSTRAINT career_offer_status_history_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_evidence career_onboarding_evidence_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_handoff_category career_onboarding_handoff_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_category
    ADD CONSTRAINT career_onboarding_handoff_category_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_handoff career_onboarding_handoff_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_template_category career_onboarding_template_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_category
    ADD CONSTRAINT career_onboarding_template_category_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_template_item career_onboarding_template_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_item
    ADD CONSTRAINT career_onboarding_template_item_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_template career_onboarding_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template
    ADD CONSTRAINT career_onboarding_template_pkey PRIMARY KEY (id);


--
-- Name: career_onboarding_template_version career_onboarding_template_version_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_version
    ADD CONSTRAINT career_onboarding_template_version_pkey PRIMARY KEY (id);


--
-- Name: career_vacancy career_vacancy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_vacancy
    ADD CONSTRAINT career_vacancy_pkey PRIMARY KEY (id);


--
-- Name: class_section_subjects class_section_subjects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_pkey PRIMARY KEY (id);


--
-- Name: class_sections class_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_pkey PRIMARY KEY (id);


--
-- Name: classes classes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT classes_pkey PRIMARY KEY (id);


--
-- Name: custom_form_fields custom_form_fields_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT custom_form_fields_pkey PRIMARY KEY (id);


--
-- Name: custom_form_submissions custom_form_submissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT custom_form_submissions_pkey PRIMARY KEY (id);


--
-- Name: custom_forms custom_forms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT custom_forms_pkey PRIMARY KEY (id);


--
-- Name: data_subject_requests data_subject_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT data_subject_requests_pkey PRIMARY KEY (id);


--
-- Name: email_verification_tokens email_verification_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_pkey PRIMARY KEY (id);


--
-- Name: email_verification_tokens email_verification_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: fee_structures fee_structures_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: form_target_roles form_target_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_target_roles
    ADD CONSTRAINT form_target_roles_pkey PRIMARY KEY (id);


--
-- Name: gate_configurations gate_configurations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_configurations
    ADD CONSTRAINT gate_configurations_pkey PRIMARY KEY (id);


--
-- Name: gate_events gate_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_pkey PRIMARY KEY (id);


--
-- Name: gate_locations gate_locations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_locations
    ADD CONSTRAINT gate_locations_pkey PRIMARY KEY (id);


--
-- Name: grade_scales grade_scales_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grade_scales
    ADD CONSTRAINT grade_scales_pkey PRIMARY KEY (id);


--
-- Name: internal_notifications internal_notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_pkey PRIMARY KEY (id);


--
-- Name: legal_acceptances legal_acceptances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT legal_acceptances_pkey PRIMARY KEY (id);


--
-- Name: legal_document_versions legal_document_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT legal_document_versions_pkey PRIMARY KEY (id);


--
-- Name: legal_documents legal_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_documents
    ADD CONSTRAINT legal_documents_pkey PRIMARY KEY (id);


--
-- Name: legal_settings legal_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_settings
    ADD CONSTRAINT legal_settings_pkey PRIMARY KEY (setting_key);


--
-- Name: library_books library_books_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_pkey PRIMARY KEY (id);


--
-- Name: library_loans library_loans_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_pkey PRIMARY KEY (id);


--
-- Name: manual_payment_audits manual_payment_audits_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_pkey PRIMARY KEY (id);


--
-- Name: messages messages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_pkey PRIMARY KEY (id);


--
-- Name: organization_branding organization_branding_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT organization_branding_pkey PRIMARY KEY (organization_id);


--
-- Name: organization_notification_settings organization_notification_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_notification_settings
    ADD CONSTRAINT organization_notification_settings_pkey PRIMARY KEY (id);


--
-- Name: organizations organizations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT organizations_pkey PRIMARY KEY (id);


--
-- Name: organizations organizations_slug_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT organizations_slug_key UNIQUE (slug);


--
-- Name: parent_student_maps parent_student_maps_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_token_key UNIQUE (token);


--
-- Name: payment_adjustments payment_adjustments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_pkey PRIMARY KEY (id);


--
-- Name: permissions permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT permissions_pkey PRIMARY KEY (id);


--
-- Name: pickup_authorizations pickup_authorizations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_pkey PRIMARY KEY (id);


--
-- Name: pickup_credentials pickup_credentials_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_credentials
    ADD CONSTRAINT pickup_credentials_pkey PRIMARY KEY (id);


--
-- Name: pickup_release_records pickup_release_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_pkey PRIMARY KEY (id);


--
-- Name: rc_custom_sections rc_custom_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_sections
    ADD CONSTRAINT rc_custom_sections_pkey PRIMARY KEY (id);


--
-- Name: rc_custom_values rc_custom_values_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_pkey PRIMARY KEY (id);


--
-- Name: rc_fee_access_policies rc_fee_access_policies_organization_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_fee_access_policies
    ADD CONSTRAINT rc_fee_access_policies_organization_id_key UNIQUE (organization_id);


--
-- Name: rc_fee_access_policies rc_fee_access_policies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_fee_access_policies
    ADD CONSTRAINT rc_fee_access_policies_pkey PRIMARY KEY (id);


--
-- Name: rc_rating_scales rc_rating_scales_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_rating_scales
    ADD CONSTRAINT rc_rating_scales_pkey PRIMARY KEY (id);


--
-- Name: rc_template_assignments rc_template_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_assignments
    ADD CONSTRAINT rc_template_assignments_pkey PRIMARY KEY (id);


--
-- Name: rc_template_versions rc_template_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_versions
    ADD CONSTRAINT rc_template_versions_pkey PRIMARY KEY (id);


--
-- Name: rc_templates rc_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT rc_templates_pkey PRIMARY KEY (id);


--
-- Name: rc_trait_categories rc_trait_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_categories
    ADD CONSTRAINT rc_trait_categories_pkey PRIMARY KEY (id);


--
-- Name: rc_trait_scores rc_trait_scores_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_pkey PRIMARY KEY (id);


--
-- Name: rc_traits rc_traits_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_traits
    ADD CONSTRAINT rc_traits_pkey PRIMARY KEY (id);


--
-- Name: refresh_tokens refresh_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);


--
-- Name: refresh_tokens refresh_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: report_card_branch_signatories report_card_branch_signatories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_branch_signatories
    ADD CONSTRAINT report_card_branch_signatories_pkey PRIMARY KEY (branch_id);


--
-- Name: report_card_user_signatures report_card_user_signatures_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_user_signatures
    ADD CONSTRAINT report_card_user_signatures_pkey PRIMARY KEY (user_id);


--
-- Name: report_jobs report_jobs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_pkey PRIMARY KEY (id);


--
-- Name: result_override_logs result_override_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_pkey PRIMARY KEY (id);


--
-- Name: role_permissions role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT role_permissions_pkey PRIMARY KEY (role_id, permission_id);


--
-- Name: roles roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (id);


--
-- Name: schedule_public_settings schedule_public_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_pkey PRIMARY KEY (id);


--
-- Name: school_payment_settings school_payment_settings_organization_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.school_payment_settings
    ADD CONSTRAINT school_payment_settings_organization_id_key UNIQUE (organization_id);


--
-- Name: school_payment_settings school_payment_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.school_payment_settings
    ADD CONSTRAINT school_payment_settings_pkey PRIMARY KEY (id);


--
-- Name: score_override_logs score_override_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT score_override_logs_pkey PRIMARY KEY (id);


--
-- Name: student_bills student_bills_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_pkey PRIMARY KEY (id);


--
-- Name: student_enrollment_histories student_enrollment_histories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_pkey PRIMARY KEY (id);


--
-- Name: student_id_cards student_id_cards_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT student_id_cards_pkey PRIMARY KEY (id);


--
-- Name: student_id_cards student_id_cards_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT student_id_cards_token_hash_key UNIQUE (token_hash);


--
-- Name: student_profiles student_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_pkey PRIMARY KEY (id);


--
-- Name: student_scores student_scores_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_pkey PRIMARY KEY (id);


--
-- Name: subjects subjects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT subjects_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_attachments support_ticket_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT support_ticket_attachments_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_history support_ticket_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_history
    ADD CONSTRAINT support_ticket_history_pkey PRIMARY KEY (id);


--
-- Name: support_ticket_messages support_ticket_messages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_messages
    ADD CONSTRAINT support_ticket_messages_pkey PRIMARY KEY (id);


--
-- Name: support_tickets support_tickets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT support_tickets_pkey PRIMARY KEY (id);


--
-- Name: term_results term_results_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_pkey PRIMARY KEY (id);


--
-- Name: terms terms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terms
    ADD CONSTRAINT terms_pkey PRIMARY KEY (id);


--
-- Name: timetable_entries timetable_entries_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_pkey PRIMARY KEY (id);


--
-- Name: timetable_periods timetable_periods_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_pkey PRIMARY KEY (id);


--
-- Name: timetable_versions timetable_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_pkey PRIMARY KEY (id);


--
-- Name: timetables timetables_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_pkey PRIMARY KEY (id);


--
-- Name: transaction_items transaction_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_pkey PRIMARY KEY (id);


--
-- Name: transactions transactions_payment_reference_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_payment_reference_key UNIQUE (payment_reference);


--
-- Name: transactions transactions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_pkey PRIMARY KEY (id);


--
-- Name: announcement_broadcast_deliveries uk_announcement_deliveries_target; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT uk_announcement_deliveries_target UNIQUE (broadcast_id, channel, recipient);


--
-- Name: career_interview_interviewer uk_career_interview_interviewer; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_interviewer
    ADD CONSTRAINT uk_career_interview_interviewer UNIQUE (interview_id, user_id);


--
-- Name: academic_sessions uq_academic_sessions_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT uq_academic_sessions_org_name UNIQUE (organization_id, name);


--
-- Name: assessment_candidates uq_assessment_candidates_session_student; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT uq_assessment_candidates_session_student UNIQUE (session_id, student_profile_id);


--
-- Name: assessment_class_sections uq_assessment_class_sections; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT uq_assessment_class_sections UNIQUE (assessment_id, class_section_id);


--
-- Name: assessment_invigilators uq_assessment_invigilators_session_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT uq_assessment_invigilators_session_user UNIQUE (session_id, user_id);


--
-- Name: assessment_session_classes uq_assessment_session_classes; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT uq_assessment_session_classes UNIQUE (session_id, class_section_id);


--
-- Name: assessment_versions uq_assessment_versions_number; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT uq_assessment_versions_number UNIQUE (assessment_id, version_number);


--
-- Name: assessments uq_assessments_branch_term_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT uq_assessments_branch_term_name UNIQUE (branch_id, term_id, name);


--
-- Name: assets uq_assets_org_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT uq_assets_org_id UNIQUE (organization_id, id);


--
-- Name: assets uq_assets_storage_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT uq_assets_storage_key UNIQUE (storage_key);


--
-- Name: assignment_attachments uq_assignment_attachments; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_attachments
    ADD CONSTRAINT uq_assignment_attachments UNIQUE (assignment_id, asset_id);


--
-- Name: assignment_recipients uq_assignment_recipients; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_recipients
    ADD CONSTRAINT uq_assignment_recipients UNIQUE (assignment_id, student_profile_id);


--
-- Name: assignment_resource_scopes uq_assignment_resource_scope; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT uq_assignment_resource_scope UNIQUE (assignment_id, resource_type, resource_id);


--
-- Name: assignment_targets uq_assignment_targets; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_targets
    ADD CONSTRAINT uq_assignment_targets UNIQUE (assignment_id, target_type, target_id);


--
-- Name: assignment_tracking uq_assignment_tracking; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_tracking
    ADD CONSTRAINT uq_assignment_tracking UNIQUE (assignment_id, student_profile_id);


--
-- Name: assignments uq_assignments_org_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT uq_assignments_org_id UNIQUE (organization_id, id);


--
-- Name: student_profiles uq_branch_admission; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT uq_branch_admission UNIQUE (branch_id, admission_number);


--
-- Name: branches uq_branches_id_org; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT uq_branches_id_org UNIQUE (id, organization_id);


--
-- Name: branches uq_branches_organization_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT uq_branches_organization_code UNIQUE (organization_id, code);


--
-- Name: career_candidate_account uq_career_candidate_account_email; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_account
    ADD CONSTRAINT uq_career_candidate_account_email UNIQUE (email_normalized);


--
-- Name: career_candidate_document uq_career_candidate_document_storage_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_document
    ADD CONSTRAINT uq_career_candidate_document_storage_key UNIQUE (storage_key);


--
-- Name: career_candidate_email_verification_token uq_career_candidate_email_verification_token_hash; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_email_verification_token
    ADD CONSTRAINT uq_career_candidate_email_verification_token_hash UNIQUE (token_hash);


--
-- Name: career_candidate_password_reset_token uq_career_candidate_password_reset_token_hash; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_password_reset_token
    ADD CONSTRAINT uq_career_candidate_password_reset_token_hash UNIQUE (token_hash);


--
-- Name: career_candidate_profile uq_career_candidate_profile_candidate; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_profile
    ADD CONSTRAINT uq_career_candidate_profile_candidate UNIQUE (candidate_id);


--
-- Name: career_candidate_refresh_token uq_career_candidate_refresh_token_hash; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_refresh_token
    ADD CONSTRAINT uq_career_candidate_refresh_token_hash UNIQUE (token_hash);


--
-- Name: career_evaluation_criterion uq_career_eval_criterion_order; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_criterion
    ADD CONSTRAINT uq_career_eval_criterion_order UNIQUE (template_version_id, display_order);


--
-- Name: career_interview_evaluation_score uq_career_eval_score; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation_score
    ADD CONSTRAINT uq_career_eval_score UNIQUE (evaluation_id, criterion_id);


--
-- Name: career_evaluation_template_version uq_career_eval_template_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT uq_career_eval_template_version UNIQUE (template_id, version_number);


--
-- Name: career_interview_evaluation uq_career_interview_eval_assessor; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT uq_career_interview_eval_assessor UNIQUE (interview_id, assessor_user_id);


--
-- Name: career_onboarding_handoff uq_career_onb_handoff_offer; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT uq_career_onb_handoff_offer UNIQUE (offer_id);


--
-- Name: career_onboarding_template_version uq_career_onb_template_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_version
    ADD CONSTRAINT uq_career_onb_template_version UNIQUE (template_id, version_number);


--
-- Name: classes uq_classes_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT uq_classes_org_name UNIQUE (organization_id, name);


--
-- Name: custom_form_fields uq_custom_form_fields_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT uq_custom_form_fields_key UNIQUE (form_id, field_key);


--
-- Name: custom_forms uq_custom_forms_org_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT uq_custom_forms_org_id UNIQUE (organization_id, id);


--
-- Name: custom_forms uq_custom_forms_org_slug; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT uq_custom_forms_org_slug UNIQUE (organization_id, slug);


--
-- Name: data_subject_requests uq_dsr_reference; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT uq_dsr_reference UNIQUE (reference);


--
-- Name: form_target_roles uq_form_target_roles_form_role; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_target_roles
    ADD CONSTRAINT uq_form_target_roles_form_role UNIQUE (form_id, role_id);


--
-- Name: gate_configurations uq_gate_configurations_branch; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_configurations
    ADD CONSTRAINT uq_gate_configurations_branch UNIQUE (organization_id, branch_id);


--
-- Name: gate_locations uq_gate_locations_branch_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_locations
    ADD CONSTRAINT uq_gate_locations_branch_code UNIQUE (branch_id, code);


--
-- Name: legal_documents uq_legal_documents_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_documents
    ADD CONSTRAINT uq_legal_documents_key UNIQUE (doc_key);


--
-- Name: legal_document_versions uq_legal_versions_label; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT uq_legal_versions_label UNIQUE (document_id, version_label);


--
-- Name: organization_notification_settings uq_organization_notification_setting; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_notification_settings
    ADD CONSTRAINT uq_organization_notification_setting UNIQUE (organization_id, setting_group, setting_key);


--
-- Name: parent_student_maps uq_parent_student; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT uq_parent_student UNIQUE (parent_user_id, student_profile_id);


--
-- Name: payment_adjustments uq_payment_adjustment_type; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT uq_payment_adjustment_type UNIQUE (transaction_id, type);


--
-- Name: permissions uq_permissions_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT uq_permissions_code UNIQUE (code);


--
-- Name: pickup_credentials uq_pickup_credentials_credential_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_credentials
    ADD CONSTRAINT uq_pickup_credentials_credential_id UNIQUE (credential_id);


--
-- Name: rc_trait_categories uq_rc_category_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_categories
    ADD CONSTRAINT uq_rc_category_name UNIQUE (organization_id, name);


--
-- Name: rc_custom_sections uq_rc_custom_section_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_sections
    ADD CONSTRAINT uq_rc_custom_section_name UNIQUE (organization_id, name);


--
-- Name: rc_rating_scales uq_rc_scale_name_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_rating_scales
    ADD CONSTRAINT uq_rc_scale_name_version UNIQUE (organization_id, name, version_number);


--
-- Name: rc_templates uq_rc_template_builtin; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT uq_rc_template_builtin UNIQUE (organization_id, built_in_key);


--
-- Name: rc_templates uq_rc_template_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT uq_rc_template_org_name UNIQUE (organization_id, name);


--
-- Name: rc_template_versions uq_rc_template_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_versions
    ADD CONSTRAINT uq_rc_template_version UNIQUE (template_id, version_number);


--
-- Name: rc_traits uq_rc_trait_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_traits
    ADD CONSTRAINT uq_rc_trait_name UNIQUE (category_id, name);


--
-- Name: rc_trait_scores uq_rc_trait_score; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT uq_rc_trait_score UNIQUE (student_profile_id, term_id, trait_id);


--
-- Name: roles uq_roles_org_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT uq_roles_org_id UNIQUE (organization_id, id);


--
-- Name: roles uq_roles_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT uq_roles_org_name UNIQUE (organization_id, name);


--
-- Name: schedule_public_settings uq_schedule_public_settings_branch; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT uq_schedule_public_settings_branch UNIQUE (organization_id, branch_id);


--
-- Name: class_section_subjects uq_section_subject; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT uq_section_subject UNIQUE (class_section_id, subject_id);


--
-- Name: student_scores uq_student_assessment; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT uq_student_assessment UNIQUE (student_profile_id, assessment_config_id);


--
-- Name: student_bills uq_student_bill_item; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT uq_student_bill_item UNIQUE (student_profile_id, fee_structure_id);


--
-- Name: term_results uq_student_term_result; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT uq_student_term_result UNIQUE (student_profile_id, term_id);


--
-- Name: subjects uq_subjects_org_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT uq_subjects_org_code UNIQUE (organization_id, code);


--
-- Name: support_ticket_attachments uq_support_attachments_storage_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT uq_support_attachments_storage_key UNIQUE (storage_key);


--
-- Name: support_tickets uq_support_tickets_number; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT uq_support_tickets_number UNIQUE (ticket_number);


--
-- Name: timetable_entries uq_timetable_entries_section_slot; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT uq_timetable_entries_section_slot UNIQUE (version_id, class_section_id, day_of_week, start_period_id);


--
-- Name: timetable_periods uq_timetable_periods_branch_sequence; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT uq_timetable_periods_branch_sequence UNIQUE (branch_id, sequence);


--
-- Name: timetable_versions uq_timetable_versions_number; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT uq_timetable_versions_number UNIQUE (timetable_id, version_number);


--
-- Name: timetables uq_timetables_logical; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT uq_timetables_logical UNIQUE (organization_id, branch_id, academic_session_id, term_id);


--
-- Name: users uq_users_org_email; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT uq_users_org_email UNIQUE (organization_id, email);


--
-- Name: venues uq_venues_branch_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT uq_venues_branch_name UNIQUE (branch_id, name);


--
-- Name: user_role_assignments user_role_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_pkey PRIMARY KEY (id);


--
-- Name: user_two_factor_auth user_two_factor_auth_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT user_two_factor_auth_pkey PRIMARY KEY (user_id);


--
-- Name: user_two_factor_challenges user_two_factor_challenges_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT user_two_factor_challenges_pkey PRIMARY KEY (id);


--
-- Name: user_two_factor_recovery_codes user_two_factor_recovery_codes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_recovery_codes
    ADD CONSTRAINT user_two_factor_recovery_codes_pkey PRIMARY KEY (id);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: venues venues_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_announcement_attachments_broadcast; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_attachments_broadcast ON public.announcement_broadcast_attachments USING btree (broadcast_id);


--
-- Name: idx_announcement_broadcasts_branch_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_branch_created ON public.announcement_broadcasts USING btree (organization_id, branch_id, created_at DESC);


--
-- Name: idx_announcement_broadcasts_org_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_org_created ON public.announcement_broadcasts USING btree (organization_id, created_at DESC);


--
-- Name: idx_announcement_broadcasts_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_pending ON public.announcement_broadcasts USING btree (next_attempt_at, created_at) WHERE ((dispatch_status)::text = 'PENDING'::text);


--
-- Name: idx_announcement_broadcasts_polling_v2; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_polling_v2 ON public.announcement_broadcasts USING btree (dispatch_status, scheduled_for, next_attempt_at);


--
-- Name: idx_announcement_broadcasts_processing; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_processing ON public.announcement_broadcasts USING btree (claimed_at) WHERE ((dispatch_status)::text = 'PROCESSING'::text);


--
-- Name: idx_announcement_broadcasts_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_broadcasts_status ON public.announcement_broadcasts USING btree (dispatch_status);


--
-- Name: idx_announcement_deliveries_broadcast_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcement_deliveries_broadcast_status ON public.announcement_broadcast_deliveries USING btree (broadcast_id, status);


--
-- Name: idx_announcements_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcements_scope ON public.announcements USING btree (organization_id, branch_id, status);


--
-- Name: idx_ars_assignment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ars_assignment ON public.assignment_resource_scopes USING btree (assignment_id);


--
-- Name: idx_ars_resource; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ars_resource ON public.assignment_resource_scopes USING btree (resource_type, resource_id);


--
-- Name: idx_assessment_candidates_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_candidates_session ON public.assessment_candidates USING btree (session_id, included);


--
-- Name: idx_assessment_candidates_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_candidates_student ON public.assessment_candidates USING btree (student_profile_id, included);


--
-- Name: idx_assessment_changes_assessment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_changes_assessment ON public.assessment_changes USING btree (assessment_id, created_at);


--
-- Name: idx_assessment_class_sections_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_class_sections_section ON public.assessment_class_sections USING btree (class_section_id);


--
-- Name: idx_assessment_configs_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_configs_branch ON public.assessment_configs USING btree (branch_id);


--
-- Name: idx_assessment_configs_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_configs_org ON public.assessment_configs USING btree (organization_id);


--
-- Name: idx_assessment_invigilators_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_invigilators_user ON public.assessment_invigilators USING btree (user_id);


--
-- Name: idx_assessment_session_classes_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_session_classes_section ON public.assessment_session_classes USING btree (class_section_id);


--
-- Name: idx_assessment_sessions_subject; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_sessions_subject ON public.assessment_sessions USING btree (subject_id);


--
-- Name: idx_assessment_sessions_venue_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_sessions_venue_slot ON public.assessment_sessions USING btree (venue_id, assessment_date, start_time);


--
-- Name: idx_assessment_sessions_version_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_sessions_version_date ON public.assessment_sessions USING btree (version_id, assessment_date);


--
-- Name: idx_assessment_versions_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessment_versions_status ON public.assessment_versions USING btree (assessment_id, status);


--
-- Name: idx_assessments_branch_dates; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessments_branch_dates ON public.assessments USING btree (branch_id, start_date, end_date);


--
-- Name: idx_assessments_branch_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessments_branch_type ON public.assessments USING btree (branch_id, assessment_type);


--
-- Name: idx_assessments_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assessments_term ON public.assessments USING btree (term_id);


--
-- Name: idx_assets_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assets_branch ON public.assets USING btree (branch_id) WHERE (branch_id IS NOT NULL);


--
-- Name: idx_assets_org_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assets_org_category ON public.assets USING btree (organization_id, category);


--
-- Name: idx_assets_org_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assets_org_created ON public.assets USING btree (organization_id, created_at DESC);


--
-- Name: idx_assignment_attachments_asset; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_attachments_asset ON public.assignment_attachments USING btree (asset_id);


--
-- Name: idx_assignment_recipients_assignment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_recipients_assignment ON public.assignment_recipients USING btree (assignment_id, included);


--
-- Name: idx_assignment_recipients_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_recipients_student ON public.assignment_recipients USING btree (student_profile_id, included);


--
-- Name: idx_assignment_targets_target; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_targets_target ON public.assignment_targets USING btree (target_type, target_id);


--
-- Name: idx_assignment_tracking_assignment_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_tracking_assignment_status ON public.assignment_tracking USING btree (assignment_id, status);


--
-- Name: idx_assignment_tracking_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignment_tracking_student ON public.assignment_tracking USING btree (student_profile_id);


--
-- Name: idx_assignments_creator; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignments_creator ON public.assignments USING btree (created_by);


--
-- Name: idx_assignments_org_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignments_org_branch ON public.assignments USING btree (organization_id, branch_id, status);


--
-- Name: idx_assignments_org_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignments_org_session ON public.assignments USING btree (organization_id, academic_session_id, status);


--
-- Name: idx_assignments_org_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_assignments_org_type ON public.assignments USING btree (organization_id, assignment_type);


--
-- Name: idx_audit_logs_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_entity ON public.audit_logs USING btree (organization_id, entity_type, entity_id);


--
-- Name: idx_audit_logs_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_scope ON public.audit_logs USING btree (organization_id, branch_id, created_at);


--
-- Name: idx_authorized_collectors_parent_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_authorized_collectors_parent_student ON public.authorized_collectors USING btree (parent_user_id, student_profile_id, is_active);


--
-- Name: idx_branches_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_branches_org ON public.branches USING btree (organization_id);


--
-- Name: idx_calendar_events_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_events_lookup ON public.calendar_events USING btree (organization_id, start_date, end_date);


--
-- Name: idx_career_application_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_candidate ON public.career_application USING btree (candidate_id, submitted_at DESC);


--
-- Name: idx_career_application_document_application; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_document_application ON public.career_application_document USING btree (application_id);


--
-- Name: idx_career_application_note_app; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_note_app ON public.career_application_note USING btree (application_id, created_at DESC);


--
-- Name: idx_career_application_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_org ON public.career_application USING btree (organization_id, submitted_at DESC);


--
-- Name: idx_career_application_review_app; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_review_app ON public.career_application_review USING btree (application_id, created_at DESC);


--
-- Name: idx_career_application_status_history_app; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_status_history_app ON public.career_application_status_history USING btree (application_id, changed_at DESC);


--
-- Name: idx_career_application_vacancy; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_application_vacancy ON public.career_application USING btree (vacancy_id, submitted_at DESC);


--
-- Name: idx_career_candidate_document_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_candidate_document_candidate ON public.career_candidate_document USING btree (candidate_id, uploaded_at DESC);


--
-- Name: idx_career_candidate_email_verification_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_candidate_email_verification_candidate ON public.career_candidate_email_verification_token USING btree (candidate_id);


--
-- Name: idx_career_candidate_password_reset_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_candidate_password_reset_candidate ON public.career_candidate_password_reset_token USING btree (candidate_id);


--
-- Name: idx_career_candidate_refresh_token_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_candidate_refresh_token_candidate ON public.career_candidate_refresh_token USING btree (candidate_id);


--
-- Name: idx_career_candidate_refresh_token_family; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_candidate_refresh_token_family ON public.career_candidate_refresh_token USING btree (token_family);


--
-- Name: idx_career_eval_criterion_version; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_eval_criterion_version ON public.career_evaluation_criterion USING btree (template_version_id);


--
-- Name: idx_career_eval_score_eval; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_eval_score_eval ON public.career_interview_evaluation_score USING btree (evaluation_id);


--
-- Name: idx_career_eval_template_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_eval_template_org ON public.career_evaluation_template USING btree (organization_id);


--
-- Name: idx_career_eval_template_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_eval_template_org_status ON public.career_evaluation_template USING btree (organization_id, status);


--
-- Name: idx_career_eval_template_version_template; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_eval_template_version_template ON public.career_evaluation_template_version USING btree (template_id);


--
-- Name: idx_career_interview_application_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_application_start ON public.career_interview USING btree (application_id, scheduled_start_at);


--
-- Name: idx_career_interview_claimed_timeout; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_claimed_timeout ON public.career_interview USING btree (reminder_status, reminder_claimed_at) WHERE ((reminder_status)::text = 'CLAIMED'::text);


--
-- Name: idx_career_interview_eval_application; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_eval_application ON public.career_interview_evaluation USING btree (application_id);


--
-- Name: idx_career_interview_eval_assessor; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_eval_assessor ON public.career_interview_evaluation USING btree (assessor_user_id);


--
-- Name: idx_career_interview_eval_interview; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_eval_interview ON public.career_interview_evaluation USING btree (interview_id);


--
-- Name: idx_career_interview_eval_org_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_eval_org_branch ON public.career_interview_evaluation USING btree (organization_id, branch_id);


--
-- Name: idx_career_interview_interviewer_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_interviewer_user ON public.career_interview_interviewer USING btree (user_id);


--
-- Name: idx_career_interview_org_branch_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_org_branch_start ON public.career_interview USING btree (organization_id, branch_id, scheduled_start_at);


--
-- Name: idx_career_interview_org_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_org_start ON public.career_interview USING btree (organization_id, scheduled_start_at);


--
-- Name: idx_career_interview_reminder_claim; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_reminder_claim ON public.career_interview USING btree (reminder_status, scheduled_start_at) WHERE ((reminder_status IS NULL) OR ((reminder_status)::text = 'NOT_SENT'::text) OR ((reminder_status)::text = 'FAILED_RETRYABLE'::text));


--
-- Name: idx_career_interview_reminder_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_reminder_due ON public.career_interview USING btree (reminder_sent_at, status, scheduled_start_at) WHERE (reminder_sent_at IS NULL);


--
-- Name: idx_career_interview_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_status ON public.career_interview USING btree (status);


--
-- Name: idx_career_interview_status_history_interview; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_interview_status_history_interview ON public.career_interview_status_history USING btree (interview_id, changed_at DESC);


--
-- Name: idx_career_offer_application; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_offer_application ON public.career_offer USING btree (application_id);


--
-- Name: idx_career_offer_expiry_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_offer_expiry_date ON public.career_offer USING btree (expiry_date);


--
-- Name: idx_career_offer_history_offer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_offer_history_offer ON public.career_offer_status_history USING btree (offer_id);


--
-- Name: idx_career_offer_org_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_offer_org_branch ON public.career_offer USING btree (organization_id, branch_id);


--
-- Name: idx_career_offer_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_offer_status ON public.career_offer USING btree (status);


--
-- Name: idx_career_onb_evidence_handoff; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_evidence_handoff ON public.career_onboarding_evidence USING btree (handoff_id);


--
-- Name: idx_career_onb_evidence_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_evidence_item ON public.career_onboarding_evidence USING btree (handoff_item_id);


--
-- Name: idx_career_onb_evidence_superseded; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_evidence_superseded ON public.career_onboarding_evidence USING btree (handoff_id, handoff_item_id, superseded_at);


--
-- Name: idx_career_onb_handoff_candidate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_handoff_candidate ON public.career_onboarding_handoff USING btree (candidate_id);


--
-- Name: idx_career_onb_handoff_org_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_handoff_org_branch ON public.career_onboarding_handoff USING btree (organization_id, branch_id);


--
-- Name: idx_career_onb_handoff_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_handoff_status ON public.career_onboarding_handoff USING btree (status);


--
-- Name: idx_career_onb_hc_handoff; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_hc_handoff ON public.career_onboarding_handoff_category USING btree (handoff_id);


--
-- Name: idx_career_onb_hi_handoff; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_hi_handoff ON public.career_onboarding_handoff_item USING btree (handoff_id);


--
-- Name: idx_career_onb_hi_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_hi_status ON public.career_onboarding_handoff_item USING btree (status);


--
-- Name: idx_career_onb_template_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_template_org ON public.career_onboarding_template USING btree (organization_id);


--
-- Name: idx_career_onb_template_version_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_template_version_org ON public.career_onboarding_template_version USING btree (organization_id);


--
-- Name: idx_career_onb_tmpl_cat_ver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_tmpl_cat_ver ON public.career_onboarding_template_category USING btree (template_version_id);


--
-- Name: idx_career_onb_tmpl_item_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_onb_tmpl_item_cat ON public.career_onboarding_template_item USING btree (category_id);


--
-- Name: idx_career_vacancy_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_vacancy_branch ON public.career_vacancy USING btree (branch_id);


--
-- Name: idx_career_vacancy_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_vacancy_category ON public.career_vacancy USING btree (job_category);


--
-- Name: idx_career_vacancy_employment_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_vacancy_employment_type ON public.career_vacancy USING btree (employment_type);


--
-- Name: idx_career_vacancy_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_vacancy_org_status ON public.career_vacancy USING btree (organization_id, status);


--
-- Name: idx_career_vacancy_public; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_career_vacancy_public ON public.career_vacancy USING btree (status, published_at DESC);


--
-- Name: idx_class_section_subjects_teacher_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_class_section_subjects_teacher_id ON public.class_section_subjects USING btree (teacher_id);


--
-- Name: idx_class_sections_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_class_sections_branch ON public.class_sections USING btree (branch_id);


--
-- Name: idx_class_sections_class_teacher_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_class_sections_class_teacher_id ON public.class_sections USING btree (class_teacher_id);


--
-- Name: idx_class_sections_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_class_sections_org ON public.class_sections USING btree (organization_id);


--
-- Name: idx_classes_section_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_classes_section_category ON public.classes USING btree (section_category);


--
-- Name: idx_custom_form_fields_form; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_form_fields_form ON public.custom_form_fields USING btree (organization_id, form_id, sort_order);


--
-- Name: idx_custom_form_submissions_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_form_submissions_branch ON public.custom_form_submissions USING btree (organization_id, form_id, branch_id, created_at DESC);


--
-- Name: idx_custom_form_submissions_form; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_form_submissions_form ON public.custom_form_submissions USING btree (organization_id, form_id, created_at DESC);


--
-- Name: idx_custom_form_submissions_submitter; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_form_submissions_submitter ON public.custom_form_submissions USING btree (organization_id, form_id, submitted_by) WHERE (submitted_by IS NOT NULL);


--
-- Name: idx_custom_forms_org_purpose_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_forms_org_purpose_status ON public.custom_forms USING btree (organization_id, purpose, status);


--
-- Name: idx_custom_forms_org_purpose_status_access; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_forms_org_purpose_status_access ON public.custom_forms USING btree (organization_id, purpose, status, access_mode);


--
-- Name: idx_dsr_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dsr_email ON public.data_subject_requests USING btree (lower((requester_email)::text), created_at DESC);


--
-- Name: idx_dsr_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dsr_org ON public.data_subject_requests USING btree (organization_id) WHERE (organization_id IS NOT NULL);


--
-- Name: idx_dsr_status_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dsr_status_due ON public.data_subject_requests USING btree (status, due_at);


--
-- Name: idx_email_verification_tokens_organization_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_email_verification_tokens_organization_id ON public.email_verification_tokens USING btree (organization_id);


--
-- Name: idx_email_verification_tokens_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_email_verification_tokens_user_id ON public.email_verification_tokens USING btree (user_id);


--
-- Name: idx_fee_structures_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fee_structures_lookup ON public.fee_structures USING btree (branch_id, academic_session_id, is_active);


--
-- Name: idx_form_target_roles_org_form; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_form_target_roles_org_form ON public.form_target_roles USING btree (organization_id, form_id);


--
-- Name: idx_form_target_roles_org_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_form_target_roles_org_role ON public.form_target_roles USING btree (organization_id, role_id);


--
-- Name: idx_gate_configurations_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_configurations_org ON public.gate_configurations USING btree (organization_id);


--
-- Name: idx_gate_events_branch_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_events_branch_time ON public.gate_events USING btree (branch_id, event_time DESC);


--
-- Name: idx_gate_events_location; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_events_location ON public.gate_events USING btree (gate_location_id);


--
-- Name: idx_gate_events_org_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_events_org_time ON public.gate_events USING btree (organization_id, event_time DESC);


--
-- Name: idx_gate_events_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_events_student ON public.gate_events USING btree (student_profile_id, event_time DESC);


--
-- Name: idx_gate_locations_branch_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_locations_branch_active ON public.gate_locations USING btree (branch_id, is_active, sort_order);


--
-- Name: idx_gate_locations_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_gate_locations_org ON public.gate_locations USING btree (organization_id);


--
-- Name: idx_grade_scales_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_grade_scales_org ON public.grade_scales USING btree (organization_id);


--
-- Name: idx_internal_notifications_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_notifications_lookup ON public.internal_notifications USING btree (branch_id, is_read);


--
-- Name: idx_internal_notifications_target_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_notifications_target_user ON public.internal_notifications USING btree (target_user_id);


--
-- Name: idx_legal_acceptances_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_legal_acceptances_org ON public.legal_acceptances USING btree (organization_id, accepted_at DESC);


--
-- Name: idx_legal_versions_document; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_legal_versions_document ON public.legal_document_versions USING btree (document_id, created_at DESC);


--
-- Name: idx_library_books_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_library_books_scope ON public.library_books USING btree (organization_id, branch_id, archived);


--
-- Name: idx_library_loans_borrower_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_library_loans_borrower_student ON public.library_loans USING btree (borrower_student_id) WHERE (borrower_student_id IS NOT NULL);


--
-- Name: idx_library_loans_borrower_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_library_loans_borrower_user ON public.library_loans USING btree (borrower_user_id) WHERE (borrower_user_id IS NOT NULL);


--
-- Name: idx_library_loans_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_library_loans_scope ON public.library_loans USING btree (organization_id, branch_id, status);


--
-- Name: idx_messages_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_messages_scope ON public.messages USING btree (organization_id, branch_id, sent_at);


--
-- Name: idx_mpa_transaction; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mpa_transaction ON public.manual_payment_audits USING btree (transaction_id);


--
-- Name: idx_organization_notification_settings_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_organization_notification_settings_org ON public.organization_notification_settings USING btree (organization_id);


--
-- Name: idx_organizations_contact_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_organizations_contact_lookup ON public.organizations USING btree (phone);


--
-- Name: idx_organizations_deletion_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_organizations_deletion_due ON public.organizations USING btree (deletion_scheduled_for) WHERE (lifecycle_status = 'PENDING_DELETION'::public.organization_lifecycle_status);


--
-- Name: idx_organizations_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_organizations_email ON public.organizations USING btree (email);


--
-- Name: idx_password_reset_token_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_password_reset_token_lookup ON public.password_reset_tokens USING btree (token);


--
-- Name: idx_payment_adjustments_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payment_adjustments_branch ON public.payment_adjustments USING btree (organization_id, branch_id);


--
-- Name: idx_pickup_auth_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_auth_parent ON public.pickup_authorizations USING btree (parent_user_id, created_at DESC);


--
-- Name: idx_pickup_auth_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_auth_status ON public.pickup_authorizations USING btree (authorization_status, expires_at);


--
-- Name: idx_pickup_auth_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_auth_student ON public.pickup_authorizations USING btree (student_profile_id, created_at DESC);


--
-- Name: idx_pickup_credentials_authz; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_credentials_authz ON public.pickup_credentials USING btree (authorization_id, status);


--
-- Name: idx_pickup_credentials_expires; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_credentials_expires ON public.pickup_credentials USING btree (expires_at);


--
-- Name: idx_pickup_release_authz; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_release_authz ON public.pickup_release_records USING btree (authorization_id);


--
-- Name: idx_pickup_release_gate; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pickup_release_gate ON public.pickup_release_records USING btree (gate_event_id);


--
-- Name: idx_rc_custom_values_student_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rc_custom_values_student_term ON public.rc_custom_values USING btree (student_profile_id, term_id);


--
-- Name: idx_rc_custom_values_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rc_custom_values_term ON public.rc_custom_values USING btree (section_id, term_id);


--
-- Name: idx_rc_trait_scores_student_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rc_trait_scores_student_term ON public.rc_trait_scores USING btree (student_profile_id, term_id);


--
-- Name: idx_rc_traits_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rc_traits_category ON public.rc_traits USING btree (category_id, sequence);


--
-- Name: idx_rc_version_template; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rc_version_template ON public.rc_template_versions USING btree (template_id, version_number DESC);


--
-- Name: idx_refresh_tokens_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_refresh_tokens_hash ON public.refresh_tokens USING btree (token_hash);


--
-- Name: idx_refresh_tokens_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_refresh_tokens_user_id ON public.refresh_tokens USING btree (user_id);


--
-- Name: idx_report_jobs_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_report_jobs_scope ON public.report_jobs USING btree (organization_id, branch_id, created_at);


--
-- Name: idx_result_override_logs_result; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_result_override_logs_result ON public.result_override_logs USING btree (term_result_id, logged_at DESC);


--
-- Name: idx_role_permissions_permission; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_role_permissions_permission ON public.role_permissions USING btree (permission_id);


--
-- Name: idx_roles_organization; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_roles_organization ON public.roles USING btree (organization_id);


--
-- Name: idx_school_payment_settings_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_school_payment_settings_org ON public.school_payment_settings USING btree (organization_id);


--
-- Name: idx_seh_transferred_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_seh_transferred_at ON public.student_enrollment_histories USING btree (transferred_at);


--
-- Name: idx_seh_updated_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_seh_updated_at ON public.student_scores USING btree (updated_at);


--
-- Name: idx_student_bills_profile; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_bills_profile ON public.student_bills USING btree (student_profile_id);


--
-- Name: idx_student_id_cards_branch_issued; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_id_cards_branch_issued ON public.student_id_cards USING btree (organization_id, branch_id, issued_at DESC);


--
-- Name: idx_student_profiles_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_profiles_branch ON public.student_profiles USING btree (branch_id);


--
-- Name: idx_student_profiles_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_profiles_org ON public.student_profiles USING btree (organization_id);


--
-- Name: idx_student_profiles_org_photo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_profiles_org_photo ON public.student_profiles USING btree (organization_id) WHERE (profile_photo_asset_id IS NOT NULL);


--
-- Name: idx_student_scores_config; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_scores_config ON public.student_scores USING btree (assessment_config_id);


--
-- Name: idx_student_scores_section_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_scores_section_student ON public.student_scores USING btree (class_section_id, student_profile_id);


--
-- Name: idx_student_scores_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_student_scores_student ON public.student_scores USING btree (student_profile_id);


--
-- Name: idx_students_section_branch_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_students_section_branch_org ON public.student_profiles USING btree (current_class_section_id, branch_id, organization_id);


--
-- Name: idx_support_attachments_message; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_attachments_message ON public.support_ticket_attachments USING btree (message_id) WHERE (message_id IS NOT NULL);


--
-- Name: idx_support_attachments_ticket; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_attachments_ticket ON public.support_ticket_attachments USING btree (ticket_id, created_at);


--
-- Name: idx_support_history_ticket_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_history_ticket_created ON public.support_ticket_history USING btree (ticket_id, created_at, id);


--
-- Name: idx_support_messages_ticket_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_messages_ticket_created ON public.support_ticket_messages USING btree (ticket_id, created_at, id);


--
-- Name: idx_support_tickets_assigned; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_assigned ON public.support_tickets USING btree (assigned_to) WHERE (assigned_to IS NOT NULL);


--
-- Name: idx_support_tickets_branch_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_branch_created ON public.support_tickets USING btree (branch_id, created_at DESC) WHERE (branch_id IS NOT NULL);


--
-- Name: idx_support_tickets_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_created ON public.support_tickets USING btree (created_at DESC);


--
-- Name: idx_support_tickets_creator; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_creator ON public.support_tickets USING btree (organization_id, created_by, created_at DESC);


--
-- Name: idx_support_tickets_org_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_org_created ON public.support_tickets USING btree (organization_id, created_at DESC);


--
-- Name: idx_support_tickets_status_priority; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_support_tickets_status_priority ON public.support_tickets USING btree (status, priority);


--
-- Name: idx_term_results_section_term_average; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_term_results_section_term_average ON public.term_results USING btree (class_section_id, term_id, average_score DESC);


--
-- Name: idx_term_results_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_term_results_student ON public.term_results USING btree (student_profile_id);


--
-- Name: idx_terms_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_terms_session ON public.terms USING btree (academic_session_id);


--
-- Name: idx_timetable_entries_group; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_entries_group ON public.timetable_entries USING btree (version_id, group_id);


--
-- Name: idx_timetable_entries_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_entries_section ON public.timetable_entries USING btree (class_section_id, day_of_week);


--
-- Name: idx_timetable_entries_teacher; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_entries_teacher ON public.timetable_entries USING btree (teacher_id, day_of_week);


--
-- Name: idx_timetable_entries_venue; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_entries_venue ON public.timetable_entries USING btree (venue_id, day_of_week);


--
-- Name: idx_timetable_entries_version; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_entries_version ON public.timetable_entries USING btree (version_id);


--
-- Name: idx_timetable_periods_branch_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_periods_branch_active ON public.timetable_periods USING btree (branch_id, is_active, sequence);


--
-- Name: idx_timetable_periods_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_periods_org ON public.timetable_periods USING btree (organization_id);


--
-- Name: idx_timetable_versions_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetable_versions_status ON public.timetable_versions USING btree (timetable_id, status);


--
-- Name: idx_timetables_branch_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timetables_branch_term ON public.timetables USING btree (branch_id, term_id);


--
-- Name: idx_transactions_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_transactions_branch ON public.transactions USING btree (branch_id);


--
-- Name: idx_transactions_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_transactions_org ON public.transactions USING btree (organization_id);


--
-- Name: idx_transactions_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_transactions_student ON public.transactions USING btree (student_profile_id);


--
-- Name: idx_ura_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ura_branch ON public.user_role_assignments USING btree (branch_id);


--
-- Name: idx_ura_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ura_org ON public.user_role_assignments USING btree (organization_id);


--
-- Name: idx_ura_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ura_role ON public.user_role_assignments USING btree (role_id);


--
-- Name: idx_ura_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ura_user ON public.user_role_assignments USING btree (user_id);


--
-- Name: idx_user_2fa_auth_organization; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_2fa_auth_organization ON public.user_two_factor_auth USING btree (organization_id);


--
-- Name: idx_user_2fa_challenge_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_2fa_challenge_user ON public.user_two_factor_challenges USING btree (user_id);


--
-- Name: idx_user_2fa_recovery_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_2fa_recovery_user ON public.user_two_factor_recovery_codes USING btree (user_id);


--
-- Name: idx_users_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_org ON public.users USING btree (organization_id);


--
-- Name: idx_venues_branch_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_venues_branch_active ON public.venues USING btree (branch_id, is_active);


--
-- Name: idx_venues_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_venues_org ON public.venues USING btree (organization_id);


--
-- Name: ix_attendance_sync_actor; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_attendance_sync_actor ON public.attendance_sync_operations USING btree (organization_id, actor_user_id, created_at);


--
-- Name: ix_attendance_sync_record; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_attendance_sync_record ON public.attendance_sync_operations USING btree (attendance_record_id, created_at);


--
-- Name: uk_user_2fa_challenge_token_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_user_2fa_challenge_token_hash ON public.user_two_factor_challenges USING btree (token_hash);


--
-- Name: uq_assessment_versions_one_published; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_assessment_versions_one_published ON public.assessment_versions USING btree (assessment_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_attendance_daily; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_attendance_daily ON public.attendance_records USING btree (student_profile_id, date) WHERE (subject_id IS NULL);


--
-- Name: uq_attendance_subject; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_attendance_subject ON public.attendance_records USING btree (student_profile_id, date, subject_id) WHERE (subject_id IS NOT NULL);


--
-- Name: uq_branches_one_default_per_org; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_branches_one_default_per_org ON public.branches USING btree (organization_id) WHERE ((is_default = true) AND (is_archived = false));


--
-- Name: uq_branches_organization_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_branches_organization_id ON public.branches USING btree (organization_id, id);


--
-- Name: uq_career_application_active_candidate_vacancy; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_career_application_active_candidate_vacancy ON public.career_application USING btree (candidate_id, vacancy_id) WHERE ((status)::text <> ALL ((ARRAY['WITHDRAWN'::character varying, 'REJECTED'::character varying])::text[]));


--
-- Name: uq_career_offer_one_accepted_per_application; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_career_offer_one_accepted_per_application ON public.career_offer USING btree (application_id) WHERE ((status)::text = 'ACCEPTED'::text);


--
-- Name: uq_career_offer_one_sent_per_application; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_career_offer_one_sent_per_application ON public.career_offer USING btree (application_id) WHERE ((status)::text = 'SENT'::text);


--
-- Name: uq_custom_forms_built_in; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_custom_forms_built_in ON public.custom_forms USING btree (organization_id, purpose) WHERE ((purpose)::text <> 'STANDALONE'::text);


--
-- Name: uq_legal_acceptance_org; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_legal_acceptance_org ON public.legal_acceptances USING btree (version_id, organization_id) WHERE ((scope)::text = 'ORGANIZATION'::text);


--
-- Name: uq_legal_acceptance_user; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_legal_acceptance_user ON public.legal_acceptances USING btree (version_id, user_id) WHERE ((scope)::text = 'USER'::text);


--
-- Name: uq_legal_one_published; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_legal_one_published ON public.legal_document_versions USING btree (document_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_rc_assignment_branch; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_rc_assignment_branch ON public.rc_template_assignments USING btree (organization_id, branch_id) WHERE (((scope_type)::text = 'BRANCH'::text) AND active);


--
-- Name: uq_rc_assignment_class; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_rc_assignment_class ON public.rc_template_assignments USING btree (organization_id, class_id) WHERE (((scope_type)::text = 'CLASS'::text) AND active);


--
-- Name: uq_rc_assignment_school; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_rc_assignment_school ON public.rc_template_assignments USING btree (organization_id) WHERE (((scope_type)::text = 'SCHOOL'::text) AND active);


--
-- Name: uq_rc_assignment_section; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_rc_assignment_section ON public.rc_template_assignments USING btree (organization_id, class_section_id) WHERE (((scope_type)::text = 'CLASS_SECTION'::text) AND active);


--
-- Name: uq_student_id_card_active_student; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_student_id_card_active_student ON public.student_id_cards USING btree (organization_id, branch_id, student_profile_id) WHERE (revoked_at IS NULL);


--
-- Name: uq_student_profiles_org_branch_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_student_profiles_org_branch_id ON public.student_profiles USING btree (organization_id, branch_id, id);


--
-- Name: uq_terms_one_active_per_session; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_terms_one_active_per_session ON public.terms USING btree (academic_session_id) WHERE (status = 'ACTIVE'::public.term_status_enum);


--
-- Name: uq_timetable_versions_one_published; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_timetable_versions_one_published ON public.timetable_versions USING btree (timetable_id) WHERE ((status)::text = 'PUBLISHED'::text);


--
-- Name: uq_user_role_assignment_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_user_role_assignment_scope ON public.user_role_assignments USING btree (user_id, role_id, branch_id) NULLS NOT DISTINCT;


--
-- Name: uq_users_organization_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_organization_id ON public.users USING btree (organization_id, id);


--
-- Name: legal_acceptances trg_legal_acceptances_append_only; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_legal_acceptances_append_only BEFORE DELETE OR UPDATE ON public.legal_acceptances FOR EACH ROW EXECUTE FUNCTION public.legal_acceptances_append_only();


--
-- Name: legal_document_versions trg_legal_versions_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_legal_versions_immutable BEFORE DELETE OR UPDATE ON public.legal_document_versions FOR EACH ROW EXECUTE FUNCTION public.legal_versions_immutable();


--
-- Name: support_ticket_history trg_support_history_append_only; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_support_history_append_only BEFORE DELETE OR UPDATE ON public.support_ticket_history FOR EACH ROW EXECUTE FUNCTION public.support_ticket_history_append_only();


--
-- Name: academic_sessions academic_sessions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_sessions
    ADD CONSTRAINT academic_sessions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: announcements announcements_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: assessment_candidates assessment_candidates_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_candidates assessment_candidates_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_candidates
    ADD CONSTRAINT assessment_candidates_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: assessment_changes assessment_changes_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessment_changes assessment_changes_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_changes assessment_changes_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_changes
    ADD CONSTRAINT assessment_changes_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.assessment_versions(id) ON DELETE SET NULL;


--
-- Name: assessment_class_sections assessment_class_sections_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_class_sections assessment_class_sections_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_class_sections
    ADD CONSTRAINT assessment_class_sections_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: assessment_configs assessment_configs_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT assessment_configs_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: assessment_invigilators assessment_invigilators_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_invigilators assessment_invigilators_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_invigilators
    ADD CONSTRAINT assessment_invigilators_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: assessment_session_classes assessment_session_classes_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: assessment_session_classes assessment_session_classes_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_session_classes
    ADD CONSTRAINT assessment_session_classes_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.assessment_sessions(id) ON DELETE CASCADE;


--
-- Name: assessment_sessions assessment_sessions_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: assessment_sessions assessment_sessions_venue_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE RESTRICT;


--
-- Name: assessment_sessions assessment_sessions_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_sessions
    ADD CONSTRAINT assessment_sessions_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.assessment_versions(id) ON DELETE CASCADE;


--
-- Name: assessment_versions assessment_versions_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_assessment_id_fkey FOREIGN KEY (assessment_id) REFERENCES public.assessments(id) ON DELETE CASCADE;


--
-- Name: assessment_versions assessment_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessment_versions assessment_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_versions
    ADD CONSTRAINT assessment_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessments assessments_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assessments assessments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: assessments assessments_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessments
    ADD CONSTRAINT assessments_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: assignment_attachments assignment_attachments_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_attachments
    ADD CONSTRAINT assignment_attachments_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id) ON DELETE CASCADE;


--
-- Name: assignment_recipients assignment_recipients_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_recipients
    ADD CONSTRAINT assignment_recipients_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id) ON DELETE CASCADE;


--
-- Name: assignment_recipients assignment_recipients_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_recipients
    ADD CONSTRAINT assignment_recipients_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: assignment_targets assignment_targets_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_targets
    ADD CONSTRAINT assignment_targets_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id) ON DELETE CASCADE;


--
-- Name: assignment_tracking assignment_tracking_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_tracking
    ADD CONSTRAINT assignment_tracking_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id) ON DELETE CASCADE;


--
-- Name: assignment_tracking assignment_tracking_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_tracking
    ADD CONSTRAINT assignment_tracking_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assignment_tracking assignment_tracking_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_tracking
    ADD CONSTRAINT assignment_tracking_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: assignments assignments_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: assignments assignments_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: assignments assignments_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: assignments assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: assignments assignments_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: assignments assignments_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: attendance_records attendance_records_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: attendance_sync_operations attendance_sync_operations_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_attendance_record_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_attendance_record_id_fkey FOREIGN KEY (attendance_record_id) REFERENCES public.attendance_records(id) ON DELETE RESTRICT;


--
-- Name: attendance_sync_operations attendance_sync_operations_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id);


--
-- Name: attendance_sync_operations attendance_sync_operations_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_sync_operations
    ADD CONSTRAINT attendance_sync_operations_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id);


--
-- Name: audit_logs audit_logs_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: audit_logs audit_logs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: audit_logs audit_logs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: authorized_collectors authorized_collectors_authorization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_authorization_id_fkey FOREIGN KEY (authorization_id) REFERENCES public.pickup_authorizations(id) ON DELETE CASCADE;


--
-- Name: authorized_collectors authorized_collectors_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: authorized_collectors authorized_collectors_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: authorized_collectors authorized_collectors_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: authorized_collectors authorized_collectors_parent_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_parent_user_id_fkey FOREIGN KEY (parent_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: authorized_collectors authorized_collectors_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.authorized_collectors
    ADD CONSTRAINT authorized_collectors_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: branches branches_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: career_application career_application_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT career_application_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id);


--
-- Name: career_application career_application_candidate_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT career_application_candidate_id_fkey FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id);


--
-- Name: career_application_document career_application_document_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_document
    ADD CONSTRAINT career_application_document_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_application_document career_application_document_candidate_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_document
    ADD CONSTRAINT career_application_document_candidate_id_fkey FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id);


--
-- Name: career_application_note career_application_note_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_note
    ADD CONSTRAINT career_application_note_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_application_note career_application_note_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_note
    ADD CONSTRAINT career_application_note_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: career_application career_application_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT career_application_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: career_application_review career_application_review_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_review
    ADD CONSTRAINT career_application_review_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_application_review career_application_review_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_review
    ADD CONSTRAINT career_application_review_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: career_application_status_history career_application_status_history_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_status_history
    ADD CONSTRAINT career_application_status_history_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_application_status_history career_application_status_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application_status_history
    ADD CONSTRAINT career_application_status_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: career_application career_application_vacancy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT career_application_vacancy_id_fkey FOREIGN KEY (vacancy_id) REFERENCES public.career_vacancy(id);


--
-- Name: career_candidate_document career_candidate_document_candidate_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_document
    ADD CONSTRAINT career_candidate_document_candidate_id_fkey FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE CASCADE;


--
-- Name: career_evaluation_criterion career_evaluation_criterion_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_criterion
    ADD CONSTRAINT career_evaluation_criterion_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.career_evaluation_template_version(id) ON DELETE CASCADE;


--
-- Name: career_evaluation_template career_evaluation_template_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template
    ADD CONSTRAINT career_evaluation_template_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template career_evaluation_template_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template
    ADD CONSTRAINT career_evaluation_template_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template career_evaluation_template_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template
    ADD CONSTRAINT career_evaluation_template_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_evaluation_template career_evaluation_template_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template
    ADD CONSTRAINT career_evaluation_template_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template_version career_evaluation_template_version_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT career_evaluation_template_version_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template_version career_evaluation_template_version_locked_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT career_evaluation_template_version_locked_by_fkey FOREIGN KEY (locked_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template_version career_evaluation_template_version_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT career_evaluation_template_version_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_evaluation_template_version career_evaluation_template_version_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_evaluation_template_version
    ADD CONSTRAINT career_evaluation_template_version_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.career_evaluation_template(id) ON DELETE CASCADE;


--
-- Name: career_interview career_interview_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_interview career_interview_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: career_interview_evaluation career_interview_evaluation_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_interview_evaluation career_interview_evaluation_assessor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_assessor_user_id_fkey FOREIGN KEY (assessor_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: career_interview_evaluation career_interview_evaluation_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: career_interview_evaluation career_interview_evaluation_interview_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_interview_id_fkey FOREIGN KEY (interview_id) REFERENCES public.career_interview(id) ON DELETE CASCADE;


--
-- Name: career_interview_evaluation career_interview_evaluation_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_interview_evaluation_score career_interview_evaluation_score_criterion_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation_score
    ADD CONSTRAINT career_interview_evaluation_score_criterion_id_fkey FOREIGN KEY (criterion_id) REFERENCES public.career_evaluation_criterion(id) ON DELETE RESTRICT;


--
-- Name: career_interview_evaluation_score career_interview_evaluation_score_evaluation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation_score
    ADD CONSTRAINT career_interview_evaluation_score_evaluation_id_fkey FOREIGN KEY (evaluation_id) REFERENCES public.career_interview_evaluation(id) ON DELETE CASCADE;


--
-- Name: career_interview_evaluation career_interview_evaluation_submitted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_interview_evaluation career_interview_evaluation_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.career_evaluation_template(id) ON DELETE RESTRICT;


--
-- Name: career_interview_evaluation career_interview_evaluation_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_evaluation
    ADD CONSTRAINT career_interview_evaluation_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.career_evaluation_template_version(id) ON DELETE RESTRICT;


--
-- Name: career_interview career_interview_evaluation_template_version_id_fkey1; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_evaluation_template_version_id_fkey1 FOREIGN KEY (evaluation_template_version_id) REFERENCES public.career_evaluation_template_version(id) ON DELETE SET NULL;


--
-- Name: career_interview_interviewer career_interview_interviewer_interview_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_interviewer
    ADD CONSTRAINT career_interview_interviewer_interview_id_fkey FOREIGN KEY (interview_id) REFERENCES public.career_interview(id) ON DELETE CASCADE;


--
-- Name: career_interview_interviewer career_interview_interviewer_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_interviewer
    ADD CONSTRAINT career_interview_interviewer_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: career_interview career_interview_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_interview_status_history career_interview_status_history_interview_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_status_history
    ADD CONSTRAINT career_interview_status_history_interview_id_fkey FOREIGN KEY (interview_id) REFERENCES public.career_interview(id) ON DELETE CASCADE;


--
-- Name: career_interview_status_history career_interview_status_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview_status_history
    ADD CONSTRAINT career_interview_status_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_interview career_interview_superseded_by_interview_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_superseded_by_interview_id_fkey FOREIGN KEY (superseded_by_interview_id) REFERENCES public.career_interview(id) ON DELETE SET NULL;


--
-- Name: career_interview career_interview_supersedes_interview_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_interview
    ADD CONSTRAINT career_interview_supersedes_interview_id_fkey FOREIGN KEY (supersedes_interview_id) REFERENCES public.career_interview(id) ON DELETE SET NULL;


--
-- Name: career_offer career_offer_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE CASCADE;


--
-- Name: career_offer career_offer_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: career_offer career_offer_created_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_created_by_user_id_fkey FOREIGN KEY (created_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_offer career_offer_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_offer career_offer_revoked_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_revoked_by_user_id_fkey FOREIGN KEY (revoked_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_offer career_offer_sent_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_sent_by_user_id_fkey FOREIGN KEY (sent_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_offer_status_history career_offer_status_history_changed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer_status_history
    ADD CONSTRAINT career_offer_status_history_changed_by_user_id_fkey FOREIGN KEY (changed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_offer_status_history career_offer_status_history_offer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer_status_history
    ADD CONSTRAINT career_offer_status_history_offer_id_fkey FOREIGN KEY (offer_id) REFERENCES public.career_offer(id) ON DELETE CASCADE;


--
-- Name: career_offer_status_history career_offer_status_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer_status_history
    ADD CONSTRAINT career_offer_status_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_offer career_offer_vacancy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_offer
    ADD CONSTRAINT career_offer_vacancy_id_fkey FOREIGN KEY (vacancy_id) REFERENCES public.career_vacancy(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_handoff_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_handoff_id_fkey FOREIGN KEY (handoff_id) REFERENCES public.career_onboarding_handoff(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_handoff_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_handoff_item_id_fkey FOREIGN KEY (handoff_item_id) REFERENCES public.career_onboarding_handoff_item(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_superseded_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_superseded_by_user_id_fkey FOREIGN KEY (superseded_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_uploaded_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_uploaded_by_user_id_fkey FOREIGN KEY (uploaded_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_evidence career_onboarding_evidence_verified_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_evidence
    ADD CONSTRAINT career_onboarding_evidence_verified_by_user_id_fkey FOREIGN KEY (verified_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.career_application(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_approved_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_approved_by_user_id_fkey FOREIGN KEY (approved_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_cancelled_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_cancelled_by_user_id_fkey FOREIGN KEY (cancelled_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_candidate_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_candidate_id_fkey FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_handoff_category career_onboarding_handoff_category_handoff_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_category
    ADD CONSTRAINT career_onboarding_handoff_category_handoff_id_fkey FOREIGN KEY (handoff_id) REFERENCES public.career_onboarding_handoff(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff_category career_onboarding_handoff_category_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_category
    ADD CONSTRAINT career_onboarding_handoff_category_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.career_onboarding_handoff_category(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_completed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_completed_by_user_id_fkey FOREIGN KEY (completed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_handoff_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_handoff_id_fkey FOREIGN KEY (handoff_id) REFERENCES public.career_onboarding_handoff(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff_item career_onboarding_handoff_item_waived_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff_item
    ADD CONSTRAINT career_onboarding_handoff_item_waived_by_user_id_fkey FOREIGN KEY (waived_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_offer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_offer_id_fkey FOREIGN KEY (offer_id) REFERENCES public.career_offer(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.career_onboarding_template(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_handoff career_onboarding_handoff_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_handoff
    ADD CONSTRAINT career_onboarding_handoff_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.career_onboarding_template_version(id) ON DELETE RESTRICT;


--
-- Name: career_onboarding_template_category career_onboarding_template_category_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_category
    ADD CONSTRAINT career_onboarding_template_category_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template_category career_onboarding_template_category_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_category
    ADD CONSTRAINT career_onboarding_template_category_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.career_onboarding_template_version(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template_item career_onboarding_template_item_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_item
    ADD CONSTRAINT career_onboarding_template_item_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.career_onboarding_template_category(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template_item career_onboarding_template_item_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_item
    ADD CONSTRAINT career_onboarding_template_item_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template career_onboarding_template_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template
    ADD CONSTRAINT career_onboarding_template_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template_version career_onboarding_template_version_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_version
    ADD CONSTRAINT career_onboarding_template_version_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: career_onboarding_template_version career_onboarding_template_version_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_onboarding_template_version
    ADD CONSTRAINT career_onboarding_template_version_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.career_onboarding_template(id) ON DELETE CASCADE;


--
-- Name: career_vacancy career_vacancy_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_vacancy
    ADD CONSTRAINT career_vacancy_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id);


--
-- Name: career_vacancy career_vacancy_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_vacancy
    ADD CONSTRAINT career_vacancy_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id);


--
-- Name: class_section_subjects class_section_subjects_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: class_section_subjects class_section_subjects_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: class_section_subjects class_section_subjects_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_section_subjects
    ADD CONSTRAINT class_section_subjects_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: class_sections class_sections_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: class_sections class_sections_class_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT class_sections_class_teacher_id_fkey FOREIGN KEY (class_teacher_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: classes classes_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.classes
    ADD CONSTRAINT classes_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: email_verification_tokens email_verification_tokens_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: email_verification_tokens email_verification_tokens_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: fee_structures fee_structures_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: fee_structures fee_structures_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fee_structures_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcast_attachments fk_announcement_attachments_broadcast; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcast_attachments
    ADD CONSTRAINT fk_announcement_attachments_broadcast FOREIGN KEY (broadcast_id) REFERENCES public.announcement_broadcasts(id) ON DELETE CASCADE;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcasts fk_announcement_broadcasts_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcasts
    ADD CONSTRAINT fk_announcement_broadcasts_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: announcement_broadcast_deliveries fk_announcement_deliveries_broadcast; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_broadcast_deliveries
    ADD CONSTRAINT fk_announcement_deliveries_broadcast FOREIGN KEY (broadcast_id) REFERENCES public.announcement_broadcasts(id) ON DELETE CASCADE;


--
-- Name: assignment_resource_scopes fk_ars_assignment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_resource_scopes
    ADD CONSTRAINT fk_ars_assignment FOREIGN KEY (assignment_id) REFERENCES public.user_role_assignments(id) ON DELETE CASCADE;


--
-- Name: assessment_configs fk_assessment_configs_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assessment_configs
    ADD CONSTRAINT fk_assessment_configs_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: assets fk_assets_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: assets fk_assets_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: assets fk_assets_uploader; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assets
    ADD CONSTRAINT fk_assets_uploader FOREIGN KEY (uploaded_by) REFERENCES public.users(id);


--
-- Name: assignment_attachments fk_assignment_attachments_asset_same_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_attachments
    ADD CONSTRAINT fk_assignment_attachments_asset_same_org FOREIGN KEY (organization_id, asset_id) REFERENCES public.assets(organization_id, id) ON DELETE RESTRICT;


--
-- Name: organization_branding fk_branding_logo_same_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT fk_branding_logo_same_org FOREIGN KEY (organization_id, logo_asset_id) REFERENCES public.assets(organization_id, id);


--
-- Name: organization_branding fk_branding_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT fk_branding_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: organization_branding fk_branding_stamp_same_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_branding
    ADD CONSTRAINT fk_branding_stamp_same_org FOREIGN KEY (organization_id, stamp_asset_id) REFERENCES public.assets(organization_id, id);


--
-- Name: career_application fk_career_application_cv_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_application
    ADD CONSTRAINT fk_career_application_cv_document FOREIGN KEY (cv_document_id) REFERENCES public.career_application_document(id);


--
-- Name: career_candidate_email_verification_token fk_career_candidate_email_verification_token_candidate; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_email_verification_token
    ADD CONSTRAINT fk_career_candidate_email_verification_token_candidate FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE CASCADE;


--
-- Name: career_candidate_password_reset_token fk_career_candidate_password_reset_token_candidate; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_password_reset_token
    ADD CONSTRAINT fk_career_candidate_password_reset_token_candidate FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE CASCADE;


--
-- Name: career_candidate_profile fk_career_candidate_profile_candidate; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_profile
    ADD CONSTRAINT fk_career_candidate_profile_candidate FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE CASCADE;


--
-- Name: career_candidate_refresh_token fk_career_candidate_refresh_token_candidate; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_refresh_token
    ADD CONSTRAINT fk_career_candidate_refresh_token_candidate FOREIGN KEY (candidate_id) REFERENCES public.career_candidate_account(id) ON DELETE CASCADE;


--
-- Name: career_candidate_refresh_token fk_career_candidate_refresh_token_replaced_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.career_candidate_refresh_token
    ADD CONSTRAINT fk_career_candidate_refresh_token_replaced_by FOREIGN KEY (replaced_by_token_id) REFERENCES public.career_candidate_refresh_token(id);


--
-- Name: calendar_events fk_ce_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT fk_ce_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE CASCADE;


--
-- Name: calendar_events fk_ce_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT fk_ce_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: class_sections fk_class_sections_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_sections
    ADD CONSTRAINT fk_class_sections_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: custom_form_fields fk_custom_form_fields_form; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_fields
    ADD CONSTRAINT fk_custom_form_fields_form FOREIGN KEY (organization_id, form_id) REFERENCES public.custom_forms(organization_id, id) ON DELETE CASCADE;


--
-- Name: custom_form_submissions fk_custom_form_submissions_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_branch FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: custom_form_submissions fk_custom_form_submissions_form; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_form FOREIGN KEY (organization_id, form_id) REFERENCES public.custom_forms(organization_id, id) ON DELETE CASCADE;


--
-- Name: custom_form_submissions fk_custom_form_submissions_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_form_submissions
    ADD CONSTRAINT fk_custom_form_submissions_user FOREIGN KEY (submitted_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_forms fk_custom_forms_creator; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT fk_custom_forms_creator FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_forms fk_custom_forms_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_forms
    ADD CONSTRAINT fk_custom_forms_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: data_subject_requests fk_dsr_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT fk_dsr_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE SET NULL;


--
-- Name: data_subject_requests fk_dsr_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.data_subject_requests
    ADD CONSTRAINT fk_dsr_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: fee_structures fk_fee_structures_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structures
    ADD CONSTRAINT fk_fee_structures_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: form_target_roles fk_form_target_roles_form; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_target_roles
    ADD CONSTRAINT fk_form_target_roles_form FOREIGN KEY (organization_id, form_id) REFERENCES public.custom_forms(organization_id, id) ON DELETE CASCADE;


--
-- Name: form_target_roles fk_form_target_roles_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_target_roles
    ADD CONSTRAINT fk_form_target_roles_role FOREIGN KEY (organization_id, role_id) REFERENCES public.roles(organization_id, id) ON DELETE CASCADE;


--
-- Name: internal_notifications fk_internal_notifications_target_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT fk_internal_notifications_target_user FOREIGN KEY (target_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances fk_legal_acceptances_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT fk_legal_acceptances_version FOREIGN KEY (version_id) REFERENCES public.legal_document_versions(id);


--
-- Name: legal_document_versions fk_legal_versions_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_document_versions
    ADD CONSTRAINT fk_legal_versions_document FOREIGN KEY (document_id) REFERENCES public.legal_documents(id) ON DELETE CASCADE;


--
-- Name: organizations fk_organizations_default_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT fk_organizations_default_branch FOREIGN KEY (default_branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: password_reset_tokens fk_password_reset_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: report_card_branch_signatories fk_rc_signatory_asset; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_branch_signatories
    ADD CONSTRAINT fk_rc_signatory_asset FOREIGN KEY (organization_id, signature_asset_id) REFERENCES public.assets(organization_id, id) ON DELETE RESTRICT;


--
-- Name: report_card_branch_signatories fk_rc_signatory_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_branch_signatories
    ADD CONSTRAINT fk_rc_signatory_branch FOREIGN KEY (organization_id, branch_id) REFERENCES public.branches(organization_id, id) ON DELETE CASCADE;


--
-- Name: report_card_branch_signatories fk_rc_signatory_updater; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_branch_signatories
    ADD CONSTRAINT fk_rc_signatory_updater FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: report_card_branch_signatories fk_rc_signatory_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_branch_signatories
    ADD CONSTRAINT fk_rc_signatory_user FOREIGN KEY (organization_id, head_teacher_user_id) REFERENCES public.users(organization_id, id) ON DELETE RESTRICT;


--
-- Name: report_card_user_signatures fk_rc_user_signature_asset; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_user_signatures
    ADD CONSTRAINT fk_rc_user_signature_asset FOREIGN KEY (organization_id, signature_asset_id) REFERENCES public.assets(organization_id, id) ON DELETE RESTRICT;


--
-- Name: report_card_user_signatures fk_rc_user_signature_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_card_user_signatures
    ADD CONSTRAINT fk_rc_user_signature_user FOREIGN KEY (organization_id, user_id) REFERENCES public.users(organization_id, id) ON DELETE CASCADE;


--
-- Name: refresh_tokens fk_refresh_tokens_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: role_permissions fk_role_permissions_permission; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_id) REFERENCES public.permissions(id) ON DELETE CASCADE;


--
-- Name: role_permissions fk_role_permissions_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;


--
-- Name: roles fk_roles_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT fk_roles_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: score_override_logs fk_sol_admin; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT fk_sol_admin FOREIGN KEY (overridden_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: score_override_logs fk_sol_score; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.score_override_logs
    ADD CONSTRAINT fk_sol_score FOREIGN KEY (student_score_id) REFERENCES public.student_scores(id) ON DELETE CASCADE;


--
-- Name: student_id_cards fk_student_id_card_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT fk_student_id_card_branch FOREIGN KEY (organization_id, branch_id) REFERENCES public.branches(organization_id, id) ON DELETE RESTRICT;


--
-- Name: student_id_cards fk_student_id_card_issuer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT fk_student_id_card_issuer FOREIGN KEY (organization_id, issued_by) REFERENCES public.users(organization_id, id) ON DELETE RESTRICT;


--
-- Name: student_id_cards fk_student_id_card_revoker; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT fk_student_id_card_revoker FOREIGN KEY (organization_id, revoked_by) REFERENCES public.users(organization_id, id) ON DELETE RESTRICT;


--
-- Name: student_id_cards fk_student_id_card_student; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_id_cards
    ADD CONSTRAINT fk_student_id_card_student FOREIGN KEY (organization_id, branch_id, student_profile_id) REFERENCES public.student_profiles(organization_id, branch_id, id) ON DELETE RESTRICT;


--
-- Name: student_profiles fk_student_profiles_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT fk_student_profiles_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: student_profiles fk_student_profiles_photo; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT fk_student_profiles_photo FOREIGN KEY (organization_id, profile_photo_asset_id) REFERENCES public.assets(organization_id, id) ON DELETE SET NULL;


--
-- Name: support_ticket_attachments fk_support_attachments_message; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT fk_support_attachments_message FOREIGN KEY (message_id) REFERENCES public.support_ticket_messages(id) ON DELETE SET NULL;


--
-- Name: support_ticket_attachments fk_support_attachments_ticket; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_attachments
    ADD CONSTRAINT fk_support_attachments_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_ticket_history fk_support_history_ticket; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_history
    ADD CONSTRAINT fk_support_history_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_ticket_messages fk_support_messages_ticket; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_ticket_messages
    ADD CONSTRAINT fk_support_messages_ticket FOREIGN KEY (ticket_id) REFERENCES public.support_tickets(id) ON DELETE CASCADE;


--
-- Name: support_tickets fk_support_tickets_branch; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_branch FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE SET NULL;


--
-- Name: support_tickets fk_support_tickets_creator; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_creator FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: support_tickets fk_support_tickets_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_tickets
    ADD CONSTRAINT fk_support_tickets_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: transactions fk_transactions_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT fk_transactions_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id);


--
-- Name: user_role_assignments fk_ura_branch_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_branch_org FOREIGN KEY (branch_id, organization_id) REFERENCES public.branches(id, organization_id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments fk_ura_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT fk_ura_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_auth fk_user_2fa_auth_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT fk_user_2fa_auth_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_auth fk_user_2fa_auth_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_auth
    ADD CONSTRAINT fk_user_2fa_auth_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_challenges fk_user_2fa_challenge_organization; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT fk_user_2fa_challenge_organization FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_challenges fk_user_2fa_challenge_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_challenges
    ADD CONSTRAINT fk_user_2fa_challenge_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_two_factor_recovery_codes fk_user_2fa_recovery_auth; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_two_factor_recovery_codes
    ADD CONSTRAINT fk_user_2fa_recovery_auth FOREIGN KEY (user_id) REFERENCES public.user_two_factor_auth(user_id) ON DELETE CASCADE;


--
-- Name: gate_configurations gate_configurations_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_configurations
    ADD CONSTRAINT gate_configurations_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: gate_configurations gate_configurations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_configurations
    ADD CONSTRAINT gate_configurations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: gate_events gate_events_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: gate_events gate_events_gate_location_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_gate_location_id_fkey FOREIGN KEY (gate_location_id) REFERENCES public.gate_locations(id) ON DELETE SET NULL;


--
-- Name: gate_events gate_events_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: gate_events gate_events_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: gate_events gate_events_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_events
    ADD CONSTRAINT gate_events_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: gate_locations gate_locations_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_locations
    ADD CONSTRAINT gate_locations_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: gate_locations gate_locations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gate_locations
    ADD CONSTRAINT gate_locations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: grade_scales grade_scales_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grade_scales
    ADD CONSTRAINT grade_scales_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: internal_notifications internal_notifications_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: internal_notifications internal_notifications_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.internal_notifications
    ADD CONSTRAINT internal_notifications_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_books library_books_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: library_books library_books_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_books
    ADD CONSTRAINT library_books_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_book_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_book_id_fkey FOREIGN KEY (book_id) REFERENCES public.library_books(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_borrower_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_borrower_id_fkey FOREIGN KEY (borrower_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_borrower_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_borrower_student_id_fkey FOREIGN KEY (borrower_student_id) REFERENCES public.student_profiles(id);


--
-- Name: library_loans library_loans_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_issued_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_issued_by_fkey FOREIGN KEY (issued_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: library_loans library_loans_returned_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_loans
    ADD CONSTRAINT library_loans_returned_by_fkey FOREIGN KEY (returned_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: manual_payment_audits manual_payment_audits_accountant_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_accountant_user_id_fkey FOREIGN KEY (accountant_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: manual_payment_audits manual_payment_audits_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manual_payment_audits
    ADD CONSTRAINT manual_payment_audits_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: messages messages_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: messages messages_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: messages messages_recipient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: messages messages_sender_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.messages
    ADD CONSTRAINT messages_sender_id_fkey FOREIGN KEY (sender_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: parent_student_maps parent_student_maps_parent_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_parent_user_id_fkey FOREIGN KEY (parent_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: parent_student_maps parent_student_maps_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parent_student_maps
    ADD CONSTRAINT parent_student_maps_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: payment_adjustments payment_adjustments_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_adjustments
    ADD CONSTRAINT payment_adjustments_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: pickup_authorizations pickup_authorizations_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: pickup_authorizations pickup_authorizations_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: pickup_authorizations pickup_authorizations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: pickup_authorizations pickup_authorizations_parent_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_parent_user_id_fkey FOREIGN KEY (parent_user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: pickup_authorizations pickup_authorizations_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_authorizations
    ADD CONSTRAINT pickup_authorizations_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: pickup_credentials pickup_credentials_authorization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_credentials
    ADD CONSTRAINT pickup_credentials_authorization_id_fkey FOREIGN KEY (authorization_id) REFERENCES public.pickup_authorizations(id) ON DELETE CASCADE;


--
-- Name: pickup_credentials pickup_credentials_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_credentials
    ADD CONSTRAINT pickup_credentials_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: pickup_release_records pickup_release_records_authorization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_authorization_id_fkey FOREIGN KEY (authorization_id) REFERENCES public.pickup_authorizations(id) ON DELETE RESTRICT;


--
-- Name: pickup_release_records pickup_release_records_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: pickup_release_records pickup_release_records_gate_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_gate_event_id_fkey FOREIGN KEY (gate_event_id) REFERENCES public.gate_events(id) ON DELETE RESTRICT;


--
-- Name: pickup_release_records pickup_release_records_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: pickup_release_records pickup_release_records_recording_staff_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pickup_release_records
    ADD CONSTRAINT pickup_release_records_recording_staff_id_fkey FOREIGN KEY (recording_staff_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: rc_custom_sections rc_custom_sections_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_sections
    ADD CONSTRAINT rc_custom_sections_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_custom_sections rc_custom_sections_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_sections
    ADD CONSTRAINT rc_custom_sections_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.rc_custom_sections(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.rc_template_versions(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE CASCADE;


--
-- Name: rc_custom_values rc_custom_values_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_custom_values
    ADD CONSTRAINT rc_custom_values_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_fee_access_policies rc_fee_access_policies_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_fee_access_policies
    ADD CONSTRAINT rc_fee_access_policies_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_fee_access_policies rc_fee_access_policies_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_fee_access_policies
    ADD CONSTRAINT rc_fee_access_policies_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_rating_scales rc_rating_scales_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_rating_scales
    ADD CONSTRAINT rc_rating_scales_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_rating_scales rc_rating_scales_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_rating_scales
    ADD CONSTRAINT rc_rating_scales_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_template_assignments rc_template_assignments_class_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_assignments
    ADD CONSTRAINT rc_template_assignments_class_id_fkey FOREIGN KEY (class_id) REFERENCES public.classes(id) ON DELETE CASCADE;


--
-- Name: rc_template_assignments rc_template_assignments_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_assignments
    ADD CONSTRAINT rc_template_assignments_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE CASCADE;


--
-- Name: rc_template_assignments rc_template_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_assignments
    ADD CONSTRAINT rc_template_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_template_assignments rc_template_assignments_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_assignments
    ADD CONSTRAINT rc_template_assignments_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.rc_templates(id) ON DELETE CASCADE;


--
-- Name: rc_template_versions rc_template_versions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_versions
    ADD CONSTRAINT rc_template_versions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_template_versions rc_template_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_versions
    ADD CONSTRAINT rc_template_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_template_versions rc_template_versions_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_template_versions
    ADD CONSTRAINT rc_template_versions_template_id_fkey FOREIGN KEY (template_id) REFERENCES public.rc_templates(id) ON DELETE CASCADE;


--
-- Name: rc_templates rc_templates_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT rc_templates_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_templates rc_templates_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT rc_templates_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_templates rc_templates_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_templates
    ADD CONSTRAINT rc_templates_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: rc_trait_categories rc_trait_categories_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_categories
    ADD CONSTRAINT rc_trait_categories_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_trait_scores rc_trait_scores_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: rc_trait_scores rc_trait_scores_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: rc_trait_scores rc_trait_scores_scale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_scale_id_fkey FOREIGN KEY (scale_id) REFERENCES public.rc_rating_scales(id) ON DELETE RESTRICT;


--
-- Name: rc_trait_scores rc_trait_scores_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE CASCADE;


--
-- Name: rc_trait_scores rc_trait_scores_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE CASCADE;


--
-- Name: rc_trait_scores rc_trait_scores_trait_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_trait_scores
    ADD CONSTRAINT rc_trait_scores_trait_id_fkey FOREIGN KEY (trait_id) REFERENCES public.rc_traits(id) ON DELETE CASCADE;


--
-- Name: rc_traits rc_traits_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_traits
    ADD CONSTRAINT rc_traits_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.rc_trait_categories(id) ON DELETE CASCADE;


--
-- Name: rc_traits rc_traits_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rc_traits
    ADD CONSTRAINT rc_traits_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: report_jobs report_jobs_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: report_jobs report_jobs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: report_jobs report_jobs_requested_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.report_jobs
    ADD CONSTRAINT report_jobs_requested_by_fkey FOREIGN KEY (requested_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: result_override_logs result_override_logs_overridden_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_overridden_by_fkey FOREIGN KEY (overridden_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: result_override_logs result_override_logs_term_result_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.result_override_logs
    ADD CONSTRAINT result_override_logs_term_result_id_fkey FOREIGN KEY (term_result_id) REFERENCES public.term_results(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: schedule_public_settings schedule_public_settings_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_public_settings
    ADD CONSTRAINT schedule_public_settings_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: school_payment_settings school_payment_settings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.school_payment_settings
    ADD CONSTRAINT school_payment_settings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: student_bills student_bills_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structures(id) ON DELETE RESTRICT;


--
-- Name: student_bills student_bills_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_bills
    ADD CONSTRAINT student_bills_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: student_enrollment_histories student_enrollment_histories_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_enrollment_histories
    ADD CONSTRAINT student_enrollment_histories_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: student_profiles student_profiles_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: student_profiles student_profiles_current_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_profiles
    ADD CONSTRAINT student_profiles_current_class_section_id_fkey FOREIGN KEY (current_class_section_id) REFERENCES public.class_sections(id) ON DELETE SET NULL;


--
-- Name: student_scores student_scores_assessment_config_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_assessment_config_id_fkey FOREIGN KEY (assessment_config_id) REFERENCES public.assessment_configs(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: student_scores student_scores_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_scores
    ADD CONSTRAINT student_scores_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: subjects subjects_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subjects
    ADD CONSTRAINT subjects_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_grade_scale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_grade_scale_id_fkey FOREIGN KEY (grade_scale_id) REFERENCES public.grade_scales(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_head_teacher_signature_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_head_teacher_signature_asset_id_fkey FOREIGN KEY (head_teacher_signature_asset_id) REFERENCES public.assets(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_school_stamp_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_school_stamp_asset_id_fkey FOREIGN KEY (school_stamp_asset_id) REFERENCES public.assets(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_teacher_signature_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_teacher_signature_asset_id_fkey FOREIGN KEY (teacher_signature_asset_id) REFERENCES public.assets(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_template_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_template_version_id_fkey FOREIGN KEY (template_version_id) REFERENCES public.rc_template_versions(id) ON DELETE RESTRICT;


--
-- Name: term_results term_results_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_results
    ADD CONSTRAINT term_results_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: terms terms_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terms
    ADD CONSTRAINT terms_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_class_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_class_section_id_fkey FOREIGN KEY (class_section_id) REFERENCES public.class_sections(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_end_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_end_period_id_fkey FOREIGN KEY (end_period_id) REFERENCES public.timetable_periods(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_start_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_start_period_id_fkey FOREIGN KEY (start_period_id) REFERENCES public.timetable_periods(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subjects(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_venue_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE RESTRICT;


--
-- Name: timetable_entries timetable_entries_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_entries
    ADD CONSTRAINT timetable_entries_version_id_fkey FOREIGN KEY (version_id) REFERENCES public.timetable_versions(id) ON DELETE CASCADE;


--
-- Name: timetable_periods timetable_periods_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: timetable_periods timetable_periods_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_periods
    ADD CONSTRAINT timetable_periods_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: timetable_versions timetable_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetable_versions timetable_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetable_versions timetable_versions_timetable_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_versions
    ADD CONSTRAINT timetable_versions_timetable_id_fkey FOREIGN KEY (timetable_id) REFERENCES public.timetables(id) ON DELETE CASCADE;


--
-- Name: timetables timetables_academic_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_academic_session_id_fkey FOREIGN KEY (academic_session_id) REFERENCES public.academic_sessions(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timetables timetables_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: timetables timetables_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetables
    ADD CONSTRAINT timetables_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.terms(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structures(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_student_bill_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_student_bill_id_fkey FOREIGN KEY (student_bill_id) REFERENCES public.student_bills(id) ON DELETE RESTRICT;


--
-- Name: transaction_items transaction_items_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transaction_items
    ADD CONSTRAINT transaction_items_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.transactions(id) ON DELETE RESTRICT;


--
-- Name: transactions transactions_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: transactions transactions_paid_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_paid_by_fkey FOREIGN KEY (paid_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: transactions transactions_student_profile_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transactions
    ADD CONSTRAINT transactions_student_profile_id_fkey FOREIGN KEY (student_profile_id) REFERENCES public.student_profiles(id) ON DELETE RESTRICT;


--
-- Name: users users_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: venues venues_branch_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES public.branches(id) ON DELETE RESTRICT;


--
-- Name: venues venues_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venues
    ADD CONSTRAINT venues_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- PostgreSQL database dump complete
--

\unrestrict OamnP5q066i8S6M8hrVgzRiPkx80AbUXsLhm6muhWDg5bhw0Xv0bivihHDBugks

