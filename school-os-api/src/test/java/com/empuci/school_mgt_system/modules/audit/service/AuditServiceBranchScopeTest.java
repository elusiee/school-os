package com.empuci.school_mgt_system.modules.audit.service;

import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditServiceBranchScopeTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();

    @Mock private AuditLogRepository logs;
    @Mock private BranchRepository branches;
    @Mock private OrganizationRepository organizations;

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void branchSearchExcludesOrganizationWideAuditEvents() {
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        BranchContext.setBranchId(BRANCH_ID);
        when(logs.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(Page.empty());

        AuditService service = new AuditService(logs, branches, organizations);
        service.search(null, null, null, null, PageRequest.of(0, 20));

        ArgumentCaptor<Specification<AuditLog>> specification = ArgumentCaptor.forClass(Specification.class);
        verify(logs).findAll(specification.capture(), any(PageRequest.class));

        Root<AuditLog> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<AuditLog> query = mock(CriteriaQuery.class);
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        Predicate predicate = mock(Predicate.class);
        when(criteria.equal(any(Expression.class), any(Object.class))).thenReturn(predicate);
        when(criteria.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);

        assertNotNull(specification.getValue().toPredicate(root, query, criteria));
        verify(criteria).equal(root.get("organization").get("id"), ORGANIZATION_ID);
        verify(criteria).equal(root.get("branch").get("id"), BRANCH_ID);
        verify(criteria, never()).isNull(root.get("branch"));
        verify(criteria, never()).or(any(Predicate[].class));
    }
}
