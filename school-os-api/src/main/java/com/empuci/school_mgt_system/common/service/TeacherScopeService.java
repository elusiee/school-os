package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Derives a teacher's resource scopes from their real subject-teaching allocations
 * ({@code class_section_subjects.teacher_id}) instead of from the role name alone.
 *
 * <p>Class Teacher appointments ({@code class_sections.class_teacher_id}) are deliberately NOT
 * handled here. An appointment is not a role: its access is calculated independently by
 * {@code AuthorizationService} and is never materialised as role-assignment scope rows. Subject
 * teaching and Class Teacher appointment are separate relationships.
 *
 * <p>The derived ids are added to BRANCH-scoped assignments that carry classroom permissions.
 * ORGANIZATION-scoped assignments are deliberately left alone: they are unrestricted org-wide by
 * design. Rows marked DERIVED are pruned when the teaching assignment is removed; rows a school
 * admin granted manually (source MANUAL) are never removed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeacherScopeService {

    /**
     * Permissions whose holder needs the resources they actually teach or mentor.
     * Must stay aligned with AuthorizationService.CLASSROOM_RESOURCE_SCOPED_PERMISSIONS so that
     * BRANCH-scoped assignments do not fail closed when a classroom permission is present.
     * Sync only adds CLASS_SECTION/CLASS/SUBJECT scopes justified by real subject-teaching
     * allocations; it never grants access without a relationship.
     */
    private static final Set<String> CLASSROOM_PERMISSIONS = Set.of(
            "STUDENT_VIEW", "STUDENT_UPDATE", "STUDENT_EXPORT",
            "PARENT_VIEW",
            "ATTENDANCE_VIEW", "ATTENDANCE_MARK", "ATTENDANCE_UPDATE",
            "ASSESSMENT_VIEW", "ASSESSMENT_SCHEDULE_VIEW",
            "ASSESSMENT_CREATE", "ASSESSMENT_UPDATE", "ASSESSMENT_DELETE",
            "ASSESSMENT_MANAGE_CANDIDATES", "ASSESSMENT_MANAGE_INVIGILATORS",
            "ASSESSMENT_ATTEMPT_RESET", "ASSESSMENT_MARK_SUBMIT",
            "ASSESSMENT_MODERATE_RESULTS", "ASSESSMENT_APPROVE_RESULTS",
            "ASSESSMENT_PUBLISH_RESULTS", "ASSESSMENT_CORRECT_RESULTS",
            "SCORE_VIEW", "SCORE_CREATE", "SCORE_UPDATE", "SCORE_SUBMIT", "SCORE_UPLOAD",
            "RESULT_VIEW", "RESULT_UPDATE", "RESULT_GENERATE",
            "ASSIGNMENT_VIEW", "ASSIGNMENT_VIEW_REPORTS", "ASSIGNMENT_CREATE", "ASSIGNMENT_UPDATE",
            "ASSIGNMENT_PUBLISH", "ASSIGNMENT_TRACK", "ASSIGNMENT_SCORE",
            "TIMETABLE_VIEW", "TIMETABLE_MANAGE",
            "REPORT_CARD_TEMPLATE_VIEW", "REPORT_CARD_CUSTOM_DATA_ENTRY",
            "LESSON_NOTE_VIEW", "LESSON_NOTE_CREATE", "LESSON_NOTE_UPDATE", "LESSON_NOTE_SUBMIT",
            "LESSON_NOTE_REVIEW", "LESSON_NOTE_APPROVE",
            "CURRICULUM_VIEW",
            "SCHEME_OF_WORK_VIEW",
            "CURRICULUM_PROGRESS_VIEW",
            "CURRICULUM_PROGRESS_UPDATE",
            "CURRICULUM_PROGRESS_HISTORY_VIEW",
            "CLASS_VIEW", "CLASS_SECTION_VIEW"
    );

    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final ClassesRepository classesRepository;
    private final SubjectRepository subjectRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final AssignmentResourceScopeRepository assignmentResourceScopeRepository;

    /**
     * Resource ids derivable from the teacher's subject-teaching allocations only. Class Teacher
     * appointments never contribute. Every lookup is restricted to the given organization and
     * active branch; duplicates collapse because a section can hold several allocations.
     */
    @Transactional(readOnly = true)
    public Map<ResourceType, Set<UUID>> deriveScopes(UUID userId, UUID organizationId, UUID branchId) {
        Set<UUID> sectionIds = new HashSet<>();
        Set<UUID> classIds = new HashSet<>();
        Set<UUID> subjectIds = new HashSet<>();

        if (userId != null && organizationId != null && branchId != null) {
            List<ClassSectionSubject> allocations = classSectionSubjectRepository.findByTeacherId(userId);
            if (allocations != null) {
                for (ClassSectionSubject allocation : allocations) {
                    if (allocation == null || !isInScope(allocation.getClassSection(), organizationId, branchId)) {
                        continue;
                    }
                    sectionIds.add(allocation.getClassSection().getId());
                    addClass(allocation.getClassSection().getClasses(), organizationId, classIds);
                    addSubject(allocation.getSubject(), organizationId, subjectIds);
                }
            }
        }

        return Map.of(
                ResourceType.CLASS_SECTION, Set.copyOf(sectionIds),
                ResourceType.CLASS, Set.copyOf(classIds),
                ResourceType.SUBJECT, Set.copyOf(subjectIds)
        );
    }

    /**
     * Adds missing derived scope rows to the user's BRANCH-scoped assignments that carry classroom
     * permissions, and removes DERIVED rows that are no longer backed by a teaching assignment.
     * MANUAL rows granted by a school admin are never removed.
     *
     * @return the number of scope rows inserted
     */
    @Transactional
    public int syncScopes(UUID userId, UUID organizationId, UUID branchId) {
        if (userId == null || organizationId == null || branchId == null) {
            return 0;
        }

        Map<ResourceType, Set<UUID>> derived = deriveScopes(userId, organizationId, branchId);
        Set<String> expected = new HashSet<>();
        for (Map.Entry<ResourceType, Set<UUID>> entry : derived.entrySet()) {
            for (UUID resourceId : entry.getValue()) {
                expected.add(entry.getKey().name() + ":" + resourceId);
            }
        }
        List<UserRoleAssignment> assignments =
                userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, organizationId);
        if (assignments == null || assignments.isEmpty()) {
            return 0;
        }

        int added = 0;
        for (UserRoleAssignment assignment : assignments) {
            if (assignment == null
                    || assignment.getScopeType() != ScopeType.BRANCH
                    || !branchId.equals(assignment.getBranchId())
                    || !hasClassroomPermission(assignment)) {
                continue;
            }

            List<AssignmentResourceScope> existing = existingScopes(assignment.getId());
            Set<String> keys = new HashSet<>();
            for (AssignmentResourceScope scope : existing) {
                if (scope == null || scope.getResourceType() == null || scope.getResourceId() == null) continue;
                String key = scope.getResourceType().name() + ":" + scope.getResourceId();
                keys.add(key);
                if ("DERIVED".equals(scope.getSource()) && !expected.contains(key)) {
                    assignmentResourceScopeRepository.delete(scope);
                }
            }
            for (String key : expected) {
                if (!keys.add(key)) continue;
                int separator = key.indexOf(':');
                ResourceType type = ResourceType.valueOf(key.substring(0, separator));
                UUID resourceId = UUID.fromString(key.substring(separator + 1));
                assignmentResourceScopeRepository.save(AssignmentResourceScope.builder()
                        .assignment(assignment)
                        .resourceType(type)
                        .resourceId(resourceId)
                        .source("DERIVED")
                        .createdAt(Instant.now())
                        .build());
                added++;
            }
        }

        if (added > 0) {
            log.debug("Derived {} teacher resource scopes for user [{}] in branch [{}]",
                    added, userId, branchId);
        }
        return added;
    }

    private List<AssignmentResourceScope> existingScopes(UUID assignmentId) {
        if (assignmentId == null) return List.of();
        List<AssignmentResourceScope> scopes = assignmentResourceScopeRepository.findByAssignmentId(assignmentId);
        return scopes == null ? List.of() : scopes;
    }

    private boolean hasClassroomPermission(UserRoleAssignment assignment) {
        if (assignment.getRole() == null || assignment.getRole().getRolePermissions() == null) {
            return false;
        }
        return assignment.getRole().getRolePermissions().stream()
                .filter(rolePermission -> rolePermission != null && rolePermission.getPermission() != null)
                .map(RolePermission::getPermission)
                .anyMatch(permission -> permission.getCode() != null
                        && CLASSROOM_PERMISSIONS.contains(permission.getCode()));
    }

    private boolean isInScope(ClassSection section, UUID organizationId, UUID branchId) {
        return section != null
                && section.getOrganization() != null
                && organizationId.equals(section.getOrganization().getId())
                && section.getBranch() != null
                && branchId.equals(section.getBranch().getId());
    }

    private void addClass(Classes classes, UUID organizationId, Set<UUID> classIds) {
        if (classes == null || classes.getId() == null) {
            return;
        }
        // Re-resolve inside the tenant so a stale relation can never leak a class of another org.
        classesRepository.findByIdAndOrganizationId(classes.getId(), organizationId)
                .ifPresent(resolved -> classIds.add(resolved.getId()));
    }

    private void addSubject(Subject subject, UUID organizationId, Set<UUID> subjectIds) {
        if (subject == null || subject.getId() == null) {
            return;
        }
        subjectRepository.findByIdAndOrganizationId(subject.getId(), organizationId)
                .ifPresent(resolved -> subjectIds.add(resolved.getId()));
    }
}
