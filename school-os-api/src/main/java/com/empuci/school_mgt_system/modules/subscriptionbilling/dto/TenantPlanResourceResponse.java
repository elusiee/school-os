package com.empuci.school_mgt_system.modules.subscriptionbilling.dto;

/** Effective plan resource plus current school usage, for UI gating. */
public record TenantPlanResourceResponse(
        String code,
        String name,
        String type,
        Long limit,
        long used,
        Long remaining,
        boolean allowed
) {
}
