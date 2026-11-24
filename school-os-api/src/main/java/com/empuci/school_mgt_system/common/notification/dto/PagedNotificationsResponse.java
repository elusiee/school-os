package com.empuci.school_mgt_system.common.notification.dto;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import java.util.List;

public record PagedNotificationsResponse(
        List<InternalNotificationEntity> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}
