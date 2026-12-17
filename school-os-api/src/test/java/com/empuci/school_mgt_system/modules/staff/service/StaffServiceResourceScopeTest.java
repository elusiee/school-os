package com.empuci.school_mgt_system.modules.staff.service;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.identity.service.UserService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.staff.dto.StaffUpdateRequest;
import com.empuci.school_mgt_system.modules.staff.repository.StaffRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class StaffServiceResourceScopeTest {

    private final UserService userService = mock(UserService.class);
    private final StaffRepository staffRepository = mock(StaffRepository.class);
    private final UserRoleAssignmentRepository assignments = mock(UserRoleAssignmentRepository.class);
    private final StaffService service = new StaffService(userService, staffRepository, assignments);

    private final UUID organizationId = UUID.randomUUID();
    private final UUID activeBranchId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(activeBranchId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void branchScopedUserCannotUpdateStaffOutsideActiveBranch() {
        UUID userId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        when(assignments.findByUserIdAndOrganizationId(userId, organizationId))
                .thenReturn(List.of(assignment("TEACHER", ScopeType.BRANCH, otherBranchId)));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.update(userId, new StaffUpdateRequest("A", "B", null, null, null)));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(userService);
    }

    @Test
    void branchScopedUserCannotDeactivateStaffOutsideActiveBranch() {
        UUID userId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        when(assignments.findByUserIdAndOrganizationId(userId, organizationId))
                .thenReturn(List.of(assignment("TEACHER", ScopeType.BRANCH, otherBranchId)));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.deactivate(userId));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(userService);
    }

    @Test
    void branchScopedStaffResponseOmitsRolesFromOtherBranches() {
        User user = User.builder().id(UUID.randomUUID())
                .organization(Organization.builder().id(organizationId).build())
                .email("staff@example.test").passwordHash("hash")
                .firstName("Staff").lastName("Member").createdAt(OffsetDateTime.now()).build();
        when(staffRepository.findInBranch(eq(activeBranchId), any()))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(assignments.findByUserIdAndOrganizationId(user.getId(), organizationId))
                .thenReturn(List.of(
                        assignment("ORG_MANAGER", ScopeType.ORGANIZATION, null),
                        assignment("TEACHER", ScopeType.BRANCH, activeBranchId),
                        assignment("OTHER_BRANCH_ADMIN", ScopeType.BRANCH, UUID.randomUUID())));

        var result = service.list(PageRequest.of(0, 20));

        assertEquals(List.of("ORG_MANAGER", "TEACHER"), result.getContent().getFirst().roles());
    }

    private UserRoleAssignment assignment(String roleName, ScopeType scopeType, UUID branchId) {
        Branch branch = branchId == null ? null : Branch.builder().id(branchId).build();
        return UserRoleAssignment.builder()
                .role(Role.builder().name(roleName).build())
                .scopeType(scopeType)
                .branch(branch)
                .build();
    }
}
