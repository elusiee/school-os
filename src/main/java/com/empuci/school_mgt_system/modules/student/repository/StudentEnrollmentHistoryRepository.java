package com.empuci.school_mgt_system.modules.student.repository;

import com.empuci.school_mgt_system.modules.student.entity.StudentEnrollmentHistory;

import java.util.UUID;

public interface StudentEnrollmentHistoryRepository extends org.springframework.data.jpa.repository.JpaRepository<StudentEnrollmentHistory, UUID> {
    java.util.List<StudentEnrollmentHistory> findByStudentProfileIdOrderByTransferredAtDesc(UUID studentProfileId);
}
