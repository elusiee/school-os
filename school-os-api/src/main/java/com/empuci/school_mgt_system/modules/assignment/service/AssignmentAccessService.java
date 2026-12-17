package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTargetRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Single place for tenant, branch and RBAC fences. Client-supplied ids are only ever resolved
 * through these methods; an unauthorized object looks exactly like a missing one.
 */
@Service
@RequiredArgsConstructor
public class AssignmentAccessService {

    private final AssignmentRepository assignments;
    private final AssignmentRecipientRepository recipientRepository;
    private final AssignmentTargetRepository targets;
    private final UserRepository users;
    private final BranchRepository branches;
    private final ClassesRepository classes;
    private final ClassSectionRepository sections;
    private final ClassSectionSubjectRepository sectionSubjects;
    private final SubjectRepository subjects;
    private final AcademicSessionRepository sessions;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper security;

    public UUID orgId() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) id = security.getAuthenticatedOrganizationId();
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return id;
    }

    public UUID branchId() {
        return BranchContext.getBranchId();
    }

    public UUID userId() {
        UUID id = security.getAuthenticatedUserId();
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        return id;
    }

    public User actor() {
        return users.findById(userId())
                .filter(u -> u.getOrganization() != null && orgId().equals(u.getOrganization().getId()))
                .orElseThrow(() -> notFound("User not found"));
    }

    public Branch branch(UUID id) {
        if (id == null) return null;
        return branches.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Branch not found"));
    }

    public Subject subject(UUID id) {
        if (id == null) return null;
        return subjects.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Subject not found"));
    }

    public AcademicSession academicSession(UUID id) {
        return sessions.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Academic session not found"));
    }

    public ClassSection section(UUID id) {
        return sections.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Class section not found"));
    }

    public boolean hasOrganizationPermission(String code) {
        return authorizationService.hasOrganizationPermission(userId(), orgId(), branchId(), code);
    }

    public boolean hasPermission(String code) {
        return authorizationService.hasPermission(userId(), orgId(), branchId(), code);
    }

    /** School-wide and branch-wide audiences are an organizational capability. */
    public void requireOrganizationPermission(String code) {
        if (!hasOrganizationPermission(code)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organization-wide assignment access is required");
        }
    }

    /**
     * Ids a resource-scoped caller may list. null means "no extra fence" (organization-wide
     * or unrestricted permission inside the active branch). School/branch-wide assignments
     * have no eligible resource ids and are therefore absent for scoped users.
     */
    public Set<UUID> visibleAssignmentIds(String permission) {
        if (isUnrestricted(permission)) return null;
        Set<UUID> resourceIds = new java.util.HashSet<>();
        Set<UUID> allowedSections = allowedIds(permission, ResourceType.CLASS_SECTION);
        resourceIds.addAll(allowedSections);
        // A class assignment is also visible to teachers of any of its sections.
        for (ClassSection section : sections.findAllById(allowedSections)) {
            if (section.getClasses() != null) resourceIds.add(section.getClasses().getId());
        }
        for (ResourceType type : List.of(ResourceType.CLASS, ResourceType.SUBJECT, ResourceType.STUDENT)) {
            resourceIds.addAll(allowedIds(permission, type));
        }
        if (resourceIds.isEmpty()) return Set.of();
        return new java.util.HashSet<>(targets.findAssignmentIdsByTargets(
                List.of(AssignmentTargetType.CLASS_SECTION, AssignmentTargetType.CLASS,
                        AssignmentTargetType.SUBJECT, AssignmentTargetType.STUDENT), resourceIds));
    }

    /** An ORGANIZATION-scope assignment or an unscoped BRANCH assignment allows the whole scope. */
    public boolean isUnrestricted(String permission) {
        return hasOrganizationPermission(permission)
                || authorizationService.getAccessibleResourceIds(
                        userId(), orgId(), branchId(), permission, ResourceType.CLASS_SECTION).unrestricted();
    }

    /**
     * Per-student gate used by roster/stats/tracking. Knowing an assignment is visible is not
     * enough: its audience may span sections the caller was never assigned to.
     */
    public boolean canAccessStudent(String permission, UUID studentId, UUID sectionId) {
        if (isUnrestricted(permission)) return true;
        if (studentId != null && allowedIds(permission, ResourceType.STUDENT).contains(studentId)) return true;
        if (sectionId == null) return false;
        if (allowedIds(permission, ResourceType.CLASS_SECTION).contains(sectionId)) return true;
        ClassSection section = sections.findByIdAndOrganizationId(sectionId, orgId()).orElse(null);
        if (section != null && section.getClasses() != null
                && allowedIds(permission, ResourceType.CLASS).contains(section.getClasses().getId())) {
            return true;
        }
        Set<UUID> allowedSubjects = allowedIds(permission, ResourceType.SUBJECT);
        for (ClassSectionSubject link : sectionSubjects.findByClassSectionId(sectionId)) {
            if (link.getSubject() != null && allowedSubjects.contains(link.getSubject().getId())
                    && link.getTeacher() != null && userId().equals(link.getTeacher().getId())) {
                return true;
            }
        }
        return false;
    }

    public Assignment requireAssignment(UUID id, String permission) {
        Assignment assignment = assignments.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Assignment not found"));
        UUID activeBranch = branchId();
        if (activeBranch != null && assignment.getBranch() != null
                && !activeBranch.equals(assignment.getBranch().getId())) {
            throw notFound("Assignment not found");
        }
        if (!canAccess(assignment, permission)) {
            throw notFound("Assignment not found");
        }
        return assignment;
    }

    /** No visibility check: used internally after the parent relationship has been verified. */
    public Assignment requireLinkedAssignment(UUID id, UUID studentId) {
        Assignment assignment = assignments.findByIdAndOrganizationId(id, orgId())
                .orElseThrow(() -> notFound("Assignment not found"));
        if (assignment.getStatus() == com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus.DRAFT
                || !recipientRepositoryExists(assignment.getId(), studentId)) {
            throw notFound("Assignment not found");
        }
        return assignment;
    }

    private boolean recipientRepositoryExists(UUID assignmentId, UUID studentId) {
        return recipientRepository.existsByAssignmentIdAndStudentProfileId(assignmentId, studentId);
    }

    private boolean canAccess(Assignment assignment, String permission) {
        if (isUnrestricted(permission)) return true;
        AssignmentAudience audience = assignment.getAudience();
        if (audience == AssignmentAudience.SCHOOL || audience == AssignmentAudience.BRANCH) {
            return false;
        }
        Set<UUID> allowedSections = allowedIds(permission, ResourceType.CLASS_SECTION);
        Set<UUID> allowedClasses = allowedIds(permission, ResourceType.CLASS);
        Set<UUID> allowedSubjects = allowedIds(permission, ResourceType.SUBJECT);
        Set<UUID> allowedStudents = allowedIds(permission, ResourceType.STUDENT);

        if (audience == AssignmentAudience.CLASS_SECTIONS) {
            return assignment.getTargets().stream()
                    .filter(t -> t.getTargetType() == AssignmentTargetType.CLASS_SECTION)
                    .anyMatch(t -> allowedSections.contains(t.getTargetId()));
        }
        for (AssignmentTarget target : assignment.getTargets()) {
            switch (target.getTargetType()) {
                case CLASS_SECTION -> {
                    if (allowedSections.contains(target.getTargetId())) return true;
                }
                case CLASS -> {
                    if (allowedClasses.contains(target.getTargetId())) return true;
                    // A teacher of any section of the class is within their assignment.
                    if (sections.findByClassesId(target.getTargetId()).stream()
                            .anyMatch(s -> allowedSections.contains(s.getId()))) return true;
                }
                case SUBJECT -> {
                    if (allowedSubjects.contains(target.getTargetId())) return true;
                }
                case STUDENT -> {
                    if (allowedStudents.contains(target.getTargetId())) return true;
                }
                default -> {
                    // BRANCH targets need organization scope, already handled above.
                }
            }
        }
        return false;
    }

    private Set<UUID> allowedIds(String permission, ResourceType type) {
        return authorizationService.getAccessibleResourceIds(
                userId(), orgId(), branchId(), permission, type).resourceIds();
    }

    /** Validates a single target id against both the tenant and the caller's resource grants. */
    public void requireTargetAccess(AssignmentTargetType type, UUID targetId, String permission) {
        if (targetId == null) throw notFound("Assignment target not found");
        switch (type) {
            case BRANCH -> {
                Branch target = branch(targetId);
                if (branchId() != null && !branchId().equals(target.getId()) && !hasOrganizationPermission(permission)) {
                    throw notFound("Branch not found");
                }
            }
            case CLASS -> {
                if (classes.findByIdAndOrganizationId(targetId, orgId()).isEmpty()) {
                    throw notFound("Class not found");
                }
                if (!hasResource(permission, ResourceType.CLASS, targetId)
                        && sections.findByClassesId(targetId).stream().noneMatch(
                                s -> hasResource(permission, ResourceType.CLASS_SECTION, s.getId()))) {
                    throw notFound("Class not found");
                }
            }
            case CLASS_SECTION -> {
                section(targetId);
                if (!hasResource(permission, ResourceType.CLASS_SECTION, targetId)) {
                    throw notFound("Class section not found");
                }
            }
            case SUBJECT -> {
                subject(targetId);
                if (!hasResource(permission, ResourceType.SUBJECT, targetId)) {
                    throw notFound("Subject not found");
                }
            }
            case STUDENT -> {
                if (!hasResource(permission, ResourceType.STUDENT, targetId)) {
                    throw notFound("Student not found");
                }
            }
        }
    }

    private boolean hasResource(String permission, ResourceType type, UUID id) {
        return authorizationService.hasResourceAccess(userId(), orgId(), branchId(), permission, type, id);
    }

    public boolean canAccessTarget(AssignmentTargetType type, UUID targetId, String permission) {
        if (isUnrestricted(permission)) return true;
        return switch (type) {
            case CLASS_SECTION -> hasResource(permission, ResourceType.CLASS_SECTION, targetId);
            case CLASS -> hasResource(permission, ResourceType.CLASS, targetId)
                    || sections.findByClassesId(targetId).stream()
                    .anyMatch(section -> hasResource(permission, ResourceType.CLASS_SECTION, section.getId()));
            case SUBJECT -> hasResource(permission, ResourceType.SUBJECT, targetId);
            case STUDENT -> hasResource(permission, ResourceType.STUDENT, targetId);
            case BRANCH -> false;
        };
    }

    public void requireSectionSubject(UUID sectionId, UUID subjectId, String permission) {
        ClassSection section = section(sectionId);
        Subject subject = subject(subjectId);
        if (sectionSubjects.findByClassSectionIdAndSubjectId(section.getId(), subject.getId()).isEmpty()) {
            throw notFound("Subject is not taught in this class section");
        }
        if (!hasResource(permission, ResourceType.CLASS_SECTION, sectionId)) {
            throw notFound("Class section not found");
        }
    }

    public List<ClassSection> sectionsOfClass(UUID classId) {
        return sections.findByClassesId(classId);
    }

    public ResourceNotFoundException notFound(String message) {
        return new ResourceNotFoundException(message);
    }
}
