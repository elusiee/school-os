package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentClassSection;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Assessment-scoped RBAC fence. Permission codes are checked by {@code AuthorizationEvaluator}
 * at the controller boundary; this service applies the second and third steps of the
 * authorization order: organization-wide assignments and unrestricted (branch-wide) grants
 * pass through, while resource-scoped callers may only reach sections in their grant set.
 *
 * <p>An invisible object is reported as missing (404), matching the project convention for
 * tenant/branch fencing, rather than as an authorization error that would reveal its existence.
 */
@Service
@RequiredArgsConstructor
public class AssessmentAccessService {

    public static final String VIEW_PERMISSION = "ASSESSMENT_VIEW";
    public static final String CANDIDATE_PERMISSION = "ASSESSMENT_MANAGE_CANDIDATES";
    public static final String INVIGILATOR_PERMISSION = "ASSESSMENT_MANAGE_INVIGILATORS";

    private static final SectionScope UNRESTRICTED = new SectionScope(true, Set.of());

    private final AuthorizationService authorizationService;
    private final SecurityContextHelper security;
    private final ScheduleAccessService access;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentClassSectionRepository assessmentClassSectionRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;

    /**
     * Allowed class-section ids for a permission code. {@code unrestricted() == true} means the
     * caller has an organization-wide assignment or a grant without resource scopes; such a
     * caller keeps the existing branch-wide behaviour.
     */
    public record SectionScope(boolean unrestricted, Set<UUID> sectionIds) {

        public boolean allows(UUID sectionId) {
            return unrestricted || (sectionId != null && sectionIds.contains(sectionId));
        }

        public boolean allowsAny(Collection<UUID> ids) {
            return unrestricted || ids.stream().anyMatch(this::allows);
        }
    }

    public SectionScope scope(String permissionCode) {
        // The legacy AssessmentService constructor used by older unit tests has no security
        // context; keep those callers at the pre-existing (unrestricted) behaviour.
        if (authorizationService == null || security == null) {
            return UNRESTRICTED;
        }
        UUID userId = security.getAuthenticatedUserId();
        UUID orgId = access.organizationId();
        UUID branchId = access.branchId();
        if (authorizationService.hasOrganizationPermission(userId, orgId, branchId, permissionCode)) {
            return UNRESTRICTED;
        }
        ResourceAccess resourceAccess = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, permissionCode, ResourceType.CLASS_SECTION);
        if (resourceAccess == null || resourceAccess.unrestricted()) {
            return UNRESTRICTED;
        }
        Set<UUID> ids = resourceAccess.resourceIds() == null
                ? Set.of() : Set.copyOf(resourceAccess.resourceIds());
        return new SectionScope(false, ids);
    }

    /**
     * Union of several permission codes. A user may hold different codes through different role
     * assignments; one unrestricted (or organization-scope) grant must not be weakened by another.
     */
    public SectionScope scopeAny(String... permissionCodes) {
        if (authorizationService == null || security == null || permissionCodes.length == 0) {
            return UNRESTRICTED;
        }
        Set<UUID> ids = new LinkedHashSet<>();
        for (String code : permissionCodes) {
            SectionScope one = scope(code);
            if (one.unrestricted()) return UNRESTRICTED;
            ids.addAll(one.sectionIds());
        }
        return new SectionScope(false, ids);
    }

    /** Loads an assessment with tenant/branch checks and requires at least one visible section. */
    public Assessment requireVisibleAssessment(UUID assessmentId, String permissionCode) {
        Assessment assessment = assessmentRepository.findByIdAndBranchId(assessmentId, access.branchId())
                .orElseThrow(() -> notFound("Assessment not found on this branch."));
        if (assessment.getOrganization() == null
                || !access.organizationId().equals(assessment.getOrganization().getId())) {
            throw notFound("Assessment not found on this branch.");
        }
        requireVisibleAssessment(assessment, permissionCode);
        return assessment;
    }

    public void requireVisibleAssessment(Assessment assessment, String permissionCode) {
        requireVisibleAssessment(assessment, scope(permissionCode));
    }

    public void requireVisibleAssessment(Assessment assessment, SectionScope scope) {
        if (!isVisible(assessment, scope)) {
            throw notFound("Assessment not found on this branch.");
        }
    }

    public boolean isVisible(Assessment assessment, SectionScope scope) {
        return scope.unrestricted() || scope.allowsAny(assessmentSectionIds(assessment));
    }

    public void requireAllVisibleAssessmentSections(Assessment assessment, String permissionCode) {
        requireAllVisibleAssessmentSections(assessment, scope(permissionCode));
    }

    public void requireAllVisibleAssessmentSections(Assessment assessment, SectionScope scope) {
        Set<UUID> sectionIds = assessmentSectionIds(assessment);
        if (!scope.unrestricted()
                && (sectionIds.isEmpty() || sectionIds.stream().anyMatch(sectionId -> !scope.allows(sectionId)))) {
            throw notFound("Assessment not found on this branch.");
        }
    }

    public void requireVisibleSession(AssessmentSession session, String permissionCode) {
        requireVisibleSession(session, scope(permissionCode));
    }

    public void requireVisibleSession(AssessmentSession session, SectionScope scope) {
        if (!isVisibleSession(session, scope)) {
            throw notFound("Assessment session not found.");
        }
    }

    public void requireAllVisibleSessionSections(AssessmentSession session, SectionScope scope) {
        Set<UUID> sectionIds = sessionSectionIds(session);
        if (!scope.unrestricted()
                && (sectionIds.isEmpty() || sectionIds.stream().anyMatch(sectionId -> !scope.allows(sectionId)))) {
            throw notFound("Assessment session not found.");
        }
    }

    public boolean isVisibleSession(AssessmentSession session, SectionScope scope) {
        return scope.unrestricted() || scope.allowsAny(sessionSectionIds(session));
    }

    public void requireVisibleCandidate(AssessmentCandidate candidate, String permissionCode) {
        SectionScope scope = scope(permissionCode);
        requireVisibleCandidate(candidate, scope);
    }

    public void requireVisibleCandidate(AssessmentCandidate candidate, SectionScope scope) {
        if (!isVisibleCandidate(candidate, scope)) {
            throw notFound("Candidate allocation not found.");
        }
    }

    public boolean isVisibleCandidate(AssessmentCandidate candidate, SectionScope scope) {
        return scope.unrestricted() || scope.allows(studentSectionId(candidate));
    }

    /** Candidates are snapshotted per session; a scoped caller sees only students in their sections. */
    public List<AssessmentCandidate> visibleCandidates(
            Collection<AssessmentCandidate> candidates, String permissionCode) {
        return filterCandidates(candidates, scope(permissionCode));
    }

    public static List<AssessmentCandidate> filterCandidates(
            Collection<AssessmentCandidate> candidates, SectionScope scope) {
        if (candidates == null || scope == null || scope.unrestricted()) {
            return candidates == null ? List.of() : List.copyOf(candidates);
        }
        return candidates.stream()
                .filter(Objects::nonNull)
                .filter(candidate -> scope.allows(studentSectionId(candidate)))
                .toList();
    }

    private static UUID studentSectionId(AssessmentCandidate candidate) {
        StudentProfile student = candidate.getStudentProfile();
        return student == null || student.getCurrentClassSection() == null
                ? null : student.getCurrentClassSection().getId();
    }

    private Set<UUID> assessmentSectionIds(Assessment assessment) {
        Collection<AssessmentClassSection> links = assessment.getClassSections();
        if (links == null || links.isEmpty()) {
            links = assessmentClassSectionRepository.findByAssessmentId(assessment.getId());
        }
        if (links == null) {
            return Set.of();
        }
        return links.stream()
                .filter(Objects::nonNull)
                .map(AssessmentClassSection::getClassSection)
                .filter(Objects::nonNull)
                .map(ClassSection::getId)
                .collect(Collectors.toSet());
    }

    private Set<UUID> sessionSectionIds(AssessmentSession session) {
        Collection<AssessmentSessionClass> links = session.getClassSections();
        if ((links == null || links.isEmpty()) && session.getId() != null) {
            links = new LinkedHashSet<>(sessionClassRepository.findBySessionId(session.getId()));
        }
        if (links == null) {
            return Set.of();
        }
        return links.stream()
                .filter(Objects::nonNull)
                .map(AssessmentSessionClass::getClassSection)
                .filter(Objects::nonNull)
                .map(ClassSection::getId)
                .collect(Collectors.toSet());
    }

    private ResourceNotFoundException notFound(String message) {
        return new ResourceNotFoundException(message);
    }
}
