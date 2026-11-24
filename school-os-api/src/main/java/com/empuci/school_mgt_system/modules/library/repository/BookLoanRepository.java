package com.empuci.school_mgt_system.modules.library.repository;

import com.empuci.school_mgt_system.modules.library.entity.BookLoan;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface BookLoanRepository extends JpaRepository<BookLoan, UUID> {
    @Query("""
        select l from BookLoan l where l.organization.id = :organizationId
          and (:branchId is null or l.branch.id = :branchId or l.branch is null)
        order by l.issuedAt desc
        """)
    Page<BookLoan> findInScope(@Param("organizationId") UUID organizationId,
                               @Param("branchId") UUID branchId, Pageable pageable);

    @Query("""
        select l from BookLoan l where l.id = :id and l.organization.id = :organizationId
          and (:branchId is null or l.branch.id = :branchId or l.branch is null)
        """)
    java.util.Optional<BookLoan> findInScope(@Param("id") UUID id,
                                             @Param("organizationId") UUID organizationId,
                                             @Param("branchId") UUID branchId);

    long countByOrganizationIdAndStatus(UUID organizationId, BookLoan.LoanStatus status);
    long countByOrganizationIdAndBranchIdAndStatus(UUID organizationId, UUID branchId, BookLoan.LoanStatus status);

    @Query("select count(l) from BookLoan l where l.organization.id = :organizationId and (:branchId is null or l.branch.id = :branchId or l.branch is null) and l.status = 'ISSUED' and l.dueDate < :today")
    long countOverdue(@Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId,
                      @Param("today") LocalDate today);
}
