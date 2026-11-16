package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.ResultOverrideLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ResultOverrideLogRepository extends JpaRepository<ResultOverrideLog, UUID> {}
