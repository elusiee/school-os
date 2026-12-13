package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsAuditLogDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsAuditLog;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsAuditLogRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsAuditService {

    private final CmsAuditLogRepository auditRepository;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Transactional(transactionManager = "adminTransactionManager")
    public void log(AdminAuthenticatedUser principal, String action, String entityType, String entityId, Map<String, Object> details) {
        CmsAuditLog entry = new CmsAuditLog();
        entry.setAdminId(principal == null ? null : principal.adminId());
        entry.setAdminEmail(principal == null ? "system" : principal.email());
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        try {
            entry.setDetailsJson(objectMapper.writeValueAsString(details == null ? Map.of() : details));
        } catch (Exception e) {
            entry.setDetailsJson("{}");
        }
        auditRepository.saveAndFlush(entry);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void logSystem(String action, String entityType, String entityId, Map<String, Object> details) {
        log(null, action, entityType, entityId, details);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsAuditLogDto> listAuditLog(AdminAuthenticatedUser principal, int limit) {
        List<CmsAuditLog> entries = auditRepository.findByOrderByCreatedAtDesc();
        return entries.stream()
                .limit(limit)
                .map(this::toDto)
                .toList();
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    private CmsAuditLogDto toDto(CmsAuditLog a) {
        return new CmsAuditLogDto(
                a.getId(),
                a.getAdminEmail(),
                a.getAction(),
                a.getEntityType(),
                a.getEntityId(),
                a.getCreatedAt() != null ? a.getCreatedAt().toString() : null,
                a.getDetailsJson()
        );
    }
}
