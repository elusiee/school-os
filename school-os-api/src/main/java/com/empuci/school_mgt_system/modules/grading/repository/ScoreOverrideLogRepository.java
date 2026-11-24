package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.ScoreOverrideLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ScoreOverrideLogRepository extends JpaRepository<ScoreOverrideLog, UUID> {}