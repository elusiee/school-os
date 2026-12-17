package com.empuci.school_mgt_system.modules.staff.service;

import com.empuci.school_mgt_system.modules.identity.dto.request.RoleAssignRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserCreateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserUpdateRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserResponse;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.service.UserService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.staff.dto.*;
import com.empuci.school_mgt_system.modules.staff.repository.StaffRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StaffService {
    private final UserService userService;
    private final StaffRepository staffRepository;
    private final UserRoleAssignmentRepository assignments;

    @Transactional(readOnly = true)
    public Page<StaffResponse> list(Pageable pageable) {
        UUID orgId = requireOrganization();
        UUID branchId = BranchContext.getBranchId();
        Page<User> page = branchId == null
                ? staffRepository.findInOrganization(orgId, pageable)
                : staffRepository.findInBranch(branchId, pageable);
        return page.map(this::toResponse);
    }

    @Transactional
    public StaffResponse create(StaffCreateRequest request) {
        UserResponse created = userService.createUser(new UserCreateRequest(
                request.email(), request.password(), request.firstName(), request.lastName(), request.otherNames(), request.phone(), null, request.customFields()));
        return toResponse(created);
    }

    @Transactional
    public StaffResponse update(UUID id, StaffUpdateRequest request) {
        requireStaffInCurrentBranch(id);
        return toResponse(userService.updateUser(id,
                new UserUpdateRequest(request.firstName(), request.lastName(), request.otherNames(), request.phone(), null, null, request.customFields())));
    }

    @Transactional
    public StaffResponse deactivate(UUID id) {
        requireStaffInCurrentBranch(id);
        return toResponse(userService.setActive(id, false));
    }

    @Transactional
    public StaffRoleResponse assignRole(UUID id, StaffRoleAssignmentRequest request) {
        UUID branch = request.scopeType().name().equals("BRANCH") ? request.branchId() : null;
        if (request.scopeType().name().equals("BRANCH") && branch == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "branchId is required for branch scoped roles");
        }
        if (branch != null && BranchContext.getBranchId() != null
                && !branch.equals(BranchContext.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Role assignment is outside the active branch");
        }
        UserRoleAssignment assignment = userService.assignRole(id,
                new RoleAssignRequest(request.roleId(), request.scopeType(), branch, null, request.resourceScopes()));
        return new StaffRoleResponse(assignment.getId(), assignment.getUser().getId(),
                assignment.getRole().getId(), assignment.getRole().getName(),
                assignment.getScopeType(), assignment.getBranchId());
    }

    private UUID requireOrganization() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return id;
    }

    private StaffResponse toResponse(UserResponse response) {
        return new StaffResponse(response.id(), response.organizationId(), response.email(),
                response.firstName(), response.lastName(), response.otherNames(), response.phone(), Boolean.TRUE.equals(response.isActive()),
                visibleRoleNames(response.id(), response.organizationId()), response.createdAt());
    }

    private StaffResponse toResponse(User user) {
        return new StaffResponse(user.getId(), user.getOrganization().getId(), user.getEmail(),
                user.getFirstName(), user.getLastName(), user.getOtherNames(), user.getPhone(), Boolean.TRUE.equals(user.getIsActive()),
                visibleRoleNames(user.getId(), user.getOrganization().getId()), user.getCreatedAt());
    }

    private void requireStaffInCurrentBranch(UUID userId) {
        UUID organizationId = requireOrganization();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) return;
        boolean visibleStaff = visibleAssignments(userId, organizationId).stream()
                .anyMatch(assignment -> assignment.getRole() != null
                        && !"PARENT".equalsIgnoreCase(assignment.getRole().getName()));
        if (!visibleStaff) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found");
        }
    }

    private List<UserRoleAssignment> visibleAssignments(UUID userId, UUID organizationId) {
        UUID branchId = BranchContext.getBranchId();
        return assignments.findByUserIdAndOrganizationId(userId, organizationId).stream()
                .filter(assignment -> branchId == null
                        || assignment.getScopeType() == ScopeType.ORGANIZATION
                        || (assignment.getScopeType() == ScopeType.BRANCH
                        && branchId.equals(assignment.getBranchId())))
                .toList();
    }

    private List<String> visibleRoleNames(UUID userId, UUID organizationId) {
        return visibleAssignments(userId, organizationId).stream()
                .filter(assignment -> assignment.getRole() != null)
                .map(assignment -> assignment.getRole().getName())
                .distinct()
                .sorted()
                .toList();
    }
}
