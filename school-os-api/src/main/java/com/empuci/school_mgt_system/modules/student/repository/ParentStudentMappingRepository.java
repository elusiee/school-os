package com.empuci.school_mgt_system.modules.student.repository;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParentStudentMappingRepository extends org.springframework.data.jpa.repository.JpaRepository<ParentStudentMapping, UUID> {
    @Query("SELECT m FROM ParentStudentMapping m WHERE m.parent.id = :parentUserId")
    java.util.List<ParentStudentMapping> findByParentUserId(@org.springframework.data.repository.query.Param("parentUserId") UUID parentUserId);

    @Query("SELECT m FROM ParentStudentMapping m WHERE m.parent.id = :parentUserId AND m.studentProfile.id = :studentProfileId")
    java.util.Optional<ParentStudentMapping> findByParentUserIdAndStudentProfileId(
            @org.springframework.data.repository.query.Param("parentUserId") UUID parentUserId,
            @org.springframework.data.repository.query.Param("studentProfileId") UUID studentProfileId);

    @Query("SELECT COUNT(m) > 0 FROM ParentStudentMapping m WHERE m.parent.id = :parentUserId AND m.studentProfile.id = :studentProfileId")
    boolean existsByParentUserIdAndStudentProfileId(
            @org.springframework.data.repository.query.Param("parentUserId") UUID parentUserId,
            @org.springframework.data.repository.query.Param("studentProfileId") UUID studentProfileId);


    @Query("SELECT COUNT(m) > 0 FROM ParentStudentMapping m WHERE m.parent.id = :parentId")
    boolean existsByParentUserId(@org.springframework.data.repository.query.Param("parentId") UUID parentId);

    Optional<ParentStudentMapping> findFirstByStudentProfileId(UUID id);

    List<ParentStudentMapping> findByStudentProfileIdIn(List<UUID> studentIds);

    // Enforces parent security lookup through cross-entity verification
    @Query("SELECT m FROM ParentStudentMapping m WHERE m.studentProfile.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND m.parent.id = :parentId")
    List<ParentStudentMapping> findByParentIdSecurely(UUID parentId);

    @Query("SELECT m FROM ParentStudentMapping m WHERE m.parent.id = :parentId AND m.parent.organization.id = :organizationId AND m.studentProfile.organization.id = :organizationId")
    List<ParentStudentMapping> findByParentAndOrganization(@org.springframework.data.repository.query.Param("parentId") UUID parentId,
                                                           @org.springframework.data.repository.query.Param("organizationId") UUID organizationId);

    @Query("""
        SELECT m FROM ParentStudentMapping m
        WHERE m.studentProfile.id IN :studentIds
          AND m.studentProfile.organization.id = :organizationId
          AND m.parent.organization.id = :organizationId
        """)
    List<ParentStudentMapping> findByStudentIdsAndOrganization(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("organizationId") UUID organizationId);

    @Query("SELECT m FROM ParentStudentMapping m WHERE m.parent.id = :parentId AND m.parent.organization.id = :organizationId AND m.studentProfile.id = :studentId AND m.studentProfile.organization.id = :organizationId")
    Optional<ParentStudentMapping> findByParentStudentAndOrganization(@org.springframework.data.repository.query.Param("parentId") UUID parentId,
                                                                      @org.springframework.data.repository.query.Param("studentId") UUID studentId,
                                                                      @org.springframework.data.repository.query.Param("organizationId") UUID organizationId);

    @Query("SELECT COUNT(m) > 0 FROM ParentStudentMapping m WHERE m.parent.id = :parentId AND m.parent.organization.id = :organizationId AND m.studentProfile.organization.id = :organizationId")
    boolean existsByParentAndOrganization(@org.springframework.data.repository.query.Param("parentId") UUID parentId,
                                          @org.springframework.data.repository.query.Param("organizationId") UUID organizationId);

    @Query("SELECT COUNT(m) > 0 FROM ParentStudentMapping m WHERE m.parent.id = :parentId AND m.parent.organization.id = :organizationId AND m.studentProfile.organization.id = :organizationId AND m.studentProfile.branch.id = :branchId")
    boolean existsByParentOrganizationAndBranch(@org.springframework.data.repository.query.Param("parentId") UUID parentId,
                                                @org.springframework.data.repository.query.Param("organizationId") UUID organizationId,
                                                @org.springframework.data.repository.query.Param("branchId") UUID branchId);

    @Query("""
    SELECT m
    FROM ParentStudentMapping m
    WHERE m.studentProfile.id IN :studentIds
""")
    List<ParentStudentMapping> findAllByStudentProfileIdIn(
            @Param("studentIds") Collection<UUID> studentIds
    );

    @Query("""
        SELECT DISTINCT m.parent.email
        FROM ParentStudentMapping m
        WHERE m.studentProfile.id = :studentId
          AND m.studentProfile.organization.id = :organizationId
          AND m.parent.organization.id = :organizationId
          AND m.parent.isActive = true
          AND m.parent.isArchived = false
          AND m.parent.email IS NOT NULL
          AND m.parent.email <> ''
        """)
    List<String> findActiveParentEmailsForStudent(
            @Param("studentId") UUID studentId,
            @Param("organizationId") UUID organizationId);

    @Query("""
        SELECT DISTINCT m.parent.email
        FROM ParentStudentMapping m
        WHERE m.studentProfile.id = :studentId
          AND m.parent.id = :parentUserId
          AND m.studentProfile.organization.id = :organizationId
          AND m.parent.organization.id = :organizationId
          AND m.parent.isActive = true
          AND m.parent.isArchived = false
          AND m.parent.email IS NOT NULL
          AND m.parent.email <> ''
        """)
    List<String> findActiveParentEmailForStudent(
            @Param("studentId") UUID studentId,
            @Param("organizationId") UUID organizationId,
            @Param("parentUserId") UUID parentUserId);

    @Query(
        value = """
            SELECT u
            FROM User u
            WHERE u.organization.id = :orgId
              AND EXISTS (
                  SELECT 1
                  FROM ParentStudentMapping m
                  WHERE m.parent.id = u.id
                    AND m.parent.organization.id = :orgId
                    AND m.studentProfile.organization.id = :orgId
                    AND m.studentProfile.branch.id = :branchId
              )
            """,
        countQuery = """
            SELECT COUNT(u)
            FROM User u
            WHERE u.organization.id = :orgId
              AND EXISTS (
                  SELECT 1
                  FROM ParentStudentMapping m
                  WHERE m.parent.id = u.id
                    AND m.parent.organization.id = :orgId
                    AND m.studentProfile.organization.id = :orgId
                    AND m.studentProfile.branch.id = :branchId
              )
            """
    )
    Page<User> findDistinctParentsByOrganizationAndBranch(@Param("orgId") UUID orgId, @Param("branchId") UUID branchId, Pageable pageable);
}
