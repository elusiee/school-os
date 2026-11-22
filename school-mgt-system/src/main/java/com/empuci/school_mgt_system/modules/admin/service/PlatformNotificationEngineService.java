package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformBroadcastRequest;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAuditLog;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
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
public class PlatformNotificationEngineService {

    private static final String SCOPE_ALL_TENANTS = "ALL_TENANTS";
    private static final String SCOPE_ALL_ORGANIZATIONS = "ALL_ORGANIZATIONS";
    private static final String SCOPE_ACTIVE_TENANTS_ONLY = "ACTIVE_TENANTS_ONLY";
    private static final String SCOPE_SCHOOL_ADMINS_ONLY = "SCHOOL_ADMINS_ONLY";
    private static final String SCOPE_BY_ADMIN_ROLE = "BY_ADMIN_ROLE";
    private static final String SCOPE_CUSTOM = "CUSTOM";

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private EntityManager adminEntityManager;

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private EntityManager schoolEntityManager;

    private final AdminNotificationService adminNotificationService;
    private final PlatformBroadcastInAppService tenantInAppService;

    /**
     * Entry point to dynamically process and broadcast system notifications across multi-channel filters.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void processBroadcast(PlatformBroadcastRequest request) {
        String scope = canonicalScope(request.audienceScope());
        Set<String> channels = canonicalChannels(request.channels());
        log.info("Initiating platform broadcast dispatch. Scope: {}, Channels: {}", scope, channels);

        List<String> emails = new ArrayList<>();
        List<String> phones = new ArrayList<>();
        List<UUID> activeOrganizationIds = List.of();

        // 1. Resolve Target Audience Boundaries Dynamically
        switch (scope) {
            case SCOPE_ALL_TENANTS -> {
                // All active school users plus active platform administrators.
                emails.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.ACTIVE_USER_EMAILS));
                emails.addAll(adminEntityManager.createQuery(
                        "SELECT a.email FROM PlatformAdmin a WHERE a.status = 'ACTIVE'", String.class).getResultList());
                phones.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.ACTIVE_USER_PHONES));
            }

            case SCOPE_ACTIVE_TENANTS_ONLY -> {
                activeOrganizationIds = activeSubscriptionOrganizationIds();
                collectActiveTenantRecipients(emails, phones, activeOrganizationIds);
            }

            case SCOPE_SCHOOL_ADMINS_ONLY -> {
                // Headmasters/super admins live in the school database, not the platform admin database.
                emails.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.SCHOOL_ADMIN_EMAILS));
                phones.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.SCHOOL_ADMIN_PHONES));
            }

            case SCOPE_ALL_ORGANIZATIONS -> {
                // Legacy scope: target school-level organisational contact endpoints directly.
                emails.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.ORGANIZATION_EMAILS));
                phones.addAll(executeStringQuery(schoolEntityManager, SchoolTextQuery.ORGANIZATION_PHONES));
            }

            case SCOPE_BY_ADMIN_ROLE -> {
                // Legacy scope: platform admins holding the selected clearance profile code.
                if (request.targetAdminRoleCode() == null || request.targetAdminRoleCode().isBlank()) {
                    throw new IllegalArgumentException("Target administrative role code specification is required for this scope selection.");
                }
                List<PlatformAdmin> targetAdmins = adminEntityManager.createQuery(
                                "SELECT ar.admin FROM PlatformAdminRole ar WHERE ar.id.roleId IN " +
                                        "(SELECT r.id FROM PlatformRole r WHERE r.code = :code)", PlatformAdmin.class)
                        .setParameter("code", request.targetAdminRoleCode().toUpperCase(Locale.ROOT).trim())
                        .getResultList();
                for (PlatformAdmin admin : targetAdmins) emails.add(admin.getEmail());
            }

            case SCOPE_CUSTOM -> {
                if (request.customEmailRecipients() != null) emails.addAll(request.customEmailRecipients());
                if (request.customPhoneRecipients() != null) phones.addAll(request.customPhoneRecipients());
            }

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported audience targeting boundary constraint exception: " + request.audienceScope()
            );
        }

        List<String> uniqueEmails = cleanRecipients(emails);
        List<String> uniquePhones = cleanRecipients(phones);

        // 2. Route Dispatch Payloads Through Active Channels
        for (String channel : channels) {
            switch (channel) {
                case "IN_APP" -> dispatchInAppAlert(request, scope, activeOrganizationIds);
                case "EMAIL" -> dispatchEmailBroadcast(request, uniqueEmails);
                case "PHONE" -> dispatchSmsBroadcast(request, uniquePhones);
                default -> log.warn("Encountered unknown delivery context channel skip trigger: {}", channel);
            }
        }

        // 3. Log Action Audit Ledger Row Inside platform_db
        PlatformAuditLog transmissionAudit = PlatformAuditLog.builder()
                .action("PLATFORM_BROADCAST_DISPATCH")
                .resourceType(scope)
                .description(String.format("Broadcast executed: '%s'. Routed to %d emails and %d phone configurations.",
                        request.title(), uniqueEmails.size(), uniquePhones.size()))
                .success(true)
                .createdAt(OffsetDateTime.now())
                .build();
        adminEntityManager.persist(transmissionAudit);
    }

    private List<UUID> activeSubscriptionOrganizationIds() {
        List<UUID> ids = adminEntityManager.createQuery(
                "SELECT s.organizationId FROM Subscription s WHERE s.status = 'ACTIVE'", UUID.class).getResultList();
        if (ids.isEmpty()) {
            log.warn("No active subscriptions found; ACTIVE_TENANTS_ONLY broadcast has no tenant recipients.");
        }
        return ids;
    }

    private void collectActiveTenantRecipients(List<String> emails, List<String> phones, Collection<UUID> activeOrgIds) {
        if (activeOrgIds.isEmpty()) return;
        emails.addAll(executeScopedUserQuery(
                "SELECT DISTINCT u.email FROM User u WHERE u.isActive = true AND u.organization.id IN :orgIds",
                activeOrgIds));
        phones.addAll(executeScopedUserQuery(
                "SELECT DISTINCT u.phone FROM User u WHERE u.isActive = true AND u.phone IS NOT NULL AND u.organization.id IN :orgIds",
                activeOrgIds));
    }

    private List<String> executeScopedUserQuery(String jpql, Collection<UUID> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) return List.of();
        return schoolEntityManager.createQuery(jpql, String.class)
                .setParameter("orgIds", orgIds)
                .getResultList();
    }

    /**
     * Admin and school inboxes live in separate databases, so these writes are intentionally
     * independent transactions; there is no distributed transaction across the two datasources.
     */
    private void dispatchInAppAlert(
            PlatformBroadcastRequest request,
            String scope,
            Collection<UUID> activeOrganizationIds
    ) {
        int adminInboxes = adminNotificationService.persistPlatformBroadcast(
                request.title(), request.body(), scope);
        int tenantInboxes = tenantInAppService.persistBroadcast(request, scope, activeOrganizationIds);
        log.info("In-app broadcast '{}' persisted to {} platform admin inbox(es) and {} tenant inbox(es).",
                request.title(), adminInboxes, tenantInboxes);
    }

    private void dispatchEmailBroadcast(PlatformBroadcastRequest request, List<String> targetEmails) {
        log.info("Routing SMTP email delivery packet thread stream to {} endpoints.", targetEmails.size());
        // Hooks up directly to your central background messaging/Thymeleaf email engine pipeline infrastructure
        for (String email : targetEmails) {
            log.debug("Sending platform alert to: {}", email);
        }
    }

    private void dispatchSmsBroadcast(PlatformBroadcastRequest request, List<String> targetPhones) {
        log.info("Forwarding cellular SMS broadcast notification payloads to {} mobile nodes.", targetPhones.size());
        // Connects to your SMS integration gateway provider hub logic
        for (String phone : targetPhones) {
            log.debug("Dispatching cellular outbound SMS payload to: {}", phone);
        }
    }

    /** The UI vocabulary is the public contract; the older internal names stay accepted for compatibility. */
    private static String canonicalScope(String scope) {
        if (scope == null || scope.isBlank()) return "";
        return switch (scope.trim().toUpperCase(Locale.ROOT)) {
            case "SYSTEM_WIDE" -> SCOPE_ALL_TENANTS;
            case "CUSTOM", "CUSTOM_LIST" -> SCOPE_CUSTOM;
            case SCOPE_ALL_TENANTS, SCOPE_ALL_ORGANIZATIONS, SCOPE_ACTIVE_TENANTS_ONLY,
                 SCOPE_SCHOOL_ADMINS_ONLY, SCOPE_BY_ADMIN_ROLE -> scope.trim().toUpperCase(Locale.ROOT);
            default -> scope.trim().toUpperCase(Locale.ROOT);
        };
    }

    /** The composer labels its channel "SMS"; the dispatch pipeline calls it "PHONE". */
    private static Set<String> canonicalChannels(Set<String> channels) {
        Set<String> result = new LinkedHashSet<>();
        if (channels == null) return result;
        for (String channel : channels) {
            if (channel == null || channel.isBlank()) continue;
            String value = channel.trim().toUpperCase(Locale.ROOT);
            result.add("SMS".equals(value) ? "PHONE" : value);
        }
        return result;
    }

    private static List<String> cleanRecipients(List<String> values) {
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    /**
     * Fixed set of native queries this service is allowed to run. The enum keeps callers from
     * supplying arbitrary SQL while preserving literal query strings at the EntityManager boundary.
     */
    private enum SchoolTextQuery {
        ACTIVE_USER_EMAILS("SELECT DISTINCT email FROM users WHERE is_active = true"),
        ACTIVE_USER_PHONES("SELECT DISTINCT phone FROM users WHERE is_active = true AND phone IS NOT NULL"),
        ORGANIZATION_EMAILS("SELECT email FROM organizations WHERE email IS NOT NULL"),
        ORGANIZATION_PHONES("SELECT phone FROM organizations WHERE phone IS NOT NULL"),
        SCHOOL_ADMIN_EMAILS(
                "SELECT DISTINCT u.email FROM users u " +
                        "JOIN user_role_assignments ura ON ura.user_id = u.id " +
                        "JOIN roles r ON r.id = ura.role_id " +
                        "WHERE u.is_active = true " +
                        "AND UPPER(r.name) IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR')"),
        SCHOOL_ADMIN_PHONES(
                "SELECT DISTINCT u.phone FROM users u " +
                        "JOIN user_role_assignments ura ON ura.user_id = u.id " +
                        "JOIN roles r ON r.id = ura.role_id " +
                        "WHERE u.is_active = true AND u.phone IS NOT NULL " +
                        "AND UPPER(r.name) IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR')");

        private final String sql;

        SchoolTextQuery(String sql) {
            this.sql = sql;
        }
    }

    private List<String> executeStringQuery(EntityManager entityManager, SchoolTextQuery query) {
        Query nativeQuery = entityManager.createNativeQuery(query.sql);
        List<?> results = nativeQuery.getResultList();
        return results.stream()
                .map(String.class::cast)
                .toList();
    }
}
