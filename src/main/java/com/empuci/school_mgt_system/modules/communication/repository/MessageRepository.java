package com.empuci.school_mgt_system.modules.communication.repository;
import com.empuci.school_mgt_system.modules.communication.entity.Message;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    @Query("""
      select m from Message m where m.organization.id = :org
      and (:branch is null or m.branch.id = :branch or m.branch is null)
      and (m.sender.id = :user or m.recipient.id = :user or
           (m.recipient is null and upper(m.audienceRole) in :roles))
      order by m.sentAt desc
      """)
    Page<Message> findVisible(@Param("org") UUID org, @Param("branch") UUID branch,
                              @Param("user") UUID user, @Param("roles") Collection<String> roles,
                              Pageable pageable);
}
