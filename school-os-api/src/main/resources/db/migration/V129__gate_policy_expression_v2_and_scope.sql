ALTER TABLE gate_policy_rules
    ADD COLUMN scope VARCHAR(16);

UPDATE gate_policy_rules
SET scope = CASE
    WHEN authority_source = 'PARENT' THEN 'WHOLE_SCHOOL'
    WHEN EXISTS (
        SELECT 1 FROM gate_policy_rule_targets t
        WHERE t.rule_id = gate_policy_rules.id
          AND t.target_type = 'WHOLE_SCHOOL'
    ) THEN 'WHOLE_SCHOOL'
    ELSE 'BRANCH'
END
WHERE scope IS NULL;

UPDATE gate_policy_rules
SET branch_id = NULL
WHERE scope = 'WHOLE_SCHOOL';

ALTER TABLE gate_policy_rules
    ALTER COLUMN scope SET NOT NULL,
    ADD CONSTRAINT chk_gate_policy_rule_scope
        CHECK (scope IN ('WHOLE_SCHOOL', 'BRANCH')),
    ADD CONSTRAINT chk_gate_policy_rule_scope_branch
        CHECK (
            (scope = 'WHOLE_SCHOOL' AND branch_id IS NULL)
            OR (scope = 'BRANCH')
        );

CREATE INDEX idx_gate_policy_rules_scope_v2
    ON gate_policy_rules (organization_id, scope, branch_id, category, status);

CREATE OR REPLACE FUNCTION gate_policy_expression_v2_is_valid(expression JSONB)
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
        OR (expression->>'schemaVersion') NOT IN ('1', '2') THEN
        RETURN FALSE;
    END IF;
    node_count := gate_policy_expression_node_count(expression->'root', 1);
    IF node_count <= 0 THEN
        RETURN FALSE;
    END IF;
    IF (expression->>'schemaVersion') = '1' THEN
        RETURN gate_policy_expression_is_valid(expression);
    END IF;
    RETURN TRUE;
END;
$$;

ALTER TABLE gate_policy_rules
    DROP CONSTRAINT IF EXISTS chk_gate_policy_rule_expression_object,
    ADD CONSTRAINT chk_gate_policy_rule_expression_object
        CHECK (
            jsonb_typeof(expression) = 'object'
            AND gate_policy_expression_v2_is_valid(expression)
        );

CREATE OR REPLACE FUNCTION gate_policy_expression_node_count(node JSONB, depth INTEGER)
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
    IF node->>'type' = 'WHOLE_SCHOOL' THEN
        IF (node - 'type') <> '{}'::JSONB THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;
    IF node->>'type' IN ('BRANCH','CLASS','SECTION','STUDENT','GUARDIAN') THEN
        IF (node - 'type' - 'id') <> '{}'::JSONB
            OR NOT (node ? 'id')
            OR node->>'id' !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$' THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;
    IF node->>'type' = 'AGE_RANGE' THEN
        IF (node - 'type' - 'min' - 'max') <> '{}'::JSONB
            OR ((NOT (node ? 'min')) AND (NOT (node ? 'max'))) THEN
            RETURN -1;
        END IF;
        IF (node ? 'min')
            AND (node->>'min' !~ '^[0-9]+$'
                 OR (node->>'min')::INTEGER NOT BETWEEN 0 AND 120) THEN
            RETURN -1;
        END IF;
        IF (node ? 'max')
            AND (node->>'max' !~ '^[0-9]+$'
                 OR (node->>'max')::INTEGER NOT BETWEEN 0 AND 120) THEN
            RETURN -1;
        END IF;
        IF (node ? 'min') AND (node ? 'max')
            AND (node->>'min')::INTEGER > (node->>'max')::INTEGER THEN
            RETURN -1;
        END IF;
        RETURN 1;
    END IF;
    IF node->>'type' = 'WEEKDAY' THEN
        IF (node - 'type' - 'values') <> '{}'::JSONB
            OR NOT (node ? 'values')
            OR jsonb_typeof(node->'values') <> 'array' THEN
            RETURN -1;
        END IF;
        weekday_count := jsonb_array_length(node->'values');
        IF weekday_count < 1 OR weekday_count > 7
            OR (SELECT count(DISTINCT value)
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
