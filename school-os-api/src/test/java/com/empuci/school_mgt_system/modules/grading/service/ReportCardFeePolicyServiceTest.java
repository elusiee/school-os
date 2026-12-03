package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.controller.ReportCardFeePolicyController;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardFeePolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardFeePolicyResponse;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardFeeAccessPolicy;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardFeeAccessPolicyRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportCardFeePolicyServiceTest {

    private static final UUID ORG_ID = UUID.randomUUID();
    private static final UUID OTHER_ORG_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();

    @Mock private ReportCardFeeAccessPolicyRepository repository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;

    private ReportCardFeePolicyService service;

    @BeforeEach
    void setUp() {
        service = new ReportCardFeePolicyService(repository, userRepository, auditService);
    }

    @Test
    void unconfiguredSchoolDefaultsToUnrestrictedBackwardCompatibleAccess() {
        when(repository.findByOrganizationId(ORG_ID)).thenReturn(Optional.empty());

        ReportCardFeePolicyResponse response = service.getPolicy(ORG_ID);

        assertEquals(ORG_ID, response.organizationId());
        assertTrue(response.allowPartPaymentAccess());
        assertTrue(response.allowOwingSchoolFees());
        assertTrue(response.allowOwingOtherFees());
        assertFalse(response.configured());
    }

    @Test
    void eachSettingIsPersistedIndependentlyAndIsolatedPerOrganization() {
        User owner = User.builder()
                .id(ACTOR_ID)
                .organization(Organization.builder().id(ORG_ID).build())
                .build();
        when(repository.findByOrganizationId(ORG_ID)).thenReturn(Optional.empty());
        when(repository.findByOrganizationId(OTHER_ORG_ID)).thenReturn(Optional.empty());
        when(userRepository.findByOrganizationIdAndId(ORG_ID, ACTOR_ID)).thenReturn(Optional.of(owner));
        when(repository.save(any(ReportCardFeeAccessPolicy.class))).thenAnswer(inv -> {
            ReportCardFeeAccessPolicy p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            p.setUpdatedAt(Instant.now());
            return p;
        });

        ReportCardFeePolicyResponse updated = service.updatePolicy(
                ORG_ID,
                ACTOR_ID,
                new ReportCardFeePolicyUpdateRequest(true, false, true));

        assertTrue(updated.allowPartPaymentAccess());
        assertFalse(updated.allowOwingSchoolFees());
        assertTrue(updated.allowOwingOtherFees());
        assertTrue(updated.configured());
        verify(auditService).record(eq(owner), eq("UPDATE"), eq("REPORT_CARD_ACCESS_POLICY"), any(), anyString());

        ReportCardFeePolicyResponse otherSchool = service.getPolicy(OTHER_ORG_ID);
        assertTrue(otherSchool.allowOwingSchoolFees());
        assertFalse(otherSchool.configured());
    }

    @Test
    void policyUpdateEndpointRequiresSchoolOwnerRole() throws NoSuchMethodException {
        Method updateMethod = ReportCardFeePolicyController.class.getMethod(
                "updatePolicy", ReportCardFeePolicyUpdateRequest.class);
        PreAuthorize preAuthorize = updateMethod.getAnnotation(PreAuthorize.class);
        assertNotNull(preAuthorize);
        assertEquals("@authorizationEvaluator.hasSchoolOwnerRole(authentication)", preAuthorize.value());
    }
}
