package com.empuci.school_mgt_system.modules.identity.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class TeacherPermissionProfileContractTest {

    private static final Pattern PROFILE_CODES = Pattern.compile(
            "INSERT INTO teacher_permission_profile\\s*\\(code\\)\\s*VALUES(?s)(.*?);");
    private static final Pattern SQL_CODE = Pattern.compile("'([A-Z][A-Z0-9_]*)'");

    @Test
    void migrationNormalizesOnlyTheBuiltinTeacherRoleToTheCanonicalProfile() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V99__normalize_teacher_permission_profile.sql"));
        Matcher profile = PROFILE_CODES.matcher(migration);

        assertThat(profile.find()).as("migration must declare its canonical permission set").isTrue();
        Matcher codes = SQL_CODE.matcher(profile.group(1));
        Set<String> migrationPermissions = codes.results()
                .map(match -> match.group(1))
                .collect(Collectors.toSet());

        assertThat(migrationPermissions)
                .hasSize(30)
                .isEqualTo(RoleProvisioningService.TEACHER_CANONICAL_PERMISSIONS);
        assertThat(migration)
                .contains("r.is_system_role = TRUE", "r.name = 'TEACHER'",
                        "DELETE FROM role_permissions", "INSERT INTO role_permissions");
    }
}
