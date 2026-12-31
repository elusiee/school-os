package com.empuci.school_mgt_system.modules.audit;

import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditDetailSanitizer;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuditDetailSanitizerAndWorkerAuditTest {

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void redactsSensitiveFieldsAndControlCharacters() {
        String raw = "module=HOSTEL; welfareNote=Student disclosed trauma; allergy=peanuts; license_number=DL-9988; qrToken=abc123; status=OK\r\n";
        String clean = AuditDetailSanitizer.sanitize(raw);
        assertThat(clean)
                .contains("module=HOSTEL")
                .contains("status=OK")
                .contains("welfareNote=[REDACTED]")
                .contains("allergy=[REDACTED]")
                .contains("license_number=[REDACTED]")
                .contains("qrToken=[REDACTED]")
                .doesNotContain("trauma")
                .doesNotContain("peanuts")
                .doesNotContain("DL-9988")
                .doesNotContain("abc123")
                .doesNotContain("\r")
                .doesNotContain("\n");
    }

    @Test
    void recordForOrganizationWorksWithoutTenantContextAndBlocksForeignBranch() {
        AuditLogRepository logs = mock(AuditLogRepository.class);
        BranchRepository branches = mock(BranchRepository.class);
        OrganizationRepository orgs = mock(OrganizationRepository.class);
        AuditService service = new AuditService(logs, branches, orgs);

        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID foreignBranchId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        TenantContext.clear();

        when(orgs.findById(orgId)).thenReturn(Optional.of(Organization.builder().id(orgId).build()));
        when(branches.findByIdAndOrganizationId(branchId, orgId)).thenReturn(Optional.of(Branch.builder().id(branchId).build()));
        when(branches.findByIdAndOrganizationId(foreignBranchId, orgId)).thenReturn(Optional.empty());

        service.recordForOrganization(orgId, foreignBranchId, actorId, "TEST", "ENTITY", UUID.randomUUID(), "a=1");
        verify(logs, never()).saveAndFlush(any());

        service.recordForOrganization(orgId, branchId, actorId, "module_org_disabled", "MODULE_SETTINGS",
                UUID.randomUUID(), "module=HOSTEL; secret=topsecret");
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(logs).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("MODULE_ORG_DISABLED");
        assertThat(captor.getValue().getDetails()).contains("secret=[REDACTED]").doesNotContain("topsecret");
    }
}
