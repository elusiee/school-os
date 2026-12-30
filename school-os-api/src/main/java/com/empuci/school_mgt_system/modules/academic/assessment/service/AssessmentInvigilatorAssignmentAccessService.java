package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssignedAssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentInvigilatorAssignmentAccessService {

    private static final String INVIGILATOR_PERMISSION = AssessmentAccessService.INVIGILATOR_PERMISSION;

    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final AssessmentAccessService assessmentAccess;
    private final com.empuci.school_mgt_system.common.service.AuthorizationService authorizationService;
    private final SecurityContextHelper security;
    private final ScheduleAccessService access;

    public boolean isAssigned(
            Authentication authentication, UUID assessmentId, UUID sessionId) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().contains(
                        new SimpleGrantedAuthority("ROLE_ANONYMOUS"))) {
            return false;
        }
        UUID userId = security.getAuthenticatedUserId();
        UUID organizationId;
        UUID branchId;
        try {
            organizationId = access.organizationId();
            branchId = access.branchId();
        } catch (ResponseStatusException missingRequestScope) {
            return false;
        }
        if (userId == null || organizationId == null || branchId == null) {
            return false;
        }
        return sessionRepository.findDetailedById(sessionId)
                .filter(session -> belongsToRequestScope(session, assessmentId, organizationId, branchId))
                .filter(session -> Boolean.TRUE.equals(session.getVersion().getAssessment().getIsActive()))
                .filter(session -> session.getVersion().getStatus() == AssessmentVersionStatus.PUBLISHED)
                .filter(session -> session.getStatus() == AssessmentSessionStatus.SCHEDULED)
                .filter(session -> authorizationService.isSchoolOwnerInOrganization(userId, organizationId)
                        || invigilatorRepository.findBySessionIdAndUserId(sessionId, userId).isPresent())
                .isPresent();
    }

    @Transactional(readOnly = true)
    public List<AssignedAssessmentSessionResponse> listMyEligibleSessions() {
        User actor = access.currentActor();
        requireActiveActor(actor);
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();

        boolean schoolOwner = authorizationService.isSchoolOwnerInOrganization(actor.getId(), organizationId);
        List<AssessmentSession> sessions = schoolOwner
                ? sessionRepository.findPublishedScheduledForBranch(branchId)
                : invigilatorRepository.findPublishedForUser(actor.getId()).stream()
                        .map(assessment -> assessment.getSession())
                        .toList();

        return sessions.stream()
                .filter(session -> belongsToRequestScope(
                        session, session.getVersion().getAssessment().getId(), organizationId, branchId))
                .filter(session -> Boolean.TRUE.equals(
                        session.getVersion().getAssessment().getIsActive()))
                .filter(session -> session.getStatus() == AssessmentSessionStatus.SCHEDULED)
                .filter(this::hasOnlyBranchSections)
                .filter(session -> isWithinManagerSectionScope(
                        session, actor, organizationId, branchId))
                .map(session -> {
                    var assessment = session.getVersion().getAssessment();
                    List<String> sectionNames = session.getClassSections() == null ? List.of()
                            : session.getClassSections().stream()
                                    .map(AssessmentSessionClass::getClassSection)
                                    .filter(section -> section != null)
                                    .map(section -> section.getName())
                                    .sorted()
                                    .toList();
                    return new AssignedAssessmentSessionResponse(
                            assessment.getId(),
                            assessment.getName(),
                            session.getId(),
                            session.getSubject() == null ? null : session.getSubject().getName(),
                            session.getAssessmentDate(),
                            session.getStartTime(),
                            session.getEndTime(),
                            session.getVenue() == null ? null : session.getVenue().getName(),
                            sectionNames);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public AssessmentSession requireAssignedSession(
            UUID assessmentId, UUID sessionId, User actor) {
        requireActiveActor(actor);
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        AssessmentSession session = sessionRepository.findDetailedById(sessionId)
                .filter(value -> belongsToRequestScope(
                        value, assessmentId, organizationId, branchId))
                .filter(value -> Boolean.TRUE.equals(
                        value.getVersion().getAssessment().getIsActive()))
                .filter(value -> value.getVersion().getStatus() == AssessmentVersionStatus.PUBLISHED)
                .filter(value -> value.getStatus() == AssessmentSessionStatus.SCHEDULED)
                .filter(this::hasOnlyBranchSections)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found on this branch."));

        if (!authorizationService.isSchoolOwnerInOrganization(actor.getId(), organizationId)
                && invigilatorRepository.findBySessionIdAndUserId(sessionId, actor.getId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an invigilator assigned to this session can operate it.");
        }

        if (authorizationService.hasPermission(
                actor.getId(), organizationId, branchId, INVIGILATOR_PERMISSION)) {
            assessmentAccess.requireVisibleSession(session, INVIGILATOR_PERMISSION);
            assessmentAccess.requireAllVisibleSessionSections(
                    session, assessmentAccess.scope(INVIGILATOR_PERMISSION));
        }
        return session;
    }

    private boolean belongsToRequestScope(
            AssessmentSession session, UUID assessmentId, UUID organizationId, UUID branchId) {
        if (session == null || session.getVersion() == null
                || session.getVersion().getAssessment() == null) {
            return false;
        }
        var assessment = session.getVersion().getAssessment();
        Organization organization = assessment.getOrganization();
        Branch branch = assessment.getBranch();
        return assessmentId.equals(assessment.getId())
                && organization != null && organizationId.equals(organization.getId())
                && branch != null && branchId.equals(branch.getId());
    }

    private boolean hasOnlyBranchSections(AssessmentSession session) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        return session.getClassSections() == null || session.getClassSections().stream()
                .map(AssessmentSessionClass::getClassSection)
                .allMatch(section -> section != null
                        && section.getOrganization() != null
                        && organizationId.equals(section.getOrganization().getId())
                        && section.getBranch() != null
                        && branchId.equals(section.getBranch().getId()));
    }

    private boolean isWithinManagerSectionScope(
            AssessmentSession session, User actor, UUID organizationId, UUID branchId) {
        if (!authorizationService.hasPermission(
                actor.getId(), organizationId, branchId, INVIGILATOR_PERMISSION)) {
            return true;
        }
        try {
            assessmentAccess.requireVisibleSession(session, INVIGILATOR_PERMISSION);
            assessmentAccess.requireAllVisibleSessionSections(
                    session, assessmentAccess.scope(INVIGILATOR_PERMISSION));
            return true;
        } catch (ResourceNotFoundException outsidePermissionScope) {
            return false;
        }
    }

    private static void requireActiveActor(User actor) {
        if (!Boolean.TRUE.equals(actor.getIsActive()) || Boolean.TRUE.equals(actor.getIsArchived())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Only an active invigilator can operate this sitting.");
        }
    }
}
