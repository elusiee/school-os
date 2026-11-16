package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationManagementService {
    private final InternalNotificationRepository notifications;
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserRoleAssignmentRepository assignments;
    private final BranchRepository branches;
    private final SecurityContextHelper security;
    private final AuthorizationService authorization;

    @Transactional
    public NotificationResponse send(NotificationManageRequest request) {
        User actor = actor();
        User target = request.targetUserId() == null ? null : users.findByOrganizationIdAndId(org(), request.targetUserId())
                .orElseThrow(() -> notFound("Target user is not in this organization"));
        if (target != null && BranchContext.getBranchId() != null
                && !authorization.hasBranchAccess(target.getId(), org(), BranchContext.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Target user is outside the active branch");
        }
        String targetRole = normalize(request.targetRole());
        if (target != null && targetRole != null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Specify either targetUserId or targetRole, not both");
        if (target == null && targetRole == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "targetUserId or targetRole is required");
        if (targetRole != null) {
            var role = roles.findByOrganizationIdAndName(org(), targetRole)
                    .orElseThrow(() -> notFound("Target role is not in this organization"));
            UUID branchId = BranchContext.getBranchId();
            if (branchId != null && !assignments.existsRoleInBranch(org(), role.getId(), branchId))
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Target role is not assigned in the active branch");
        }
        InternalNotificationEntity entity = InternalNotificationEntity.builder().organization(actor.getOrganization())
                .branch(branch()).targetUser(target).targetRole(targetRole)
                .title(request.title()).message(request.message()).isRead(false).build();
        return response(notifications.save(entity));
    }
    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(Pageable pageable) {
        return notifications.findByOrganizationIdAndBranchScope(org(), BranchContext.getBranchId(), pageable).map(this::response);
    }
    private User actor() { return users.findById(security.getAuthenticatedUserId()).filter(u -> org().equals(u.getOrganization().getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found")); }
    private com.empuci.school_mgt_system.modules.organization.entity.Branch branch() { UUID id = BranchContext.getBranchId(); return id == null ? null : branches.findByIdAndOrganizationId(id, org()).orElseThrow(() -> notFound("Active branch not found")); }
    private UUID org() { UUID id = TenantContext.getOrganizationId(); if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required"); return id; }
    private String normalize(String value) { return value == null || value.isBlank() ? null : value.trim().toUpperCase(); }
    private ResponseStatusException notFound(String msg) { return new ResponseStatusException(HttpStatus.NOT_FOUND, msg); }
    private NotificationResponse response(InternalNotificationEntity n) { return new NotificationResponse(n.getId(), n.getBranch() == null ? null : n.getBranch().getId(), n.getTargetUser() == null ? null : n.getTargetUser().getId(), n.getTargetRole(), n.getTitle(), n.getMessage(), Boolean.TRUE.equals(n.getIsRead()), n.getCreatedAt()); }
}
