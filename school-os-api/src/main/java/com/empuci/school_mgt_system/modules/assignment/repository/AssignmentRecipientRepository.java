package com.empuci.school_mgt_system.modules.assignment.repository;

import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssignmentRecipientRepository extends JpaRepository<AssignmentRecipient, UUID> {
    List<AssignmentRecipient> findByAssignmentId(UUID assignmentId);

    List<AssignmentRecipient> findByAssignmentIdAndIncludedTrue(UUID assignmentId);

    Optional<AssignmentRecipient> findByAssignmentIdAndStudentProfileId(UUID assignmentId, UUID studentProfileId);

    boolean existsByAssignmentIdAndStudentProfileId(UUID assignmentId, UUID studentProfileId);

    long countByAssignmentIdAndIncludedTrue(UUID assignmentId);

    List<AssignmentRecipient> findByStudentProfileIdInAndIncludedTrue(Collection<UUID> studentProfileIds);
}
