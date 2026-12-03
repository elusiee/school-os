package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface StudentBillRepository extends org.springframework.data.jpa.repository.JpaRepository<StudentBill, UUID> {
    @EntityGraph(attributePaths = {"feeStructure", "feeStructure.academicSession", "feeStructure.term", "feeStructure.organization", "studentProfile", "studentProfile.organization"})
    java.util.List<StudentBill> findByStudentProfileId(UUID studentProfileId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select b from StudentBill b where b.id = :id")
    java.util.Optional<StudentBill> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);

    @Query("SELECT b FROM StudentBill b WHERE b.studentProfile.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} " +
            "AND b.studentProfile.id = :studentId")
    List<StudentBill> findByStudentSecurely(UUID studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT b
    FROM StudentBill b
    WHERE b.id IN :billIds
    ORDER BY b.id
""")
    List<StudentBill> findAllByIdForUpdate(
            @Param("billIds") Collection<UUID> billIds
    );
}
