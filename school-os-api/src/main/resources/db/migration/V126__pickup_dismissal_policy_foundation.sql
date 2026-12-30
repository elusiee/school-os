CREATE FUNCTION gate_policy_date_is_valid(value TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    year_value INTEGER;
    month_value INTEGER;
    day_value INTEGER;
BEGIN
    IF value IS NULL OR value !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' THEN
        RETURN FALSE;
    END IF;
    year_value := substring(value FROM 1 FOR 4)::INTEGER;
    month_value := substring(value FROM 6 FOR 2)::INTEGER;
    day_value := substring(value FROM 9 FOR 2)::INTEGER;
    PERFORM make_date(year_value, month_value, day_value);
    RETURN TRUE;
EXCEPTION WHEN others THEN
    RETURN FALSE;
END;
$$;

CREATE FUNCTION gate_policy_time_is_valid(value TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    hour_value INTEGER;
    minute_value INTEGER;
BEGIN
    IF value IS NULL OR value !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' THEN
        RETURN FALSE;
    END IF;
    hour_value := substring(value FROM 1 FOR 2)::INTEGER;
    minute_value := substring(value FROM 4 FOR 2)::INTEGER;
    RETURN hour_value BETWEEN 0 AND 23 AND minute_value BETWEEN 0 AND 59;
END;
$$;

CREATE FUNCTION gate_policy_expression_node_count(node JSONB, depth INTEGER)
RETURNS INTEGER
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    child_count INTEGER;
    total_count INTEGER := 1;
    child JSONB;
    element TEXT;
    weekday_count INTEGER;
BEGIN
    IF depth > 6 OR jsonb_typeof(node) <> 'object' THEN
        RETURN -1;
    END IF;

    IF node ? 'op' THEN
        IF (node - 'op' - 'children') <> '{}'::JSONB
            OR NOT (node ? 'children')
            OR (node->>'op') NOT IN ('AND', 'OR')
            OR jsonb_typeof(node->'children') <> 'array' THEN
            RETURN -1;
        END IF;
        child_count := jsonb_array_length(node->'children');
        IF child_count < 1 OR child_count > 32 THEN
            RETURN -1;
        END IF;
        FOR child IN SELECT * FROM jsonb_array_elements(node->'children') LOOP
            weekday_count := gate_policy_expression_node_count(child, depth + 1);
            IF weekday_count < 0 THEN
                RETURN -1;
            END IF;
            total_count := total_count + weekday_count;
            IF total_count > 128 THEN
                RETURN -1;
            END IF;
        END LOOP;
        RETURN total_count;
    END IF;

    IF NOT (node ? 'type') THEN
        RETURN -1;
    END IF;

    IF node->>'type' = 'WEEKDAY' THEN
        IF (node - 'type' - 'values') <> '{}'::JSONB
            OR NOT (node ? 'values')
            OR jsonb_typeof(node->'values') <> 'array' THEN
            RETURN -1;
        END IF;
        weekday_count := jsonb_array_length(node->'values');
        IF weekday_count < 1 OR weekday_count > 7 THEN
            RETURN -1;
        END IF;
        IF (SELECT count(DISTINCT value)
            FROM jsonb_array_elements_text(node->'values') AS value) <> weekday_count THEN
            RETURN -1;
        END IF;
        FOR element IN SELECT value FROM jsonb_array_elements_text(node->'values') AS value LOOP
            IF element !~ '^[1-7]$'
                OR NOT (node->'values' @> to_jsonb(element::INTEGER)) THEN
                RETURN -1;
            END IF;
        END LOOP;
        RETURN 1;
    END IF;

    IF node->>'type' = 'SPECIFIC_DATE' THEN
        IF (node - 'type' - 'date') <> '{}'::JSONB
            OR NOT (node ? 'date')
            OR NOT gate_policy_date_is_valid(node->>'date') THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;

    IF node->>'type' = 'DATE_RANGE' THEN
        IF (node - 'type' - 'start' - 'end') <> '{}'::JSONB
            OR NOT (node ? 'start') OR NOT (node ? 'end')
            OR NOT gate_policy_date_is_valid(node->>'start')
            OR NOT gate_policy_date_is_valid(node->>'end')
            OR (node->>'start') > (node->>'end') THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;

    IF node->>'type' = 'TIME_RANGE' THEN
        IF (node - 'type' - 'start' - 'end') <> '{}'::JSONB
            OR NOT (node ? 'start') OR NOT (node ? 'end')
            OR NOT gate_policy_time_is_valid(node->>'start')
            OR NOT gate_policy_time_is_valid(node->>'end') THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;

    RETURN -1;
END;
$$;

CREATE FUNCTION gate_policy_expression_is_valid(expression JSONB)
RETURNS BOOLEAN
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    node_count INTEGER;
BEGIN
    IF jsonb_typeof(expression) <> 'object'
        OR (expression - 'schemaVersion' - 'root') <> '{}'::JSONB
        OR NOT (expression ? 'schemaVersion')
        OR NOT (expression ? 'root')
        OR (expression->>'schemaVersion') <> '1' THEN
        RETURN FALSE;
    END IF;
    node_count := gate_policy_expression_node_count(expression->'root', 1);
    RETURN node_count > 0;
END;
$$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_student_profiles_org_id
    ON student_profiles (organization_id, id);

CREATE TABLE gate_policy_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    branch_id UUID,
    category VARCHAR(24) NOT NULL,
    authority_source VARCHAR(12) NOT NULL,
    parent_user_id UUID,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    effective_start_date DATE,
    effective_end_date DATE,
    expression_schema_version SMALLINT NOT NULL DEFAULT 1,
    expression JSONB NOT NULL,
    reason TEXT,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_gate_policy_rule_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_gate_policy_rule_org
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_rule_branch
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_rule_parent
        FOREIGN KEY (organization_id, parent_user_id)
        REFERENCES users(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_rule_created_by
        FOREIGN KEY (organization_id, created_by)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT fk_gate_policy_rule_updated_by
        FOREIGN KEY (organization_id, updated_by)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT chk_gate_policy_rule_category
        CHECK (category IN ('PICKUP_REQUIREMENT', 'DISMISSAL_RESTRICTION')),
    CONSTRAINT chk_gate_policy_rule_authority
        CHECK (authority_source IN ('SCHOOL', 'PARENT')),
    CONSTRAINT chk_gate_policy_rule_status
        CHECK (status IN ('DRAFT', 'ACTIVE', 'SCHEDULED', 'DISABLED', 'EXPIRED')),
    CONSTRAINT chk_gate_policy_rule_parent_source
        CHECK (
            (authority_source = 'PARENT'
                AND parent_user_id IS NOT NULL
                AND category = 'PICKUP_REQUIREMENT')
            OR (authority_source = 'SCHOOL' AND parent_user_id IS NULL)
        ),
    CONSTRAINT chk_gate_policy_rule_dates
        CHECK (
            effective_start_date IS NULL
            OR effective_end_date IS NULL
            OR effective_start_date <= effective_end_date
        ),
    CONSTRAINT chk_gate_policy_rule_expression_schema
        CHECK (expression_schema_version = 1),
    CONSTRAINT chk_gate_policy_rule_expression_object
        CHECK (
            jsonb_typeof(expression) = 'object'
            AND gate_policy_expression_is_valid(expression)
        )
);

CREATE INDEX idx_gate_policy_rules_scope
    ON gate_policy_rules (organization_id, branch_id, category, authority_source, status);
CREATE INDEX idx_gate_policy_rules_parent
    ON gate_policy_rules (organization_id, parent_user_id, status);
CREATE INDEX idx_gate_policy_rules_effective
    ON gate_policy_rules (organization_id, status, effective_start_date, effective_end_date);

CREATE TABLE gate_policy_rule_targets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    rule_id UUID NOT NULL,
    target_type VARCHAR(16) NOT NULL,
    target_id UUID,
    minimum_age SMALLINT,
    maximum_age SMALLINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_gate_policy_rule_target UNIQUE (rule_id, target_type, target_id),
    CONSTRAINT fk_gate_policy_rule_target_rule
        FOREIGN KEY (organization_id, rule_id)
        REFERENCES gate_policy_rules(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_gate_policy_rule_target_type
        CHECK (target_type IN ('WHOLE_SCHOOL', 'BRANCH', 'CLASS', 'SECTION', 'STUDENT', 'GUARDIAN', 'AGE_RANGE')),
    CONSTRAINT chk_gate_policy_rule_target_shape
        CHECK (
            (target_type = 'WHOLE_SCHOOL' AND target_id IS NULL
                AND minimum_age IS NULL AND maximum_age IS NULL)
            OR (target_type IN ('BRANCH', 'CLASS', 'SECTION', 'STUDENT', 'GUARDIAN')
                AND target_id IS NOT NULL
                AND minimum_age IS NULL AND maximum_age IS NULL)
            OR (target_type = 'AGE_RANGE' AND target_id IS NULL
                AND (minimum_age IS NOT NULL OR maximum_age IS NOT NULL)
                AND (minimum_age IS NULL OR minimum_age BETWEEN 0 AND 120)
                AND (maximum_age IS NULL OR maximum_age BETWEEN 0 AND 120)
                AND (minimum_age IS NULL OR maximum_age IS NULL OR minimum_age <= maximum_age))
        )
);

CREATE INDEX idx_gate_policy_rule_targets_rule
    ON gate_policy_rule_targets (organization_id, rule_id, target_type);
CREATE INDEX idx_gate_policy_rule_targets_target
    ON gate_policy_rule_targets (organization_id, target_type, target_id);
CREATE UNIQUE INDEX uq_gate_policy_rule_whole_school
    ON gate_policy_rule_targets (rule_id)
    WHERE target_type = 'WHOLE_SCHOOL';
CREATE UNIQUE INDEX uq_gate_policy_rule_age_range
    ON gate_policy_rule_targets (rule_id)
    WHERE target_type = 'AGE_RANGE';

CREATE TABLE gate_policy_rule_students (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    rule_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    snapshot_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_gate_policy_rule_student UNIQUE (rule_id, student_profile_id),
    CONSTRAINT fk_gate_policy_rule_student_rule
        FOREIGN KEY (organization_id, rule_id)
        REFERENCES gate_policy_rules(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_gate_policy_rule_student_profile
        FOREIGN KEY (organization_id, student_profile_id)
        REFERENCES student_profiles(organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_gate_policy_rule_students_student
    ON gate_policy_rule_students (organization_id, student_profile_id, rule_id);

CREATE TABLE gate_policy_rule_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    rule_id UUID NOT NULL,
    action VARCHAR(24) NOT NULL,
    actor_user_id UUID,
    reason TEXT,
    before_state JSONB,
    after_state JSONB NOT NULL DEFAULT '{}'::JSONB,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gate_policy_rule_history_rule
        FOREIGN KEY (organization_id, rule_id)
        REFERENCES gate_policy_rules(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_rule_history_actor
        FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT chk_gate_policy_rule_history_action
        CHECK (action IN (
            'CREATED',
            'UPDATED',
            'ACTIVATED',
            'SCHEDULED',
            'DISABLED',
            'EXPIRED',
            'DELETED',
            'RECONCILED'
        )),
    CONSTRAINT chk_gate_policy_rule_history_state
        CHECK (
            jsonb_typeof(before_state) IS NULL
            OR jsonb_typeof(before_state) = 'object'
        ),
    CONSTRAINT chk_gate_policy_rule_history_after
        CHECK (jsonb_typeof(after_state) = 'object')
);

CREATE INDEX idx_gate_policy_rule_history_rule
    ON gate_policy_rule_history (organization_id, rule_id, recorded_at DESC);

CREATE TABLE gate_parent_relationship_reconciliation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL,
    resolved_parent_user_id UUID,
    resolved_by UUID,
    resolved_at TIMESTAMPTZ,
    resolution_reason TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_gate_parent_relationship_reconciliation_org_id
        UNIQUE (organization_id, id),
    CONSTRAINT uq_gate_parent_relationship_reconciliation_student
        UNIQUE (organization_id, student_profile_id),
    CONSTRAINT fk_gate_parent_reconciliation_org
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_parent_reconciliation_student
        FOREIGN KEY (organization_id, student_profile_id)
        REFERENCES student_profiles(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_parent_reconciliation_parent
        FOREIGN KEY (organization_id, resolved_parent_user_id)
        REFERENCES users(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_parent_reconciliation_resolver
        FOREIGN KEY (organization_id, resolved_by)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT chk_gate_parent_relationship_status
        CHECK (status IN (
            'ZERO_PARENT_LINK',
            'MULTIPLE_PARENT_LINKS',
            'RESOLVED',
            'NOT_REQUIRED'
        )),
    CONSTRAINT chk_gate_parent_relationship_resolution
        CHECK (
            (status = 'RESOLVED'
                AND resolved_parent_user_id IS NOT NULL
                AND resolved_by IS NOT NULL
                AND resolved_at IS NOT NULL
                AND COALESCE(length(btrim(resolution_reason)), 0) > 0)
            OR (status <> 'RESOLVED'
                AND resolved_parent_user_id IS NULL
                AND resolved_by IS NULL
                AND resolved_at IS NULL
                AND resolution_reason IS NULL)
        )
);

CREATE INDEX idx_gate_parent_relationship_status
    ON gate_parent_relationship_reconciliation (organization_id, status, student_profile_id);

CREATE TABLE gate_parent_relationship_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    reconciliation_id UUID NOT NULL,
    action VARCHAR(24) NOT NULL,
    actor_user_id UUID,
    reason TEXT,
    before_state JSONB,
    after_state JSONB NOT NULL DEFAULT '{}'::JSONB,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gate_parent_relationship_history_reconciliation
        FOREIGN KEY (organization_id, reconciliation_id)
        REFERENCES gate_parent_relationship_reconciliation(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_parent_relationship_history_actor
        FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT chk_gate_parent_relationship_history_action
        CHECK (action IN ('FLAGGED', 'RESOLVED', 'REOPENED')),
    CONSTRAINT chk_gate_parent_relationship_history_state
        CHECK (
            jsonb_typeof(after_state) = 'object'
            AND (before_state IS NULL OR jsonb_typeof(before_state) = 'object')
        )
);

CREATE INDEX idx_gate_parent_relationship_history
    ON gate_parent_relationship_history (organization_id, reconciliation_id, recorded_at DESC);

CREATE TABLE gate_policy_bulk_operations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    operation_id UUID NOT NULL,
    parent_user_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL,
    payload_fingerprint VARCHAR(64) NOT NULL,
    student_ids JSONB NOT NULL DEFAULT '[]'::JSONB,
    failed_student_id UUID,
    failure_validation TEXT,
    result_rule_ids JSONB NOT NULL DEFAULT '[]'::JSONB,
    outcome_details JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT uq_gate_policy_bulk_operation
        UNIQUE (organization_id, operation_id),
    CONSTRAINT fk_gate_policy_bulk_operation_org
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_bulk_operation_parent
        FOREIGN KEY (organization_id, parent_user_id)
        REFERENCES users(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_bulk_failed_student
        FOREIGN KEY (organization_id, failed_student_id)
        REFERENCES student_profiles(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_gate_policy_bulk_operation_status
        CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_gate_policy_bulk_operation_fingerprint
        CHECK (payload_fingerprint ~ '^[0-9a-fA-F]{64}$'),
    CONSTRAINT chk_gate_policy_bulk_operation_arrays
        CHECK (
            jsonb_typeof(student_ids) = 'array'
            AND jsonb_typeof(result_rule_ids) = 'array'
            AND jsonb_typeof(outcome_details) = 'object'
        ),
    CONSTRAINT chk_gate_policy_bulk_operation_completion
        CHECK (
            (status = 'PROCESSING' AND completed_at IS NULL)
            OR (status = 'COMPLETED' AND completed_at IS NOT NULL
                AND failed_student_id IS NULL AND failure_validation IS NULL)
            OR (status = 'FAILED' AND completed_at IS NOT NULL)
        )
);

CREATE INDEX idx_gate_policy_bulk_operations_parent
    ON gate_policy_bulk_operations (organization_id, parent_user_id, created_at DESC);
CREATE INDEX idx_gate_policy_bulk_operations_status
    ON gate_policy_bulk_operations (organization_id, status, created_at DESC);

CREATE FUNCTION prevent_gate_policy_append_only_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Gate policy audit history is append-only';
END;
$$;

REVOKE UPDATE, DELETE, TRUNCATE ON gate_policy_rule_history FROM PUBLIC;
REVOKE UPDATE, DELETE, TRUNCATE ON gate_parent_relationship_history FROM PUBLIC;

CREATE FUNCTION validate_gate_policy_rule_target()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    rule_authority VARCHAR(12);
    rule_branch UUID;
BEGIN
    SELECT authority_source, branch_id
    INTO rule_authority, rule_branch
    FROM gate_policy_rules
    WHERE organization_id = NEW.organization_id
      AND id = NEW.rule_id;
    IF rule_authority IS NULL THEN
        RAISE EXCEPTION 'Policy rule not found';
    END IF;
    IF rule_authority = 'PARENT' THEN
        RAISE EXCEPTION 'Parent pickup rules use child snapshots, not school target rows';
    END IF;
    IF NEW.target_type = 'WHOLE_SCHOOL' THEN
        IF NEW.target_id IS NOT NULL THEN
            RAISE EXCEPTION 'Whole-school targets must not contain a target id';
        END IF;
    ELSIF NEW.target_type = 'BRANCH' THEN
        IF NOT EXISTS (
            SELECT 1 FROM branches b
            WHERE b.organization_id = NEW.organization_id AND b.id = NEW.target_id
        ) THEN
            RAISE EXCEPTION 'Branch target does not belong to the rule organization';
        END IF;
    ELSIF NEW.target_type = 'CLASS' THEN
        IF NOT EXISTS (
            SELECT 1 FROM classes c
            WHERE c.organization_id = NEW.organization_id AND c.id = NEW.target_id
        ) THEN
            RAISE EXCEPTION 'Class target does not belong to the rule organization';
        END IF;
    ELSIF NEW.target_type = 'SECTION' THEN
        IF NOT EXISTS (
            SELECT 1 FROM class_sections cs
            WHERE cs.organization_id = NEW.organization_id AND cs.id = NEW.target_id
              AND (rule_branch IS NULL OR cs.branch_id = rule_branch)
        ) THEN
            RAISE EXCEPTION 'Section target does not belong to the rule organization';
        END IF;
    ELSIF NEW.target_type = 'STUDENT' THEN
        IF NOT EXISTS (
            SELECT 1 FROM student_profiles sp
            WHERE sp.organization_id = NEW.organization_id AND sp.id = NEW.target_id
              AND (rule_branch IS NULL OR sp.branch_id = rule_branch)
        ) THEN
            RAISE EXCEPTION 'Student target does not belong to the rule organization';
        END IF;
    ELSIF NEW.target_type = 'GUARDIAN' THEN
        IF NOT EXISTS (
            SELECT 1 FROM users u
            WHERE u.organization_id = NEW.organization_id AND u.id = NEW.target_id
        ) THEN
            RAISE EXCEPTION 'Guardian target does not belong to the rule organization';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_validate_gate_policy_rule_target
    BEFORE INSERT OR UPDATE ON gate_policy_rule_targets
    FOR EACH ROW EXECUTE FUNCTION validate_gate_policy_rule_target();

CREATE FUNCTION validate_gate_policy_rule()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.branch_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM branches b
        WHERE b.organization_id = NEW.organization_id AND b.id = NEW.branch_id
    ) THEN
        RAISE EXCEPTION 'Policy rule branch does not belong to the rule organization';
    END IF;
    IF NEW.authority_source = 'PARENT' THEN
        IF NEW.parent_user_id IS NULL THEN
            RAISE EXCEPTION 'Parent pickup rule requires a parent account';
        END IF;
        IF NOT EXISTS (
            SELECT 1 FROM users u
            WHERE u.organization_id = NEW.organization_id AND u.id = NEW.parent_user_id
        ) THEN
            RAISE EXCEPTION 'Parent account does not belong to the policy organization';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_validate_gate_policy_rule
    BEFORE INSERT OR UPDATE ON gate_policy_rules
    FOR EACH ROW EXECUTE FUNCTION validate_gate_policy_rule();

CREATE FUNCTION validate_gate_policy_rule_student()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    rule_authority VARCHAR(12);
    rule_parent UUID;
    link_count INTEGER;
BEGIN
    SELECT authority_source, parent_user_id
    INTO rule_authority, rule_parent
    FROM gate_policy_rules
    WHERE organization_id = NEW.organization_id
      AND id = NEW.rule_id;
    IF rule_authority IS NULL THEN
        RAISE EXCEPTION 'Policy rule not found';
    END IF;
    IF rule_authority <> 'PARENT' THEN
        RAISE EXCEPTION 'Student snapshots are only valid for parent pickup rules';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM student_profiles sp
        WHERE sp.organization_id = NEW.organization_id AND sp.id = NEW.student_profile_id
    ) THEN
        RAISE EXCEPTION 'Student snapshot does not belong to the rule organization';
    END IF;
    SELECT count(*)
    INTO link_count
    FROM parent_student_maps psm
    WHERE psm.student_profile_id = NEW.student_profile_id;
    IF link_count <> 1 THEN
        RAISE EXCEPTION 'Parent preference snapshot requires exactly one linked parent account';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM parent_student_maps psm
        WHERE psm.student_profile_id = NEW.student_profile_id
          AND psm.parent_user_id = rule_parent
    ) THEN
        RAISE EXCEPTION 'Student snapshot is not linked to the rule parent account';
    END IF;
    IF EXISTS (
        SELECT 1 FROM gate_parent_relationship_reconciliation r
        WHERE r.organization_id = NEW.organization_id
          AND r.student_profile_id = NEW.student_profile_id
          AND r.status NOT IN ('RESOLVED', 'NOT_REQUIRED')
    ) THEN
        RAISE EXCEPTION 'Student snapshot requires resolved parent-student relationship';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_validate_gate_policy_rule_student
    BEFORE INSERT OR UPDATE ON gate_policy_rule_students
    FOR EACH ROW EXECUTE FUNCTION validate_gate_policy_rule_student();

CREATE FUNCTION validate_gate_parent_relationship_reconciliation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.status = 'RESOLVED' THEN
        IF NOT EXISTS (
            SELECT 1 FROM users u
            WHERE u.organization_id = NEW.organization_id
              AND u.id = NEW.resolved_parent_user_id
        ) THEN
            RAISE EXCEPTION 'Resolved parent account does not belong to the student organization';
        END IF;
        IF NOT EXISTS (
            SELECT 1 FROM parent_student_maps psm
            WHERE psm.student_profile_id = NEW.student_profile_id
              AND psm.parent_user_id = NEW.resolved_parent_user_id
        ) THEN
            RAISE EXCEPTION 'Resolved parent account is not linked to the student';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_validate_gate_parent_relationship_reconciliation
    BEFORE INSERT OR UPDATE ON gate_parent_relationship_reconciliation
    FOR EACH ROW EXECUTE FUNCTION validate_gate_parent_relationship_reconciliation();

CREATE TRIGGER trg_gate_policy_rule_history_append_only
    BEFORE UPDATE OR DELETE ON gate_policy_rule_history
    FOR EACH ROW EXECUTE FUNCTION prevent_gate_policy_append_only_mutation();

CREATE TRIGGER trg_gate_parent_relationship_history_append_only
    BEFORE UPDATE OR DELETE ON gate_parent_relationship_history
    FOR EACH ROW EXECUTE FUNCTION prevent_gate_policy_append_only_mutation();
