package com.empuci.school_mgt_system.modules.careers.application.repository;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationNote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CareerApplicationNoteRepository extends JpaRepository<CareerApplicationNote, UUID> {
    List<CareerApplicationNote> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);
}
