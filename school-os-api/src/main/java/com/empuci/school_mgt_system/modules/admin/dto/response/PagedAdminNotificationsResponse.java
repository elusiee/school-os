package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.List;

public record PagedAdminNotificationsResponse(
        List<AdminNotificationResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}
