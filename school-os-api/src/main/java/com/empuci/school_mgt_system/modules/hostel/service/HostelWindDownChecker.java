package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleWindDownChecker;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.BoardingAllocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Integrates Hostel allocations with the S1 {@code ModuleActivationService} wind-down check
 * so disabling Hostel for an organisation or branch is blocked when active/scheduled/approved
 * allocations still exist unless explicitly forced with an audited reason.
 */
@Component
@RequiredArgsConstructor
public class HostelWindDownChecker implements ModuleWindDownChecker {

    private static final List<BoardingAllocationStatus> OCCUPYING_STATUSES = List.of(
            BoardingAllocationStatus.APPROVED,
            BoardingAllocationStatus.SCHEDULED,
            BoardingAllocationStatus.ACTIVE
    );

    private final BoardingAllocationRepository allocationRepository;

    @Override
    public ManagedModule module() {
        return ManagedModule.HOSTEL;
    }

    @Override
    public Map<String, Long> activeBlockers(UUID organizationId, UUID branchId) {
        long count = allocationRepository.countActiveByScope(organizationId, branchId, OCCUPYING_STATUSES);
        return count > 0 ? Map.of("activeOrScheduledAllocations", count) : Map.of();
    }
}
