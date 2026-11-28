package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.EntitlementOverrideRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.EntitlementOverrideResponse;
import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.repository.EntitlementOverrideRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Auditable, time-bounded entitlement exceptions scoped to one organisation. */
@Service
@RequiredArgsConstructor
public class PlatformEntitlementOverrideService {

    private final EntitlementOverrideRepository overrideRepository;
    private final PlanResourceRepository resourceRepository;
    private final OrganizationRepository organizationRepository;
    private final PlanEntitlementService entitlementService;
    private final PlatformAuditLogService auditLogService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<EntitlementOverrideResponse> list(UUID organizationId) {
        // A null organisation means "all organisations"; access is still gated by
        // the controller's SUBSCRIPTION_VIEW authority.
        return overrideRepository.findAll().stream()
                .filter(override -> organizationId == null
                        || organizationId.equals(override.getOrganizationId()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public EntitlementOverrideResponse create(EntitlementOverrideRequest request, UUID actorAdminId) {
        if (request.organizationId() == null || !organizationRepository.existsById(request.organizationId())) {
            throw new IllegalArgumentException("Organisation not found.");
        }
        String code = request.resourceCode().trim().toLowerCase(Locale.ROOT);
        PlanResource resource = resourceRepository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Unknown entitlement resource: " + code));
        if (!Boolean.TRUE.equals(resource.getIsActive())) {
            throw new IllegalArgumentException("That entitlement resource is inactive.");
        }
        String value = request.value().trim();
        if ("FLAG".equalsIgnoreCase(resource.getType())) {
            if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("Flag overrides must be true or false.");
            }
            value = value.toLowerCase(Locale.ROOT);
        } else {
            try {
                if (Long.parseLong(value) < 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Limit overrides must be a non-negative integer.");
            }
        }
        if (request.expiresAt() == null || !request.expiresAt().isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("An override expiry must be in the future.");
        }

        EntitlementOverride override = EntitlementOverride.builder()
                .organizationId(request.organizationId())
                .resourceCode(code)
                .value(value)
                .reason(request.reason())
                .actorAdminId(actorAdminId)
                .expiresAt(request.expiresAt())
                .active(true)
                .build();
        override = overrideRepository.save(override);
        auditLogService.record(actorAdminId, request.organizationId(), null, "ENTITLEMENT_OVERRIDE_CREATED",
                "ENTITLEMENT_OVERRIDE", override.getId(),
                "Entitlement override created for " + code, null, null,
                Map.of("resourceCode", code, "reason", request.reason()));
        entitlementService.evict(request.organizationId());
        return toResponse(override);
    }

    public void revoke(UUID overrideId) {
        revoke(overrideId, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void revoke(UUID overrideId, UUID actorAdminId) {
        EntitlementOverride override = overrideRepository.findById(overrideId)
                .orElseThrow(() -> new IllegalArgumentException("Entitlement override not found."));
        override.setActive(false);
        overrideRepository.save(override);
        auditLogService.record(actorAdminId, override.getOrganizationId(), null, "ENTITLEMENT_OVERRIDE_REVOKED",
                "ENTITLEMENT_OVERRIDE", override.getId(),
                "Entitlement override revoked for " + override.getResourceCode(), null, null,
                Map.of("resourceCode", override.getResourceCode(),
                        "reason", override.getReason() == null ? "" : override.getReason()));
        entitlementService.evict(override.getOrganizationId());
    }

    private EntitlementOverrideResponse toResponse(EntitlementOverride override) {
        return new EntitlementOverrideResponse(
                override.getId(), override.getOrganizationId(), override.getResourceCode(), override.getValue(),
                override.getReason(), override.getActorAdminId(), override.getExpiresAt(),
                Boolean.TRUE.equals(override.getActive()), override.getCreatedAt());
    }
}
