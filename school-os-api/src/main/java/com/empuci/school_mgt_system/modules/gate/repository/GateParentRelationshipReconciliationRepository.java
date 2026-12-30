package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipReconciliation;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GateParentRelationshipReconciliationRepository
        extends JpaRepository<GateParentRelationshipReconciliation, UUID> {
    Optional<GateParentRelationshipReconciliation> findByOrganization_IdAndStudentProfile_Id(
            UUID organizationId,
            UUID studentProfileId);

    List<GateParentRelationshipReconciliation>
            findAllByOrganization_IdAndStudentProfile_IdInAndStatusIn(
                    UUID organizationId,
                    List<UUID> studentProfileIds,
                    List<GateParentRelationshipStatus> statuses);
}
