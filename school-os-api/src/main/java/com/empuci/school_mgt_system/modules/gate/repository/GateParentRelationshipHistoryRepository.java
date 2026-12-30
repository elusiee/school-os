package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GateParentRelationshipHistoryRepository
        extends JpaRepository<GateParentRelationshipHistory, UUID> {
}
