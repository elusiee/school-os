package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.modules.finance.entity.ManualPaymentAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ManualPaymentAuditRepository extends JpaRepository<ManualPaymentAudit, UUID> {
}
