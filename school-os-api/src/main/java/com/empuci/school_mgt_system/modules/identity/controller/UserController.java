package com.empuci.school_mgt_system.modules.identity.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.identity.dto.request.RoleAssignRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserCreateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserUpdateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.AdminPasswordResetRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserResponse;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserRoleAssignmentResponse;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.service.UserService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "user_management", displayName = "user management")
public class UserController {

    private final UserService userService;


    // ============================================================
    // CREATE USER
    // ============================================================

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'USER_CREATE')")
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody UserCreateRequest request
    ) {

        UserResponse response =
                userService.createUser(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(sanitizeResponse(response));
    }


    // ============================================================
    // LIST USERS
    // ============================================================

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_VIEW')")
    public ResponseEntity<Page<UserResponse>> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {

        /*
         * BranchContext has already been established by
         * BranchInterceptor before this controller executes.
         *
         * We therefore don't need to manually inspect
         * X-Active-Branch here.
         */

        Page<UserResponse> response =
                userService.getUsersInOrganization(
                        search,
                        PageRequest.of(page, size)
                );

        return ResponseEntity.ok(response);
    }


    // ============================================================
    // ASSIGN ROLE
    // ============================================================

    @PostMapping("/{userId}/roles")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_ASSIGN')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "roles_permissions", displayName = "roles permissions")
    public ResponseEntity<UserRoleAssignmentResponse> assignRole(
            @PathVariable UUID userId,
            @Valid @RequestBody RoleAssignRequest request
    ) {

        /*
         * The request contains:
         *
         * roleId
         * scopeType
         * branchId
         *
         * The controller does NOT decide whether the caller
         * is ADMIN / SUPER_ADMIN / TEACHER.
         *
         * Permission:
         *
         *     ROLE_ASSIGN
         *
         * is what controls access.
         *
         * UserService then validates:
         *
         *     - target user belongs to organization
         *     - role belongs to organization
         *     - branch belongs to organization
         *     - scope is valid
         *     - duplicate assignment
         */

        UserRoleAssignmentResponse assignment =
                userService.assignRoleAndDescribe(
                        userId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(assignment);
    }


    // ============================================================
    // GET USER ASSIGNMENTS
    // ============================================================

    @GetMapping("/{userId}/roles")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ROLE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "roles_permissions", displayName = "roles permissions")
    public ResponseEntity<List<UserRoleAssignmentResponse>> getUserRoles(
            @PathVariable UUID userId
    ) {

        /*
         * No role-name inspection here.
         *
         * If a caller has ROLE_VIEW, they can view
         * authorization assignments according to the
         * authorization rules of the service.
         */

        return ResponseEntity.ok(
                userService.getUserRoleAssignments(userId)
        );
    }


    // ============================================================
    // GET USER PROFILE
    // ============================================================

    @GetMapping("/{userId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_VIEW')")
    public ResponseEntity<UserResponse> getUserProfile(
            @PathVariable UUID userId
    ) {

        return ResponseEntity.ok(
                userService.getUserById(userId)
        );
    }


    // ============================================================
    // UPDATE USER
    // ============================================================

    @PutMapping("/{userId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_UPDATE')")
    public ResponseEntity<UserResponse> updateUserProfile(
            @PathVariable UUID userId,
            @Valid @RequestBody UserUpdateRequest request
    ) {

        UserResponse response =
                userService.updateUser(
                        userId,
                        request
                );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{userId}/disable")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_DISABLE')")
    public ResponseEntity<UserResponse> disable(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.setActive(userId, false));
    }

    @PostMapping("/{userId}/enable")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_ENABLE')")
    public ResponseEntity<UserResponse> enable(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.setActive(userId, true));
    }

    @PostMapping("/{userId}/archive")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_UPDATE')")
    public ResponseEntity<UserResponse> archive(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.archiveUser(userId));
    }

    @PostMapping("/{userId}/restore")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_UPDATE')")
    public ResponseEntity<UserResponse> restore(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.restoreUser(userId));
    }

    @PostMapping("/{userId}/reset-password")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_RESET_PASSWORD')")
    public ResponseEntity<UserResponse> resetPassword(
            @PathVariable UUID userId) {
        return ResponseEntity.ok(userService.resetPassword(userId));
    }


    // ============================================================
    // REVOKE ROLE ASSIGNMENT
    // ============================================================

    @DeleteMapping("/{userId}/roles/{assignmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_REVOKE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "roles_permissions", displayName = "roles permissions")
    public ResponseEntity<Void> revokeRoleAssignment(
            @PathVariable UUID userId,
            @PathVariable UUID assignmentId
    ) {

        /*
         * IMPORTANT:
         *
         * We now revoke an ASSIGNMENT, not a Role.
         *
         * Why?
         *
         * The same role can exist at multiple scopes:
         *
         *     Teacher
         *       ├── ORGANIZATION
         *       └── BRANCH A
         *
         * Therefore:
         *
         *     userId + roleId
         *
         * is not enough to uniquely identify what
         * should be revoked.
         *
         * assignmentId is the actual RBAC mapping.
         */

        userService.revokeAssignment(
                userId,
                assignmentId
        );

        return ResponseEntity.noContent().build();
    }


    // ============================================================
    // GET USER ASSIGNMENTS EFFECTIVE IN A BRANCH
    // ============================================================

    @GetMapping("/{userId}/roles/effective")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "roles_permissions", displayName = "roles permissions")
    public ResponseEntity<List<UserRoleAssignmentResponse>> getEffectiveRoles(
            @PathVariable UUID userId
    ) {

        /*
         * BranchInterceptor has already established:
         *
         *     BranchContext = active branch
         *
         * The service can therefore determine:
         *
         *     ORGANIZATION assignments
         *     +
         *     BRANCH assignments
         *
         * for the current branch.
         */

        return ResponseEntity.ok(
                userService.getEffectiveRoleAssignments(
                        userId,
                        getActiveBranchId()
                )
        );
    }


    // ============================================================
    // GET USER IN CURRENT BRANCH
    // ============================================================

    @GetMapping("/{userId}/branch")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'USER_VIEW')")
    public ResponseEntity<UserResponse> getUserInCurrentBranch(
            @PathVariable UUID userId
    ) {

        UUID branchId = getActiveBranchId();

        return ResponseEntity.ok(
                userService.getUserByIdAndBranch(
                        userId,
                        branchId
                )
        );
    }


    // ============================================================
    // UPDATE USER IN CURRENT BRANCH
    // ============================================================

    @PutMapping("/{userId}/branch")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'USER_UPDATE')")
    public ResponseEntity<UserResponse> updateUserInCurrentBranch(
            @PathVariable UUID userId,
            @Valid @RequestBody UserUpdateRequest request
    ) {

        UUID branchId = getActiveBranchId();

        return ResponseEntity.ok(
                userService.updateUserInBranch(
                        userId,
                        branchId,
                        request
                )
        );
    }

    // ============================================================
    // UPDATE USER IN ORGANIZATION
    // ============================================================


    @PutMapping("/{userId}/organization")
    @PreAuthorize(
            "@authorizationEvaluator.hasOrganizationPermission(authentication, 'USER_UPDATE')"
    )
    public ResponseEntity<UserResponse> updateUserInOrganization(
            @PathVariable UUID userId,
            @Valid @RequestBody UserUpdateRequest request
    ) {
        return ResponseEntity.ok(
                userService.updateUserInOrganization(
                        userId,
                        request
                )
        );
    }



    // ============================================================
    // LIST USERS IN CURRENT BRANCH
    // ============================================================

    @GetMapping("/branch")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'USER_VIEW')")
    public ResponseEntity<Page<UserResponse>> listUsersInCurrentBranch(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {

        UUID branchId = getActiveBranchId();

        return ResponseEntity.ok(
                userService.getUsersInBranch(
                        branchId,
                        search,
                        PageRequest.of(page, size)
                )
        );
    }


    // ============================================================
    // LIST PARENTS (OPTIONAL BRANCH FILTER)
    // ============================================================

    @GetMapping("/branch/parents")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "guardian_records", displayName = "guardian records")
    public ResponseEntity<Page<UserResponse>> listParents(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                userService.getParents(
                        branchId,
                        PageRequest.of(page, size)
                )
        );
    }


    // ============================================================
    // ACTIVE BRANCH
    // ============================================================

    private UUID getActiveBranchId() {

        UUID branchId =
                BranchContext.getBranchId();

        if (branchId == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "An active branch is required for this operation"
            );
        }

        return branchId;
    }


    // ============================================================
    // RESPONSE SANITIZATION
    // ============================================================

    private UserResponse sanitizeResponse(
            UserResponse original
    ) {

        return new UserResponse(
                original.id(),
                original.organizationId(),
                original.email(),
                original.firstName(),
                original.lastName(),
                original.otherNames(),
                original.phone(),
                null,
                original.isActive(),
                original.createdAt(),
                original.customFields()
        );
    }
}
