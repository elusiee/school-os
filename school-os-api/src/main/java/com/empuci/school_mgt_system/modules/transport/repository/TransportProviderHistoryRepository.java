package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportProviderHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportProviderHistoryRepository extends JpaRepository<TransportProviderHistory, UUID> {
    List<TransportProviderHistory> findByOrganizationIdAndProviderIdOrderByRecordedAtDesc(UUID organizationId, UUID providerId);
}
