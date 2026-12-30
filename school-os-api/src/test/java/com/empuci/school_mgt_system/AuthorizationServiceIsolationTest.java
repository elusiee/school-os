package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorizationServiceIsolationTest {

    private final UserRoleAssignmentRepository assignmentRepository = mock(UserRoleAssignmentRepository.class);
    private final AssignmentResourceScopeRepository scopeRepository = mock(AssignmentResourceScopeRepository.class);
    private final ClassSectionRepository classSectionRepository = mock(ClassSectionRepository.class);
    private final StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
    private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
    private final AuthorizationService authorizationService =
            new AuthorizationService(
                    assignmentRepository, scopeRepository, classSectionRepository,
                    studentProfileRepository, permissionRepository);

    @Test
    void doesNotExposeSchoolAResourceWhenTheRequestIsScopedToSchoolB() {
        UUID userId = UUID.randomUUID();
        UUID schoolA = UUID.randomUUID();
        UUID schoolB = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        UUID sectionA = UUID.randomUUID();

        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, schoolA, "STUDENT_VIEW"))
                .thenReturn(false);
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, schoolB, "STUDENT_VIEW"))
                .thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, schoolA, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of(sectionA));
        when(scopeRepository.findAccessibleResourceIds(userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of());

        var schoolAAccess = authorizationService.getAccessibleResourceIds(
                userId, schoolA, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION);
        var schoolBAccess = authorizationService.getAccessibleResourceIds(
                userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION);

        assertThat(schoolAAccess.unrestricted()).isFalse();
        assertThat(schoolAAccess.resourceIds()).containsExactly(sectionA);
        assertThat(schoolBAccess.unrestricted()).isFalse();
        assertThat(schoolBAccess.resourceIds()).isEmpty();
        assertThat(authorizationService.hasResourceAccess(
                userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionA
        )).isFalse();
    }

    @Test
    void classroomPermissionFailsClosedWhenNoScopeRowsExist() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionA = UUID.randomUUID();

        // No org-wide unrestricted assignment; no explicit resource scopes.
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "STUDENT_VIEW"))
                .thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of());

        var access = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION);

        assertThat(access.unrestricted()).isFalse();
        assertThat(access.resourceIds()).isEmpty();
        assertThat(authorizationService.hasResourceAccess(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionA
        )).isFalse();
    }

    @Test
    void classroomPermissionGrantsOnlyExplicitlyScopedResources() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionA = UUID.randomUUID();
        UUID sectionB = UUID.randomUUID();

        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "STUDENT_VIEW"))
                .thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of(sectionA));

        var access = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION);

        assertThat(access.unrestricted()).isFalse();
        assertThat(access.resourceIds()).containsExactly(sectionA);
        assertThat(authorizationService.hasResourceAccess(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionA
        )).isTrue();
        assertThat(authorizationService.hasResourceAccess(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionB
        )).isFalse();
    }

    @Test
    void organizationScopedAdminRemainsUnrestrictedForClassroomPermission() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionA = UUID.randomUUID();

        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "STUDENT_VIEW"))
                .thenReturn(true);

        var access = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION);

        assertThat(access.unrestricted()).isTrue();
        assertThat(authorizationService.hasResourceAccess(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionA
        )).isTrue();
    }

    @Test
    void branchScopedAdminRemainsUnrestrictedForNonClassroomPermission() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();

        when(assignmentRepository.hasUnrestrictedAccess(userId, orgId, branchId, "USER_CREATE"))
                .thenReturn(true);

        var access = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, "USER_CREATE", ResourceType.CLASS_SECTION);

        assertThat(access.unrestricted()).isTrue();
    }

    @Test
    void appointmentOnlyUserGetsApprovedTwentyPermissionsForAppointedSection() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();

        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        com.empuci.school_mgt_system.modules.organization.entity.Organization org = mock(com.empuci.school_mgt_system.modules.organization.entity.Organization.class);
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch = mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class);
        com.empuci.school_mgt_system.modules.academic.entity.Classes cls = mock(com.empuci.school_mgt_system.modules.academic.entity.Classes.class);
        com.empuci.school_mgt_system.modules.identity.entity.User teacher = mock(com.empuci.school_mgt_system.modules.identity.entity.User.class);
        when(org.getId()).thenReturn(orgId);
        when(branch.getId()).thenReturn(branchId);
        when(cls.getId()).thenReturn(classId);
        when(teacher.getId()).thenReturn(userId);
        when(section.getId()).thenReturn(sectionId);
        when(section.getName()).thenReturn("JSS 1A");
        when(section.getIsActive()).thenReturn(true);
        when(section.getOrganization()).thenReturn(org);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClassTeacher()).thenReturn(teacher);
        when(section.getClasses()).thenReturn(cls);

        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgId)).thenReturn(List.of(section));
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "STUDENT_VIEW")).thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION)).thenReturn(List.of());

        var auth = authorizationService.getAuthorization(userId, orgId);
        assertThat(auth.appointmentAccess()).hasSize(1);
        assertThat(auth.appointmentAccess().get(0).source()).isEqualTo("CLASS_TEACHER_APPOINTMENT");
        assertThat(auth.appointmentAccess().get(0).classSectionId()).isEqualTo(sectionId);
        assertThat(auth.appointmentAccess().get(0).permissions()).containsExactly(
                "DASHBOARD_VIEW","CLASS_VIEW","CLASS_SECTION_VIEW","STUDENT_VIEW","ATTENDANCE_VIEW","ATTENDANCE_MARK","ATTENDANCE_UPDATE",
                "ASSESSMENT_VIEW","ASSESSMENT_SCHEDULE_VIEW","SCORE_VIEW","RESULT_VIEW","ASSIGNMENT_VIEW","ASSIGNMENT_TRACK","TIMETABLE_VIEW",
                "REPORT_CARD_TEMPLATE_VIEW","REPORT_CARD_CUSTOM_DATA_ENTRY","ANNOUNCEMENT_VIEW","MESSAGE_VIEW","MESSAGE_SEND","NOTIFICATION_VIEW");

        // appointment-only user can access appointed section
        assertThat(authorizationService.hasPermission(userId, orgId, branchId, "ATTENDANCE_MARK")).isTrue();
        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionId)).isTrue();
        // but not another section
        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION, UUID.randomUUID())).isFalse();
        // and not an excluded permission
        assertThat(authorizationService.hasPermission(userId, orgId, branchId, "SCORE_CREATE")).isFalse();
        assertThat(authorizationService.hasPermission(userId, orgId, branchId, "ASSIGNMENT_CREATE")).isFalse();
    }

    @Test
    void replacingAppointmentImmediatelyRevokesFormerTeacherSectionAccess() {
        UUID formerTeacherId = UUID.randomUUID();
        UUID replacementTeacherId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();

        Organization organization = new Organization();
        organization.setId(orgId);
        Branch branch = new Branch();
        branch.setId(branchId);
        User formerTeacher = User.builder().id(formerTeacherId).build();
        User replacementTeacher = User.builder().id(replacementTeacherId).build();
        ClassSection section = ClassSection.builder()
                .id(sectionId)
                .name("JSS 1A")
                .isActive(true)
                .organization(organization)
                .branch(branch)
                .classTeacher(formerTeacher)
                .build();

        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(formerTeacherId, orgId))
                .thenAnswer(invocation -> formerTeacherId.equals(section.getClassTeacher().getId())
                        ? List.of(section) : List.of());
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(replacementTeacherId, orgId))
                .thenAnswer(invocation -> replacementTeacherId.equals(section.getClassTeacher().getId())
                        ? List.of(section) : List.of());
        when(assignmentRepository.findEffectiveAssignments(formerTeacherId, orgId, branchId)).thenReturn(List.of());
        when(assignmentRepository.findEffectiveAssignments(replacementTeacherId, orgId, branchId)).thenReturn(List.of());
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(
                formerTeacherId, orgId, "CLASS_SECTION_VIEW")).thenReturn(false);
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(
                replacementTeacherId, orgId, "CLASS_SECTION_VIEW")).thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(
                formerTeacherId, orgId, branchId, "CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of());
        when(scopeRepository.findAccessibleResourceIds(
                replacementTeacherId, orgId, branchId, "CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of());

        assertThat(authorizationService.hasResourceAccess(formerTeacherId, orgId, branchId,
                "CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION, sectionId)).isTrue();

        section.setClassTeacher(replacementTeacher);

        assertThat(authorizationService.hasResourceAccess(formerTeacherId, orgId, branchId,
                "CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION, sectionId)).isFalse();
        assertThat(authorizationService.hasResourceAccess(replacementTeacherId, orgId, branchId,
                "CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION, sectionId)).isTrue();
    }

    @Test
    void userWithoutAppointmentGetsNoAppointmentAccess() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgId)).thenReturn(List.of());
        when(assignmentRepository.findAllAuthorizationAssignments(userId, orgId)).thenReturn(List.of());

        var auth = authorizationService.getAuthorization(userId, orgId);
        assertThat(auth.appointmentAccess()).isEmpty();
    }

    @Test
    void appointmentInOtherOrganizationDoesNotGrantAccess() {
        UUID userId = UUID.randomUUID();
        UUID orgA = UUID.randomUUID();
        UUID orgB = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();

        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        com.empuci.school_mgt_system.modules.organization.entity.Organization orgAEntity = mock(com.empuci.school_mgt_system.modules.organization.entity.Organization.class);
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch = mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class);
        com.empuci.school_mgt_system.modules.identity.entity.User teacher = mock(com.empuci.school_mgt_system.modules.identity.entity.User.class);
        when(orgAEntity.getId()).thenReturn(orgA);
        when(branch.getId()).thenReturn(branchId);
        when(teacher.getId()).thenReturn(userId);
        when(section.getId()).thenReturn(sectionId);
        when(section.getIsActive()).thenReturn(true);
        when(section.getOrganization()).thenReturn(orgAEntity);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClassTeacher()).thenReturn(teacher);
        when(section.getName()).thenReturn("JSS 1A");

        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgA)).thenReturn(List.of(section));
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgB)).thenReturn(List.of());

        assertThat(authorizationService.getAuthorization(userId, orgB).appointmentAccess()).isEmpty();
        assertThat(authorizationService.hasPermission(userId, orgB, branchId, "ATTENDANCE_MARK")).isFalse();
    }

    @Test
    void appointmentGrantsClassViewMetadataButNotClassTargetedAssignmentAccess() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();

        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        com.empuci.school_mgt_system.modules.organization.entity.Organization org = mock(com.empuci.school_mgt_system.modules.organization.entity.Organization.class);
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch = mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class);
        com.empuci.school_mgt_system.modules.academic.entity.Classes cls = mock(com.empuci.school_mgt_system.modules.academic.entity.Classes.class);
        com.empuci.school_mgt_system.modules.identity.entity.User teacher = mock(com.empuci.school_mgt_system.modules.identity.entity.User.class);
        when(org.getId()).thenReturn(orgId);
        when(branch.getId()).thenReturn(branchId);
        when(cls.getId()).thenReturn(classId);
        when(teacher.getId()).thenReturn(userId);
        when(section.getId()).thenReturn(sectionId);
        when(section.getName()).thenReturn("SS 3A");
        when(section.getIsActive()).thenReturn(true);
        when(section.getOrganization()).thenReturn(org);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClassTeacher()).thenReturn(teacher);
        when(section.getClasses()).thenReturn(cls);
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgId)).thenReturn(List.of(section));
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "CLASS_VIEW")).thenReturn(false);
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "ASSIGNMENT_VIEW")).thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "CLASS_VIEW", ResourceType.CLASS)).thenReturn(List.of());
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "ASSIGNMENT_VIEW", ResourceType.CLASS)).thenReturn(List.of());

        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "CLASS_VIEW", ResourceType.CLASS, classId)).isTrue();
        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "ASSIGNMENT_VIEW", ResourceType.CLASS, classId)).isFalse();
    }

    @Test
    void appointmentOnlyUserCanAccessStudentInAppointedSectionOnly() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID otherSectionId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID otherStudentId = UUID.randomUUID();

        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        com.empuci.school_mgt_system.modules.organization.entity.Organization org = mock(com.empuci.school_mgt_system.modules.organization.entity.Organization.class);
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch = mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class);
        com.empuci.school_mgt_system.modules.identity.entity.User teacher = mock(com.empuci.school_mgt_system.modules.identity.entity.User.class);
        when(org.getId()).thenReturn(orgId);
        when(branch.getId()).thenReturn(branchId);
        when(teacher.getId()).thenReturn(userId);
        when(section.getId()).thenReturn(sectionId);
        when(section.getName()).thenReturn("SS 3A");
        when(section.getIsActive()).thenReturn(true);
        when(section.getOrganization()).thenReturn(org);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClassTeacher()).thenReturn(teacher);
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgId)).thenReturn(List.of(section));

        com.empuci.school_mgt_system.modules.student.entity.StudentProfile student = mock(com.empuci.school_mgt_system.modules.student.entity.StudentProfile.class);
        com.empuci.school_mgt_system.modules.academic.entity.ClassSection currentSection = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        when(currentSection.getId()).thenReturn(sectionId);
        when(student.getCurrentClassSection()).thenReturn(currentSection);
        when(student.getBranch()).thenReturn(branch);
        when(studentProfileRepository.findByIdAndOrganizationId(studentId, orgId)).thenReturn(java.util.Optional.of(student));

        com.empuci.school_mgt_system.modules.student.entity.StudentProfile other = mock(com.empuci.school_mgt_system.modules.student.entity.StudentProfile.class);
        com.empuci.school_mgt_system.modules.academic.entity.ClassSection otherSection = mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        when(otherSection.getId()).thenReturn(otherSectionId);
        when(other.getCurrentClassSection()).thenReturn(otherSection);
        when(other.getBranch()).thenReturn(branch);
        when(studentProfileRepository.findByIdAndOrganizationId(otherStudentId, orgId)).thenReturn(java.util.Optional.of(other));

        when(assignmentRepository.hasUnrestrictedOrganizationAccess(userId, orgId, "STUDENT_VIEW")).thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.STUDENT)).thenReturn(List.of());

        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.STUDENT, studentId)).isTrue();
        assertThat(authorizationService.hasResourceAccess(userId, orgId, branchId, "STUDENT_VIEW", ResourceType.STUDENT, otherStudentId)).isFalse();
    }

    @Test
    void assignmentResourceCheckDoesNotMergeAppointmentDerivedSectionAccess() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();

        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section =
                mock(com.empuci.school_mgt_system.modules.academic.entity.ClassSection.class);
        com.empuci.school_mgt_system.modules.organization.entity.Organization org =
                mock(com.empuci.school_mgt_system.modules.organization.entity.Organization.class);
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch =
                mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class);
        com.empuci.school_mgt_system.modules.identity.entity.User teacher =
                mock(com.empuci.school_mgt_system.modules.identity.entity.User.class);
        when(org.getId()).thenReturn(orgId);
        when(branch.getId()).thenReturn(branchId);
        when(teacher.getId()).thenReturn(userId);
        when(section.getId()).thenReturn(sectionId);
        when(section.getIsActive()).thenReturn(true);
        when(section.getOrganization()).thenReturn(org);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClassTeacher()).thenReturn(teacher);
        when(classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(section));
        when(assignmentRepository.hasUnrestrictedOrganizationAccess(
                userId, orgId, "REPORT_CARD_CUSTOM_DATA_ENTRY")).thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, orgId, branchId,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION)).thenReturn(List.of());

        assertThat(authorizationService.hasResourceAccess(
                userId, orgId, branchId, "REPORT_CARD_CUSTOM_DATA_ENTRY",
                ResourceType.CLASS_SECTION, sectionId)).isTrue();
        assertThat(authorizationService.hasAssignmentResourceAccess(
                userId, orgId, branchId, "REPORT_CARD_CUSTOM_DATA_ENTRY",
                ResourceType.CLASS_SECTION, sectionId)).isFalse();
    }
}
