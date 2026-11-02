-- Enable UUID extension if using UUID PKs
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- =============================================================================
-- ENUMS
-- =============================================================================
CREATE TYPE subscription_tier_enum AS ENUM ('BASIC', 'PRO', 'ENTERPRISE');
CREATE TYPE user_role_enum AS ENUM ('TEACHER', 'ADMIN', 'PARENT', 'ACCOUNTANT');
CREATE TYPE term_status_enum AS ENUM ('ACTIVE', 'SOFT_LOCKED', 'ARCHIVED');
CREATE TYPE enrollment_status_enum AS ENUM ('ACTIVE', 'GRADUATED', 'WITHDRAWN', 'SUSPENDED');
CREATE TYPE parent_relationship_enum AS ENUM ('FATHER', 'MOTHER', 'GUARDIAN');
CREATE TYPE result_status_enum AS ENUM ('DRAFT', 'FINALIZED');
CREATE TYPE attendance_status_enum AS ENUM ('PRESENT', 'ABSENT', 'LATE', 'EXCUSED');
CREATE TYPE transaction_status_enum AS ENUM ('PENDING', 'SUCCESSFUL', 'FAILED', 'MANUALLY_VERIFIED');
CREATE TYPE payment_method_enum AS ENUM ('CARD', 'BANK_TRANSFER', 'CASH', 'USSD');

-- =============================================================================
-- 1. IDENTITY & ORGANIZATION DOMAIN
-- =============================================================================

CREATE TABLE organizations (
                               id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               name VARCHAR(255) NOT NULL,
                               slug VARCHAR(100) NOT NULL UNIQUE,
                               has_branches BOOLEAN NOT NULL DEFAULT FALSE,
                               default_branch_id UUID, -- Foreign key added via ALTER after branches table creation
                               branding_config JSONB,
                               subscription_tier subscription_tier_enum NOT NULL DEFAULT 'BASIC',
                               created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE branches (
                          id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                          organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                          name VARCHAR(255) NOT NULL,
                          is_default BOOLEAN NOT NULL DEFAULT FALSE,
                          address TEXT,
                          timezone VARCHAR(100) DEFAULT 'UTC',
                          created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Add foreign key constraint for default_branch_id in organizations
ALTER TABLE organizations
    ADD CONSTRAINT fk_organizations_default_branch
        FOREIGN KEY (default_branch_id) REFERENCES branches(id) ON DELETE SET NULL;

CREATE TABLE users (
                       id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                       organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                       email VARCHAR(255) NOT NULL,
                       password_hash VARCHAR(255) NOT NULL,
                       first_name VARCHAR(100) NOT NULL,
                       last_name VARCHAR(100) NOT NULL,
                       phone VARCHAR(50),
                       is_active BOOLEAN NOT NULL DEFAULT TRUE,
                       created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                       updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                       CONSTRAINT uq_users_org_email UNIQUE (organization_id, email)
);

CREATE TABLE user_branch_roles (
                                   id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                   user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
                                   branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                                   role user_role_enum NOT NULL,
                                   permissions JSONB,
                                   created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                   CONSTRAINT uq_user_branch_role UNIQUE (user_id, branch_id, role)
);

-- =============================================================================
-- 2. ACADEMIC STRUCTURE DOMAIN
-- =============================================================================

CREATE TABLE academic_sessions (
                                   id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                   organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                                   name VARCHAR(100) NOT NULL,
                                   start_date DATE NOT NULL,
                                   end_date DATE NOT NULL,
                                   is_current BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE terms (
                       id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                       academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
                       name VARCHAR(100) NOT NULL,
                       status term_status_enum NOT NULL DEFAULT 'ACTIVE',
                       start_date DATE NOT NULL,
                       end_date DATE NOT NULL,
                       sequence INT NOT NULL
);

CREATE TABLE classes (
                         id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                         organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                         name VARCHAR(100) NOT NULL,
                         sequence INT NOT NULL,
                         is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE class_sections (
                                id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                class_id UUID NOT NULL REFERENCES classes(id) ON DELETE RESTRICT,
                                branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                                academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
                                name VARCHAR(100) NOT NULL,
                                class_teacher_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                capacity INT,
                                is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE subjects (
                          id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                          organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                          name VARCHAR(150) NOT NULL,
                          code VARCHAR(50) NOT NULL,
                          is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE class_section_subjects (
                                        id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                        class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
                                        subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
                                        teacher_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                        CONSTRAINT uq_section_subject UNIQUE (class_section_id, subject_id)
);

-- =============================================================================
-- 3. STUDENT & PARENT DOMAIN
-- =============================================================================

CREATE TABLE student_profiles (
                                  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                  branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                                  user_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                  admission_number VARCHAR(100) NOT NULL,
                                  first_name VARCHAR(100) NOT NULL,
                                  last_name VARCHAR(100) NOT NULL,
                                  date_of_birth DATE NOT NULL,
                                  gender VARCHAR(20) NOT NULL,
                                  current_class_section_id UUID REFERENCES class_sections(id) ON DELETE SET NULL,
                                  enrollment_status enrollment_status_enum NOT NULL DEFAULT 'ACTIVE',
                                  admission_date DATE NOT NULL,
                                  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  CONSTRAINT uq_branch_admission UNIQUE (branch_id, admission_number)
);

CREATE TABLE student_enrollment_histories (
                                              id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                              student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                                              class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
                                              academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT
);

CREATE TABLE parent_student_maps (
                                     id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                     parent_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
                                     student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                                     relationship parent_relationship_enum NOT NULL,
                                     is_primary_contact BOOLEAN NOT NULL DEFAULT FALSE,
                                     CONSTRAINT uq_parent_student UNIQUE (parent_user_id, student_profile_id)
);

-- =============================================================================
-- 4. GRADING & ASSESSMENT DOMAIN
-- =============================================================================

CREATE TABLE assessment_configs (
                                    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                                    academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
                                    term_id UUID NOT NULL REFERENCES terms(id) ON DELETE RESTRICT,
                                    subject_id UUID REFERENCES subjects(id) ON DELETE RESTRICT,
                                    class_id UUID REFERENCES classes(id) ON DELETE RESTRICT,
                                    name VARCHAR(100) NOT NULL,
                                    weight_percentage DECIMAL(5,2) NOT NULL,
                                    max_score DECIMAL(5,2) NOT NULL,
                                    sequence INT NOT NULL,
                                    is_locked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE grade_scales (
                              id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                              name VARCHAR(100) NOT NULL,
                              min_score DECIMAL(5,2) NOT NULL,
                              max_score DECIMAL(5,2) NOT NULL,
                              grade_label VARCHAR(10) NOT NULL,
                              remark VARCHAR(100)
);

CREATE TABLE student_scores (
                                id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                                assessment_config_id UUID NOT NULL REFERENCES assessment_configs(id) ON DELETE RESTRICT,
                                class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
                                score_earned DECIMAL(5,2) NOT NULL,
                                recorded_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
                                recorded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                CONSTRAINT uq_student_assessment UNIQUE (student_profile_id, assessment_config_id)
);

CREATE TABLE term_results (
                              id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                              term_id UUID NOT NULL REFERENCES terms(id) ON DELETE RESTRICT,
                              class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
                              total_score DECIMAL(6,2) NOT NULL,
                              average_score DECIMAL(5,2) NOT NULL,
                              position INT,
                              gpa DECIMAL(4,2),
                              teacher_remark TEXT,
                              principal_remark TEXT,
                              grade_scale_id UUID REFERENCES grade_scales(id) ON DELETE RESTRICT,
                              status result_status_enum NOT NULL DEFAULT 'DRAFT',
                              generated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              CONSTRAINT uq_student_term_result UNIQUE (student_profile_id, term_id)
);

-- =============================================================================
-- 5. OPERATIONS & FINANCE DOMAIN
-- =============================================================================

CREATE TABLE attendance_records (
                                    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                                    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
                                    subject_id UUID REFERENCES subjects(id) ON DELETE RESTRICT,
                                    date DATE NOT NULL,
                                    status attendance_status_enum NOT NULL,
                                    recorded_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT
);

-- Partial index to handle unique constraints with nullable subject_id
CREATE UNIQUE INDEX uq_attendance_daily
    ON attendance_records(student_profile_id, date)
    WHERE subject_id IS NULL;

CREATE UNIQUE INDEX uq_attendance_subject
    ON attendance_records(student_profile_id, date, subject_id)
    WHERE subject_id IS NOT NULL;

CREATE TABLE fee_structures (
                                id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                                academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
                                term_id UUID REFERENCES terms(id) ON DELETE RESTRICT,
                                class_id UUID REFERENCES classes(id) ON DELETE RESTRICT,
                                name VARCHAR(150) NOT NULL,
                                amount DECIMAL(10,2) NOT NULL,
                                is_mandatory BOOLEAN NOT NULL DEFAULT TRUE,
                                is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE transactions (
                              id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
                              student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                              amount DECIMAL(10,2) NOT NULL,
                              status transaction_status_enum NOT NULL DEFAULT 'PENDING',
                              payment_method payment_method_enum NOT NULL,
                              payment_reference VARCHAR(100) NOT NULL UNIQUE,
                              receipt_url TEXT,
                              paid_by UUID REFERENCES users(id) ON DELETE SET NULL,
                              created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              verified_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE transaction_items (
                                   id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                   transaction_id UUID NOT NULL REFERENCES transactions(id) ON DELETE RESTRICT,
                                   fee_structure_id UUID NOT NULL REFERENCES fee_structures(id) ON DELETE RESTRICT,
                                   amount_allocated DECIMAL(10,2) NOT NULL
);

-- =============================================================================
-- INDEXES FOR QUERY OPTIMIZATION & MULTI-TENANT ISOLATION
-- =============================================================================

CREATE INDEX idx_users_org ON users(organization_id);
CREATE INDEX idx_branches_org ON branches(organization_id);
CREATE INDEX idx_class_sections_branch ON class_sections(branch_id);
CREATE INDEX idx_student_profiles_branch ON student_profiles(branch_id);
CREATE INDEX idx_student_scores_student ON student_scores(student_profile_id);
CREATE INDEX idx_student_scores_config ON student_scores(assessment_config_id);
CREATE INDEX idx_term_results_student ON term_results(student_profile_id);
CREATE INDEX idx_transactions_branch ON transactions(branch_id);
CREATE INDEX idx_transactions_student ON transactions(student_profile_id);