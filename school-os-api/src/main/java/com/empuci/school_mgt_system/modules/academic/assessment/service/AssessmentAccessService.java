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
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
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

    private static final SectionScope UNRESTRICTED =
            new SectionScope(true, Set.of(), false, Set.of());

    private final AuthorizationService authorizationService;
    private final SecurityContextHelper security;
    private final ScheduleAccessService access;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentClassSectionRepository assessmentClassSectionRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final AssessmentSessionRepository assessmentSessionRepository;

    /**
     * Allowed class-section ids for a permission code. {@code unrestricted() == true} means the
     * caller has an organization-wide assignment or a grant without resource scopes. Subject
     * teachers are additionally limited to the exact section/subject pairs they teach.
     */
    public record SectionSubject(UUID sectionId, UUID subjectId) {
    }

    public record SectionScope(
            boolean unrestricted,
            Set<UUID> sectionIds,
            boolean subjectTeacherScoped,
            Set<SectionSubject> taughtSectionSubjects) {

        public SectionScope(boolean unrestricted, Set<UUID> sectionIds) {
            this(unrestricted, sectionIds, false, Set.of());
        }

        public boolean allows(UUID sectionId) {
            return unrestricted || (sectionId != null && sectionIds.contains(sectionId));
        }

        public boolean allows(UUID sectionId, UUID subjectId) {
            return allows(sectionId)
                    && (!subjectTeacherScoped || taughtSectionSubjects.contains(
                            new SectionSubject(sectionId, subjectId)));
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
        Set<SectionSubject> taughtSectionSubjects =
                activeSubjectTeachingAssignments(userId, orgId, branchId);
        boolean subjectTeacherScoped = !taughtSectionSubjects.isEmpty();
        ResourceAccess resourceAccess = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, permissionCode, ResourceType.CLASS_SECTION);
        if (resourceAccess == null || resourceAccess.unrestricted()) {
            return new SectionScope(true, Set.of(), subjectTeacherScoped, taughtSectionSubjects);
        }
        Set<UUID> ids = resourceAccess.resourceIds() == null
                ? Set.of() : Set.copyOf(resourceAccess.resourceIds());
        return new SectionScope(false, ids, subjectTeacherScoped, taughtSectionSubjects);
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
        Set<SectionSubject> taughtSectionSubjects = new LinkedHashSet<>();
        boolean unrestricted = false;
        boolean subjectTeacherScoped = false;
        for (String code : permissionCodes) {
            SectionScope one = scope(code);
            if (one.unrestricted() && !one.subjectTeacherScoped()) return UNRESTRICTED;
            unrestricted |= one.unrestricted();
            subjectTeacherScoped |= one.subjectTeacherScoped();
            ids.addAll(one.sectionIds());
            taughtSectionSubjects.addAll(one.taughtSectionSubjects());
        }
        return new SectionScope(unrestricted, ids, subjectTeacherScoped, taughtSectionSubjects);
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
        if (scope == null || (scope.unrestricted() && !scope.subjectTeacherScoped())) {
            return true;
        }
        return !visibleAssessmentSectionIds(assessment, scope).isEmpty();
    }

    public Set<UUID> visibleAssessmentSectionIds(Assessment assessment, SectionScope scope) {
        Set<UUID> assessmentSections = assessmentSectionIds(assessment);
        if (scope == null || (scope.unrestricted() && !scope.subjectTeacherScoped())) {
            return assessmentSections;
        }
        if (!scope.subjectTeacherScoped()) {
            return assessmentSections.stream().filter(scope::allows).collect(Collectors.toSet());
        }
        if (assessmentSessionRepository == null || assessment.getId() == null) {
            return Set.of();
        }
        return assessmentSessionRepository.findDetailedByAssessmentId(assessment.getId()).stream()
                .flatMap(session -> {
                    UUID subjectId = session.getSubject() == null
                            ? null : session.getSubject().getId();
                    return sessionSectionIds(session).stream()
                            .filter(sectionId -> scope.allows(sectionId, subjectId));
                })
                .filter(assessmentSections::contains)
                .collect(Collectors.toSet());
    }

    public void requireAllVisibleAssessmentSections(Assessment assessment, String permissionCode) {
        requireAllVisibleAssessmentSections(assessment, scope(permissionCode));
    }

    public void requireAllVisibleAssessmentSections(Assessment assessment, SectionScope scope) {
        Set<UUID> sectionIds = assessmentSectionIds(assessment);
        Set<UUID> visibleSectionIds = visibleAssessmentSectionIds(assessment, scope);
        boolean allSessionsVisible = true;
        if (scope != null && scope.subjectTeacherScoped()) {
            List<AssessmentSession> sessions = assessmentSessionRepository == null
                    || assessment.getId() == null
                    ? List.of()
                    : assessmentSessionRepository.findDetailedByAssessmentId(assessment.getId());
            allSessionsVisible = !sessions.isEmpty() && sessions.stream().allMatch(session -> {
                UUID subjectId = session.getSubject() == null
                        ? null : session.getSubject().getId();
                Set<UUID> sessionSections = sessionSectionIds(session);
                return !sessionSections.isEmpty()
                        && sessionSections.stream()
                                .allMatch(sectionId -> scope.allows(sectionId, subjectId));
            });
        }
        if (!(scope.unrestricted() && !scope.subjectTeacherScoped())
                && (!allSessionsVisible || sectionIds.isEmpty()
                || sectionIds.stream().anyMatch(sectionId -> !visibleSectionIds.contains(sectionId)))) {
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
        UUID subjectId = session.getSubject() == null ? null : session.getSubject().getId();
        if (!(scope.unrestricted() && !scope.subjectTeacherScoped())
                && (sectionIds.isEmpty()
                || sectionIds.stream().anyMatch(sectionId -> !scope.allows(sectionId, subjectId)))) {
            throw notFound("Assessment session not found.");
        }
    }

    public boolean isVisibleSession(AssessmentSession session, SectionScope scope) {
        if (scope == null || (scope.unrestricted() && !scope.subjectTeacherScoped())) {
            return true;
        }
        UUID subjectId = session.getSubject() == null ? null : session.getSubject().getId();
        return sessionSectionIds(session).stream()
                .anyMatch(sectionId -> scope.allows(sectionId, subjectId));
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
        return isVisibleCandidate(candidate, scope, candidate.getSession());
    }

    public boolean isVisibleCandidate(
            AssessmentCandidate candidate, SectionScope scope, AssessmentSession session) {
        if (scope == null || (scope.unrestricted() && !scope.subjectTeacherScoped())) {
            return true;
        }
        UUID sectionId = studentSectionId(candidate);
        if (session == null) {
            return !scope.subjectTeacherScoped() && scope.allows(sectionId);
        }
        UUID subjectId = session.getSubject() == null ? null : session.getSubject().getId();
        return scope.allows(sectionId, subjectId);
    }

    /** Candidates are snapshotted per session; a scoped caller sees only students in their sections. */
    public List<AssessmentCandidate> visibleCandidates(
            Collection<AssessmentCandidate> candidates, String permissionCode) {
        return filterCandidates(candidates, scope(permissionCode));
    }

    public List<AssessmentCandidate> visibleCandidates(
            Collection<AssessmentCandidate> candidates,
            String permissionCode,
            AssessmentSession session) {
        return filterCandidates(candidates, scope(permissionCode), session);
    }

    public static List<AssessmentCandidate> filterCandidates(
            Collection<AssessmentCandidate> candidates, SectionScope scope) {
        return filterCandidates(candidates, scope, null);
    }

    public static List<AssessmentCandidate> filterCandidates(
            Collection<AssessmentCandidate> candidates,
            SectionScope scope,
            AssessmentSession session) {
        if (candidates == null || scope == null
                || (scope.unrestricted() && !scope.subjectTeacherScoped())) {
            return candidates == null ? List.of() : List.copyOf(candidates);
        }
        return candidates.stream()
                .filter(Objects::nonNull)
                .filter(candidate -> {
                    AssessmentSession candidateSession =
                            session == null ? candidate.getSession() : session;
                    return candidateSession == null
                            ? !scope.subjectTeacherScoped()
                                && scope.allows(studentSectionId(candidate))
                            : scope.allows(studentSectionId(candidate),
                                candidateSession.getSubject() == null
                                        ? null : candidateSession.getSubject().getId());
                })
                .toList();
    }

    private static UUID studentSectionId(AssessmentCandidate candidate) {
        StudentProfile student = candidate.getStudentProfile();
        return student == null || student.getCurrentClassSection() == null
                ? null : student.getCurrentClassSection().getId();
    }

    private Set<SectionSubject> activeSubjectTeachingAssignments(
            UUID userId, UUID organizationId, UUID branchId) {
        if (classSectionSubjectRepository == null || userId == null
                || organizationId == null || branchId == null) {
            return Set.of();
        }
        List<ClassSectionSubject> assignments =
                classSectionSubjectRepository.findByTeacherId(userId);
        if (assignments == null) {
            return Set.of();
        }
        return assignments.stream()
                .filter(Objects::nonNull)
                .map(assignment -> {
                    ClassSection section = assignment.getClassSection();
                    var subject = assignment.getSubject();
                    if (section == null || section.getOrganization() == null
                            || section.getBranch() == null || !Boolean.TRUE.equals(section.getIsActive())
                            || subject == null || subject.getOrganization() == null
                            || !Boolean.TRUE.equals(subject.getIsActive())
                            || !organizationId.equals(section.getOrganization().getId())
                            || !branchId.equals(section.getBranch().getId())
                            || !organizationId.equals(subject.getOrganization().getId())
                            || section.getId() == null || subject.getId() == null) {
                        return null;
                    }
                    return new SectionSubject(section.getId(), subject.getId());
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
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
