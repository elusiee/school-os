package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentAttemptModeMigrationContractTest {

    @Test
    void migrationAddsNullableModeWithoutGuessingForExistingRedeemedAssignments() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V118__persist_assessment_attempt_mode_on_lease.sql"));

        assertThat(migration)
                .contains("ADD COLUMN practice_mode BOOLEAN")
                .doesNotContain("DEFAULT", "UPDATE assessment_device_leases", "DELETE FROM");
    }
}
