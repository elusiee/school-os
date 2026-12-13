package com.empuci.school_mgt_system.modules.careers.application.repository;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CareerApplicationStatusHistoryRepository extends JpaRepository<CareerApplicationStatusHistory, UUID> {
    List<CareerApplicationStatusHistory> findByApplicationIdOrderByChangedAtDesc(UUID applicationId);
}
