package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.grading.dto.request.SubjectClassScoreEntryRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.SubjectAssessmentsResponse;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.grading.dto.ScoreCreateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.ScoreResponse;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.StudentScore;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

// ===== Extra imports needed =====
 import com.empuci.school_mgt_system.modules.grading.dto.request.SubjectScoreEntryRequest;
 import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
 import java.util.ArrayList;
 import java.util.HashMap;
 import java.util.HashSet;
 import java.util.Map;
 import java.util.Set;

@Service
@RequiredArgsConstructor
public class ScoreLifecycleService {
    private final StudentScoreRepository scores;
    private final StudentProfileRepository students;
    private final AssessmentConfigRepository assessments;
    private final ClassSectionRepository sections;
    private final SecurityContextHelper security;
    private final AuthorizationService authorizationService;

    /**
     * Reads persisted scores for the selected class section and assessment. The endpoint deliberately
     * returns drafts as well as submitted scores; callers must use the submitted flag to distinguish them.
     */
    @Transactional(readOnly = true)
    public List<ScoreResponse> listForRegister(UUID classSectionId, UUID assessmentConfigId) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();

        ClassSection section = sections.findById(classSectionId)
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null
                        && (branchId == null || branchId.equals(s.getBranch().getId())))
                .orElseThrow(() -> notFound("Class section is not in the active tenant and branch"));

        UUID targetBranchId = section.getBranch().getId();
        AssessmentConfig assessment = assessments.findById(assessmentConfigId)
                .filter(a -> a.getOrganization() != null && orgId.equals(a.getOrganization().getId())
                        && a.getBranch() != null && targetBranchId.equals(a.getBranch().getId()))
                .orElseThrow(() -> notFound("Assessment is not in the active tenant and branch"));

        requireSectionResource("SCORE_VIEW", section.getId());

        return scores.findByClassSectionIdAndAssessmentConfigId(section.getId(), assessment.getId()).stream()
                .filter(score -> score.getStudentProfile() != null
                        && score.getStudentProfile().getOrganization() != null
                        && orgId.equals(score.getStudentProfile().getOrganization().getId())
                        && score.getStudentProfile().getBranch() != null
                        && targetBranchId.equals(score.getStudentProfile().getBranch().getId()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public ScoreResponse create(ScoreCreateRequest request) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();
        ClassSection section = sections.findById(request.classSectionId())
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null
                        && (branchId == null || branchId.equals(s.getBranch().getId())))
                .orElseThrow(() -> notFound("Class section is not in the active tenant and branch"));
        UUID targetBranchId = section.getBranch().getId();
        StudentProfile student = students.findById(request.studentProfileId())
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null && targetBranchId.equals(s.getBranch().getId())
                        && s.getCurrentClassSection() != null
                        && request.classSectionId().equals(s.getCurrentClassSection().getId()))
                .orElseThrow(() -> notFound("Student is not in the active class section"));
        AssessmentConfig assessment = assessments.findById(request.assessmentConfigId())
                .filter(a -> a.getOrganization() != null && orgId.equals(a.getOrganization().getId())
                        && a.getBranch() != null && targetBranchId.equals(a.getBranch().getId()))
                .orElseThrow(() -> notFound("Assessment is not in the active tenant and branch"));
        requireSectionResource("SCORE_CREATE", section.getId());
        if (assessment.getMaxScore() != null && request.scoreEarned().compareTo(assessment.getMaxScore()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Score exceeds assessment maximum");
        }
        if (scores.findByStudentProfileIdAndAssessmentConfigId(student.getId(), assessment.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A score already exists for this assessment");
        }
        StudentScore score = StudentScore.builder().studentProfile(student).assessmentConfig(assessment)
                .classSection(section).scoreEarned(request.scoreEarned())
                .recordedBy(security.getAuthenticatedUserId()).recordedAt(Instant.now())
                .updatedAt(Instant.now()).submitted(false).build();
        return toResponse(scores.save(score));
    }

    @Transactional
    public void delete(UUID scoreId) {
        StudentScore score = findVisible(scoreId, "SCORE_DELETE");
        if (Boolean.TRUE.equals(score.getSubmitted())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Submitted scores cannot be deleted");
        }
        scores.delete(score);
    }

    @Transactional
    public ScoreResponse submit(UUID scoreId) {
        StudentScore score = findVisible(scoreId, "SCORE_SUBMIT");
        score.setSubmitted(true);
        score.setUpdatedAt(Instant.now());
        return toResponse(scores.save(score));
    }

    private StudentScore findVisible(UUID id, String permissionCode) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();
        StudentScore score = scores.findById(id)
                .filter(s -> s.getStudentProfile() != null
                        && s.getStudentProfile().getOrganization() != null
                        && orgId.equals(s.getStudentProfile().getOrganization().getId())
                        && s.getClassSection() != null && s.getClassSection().getBranch() != null
                        && (branchId == null || branchId.equals(s.getClassSection().getBranch().getId()))
                        && s.getAssessmentConfig() != null
                        && s.getAssessmentConfig().getOrganization() != null
                        && orgId.equals(s.getAssessmentConfig().getOrganization().getId())
                        && s.getAssessmentConfig().getBranch() != null
                        && s.getClassSection().getBranch().getId().equals(s.getAssessmentConfig().getBranch().getId()))
                .orElseThrow(() -> notFound("Score not found"));
        requireSectionResource(permissionCode, score.getClassSection().getId());
        return score;
    }

    private void requireSectionResource(String permissionCode, UUID sectionId) {
        UUID userId = security.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        if (userId == null || orgId == null
                || !authorizationService.hasResourceAccess(userId, orgId, BranchContext.getBranchId(),
                permissionCode, ResourceType.CLASS_SECTION, sectionId)) {
            throw notFound("Score not found");
        }
    }
    private UUID requireTenant() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        return id;
    }

    private UUID requireBranch() {
        UUID id = BranchContext.getBranchId();
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch is required");
        return id;
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ScoreResponse toResponse(StudentScore score) {
        return new ScoreResponse(score.getId(), score.getStudentProfile().getId(),
                score.getAssessmentConfig().getId(), score.getClassSection().getId(), score.getScoreEarned(),
                score.getRecordedBy(), Boolean.TRUE.equals(score.getSubmitted()), score.getRecordedAt(), score.getUpdatedAt());
    }

    /**
     * Enters (creates or updates) scores for ONE student across the assessment items of a subject.
     * All-or-nothing: if any item fails validation, nothing is saved.
     */
    @Transactional
    public List<ScoreResponse> upsertForSubject(SubjectScoreEntryRequest request) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();

        ClassSection section = findSectionInTenant(request.classSectionId(), orgId, branchId);
        UUID targetBranchId = section.getBranch().getId();

        StudentProfile student = students.findById(request.studentProfileId())
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null && targetBranchId.equals(s.getBranch().getId())
                        && s.getCurrentClassSection() != null
                        && request.classSectionId().equals(s.getCurrentClassSection().getId()))
                .orElseThrow(() -> notFound("Student is not in the active class section"));

        requireSectionResource("SCORE_CREATE", section.getId());

        List<AssessmentConfig> eligible = resolveEligibleConfigs(section, request.subjectId(), request.termId());

        // Term check is separate from isLocked: score entry is only open while the term is active
        if (eligible.get(0).getTerm().getStatus() != TermStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The academic term is locked. Scores cannot be entered.");
        }

        Map<UUID, AssessmentConfig> eligibleById = new HashMap<>();
        for (AssessmentConfig c : eligible) {
            eligibleById.put(c.getId(), c);
        }

        Set<UUID> seen = new HashSet<>();
        List<StudentScore> toSave = new ArrayList<>();

        for (SubjectScoreEntryRequest.ScoreEntryRequestItem item : request.scores()) {
            if (!seen.add(item.assessmentConfigId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The same assessment appears more than once in the request");
            }

            AssessmentConfig config = eligibleById.get(item.assessmentConfigId());
            if (config == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Assessment is not eligible for score entry. It must be locked and belong to this subject, class and term.");
            }

            if (config.getMaxScore() != null && item.scoreEarned().compareTo(config.getMaxScore()) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Score for " + config.getName() + " exceeds the maximum of " + config.getMaxScore());
            }

            StudentScore existing = scores
                    .findByStudentProfileIdAndAssessmentConfigId(student.getId(), config.getId())
                    .orElse(null);

            if (existing != null) {
                if (Boolean.TRUE.equals(existing.getSubmitted())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "The " + config.getName() + " score is already submitted and cannot be changed");
                }
                existing.setScoreEarned(item.scoreEarned());
                existing.setRecordedBy(security.getAuthenticatedUserId());
                existing.setUpdatedAt(Instant.now());
                toSave.add(existing);
            } else {
                toSave.add(StudentScore.builder()
                        .studentProfile(student)
                        .assessmentConfig(config)
                        .classSection(section)
                        .scoreEarned(item.scoreEarned())
                        .recordedBy(security.getAuthenticatedUserId())
                        .recordedAt(Instant.now())
                        .updatedAt(Instant.now())
                        .submitted(false)
                        .build());
            }
        }

        return scores.saveAll(toSave).stream().map(this::toResponse).collect(Collectors.toList());
    }

    /**
     * Reads persisted scores (drafts and submitted) for every eligible assessment of a subject
     * in a class section. Use it to prefill the manual entry form.
     */
    @Transactional(readOnly = true)
    public List<ScoreResponse> listForSubjectRegister(UUID classSectionId, UUID subjectId, UUID termId) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();

        ClassSection section = findSectionInTenant(classSectionId, orgId, branchId);
        UUID targetBranchId = section.getBranch().getId();

        requireSectionResource("SCORE_VIEW", section.getId());

        List<ScoreResponse> result = new ArrayList<>();
        for (AssessmentConfig config : resolveEligibleConfigs(section, subjectId, termId)) {
            scores.findByClassSectionIdAndAssessmentConfigId(section.getId(), config.getId()).stream()
                    .filter(score -> score.getStudentProfile() != null
                            && score.getStudentProfile().getOrganization() != null
                            && orgId.equals(score.getStudentProfile().getOrganization().getId())
                            && score.getStudentProfile().getBranch() != null
                            && targetBranchId.equals(score.getStudentProfile().getBranch().getId()))
                    .map(this::toResponse)
                    .forEach(result::add);
        }
        return result;
    }

// ---------- private helpers used by the two methods above ----------

    private ClassSection findSectionInTenant(UUID classSectionId, UUID orgId, UUID branchId) {
        return sections.findById(classSectionId)
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null
                        && (branchId == null || branchId.equals(s.getBranch().getId())))
                .orElseThrow(() -> notFound("Class section is not in the active tenant and branch"));
    }

    /** Locked configs of this subject for this section's class (or all classes), ownership-verified. */
    private List<AssessmentConfig> resolveEligibleConfigs(ClassSection section, UUID subjectId, UUID termId) {
        UUID branchId = section.getBranch().getId();

        List<AssessmentConfig> all = assessments.findForSubjectSheet(
                subjectId, termId, branchId, section.getClasses().getId());
        if (all.isEmpty()) {
            throw notFound("No assessment configuration found for this subject, class and term");
        }

        List<AssessmentConfig> locked = all.stream()
                .filter(c -> Boolean.TRUE.equals(c.getIsLocked()))
                .collect(Collectors.toList());
        if (locked.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No confirmed (locked) assessments exist for this subject, class and term");
        }

        for (AssessmentConfig c : locked) {
            String violation = findAssociationViolation(c, section, branchId, subjectId, termId);
            if (violation != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Assessment '" + c.getName() + "' does not belong to the selected " + violation);
            }
        }
        return locked;
    }

    private String findAssociationViolation(AssessmentConfig cfg, ClassSection section,
                                            UUID branchId, UUID subjectId, UUID termId) {
        if (cfg.getOrganizationId() == null || !cfg.getOrganizationId().equals(section.getOrganizationId())) {
            return "organization";
        }
        if (cfg.getBranch() == null || !cfg.getBranch().getId().equals(branchId)) {
            return "branch";
        }
        if (cfg.getSubject() == null || !cfg.getSubject().getId().equals(subjectId)) {
            return "subject";
        }
        if (cfg.getTerm() == null || !cfg.getTerm().getId().equals(termId)) {
            return "term";
        }
        if (cfg.getAcademicSession() == null || section.getAcademicSession() == null
                || !cfg.getAcademicSession().getId().equals(section.getAcademicSession().getId())) {
            return "academic session";
        }
        if (cfg.getClasses() != null && !cfg.getClasses().getId().equals(section.getClasses().getId())) {
            return "class";
        }
        return null;
    }

    /**
     * Enters (creates or updates) scores for MANY students across the assessment items of a subject.
     * All-or-nothing: every student row is validated first and all problems are reported together;
     * if there are any, nothing is saved.
     */
    @Transactional
    public List<ScoreResponse> upsertForSubjectBatch(SubjectClassScoreEntryRequest request) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();

        ClassSection section = findSectionInTenant(request.classSectionId(), orgId, branchId);
        UUID targetBranchId = section.getBranch().getId();

        requireSectionResource("SCORE_CREATE", section.getId());

        List<AssessmentConfig> eligible = resolveEligibleConfigs(section, request.subjectId(), request.termId());

        if (eligible.get(0).getTerm().getStatus() != TermStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The academic term is locked. Scores cannot be entered.");
        }

        Map<UUID, AssessmentConfig> eligibleById = new HashMap<>();
        for (AssessmentConfig c : eligible) {
            eligibleById.put(c.getId(), c);
        }

        // Pre-fetch to avoid N+1: students of this section (tenant + branch scoped)
        Map<UUID, StudentProfile> classStudents = students.findByCurrentClassSectionId(section.getId()).stream()
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId())
                        && s.getBranch() != null && targetBranchId.equals(s.getBranch().getId()))
                .collect(Collectors.toMap(StudentProfile::getId, s -> s, (a, b) -> a));

        // Pre-fetch existing scores per eligible assessment: configId -> (studentId -> score)
        Map<UUID, Map<UUID, StudentScore>> existingByConfig = new HashMap<>();
        for (AssessmentConfig c : eligible) {
            Map<UUID, StudentScore> perConfig = scores
                    .findByClassSectionIdAndAssessmentConfigId(section.getId(), c.getId()).stream()
                    .filter(sc -> sc.getStudentProfile() != null)
                    .collect(Collectors.toMap(sc -> sc.getStudentProfile().getId(), sc -> sc, (a, b) -> a));
            existingByConfig.put(c.getId(), perConfig);
        }

        List<String> errors = new ArrayList<>();
        Set<UUID> seenStudents = new HashSet<>();
        List<StudentScore> toSave = new ArrayList<>();
        UUID recorder = security.getAuthenticatedUserId();

        for (SubjectClassScoreEntryRequest.StudentEntry entry : request.students()) {
            StudentProfile student = classStudents.get(entry.studentProfileId());
            if (student == null) {
                errors.add("Student [" + entry.studentProfileId() + "] is not in the active class section");
                continue;
            }
            String who = student.getAdmissionNumber() != null ? student.getAdmissionNumber() : student.getId().toString();

            if (!seenStudents.add(student.getId())) {
                errors.add(who + ": appears more than once in the request");
                continue;
            }

            Set<UUID> seenConfigs = new HashSet<>();
            List<StudentScore> studentRows = new ArrayList<>();
            boolean rowOk = true;

            for (SubjectScoreEntryRequest.ScoreEntryRequestItem item : entry.scores()) {
                if (!seenConfigs.add(item.assessmentConfigId())) {
                    errors.add(who + ": the same assessment appears more than once");
                    rowOk = false;
                    continue;
                }

                AssessmentConfig config = eligibleById.get(item.assessmentConfigId());
                if (config == null) {
                    errors.add(who + ": assessment [" + item.assessmentConfigId()
                            + "] is not eligible (must be locked and belong to this subject, class and term)");
                    rowOk = false;
                    continue;
                }

                if (config.getMaxScore() != null && item.scoreEarned().compareTo(config.getMaxScore()) > 0) {
                    errors.add(who + " [" + config.getName() + "]: score " + item.scoreEarned()
                            + " exceeds the maximum of " + config.getMaxScore());
                    rowOk = false;
                    continue;
                }

                StudentScore existing = existingByConfig.get(config.getId()).get(student.getId());
                if (existing != null) {
                    if (Boolean.TRUE.equals(existing.getSubmitted())) {
                        errors.add(who + " [" + config.getName() + "]: already submitted and cannot be changed");
                        rowOk = false;
                        continue;
                    }
                    existing.setScoreEarned(item.scoreEarned());
                    existing.setRecordedBy(recorder);
                    existing.setUpdatedAt(Instant.now());
                    studentRows.add(existing);
                } else {
                    studentRows.add(StudentScore.builder()
                            .studentProfile(student)
                            .assessmentConfig(config)
                            .classSection(section)
                            .scoreEarned(item.scoreEarned())
                            .recordedBy(recorder)
                            .recordedAt(Instant.now())
                            .updatedAt(Instant.now())
                            .submitted(false)
                            .build());
                }
            }

            if (rowOk) {
                toSave.addAll(studentRows);
            }
        }

        if (!errors.isEmpty()) {
            // Nothing has been persisted. Because the exception rolls back the transaction, the
            // in-memory updates made to existing score entities above are discarded as well.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Batch rejected, nothing was saved. Problems: " + String.join("; ", errors));
        }

        return scores.saveAll(toSave).stream().map(this::toResponse).collect(Collectors.toList());
    }

    /**
     * Lists the assessments of a subject that can receive scores (locked ones) for a class section,
     * in sequence order, plus whether the term is open and how many assessments are not confirmed yet.
     */
    @Transactional(readOnly = true)
    public SubjectAssessmentsResponse listEligibleAssessments(UUID classSectionId, UUID subjectId, UUID termId) {
        UUID orgId = requireTenant();
        UUID branchId = BranchContext.getBranchId();

        ClassSection section = findSectionInTenant(classSectionId, orgId, branchId);
        requireSectionResource("SCORE_VIEW", section.getId());

        UUID targetBranchId = section.getBranch().getId();

        // Ordered by sequence; includes configs with no class (all classes) and this section's class
        List<AssessmentConfig> belonging = assessments
                .findForSubjectSheet(subjectId, termId, targetBranchId, section.getClasses().getId())
                .stream()
                .filter(c -> findAssociationViolation(c, section, targetBranchId, subjectId, termId) == null)
                .toList();

        List<AssessmentConfig> locked = belonging.stream()
                .filter(c -> Boolean.TRUE.equals(c.getIsLocked()))
                .toList();

        // With no matching configs the term status is unknown, so entry is reported as closed.
        boolean termActive = !belonging.isEmpty()
                && belonging.get(0).getTerm().getStatus() == TermStatus.ACTIVE;

        List<SubjectAssessmentsResponse.AssessmentItemResponse> items = locked.stream()
                .map(c -> new SubjectAssessmentsResponse.AssessmentItemResponse(
                        c.getId(), c.getName(), c.getMaxScore(), c.getWeightPercentage(), c.getSequence()))
                .toList();

        return new SubjectAssessmentsResponse(
                section.getId(), subjectId, termId,
                termActive,
                belonging.size() - locked.size(),
                items);
    }
}
