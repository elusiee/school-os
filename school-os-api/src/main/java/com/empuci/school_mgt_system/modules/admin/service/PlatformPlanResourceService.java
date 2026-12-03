package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlanResourceCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlanResourceResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Admin-facing management of the plan resource catalog and per-plan values. */
@Service
@RequiredArgsConstructor
public class PlatformPlanResourceService {

    private final PlanRepository planRepository;
    private final PlanResourceRepository resourceRepository;
    private final PlanResourceAssignmentRepository assignmentRepository;
    private final PlanEntitlementService entitlementService;
    private final PlatformAuditLogService auditLogService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlanResourceResponse> catalog(UUID planId) {
        List<PlanResource> resources = resourceRepository.findByIsActiveTrueOrderByCodeAsc();
        return resources.stream()
                .map(resource -> {
                    String assigned = planId == null ? null : assignmentRepository
                            .findByPlan_IdAndResource_Code(planId, resource.getCode())
                            .map(PlanResourceAssignment::getValue)
                            .orElse(null);
                    return map(resource, assigned);
                })
                .toList();
    }

    public PlanResourceResponse createResource(PlanResourceCreateRequest request) {
        return createResource(request, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlanResourceResponse createResource(PlanResourceCreateRequest request, UUID adminId) {
        String code = request.code().toLowerCase(Locale.ROOT);
        try {
            if (resourceRepository.findByCode(code).isPresent()) {
                throw new IllegalArgumentException("A resource with code '" + code + "' already exists.");
            }
            validateValue(request.type(), request.defaultValue());
            PlanResource resource = PlanResource.builder()
                    .code(code)
                    .name(request.name())
                    .type(request.type().toUpperCase(Locale.ROOT))
                    .unit(request.unit())
                    .description(request.description())
                    .defaultValue(request.defaultValue())
                    .isActive(true)
                    .build();
            resource = resourceRepository.save(resource);
            entitlementService.evictAll();
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_CREATED", "PLAN_RESOURCE",
                    resource.getId(), "Created entitlement catalogue entry " + code, null, null,
                    Map.of("code", code, "type", resource.getType()), true);
            return map(resource, null);
        } catch (RuntimeException ex) {
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_CREATED", "PLAN_RESOURCE",
                    null, "Failed to create entitlement catalogue entry " + code, null, null,
                    Map.of("code", code, "error", ex.getMessage()), false);
            throw ex;
        }
    }

    public List<PlanResourceResponse> setPlanResource(UUID planId, String code, String value) {
        return setPlanResource(planId, code, value, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public List<PlanResourceResponse> setPlanResource(UUID planId, String code, String value, UUID adminId) {
        try {
            Plan plan = planRepository.findById(planId)
                    .orElseThrow(() -> new IllegalArgumentException("Subscription plan not found."));
            PlanResource resource = resourceRepository.findByCode(code.toLowerCase(Locale.ROOT))
                    .orElseThrow(() -> new IllegalArgumentException("Unknown plan resource: " + code));
            validateValue(resource.getType(), value);

            PlanResourceAssignment assignment = assignmentRepository
                    .findByPlan_IdAndResource_Code(planId, resource.getCode())
                    .orElseGet(() -> PlanResourceAssignment.builder().plan(plan).resource(resource).build());
            String previous = assignment.getValue();
            assignment.setValue(value);
            assignmentRepository.save(assignment);
            syncPlanLimitColumn(plan, resource.getCode(), value);
            entitlementService.evictAll();
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_ASSIGNED", "PLAN", planId,
                    "Set " + resource.getCode() + " for plan " + plan.getCode(), null, null,
                    Map.of("code", resource.getCode(), "previous", String.valueOf(previous), "value", value), true);
            return catalog(planId);
        } catch (RuntimeException ex) {
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_ASSIGNED", "PLAN", planId,
                    "Failed to set " + code + " for plan", null, null,
                    Map.of("code", code, "error", ex.getMessage()), false);
            throw ex;
        }
    }

    public List<PlanResourceResponse> removePlanResource(UUID planId, String code) {
        return removePlanResource(planId, code, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public List<PlanResourceResponse> removePlanResource(UUID planId, String code, UUID adminId) {
        try {
            String normalizedCode = code.toLowerCase(Locale.ROOT);
            assignmentRepository.deleteByPlan_IdAndResource_Code(planId, normalizedCode);
            planRepository.findById(planId).ifPresent(plan -> syncPlanLimitColumn(plan, normalizedCode, null));
            entitlementService.evictAll();
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_REMOVED", "PLAN", planId,
                    "Removed " + code + " assignment from plan", null, null,
                    Map.of("code", code), true);
            return catalog(planId);
        } catch (RuntimeException ex) {
            auditLogService.record(adminId, null, null, "PLAN_RESOURCE_REMOVED", "PLAN", planId,
                    "Failed to remove " + code + " from plan", null, null,
                    Map.of("code", code, "error", ex.getMessage()), false);
            throw ex;
        }
    }

    private void validateValue(String type, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if ("LIMIT".equalsIgnoreCase(type)) {
            try {
                if (Long.parseLong(value.trim()) < 0) {
                    throw new IllegalArgumentException("LIMIT values must be zero or greater.");
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("LIMIT values must be whole numbers.");
            }
        } else if ("FLAG".equalsIgnoreCase(type)
                && !"true".equalsIgnoreCase(value.trim()) && !"false".equalsIgnoreCase(value.trim())) {
            throw new IllegalArgumentException("FLAG values must be true or false.");
        }
    }

    private void syncPlanLimitColumn(Plan plan, String code, String value) {
        String normalized = code == null ? "" : code.toLowerCase(Locale.ROOT);
        boolean hasValue = value != null && !value.isBlank();
        switch (normalized) {
            case "max_users" -> plan.setMaxUsers(hasValue ? Integer.valueOf(value.trim()) : null);
            case "max_students" -> plan.setMaxStudents(hasValue ? Integer.valueOf(value.trim()) : null);
            case "max_branches" -> plan.setMaxBranches(hasValue ? Integer.valueOf(value.trim()) : null);
            case "storage_limit_mb" -> plan.setStorageLimitMb(hasValue ? Long.valueOf(value.trim()) : null);
            default -> {
                return;
            }
        }
        planRepository.save(plan);
    }

    private PlanResourceResponse map(PlanResource resource, String assignedValue) {
        return new PlanResourceResponse(
                resource.getId(), resource.getCode(), resource.getName(), resource.getType(),
                resource.getUnit(), resource.getDescription(), resource.getDefaultValue(),
                Boolean.TRUE.equals(resource.getIsActive()), assignedValue);
    }
}
