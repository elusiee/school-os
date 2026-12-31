package com.empuci.school_mgt_system.modules.transport.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleWindDownChecker;
import com.empuci.school_mgt_system.modules.transport.repository.TransportStaffAssignmentRepository;
import com.empuci.school_mgt_system.modules.transport.repository.TransportStudentAllocationRepository;
import com.empuci.school_mgt_system.modules.transport.repository.TransportVehicleAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Integrates Transportation with S1 {@code ModuleActivationService} wind-down protection.
 * Blocks disabling Transportation when active or future-effective student allocations,
 * staff assignments, or vehicle assignments remain (unless forced with an audited reason).
 * Historical/terminal rows, GPS device metadata, catalogues, and route definitions do NOT block.
 */
@Component
@RequiredArgsConstructor
public class TransportWindDownChecker implements ModuleWindDownChecker {

    private final TransportStudentAllocationRepository allocationRepository;
    private final TransportStaffAssignmentRepository staffAssignmentRepository;
    private final TransportVehicleAssignmentRepository vehicleAssignmentRepository;

    @Override
    public ManagedModule module() {
        return ManagedModule.TRANSPORTATION;
    }

    @Override
    public Map<String, Long> activeBlockers(UUID organizationId, UUID branchId) {
        LocalDate today = LocalDate.now();
        Map<String, Long> blockers = new LinkedHashMap<>();

        long allocations = allocationRepository.countActiveOrFutureForWindDown(organizationId, branchId, today);
        if (allocations > 0) blockers.put("activeOrFutureStudentAllocations", allocations);

        long staff = staffAssignmentRepository.countActiveOrFutureForWindDown(organizationId, branchId, today);
        if (staff > 0) blockers.put("activeOrFutureStaffAssignments", staff);

        long vehicles = vehicleAssignmentRepository.countActiveOrFutureForWindDown(organizationId, branchId, today);
        if (vehicles > 0) blockers.put("activeOrFutureVehicleAssignments", vehicles);

        return blockers;
    }
}
