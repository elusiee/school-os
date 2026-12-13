package com.empuci.school_mgt_system.modules.audit.service;

import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock AuditLogRepository logs;
    @Mock BranchRepository branches;
    @Mock OrganizationRepository organizations;

    AuditService auditService;

    @BeforeEach
    void setUp() {
        auditService = new AuditService(logs, branches, organizations);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordSystemEvent_persistsNullActorWhenTenantValid() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        Organization org = new Organization();
        org.setId(orgId);
        when(organizations.findById(orgId)).thenReturn(Optional.of(org));
        when(logs.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        auditService.recordSystemEvent(null, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", UUID.randomUUID(),
                "application_id=x; reason=test");

        ArgumentCaptor<AuditLog> cap = ArgumentCaptor.forClass(AuditLog.class);
        verify(logs).save(cap.capture());
        assertNull(cap.getValue().getActor());
        assertEquals(org, cap.getValue().getOrganization());
    }

    @Test
    void recordSystemEvent_refusesWhenNoTenantContext() {
        TenantContext.clear();
        auditService.recordSystemEvent(null, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", UUID.randomUUID(), "d");
        verifyNoInteractions(organizations);
        verifyNoInteractions(logs);
    }

    @Test
    void recordSystemEvent_rejectsInvalidBranchForTenant() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        Organization org = new Organization();
        org.setId(orgId);
        UUID branchId = UUID.randomUUID();
        when(organizations.findById(orgId)).thenReturn(Optional.of(org));
        when(branches.findByIdAndOrganizationId(branchId, orgId)).thenReturn(Optional.empty());

        auditService.recordSystemEvent(branchId, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", UUID.randomUUID(), "d");
        verify(logs, never()).save(any());
    }
}
