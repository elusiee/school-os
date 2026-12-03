// TermRepository.java
package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TermRepository extends JpaRepository<Term, UUID> {
    List<Term> findByAcademicSessionIdOrderBySequenceAsc(UUID academicSessionId);

    Optional<Term> findByAcademicSessionIdAndStatus(UUID academicSessionId, TermStatus status);

    /**
     * Demotes every ACTIVE term in a session before a replacement is activated.
     * Native SQL is required here: the PostgreSQL column is the term_status_enum
     * type, while HQL enum literals are rendered as the Java enum name cast.
     */
    @Modifying
    @Query(value = """
        UPDATE terms
        SET status = 'SOFT_LOCKED'::term_status_enum
        WHERE academic_session_id = :sessionId
          AND status = 'ACTIVE'::term_status_enum
        """, nativeQuery = true)
    int demoteActiveTerms(@Param("sessionId") UUID sessionId);

    @Query("""
        SELECT t
        FROM Term t
        WHERE t.id = :termId
          AND t.academicSession.organization.id = :organizationId
    """)
    Optional<Term> findByIdAndOrganizationId(
            @Param("termId") UUID termId,
            @Param("organizationId") UUID organizationId
    );
}