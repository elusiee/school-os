package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.BoardingTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BoardingTransferRepository extends JpaRepository<BoardingTransfer, UUID> {
    List<BoardingTransfer> findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByTransferDateDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);
}
