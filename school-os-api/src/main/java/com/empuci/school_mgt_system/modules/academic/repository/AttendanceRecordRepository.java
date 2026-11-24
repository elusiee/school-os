package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, UUID> {

    // Finds existing records to support safe runtime upsert/overwrite mappings
    Optional<AttendanceRecord> findByStudentProfileIdAndDateAndSubjectId(UUID studentProfileId, LocalDate date, UUID subjectId);
    Optional<AttendanceRecord> findByStudentProfileIdAndDateAndSubjectIdIsNull(UUID studentProfileId, LocalDate date);

    // Fetch filters to generate historical metric ranges for individual students
    List<AttendanceRecord> findByStudentProfileIdAndDateBetween(UUID studentProfileId, LocalDate startDate, LocalDate endDate);
    List<AttendanceRecord> findByClassSectionBranchIdAndDateBetween(UUID branchId, LocalDate startDate, LocalDate endDate);

    @Query("""
    SELECT a
    FROM AttendanceRecord a
    WHERE a.studentProfile.id IN :studentIds
      AND a.date = :date
      AND a.subject IS NULL
""")
    List<AttendanceRecord> findDailyByStudentProfileIdsAndDate(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("date") LocalDate date
    );

    @Query("""
    SELECT a
    FROM AttendanceRecord a
    WHERE a.studentProfile.id IN :studentIds
      AND a.date = :date
      AND a.subject.id = :subjectId
""")
    List<AttendanceRecord> findSubjectByStudentProfileIdsAndDateAndSubjectId(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("date") LocalDate date,
            @Param("subjectId") UUID subjectId
    );
}
