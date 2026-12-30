package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * TeacherScopeService derives DERIVED role-assignment scopes from subject-teaching allocations
 * only. Class Teacher appointments (class_sections.class_teacher_id) are authorised independently
 * by AuthorizationService and must never produce role-assignment scope rows.
 */
@ExtendWith(MockitoExtension.class)
class TeacherScopeServiceTest {

    @Mock ClassSectionSubjectRepository classSectionSubjectRepository;
    @Mock ClassesRepository classesRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Mock AssignmentResourceScopeRepository assignmentResourceScopeRepository;

    @InjectMocks TeacherScopeService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    // ------------------------------------------------------------------ architecture guard

    @Test
    void serviceDoesNotDependOnClassSectionRepositoryAppointmentLookups() {
        boolean dependsOnClassSectionRepository = Arrays.stream(TeacherScopeService.class.getDeclaredConstructors())
                .flatMap(c -> Arrays.stream(c.getParameterTypes()))
                .anyMatch(ClassSectionRepository.class::isAssignableFrom);

        assertThat(dependsOnClassSectionRepository)
                .as("Class Teacher appointments are not role-assignment scopes")
                .isFalse();
    }

    // ------------------------------------------------------------------ deriveScopes

    @Test
    void subjectTeachingDerivesSectionClassAndSubjectScopes() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        List<ClassSectionSubject> allocations = List.of(allocation(section(sectionId, classId, orgId, branchId), subjectId));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);

        Map<ResourceType, Set<UUID>> derived = service.deriveScopes(userId, orgId, branchId);

        assertThat(derived.get(ResourceType.CLASS_SECTION)).containsExactly(sectionId);
        assertThat(derived.get(ResourceType.CLASS)).containsExactly(classId);
        assertThat(derived.get(ResourceType.SUBJECT)).containsExactly(subjectId);
    }

    @Test
    void multipleSubjectAllocationsAreAllPreservedAndSharedIdsCollapse() {
        UUID sectionA = UUID.randomUUID();
        UUID sectionB = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID math = UUID.randomUUID();
        UUID physics = UUID.randomUUID();
        ClassSection a = section(sectionA, classId, orgId, branchId);
        ClassSection b = section(sectionB, classId, orgId, branchId);
        List<ClassSectionSubject> allocations = List.of(allocation(a, math), allocation(a, physics), allocation(b, math));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);

        Map<ResourceType, Set<UUID>> derived = service.deriveScopes(userId, orgId, branchId);

        assertThat(derived.get(ResourceType.CLASS_SECTION)).containsExactlyInAnyOrder(sectionA, sectionB);
        assertThat(derived.get(ResourceType.CLASS)).containsExactly(classId);
        assertThat(derived.get(ResourceType.SUBJECT)).containsExactlyInAnyOrder(math, physics);
    }

    @Test
    void allocationsInAnotherBranchOrOrganizationAreIgnored() {
        UUID otherBranch = UUID.randomUUID();
        UUID otherOrg = UUID.randomUUID();
        List<ClassSectionSubject> allocations = List.of(
                allocation(section(UUID.randomUUID(), UUID.randomUUID(), orgId, otherBranch), UUID.randomUUID()),
                allocation(section(UUID.randomUUID(), UUID.randomUUID(), otherOrg, branchId), UUID.randomUUID()));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);

        Map<ResourceType, Set<UUID>> derived = service.deriveScopes(userId, orgId, branchId);

        assertThat(derived.get(ResourceType.CLASS_SECTION)).isEmpty();
        assertThat(derived.get(ResourceType.CLASS)).isEmpty();
        assertThat(derived.get(ResourceType.SUBJECT)).isEmpty();
    }

    @Test
    void classTeacherAppointmentAloneDerivesNothing() {
        // The user is (hypothetically) appointed Class Teacher of a section but teaches no subject.
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());

        Map<ResourceType, Set<UUID>> derived = service.deriveScopes(userId, orgId, branchId);

        assertThat(derived.get(ResourceType.CLASS_SECTION)).isEmpty();
        assertThat(derived.get(ResourceType.CLASS)).isEmpty();
        assertThat(derived.get(ResourceType.SUBJECT)).isEmpty();
    }

    // ------------------------------------------------------------------ syncScopes

    @Test
    void syncCreatesNoDerivedScopesForAppointmentOnlyUser() {
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());
        UserRoleAssignment assignment = branchAssignment(UUID.randomUUID(), "STUDENT_VIEW");
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(assignment));
        when(assignmentResourceScopeRepository.findByAssignmentId(assignment.getId())).thenReturn(List.of());

        int added = service.syncScopes(userId, orgId, branchId);

        assertThat(added).isZero();
        verify(assignmentResourceScopeRepository, never()).save(any());
        verify(assignmentResourceScopeRepository, never()).delete(any());
    }

    @Test
    void syncAddsSubjectDerivedScopesToBranchAssignmentWithClassroomPermission() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        List<ClassSectionSubject> allocations = List.of(allocation(section(sectionId, classId, orgId, branchId), subjectId));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);
        UserRoleAssignment assignment = branchAssignment(UUID.randomUUID(), "ATTENDANCE_MARK");
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(assignment));
        when(assignmentResourceScopeRepository.findByAssignmentId(assignment.getId())).thenReturn(List.of());
        when(assignmentResourceScopeRepository.save(any(AssignmentResourceScope.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        int added = service.syncScopes(userId, orgId, branchId);

        ArgumentCaptor<AssignmentResourceScope> captor = ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(assignmentResourceScopeRepository, times(3)).save(captor.capture());
        assertThat(added).isEqualTo(3);
        assertThat(captor.getAllValues()).allMatch(s -> "DERIVED".equals(s.getSource()));
        assertThat(captor.getAllValues())
                .extracting(AssignmentResourceScope::getResourceType, AssignmentResourceScope::getResourceId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(ResourceType.CLASS_SECTION, sectionId),
                        org.assertj.core.groups.Tuple.tuple(ResourceType.CLASS, classId),
                        org.assertj.core.groups.Tuple.tuple(ResourceType.SUBJECT, subjectId));
    }

    @Test
    void syncAddsTeachingScopesForAssessmentReviewPermissions() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        List<ClassSectionSubject> allocations =
                List.of(allocation(section(sectionId, classId, orgId, branchId), subjectId));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);
        List<UserRoleAssignment> assignments = List.of(
                "ASSESSMENT_CREATE",
                "ASSESSMENT_UPDATE",
                "ASSESSMENT_DELETE",
                "ASSESSMENT_ATTEMPT_RESET",
                "ASSESSMENT_MARK_SUBMIT",
                "ASSESSMENT_MODERATE_RESULTS",
                "ASSESSMENT_APPROVE_RESULTS",
                "ASSESSMENT_PUBLISH_RESULTS",
                "ASSESSMENT_CORRECT_RESULTS")
                .stream()
                .map(code -> branchAssignment(UUID.randomUUID(), code))
                .toList();
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(assignments);
        when(assignmentResourceScopeRepository.findByAssignmentId(any())).thenReturn(List.of());
        when(assignmentResourceScopeRepository.save(any(AssignmentResourceScope.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        int added = service.syncScopes(userId, orgId, branchId);

        assertThat(added).isEqualTo(assignments.size() * 3);
        ArgumentCaptor<AssignmentResourceScope> captor =
                ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(assignmentResourceScopeRepository, times(assignments.size() * 3))
                .save(captor.capture());
        assertThat(captor.getAllValues()).allMatch(scope -> "DERIVED".equals(scope.getSource()));
    }

    @Test
    void syncPreservesManualScopesAndRemovesOnlyStaleDerivedScopes() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID staleSectionId = UUID.randomUUID();
        List<ClassSectionSubject> allocations = List.of(allocation(section(sectionId, classId, orgId, branchId), subjectId));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);

        UserRoleAssignment assignment = branchAssignment(UUID.randomUUID(), "STUDENT_VIEW");
        AssignmentResourceScope manual = scope(assignment, ResourceType.CLASS_SECTION, sectionId, "MANUAL");
        AssignmentResourceScope manualUnrelated =
                scope(assignment, ResourceType.CLASS_SECTION, UUID.randomUUID(), "MANUAL");
        AssignmentResourceScope staleDerived = scope(assignment, ResourceType.CLASS_SECTION, staleSectionId, "DERIVED");
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(assignment));
        when(assignmentResourceScopeRepository.findByAssignmentId(assignment.getId()))
                .thenReturn(List.of(manual, manualUnrelated, staleDerived));
        when(assignmentResourceScopeRepository.save(any(AssignmentResourceScope.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        service.syncScopes(userId, orgId, branchId);

        verify(assignmentResourceScopeRepository, never()).delete(manual);
        verify(assignmentResourceScopeRepository, never()).delete(manualUnrelated);
        verify(assignmentResourceScopeRepository).delete(staleDerived);
        ArgumentCaptor<AssignmentResourceScope> captor = ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(assignmentResourceScopeRepository, atLeastOnce()).save(captor.capture());
        // section scope already exists (MANUAL) so only class + subject are added
        assertThat(captor.getAllValues())
                .extracting(AssignmentResourceScope::getResourceType)
                .containsExactlyInAnyOrder(ResourceType.CLASS, ResourceType.SUBJECT);
    }

    @Test
    void syncRemovesFormerSubjectDerivedScopesWhenAllocationIsGone() {
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());
        UserRoleAssignment assignment = branchAssignment(UUID.randomUUID(), "SCORE_VIEW");
        AssignmentResourceScope formerSection =
                scope(assignment, ResourceType.CLASS_SECTION, UUID.randomUUID(), "DERIVED");
        AssignmentResourceScope formerSubject = scope(assignment, ResourceType.SUBJECT, UUID.randomUUID(), "DERIVED");
        AssignmentResourceScope manual = scope(assignment, ResourceType.SUBJECT, UUID.randomUUID(), "MANUAL");
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(assignment));
        when(assignmentResourceScopeRepository.findByAssignmentId(assignment.getId()))
                .thenReturn(List.of(formerSection, formerSubject, manual));

        service.syncScopes(userId, orgId, branchId);

        verify(assignmentResourceScopeRepository).delete(formerSection);
        verify(assignmentResourceScopeRepository).delete(formerSubject);
        verify(assignmentResourceScopeRepository, never()).delete(manual);
        verify(assignmentResourceScopeRepository, never()).save(any());
    }

    @Test
    void syncLeavesUnrelatedAssignmentsUntouched() {
        UUID sectionId = UUID.randomUUID();
        List<ClassSectionSubject> allocations = List.of(allocation(section(sectionId, UUID.randomUUID(), orgId, branchId), UUID.randomUUID()));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(allocations);

        UserRoleAssignment teaching = branchAssignment(UUID.randomUUID(), "SCORE_CREATE");
        // organization-wide assignment: unrestricted by design, must not be touched
        UserRoleAssignment orgWide = mock(UserRoleAssignment.class);
        when(orgWide.getScopeType()).thenReturn(ScopeType.ORGANIZATION);
        // branch assignment for a different branch
        UserRoleAssignment otherBranch = mock(UserRoleAssignment.class);
        when(otherBranch.getScopeType()).thenReturn(ScopeType.BRANCH);
        when(otherBranch.getBranchId()).thenReturn(UUID.randomUUID());
        // branch assignment in this branch whose role holds no classroom permission (e.g. finance)
        UserRoleAssignment finance = branchAssignment(UUID.randomUUID(), "FEE_VIEW");

        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(teaching, orgWide, otherBranch, finance));
        when(assignmentResourceScopeRepository.findByAssignmentId(teaching.getId())).thenReturn(List.of());
        when(assignmentResourceScopeRepository.save(any(AssignmentResourceScope.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        service.syncScopes(userId, orgId, branchId);

        ArgumentCaptor<AssignmentResourceScope> captor = ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(assignmentResourceScopeRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).allMatch(s -> s.getAssignment() == teaching);
        verify(assignmentResourceScopeRepository, never()).findByAssignmentId(finance.getId());
        verify(assignmentResourceScopeRepository, never()).delete(any());
    }

    @Test
    void syncWithNullIdentifiersDoesNothing() {
        assertThat(service.syncScopes(null, orgId, branchId)).isZero();
        assertThat(service.syncScopes(userId, null, branchId)).isZero();
        assertThat(service.syncScopes(userId, orgId, null)).isZero();
        verifyNoInteractions(userRoleAssignmentRepository, assignmentResourceScopeRepository);
    }

    // ------------------------------------------------------------------ helpers

    private ClassSection section(UUID sectionId, UUID classId, UUID organizationId, UUID sectionBranchId) {
        Organization org = mock(Organization.class);
        lenient().when(org.getId()).thenReturn(organizationId);
        Branch branch = mock(Branch.class);
        lenient().when(branch.getId()).thenReturn(sectionBranchId);
        Classes cls = mock(Classes.class);
        lenient().when(cls.getId()).thenReturn(classId);
        lenient().when(classesRepository.findByIdAndOrganizationId(classId, organizationId))
                .thenReturn(Optional.of(cls));
        ClassSection section = mock(ClassSection.class);
        lenient().when(section.getId()).thenReturn(sectionId);
        lenient().when(section.getOrganization()).thenReturn(org);
        lenient().when(section.getBranch()).thenReturn(branch);
        lenient().when(section.getClasses()).thenReturn(cls);
        return section;
    }

    private ClassSectionSubject allocation(ClassSection section, UUID subjectId) {
        Subject subject = mock(Subject.class);
        lenient().when(subject.getId()).thenReturn(subjectId);
        lenient().when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId))
                .thenReturn(Optional.of(subject));
        ClassSectionSubject allocation = mock(ClassSectionSubject.class);
        lenient().when(allocation.getClassSection()).thenReturn(section);
        lenient().when(allocation.getSubject()).thenReturn(subject);
        return allocation;
    }

    private UserRoleAssignment branchAssignment(UUID assignmentId, String permissionCode) {
        UserRoleAssignment assignment = mock(UserRoleAssignment.class);
        lenient().when(assignment.getId()).thenReturn(assignmentId);
        lenient().when(assignment.getScopeType()).thenReturn(ScopeType.BRANCH);
        lenient().when(assignment.getBranchId()).thenReturn(branchId);
        Role role = mock(Role.class);
        Permission perm = mock(Permission.class);
        lenient().when(perm.getCode()).thenReturn(permissionCode);
        RolePermission rp = mock(RolePermission.class);
        lenient().when(rp.getPermission()).thenReturn(perm);
        lenient().when(role.getRolePermissions()).thenReturn(Set.of(rp));
        lenient().when(assignment.getRole()).thenReturn(role);
        return assignment;
    }

    private AssignmentResourceScope scope(UserRoleAssignment assignment, ResourceType type, UUID resourceId,
                                          String source) {
        return AssignmentResourceScope.builder()
                .id(UUID.randomUUID())
                .assignment(assignment)
                .resourceType(type)
                .resourceId(resourceId)
                .source(source)
                .build();
    }
}
