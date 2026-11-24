package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.AdminNotificationResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PagedAdminNotificationsResponse;
import com.empuci.school_mgt_system.modules.admin.entity.AdminNotificationEntity;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.repository.AdminNotificationRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminNotificationService {

    private static final int MAX_TITLE_LENGTH = 255;

    private final AdminNotificationRepository repository;
    private final PlatformAdminRepository platformAdminRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PagedAdminNotificationsResponse list(UUID adminId, boolean isRead, int page, int size) {
        Page<AdminNotificationEntity> result = repository.findByTargetAdminIdAndIsReadOrderByCreatedAtDesc(
                adminId,
                isRead,
                PageRequest.of(page, size, Sort.by("createdAt").descending())
        );
        return new PagedAdminNotificationsResponse(
                result.getContent().stream().map(AdminNotificationResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public long countUnread(UUID adminId) {
        return repository.countUnread(adminId);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void markRead(UUID adminId, UUID notificationId) {
        AdminNotificationEntity notification = repository.findByIdAndTargetAdminId(notificationId, adminId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        notification.setIsRead(true);
        repository.save(notification);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public int markAllRead(UUID adminId) {
        return repository.markAllAsRead(adminId);
    }

    /**
     * Every platform broadcast is mirrored into each active administrator's inbox. This keeps the
     * admin bell useful even for tenant-scoped broadcasts and gives each admin an independent read state.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public int persistPlatformBroadcast(String title, String message, String audienceScope) {
        List<PlatformAdmin> admins = platformAdminRepository.findAll().stream()
                .filter(admin -> admin.getStatus() != null && "ACTIVE".equalsIgnoreCase(admin.getStatus()))
                .toList();
        if (admins.isEmpty()) return 0;

        String safeTitle = truncate(title, MAX_TITLE_LENGTH);
        String safeMessage = message == null ? "" : message;
        List<AdminNotificationEntity> rows = admins.stream()
                .map(admin -> AdminNotificationEntity.builder()
                        .targetAdmin(admin)
                        .title(safeTitle)
                        .message(safeMessage)
                        .audienceScope(audienceScope)
                        .isRead(false)
                        .build())
                .toList();
        repository.saveAll(rows);
        return rows.size();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
