package com.empuci.school_mgt_system.modules.reports.repository;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface ReportJobRepository extends JpaRepository<ReportJob, UUID> {
    Page<ReportJob> findByOrganizationIdAndBranchId(UUID organizationId, UUID branchId, Pageable pageable);
    Page<ReportJob> findByOrganizationId(UUID organizationId, Pageable pageable);
}
