package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyBulkOperation;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyBulkOperationStatus;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyBulkOperationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GatePolicyBulkOperationReceiptServiceTest {
    @Test
    void failedReceiptIsSavedInASeparateTransactionService() {
        GatePolicyBulkOperationRepository repository =
                mock(GatePolicyBulkOperationRepository.class);
        GatePolicyBulkOperationReceiptService service =
                new GatePolicyBulkOperationReceiptService(repository);
        GatePolicyBulkOperation operation = GatePolicyBulkOperation.builder()
                .status(GatePolicyBulkOperationStatus.FAILED)
                .failedStudentId(java.util.UUID.randomUUID())
                .failureValidation("Selected child is invalid")
                .completedAt(Instant.now())
                .build();
        when(repository.saveAndFlush(operation)).thenReturn(operation);

        GatePolicyBulkOperation saved = service.markFailed(operation);

        assertThat(saved).isSameAs(operation);
        verify(repository).saveAndFlush(operation);
    }
}
