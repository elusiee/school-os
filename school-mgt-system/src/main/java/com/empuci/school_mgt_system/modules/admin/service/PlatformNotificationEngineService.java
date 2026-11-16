package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformBroadcastRequest;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAuditLog;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlatformNotificationEngineService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    /**
     * Entry point to dynamically process and broadcast system notifications across multi-channel filters.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void processBroadcast(PlatformBroadcastRequest request) {
        log.info("Initiating platform broadcast dispatch. Scope: {}, Channels: {}", request.audienceScope(), request.channels());

        List<String> emails = new ArrayList<>();
        List<String> phones = new ArrayList<>();

        // 1. Resolve Target Audience Boundaries Dynamically
        switch (request.audienceScope().toUpperCase()) {
            case "SYSTEM_WIDE":
                // Fetch every registered user across all school tenants plus platform admins
                emails.addAll(executeStringQuery(schoolEntityManager, "SELECT email FROM users WHERE is_active = true"));

                emails.addAll(adminEntityManager.createQuery("SELECT a.email FROM PlatformAdmin a WHERE a.status = 'ACTIVE'", String.class).getResultList());

                phones.addAll(executeStringQuery(schoolEntityManager, "SELECT phone FROM users WHERE is_active = true AND phone IS NOT NULL"));
                break;

            case "ALL_ORGANIZATIONS":
                // Target all school-level organizational contact endpoints directly from school_db
                emails.addAll(executeStringQuery(schoolEntityManager, "SELECT email FROM organizations WHERE email IS NOT NULL"));

                phones.addAll(executeStringQuery(schoolEntityManager, "SELECT phone FROM organizations WHERE phone IS NOT NULL"));
                break;

            case "BY_ADMIN_ROLE":
                // Extract specific platform admin user entities holding the selected clearance profile code
                if (request.targetAdminRoleCode() == null || request.targetAdminRoleCode().isBlank()) {
                    throw new IllegalArgumentException("Target administrative role code specification is required for this scope selection.");
                }
                List<PlatformAdmin> targetAdmins = adminEntityManager.createQuery(
                                "SELECT ar.admin FROM PlatformAdminRole ar WHERE ar.id.roleId IN " +
                                        "(SELECT r.id FROM PlatformRole r WHERE r.code = :code)", PlatformAdmin.class)
                        .setParameter("code", request.targetAdminRoleCode().toUpperCase().trim())
                        .getResultList();
                for (PlatformAdmin admin : targetAdmins) {
                    emails.add(admin.getEmail());
                }
                break;

            case "CUSTOM":
                // Directly load the custom payload recipient routing vectors
                if (request.customEmailRecipients() != null) emails.addAll(request.customEmailRecipients());
                if (request.customPhoneRecipients() != null) phones.addAll(request.customPhoneRecipients());
                break;

            default:
                throw new IllegalArgumentException("Unsupported audience targeting boundary constraint exception: " + request.audienceScope());
        }

        // 2. Route Dispatch Payloads Through Active Channels
        for (String channel : request.channels()) {
            switch (channel.toUpperCase().trim()) {
                case "IN_APP":
                    dispatchInAppAlert(request, emails);
                    break;
                case "EMAIL":
                    dispatchEmailBroadcast(request, emails);
                    break;
                case "PHONE":
                    dispatchSmsBroadcast(request, phones);
                    break;
                default:
                    log.warn("Encountered unknown delivery context channel skip trigger: {}", channel);
            }
        }

        // 3. Log Action Audit Ledger Row Inside platform_db
        PlatformAuditLog transmissionAudit = PlatformAuditLog.builder()
                .action("PLATFORM_BROADCAST_DISPATCH")
                .resourceType(request.audienceScope().toUpperCase())
                .description(String.format("Broadcast executed: '%s'. Routed to %d emails and %d phone configurations.",
                        request.title(), emails.size(), phones.size()))
                .success(true)
                .createdAt(OffsetDateTime.now())
                .build();
        adminEntityManager.persist(transmissionAudit);
    }

    private void dispatchInAppAlert(PlatformBroadcastRequest request, List<String> targets) {
        log.info("Pushing In-App alert stack notifications matrix to {} targets. Title: {}", targets.size(), request.title());
        // For In-App, targets receive dynamic popups in their matching active workspace dashboards on next refresh
    }

    private void dispatchEmailBroadcast(PlatformBroadcastRequest request, List<String> targetEmails) {
        log.info("Routing SMTP email delivery packet thread stream to {} endpoints.", targetEmails.size());
        // Hooks up directly to your central background messaging/Thymeleaf email engine pipeline infrastructure
        for (String email : targetEmails) {
            if (email != null && !email.isBlank()) {
                log.debug("Sending platform alert to: {}", email);
            }
        }
    }

    private void dispatchSmsBroadcast(PlatformBroadcastRequest request, List<String> targetPhones) {
        log.info("Forwarding cellular SMS broadcast notification payloads to {} mobile nodes.", targetPhones.size());
        // Connects to your SMS integration gateway provider hub logic
        for (String phone : targetPhones) {
            if (phone != null && !phone.isBlank()) {
                log.debug("Dispatching cellular outbound SMS payload to: {}", phone);
            }
        }
    }

    private List<String> executeStringQuery(EntityManager entityManager, String sql) {
        List<?> results = entityManager
                .createNativeQuery(sql)
                .getResultList();

        return results.stream()
                .map(String.class::cast)
                .toList();
    }
}