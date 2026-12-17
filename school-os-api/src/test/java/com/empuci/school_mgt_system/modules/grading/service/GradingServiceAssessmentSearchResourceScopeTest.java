package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentSearchCriteria;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;

@ExtendWith(MockitoExtension.class)
class GradingServiceAssessmentSearchResourceScopeTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID CONFIG_ID = UUID.randomUUID();

    @Mock private AssessmentConfigRepository configRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityHelper;
    @InjectMocks private GradingService gradingService;

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void preservesAuthorizedResultCountWhenPagingResourceScopedResults() {
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        BranchContext.setBranchId(BRANCH_ID);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.getAccessibleResourceIds(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "ASSESSMENT_VIEW", ResourceType.ASSESSMENT_CONFIG))
                .thenReturn(new ResourceAccess(false, Set.of(CONFIG_ID)));

        var pageable = PageRequest.of(0, 1);
        AssessmentConfig config = mock(AssessmentConfig.class);
        when(config.getId()).thenReturn(CONFIG_ID);
        when(configRepository.findAll(
                org.mockito.ArgumentMatchers.<Specification<AssessmentConfig>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(config), pageable, 3));

        var result = gradingService.searchAssessmentConfigurations(
                new AssessmentSearchCriteria(null, null, null, null, null, null), pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getTotalElements()).isEqualTo(3);
        verify(authorizationService).getAccessibleResourceIds(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "ASSESSMENT_VIEW", ResourceType.ASSESSMENT_CONFIG);

        ArgumentCaptor<Specification<AssessmentConfig>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        verify(configRepository).findAll(specificationCaptor.capture(), eq(pageable));
        Root<AssessmentConfig> root = mock(Root.class, RETURNS_DEEP_STUBS);
        specificationCaptor.getValue().toPredicate(root, mock(CriteriaQuery.class),
                mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS));
        verify(root.get("id")).in(Set.of(CONFIG_ID));
    }

    @Test
    void deniesAllAssessmentConfigsWhenResourceGrantIsEmpty() {
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        BranchContext.setBranchId(BRANCH_ID);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.getAccessibleResourceIds(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "ASSESSMENT_VIEW", ResourceType.ASSESSMENT_CONFIG))
                .thenReturn(new ResourceAccess(false, Set.of()));

        var pageable = PageRequest.of(0, 10);
        when(configRepository.findAll(
                org.mockito.ArgumentMatchers.<Specification<AssessmentConfig>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        var result = gradingService.searchAssessmentConfigurations(
                new AssessmentSearchCriteria(null, null, null, null, null, null), pageable);

        assertThat(result.getContent()).isEmpty();
        ArgumentCaptor<Specification<AssessmentConfig>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        verify(configRepository).findAll(specificationCaptor.capture(), eq(pageable));
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        specificationCaptor.getValue().toPredicate(mock(Root.class, RETURNS_DEEP_STUBS),
                mock(CriteriaQuery.class), criteriaBuilder);
        verify(criteriaBuilder).disjunction();
    }
}
