package com.empuci.school_mgt_system.modules.academic.timetable.repository;

import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimetableVersionRepository extends JpaRepository<TimetableVersion, UUID> {

    List<TimetableVersion> findByTimetableIdOrderByVersionNumberDesc(UUID timetableId);

    Optional<TimetableVersion> findByIdAndTimetableId(UUID id, UUID timetableId);

    Optional<TimetableVersion> findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
            UUID timetableId, TimetableVersionStatus status);

    boolean existsByTimetableIdAndStatus(UUID timetableId, TimetableVersionStatus status);

    @Query("select coalesce(max(v.versionNumber), 0) from TimetableVersion v where v.timetable.id = :timetableId")
    int findMaxVersionNumber(@Param("timetableId") UUID timetableId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from TimetableVersion v where v.id = :id")
    Optional<TimetableVersion> findForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "entries", "entries.classSection", "entries.subject", "entries.teacher",
            "entries.venue", "entries.startPeriod", "entries.endPeriod"
    })
    @Query("select v from TimetableVersion v where v.id = :id")
    Optional<TimetableVersion> findWithEntriesById(@Param("id") UUID id);

    Optional<TimetableVersion> findFirstByTimetableIdOrderByVersionNumberDesc(UUID timetableId);

    @EntityGraph(attributePaths = {"timetable", "timetable.branch", "timetable.academicSession", "timetable.term"})
    @Query("""
        select distinct v from TimetableVersion v
        where v.timetable.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.PUBLISHED
          and (:termId is null or v.timetable.term.id = :termId)
        order by v.publishedAt desc
        """)
    List<TimetableVersion> findPublishedByBranch(
            @Param("branchId") UUID branchId, @Param("termId") UUID termId);

    @Query("""
        select count(v) from TimetableVersion v
        where v.timetable.id = :timetableId
          and v.status in (com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.PUBLISHED,
                           com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus.SUPERSEDED)
        """)
    long countHistoricallyPublished(@Param("timetableId") UUID timetableId);
}
