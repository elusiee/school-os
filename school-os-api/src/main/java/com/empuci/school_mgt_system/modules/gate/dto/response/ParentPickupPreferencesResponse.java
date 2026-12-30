package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ParentPickupPreferencesResponse(List<ChildPreference> children) {
    public record ChildPreference(
            UUID studentProfileId,
            boolean pickupRequired,
            boolean canManage,
            List<PreferenceRule> rules,
            boolean effectivePickupRequired,
            boolean policyEvaluationAvailable,
            boolean ordinaryReleaseBlocked,
            String policyExplanation,
            String schoolRestrictionReason) {}

    public record PreferenceRule(
            UUID ruleId,
            String reason,
            LocalDate effectiveStartDate,
            LocalDate effectiveEndDate,
            Map<String, Object> expression) {}
}
