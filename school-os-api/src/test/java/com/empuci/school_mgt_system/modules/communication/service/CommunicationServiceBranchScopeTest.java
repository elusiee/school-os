package com.empuci.school_mgt_system.modules.communication.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.communication.repository.MessageRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommunicationServiceBranchScopeTest {
    @Mock private AuthorizationService authorization;
    @Mock private MessageRepository messages;
    @Mock private SecurityContextHelper security;
    @Mock private UserRepository users;
    @InjectMocks private CommunicationService service;

    @Test
    void messageAudienceRolesAreResolvedForTheActiveBranch() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        User actor = mock(User.class);
        Organization organization = mock(Organization.class);
        PageRequest pageable = PageRequest.of(0, 20);

        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        when(actor.getOrganization()).thenReturn(organization);
        when(actor.getId()).thenReturn(userId);
        when(organization.getId()).thenReturn(organizationId);
        when(authorization.getUserRoles(userId, organizationId, branchId)).thenReturn(Set.of("TEACHER"));
        when(messages.findVisible(organizationId, branchId, userId, Set.of("TEACHER"), pageable))
                .thenReturn(Page.empty(pageable));

        try (MockedStatic<TenantContext> tenant = mockStatic(TenantContext.class);
             MockedStatic<BranchContext> branch = mockStatic(BranchContext.class)) {
            tenant.when(TenantContext::getOrganizationId).thenReturn(organizationId);
            branch.when(BranchContext::getBranchId).thenReturn(branchId);

            service.listMessages(pageable);
        }

        verify(authorization).getUserRoles(userId, organizationId, branchId);
        verify(authorization, never()).getUserRoles(userId, organizationId);
        verify(messages).findVisible(organizationId, branchId, userId, Set.of("TEACHER"), pageable);
    }
}
