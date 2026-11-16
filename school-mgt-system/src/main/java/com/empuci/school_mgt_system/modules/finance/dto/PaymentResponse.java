package com.empuci.school_mgt_system.modules.finance.dto;

import com.empuci.school_mgt_system.modules.finance.entity.PaymentMethod;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID studentProfileId, UUID branchId, BigDecimal amount,
                              PaymentMethod paymentMethod, String paymentReference,
                              TransactionStatus status, Instant createdAt) {}
