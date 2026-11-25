package com.empuci.school_mgt_system.modules.assignment.repository;

import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AssignmentTargetRepository extends JpaRepository<AssignmentTarget, UUID> {
    List<AssignmentTarget> findByAssignmentId(UUID assignmentId);
    void deleteByAssignmentId(UUID assignmentId);

    @Query("select t.assignment.id from AssignmentTarget t where t.targetType in :types and t.targetId in :ids")
    List<UUID> findAssignmentIdsByTargets(@Param("types") Collection<AssignmentTargetType> types,
                                          @Param("ids") Collection<UUID> ids);
}
