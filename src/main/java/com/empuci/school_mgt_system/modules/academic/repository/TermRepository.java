// TermRepository.java
package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TermRepository extends JpaRepository<Term, UUID> {
    List<Term> findByAcademicSessionIdOrderBySequenceAsc(UUID academicSessionId);

    Optional<Term> findByAcademicSessionIdAndStatus(UUID academicSessionId, TermStatus status);
}