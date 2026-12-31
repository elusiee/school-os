package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.TeacherScopeService;
import com.empuci.school_mgt_system.modules.identity.dto.request.RoleAssignRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.ResourceScopeRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserCreateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserUpdateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.AdminPasswordResetRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.RoleInfo;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserResponse;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserRoleAssignmentResponse;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final CustomFieldService customFieldService;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final AssignmentResourceScopeRepository assignmentResourceScopeRepository;
    private final ClassSectionRepository classSectionRepository;
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final ClassesRepository classesRepository;
    private final SubjectRepository subjectRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final TermResultRepository termResultRepository;
    private final AssessmentConfigRepository assessmentConfigRepository;
    private final RoleRepository roleRepository;
    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final ParentStudentMappingRepository parentStudentMappingRepository;

    private final SecurityContextHelper securityContextHelper;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;

    private final NotificationService notificationService;
    private final InternalNotificationRepository internalNotificationRepository;
    private final AuthorizationService authorizationService;
    private final TeacherScopeService teacherScopeService;
    private final PortalUrlBuilder portalUrlBuilder;
    private final PlanEntitlementService planEntitlementService;

    // ============================================================
    // CURRENT ORGANIZATION
    // ============================================================

    private UUID getCurrentOrganizationId() {
        UUID organizationId =
                securityContextHelper.getAuthenticatedOrganizationId();

        if (organizationId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated organization not found"
            );
        }

        return organizationId;
    }


    // ============================================================
    // CREATE USER
    // ============================================================

    @Transactional
    public UserResponse createUser(UserCreateRequest request) {

        UUID organizationId = getCurrentOrganizationId();

        // Serialise limit checks for the same organisation so concurrent creates
        // cannot both pass the same count-then-insert check.
        organizationRepository.findByIdWithLock(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));

        planEntitlementService.assertWithinLimit(
                organizationId,
                PlanEntitlementService.MAX_USERS,
                userRepository.countActiveStaffByOrganizationId(organizationId),
                1,
                "users"
        );

        if (userRepository.existsByOrganizationIdAndEmail(
                organizationId,
                request.email()
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "User with specified email already exists in organization"
            );
        }

        // School-defined custom fields are validated first, in this same transaction, so an invalid
        // payload rejects the whole registration and nothing is saved.
        Map<String, Object> customFields =
                customFieldService.validateForCreate(FormPurpose.USER_REGISTRATION, request.customFields());

        String password;

        if (request.password() == null ||
                request.password().isBlank()) {

            password = generateTemporaryPassword();

        } else {

            password = request.password();
        }

        User user = User.builder()
                .organization(organizationRepository.findById(organizationId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found")))
                .email(request.email())
                .passwordHash(passwordEncoder.encode(password))
                .firstName(request.firstName())
                .lastName(request.lastName())
                .otherNames(request.otherNames())
                .phone(request.phone())
                .isActive(true)
                .customFields(customFields)
                .build();

        userRepository.save(user);
        authService.issueEmailVerification(user, user.getOrganization());

        return new UserResponse(
                user.getId(),
                user.getOrganization().getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getOtherNames(),
                user.getPhone(),
                password,
                user.getIsActive(),
                Boolean.TRUE.equals(user.getIsArchived()),
                user.getCreatedAt(),
                customFieldService.visibleTo(FormPurpose.USER_REGISTRATION, user.getCustomFields())
        );
    }


    // ============================================================
    // ASSIGN ROLE
    // ============================================================

    @Transactional
    public UserRoleAssignment assignRole(
            UUID userId,
            RoleAssignRequest request
    ) {
        UUID organizationId = getCurrentOrganizationId();

        // 1. Get the current authenticated user
        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        UUID currentUserId = principal.userId();

        // 2. Find target user inside the current organization
        User user = userRepository.findById(userId)
                .filter(u -> u.getOrganization() != null
                        && organizationId.equals(u.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found in your organization"
                ));

        // 3. Resolve role inside the current organization
        Role role = roleRepository.findById(request.roleId())
                .filter(r -> r.getOrganization() != null
                        && organizationId.equals(r.getOrganization().getId()))
                .filter(Role::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Role not found or inactive"
                ));

        if (isDeprecatedClassTeacherRole(role)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The built-in CLASS_TEACHER role is deprecated; use class-teacher appointments instead"
            );
        }

        // A parent portal role is a school-wide relationship identity, never a campus role.
        // Coerce the request so a parent's children may live in different branches.
        boolean relationshipRole = role.getRolePermissions().stream()
                .anyMatch(rp -> "PARENT_PORTAL_VIEW".equals(rp.getPermission().getCode()));
        ScopeType effectiveScopeType = relationshipRole ? ScopeType.ORGANIZATION : request.scopeType();
        UUID effectiveBranchId = relationshipRole ? null : request.branchId();

        // 4. Find the current user's assignments that grant ROLE_ASSIGN
        // The controller's @PreAuthorize guard already checks this permission.
        // Here, we need the scope of the assignment granting that permission.
        List<UserRoleAssignment> currentUserAssignments =
                userRoleAssignmentRepository
                        .findByUserIdAndOrganizationId(currentUserId, organizationId);

        boolean hasOrganizationScopedRoleAssign = currentUserAssignments.stream()
                .filter(a -> a.getScopeType() == ScopeType.ORGANIZATION)
                .anyMatch(a -> a.getRole() != null
                        && a.getRole().getRolePermissions().stream()
                        .anyMatch(p -> "ROLE_ASSIGN".equals(p.getPermission().getCode())));

        boolean hasBranchScopedRoleAssign = currentUserAssignments.stream()
                .filter(a -> a.getScopeType() == ScopeType.BRANCH)
                .anyMatch(a -> a.getRole() != null
                        && a.getRole().getRolePermissions().stream()
                        .anyMatch(p -> "ROLE_ASSIGN".equals(p.getPermission().getCode())));
        boolean schoolOwner = authorizationService.isSchoolOwnerInOrganization(
                currentUserId, organizationId);

        // 5. Validate requested scope against the current user's authority
        Branch branch;

        if (effectiveScopeType == ScopeType.ORGANIZATION) {
            branch = null;

            if (!schoolOwner && !hasOrganizationScopedRoleAssign) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Only an organization-scoped role assigner can grant organization-scoped roles"
                );
            }

            if (!relationshipRole && request.branchId() != null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Organization-scoped assignment cannot have a branch"
                );
            }

        } else if (effectiveScopeType == ScopeType.BRANCH) {

            if (!schoolOwner && !hasOrganizationScopedRoleAssign && !hasBranchScopedRoleAssign) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "You are not authorized to assign branch-scoped roles"
                );
            }

            if (effectiveBranchId == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Branch-scoped assignment requires a branch"
                );
            }

            branch = branchRepository.findById(effectiveBranchId)
                    .filter(b -> b.getOrganization() != null
                            && organizationId.equals(b.getOrganization().getId()))
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Branch not found in your organization"
                    ));

            // A branch-scoped assigner must not assign roles outside
            // the branch scope they are authorized to manage.
            if (!schoolOwner && !hasOrganizationScopedRoleAssign) {
                boolean canManageTargetBranch = currentUserAssignments.stream()
                        .filter(a -> a.getScopeType() == ScopeType.BRANCH)
                        .filter(a -> a.getRole() != null)
                        .filter(a -> a.getRole().getRolePermissions().stream()
                                .anyMatch(p -> "ROLE_ASSIGN".equals(p.getPermission().getCode())))
                        .anyMatch(a -> a.getBranch() != null
                                && branch.getId().equals(a.getBranch().getId()));

                if (!canManageTargetBranch) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "You cannot assign roles outside your authorized branch"
                    );
                }
                if (!Objects.equals(BranchContext.getBranchId(), branch.getId())) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Branch-scoped role assignment must target the active branch"
                    );
                }
            }

        } else {
            branch = null;
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid assignment scope"
            );
        }

        // 6. Prevent duplicate assignment at the same scope
        boolean alreadyAssigned;

        if (effectiveScopeType == ScopeType.ORGANIZATION) {
            alreadyAssigned = userRoleAssignmentRepository
                    .existsByUserIdAndRoleIdAndBranchIsNull(
                            userId,
                            role.getId()
                    );
        } else {
            alreadyAssigned = userRoleAssignmentRepository
                    .existsByUser_IdAndRole_IdAndBranch_Id(
                            userId,
                            role.getId(),
                            branch.getId()
                    );
        }

        if (alreadyAssigned) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This role is already assigned to the user at this scope"
            );
        }

        // 7. Check whether this is the user's first assignment
        boolean isFirstRoleEverAssigned =
                !userRoleAssignmentRepository.existsByUserId(userId);

        // 8. Build and save the new assignment
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .user(user)
                .role(role)
                .organization(role.getOrganization())
                .branch(branch)
                .scopeType(effectiveScopeType)
                .build();

        UserRoleAssignment savedAssignment =
                userRoleAssignmentRepository.save(assignment);

        saveResourceScopes(
                savedAssignment,
                request.resourceScopes(),
                organizationId,
                branch
        );

        // A branch teacher's scopes are derived from the sections/subjects they actually teach.
        // This is additive: explicit scopes saved above are preserved, and an ORGANIZATION-scoped
        // assignment stays unrestricted org-wide.
        if (savedAssignment.getScopeType() == ScopeType.BRANCH && branch != null) {
            teacherScopeService.syncScopes(userId, organizationId, branch.getId());
        }

        // 9. First-assignment onboarding
        if (isFirstRoleEverAssigned) {
            sendFirstRoleOnboardingNotification(user, savedAssignment);
        }

        return savedAssignment;
    }

    static boolean isDeprecatedClassTeacherRole(Role role) {
        return role.isSystemRole() && "CLASS_TEACHER".equals(role.getName());
    }

//    @Transactional
//    public UserRoleAssignment assignRole(
//            UUID userId,
//            RoleAssignRequest request
//    ) {
//
//        UUID organizationId = getCurrentOrganizationId();
//
//        // --------------------------------------------------------
//        // 1. Find target user INSIDE current organization
//        // --------------------------------------------------------
//
//        User user = userRepository
//                .findById(userId)
//                .filter(u ->
//                        organizationId.equals(u.getOrganization().getId())
//                )
//                .orElseThrow(() ->
//                        new ResponseStatusException(
//                                HttpStatus.NOT_FOUND,
//                                "User not found in your organization"
//                        )
//                );
//
//
//        // --------------------------------------------------------
//        // 2. Resolve role
//        // --------------------------------------------------------
//
//        Role role = roleRepository
//                .findById(request.roleId())
//                .filter(r ->
//                        organizationId.equals(
//                                r.getOrganization().getId()
//                        )
//                )
//                .filter(Role::isActive)
//                .orElseThrow(() ->
//                        new ResponseStatusException(
//                                HttpStatus.NOT_FOUND,
//                                "Role not found or inactive"
//                        )
//                );
//
//
//        // --------------------------------------------------------
//        // 3. Validate scope
//        // --------------------------------------------------------
//
//        if (request.scopeType() == ScopeType.ORGANIZATION) {
//
//            // Organization scope MUST NOT have a branch.
//            if (request.branchId() != null) {
//                throw new ResponseStatusException(
//                        HttpStatus.BAD_REQUEST,
//                        "Organization-scoped assignment cannot have a branch"
//                );
//            }
//
//        } else if (request.scopeType() == ScopeType.BRANCH) {
//
//            if (request.branchId() == null) {
//                throw new ResponseStatusException(
//                        HttpStatus.BAD_REQUEST,
//                        "Branch-scoped assignment requires a branch"
//                );
//            }
//
//            branch = branchRepository
//                    .findById(request.branchId())
//                    .filter(b ->
//                            organizationId.equals(
//                                    b.getOrganization().getId()
//                            )
//                    )
//                    .orElseThrow(() ->
//                            new ResponseStatusException(
//                                    HttpStatus.NOT_FOUND,
//                                    "Branch not found in your organization"
//                            )
//                    );
//
//        } else {
//
//            throw new ResponseStatusException(
//                    HttpStatus.BAD_REQUEST,
//                    "Invalid assignment scope"
//            );
//        }
//
//
//        // --------------------------------------------------------
//        // 4. Prevent duplicate assignment
//        // --------------------------------------------------------
//
//        boolean alreadyAssigned;
//
//        if (request.scopeType() == ScopeType.ORGANIZATION) {
//
//            alreadyAssigned =
//                    userRoleAssignmentRepository
//                            .existsByUserIdAndRoleIdAndBranchIsNull(
//                                    userId,
//                                    role.getId()
//                            );
//
//        } else {
//
//            alreadyAssigned =
//                    userRoleAssignmentRepository
//                            .existsByUserIdAndRoleIdAndBranchId(
//                                    userId,
//                                    role.getId(),
//                                    branch.getId()
//                            );
//        }
//
//        if (alreadyAssigned) {
//
//            throw new ResponseStatusException(
//                    HttpStatus.CONFLICT,
//                    "This role is already assigned to the user at this scope"
//            );
//        }
//
//
//        // --------------------------------------------------------
//        // 5. Check whether this is the user's first assignment
//        // --------------------------------------------------------
//
//        boolean isFirstRoleEverAssigned =
//                !userRoleAssignmentRepository
//                        .existsByUserId(userId);
//
//
//        // --------------------------------------------------------
//        // 6. Build NEW RBAC assignment
//        // --------------------------------------------------------
//
//        UserRoleAssignment assignment =
//                UserRoleAssignment.builder()
//                        .user(user)
//                        .role(role)
//                        .organization(
//                                role.getOrganization()
//                        )
//                        .branch(branch)
//                        .scopeType(request.scopeType())
//                        .build();
//
//
//        UserRoleAssignment savedAssignment =
//                userRoleAssignmentRepository.save(assignment);
//
//        saveResourceScopes(savedAssignment, request.resourceScopes(), organizationId, branch);
//
//
//        // --------------------------------------------------------
//        // 7. First-assignment onboarding
//        // --------------------------------------------------------
//
//        if (isFirstRoleEverAssigned) {
//
//            sendFirstRoleOnboardingNotification(
//                    user,
//                    savedAssignment
//            );
//        }
//
//        return savedAssignment;
//    }


    // ============================================================
    // FIRST ROLE ONBOARDING
    // ============================================================

    private void sendFirstRoleOnboardingNotification(
            User user,
            UserRoleAssignment assignment
    ) {

        Organization organization =
                assignment.getOrganization();

        Branch branch =
                assignment.getBranch();

        log.info(
                "Identity Core: First role assignment captured for user [{}]",
                user.getId()
        );

        try {

            internalNotificationRepository.save(
                    InternalNotificationEntity.builder()
                            .organization(organization)
                            .branch(branch)
                            .title(
                                    "New Account Onboarding: "
                                            + user.getFirstName()
                                            + " "
                                            + user.getLastName()
                            )
                            .message(
                                    "A new account for "
                                            + user.getFirstName()
                                            + " "
                                            + user.getLastName()
                                            + " has been created. "
                                            + "Please check email address "
                                            + "for portal details."
                            )
                            .targetPermission("NOTIFICATION_ADMIN_MANAGE")
                            .isRead(false)
                            .build()
            );


            authService.initiatePasswordResetForUser(user);

        } catch (Exception e) {

            log.error(
                    "Failed to send first-role onboarding notification",
                    e
            );
        }
    }


    // ============================================================
    // USERS IN ORGANIZATION
    // ============================================================

    public Page<UserResponse> getUsersInOrganization(
            String search,
            Pageable pageable
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        Page<User> users;

        if (search == null || search.isBlank()) {

            users =
                    userRepository.findByOrganizationId(
                            organizationId,
                            pageable
                    );

        } else {

            String keyword = search.trim();

            users =
                    userRepository
                            .findByOrganizationIdAndFirstNameContainingIgnoreCaseOrOrganizationIdAndLastNameContainingIgnoreCase(
                                    organizationId,
                                    keyword,
                                    organizationId,
                                    keyword,
                                    pageable
                            );
        }

        return users.map(this::toUserResponse);
    }


    // ============================================================
    // GET USER
    // ============================================================

    public UserResponse getUserById(UUID userId) {

        UUID organizationId =
                getCurrentOrganizationId();

        User user =
                userRepository
                        .findById(userId)
                        .filter(u ->
                                organizationId.equals(
                                        u.getOrganization().getId()
                                )
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "User not found"
                                )
                        );

        return toDetailedUserResponse(user);
    }


    // ============================================================
    // UPDATE USER
    // ============================================================

    @Transactional
    public UserResponse updateUser(
            UUID userId,
            UserUpdateRequest request
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        User user =
                userRepository
                        .findById(userId)
                        .filter(u ->
                                organizationId.equals(
                                        u.getOrganization().getId()
                                )
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "User not found"
                                )
                        );

        return getUserResponse(request, user);
    }

    @Transactional
    public UserResponse setActive(UUID userId, boolean active) {
        UUID organizationId = getCurrentOrganizationId();
        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (active && !Boolean.TRUE.equals(user.getIsActive())
                && !userRoleAssignmentRepository.existsPortalRole(userId)) {
            organizationRepository.findByIdWithLock(organizationId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
            planEntitlementService.assertWithinLimit(
                    organizationId,
                    PlanEntitlementService.MAX_USERS,
                    userRepository.countActiveStaffByOrganizationId(organizationId),
                    1,
                    "staff accounts"
            );
        }
        user.setIsActive(active);
        if (!active) authService.revokeAllRefreshTokensForUser(userId);
        return toUserResponse(userRepository.save(user));
    }

    /** Soft-archives a user account: hidden from normal lists and unable to sign in. */
    @Transactional
    public UserResponse archiveUser(UUID userId) {
        UUID organizationId = getCurrentOrganizationId();
        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setIsArchived(true);
        user.setIsActive(false);
        authService.revokeAllRefreshTokensForUser(userId);
        return toUserResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse restoreUser(UUID userId) {
        UUID organizationId = getCurrentOrganizationId();
        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!Boolean.TRUE.equals(user.getIsArchived())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This user account is not archived.");
        }
        user.setIsArchived(false);
        return toUserResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse resetPassword(UUID userId) {
        UUID organizationId = getCurrentOrganizationId();
        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        authService.initiatePasswordResetForUser(user);
        authService.revokeAllRefreshTokensForUser(userId);
        UserResponse response = toUserResponse(user);
        return new UserResponse(response.id(), response.organizationId(), response.email(), response.firstName(),
                response.lastName(), response.otherNames(), response.phone(), null, response.isActive(), response.createdAt());
    }

    @NonNull
    private UserResponse getUserResponse(UserUpdateRequest request, User user) {
        if (request.firstName() != null)
            user.setFirstName(request.firstName());

        if (request.lastName() != null)
            user.setLastName(request.lastName());

        if (request.otherNames() != null)
            user.setOtherNames(request.otherNames());

        if (request.phone() != null)
            user.setPhone(request.phone());

        // SECURITY: request.isActive() is intentionally ignored here. Activation state must only
        // change through setActive() (USER_DISABLE permission + refresh-token revocation).

        // Custom fields: partial update, validated against the school's active definition before saving.
        // Absent keys stay as they are; null clears an optional field; unknown keys are rejected.
        if (request.customFields() != null) {
            user.setCustomFields(customFieldService.validateForUpdate(
                    FormPurpose.USER_REGISTRATION, user.getCustomFields(), request.customFields()));
        }

        userRepository.save(user);

        return toDetailedUserResponse(user);
    }

    @Transactional(readOnly = true)
    public List<UserRoleAssignmentResponse> getUserRoleAssignments(UUID userId) {
        return toAssignmentResponses(getUserRoles(userId));
    }

    @Transactional(readOnly = true)
    public List<UserRoleAssignmentResponse> getEffectiveRoleAssignments(UUID userId, UUID branchId) {
        return toAssignmentResponses(getUserRolesInBranch(userId, branchId));
    }

    @Transactional
    public UserRoleAssignmentResponse assignRoleAndDescribe(UUID userId, RoleAssignRequest request) {
        return toAssignmentResponses(List.of(assignRole(userId, request))).get(0);
    }

    private List<UserRoleAssignmentResponse> toAssignmentResponses(Collection<UserRoleAssignment> assignments) {
        List<UserRoleAssignmentResponse> result = new ArrayList<>();
        for (UserRoleAssignment assignment : assignments) {
            List<UserRoleAssignmentResponse.AssignmentResource> resources =
                    assignmentResourceScopeRepository.findByAssignmentId(assignment.getId()).stream()
                            .map(scope -> new UserRoleAssignmentResponse.AssignmentResource(
                                    scope.getId(), scope.getResourceType(), scope.getResourceId(), describeScopedResource(scope)))
                            .toList();
            Role role = assignment.getRole();
            result.add(new UserRoleAssignmentResponse(
                    assignment.getId(),
                    new RoleInfo(role.getId(), role.getName(), role.getDescription(), role.isSystemRole()),
                    assignment.getScopeType(),
                    assignment.getBranchId(),
                    assignment.getBranch() == null ? null : assignment.getBranch().getName(),
                    resources,
                    assignment.getCreatedAt()));
        }
        result.sort(Comparator.comparing(UserRoleAssignmentResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private String describeScopedResource(AssignmentResourceScope scope) {
        UUID id = scope.getResourceId();
        return switch (scope.getResourceType()) {
            case CLASS_SECTION -> classSectionRepository.findById(id)
                    .map(s -> (s.getClasses() != null ? s.getClasses().getName() + " " : "") + s.getName())
                    .orElse(null);
            case CLASS -> classesRepository.findById(id).map(Classes::getName).orElse(null);
            case SUBJECT -> subjectRepository.findById(id).map(Subject::getName).orElse(null);
            case STUDENT -> studentProfileRepository.findById(id)
                    .map(s -> (s.getFirstName() + " " + s.getLastName()).trim())
                    .orElse(null);
            case RESULT, ASSESSMENT_CONFIG, QUESTION_BANK_QUESTION,
                 HOSTEL_BUILDING, HOSTEL_ROOM,
                 TRANSPORT_PROVIDER, TRANSPORT_VEHICLE, TRANSPORT_ROUTE, TRANSPORT_TRIP -> null;
        };
    }


    // ============================================================
    // GET ALL USER ASSIGNMENTS
    // ============================================================

    @Transactional(readOnly = true)
    public Set<UserRoleAssignment> getUserRoles(
            UUID userId
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        verifyUserBelongsToOrganization(
                userId,
                organizationId
        );

        return Set.copyOf(
                userRoleAssignmentRepository
                        .findAllAuthorizationAssignments(
                                userId,
                                organizationId
                        )
        );
    }


    // ============================================================
    // GET EFFECTIVE ASSIGNMENTS FOR BRANCH
    // ============================================================

    @Transactional(readOnly = true)
    public Set<UserRoleAssignment> getUserRolesInBranch(
            UUID userId,
            UUID branchId
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        verifyUserBelongsToOrganization(
                userId,
                organizationId
        );

        verifyBranchBelongsToOrganization(
                branchId,
                organizationId
        );

        /*
         * IMPORTANT:
         *
         * This returns:
         *
         * 1. ORGANIZATION-scoped assignments
         * +
         * 2. BRANCH-scoped assignments for this branch
         *
         * It does NOT simply return assignments where
         * branch_id = branchId.
         */

        return Set.copyOf(
                userRoleAssignmentRepository
                        .findEffectiveAssignmentsByUserIdAndBranchId(
                                userId,
                                organizationId,
                                branchId
                        )
        );
    }


    // ============================================================
    // REVOKE ASSIGNMENT
    // ============================================================

    @Transactional
    public void revokeAssignment(
            UUID userId,
            UUID assignmentId
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        UserRoleAssignment assignment =
                userRoleAssignmentRepository
                        .findById(assignmentId)
                        .filter(a ->
                                organizationId.equals(
                                        a.getOrganization().getId()
                                )
                        )
                        .filter(a -> userId.equals(a.getUser().getId()))
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Role assignment not found"
                                )
                        );

        UUID actorId = securityContextHelper.getAuthenticatedUserId();
        UUID activeBranchId = BranchContext.getBranchId();
        boolean organizationScopedRevoke = actorId != null
                && authorizationService.hasOrganizationPermission(
                actorId, organizationId, null, "ROLE_REVOKE");
        boolean sameBranchRevoke = actorId != null
                && assignment.getScopeType() == ScopeType.BRANCH
                && assignment.getBranch() != null
                && Objects.equals(activeBranchId, assignment.getBranch().getId())
                && authorizationService.hasPermission(
                actorId, organizationId, activeBranchId, "ROLE_REVOKE");
        if (!organizationScopedRevoke && !sameBranchRevoke) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot revoke a role assignment outside your authorized scope"
            );
        }

        userRoleAssignmentRepository.delete(
                assignment
        );

        log.info(
                "Revoked role assignment [{}] for user [{}]",
                assignmentId,
                assignment.getUser().getId()
        );
    }


    // ============================================================
    // GET USER IN BRANCH
    // ============================================================

    @Transactional(readOnly = true)
    public UserResponse getUserByIdAndBranch(
            UUID userId,
            UUID activeBranchId
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        verifyBranchBelongsToOrganization(
                activeBranchId,
                organizationId
        );

        User user =
                userRepository
                        .findByUserIdAndBranch(
                                userId,
                                activeBranchId
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "User not found in branch"
                                )
                        );

        return toDetailedUserResponse(user);
    }


    // ============================================================
    // UPDATE USER IN BRANCH
    // ============================================================

    @Transactional
    public UserResponse updateUserInBranch(
            UUID userId,
            UUID activeBranchId,
            @Valid UserUpdateRequest request
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        verifyBranchBelongsToOrganization(
                activeBranchId,
                organizationId
        );

        User user =
                userRepository
                        .findByUserIdAndBranch(
                                userId,
                                activeBranchId
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "User not found in branch"
                                )
                        );

        return getUserResponse(request, user);
    }

    // ========================================================
    // UPDATE USERS IN ORGANIZATION
    // ========================================================


    @Transactional
    public UserResponse updateUserInOrganization(
            UUID userId,
            @Valid UserUpdateRequest request
    ) {
        UUID organizationId = getCurrentOrganizationId();

        User user = userRepository
                .findByIdAndOrganization_Id(
                        userId,
                        organizationId
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found in organization"
                        )
                );

        return getUserResponse(request, user);
    }


    // ============================================================
    // USERS IN BRANCH
    // ============================================================

    public Page<UserResponse> getUsersInBranch(
            UUID activeBranchId,
            String search,
            PageRequest pageable
    ) {

        UUID organizationId =
                getCurrentOrganizationId();

        verifyBranchBelongsToOrganization(
                activeBranchId,
                organizationId
        );

        if (search == null || search.isBlank()) {

            return userRepository
                    .findByBranchId(
                            activeBranchId,
                            pageable
                    )
                    .map(this::toUserResponse);
        }

        // Implement branch-scoped search here.
        return Page.empty(pageable);
    }


    // ============================================================
    // PARENTS
    // ============================================================

    @Transactional(readOnly = true)
    public Page<UserResponse> getParents(
            UUID branchIdOrNull,
            Pageable pageable
    ) {
        UUID organizationId = getCurrentOrganizationId();
        UUID activeBranchId = BranchContext.getBranchId();
        UUID currentUserId = securityContextHelper.getAuthenticatedUserId();
        boolean organizationScopedParentView = currentUserId != null
                && authorizationService.hasOrganizationPermission(
                currentUserId, organizationId, null, "PARENT_VIEW");
        if (branchIdOrNull == null && !organizationScopedParentView) {
            if (activeBranchId == null) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Organization scope is required to list parents across branches"
                );
            }
            branchIdOrNull = activeBranchId;
        }
        if (branchIdOrNull != null) {
            verifyBranchBelongsToOrganization(branchIdOrNull, organizationId);
        }
        if (branchIdOrNull != null && !Objects.equals(activeBranchId, branchIdOrNull)
                && !organizationScopedParentView) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot list parents outside the active branch"
            );
        }
        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))
                );

        if (branchIdOrNull != null) {
            return parentStudentMappingRepository
                    .findDistinctParentsByOrganizationAndBranch(organizationId, branchIdOrNull, effectivePageable)
                    .map(this::toUserResponse);
        }

        return userRepository
                .findParentsByOrganization(organizationId, effectivePageable)
                .map(this::toUserResponse);
    }


    // ============================================================
    // HELPERS
    // ============================================================

    private void verifyUserBelongsToOrganization(
            UUID userId,
            UUID organizationId
    ) {

        boolean exists =
                userRepository.existsByIdAndOrganizationId(
                        userId,
                        organizationId
                );

        if (!exists) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "User not found in organization"
            );
        }
    }


    private void verifyBranchBelongsToOrganization(
            UUID branchId,
            UUID organizationId
    ) {

        boolean exists =
                branchRepository
                        .existsByIdAndOrganizationId(
                                branchId,
                                organizationId
                        );

        if (!exists) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Branch not found in organization"
            );
        }
    }


    private UserResponse toUserResponse(User user) {

        return new UserResponse(
                user.getId(),
                user.getOrganization().getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getOtherNames(),
                user.getPhone(),
                null,
                user.getIsActive(),
                user.getCreatedAt()
        );
    }

    /** Single-record variant: also carries the custom fields this caller is allowed to see. */
    private UserResponse toDetailedUserResponse(User user) {
        return toUserResponse(user).withCustomFields(
                customFieldService.visibleTo(FormPurpose.USER_REGISTRATION, user.getCustomFields()));
    }


    // ============================================================
    // TEMPORARY PASSWORD
    // ============================================================

    private void saveResourceScopes(UserRoleAssignment assignment, List<ResourceScopeRequest> resourceScopes,
                                    UUID organizationId, Branch assignmentBranch) {
        if (resourceScopes == null || resourceScopes.isEmpty()) {
            return;
        }

        Set<String> uniqueResources = new HashSet<>();
        for (ResourceScopeRequest scope : resourceScopes) {
            if (scope == null || scope.resourceType() == null || scope.resourceId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resource type and ID are required");
            }
            String key = scope.resourceType().name() + ":" + scope.resourceId();
            if (!uniqueResources.add(key)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate resource scope");
            }

            UUID resourceOrganizationId;
            UUID resourceBranchId = null;
            switch (scope.resourceType()) {
                case CLASS_SECTION -> {
                    ClassSection resource = classSectionRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getOrganization().getId();
                    resourceBranchId = resource.getBranch().getId();
                }
                case CLASS -> {
                    Classes resource = classesRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getOrganization().getId();
                    if (assignmentBranch != null) {
                        List<ClassSection> resourceSections = classSectionRepository.findByClassesId(resource.getId());
                        if (resourceSections.isEmpty() || resourceSections.stream()
                                .anyMatch(section -> section.getBranch() == null
                                        || !assignmentBranch.getId().equals(section.getBranch().getId()))) {
                            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found");
                        }
                    }
                }
                case SUBJECT -> {
                    Subject resource = subjectRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getOrganization().getId();
                    if (assignmentBranch != null) {
                        List<ClassSectionSubject> resourceSections =
                                classSectionSubjectRepository.findBySubjectId(resource.getId());
                        if (resourceSections.isEmpty() || resourceSections.stream()
                                .anyMatch(link -> link.getClassSection() == null
                                        || link.getClassSection().getBranch() == null
                                        || !assignmentBranch.getId().equals(
                                        link.getClassSection().getBranch().getId()))) {
                            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found");
                        }
                    }
                }
                case STUDENT -> {
                    StudentProfile resource = studentProfileRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getOrganization().getId();
                    resourceBranchId = resource.getBranch().getId();
                }
                case RESULT -> {
                    TermResult resource = termResultRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getStudentProfile().getOrganization().getId();
                    resourceBranchId = resource.getClassSection().getBranch().getId();
                }
                case ASSESSMENT_CONFIG -> {
                    AssessmentConfig resource = assessmentConfigRepository.findById(scope.resourceId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found"));
                    resourceOrganizationId = resource.getOrganization().getId();
                    resourceBranchId = resource.getBranch().getId();
                }
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported resource type");
            }

            if (!organizationId.equals(resourceOrganizationId)
                    || (assignmentBranch != null && !assignmentBranch.getId().equals(resourceBranchId))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Scoped resource not found");
            }

            assignmentResourceScopeRepository.save(AssignmentResourceScope.builder()
                    .assignment(assignment)
                    .resourceType(scope.resourceType())
                    .resourceId(scope.resourceId())
                    .createdAt(java.time.Instant.now())
                    .build());
        }
    }
    public static String generateTemporaryPassword() {

        int length = 12;

        String charSet =
                "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
                        + "abcdefghijklmnopqrstuvwxyz"
                        + "0123456789"
                        + "!@#$%^&*()-_=+[]{}|;:,.<>?";

        Random random = new Random();

        StringBuilder password =
                new StringBuilder(length);

        for (int i = 0; i < length; i++) {

            int randomIndex =
                    random.nextInt(charSet.length());

            password.append(
                    charSet.charAt(randomIndex)
            );
        }

        return password.toString();
    }
}
