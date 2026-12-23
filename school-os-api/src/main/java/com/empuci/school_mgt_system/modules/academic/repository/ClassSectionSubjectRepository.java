package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ClassSectionSubjectRepository extends JpaRepository<ClassSectionSubject, UUID> {
    java.util.List<ClassSectionSubject> findByClassSectionId(UUID classSectionId);
    java.util.List<ClassSectionSubject> findByClassSectionIdIn(Collection<UUID> classSectionIds);
    java.util.List<ClassSectionSubject> findBySubjectId(UUID subjectId);
    java.util.List<ClassSectionSubject> findByTeacherId(UUID teacherId);
    java.util.Optional<ClassSectionSubject> findByClassSectionIdAndSubjectId(UUID classSectionId, UUID subjectId);
    boolean existsByClassSectionIdAndSubjectId(UUID classSectionId, UUID subjectId);

    @Query("""
    select css from ClassSectionSubject css
    join fetch css.subject
    where css.classSection.id = :sectionId
""")
    List<ClassSectionSubject> findByClassSectionIdWithSubject(@Param("sectionId") UUID sectionId);

    @Query("""
            select (count(css) > 0) from ClassSectionSubject css
            where css.teacher.id = :teacherId
              and css.classSection.id = :sectionId
              and css.classSection.organization.id = :organizationId
              and css.classSection.branch.id = :branchId
              and css.classSection.academicSession.id = :sessionId
              and css.classSection.classes.id = :classId
              and css.classSection.isActive = true
              and css.subject.id = :subjectId
              and css.subject.organization.id = :organizationId
              and css.subject.isActive = true
            """)
    boolean existsActiveTeacherAllocation(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("sessionId") UUID sessionId,
            @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId,
            @Param("sectionId") UUID sectionId);

    @Query("""
            select distinct css.classSection.id from ClassSectionSubject css
            where css.teacher.id = :teacherId
              and css.classSection.organization.id = :organizationId
              and css.classSection.academicSession.id = :sessionId
              and css.classSection.classes.id = :classId
              and css.subject.id = :subjectId
              and css.subject.organization.id = :organizationId
              and css.classSection.isActive = true
              and css.subject.isActive = true
              and (:branchId is null or css.classSection.branch.id = :branchId)
            """)
    List<UUID> findActiveTeacherSectionIds(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("sessionId") UUID sessionId,
            @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId);

    @Query("""
            select distinct css.classSection from ClassSectionSubject css
            where css.teacher.id = :teacherId
              and css.classSection.organization.id = :organizationId
              and css.classSection.academicSession.id = :sessionId
              and css.classSection.classes.id = :classId
              and css.subject.id = :subjectId
              and css.subject.organization.id = :organizationId
              and css.classSection.isActive = true
              and css.subject.isActive = true
              and (:branchId is null or css.classSection.branch.id = :branchId)
            order by css.classSection.name
            """)
    List<ClassSection> findActiveTeacherSections(
            @Param("teacherId") UUID teacherId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("sessionId") UUID sessionId,
            @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId);
}
