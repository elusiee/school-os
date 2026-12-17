package com.empuci.school_mgt_system.modules.careers.interview.repository;

import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewInterviewer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CareerInterviewInterviewerRepository extends JpaRepository<CareerInterviewInterviewer, UUID> {
    List<CareerInterviewInterviewer> findByInterviewId(UUID interviewId);
    boolean existsByInterviewIdAndUserId(UUID interviewId, UUID userId);
    List<CareerInterviewInterviewer> findByUserIdAndInterview_IdIn(UUID userId, Collection<UUID> interviewIds);
    void deleteByInterviewId(UUID interviewId);
}
