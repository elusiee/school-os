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

    @Transactional(transactionManager = "adminTransactionManager")
    public PlanResourceResponse createResource(PlanResourceCreateRequest request) {
        String code = request.code().toLowerCase(Locale.ROOT);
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
        return map(resource, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public List<PlanResourceResponse> setPlanResource(UUID planId, String code, String value) {
        Plan plan = planRepository.findById(planId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription plan not found."));
        PlanResource resource = resourceRepository.findByCode(code.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Unknown plan resource: " + code));
        validateValue(resource.getType(), value);

        PlanResourceAssignment assignment = assignmentRepository
                .findByPlan_IdAndResource_Code(planId, resource.getCode())
                .orElseGet(() -> PlanResourceAssignment.builder().plan(plan).resource(resource).build());
        assignment.setValue(value);
        assignmentRepository.save(assignment);
        entitlementService.evictAll();
        return catalog(planId);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public List<PlanResourceResponse> removePlanResource(UUID planId, String code) {
        assignmentRepository.deleteByPlan_IdAndResource_Code(planId, code.toLowerCase(Locale.ROOT));
        entitlementService.evictAll();
        return catalog(planId);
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

    private PlanResourceResponse map(PlanResource resource, String assignedValue) {
        return new PlanResourceResponse(
                resource.getId(), resource.getCode(), resource.getName(), resource.getType(),
                resource.getUnit(), resource.getDescription(), resource.getDefaultValue(),
                Boolean.TRUE.equals(resource.getIsActive()), assignedValue);
    }
}
