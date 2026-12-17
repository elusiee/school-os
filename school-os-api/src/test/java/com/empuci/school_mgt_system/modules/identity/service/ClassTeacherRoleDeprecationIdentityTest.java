package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClassTeacherRoleDeprecationIdentityTest {

    @Test
    void deprecatesOnlyTheBuiltInClassTeacherRole() {
        assertThat(UserService.isDeprecatedClassTeacherRole(Role.builder()
                .name("CLASS_TEACHER")
                .systemRole(true)
                .build())).isTrue();
        assertThat(UserService.isDeprecatedClassTeacherRole(Role.builder()
                .name("CLASS_TEACHER")
                .systemRole(false)
                .build())).isFalse();
        assertThat(UserService.isDeprecatedClassTeacherRole(Role.builder()
                .name("TEACHER")
                .systemRole(true)
                .build())).isFalse();
    }
}
