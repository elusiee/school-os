package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.OrganizationNotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizationNotificationSettingRepository extends JpaRepository<OrganizationNotificationSetting, UUID> {

    List<OrganizationNotificationSetting> findByOrganizationIdAndSettingGroup(UUID organizationId, String settingGroup);

    Optional<OrganizationNotificationSetting> findByOrganizationIdAndSettingGroupAndSettingKey(UUID organizationId, String settingGroup, String settingKey);
}
