package com.empuci.school_mgt_system.modules.careers.interview.repository;

import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerInterviewStatusHistoryRepository extends JpaRepository<CareerInterviewStatusHistory, UUID> {
    List<CareerInterviewStatusHistory> findByInterviewIdOrderByChangedAtDesc(UUID interviewId);
}
