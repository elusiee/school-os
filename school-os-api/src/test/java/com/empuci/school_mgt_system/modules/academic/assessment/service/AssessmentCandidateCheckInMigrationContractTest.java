package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentCandidateCheckInMigrationContractTest {

    @Test
    void storesOnlyImmutableCardVerificationMetadataForAnAllocatedCandidate() throws IOException {
        String migration = readMigration().toLowerCase();

        assertThat(migration)
                .contains("create table assessment_candidate_check_ins")
                .contains("candidate_id uuid primary key")
                .contains("references assessment_candidates(id) on delete restrict")
                .contains("checked_in_by uuid not null")
                .contains("references users(id) on delete restrict")
                .contains("student_id_card_version integer not null")
                .contains("check (student_id_card_version > 0)")
                .contains("before update or delete on assessment_candidate_check_ins")
                .doesNotContain("token", "drop table", "truncate", "delete from");
    }

    private String readMigration() throws IOException {
        try (InputStream stream = getClass().getResourceAsStream(
                "/db/migration/V103__assessment_candidate_check_in.sql")) {
            if (stream == null) {
                throw new IOException("Assessment candidate check-in migration was not found.");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
