package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelRoom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelRoomRepository extends JpaRepository<HostelRoom, UUID> {
    List<HostelRoom> findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(UUID organizationId, UUID branchId);
    List<HostelRoom> findByOrganizationIdAndBranchIdAndBuildingIdOrderByRoomNumberAsc(
            UUID organizationId, UUID branchId, UUID buildingId);
    List<HostelRoom> findByOrganizationIdAndBranchIdAndFloorIdOrderByRoomNumberAsc(
            UUID organizationId, UUID branchId, UUID floorId);
    Optional<HostelRoom> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndFloorIdAndRoomNumber(
            UUID organizationId, UUID branchId, UUID floorId, String roomNumber);
}
