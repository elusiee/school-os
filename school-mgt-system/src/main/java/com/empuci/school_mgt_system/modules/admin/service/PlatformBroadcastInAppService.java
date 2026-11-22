package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformBroadcastRequest;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlatformBroadcastInAppService {

    private static final int MAX_TITLE_LENGTH = 255;
    private static final String SCHOOL_ADMIN_TARGET_ROLE = "ADMIN";

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private EntityManager schoolEntityManager;

    /**
     * Persists tenant-side inbox rows in the school database. This runs under the school transaction
     * manager because internal_notifications is a tenant table, not an admin database table.
     */
    @Transactional(transactionManager = "schoolTransactionManager")
    public int persistBroadcast(
            PlatformBroadcastRequest request,
            String scope,
            Collection<UUID> activeOrganizationIds
    ) {
        String title = truncate(request.title(), MAX_TITLE_LENGTH);
        String message = request.body() == null ? "" : request.body();
        List<InternalNotificationEntity> rows = new ArrayList<>();

        switch (scope) {
            case "ALL_TENANTS", "ALL_ORGANIZATIONS" ->
                    addForOrganizations(rows, allOrganizationIds(), title, message, null);
            case "ACTIVE_TENANTS_ONLY" ->
                    addForOrganizations(rows, activeOrganizationIds, title, message, null);
            case "SCHOOL_ADMINS_ONLY" ->
                    addForOrganizations(rows, allOrganizationIds(), title, message, SCHOOL_ADMIN_TARGET_ROLE);
            case "CUSTOM" -> addForExplicitEmails(rows, request.customEmailRecipients(), title, message);
            case "BY_ADMIN_ROLE" -> {
                // Platform-admin-only scope; admins receive their own copy through AdminNotificationService.
            }
            default -> log.warn("No tenant inbox rows written for broadcast scope {}", scope);
        }

        rows.forEach(schoolEntityManager::persist);
        log.info("Persisted {} tenant in-app notifications for platform broadcast '{}'", rows.size(), title);
        return rows.size();
    }

    private void addForOrganizations(
            List<InternalNotificationEntity> rows,
            Collection<UUID> organizationIds,
            String title,
            String message,
            String targetRole
    ) {
        if (organizationIds == null || organizationIds.isEmpty()) return;
        for (UUID organizationId : organizationIds) {
            Organization organization = schoolEntityManager.find(Organization.class, organizationId);
            if (organization == null) continue;
            rows.add(InternalNotificationEntity.builder()
                    .organization(organization)
                    .title(title)
                    .message(message)
                    .targetRole(targetRole)
                    .isRead(false)
                    .build());
        }
    }

    private void addForExplicitEmails(
            List<InternalNotificationEntity> rows,
            List<String> emails,
            String title,
            String message
    ) {
        Set<String> normalizedEmails = new LinkedHashSet<>();
        if (emails != null) {
            emails.stream()
                    .filter(email -> email != null && !email.isBlank())
                    .map(email -> email.trim().toLowerCase(Locale.ROOT))
                    .forEach(normalizedEmails::add);
        }
        if (normalizedEmails.isEmpty()) return;

        StringBuilder placeholders = new StringBuilder();
        int index = 0;
        for (String ignored : normalizedEmails) {
            if (index > 0) placeholders.append(", ");
            placeholders.append(":email").append(index++);
        }

        Query query = schoolEntityManager.createNativeQuery("""
                SELECT id, organization_id
                FROM users
                WHERE is_active = true
                  AND LOWER(email) IN (
                """ + placeholders + """
                )
                """);
        index = 0;
        for (String email : normalizedEmails) {
            query.setParameter("email" + index++, email);
        }

        Set<UUID> seenUserIds = new LinkedHashSet<>();
        for (Object result : query.getResultList()) {
            Object[] values = (Object[]) result;
            UUID userId = UUID.fromString(values[0].toString());
            UUID organizationId = UUID.fromString(values[1].toString());
            if (!seenUserIds.add(userId)) continue;
            rows.add(InternalNotificationEntity.builder()
                    .organization(schoolEntityManager.getReference(Organization.class, organizationId))
                    .targetUser(schoolEntityManager.getReference(User.class, userId))
                    .title(title)
                    .message(message)
                    .isRead(false)
                    .build());
        }
    }

    private List<UUID> allOrganizationIds() {
        List<?> results = schoolEntityManager.createNativeQuery("SELECT id FROM organizations").getResultList();
        return results.stream()
                .map(value -> value instanceof UUID uuid ? uuid : UUID.fromString(value.toString()))
                .toList();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
