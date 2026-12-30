package com.empuci.school_mgt_system.modules.academic.timetable.repository;

import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimetableEntryRepository extends JpaRepository<TimetableEntry, UUID> {

    List<TimetableEntry> findByVersionId(UUID versionId);

    Optional<TimetableEntry> findByIdAndVersionId(UUID id, UUID versionId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where e.version.id = :versionId
        order by e.dayOfWeek asc, e.startPeriod.sequence asc
        """)
    List<TimetableEntry> findDetailedByVersionId(@Param("versionId") UUID versionId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.version v
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where v.id = :versionId
          and e.teacher.id = :teacherId
        order by e.dayOfWeek asc, e.startPeriod.sequence asc
        """)
    List<TimetableEntry> findDetailedByVersionIdAndTeacherId(
            @Param("versionId") UUID versionId, @Param("teacherId") UUID teacherId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.version v
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where v.id = :versionId
          and e.classSection.id = :sectionId
        order by e.dayOfWeek asc, e.startPeriod.sequence asc
        """)
    List<TimetableEntry> findDetailedByVersionIdAndSectionId(
            @Param("versionId") UUID versionId, @Param("sectionId") UUID sectionId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.version v
          join fetch v.timetable t
          join fetch t.term
          join fetch t.academicSession
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where t.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.PUBLISHED
          and (:termId is null or t.term.id = :termId)
          and e.classSection.id = :sectionId
        order by e.dayOfWeek asc, e.startPeriod.sequence asc
        """)
    List<TimetableEntry> findPublishedBySection(
            @Param("branchId") UUID branchId,
            @Param("sectionId") UUID sectionId,
            @Param("termId") UUID termId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.version v
          join fetch v.timetable t
          join fetch t.term
          join fetch t.academicSession
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where t.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.PUBLISHED
          and (:termId is null or t.term.id = :termId)
          and e.teacher.id = :teacherId
        order by e.dayOfWeek asc, e.startPeriod.sequence asc
        """)
    List<TimetableEntry> findPublishedByTeacher(
            @Param("branchId") UUID branchId,
            @Param("teacherId") UUID teacherId,
            @Param("termId") UUID termId);

    @Query("""
        select e from TimetableEntry e
          join fetch e.version v
          join fetch v.timetable t
          join fetch e.classSection
          join fetch e.subject
          join fetch e.teacher
          left join fetch e.venue
          join fetch e.startPeriod
          join fetch e.endPeriod
        where t.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.PUBLISHED
          and e.teacher.id = :teacherId
          and e.dayOfWeek = :dayOfWeek
        """)
    List<TimetableEntry> findPublishedByTeacherAndDay(
            @Param("branchId") UUID branchId,
            @Param("teacherId") UUID teacherId,
            @Param("dayOfWeek") java.time.DayOfWeek dayOfWeek);

    List<TimetableEntry> findByVersionIdAndGroupId(UUID versionId, UUID groupId);

    long countByVersionId(UUID versionId);

    void deleteByVersionId(UUID versionId);
}
