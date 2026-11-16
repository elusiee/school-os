package com.empuci.school_mgt_system.modules.library.repository;

import com.empuci.school_mgt_system.modules.library.entity.Book;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BookRepository extends JpaRepository<Book, UUID> {
    @Query("""
        select b from Book b
        where b.organization.id = :organizationId
          and (:branchId is null or b.branch.id = :branchId or b.branch is null)
          and (:includeArchived = true or b.archived = false)
        order by b.title asc
        """)
    Page<Book> findInScope(@Param("organizationId") UUID organizationId,
                           @Param("branchId") UUID branchId,
                           @Param("includeArchived") boolean includeArchived,
                           Pageable pageable);

    @Query("""
        select b from Book b where b.id = :id and b.organization.id = :organizationId
          and (:branchId is null or b.branch.id = :branchId or b.branch is null)
        """)
    Optional<Book> findInScope(@Param("id") UUID id, @Param("organizationId") UUID organizationId,
                               @Param("branchId") UUID branchId);
}
