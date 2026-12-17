package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.exception.SubscriptionInactiveException;
import com.empuci.school_mgt_system.modules.audit.dto.AuditLogResponse;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.modules.tenantlifecycle.service.TenantLifecycleService;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Integration coverage of subscription enforcement with the real security and tenant filters. */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SubscriptionEnforcementIntegrationTest {

    private static final String SLUG = "greenfield-academy";
    private static final String ORIGIN = "http://localhost:5173";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;

    @MockitoBean private AuthorizationService authorizationService;
    @MockitoBean private PlanEntitlementService planEntitlementService;
    @MockitoBean private AuditService auditService;
    @MockitoBean private TenantLifecycleService lifecycleService;

    private Organization organization;
    private UUID userId;
    private UUID branchId;

    @BeforeEach
    void setUp() {
        // CI databases start from migrations only, so seed the minimal tenant fixture.
        organization = organizationRepository.findBySlug(SLUG).orElseGet(() ->
                organizationRepository.save(Organization.builder()
                        .name("Test School")
                        .slug(SLUG)
                        .subscriptionTier(com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier.BASIC)
                        .hasBranches(false)
                        .build()));
        branchId = branchRepository.findByOrganizationId(organization.getId()).stream()
                .findFirst().map(Branch::getId).orElseGet(() ->
                        branchRepository.save(Branch.builder()
                                .name("Main Campus")
                                .code("MAIN")
                                .isDefault(true)
                                .organization(organization)
                                .build()).getId());
        userId = UUID.randomUUID();
        when(planEntitlementService.enforcementEnabled()).thenReturn(true);
        when(authorizationService.getUserPermissions(eq(userId), eq(organization.getId()), any()))
                .thenReturn(Set.of("AUDIT_LOG_VIEW"));
        when(authorizationService.hasBranchAccess(userId, organization.getId(), branchId)).thenReturn(true);
        when(authorizationService.hasPermission(userId, organization.getId(), branchId, "AUDIT_LOG_VIEW"))
                .thenReturn(true);
        when(authorizationService.hasPermission(userId, organization.getId(), branchId, "SCHOOL_EXPORT"))
                .thenReturn(true);
        when(authorizationService.hasPermission(userId, organization.getId(), branchId, "SCHOOL_DELETE"))
                .thenReturn(true);
        when(authorizationService.hasOrganizationPermission(userId, organization.getId(), null, "SCHOOL_EXPORT"))
                .thenReturn(true);
        when(authorizationService.hasOrganizationPermission(userId, organization.getId(), null, "SCHOOL_DELETE"))
                .thenReturn(true);
        when(lifecycleService.listExports(organization.getId())).thenReturn(List.of());
        when(auditService.search(any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());
    }

    @Test
    void disabledEntitlementIsBlockedEvenWithRbac() throws Exception {
        doThrow(new FeatureNotEntitledException("audit_history", "denied"))
                .when(planEntitlementService).assertFeatureAllowed(
                        eq(organization.getId()), eq("audit_history"), anyString());

        auditRequest().andExpect(status().isForbidden());

        verify(planEntitlementService).assertFeatureAllowed(
                eq(organization.getId()), eq("audit_history"), anyString());
        verify(auditService, never()).search(any(), any(), any(), any(), any());
    }

    @Test
    void enabledEntitlementStillRequiresRbac() throws Exception {
        when(authorizationService.getUserPermissions(eq(userId), eq(organization.getId()), any()))
                .thenReturn(Set.of());
        when(authorizationService.hasPermission(userId, organization.getId(), branchId, "AUDIT_LOG_VIEW"))
                .thenReturn(false);

        auditRequest().andExpect(status().isForbidden());

        verify(auditService, never()).search(any(), any(), any(), any(), any());
    }

    @Test
    void noActiveSubscriptionIsBlockedEvenWithRbac() throws Exception {
        doThrow(new SubscriptionInactiveException("inactive"))
                .when(planEntitlementService).assertFeatureAllowed(
                        eq(organization.getId()), eq("audit_history"), anyString());

        auditRequest().andExpect(status().isForbidden());
    }

    @Test
    void entitledUserWithRbacCanAccessFeature() throws Exception {
        auditRequest().andExpect(status().isOk());
        verify(auditService).search(any(), any(), any(), any(), any());
    }

    @Test
    void tokenFromAnotherOrganisationCannotUseThisWorkspace() throws Exception {
        UUID otherOrgId = UUID.randomUUID();
        String token = token(otherOrgId);

        mockMvc.perform(get("/{slug}/api/v1/audit/logs", SLUG)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantExportRemainsAvailableWhenSubscriptionIsInactive() throws Exception {
        doThrow(new SubscriptionInactiveException("inactive"))
                .when(planEntitlementService).assertFeatureAllowed(any(), anyString(), anyString());

        tenantRequest(get("/{slug}/api/v1/organizations/me/exports", SLUG))
                .andExpect(status().isOk());

        verify(lifecycleService).listExports(organization.getId());
        verify(planEntitlementService, never()).assertFeatureAllowed(any(), anyString(), anyString());
    }

    @Test
    void tenantDeletionRequestRemainsAvailableWhenSubscriptionIsInactive() throws Exception {
        doThrow(new SubscriptionInactiveException("inactive"))
                .when(planEntitlementService).assertFeatureAllowed(any(), anyString(), anyString());
        String body = """
                {"confirmSlug":"%s","reason":"closing","password":"secret"}
                """.formatted(SLUG);

        tenantRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/{slug}/api/v1/organizations/me/deletion-request", SLUG)
                        .contentType("application/json").content(body))
                .andExpect(status().isOk());

        verify(lifecycleService).requestDeletion(eq(organization.getId()), eq(userId),
                any(), any(), any(), any());
    }

    private org.springframework.test.web.servlet.ResultActions tenantRequest(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request
                .header("Origin", ORIGIN)
                .header("Authorization", "Bearer " + token(organization.getId()))
                .header("X-Active-Branch", branchId.toString()));
    }

    private org.springframework.test.web.servlet.ResultActions auditRequest() throws Exception {
        String token = token(organization.getId());
        var request = get("/{slug}/api/v1/audit/logs", SLUG)
                .header("Origin", ORIGIN)
                .header("Authorization", "Bearer " + token);
        request.header("X-Active-Branch", branchId.toString());
        return mockMvc.perform(request);
    }

    private String token(UUID organizationId) {
        Organization tokenOrganization = Organization.builder().id(organizationId).slug(SLUG).name("Test").build();
        User user = User.builder().id(userId).email("user@school.edu").organization(tokenOrganization).build();
        return jwtService.generateToken(user, tokenOrganization);
    }
}
