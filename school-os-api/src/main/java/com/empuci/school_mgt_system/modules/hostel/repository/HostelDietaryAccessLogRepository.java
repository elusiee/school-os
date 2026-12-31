package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelDietaryAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HostelDietaryAccessLogRepository extends JpaRepository<HostelDietaryAccessLog, UUID> {}
