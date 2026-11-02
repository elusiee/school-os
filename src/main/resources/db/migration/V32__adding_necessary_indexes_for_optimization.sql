-- V__optimize_result_aggregation_indexes.sql
-- Replace V__ with your next available Flyway version.

-- 1. Find students in a specific section and tenant/branch scope.
CREATE INDEX IF NOT EXISTS idx_students_section_branch_org
    ON student_profiles (
    current_class_section_id,
    branch_id,
    organization_id
    );

-- 2. Load results for a section and term in ranking order.
CREATE INDEX IF NOT EXISTS idx_term_results_section_term_average
    ON term_results (
    class_section_id,
    term_id,
    average_score DESC
    );

-- 3. Find assessment configurations belonging to a branch.
CREATE INDEX IF NOT EXISTS idx_assessment_configs_branch
    ON assessment_configs (branch_id);

-- 4. Fetch scores for a class section and its students.
CREATE INDEX IF NOT EXISTS idx_student_scores_section_student
    ON student_scores (
    class_section_id,
    student_profile_id
    );