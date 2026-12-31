package com.empuci.school_mgt_system.modules.transport;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.modules.transport.repository.TransportStaffAssignmentRepository;
import com.empuci.school_mgt_system.modules.transport.repository.TransportStudentAllocationRepository;
import com.empuci.school_mgt_system.modules.transport.repository.TransportVehicleAssignmentRepository;
import com.empuci.school_mgt_system.modules.transport.service.TransportWindDownChecker;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TransportWindDownCheckerTest {

    @Test
    void reportsOnlyActiveOrFutureOperationalBlockersAndAllowsHistoricalRecords() {
        var allocRepo = mock(TransportStudentAllocationRepository.class);
        var staffRepo = mock(TransportStaffAssignmentRepository.class);
        var vehRepo = mock(TransportVehicleAssignmentRepository.class);
        var checker = new TransportWindDownChecker(allocRepo, staffRepo, vehRepo);

        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        assertThat(checker.module()).isEqualTo(ManagedModule.TRANSPORTATION);

        // No active/future records -> empty blockers map (historical/terminal rows do not block)
        when(allocRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(0L);
        when(staffRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(0L);
        when(vehRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(0L);
        assertThat(checker.activeBlockers(orgId, branchId)).isEmpty();

        // Active records present -> all three categories reported
        when(allocRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(5L);
        when(staffRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(2L);
        when(vehRepo.countActiveOrFutureForWindDown(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(1L);
        Map<String, Long> blockers = checker.activeBlockers(orgId, branchId);
        assertThat(blockers).containsEntry("activeOrFutureStudentAllocations", 5L)
                .containsEntry("activeOrFutureStaffAssignments", 2L)
                .containsEntry("activeOrFutureVehicleAssignments", 1L);
    }
}
