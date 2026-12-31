package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelBed;
import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelBedRepository extends JpaRepository<HostelBed, UUID> {
    List<HostelBed> findByOrganizationIdAndBranchIdAndRoomIdOrderByBedCodeAsc(
            UUID organizationId, UUID branchId, UUID roomId);

    List<HostelBed> findByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);

    Optional<HostelBed> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);

    boolean existsByOrganizationIdAndBranchIdAndRoomIdAndBedCode(
            UUID organizationId, UUID branchId, UUID roomId, String bedCode);

    long countByOrganizationIdAndBranchIdAndStatus(UUID organizationId, UUID branchId, BedStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT b FROM HostelBed b
        WHERE b.id = :bedId
          AND b.organizationId = :organizationId
          AND b.branchId = :branchId
        """)
    Optional<HostelBed> findByIdForUpdate(
            @Param("bedId") UUID bedId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );
}
