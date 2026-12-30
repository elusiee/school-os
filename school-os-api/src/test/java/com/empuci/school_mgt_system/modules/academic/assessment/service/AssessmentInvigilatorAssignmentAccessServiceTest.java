package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentInvigilatorAssignmentAccessServiceTest {

    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private AssessmentInvigilatorRepository invigilatorRepository;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper security;
    @Mock private ScheduleAccessService access;
    @InjectMocks private AssessmentInvigilatorAssignmentAccessService service;

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private User actor;
    private AssessmentSession session;

    @BeforeEach
    void setUp() {
        actor = new User();
        actor.setId(userId);
        actor.setIsActive(true);
        actor.setIsArchived(false);

        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        Assessment assessment = new Assessment();
        assessment.setId(assessmentId);
        assessment.setOrganization(organization);
        assessment.setBranch(branch);
        assessment.setIsActive(true);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        version.setStatus(AssessmentVersionStatus.PUBLISHED);
        session = new AssessmentSession();
        session.setId(sessionId);
        session.setVersion(version);
        session.setStatus(AssessmentSessionStatus.SCHEDULED);

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
    }

    @Test
    void assignedUserCanAccessOnlyThePublishedSessionTheyAreAssignedTo() {
        allowSessionLookup();
        when(invigilatorRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(new AssessmentInvigilator()));

        assertThat(service.isAssigned(
                authenticatedStaff(),
                assessmentId, sessionId)).isTrue();
        assertThat(service.requireAssignedSession(assessmentId, sessionId, actor)).isSameAs(session);
        verify(assessmentAccess, never()).requireVisibleSession(session, AssessmentAccessService.INVIGILATOR_PERMISSION);
    }

    @Test
    void unassignedStaffCannotAccessOrEnumerateTheSession() {
        allowSessionLookup();
        when(invigilatorRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.empty());

        assertThat(service.isAssigned(
                authenticatedStaff(),
                assessmentId, sessionId)).isFalse();
        assertThatThrownBy(() -> service.requireAssignedSession(assessmentId, sessionId, actor))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("assigned to this session");
    }

    @Test
    void schoolOwnerCanOperateAnEligibleSessionWithoutBeingAssigned() {
        allowSessionLookup();
        when(authorizationService.isSchoolOwnerInOrganization(userId, organizationId))
                .thenReturn(true);
        when(authorizationService.hasPermission(
                userId, organizationId, branchId, AssessmentAccessService.INVIGILATOR_PERMISSION))
                .thenReturn(true);
        AssessmentAccessService.SectionScope scope =
                new AssessmentAccessService.SectionScope(true, java.util.Set.of());
        when(assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION)).thenReturn(scope);

        assertThat(service.requireAssignedSession(assessmentId, sessionId, actor)).isSameAs(session);
        verify(invigilatorRepository, never()).findBySessionIdAndUserId(sessionId, userId);
        verify(assessmentAccess).requireVisibleSession(session, AssessmentAccessService.INVIGILATOR_PERMISSION);
    }

    @Test
    void assignedStaffCannotOperateAnUnpublishedSession() {
        allowSessionLookup();
        session.getVersion().setStatus(AssessmentVersionStatus.DRAFT);

        assertThatThrownBy(() -> service.requireAssignedSession(assessmentId, sessionId, actor))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("not found on this branch");
    }

    @Test
    void managementPermissionKeepsItsExistingSectionScopeChecksForAssignedUsers() {
        allowSessionLookup();
        when(authorizationService.hasPermission(
                userId, organizationId, branchId, AssessmentAccessService.INVIGILATOR_PERMISSION))
                .thenReturn(true);
        AssessmentAccessService.SectionScope scope =
                new AssessmentAccessService.SectionScope(true, java.util.Set.of());
        when(assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION)).thenReturn(scope);
        when(invigilatorRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(new AssessmentInvigilator()));

        service.requireAssignedSession(assessmentId, sessionId, actor);

        verify(assessmentAccess).requireVisibleSession(session, AssessmentAccessService.INVIGILATOR_PERMISSION);
        verify(assessmentAccess).requireAllVisibleSessionSections(
                session, scope);
    }

    @Test
    void crossBranchAndCrossTenantSessionsAreNotDiscoverableOrOperable() {
        allowSessionLookup();
        Branch otherBranch = new Branch();
        otherBranch.setId(UUID.randomUUID());
        otherBranch.setOrganization(session.getVersion().getAssessment().getOrganization());
        session.getVersion().getAssessment().setBranch(otherBranch);

        assertThat(service.isAssigned(
                authenticatedStaff(),
                assessmentId, sessionId)).isFalse();
        assertThatThrownBy(() -> service.requireAssignedSession(assessmentId, sessionId, actor))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("not found on this branch");

        Organization otherOrganization = new Organization();
        otherOrganization.setId(UUID.randomUUID());
        session.getVersion().getAssessment().setBranch(new Branch());
        session.getVersion().getAssessment().getBranch().setId(branchId);
        session.getVersion().getAssessment().setOrganization(otherOrganization);
        assertThat(service.isAssigned(
                authenticatedStaff(),
                assessmentId, sessionId)).isFalse();
        assertThatThrownBy(() -> service.requireAssignedSession(assessmentId, sessionId, actor))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("not found on this branch");
    }

    @Test
    void assignedSessionDiscoveryReturnsOnlyEligibleSessionsFromTheActiveBranch() {
        AssessmentInvigilator assignment = new AssessmentInvigilator();
        assignment.setSession(session);
        AssessmentSession otherBranchSession = new AssessmentSession();
        Assessment otherBranchAssessment = new Assessment();
        otherBranchAssessment.setId(UUID.randomUUID());
        otherBranchAssessment.setName("Other branch");
        otherBranchAssessment.setOrganization(session.getVersion().getAssessment().getOrganization());
        Branch otherBranch = new Branch();
        otherBranch.setId(UUID.randomUUID());
        otherBranch.setOrganization(otherBranchAssessment.getOrganization());
        otherBranchAssessment.setBranch(otherBranch);
        AssessmentVersion otherVersion = new AssessmentVersion();
        otherVersion.setAssessment(otherBranchAssessment);
        otherVersion.setStatus(AssessmentVersionStatus.PUBLISHED);
        otherBranchSession.setVersion(otherVersion);
        otherBranchSession.setStatus(AssessmentSessionStatus.SCHEDULED);
        AssessmentInvigilator otherAssignment = new AssessmentInvigilator();
        otherAssignment.setSession(otherBranchSession);
        when(invigilatorRepository.findPublishedForUser(userId))
                .thenReturn(List.of(assignment, otherAssignment));
        when(access.currentActor()).thenReturn(actor);

        var result = service.listMyEligibleSessions();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().sessionId()).isEqualTo(sessionId);
        verify(invigilatorRepository).findPublishedForUser(userId);
    }

    @Test
    void schoolOwnerSessionDiscoveryListsPublishedScheduledBranchSessionsWithoutAssignment() {
        when(access.currentActor()).thenReturn(actor);
        when(authorizationService.isSchoolOwnerInOrganization(userId, organizationId))
                .thenReturn(true);
        when(sessionRepository.findPublishedScheduledForBranch(branchId))
                .thenReturn(List.of(session));

        var result = service.listMyEligibleSessions();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().sessionId()).isEqualTo(sessionId);
        verify(invigilatorRepository, never()).findPublishedForUser(userId);
    }

    private void allowSessionLookup() {
        when(sessionRepository.findDetailedById(sessionId)).thenReturn(Optional.of(session));
    }

    private Authentication authenticatedStaff() {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        return new UsernamePasswordAuthenticationToken("staff", "credentials", List.of());
    }
}
