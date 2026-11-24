package com.empuci.school_mgt_system.modules.communication.repository;
import com.empuci.school_mgt_system.modules.communication.entity.Announcement;
import com.empuci.school_mgt_system.modules.communication.entity.AnnouncementStatus;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.UUID;

public interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {
    /**
     * Tenant and branch scoping stay in the query. Managers and the author may see drafts;
     * everyone else only sees published announcements addressed to one of their roles (or everyone).
     */
    @Query("""
      select a from Announcement a where a.organization.id = :org
      and (:branch is null or a.branch.id = :branch or a.branch is null)
      and (
          :privileged = true
          or a.createdBy.id = :user
          or (
              a.status = :published
              and (a.audienceRole is null or upper(a.audienceRole) in :roles)
          )
      )
      order by a.createdAt desc
      """)
    Page<Announcement> findVisible(@Param("org") UUID org,
                                   @Param("branch") UUID branch,
                                   @Param("user") UUID user,
                                   @Param("roles") Collection<String> roles,
                                   @Param("privileged") boolean privileged,
                                   @Param("published") AnnouncementStatus published,
                                   Pageable pageable);
}
