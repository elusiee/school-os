package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentCandidateCodeMigrationContractTest {

    @Test
    void migrationDefaultsPolicyAndPreservesOutstandingLegacyCodes() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V117__assessment_candidate_access_code_policy.sql"));

        assertThat(migration)
                .contains("DEFAULT 'ALPHANUMERIC'",
                        "ADD COLUMN access_code_format VARCHAR(16)",
                        "CHECK (access_code_format IS NULL OR access_code_format IN ('ALPHANUMERIC', 'NUMERIC'))",
                        "access_code_format IS NULL OR access_code_hash IS NOT NULL",
                        "WHERE status = 'CREDENTIAL_ISSUED' AND access_code_hash IS NOT NULL")
                .doesNotContain("DROP COLUMN access_code_hash", "DELETE FROM assessment_device_leases");
    }

    @Test
    void lengthMigrationDefaultsNewPoliciesAndKeepsExistingIssuedCodesOnSixCharacters() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V120__assessment_candidate_access_code_length.sql"));

        assertThat(migration)
                .contains("candidate_access_code_length INTEGER NOT NULL DEFAULT 6",
                        "CHECK (candidate_access_code_length BETWEEN 6 AND 12)",
                        "access_code_length INTEGER",
                        "CHECK (access_code_length IS NULL OR access_code_length BETWEEN 6 AND 12)");
    }
}
