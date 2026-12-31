package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.identity.dto.response.*;
import com.empuci.school_mgt_system.modules.identity.entity.*;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthorizationService {

    static final String CLASS_TEACHER_APPOINTMENT_SOURCE = "CLASS_TEACHER_APPOINTMENT";
    static final List<String> CLASS_TEACHER_APPOINTMENT_PERMISSIONS = List.of(
            "DASHBOARD_VIEW",
            "CLASS_VIEW",
            "CLASS_SECTION_VIEW",
            "STUDENT_VIEW",
            "ATTENDANCE_VIEW",
            "ATTENDANCE_MARK",
            "ATTENDANCE_UPDATE",
            "ASSESSMENT_VIEW",
            "ASSESSMENT_SCHEDULE_VIEW",
            "SCORE_VIEW",
            "RESULT_VIEW",
            "ASSIGNMENT_VIEW",
            "ASSIGNMENT_TRACK",
            "TIMETABLE_VIEW",
            "REPORT_CARD_TEMPLATE_VIEW",
            "REPORT_CARD_CUSTOM_DATA_ENTRY",
            "ANNOUNCEMENT_VIEW",
            "MESSAGE_VIEW",
            "MESSAGE_SEND",
            "NOTIFICATION_VIEW"
    );
    private static final Set<String> CLASS_TEACHER_APPOINTMENT_PERMISSION_SET =
            Set.copyOf(CLASS_TEACHER_APPOINTMENT_PERMISSIONS);

    /**
     * Sensitive safeguarding, dietary, driver-document and emergency override permissions that
     * must NEVER be satisfied by the SCHOOL_OWNER wildcard bypass (ADR-04 / D4). A School Owner
     * must hold an explicit non-owner role grant to access them, and every access is audited.
     */
    private static final Set<String> EXPLICIT_GRANT_ONLY_PERMISSIONS = Set.of(
            "HOSTEL_WELFARE_VIEW",
            "HOSTEL_WELFARE_CREATE",
            "HOSTEL_WELFARE_UPDATE",
            "HOSTEL_WELFARE_ATTACHMENT_VIEW",
            "HOSTEL_WELFARE_ATTACHMENT_MANAGE",
            "HOSTEL_WELFARE_EXPORT",
            "HOSTEL_DIETARY_VIEW",
            "HOSTEL_DIETARY_MANAGE",
            "TRANSPORT_STAFF_DOC_VIEW",
            "TRANSPORT_STAFF_DOC_MANAGE",
            "TRANSPORT_PASSENGER_OVERRIDE",
            "TRANSPORT_TRIP_EMERGENCY_CLOSE"
    );

    /**
     * Trip execution permissions that must NEVER be satisfied by SCHOOL_OWNER wildcard bypass
     * and additionally require an active domain assignment verified by the caller (ADR-03 / ADR-04).
     */
    private static final Set<String> ASSIGNMENT_BOUND_PERMISSIONS = Set.of(
            "TRANSPORT_TRIP_OPERATE",
            "TRANSPORT_PASSENGER_SCAN",
            "TRANSPORT_TELEMETRY_SUBMIT"
    );

    public static boolean isExplicitGrantOnlyPermission(String permissionCode) {
        return permissionCode != null && EXPLICIT_GRANT_ONLY_PERMISSIONS.contains(permissionCode);
    }

    public static boolean isAssignmentBoundPermission(String permissionCode) {
        return permissionCode != null && ASSIGNMENT_BOUND_PERMISSIONS.contains(permissionCode);
    }

    private static boolean allowsSchoolOwnerBypass(String permissionCode) {
        return permissionCode != null
                && !"PARENT_PORTAL_VIEW".equals(permissionCode)
                && !EXPLICIT_GRANT_ONLY_PERMISSIONS.contains(permissionCode)
                && !ASSIGNMENT_BOUND_PERMISSIONS.contains(permissionCode);
    }

    private final UserRoleAssignmentRepository assignmentRepository;
    private final AssignmentResourceScopeRepository resourceScopeRepository;
    private final ClassSectionRepository classSectionRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PermissionRepository permissionRepository;

//    public AuthorizationResponse getAuthorization(
//            UUID userId,
//            UUID organizationId
//    ) {
//
//        List<UserRoleAssignment> assignments =
//                assignmentRepository.findAllAuthorizationAssignments(
//                        userId,
//                        organizationId
//                );
//
//        List<AuthorizationAssignment> result =
//                assignments.stream()
//                        .map(this::toAuthorizationAssignment)
//                        .toList();
//
//        return new AuthorizationResponse(
//                userId,
//                organizationId,
//                result
//        );
//    }

    public AuthorizationResponse getAuthorization(
            UUID userId,
            UUID organizationId
    ) {
        List<UserRoleAssignment> assignments =
                assignmentRepository.findAllAuthorizationAssignments(
                        userId, organizationId);

        List<UUID> assignmentIds = assignments.stream()
                .map(UserRoleAssignment::getId)
                .toList();

        Map<UUID, List<AssignmentResourceScope>> scopesByAssignment =
                assignmentIds.isEmpty()
                        ? Map.of()
                        : resourceScopeRepository.findByAssignment_IdIn(assignmentIds)
                        .stream()
                        .collect(Collectors.groupingBy(
                                scope -> scope.getAssignment().getId()));

        List<AuthorizationAssignment> result = assignments.stream()
                .map(assignment -> toAuthorizationAssignment(
                        assignment,
                        scopesByAssignment.getOrDefault(assignment.getId(), List.of())))
                .toList();

        return new AuthorizationResponse(userId, organizationId, result, getAppointmentAccess(userId, organizationId));
    }

    List<AppointmentAccess> getAppointmentAccess(UUID userId, UUID organizationId) {
        if (userId == null || organizationId == null || classSectionRepository == null) {
            return List.of();
        }
        return classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, organizationId)
                .stream()
                .filter(section -> section.getOrganization() != null
                        && organizationId.equals(section.getOrganization().getId())
                        && section.getBranch() != null
                        && section.getClassTeacher() != null
                        && userId.equals(section.getClassTeacher().getId()))
                .map(section -> new AppointmentAccess(
                        CLASS_TEACHER_APPOINTMENT_SOURCE,
                        section.getOrganization().getId(),
                        section.getBranch().getId(),
                        section.getId(),
                        section.getName(),
                        CLASS_TEACHER_APPOINTMENT_PERMISSIONS
                ))
                .toList();
    }

    public Set<String> getUserPermissions(
            UUID userId,
            UUID organizationId
    ) {
        if (isSchoolOwnerInOrganization(userId, organizationId)) {
            return schoolOwnerPermissionCodes(userId, organizationId, null);
        }
        Set<String> permissions = getAuthorization(userId, organizationId)
                .assignments()
                .stream()
                .flatMap(a -> a.permissions().stream())
                .collect(Collectors.toSet());
        permissions.addAll(getAppointmentPermissionCodes(userId, organizationId, null));
        return permissions;
    }

    public Set<String> getUserPermissions(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {
        if (isSchoolOwnerInOrganization(userId, organizationId)) {
            return schoolOwnerPermissionCodes(userId, organizationId, branchId);
        }
        Set<String> permissions = assignmentRepository.findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .flatMap(assignment -> assignment.getRole().getRolePermissions().stream())
                .map(rolePermission -> rolePermission.getPermission().getCode())
                .collect(Collectors.toSet());
        permissions.addAll(getAppointmentPermissionCodes(userId, organizationId, branchId));
        return permissions;
    }
    public Set<String> getUserRoles(
            UUID userId,
            UUID organizationId
    ) {
        return getAuthorization(userId, organizationId)
                .assignments()
                .stream()
                .map(a -> a.role().name())
                .collect(Collectors.toSet());
    }

    public Set<String> getUserRoles(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {
        return assignmentRepository
                .findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .map(a -> a.getRole().getName())
                .collect(Collectors.toSet());
    }

    private AuthorizationAssignment toAuthorizationAssignment(
            UserRoleAssignment assignment,
            List<AssignmentResourceScope> scopes
    ) {

        Role role = assignment.getRole();

        RoleInfo roleInfo = new RoleInfo(
                role.getId(),
                role.getName(),
                role.getDescription(),
                role.isSystemRole()
        );

        BranchInfo branchInfo = null;

        if (assignment.getBranch() != null) {
            branchInfo = new BranchInfo(
                    assignment.getBranch().getId(),
                    assignment.getBranch().getName()
            );
        }

        OrganizationInfo organizationInfo =
                new OrganizationInfo(
                        assignment.getOrganization().getId(),
                        assignment.getOrganization().getName()
                );

//        List<AssignmentResourceScope> scopes = resourceScopeRepository.findByAssignmentId(assignment.getId());

        List<ResourceInfo> resourceInfos = scopes.stream()
                .map(scope -> new ResourceInfo(scope.getId(), scope.getResourceType(), scope.getResourceId()))
                .toList();

        ScopeInfo scopeInfo = new ScopeInfo(
                assignment.getScopeType(),
                organizationInfo,
                branchInfo,
                null,
                null,
                null,
                resourceInfos
        );

        List<String> permissions =
                role.getRolePermissions()
                        .stream()
                        .map(rp -> rp.getPermission().getCode())
                        .sorted()
                        .toList();

        return new AuthorizationAssignment(
                assignment.getId(),
                roleInfo,
                scopeInfo,
                permissions
        );
    }

    public boolean hasPermission(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode
    ) {
        if (userId == null || organizationId == null || permissionCode == null) {
            return false;
        }
        if (isSchoolOwnerInOrganization(userId, organizationId)
                && allowsSchoolOwnerBypass(permissionCode)) {
            return true;
        }

        List<UserRoleAssignment> assignments =
                assignmentRepository.findEffectiveAssignments(
                        userId,
                        organizationId,
                        branchId
                );

        boolean hasRolePermission = assignments.stream()
                .flatMap(a -> a.getRole()
                        .getRolePermissions()
                        .stream())
                .map(rp -> rp.getPermission().getCode())
                .anyMatch(permissionCode::equals);
        if (hasRolePermission) {
            return true;
        }
        return permissionCode != null
                && CLASS_TEACHER_APPOINTMENT_PERMISSION_SET.contains(permissionCode)
                && hasActiveAppointment(userId, organizationId, branchId);
    }


    public boolean hasOrganizationPermission(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode
    ) {
        if (userId == null || organizationId == null || permissionCode == null) {
            return false;
        }
        if (isSchoolOwnerInOrganization(userId, organizationId)
                && allowsSchoolOwnerBypass(permissionCode)) {
            return true;
        }
        return assignmentRepository
                .findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .filter(a -> a.getScopeType() != null
                        && "ORGANIZATION".equals(
                        a.getScopeType().name()
                ))
                .anyMatch(a -> a.getRole()
                        .getRolePermissions()
                        .stream()
                        .anyMatch(rp -> permissionCode.equals(
                                rp.getPermission().getCode()
                        )));
    }

    public boolean hasUnrestrictedOrganizationPermission(
            UUID userId,
            UUID organizationId,
            String permissionCode
    ) {
        if (userId == null || organizationId == null || permissionCode == null) {
            return false;
        }
        return (isSchoolOwnerInOrganization(userId, organizationId)
                && allowsSchoolOwnerBypass(permissionCode))
                || assignmentRepository.hasUnrestrictedOrganizationAccess(
                        userId, organizationId, permissionCode);
    }


    public boolean hasOrganizationScope(
            UUID userId,
            UUID organizationId
    ) {
        return isSchoolOwnerInOrganization(userId, organizationId)
                || assignmentRepository
                .existsOrganizationScope(
                        userId,
                        organizationId
                );
    }

    public boolean isSchoolOwnerInOrganization(UUID userId, UUID organizationId) {
        return userId != null && organizationId != null
                && assignmentRepository.existsActiveSchoolOwner(userId, organizationId);
    }

    public boolean hasBranchAccess(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {

        return !assignmentRepository
                .findEffectiveAssignments(
                        userId,
                        organizationId,
                        branchId
                )
                .isEmpty();
    }

//    public ResourceAccess getAccessibleResourceIds(
//            UUID userId,
//            UUID organizationId,
//            UUID branchId,
//            String permissionCode,
//            ResourceType resourceType
//    ) {
//        if (userId == null || organizationId == null || permissionCode == null || resourceType == null) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        List<UserRoleAssignment> assignments = assignmentRepository.findEffectiveAssignments(
//                userId,
//                organizationId,
//                branchId
//        );
//
//        List<UserRoleAssignment> permissionAssignments = assignments.stream()
//                .filter(assignment -> assignment.getRole().getRolePermissions().stream()
//                        .anyMatch(rolePermission ->
//                                permissionCode.equals(rolePermission.getPermission().getCode())))
//                .toList();
//
//        if (permissionAssignments.isEmpty()) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        List<UUID> assignmentIds = permissionAssignments.stream()
//                .map(UserRoleAssignment::getId)
//                .toList();
//
//        List<AssignmentResourceScope> scopes =
//                resourceScopeRepository.findByAssignment_IdIn(assignmentIds);
//
//        Set<UUID> accessibleResourceIds = new HashSet<>();
//        boolean hasRestrictedAssignment = false;
//
//        for (UserRoleAssignment assignment : permissionAssignments) {
//            List<AssignmentResourceScope> assignmentScopes = scopes.stream()
//                    .filter(scope -> assignment.getId().equals(scope.getAssignment().getId()))
//                    .toList();
//
//            if (assignmentScopes.isEmpty()) {
//                return new ResourceAccess(true, Collections.emptySet());
//            }
//
//            boolean hasRequestedResourceType = assignmentScopes.stream()
//                    .anyMatch(scope -> scope.getResourceType() == resourceType);
//
//            if (!hasRequestedResourceType) {
//                continue;
//            }
//
//            hasRestrictedAssignment = true;
//            assignmentScopes.stream()
//                    .filter(scope -> scope.getResourceType() == resourceType)
//                    .map(AssignmentResourceScope::getResourceId)
//                    .forEach(accessibleResourceIds::add);
//        }
//
//        if (!hasRestrictedAssignment) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        return new ResourceAccess(false, accessibleResourceIds);
//    }

    /**
     * Classroom/resource-scoped permissions require explicit resource scopes for BRANCH-scoped
     * assignments. Missing/empty scope rows must fail closed for these permissions. ORGANIZATION-
     * scoped assignments remain unrestricted by design (V61) to preserve legitimate org-wide admin
     * access. Non-classroom permissions keep legacy unrestricted behavior when an assignment has
     * no scope rows.
     */
    private static final Set<String> CLASSROOM_RESOURCE_SCOPED_PERMISSIONS = Set.of(
            "STUDENT_VIEW",
            "STUDENT_UPDATE",
            "STUDENT_EXPORT",
            "GATE_STUDENT_DISMISSAL_MANAGE",
            "SCORE_VIEW",
            "SCORE_CREATE",
            "SCORE_UPDATE",
            "SCORE_SUBMIT",
            "SCORE_UPLOAD",
            "SCORE_DELETE",
            "ATTENDANCE_VIEW",
            "ATTENDANCE_MARK",
            "ATTENDANCE_UPDATE",
            "ATTENDANCE_REPORT",
            "ATTENDANCE_EXPORT",
            "ASSESSMENT_VIEW",
            "ASSESSMENT_CREATE",
            "ASSESSMENT_UPDATE",
            "ASSESSMENT_DELETE",
            "ASSESSMENT_SCHEDULE_VIEW",
            "ASSESSMENT_MANAGE_CANDIDATES",
            "ASSESSMENT_MANAGE_INVIGILATORS",
            "ASSESSMENT_ATTEMPT_RESET",
            "ASSESSMENT_MARK_SUBMIT",
            "ASSESSMENT_MODERATE_RESULTS",
            "ASSESSMENT_APPROVE_RESULTS",
            "ASSESSMENT_PUBLISH_RESULTS",
            "ASSESSMENT_CORRECT_RESULTS",
            "ASSIGNMENT_VIEW",
            "ASSIGNMENT_CREATE",
            "ASSIGNMENT_UPDATE",
            "ASSIGNMENT_PUBLISH",
            "ASSIGNMENT_TRACK",
            "ASSIGNMENT_SCORE",
            "ASSIGNMENT_ARCHIVE",
            "ASSIGNMENT_VIEW_REPORTS",
            "CLASS_VIEW",
            "CLASS_SECTION_VIEW",
            "CLASS_SECTION_UPDATE",
            "SUBJECT_VIEW",
            "CURRICULUM_VIEW",
            "CURRICULUM_MANAGE",
            "SCHEME_OF_WORK_VIEW",
            "CURRICULUM_PROGRESS_VIEW",
            "CURRICULUM_PROGRESS_UPDATE",
            "CURRICULUM_PROGRESS_HISTORY_VIEW",
            "RESULT_VIEW",
            "RESULT_EXPORT",
            "RESULT_PRINT",
            "REPORT_CARD_TEMPLATE_VIEW",
            "REPORT_CARD_CUSTOM_DATA_ENTRY",
            "QUESTION_BANK_VIEW",
            "QUESTION_BANK_CREATE",
            "QUESTION_BANK_UPDATE",
            "QUESTION_BANK_SHARE",
            "QUESTION_BANK_REVIEW",
            "QUESTION_BANK_APPROVE",
            "QUESTION_BANK_REJECT",
            "QUESTION_BANK_PUBLISH_SHARED",
            "QUESTION_BANK_ARCHIVE",
            "QUESTION_BANK_RESTORE",
            "QUESTION_BANK_IMPORT",
            "QUESTION_BANK_ANSWER_KEY_VIEW",
            "QUESTION_BANK_REASSIGN"
    );

    static boolean requiresExplicitResourceScope(String permissionCode) {
        return permissionCode != null && CLASSROOM_RESOURCE_SCOPED_PERMISSIONS.contains(permissionCode);
    }

    private Set<String> getAppointmentPermissionCodes(UUID userId, UUID organizationId, UUID branchId) {
        if (!hasActiveAppointment(userId, organizationId, branchId)) {
            return Set.of();
        }
        return CLASS_TEACHER_APPOINTMENT_PERMISSION_SET;
    }

    private boolean hasActiveAppointment(UUID userId, UUID organizationId, UUID branchId) {
        if (userId == null || organizationId == null || classSectionRepository == null) {
            return false;
        }
        return classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, organizationId)
                .stream()
                .anyMatch(section -> matchesAppointmentScope(section, userId, organizationId, branchId));
    }

    private List<UUID> getAppointedSectionIds(UUID userId, UUID organizationId, UUID branchId) {
        if (userId == null || organizationId == null || classSectionRepository == null) {
            return List.of();
        }
        return classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, organizationId)
                .stream()
                .filter(section -> matchesAppointmentScope(section, userId, organizationId, branchId))
                .map(com.empuci.school_mgt_system.modules.academic.entity.ClassSection::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private List<UUID> getAppointedClassIds(UUID userId, UUID organizationId, UUID branchId) {
        if (userId == null || organizationId == null || classSectionRepository == null) {
            return List.of();
        }
        return classSectionRepository.findActiveByClassTeacherIdAndOrganizationId(userId, organizationId)
                .stream()
                .filter(section -> matchesAppointmentScope(section, userId, organizationId, branchId))
                .map(com.empuci.school_mgt_system.modules.academic.entity.ClassSection::getClasses)
                .filter(Objects::nonNull)
                .map(com.empuci.school_mgt_system.modules.academic.entity.Classes::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private boolean matchesAppointmentScope(com.empuci.school_mgt_system.modules.academic.entity.ClassSection section,
                                            UUID userId, UUID organizationId, UUID branchId) {
        return section != null
                && section.getIsActive() != null && section.getIsActive()
                && section.getOrganization() != null && organizationId.equals(section.getOrganization().getId())
                && section.getClassTeacher() != null && userId.equals(section.getClassTeacher().getId())
                && section.getBranch() != null
                && (branchId == null || branchId.equals(section.getBranch().getId()));
    }

    public ResourceAccess getAccessibleResourceIds(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode,
            ResourceType resourceType
    ) {
        // 1. Input Validation
        if (userId == null || organizationId == null || permissionCode == null || resourceType == null) {
            return new ResourceAccess(false, Collections.emptySet());
        }

        if ("PARENT_PORTAL_VIEW".equals(permissionCode)) {
            return new ResourceAccess(false, Collections.emptySet());
        }

        if (isSchoolOwnerInOrganization(userId, organizationId)
                && allowsSchoolOwnerBypass(permissionCode)) {
            return new ResourceAccess(true, Collections.emptySet());
        }

        // 2. Check for Unrestricted Access
        // ORGANIZATION-scoped assignments with no scope rows remain unrestricted by design.
        // For classroom resource-scoped permissions, BRANCH-scoped assignments with missing/empty
        // scope rows must FAIL CLOSED (no implicit school/branch-wide access).
        boolean isUnrestricted = requiresExplicitResourceScope(permissionCode)
                ? assignmentRepository.hasUnrestrictedOrganizationAccess(
                        userId, organizationId, permissionCode)
                : assignmentRepository.hasUnrestrictedAccess(
                        userId, organizationId, branchId, permissionCode);

        if (isUnrestricted) {
            return new ResourceAccess(true, Collections.emptySet());
        }

        // 3. Fetch Restricted Resource IDs
        // If they are not unrestricted, they either have specific resource scopes,
        // or they have zero access.
        List<UUID> resourceIds = resourceScopeRepository.findAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, resourceType);

        // 4. Appointment-derived class-teacher access (section-scoped only, fail-closed).
        Set<UUID> merged = new HashSet<>(resourceIds);
        if (permissionCode != null && CLASS_TEACHER_APPOINTMENT_PERMISSION_SET.contains(permissionCode)) {
            if (resourceType == ResourceType.CLASS_SECTION) {
                merged.addAll(getAppointedSectionIds(userId, organizationId, branchId));
            } else if (resourceType == ResourceType.CLASS && "CLASS_VIEW".equals(permissionCode)) {
                // Narrow metadata-only exception: allow viewing the parent class of an appointed section.
                // Do NOT grant CLASS resource access for class-targeted operational permissions (e.g. ASSIGNMENT_VIEW).
                merged.addAll(getAppointedClassIds(userId, organizationId, branchId));
            }
        }

        // If resourceIds is empty here, it perfectly means "Zero Access" because
        // we already verified they don't have Unrestricted Access in Step 2.
        return new ResourceAccess(false, merged);
    }

    public boolean hasResourceAccess(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode,
            ResourceType resourceType,
            UUID resourceId
    ) {
        if (resourceId == null) {
            return false;
        }

        ResourceAccess access = getAccessibleResourceIds(
                userId,
                organizationId,
                branchId,
                permissionCode,
                resourceType
        );

        if (access.unrestricted() || access.resourceIds().contains(resourceId)) {
            return true;
        }

        // Appointment-only section access: allow STUDENT when student currently belongs to an appointed section.
        if (resourceType == ResourceType.STUDENT
                && permissionCode != null
                && CLASS_TEACHER_APPOINTMENT_PERMISSION_SET.contains(permissionCode)) {
            return isStudentInAppointedSection(userId, organizationId, branchId, resourceId);
        }
        return false;
    }

    /**
     * Checks only role-assignment scopes, without adding appointment-derived section access.
     * Use this when a point check must distinguish an explicit role grant from an appointment.
     */
    public boolean hasAssignmentResourceAccess(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode,
            ResourceType resourceType,
            UUID resourceId
    ) {
        if (userId == null || organizationId == null || permissionCode == null
                || resourceType == null || resourceId == null) {
            return false;
        }
        if ("PARENT_PORTAL_VIEW".equals(permissionCode)) {
            return false;
        }
        if (isSchoolOwnerInOrganization(userId, organizationId)
                && allowsSchoolOwnerBypass(permissionCode)) {
            return true;
        }

        boolean unrestricted = requiresExplicitResourceScope(permissionCode)
                ? assignmentRepository.hasUnrestrictedOrganizationAccess(
                        userId, organizationId, permissionCode)
                : assignmentRepository.hasUnrestrictedAccess(
                        userId, organizationId, branchId, permissionCode);
        if (unrestricted) {
            return true;
        }

        return resourceScopeRepository.findAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, resourceType).contains(resourceId);
    }

    private boolean isStudentInAppointedSection(UUID userId, UUID organizationId, UUID branchId, UUID studentId) {
        if (studentProfileRepository == null || userId == null || organizationId == null || studentId == null) {
            return false;
        }
        List<UUID> appointedSectionIds = getAppointedSectionIds(userId, organizationId, branchId);
        if (appointedSectionIds.isEmpty()) {
            return false;
        }
        return studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(student -> student.getCurrentClassSection() != null)
                .filter(student -> student.getCurrentClassSection().getId() != null)
                .filter(student -> appointedSectionIds.contains(student.getCurrentClassSection().getId()))
                .filter(student -> branchId == null
                        || (student.getBranch() != null && branchId.equals(student.getBranch().getId())))
                .isPresent();
    }

    private Set<String> allSchoolPermissionCodes() {
        return permissionRepository.findAll().stream()
                .map(Permission::getCode)
                .filter(AuthorizationService::allowsSchoolOwnerBypass)
                .collect(Collectors.toSet());
    }

    private Set<String> schoolOwnerPermissionCodes(UUID userId, UUID organizationId, UUID branchId) {
        Set<String> codes = new HashSet<>(allSchoolPermissionCodes());
        // Include PARENT_PORTAL_VIEW, safeguarding and assignment-bound codes ONLY when granted
        // through an explicit non-SCHOOL_OWNER role assignment.
        assignmentRepository
                .findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .filter(assignment -> assignment.getRole() != null
                        && !(assignment.getRole().isSystemRole()
                        && "SCHOOL_OWNER".equalsIgnoreCase(assignment.getRole().getName())))
                .flatMap(assignment -> assignment.getRole().getRolePermissions().stream())
                .map(rolePermission -> rolePermission.getPermission().getCode())
                .filter(code -> "PARENT_PORTAL_VIEW".equals(code)
                        || EXPLICIT_GRANT_ONLY_PERMISSIONS.contains(code)
                        || ASSIGNMENT_BOUND_PERMISSIONS.contains(code))
                .forEach(codes::add);
        return codes;
    }

    /**
     * @deprecated Reference data is no longer a branch-wide fallback: a resource-scoped assignment
     * limits classes/subjects/assessment setup just like student data. This method is kept as a
     * thin alias so legacy callers keep the strict answer until they migrate to
     * {@link #hasResourceAccess(UUID, UUID, UUID, String, ResourceType, UUID)}.
     */
    @Deprecated(since = "V61")
    public boolean hasCatalogAccess(UUID userId, UUID organizationId, UUID branchId,
                                    String permissionCode, ResourceType resourceType, UUID resourceId) {
        return hasResourceAccess(userId, organizationId, branchId, permissionCode, resourceType, resourceId);
    }

//    public ScopeType getUserScopeType(
//            UUID userId,
//            UUID organizationId,
//            UUID branchId
//    ){
//        return assignmentRepository.findEffectiveAssignments(userId, organizationId, branchId)
//                .stream()
//                .map(UserRoleAssignment::getScopeType)
//                .toList();
//    }
}
