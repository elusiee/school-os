package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.modules.finance.entity.PaymentAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface PaymentAdjustmentRepository extends JpaRepository<PaymentAdjustment, UUID> {
    boolean existsByTransactionIdAndType(UUID transactionId, PaymentAdjustment.AdjustmentType type);
    java.util.List<PaymentAdjustment> findByTransactionId(UUID transactionId);
    java.util.List<PaymentAdjustment> findByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);
}
