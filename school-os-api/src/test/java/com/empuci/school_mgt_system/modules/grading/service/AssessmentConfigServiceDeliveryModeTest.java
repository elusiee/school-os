package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssessmentConfigServiceDeliveryModeTest {

    private final AssessmentConfigRepository configRepository = mock(AssessmentConfigRepository.class);
    private final TermRepository termRepository = mock(TermRepository.class);
    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final AssessmentConfigService service = new AssessmentConfigService(
            configRepository, termRepository, securityHelper, authorizationService);

    private Organization organization;
    private Branch branch;
    private AssessmentConfig config;
    private UUID userId;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School")
                .slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main")
                .organization(organization).build();
        config = AssessmentConfig.builder().id(UUID.randomUUID()).name("Exam")
                .branch(branch).organization(organization).isLocked(false).build();
        userId = UUID.randomUUID();

        BranchContext.setBranchId(branch.getId());
        TenantContext.setOrganizationId(organization.getId());
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(configRepository.findForUpdateById(config.getId())).thenReturn(Optional.of(config));
        when(authorizationService.hasResourceAccess(
                userId, organization.getId(), branch.getId(), "ASSESSMENT_CONFIG_UPDATE",
                ResourceType.ASSESSMENT_CONFIG, config.getId())).thenReturn(true);
        when(configRepository.save(any(AssessmentConfig.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterEach
    void clearContext() {
        BranchContext.clear();
        TenantContext.clear();
    }

    @Test
    void existingComponentsDefaultToPaperAndSingleActivity() {
        AssessmentConfig legacy = AssessmentConfig.builder().build();

        assertThat(legacy.getDeliveryMode()).isEqualTo(AssessmentDeliveryMode.PAPER);
        assertThat(legacy.getAggregationPolicy()).isEqualTo(AssessmentAggregationPolicy.SINGLE);
    }

    @Test
    void unlockedComponentCanBeConfiguredForCbtWithExplicitSinglePolicy() {
        AssessmentConfig updated = service.updateAssessmentConfig(branch.getId(), config.getId(),
                updateRequest(AssessmentDeliveryMode.CBT, AssessmentAggregationPolicy.SINGLE));

        assertThat(updated.getDeliveryMode()).isEqualTo(AssessmentDeliveryMode.CBT);
        assertThat(updated.getAggregationPolicy()).isEqualTo(AssessmentAggregationPolicy.SINGLE);
        verify(configRepository).save(config);
    }

    @Test
    void lockedComponentCannotChangeDeliveryModeOrAggregationPolicy() {
        config.setIsLocked(true);

        assertThatThrownBy(() -> service.updateAssessmentConfig(branch.getId(), config.getId(),
                updateRequest(AssessmentDeliveryMode.CBT, AssessmentAggregationPolicy.SINGLE)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deliveryMode");

        verify(configRepository, org.mockito.Mockito.never()).save(any(AssessmentConfig.class));
    }

    private AssessmentConfigUpdateRequest updateRequest(
            AssessmentDeliveryMode deliveryMode,
            AssessmentAggregationPolicy aggregationPolicy) {
        return new AssessmentConfigUpdateRequest(null, null, null, null,
                null, null, null, null, deliveryMode, aggregationPolicy);
    }
}
