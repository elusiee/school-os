package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalSuspension;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StudentDismissalSuspensionRepository extends JpaRepository<StudentDismissalSuspension, UUID> {
    Optional<StudentDismissalSuspension> findFirstByAuthorizationIdAndStatusOrderBySuspendedAtDesc(
            UUID authorizationId, StudentDismissalSuspension.Status status);

    Optional<StudentDismissalSuspension> findFirstByAuthorizationIdOrderBySuspendedAtDesc(UUID authorizationId);
}
