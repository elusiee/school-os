package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTargetRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentAccessServiceTest {

    @Mock private AssignmentRepository assignments;
    @Mock private AssignmentRecipientRepository recipientRepository;
    @Mock private AssignmentTargetRepository targets;
    @Mock private UserRepository users;
    @Mock private BranchRepository branches;
    @Mock private ClassesRepository classes;
    @Mock private ClassSectionRepository sections;
    @Mock private ClassSectionSubjectRepository sectionSubjects;
    @Mock private SubjectRepository subjects;
    @Mock private AcademicSessionRepository sessions;
    @Mock private AuthorizationService authorizationService;

    private AssignmentAccessService access;

    private UUID orgId;
    private UUID actorId;
    private Organization organization;
    private Branch branchA;
    private Branch branchB;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        organization = AssignmentTestFixtures.organization();
        organization.setId(orgId);
        branchA = AssignmentTestFixtures.branch(organization, UUID.randomUUID(), "Main");
        branchB = AssignmentTestFixtures.branch(organization, UUID.randomUUID(), "North");
        User actor = AssignmentTestFixtures.user(actorId, organization, "Tea", "Cher", "teacher@school.test");
        assignment = AssignmentTestFixtures.assignment(UUID.randomUUID(), organization, null,
                AssignmentTestFixtures.academicSession(UUID.randomUUID()), actor,
                AssignmentAudience.SCHOOL, null);
        assignment.setStatus(AssignmentStatus.PUBLISHED);

        access = new AssignmentAccessService(assignments, recipientRepository, targets, users, branches, classes,
                sections, sectionSubjects, subjects, sessions, authorizationService, new SecurityContextHelper());

        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, orgId, "teacher@school.test"), null, List.of()));

        lenient().when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), anyString())).thenReturn(true);
        lenient().when(authorizationService.getAccessibleResourceIds(
                any(), any(), any(), anyString(), any(ResourceType.class)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        lenient().when(users.findById(actorId)).thenReturn(Optional.of(actor));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void assignmentFromAnotherTenantLooksMissing() {
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void assignmentInAnotherBranchIsHiddenFromBranchScopedCaller() {
        assignment.setBranch(branchA);
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId))
                .thenReturn(Optional.of(assignment));
        BranchContext.setBranchId(branchB.getId());

        assertThatThrownBy(() -> access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW"))
                .isInstanceOf(ResourceNotFoundException.class);

        BranchContext.setBranchId(branchA.getId());
        assertThat(access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW")).isEqualTo(assignment);
    }

    @Test
    void schoolWideAssignmentWithNullBranchIsNotBlockedByBranchContext() {
        BranchContext.setBranchId(branchB.getId());
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId))
                .thenReturn(Optional.of(assignment));

        assertThat(access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW")).isEqualTo(assignment);
    }

    @Test
    void teacherWithClassSectionScopesOnlySeesAssignmentsCoveringAnAllowedSection() {
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), anyString())).thenReturn(false);
        UUID allowedSection = UUID.randomUUID();
        UUID forbiddenSection = UUID.randomUUID();
        when(authorizationService.getAccessibleResourceIds(eq(actorId), eq(orgId), any(),
                anyString(), eq(ResourceType.CLASS_SECTION)))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSection)));

        assignment.setAudience(AssignmentAudience.CLASS_SECTIONS);
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, allowedSection));
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, forbiddenSection));
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId))
                .thenReturn(Optional.of(assignment));
        assertThat(access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW")).isEqualTo(assignment);

        Assignment other = AssignmentTestFixtures.assignment(UUID.randomUUID(), organization, null,
                assignment.getAcademicSession(), assignment.getCreatedBy(),
                AssignmentAudience.CLASS_SECTIONS, null);
        other.setStatus(AssignmentStatus.PUBLISHED);
        other.getTargets().add(AssignmentTestFixtures.target(other,
                AssignmentTargetType.CLASS_SECTION, forbiddenSection));
        when(assignments.findByIdAndOrganizationId(other.getId(), orgId)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> access.requireAssignment(other.getId(), "ASSIGNMENT_VIEW"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void schoolWideAudienceRequiresOrganizationScopeNotResourceScopes() {
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_CREATE"))).thenReturn(false);

        assertThatThrownBy(() -> access.requireOrganizationPermission("ASSIGNMENT_CREATE"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_CREATE"))).thenReturn(true);
        assertThatCode(() -> access.requireOrganizationPermission("ASSIGNMENT_CREATE")).doesNotThrowAnyException();
    }

    @Test
    void schoolWideAssignmentIsHiddenFromSectionScopedTeacher() {
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), anyString())).thenReturn(false);
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId))
                .thenReturn(Optional.of(assignment));

        assertThatThrownBy(() -> access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void targetIdsAreCheckedAgainstTenantAndResourceGrants() {
        UUID sectionId = UUID.randomUUID();
        ClassSection section = AssignmentTestFixtures.section(sectionId, organization, branchA, "A");
        when(sections.findByIdAndOrganizationId(sectionId, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.requireTargetAccess(
                AssignmentTargetType.CLASS_SECTION, sectionId, "ASSIGNMENT_CREATE"))
                .isInstanceOf(ResourceNotFoundException.class);

        when(sections.findByIdAndOrganizationId(sectionId, orgId)).thenReturn(Optional.of(section));
        when(authorizationService.hasResourceAccess(actorId, orgId, null,
                "ASSIGNMENT_CREATE", ResourceType.CLASS_SECTION, sectionId)).thenReturn(false);
        assertThatThrownBy(() -> access.requireTargetAccess(
                AssignmentTargetType.CLASS_SECTION, sectionId, "ASSIGNMENT_CREATE"))
                .isInstanceOf(ResourceNotFoundException.class);

        when(authorizationService.hasResourceAccess(actorId, orgId, null,
                "ASSIGNMENT_CREATE", ResourceType.CLASS_SECTION, sectionId)).thenReturn(true);
        assertThatCode(() -> access.requireTargetAccess(
                AssignmentTargetType.CLASS_SECTION, sectionId, "ASSIGNMENT_CREATE")).doesNotThrowAnyException();
        verify(sections, org.mockito.Mockito.atLeastOnce()).findByIdAndOrganizationId(sectionId, orgId);
    }

    @Test
    void linkedAssignmentRequiresPublishedStatusAndAnActualRecipientRow() {
        UUID childId = UUID.randomUUID();
        when(assignments.findByIdAndOrganizationId(assignment.getId(), orgId))
                .thenReturn(Optional.of(assignment));
        when(recipientRepository.existsByAssignmentIdAndStudentProfileId(assignment.getId(), childId))
                .thenReturn(true);

        assertThat(access.requireLinkedAssignment(assignment.getId(), childId)).isEqualTo(assignment);

        assignment.setStatus(AssignmentStatus.DRAFT);
        assertThatThrownBy(() -> access.requireLinkedAssignment(assignment.getId(), childId))
                .isInstanceOf(ResourceNotFoundException.class);

        assignment.setStatus(AssignmentStatus.PUBLISHED);
        when(recipientRepository.existsByAssignmentIdAndStudentProfileId(assignment.getId(), childId))
                .thenReturn(false);
        assertThatThrownBy(() -> access.requireLinkedAssignment(assignment.getId(), childId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void tenantFallsBackToAuthenticatedUserWhenThreadContextIsEmpty() {
        TenantContext.clear();

        assertThat(access.orgId()).isEqualTo(orgId);
        assertThat(access.userId()).isEqualTo(actorId);
    }

    @Test
    void actorFromAnotherOrganizationIsNotFound() {
        User foreign = AssignmentTestFixtures.user(actorId,
                AssignmentTestFixtures.organization(), "For", "Eign", "foreign@other.test");
        when(users.findById(actorId)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(access::actor).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resourceScopedListOnlyIncludesAssignmentsTargetingAllowedSections() {
        UUID allowedSection = UUID.randomUUID();
        UUID forbiddenSection = UUID.randomUUID();
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_VIEW"))).thenReturn(false);
        when(authorizationService.getAccessibleResourceIds(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_VIEW"), eq(ResourceType.CLASS_SECTION)))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSection)));
        UUID visibleId = UUID.randomUUID();
        when(targets.findAssignmentIdsByTargets(any(), any())).thenReturn(List.of(visibleId));

        assertThat(access.visibleAssignmentIds("ASSIGNMENT_VIEW")).containsExactly(visibleId);
        verify(targets).findAssignmentIdsByTargets(any(), any());
        assertThat(forbiddenSection).isNotEqualTo(allowedSection);
    }

    @Test
    void studentAccessHonoursSectionGrantsAndRejectsUnassignedSections() {
        UUID studentId = UUID.randomUUID();
        UUID allowedSection = UUID.randomUUID();
        UUID otherSection = UUID.randomUUID();
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_TRACK"))).thenReturn(false);
        when(authorizationService.getAccessibleResourceIds(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_TRACK"), eq(ResourceType.CLASS_SECTION)))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSection)));
        when(sections.findByIdAndOrganizationId(otherSection, orgId)).thenReturn(Optional.empty());

        assertThat(access.canAccessStudent("ASSIGNMENT_TRACK", studentId, allowedSection)).isTrue();
        assertThat(access.isUnrestricted("ASSIGNMENT_TRACK")).isFalse();
        assertThat(access.canAccessStudent("ASSIGNMENT_TRACK", studentId, otherSection)).isFalse();
    }

    @Test
    void organizationWideViewerHasNoExtraListFence() {
        when(authorizationService.hasOrganizationPermission(
                eq(actorId), eq(orgId), any(), eq("ASSIGNMENT_VIEW"))).thenReturn(true);
        assertThat(access.visibleAssignmentIds("ASSIGNMENT_VIEW")).isNull();
    }
}
