package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.modules.finance.entity.TransactionItem;

import java.util.UUID;

public interface TransactionItemRepository extends org.springframework.data.jpa.repository.JpaRepository<TransactionItem, UUID> {
    java.util.List<TransactionItem> findByTransactionId(UUID transactionId);
}