package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeeStructureRepository extends BranchScopedRepository<FeeStructure, UUID> {
    @Query("SELECT f FROM FeeStructure f WHERE f.branch.id = :branchId AND f.term.id = :termId AND (f.classes IS NULL OR f.classes.id = :classId)")
    List<FeeStructure> findApplicableAdmissionFees(
            @Param("branchId") UUID branchId,
            @Param("termId") UUID termId,
            @Param("classId") UUID classId
    );

    @EntityGraph(attributePaths = {"branch", "classes", "organization", "academicSession", "term"})
    List<FeeStructure> findByBranchIdAndAcademicSessionIdAndIsActiveTrue(UUID branchId, UUID academicSessionId);
    List<FeeStructure> findByBranchIdAndTermId(UUID branchId, UUID termId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"branch", "classes", "organization", "academicSession", "term"})
    @Query("SELECT f FROM FeeStructure f WHERE f.id = :id AND f.branch.id = :branchId")
    java.util.Optional<FeeStructure> findByIdWithRelationsInBranch(
            @Param("id") UUID id,
            @Param("branchId") UUID branchId
    );

    /**
     * Override of the inherited finder so /fee-structures/{id} (PATCH) can map to
     * FeeStructureResponse without a live session. Without this, fee.getBranch().getName()
     * in the controller would throw LazyInitializationException for any PATCH response.
     */
//    @EntityGraph(attributePaths = {"branch", "classes", "organization", "academicSession", "term"})
//    Optional<FeeStructure> findByIdInActiveBranch(UUID id);
}
