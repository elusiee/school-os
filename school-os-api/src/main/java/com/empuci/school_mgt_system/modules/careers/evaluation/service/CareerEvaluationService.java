package com.empuci.school_mgt_system.modules.careers.evaluation.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.evaluation.dto.*;
import com.empuci.school_mgt_system.modules.careers.evaluation.entity.*;
import com.empuci.school_mgt_system.modules.careers.evaluation.repository.*;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewInterviewerRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CareerEvaluationService {

    public static final String SCHOOL_WIDE_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";
    public static final String EVAL_TEMPLATE_MANAGE = "CAREER_EVALUATION_TEMPLATE_MANAGE";
    public static final String EVAL_VIEW = "CAREER_EVALUATION_VIEW";
    public static final String EVAL_SUBMIT = "CAREER_EVALUATION_SUBMIT";
    public static final String INTERVIEW_VIEW = "CAREER_INTERVIEW_VIEW";
    public static final String INTERVIEW_ASSIGNED_VIEW = "CAREER_INTERVIEW_ASSIGNED_VIEW";
    public static final String INTERVIEW_MANAGE = "CAREER_INTERVIEW_MANAGE";

    private final CareerEvaluationTemplateRepository templateRepository;
    private final CareerEvaluationTemplateVersionRepository versionRepository;
    private final CareerEvaluationCriterionRepository criterionRepository;
    private final CareerInterviewEvaluationRepository evaluationRepository;
    private final CareerInterviewEvaluationScoreRepository scoreRepository;
    private final CareerInterviewRepository interviewRepository;
    private final CareerInterviewInterviewerRepository interviewerRepository;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final AuditService auditService;

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    private void requireAllCampusesScope() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "All Campuses recruitment scope is required");
        }
    }

    private void requireSchoolWide() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_PERMISSION);
        if (!allowed) allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_PERMISSION);
        if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission required");
    }

    private void enforceBranchAccess(UUID recordBranchId) {
        UUID activeBranch = BranchContext.getBranchId();
        if (recordBranchId == null) {
            requireAllCampusesScope();
            requireSchoolWide();
            if (activeBranch != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted users cannot access whole-school records");
            return;
        }
        if (activeBranch != null && !activeBranch.equals(recordBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch mismatch");
        }
        if (activeBranch == null) {
            requireAllCampusesScope();
            requireSchoolWide();
        }
    }

    private CareerInterview requireInterviewInScope(UUID interviewId) {
        UUID orgId = requireOrg();
        CareerInterview i = interviewRepository.findByIdAndOrganizationId(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        enforceBranchAccess(i.getBranch() == null ? null : i.getBranch().getId());
        return i;
    }

    private boolean isAssigned(UUID interviewId, UUID userId) {
        return userId != null && interviewerRepository.existsByInterviewIdAndUserId(interviewId, userId);
    }

    private void assertCanManageTemplates() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean ok = authorizationService.hasOrganizationPermission(userId, orgId, null, EVAL_TEMPLATE_MANAGE);
        if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "CAREER_EVALUATION_TEMPLATE_MANAGE required");
    }

    private void assertCanAssignTemplate() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean ok = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), EVAL_TEMPLATE_MANAGE)
                || authorizationService.hasOrganizationPermission(userId, orgId, null, EVAL_TEMPLATE_MANAGE);
        if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "CAREER_EVALUATION_TEMPLATE_MANAGE required");
    }

    private void assertCanViewEvalsScope(CareerInterview i) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean hasView = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), EVAL_VIEW)
                || authorizationService.hasPermission(userId, orgId, null, EVAL_VIEW);
        boolean hasSubmit = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), EVAL_SUBMIT)
                || authorizationService.hasPermission(userId, orgId, null, EVAL_SUBMIT);
        boolean schoolOwner = authorizationService.isSchoolOwnerInOrganization(userId, orgId);
        if (hasView || schoolOwner) {
            return; // allow via EVAL_VIEW (service still enforces branch/scope via requireInterviewInScope)
        }
        if (hasSubmit) {
            if (!schoolOwner && !isAssigned(i.getId(), userId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not assigned to this interview");
            }
            return;
        }
        // CAREER_INTERVIEW_MANAGE / INTERVIEW_VIEW alone must NOT grant evaluation access
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No permission to view evaluations");
    }

    private void assertCanSubmitEval(CareerInterview i) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean hasSubmit = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), EVAL_SUBMIT)
                || authorizationService.hasPermission(userId, orgId, null, EVAL_SUBMIT);
        if (!hasSubmit) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "CAREER_EVALUATION_SUBMIT required");
        if (!authorizationService.isSchoolOwnerInOrganization(userId, orgId)
                && !isAssigned(i.getId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You are not assigned to this interview");
        }
    }

    private void validateWeights(List<CareerEvaluationCriterion> criteria) {
        boolean anyWeight = criteria.stream().anyMatch(c -> c.getWeight() != null);
        boolean allWeight = criteria.stream().allMatch(c -> c.getWeight() != null);
        if (anyWeight && !allWeight) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "All criteria must have weights or none (no mixed weights)");
        }
        if (allWeight) {
            BigDecimal sum = criteria.stream().map(CareerEvaluationCriterion::getWeight).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.compareTo(new BigDecimal("100.0000")) != 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Weights must total exactly 100");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<EvaluationTemplateResponse> listTemplates() {
        assertCanManageTemplates();
        UUID orgId = requireOrg();
        return templateRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(this::toTemplateResponse).toList();
    }

    private EvaluationTemplateResponse toTemplateResponse(CareerEvaluationTemplate t) {
        var versions = versionRepository.findByTemplateIdOrderByVersionNumberDesc(t.getId()).stream().map(v -> {
            var criteria = criterionRepository.findByTemplateVersionIdOrderByDisplayOrderAsc(v.getId()).stream()
                    .map(c -> new EvaluationCriterionDto(c.getId(), c.getLabel(), c.getDescription(), c.getDisplayOrder(), c.isRequired(), c.getWeight()))
                    .toList();
            return new EvaluationTemplateVersionResponse(v.getId(), t.getId(), v.getVersionNumber(), v.getStatus(),
                    v.getScoringScaleMin(), v.getScoringScaleMax(), v.getLockedAt(), criteria);
        }).toList();
        return new EvaluationTemplateResponse(t.getId(), t.getName(), t.getDescription(), t.getStatus(),
                t.getBranch() != null ? t.getBranch().getId() : null, t.getCreatedAt(), t.getUpdatedAt(), versions);
    }

    @Transactional
    public EvaluationTemplateResponse createTemplate(EvaluationTemplateCreateRequest req) {
        assertCanManageTemplates();
        UUID orgId = requireOrg();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(orgId);
        CareerEvaluationTemplate t = CareerEvaluationTemplate.builder()
                .organization(org)
                .name(req.name().trim())
                .description(req.description())
                .status("ACTIVE")
                .createdBy(userId)
                .updatedBy(userId)
                .build();
        t = templateRepository.save(t);
        auditService.record(userRepository.findById(userId).orElse(null), "CAREER_EVAL_TEMPLATE_CREATE", "CAREER_EVALUATION_TEMPLATE", t.getId(), null);
        return toTemplateResponse(t);
    }

    @Transactional
    public EvaluationTemplateVersionResponse createVersion(UUID templateId, EvaluationTemplateVersionCreateRequest req) {
        assertCanManageTemplates();
        UUID orgId = requireOrg();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        CareerEvaluationTemplate t = templateRepository.findByIdAndOrganizationId(templateId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
        if (req.scoringScaleMin() == null || req.scoringScaleMax() == null || req.scoringScaleMin() >= req.scoringScaleMax()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid scoring scale");
        }
        int next = versionRepository.findTopByTemplateIdOrderByVersionNumberDesc(templateId)
                .map(v -> v.getVersionNumber() + 1).orElse(1);
        CareerEvaluationTemplateVersion v = CareerEvaluationTemplateVersion.builder()
                .template(t)
                .versionNumber(next)
                .status("DRAFT")
                .scoringScaleMin(req.scoringScaleMin())
                .scoringScaleMax(req.scoringScaleMax())
                .createdBy(userId)
                .build();
        v = versionRepository.save(v);
        List<CareerEvaluationCriterion> saved = new ArrayList<>();
        int order = 0;
        for (var item : req.criteria()) {
            CareerEvaluationCriterion c = CareerEvaluationCriterion.builder()
                    .templateVersion(v)
                    .label(item.label().trim())
                    .description(item.description())
                    .displayOrder(order++)
                    .required(item.required())
                    .weight(item.weight())
                    .build();
            saved.add(criterionRepository.save(c));
        }
        validateWeights(saved);
        auditService.record(userRepository.findById(userId).orElse(null), "CAREER_EVAL_TEMPLATE_VERSION_CREATE", "CAREER_EVALUATION_TEMPLATE_VERSION", v.getId(), "templateId=" + templateId);
        var criteria = saved.stream().map(c -> new EvaluationCriterionDto(c.getId(), c.getLabel(), c.getDescription(), c.getDisplayOrder(), c.isRequired(), c.getWeight())).toList();
        return new EvaluationTemplateVersionResponse(v.getId(), templateId, v.getVersionNumber(), v.getStatus(), v.getScoringScaleMin(), v.getScoringScaleMax(), v.getLockedAt(), criteria);
    }

    @Transactional
    public void assignTemplateVersionToInterview(UUID interviewId, EvaluationAssignmentRequest req) {
        assertCanAssignTemplate();
        UUID orgId = requireOrg();
        // Lock interview row first (serializes with draft creation) so all decisions use current DB state
        CareerInterview i = interviewRepository.findByIdAndOrganizationIdForUpdate(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        enforceBranchAccess(i.getBranch() == null ? null : i.getBranch().getId());
        if (evaluationRepository.existsByInterviewId(interviewId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot change evaluation template after evaluations exist");
        }
        CareerEvaluationTemplateVersion ver = versionRepository.findById(req.templateVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template version not found"));
        if (!ver.getTemplate().getOrganization().getId().equals(orgId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Template not in organization");
        }
        if (!"DRAFT".equals(ver.getStatus()) && !"LOCKED".equals(ver.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Template version not usable");
        }
        if (!"LOCKED".equals(ver.getStatus())) {
            ver.setStatus("LOCKED");
            ver.setLockedAt(Instant.now());
            ver.setLockedBy(securityContextHelper.getAuthenticatedUserId());
            versionRepository.save(ver);
        }
        i.setEvaluationTemplateVersionId(ver.getId());
        interviewRepository.save(i);
        auditService.record(userRepository.findById(securityContextHelper.getAuthenticatedUserId()).orElse(null),
                "CAREER_EVAL_TEMPLATE_ASSIGNED", "CAREER_INTERVIEW", i.getId(), "templateVersionId=" + ver.getId());
    }

    @Transactional(readOnly = true)
    public EvaluationSummaryResponse getEvaluationSummary(UUID interviewId) {
        CareerInterview i = requireInterviewInScope(interviewId);
        assertCanViewEvalsScope(i);
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        List<CareerInterviewEvaluation> all = evaluationRepository.findByInterviewId(interviewId);
        List<UUID> assignedAll = interviewerRepository.findByInterviewId(interviewId).stream().map(x -> x.getUserId()).toList();
        // Eligible evaluators = assigned interviewers who have CAREER_EVALUATION_SUBMIT (per approved model)
        List<UUID> eligible = assignedAll.stream().filter(uid ->
                authorizationService.hasPermission(uid, orgId, BranchContext.getBranchId(), EVAL_SUBMIT)
                        || authorizationService.hasPermission(uid, orgId, null, EVAL_SUBMIT)
        ).toList();
        boolean canViewOthers = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), EVAL_VIEW)
                || authorizationService.hasPermission(userId, orgId, null, EVAL_VIEW);
        // Assigned+submit users who are not evaluators? No: assertCanViewEvalsScope already ensures hasView OR (hasSubmit AND assigned)
        if (!canViewOthers && !isAssigned(i.getId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not assigned to this interview");
        }
        List<EvaluationResponse> submitted = new ArrayList<>();
        EvaluationResponse mine = null;
        for (CareerInterviewEvaluation e : all) {
            if (e.getAssessorUserId().equals(userId)) {
                mine = toEvalResponse(e);
            }
            if ("SUBMITTED".equals(e.getStatus()) && canViewOthers) {
                submitted.add(toEvalResponse(e));
            }
        }
        long submittedByEligible = all.stream().filter(e -> "SUBMITTED".equals(e.getStatus()) && eligible.contains(e.getAssessorUserId())).count();
        return new EvaluationSummaryResponse(interviewId, eligible.size(), (int) submittedByEligible, submitted, mine);
    }

    private EvaluationResponse toEvalResponse(CareerInterviewEvaluation e) {
        var scores = scoreRepository.findByEvaluationId(e.getId()).stream().map(s -> new EvaluationResponse.EvaluationScoreResponse(
                s.getCriterion().getId(), s.getCriterion().getLabel(), s.getCriterion().getDisplayOrder(), s.getScore(), s.getComment(), s.getCriterion().isRequired(), s.getCriterion().getWeight()
        )).sorted(Comparator.comparingInt(EvaluationResponse.EvaluationScoreResponse::displayOrder)).toList();
        return new EvaluationResponse(e.getId(), e.getInterview().getId(), e.getAssessorUserId(), e.getStatus(), e.getOverallComment(),
                e.getOverallScoreComputed(), e.getOverallScoreMethod(), e.getSubmittedAt(), e.getTemplateVersion().getId(), scores);
    }

    @Transactional
    public EvaluationResponse saveDraft(UUID interviewId, EvaluationDraftSaveRequest req) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        // Lock interview row first so we decide on current DB state (not a stale preloaded entity)
        CareerInterview i = interviewRepository.findByIdAndOrganizationIdForUpdate(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        enforceBranchAccess(i.getBranch() == null ? null : i.getBranch().getId());
        assertCanSubmitEval(i);
        if (i.getEvaluationTemplateVersionId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No evaluation template assigned to this interview");
        }
        final UUID assignedVersionId = i.getEvaluationTemplateVersionId();
        CareerInterviewEvaluation eval = evaluationRepository.findByInterviewIdAndAssessorUserId(interviewId, userId).orElseGet(() -> {
            CareerEvaluationTemplateVersion ver = versionRepository.findById(assignedVersionId).orElseThrow();
            CareerInterviewEvaluation ne = CareerInterviewEvaluation.builder()
                    .interview(i)
                    .application(i.getApplication())
                    .organization(i.getOrganization())
                    .branch(i.getBranch())
                    .template(ver.getTemplate())
                    .templateVersion(ver)
                    .assessorUserId(userId)
                    .status("DRAFT")
                    .build();
            return evaluationRepository.save(ne);
        });
        if ("SUBMITTED".equals(eval.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Evaluation already submitted");
        }
        if (eval.getTemplateVersion() == null || !eval.getTemplateVersion().getId().equals(assignedVersionId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Evaluation template mismatch");
        }
        var criteria = criterionRepository.findByTemplateVersionIdOrderByDisplayOrderAsc(eval.getTemplateVersion().getId());
        Map<UUID, CareerEvaluationCriterion> critMap = new HashMap<>();
        for (var c : criteria) critMap.put(c.getId(), c);
        final CareerInterviewEvaluation evalFinal = eval;
        for (var s : req.scores()) {
            CareerEvaluationCriterion c = critMap.get(s.criterionId());
            if (c == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid criterion: " + s.criterionId());
            if (s.score().compareTo(BigDecimal.valueOf(evalFinal.getTemplateVersion().getScoringScaleMin())) < 0
                    || s.score().compareTo(BigDecimal.valueOf(evalFinal.getTemplateVersion().getScoringScaleMax())) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Score out of range");
            }
            final CareerEvaluationCriterion crit = c;
            CareerInterviewEvaluationScore score = scoreRepository.findByEvaluationIdAndCriterionId(evalFinal.getId(), crit.getId())
                    .orElseGet(() -> CareerInterviewEvaluationScore.builder().evaluation(evalFinal).criterion(crit).build());
            score.setScore(s.score());
            score.setComment(s.comment());
            scoreRepository.save(score);
        }
        CareerInterviewEvaluation saved = evaluationRepository.save(evalFinal);
        return toEvalResponse(saved);
    }

    @Transactional
    public EvaluationResponse submit(UUID interviewId, EvaluationSubmitRequest req) {
        CareerInterview i = requireInterviewInScope(interviewId);
        assertCanSubmitEval(i);
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        CareerInterviewEvaluation eval = evaluationRepository.findByInterviewIdAndAssessorUserId(interviewId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No draft evaluation found"));
        if ("SUBMITTED".equals(eval.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Already submitted");
        if (req.overallComment() == null || req.overallComment().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Overall comment is required");
        }
        var criteria = criterionRepository.findByTemplateVersionIdOrderByDisplayOrderAsc(eval.getTemplateVersion().getId());
        var scores = scoreRepository.findByEvaluationId(eval.getId());
        Map<UUID, BigDecimal> scoreMap = new HashMap<>();
        for (var s : scores) scoreMap.put(s.getCriterion().getId(), s.getScore());
        for (var c : criteria) {
            if (c.isRequired() && !scoreMap.containsKey(c.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required criterion score: " + c.getLabel());
            }
        }
        validateWeights(criteria);
        boolean anyWeight = criteria.stream().anyMatch(c -> c.getWeight() != null);
        BigDecimal overall;
        String method;
        if (!anyWeight) {
            // simple average of all scored
            List<BigDecimal> vals = new ArrayList<>();
            for (var c : criteria) {
                if (scoreMap.containsKey(c.getId())) vals.add(scoreMap.get(c.getId()));
            }
            overall = vals.isEmpty() ? null : vals.stream().reduce(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal.valueOf(vals.size()), 4, RoundingMode.HALF_UP);
            method = "SIMPLE_AVERAGE";
        } else {
            BigDecimal weighted = BigDecimal.ZERO;
            for (var c : criteria) {
                if (scoreMap.containsKey(c.getId()) && c.getWeight() != null) {
                    weighted = weighted.add(scoreMap.get(c.getId()).multiply(c.getWeight()).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
                }
            }
            overall = weighted.setScale(4, RoundingMode.HALF_UP);
            method = "WEIGHTED";
        }
        eval.setOverallComment(req.overallComment().trim());
        eval.setOverallScoreComputed(overall);
        eval.setOverallScoreMethod(method);
        eval.setStatus("SUBMITTED");
        eval.setSubmittedAt(Instant.now());
        eval.setSubmittedBy(userId);
        eval = evaluationRepository.save(eval);
        auditService.record(userRepository.findById(userId).orElse(null), "CAREER_EVALUATION_SUBMIT", "CAREER_INTERVIEW_EVALUATION", eval.getId(), "interviewId=" + interviewId);
        return toEvalResponse(eval);
    }
}
