package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyBulkOperation;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyBulkOperationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GatePolicyBulkOperationReceiptService {
    private final GatePolicyBulkOperationRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GatePolicyBulkOperation markFailed(GatePolicyBulkOperation operation) {
        return repository.saveAndFlush(operation);
    }
}
