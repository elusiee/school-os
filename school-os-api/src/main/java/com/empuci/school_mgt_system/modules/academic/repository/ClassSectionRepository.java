package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ClassSectionRepository extends BranchScopedRepository<ClassSection, UUID> {
    java.util.List<ClassSection> findByBranchId(UUID branchId);
    java.util.Optional<ClassSection> findByIdAndBranchId(UUID id, UUID branchId);
    java.util.List<ClassSection> findByClassTeacherId(UUID classTeacherId);
    java.util.List<ClassSection> findByClassesId(UUID classId);

    @Query("""
            select c from ClassSection c
            join fetch c.branch b
            left join fetch c.classes cl
            where c.classTeacher.id = :teacherId
              and c.organization.id = :organizationId
              and c.isActive = true
            """)
    List<ClassSection> findActiveByClassTeacherIdAndOrganizationId(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId);

    @Query("""
            select c.id from ClassSection c
            where c.classTeacher.id = :teacherId
              and c.organization.id = :organizationId
              and c.isActive = true
            """)
    List<UUID> findActiveIdsByClassTeacherIdAndOrganizationId(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId);

    @Query("""
            select c.id from ClassSection c
            where c.classTeacher.id = :teacherId
              and c.organization.id = :organizationId
              and c.branch.id = :branchId
              and c.isActive = true
            """)
    List<UUID> findActiveIdsByClassTeacherIdAndOrganizationIdAndBranchId(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Query("""
            select (count(c) > 0) from ClassSection c
            where c.id = :sectionId
              and c.classTeacher.id = :teacherId
              and c.organization.id = :organizationId
              and (:branchId is null or c.branch.id = :branchId)
              and c.isActive = true
            """)
    boolean existsActiveAppointment(
            @Param("sectionId") UUID sectionId,
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    // ClassSection maps organization as an association and implements
    // TenantScoped.getOrganizationId(). Spring Data therefore resolves the
    // derived name "findByIdAndOrganizationId" to the bean property
    // "organizationId" and emits invalid JPQL (c.organizationId). Navigate the
    // association explicitly instead, as the other association-mapped entities
    // in this codebase do.
    @Query("select c from ClassSection c where c.id = :id and c.organization.id = :organizationId")
    java.util.Optional<ClassSection> findByIdAndOrganizationId(
            @Param("id") UUID id, @Param("organizationId") UUID organizationId);

    @Query("select count(c) from ClassSection c where c.organization.id = :organizationId and c.isActive = true")
    long countActiveByOrganizationId(@Param("organizationId") UUID organizationId);

    @Query("""
            select c.id from ClassSection c
            where c.organization.id = :organizationId
              and c.academicSession.id = :sessionId
              and c.classes.id = :classId
              and c.isActive = true
              and (:branchId is null or c.branch.id = :branchId)
            """)
    List<UUID> findActiveIdsInAcademicContext(
            @Param("organizationId") UUID organizationId,
            @Param("sessionId") UUID sessionId,
            @Param("classId") UUID classId,
            @Param("branchId") UUID branchId);

    @Query("""
            select c from ClassSection c
            where c.organization.id = :organizationId
              and c.academicSession.id = :sessionId
              and c.classes.id = :classId
              and c.isActive = true
              and (:branchId is null or c.branch.id = :branchId)
            order by c.name
            """)
    List<ClassSection> findActiveInAcademicContext(
            @Param("organizationId") UUID organizationId,
            @Param("sessionId") UUID sessionId,
            @Param("classId") UUID classId,
            @Param("branchId") UUID branchId);
}
