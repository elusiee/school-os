package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends BranchScopedRepository<Transaction, UUID> {
    java.util.Optional<Transaction> findByPaymentReference(String paymentReference);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transaction t where t.paymentReference = :reference")
    Optional<Transaction> findByPaymentReferenceForUpdate(@Param("reference") String reference);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transaction t where t.id = :id")
    Optional<Transaction> findByIdForUpdate(@Param("id") UUID id);


    @EntityGraph(attributePaths = {"organization", "branch"})
    @Query("""
    SELECT t FROM Transaction t
    WHERE t.organization.id = :organizationId
    AND (:branchId IS NULL OR t.branch.id = :branchId)
    AND (:reference IS NULL OR LOWER(t.paymentReference) LIKE LOWER(CONCAT('%', CAST(:reference AS string), '%')))
    AND (:studentProfileId IS NULL OR t.studentProfile.id = :studentProfileId)
    AND (:hasStatus = false OR t.status = :status)
    AND (:allStudents = true OR (:hasStudentIds = true AND t.studentProfile.id IN :studentIds) OR (:hasSectionIds = true AND t.studentProfile.currentClassSection.id IN :sectionIds))
""")
    Page<Transaction> searchBranchTransactions(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("reference") String reference,
            @Param("studentProfileId") UUID studentProfileId,
            @Param("hasStatus") boolean hasStatus,
            @Param("status") com.empuci.school_mgt_system.modules.finance.entity.TransactionStatus status,
            @Param("allStudents") boolean allStudents,
            @Param("hasStudentIds") boolean hasStudentIds,
            @Param("studentIds") List<UUID> studentIds,
            @Param("hasSectionIds") boolean hasSectionIds,
            @Param("sectionIds") List<UUID> sectionIds,
            Pageable pageable
    );

    // Returns a consolidated global revenue stream log across all campuses for Admin accounts only
    @Query("SELECT t FROM Transaction t WHERE t.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND (?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} IS NULL " +
            "OR t.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()})")
    List<Transaction> findOrganizationWideTransactionsLog();
}
