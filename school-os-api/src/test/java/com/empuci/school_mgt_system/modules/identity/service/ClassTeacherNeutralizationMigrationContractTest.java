package com.empuci.school_mgt_system.modules.identity.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ClassTeacherNeutralizationMigrationContractTest {

    @Test
    void migrationClearsOnlyPermissionsForTheBuiltInClassTeacherRole() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V100__neutralize_legacy_class_teacher_role.sql"));

        assertThat(migration)
                .contains("DELETE FROM role_permissions", "r.is_system_role = TRUE", "r.name = 'CLASS_TEACHER'")
                .doesNotContain("DELETE FROM roles", "DELETE FROM user_role_assignments",
                        "DELETE FROM assignment_resource_scopes");
    }
}
