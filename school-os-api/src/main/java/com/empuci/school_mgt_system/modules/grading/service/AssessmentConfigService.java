package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.*;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// ===== Extra imports needed =====
 import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
 import com.empuci.school_mgt_system.modules.grading.dto.response.BulkLockResponse;
 import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigBulkLockRequest;
 import java.math.BigDecimal;
 import java.util.LinkedHashMap;
 import java.util.Map;
 import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentConfigService {

    private final AssessmentConfigRepository configRepository;
    private final TermRepository termRepository;
    private final SecurityContextHelper securityHelper;
    private final AuthorizationService authorizationService;

    @Transactional
    public AssessmentConfig updateAssessmentConfig(UUID activeBranchId, UUID configId, AssessmentConfigUpdateRequest req) {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();

        AssessmentConfig config = configRepository.findForUpdateById(configId)
                .orElseThrow(() -> new RuntimeException("Assessment configuration rule missing"));
        if (config.getBranch() == null || !config.getBranch().getId().equals(branchId)) {
            throw new IllegalStateException("Access Denied. This assessment belongs to a different campus branch.");
        }
        requireResourceAccess("ASSESSMENT_CONFIG_UPDATE", ResourceType.ASSESSMENT_CONFIG, config.getId());

        if (Boolean.TRUE.equals(config.getIsLocked())) {
            List<String> changed = findProtectedFieldChanges(config, req);
            if (!changed.isEmpty()) {
                throw new IllegalStateException("This assessment is locked. These fields cannot be changed: "
                        + String.join(", ", changed) + ". Unlock it first if a change is really needed.");
            }
            return config; // nothing else on a locked config is editable
        }

        if (req.name() != null) config.setName(req.name());
        if (req.weightPercentage() != null) config.setWeightPercentage(req.weightPercentage());
        if (req.maxScore() != null) config.setMaxScore(req.maxScore());
        if (req.sequence() != null) config.setSequence(req.sequence());
        if (req.deliveryMode() != null) config.setDeliveryMode(req.deliveryMode());
        if (req.aggregationPolicy() != null) config.setAggregationPolicy(req.aggregationPolicy());

        // Term, subject, class, branch, organization and session are never changed here.
        // Moving a config would orphan the scores recorded against it.
        List<String> relationChanges = findRelationChanges(config, req);
        if (!relationChanges.isEmpty()) {
            throw new IllegalStateException("These fields cannot be changed on an existing assessment: "
                    + String.join(", ", relationChanges) + ". Create a new assessment instead.");
        }

        return configRepository.save(config);
    }

    private List<String> findProtectedFieldChanges(AssessmentConfig c, AssessmentConfigUpdateRequest r) {
        List<String> changed = new ArrayList<>();
        if (r.name() != null && !r.name().equals(c.getName())) changed.add("name");
        if (r.weightPercentage() != null && r.weightPercentage().compareTo(c.getWeightPercentage()) != 0) changed.add("weightPercentage");
        if (r.maxScore() != null && r.maxScore().compareTo(c.getMaxScore()) != 0) changed.add("maxScore");
        if (r.sequence() != null && !r.sequence().equals(c.getSequence())) changed.add("sequence");
        if (r.deliveryMode() != null && r.deliveryMode() != c.getDeliveryMode()) changed.add("deliveryMode");
        if (r.aggregationPolicy() != null
                && r.aggregationPolicy() != c.getAggregationPolicy()) changed.add("aggregationPolicy");
        changed.addAll(findRelationChanges(c, r));
        return changed;
    }

    private List<String> findRelationChanges(AssessmentConfig c, AssessmentConfigUpdateRequest r) {
        List<String> changed = new ArrayList<>();
        if (r.termId() != null && (c.getTerm() == null || !r.termId().equals(c.getTerm().getId()))) changed.add("term");
        if (r.subjectId() != null && (c.getSubject() == null || !r.subjectId().equals(c.getSubject().getId()))) changed.add("subject");
        if (r.classId() != null && (c.getClasses() == null || !r.classId().equals(c.getClasses().getId()))) changed.add("class");
        if (r.academicSessionId() != null && (c.getAcademicSession() == null || !r.academicSessionId().equals(c.getAcademicSession().getId()))) changed.add("academicSession");
        return changed;
    }

    @Transactional
    public AssessmentConfig lockAssessmentConfig(UUID activeBranchId, UUID configId, UUID actingUserId) {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        AssessmentConfig config = configRepository.findForUpdateById(configId)
                .orElseThrow(() -> new RuntimeException("Assessment configuration rule missing"));
        if (config.getBranch() == null || !config.getBranch().getId().equals(branchId)) {
            throw new IllegalStateException("Access Denied. This assessment belongs to a different campus branch.");
        }
        requireResourceAccess("ASSESSMENT_CONFIG_LOCK", ResourceType.ASSESSMENT_CONFIG, config.getId());

        if (Boolean.TRUE.equals(config.getIsLocked())) {
            return config;
        }
        config.setIsLocked(true);
        log.info("Grading Module: Assessment config [{}] LOCKED by user [{}]", configId, actingUserId);
        return configRepository.save(config);
    }

    @Transactional
    public AssessmentConfig unlockAssessmentConfig(UUID activeBranchId, UUID configId, UUID actingUserId) {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        AssessmentConfig config = configRepository.findForUpdateById(configId)
                .orElseThrow(() -> new RuntimeException("Assessment configuration rule missing"));
        if (config.getBranch() == null || !config.getBranch().getId().equals(branchId)) {
            throw new IllegalStateException("Access Denied. This assessment belongs to a different campus branch.");
        }
        // Separate, stronger permission than lock/update
        requireResourceAccess("ASSESSMENT_CONFIG_UNLOCK", ResourceType.ASSESSMENT_CONFIG, config.getId());

        Term term = termRepository.findById(config.getTerm().getId())
                .orElseThrow(() -> new RuntimeException("Target terminal calendar framework missing"));
        if (term.getStatus() != TermStatus.ACTIVE) {
            throw new IllegalStateException("Security Block: Assessments of a closed term cannot be unlocked.");
        }

        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            return config;
        }
        config.setIsLocked(false);
        log.warn("Grading Module: Assessment config [{}] UNLOCKED by user [{}]", configId, actingUserId);
        return configRepository.save(config);
    }

    private void requireResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        if (!hasResourceAccess(permissionCode, resourceType, resourceId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Grading resource not found");
        }
    }

    private boolean hasResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        return userId != null && orgId != null && authorizationService.hasResourceAccess(
                userId, orgId, BranchContext.getBranchId(), permissionCode, resourceType, resourceId);
    }

    /**
     * Locks every assessment of one subject (subjectId set) or of the whole class (subjectId null)
     * for a class and term. All or nothing: any failed check locks nothing.
     */
    @Transactional
    public BulkLockResponse lockAssessmentConfigs(UUID activeBranchId, AssessmentConfigBulkLockRequest req, UUID actingUserId) {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();

        List<AssessmentConfig> configs = req.subjectId() != null
                ? configRepository.findByBranchIdAndTermIdAndClassIdAndSubjectId(
                branchId, req.termId(), req.classId(), req.subjectId())
                : configRepository.findSubjectConfigsByBranchIdAndTermIdAndClassId(
                branchId, req.termId(), req.classId());

        if (configs.isEmpty()) {
            throw new ResourceNotFoundException("No assessment configuration found for this class and term");
        }

        // Same strict check as the single lock, for every config
        for (AssessmentConfig c : configs) {
            requireResourceAccess("ASSESSMENT_CONFIG_LOCK", ResourceType.ASSESSMENT_CONFIG, c.getId());
        }

        // A subject can only be confirmed when its weights add up to exactly 100%
        Map<UUID, List<AssessmentConfig>> bySubject = configs.stream()
                .collect(Collectors.groupingBy(c -> c.getSubject().getId(), LinkedHashMap::new, Collectors.toList()));

        List<String> badSets = new ArrayList<>();
        for (List<AssessmentConfig> group : bySubject.values()) {
            BigDecimal total = group.stream()
                    .map(AssessmentConfig::getWeightPercentage)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (total.compareTo(new BigDecimal("100.00")) != 0) {
                badSets.add(group.get(0).getSubject().getName() + " (" + total + "%)");
            }
        }
        if (!badSets.isEmpty()) {
            throw new IllegalStateException("Cannot lock: weights must total exactly 100% for "
                    + String.join(", ", badSets) + ".");
        }

        int locked = 0;
        int alreadyLocked = 0;
        for (AssessmentConfig c : configs) {
            if (Boolean.TRUE.equals(c.getIsLocked())) {
                alreadyLocked++;
            } else {
                c.setIsLocked(true);
                locked++;
            }
        }
        configRepository.saveAll(configs);

        log.info("Grading Module: BULK LOCK by user [{}] - class [{}], term [{}], scope [{}]: locked {}, already locked {}",
                actingUserId, req.classId(), req.termId(),
                req.subjectId() != null ? "subject " + req.subjectId() : "whole class",
                locked, alreadyLocked);

        return new BulkLockResponse(locked, alreadyLocked);
    }
}
