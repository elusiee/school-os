package com.empuci.school_mgt_system.modules.communication.repository;
import com.empuci.school_mgt_system.modules.communication.entity.Announcement;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {
    @Query("select a from Announcement a where a.organization.id = :org and (:branch is null or a.branch.id = :branch or a.branch is null) order by a.createdAt desc")
    Page<Announcement> findVisible(@Param("org") UUID org, @Param("branch") UUID branch, Pageable pageable);
}
