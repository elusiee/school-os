package com.empuci.school_mgt_system.modules.careers.application.repository;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationReview;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CareerApplicationReviewRepository extends JpaRepository<CareerApplicationReview, UUID> {
    List<CareerApplicationReview> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);
}
