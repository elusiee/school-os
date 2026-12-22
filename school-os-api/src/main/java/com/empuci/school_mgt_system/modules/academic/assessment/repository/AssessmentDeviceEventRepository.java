package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AssessmentDeviceEventRepository extends JpaRepository<AssessmentDeviceEvent, UUID> {
}
