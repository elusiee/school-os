package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.service.StudentFeeClearanceService;
import com.empuci.school_mgt_system.modules.grading.dto.*;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultGenerateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultStatusUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.TermResultResponse;
import com.empuci.school_mgt_system.modules.grading.entity.*;
import com.empuci.school_mgt_system.modules.grading.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;

import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportCardService {

    private final TermResultRepository termResultRepository;
    private final StudentScoreRepository scoreRepository;
    private final AssessmentConfigRepository configRepository;
    private final GradeScaleRepository gradeScaleRepository;
    private final StudentProfileRepository studentRepository;
    private final com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository attendanceRepository;
    private final com.empuci.school_mgt_system.modules.academic.repository.TermRepository termRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final ClassSectionRepository classSectionRepository;
    private final OrganizationRepository organizationRepository;
    private final InternalNotificationRepository internalNotificationRepository;
    private final NotificationService notificationService;
    private final ParentStudentMappingRepository parentStudentMappingRepository;
    private final UserRepository userRepository;
    private final ResultOverrideLogRepository resultOverrideLogRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final AuditService audit;
    private final PortalUrlBuilder portalUrlBuilder;
    private final PlanEntitlementService planEntitlementService;
    private final ReportCardSignatoryService signatoryService;

    /** Optional: the report-card designer module is a presentation-layer extension, not part of grading. */
    private com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardSnapshotService snapshotService;

    /** Optional setter keeps existing constructor-based unit tests compatible while wiring fee clearance. */
    private StudentFeeClearanceService feeClearanceService;

    @Autowired(required = false)
    public void setSnapshotService(com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @Autowired(required = false)
    public void setFeeClearanceService(StudentFeeClearanceService feeClearanceService) {
        this.feeClearanceService = feeClearanceService;
    }

    private void captureTemplateSnapshot(TermResult result) {
        if (snapshotService != null) snapshotService.capture(result);
    }

    @Transactional
    public void aggregateClassResults(ResultGenerateRequest request) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        planEntitlementService.assertFeatureAllowed(
                orgId, PlanEntitlementService.REPORT_CARD_GENERATION, "report card generation");

        // 1. Load and validate the target class section.
        ClassSection targetSection = classSectionRepository
                .findById(request.classSectionId())
                .filter(section ->
                        section.getOrganization() != null
                                && orgId.equals(section.getOrganization().getId())
                                && section.getBranch() != null
                                && (branchId == null
                                || branchId.equals(section.getBranch().getId())))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Class section not found"
                ));

        UUID targetBranchId = targetSection.getBranch().getId();

        // Keep resource-level authorization.
        requireClassSectionResource(
                "RESULT_GENERATE",
                request.classSectionId()
        );

        // 2. Load students using database-side tenant/branch filtering.
        List<StudentProfile> students =
                studentRepository.findBySectionBranchAndOrganization(
                        request.classSectionId(),
                        targetBranchId,
                        orgId
                );

        if (students.isEmpty()) {
            return;
        }

        List<UUID> studentIds = students.stream()
                .map(StudentProfile::getId)
                .toList();

        // 3. Load configurations once.
        Map<UUID, AssessmentConfig> configMap =
                configRepository.findByBranchId(targetBranchId)
                        .stream()
                        .collect(Collectors.toMap(
                                AssessmentConfig::getId,
                                Function.identity()
                        ));

        // 4. Load all scores once.
        List<StudentScore> allScores =
                scoreRepository.findByStudentProfileIdInAndClassSectionId(
                        studentIds,
                        request.classSectionId()
                );

        Map<UUID, List<StudentScore>> scoresByStudent =
                allScores.stream()
                        .collect(Collectors.groupingBy(
                                score -> score.getStudentProfile().getId()
                        ));

        // 5. Load the term once.
        Term term = termRepository.findById(request.termId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Term not found"
                ));

        if (term.getAcademicSession() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The term has no academic session.");
        }
        scoresByStudent.replaceAll((studentId, scores) -> scores.stream()
                .filter(score -> reportScoreInScope(score, term, orgId, targetBranchId))
                .toList());

        // 6. Load existing results for all students in one query.
        Map<UUID, TermResult> resultsByStudent =
                termResultRepository
                        .findByStudentProfileIdInAndTermId(
                                studentIds,
                                request.termId()
                        )
                        .stream()
                        .collect(Collectors.toMap(
                                result -> result.getStudentProfile().getId(),
                                Function.identity()
                        ));

        if (resultsByStudent.values().stream().anyMatch(r -> r.getStatus() == TermResultStatus.FINALIZED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This class/term contains finalized results. Use an audited correction workflow; generation cannot reset them to draft.");
        }

        // 7. Load grade scales once instead of querying per student.
        List<GradeScale> gradeScales =
                gradeScaleRepository.findByOrganizationId(orgId);

        List<TermResult> resultsToSave = new ArrayList<>();
        Instant generatedAt = Instant.now();

        for (StudentProfile student : students) {
            List<StudentScore> studentScores =
                    scoresByStudent.getOrDefault(
                            student.getId(),
                            Collections.emptyList()
                    );

            if (studentScores.isEmpty()) {
                if (resultsByStudent.containsKey(student.getId())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "An existing draft report has no eligible submitted scores. Resolve the score/configuration state before regenerating this class.");
                }
                continue;
            }

            BigDecimal totalScoreSum = BigDecimal.ZERO;
            Map<UUID, BigDecimal> subjectTotals = new LinkedHashMap<>();

            for (StudentScore score : studentScores) {
                AssessmentConfig scoreConfig =
                        score.getAssessmentConfig() == null
                                ? null
                                : configMap.get(
                                score.getAssessmentConfig().getId()
                        );

                validateReportComponent(score, scoreConfig);
                BigDecimal weightedContribution = ReportCardMath.weightedContribution(
                        score.getScoreEarned(), scoreConfig.getMaxScore(), scoreConfig.getWeightPercentage());
                subjectTotals.merge(scoreConfig.getSubject().getId(), weightedContribution, BigDecimal::add);
            }

            if (subjectTotals.isEmpty()) continue;
            Map<UUID, BigDecimal> roundedSubjects = ReportCardMath.roundSubjectTotals(subjectTotals);
            totalScoreSum = ReportCardMath.total(roundedSubjects.values());
            BigDecimal averageScore = ReportCardMath.average(roundedSubjects.values());

            // Reuse only draft entities; finalized results were rejected before writes.
            TermResult result = resultsByStudent.computeIfAbsent(
                    student.getId(),
                    ignored -> TermResult.builder()
                            .studentProfile(student)
                            .term(term)
                            .classSection(targetSection)
                            .build()
            );

            result.setTotalScore(totalScoreSum);
            result.setAverageScore(averageScore);
            result.setStatus(TermResultStatus.DRAFT);
            result.setGeneratedAt(generatedAt);

            gradeScales.stream()
                    .filter(scale ->
                            averageScore.compareTo(scale.getMinScore()) >= 0
                                    && averageScore.compareTo(scale.getMaxScore()) <= 0)
                    .findFirst()
                    .ifPresent(result::setGradeScale);

            resultsToSave.add(result);
        }

        if (resultsToSave.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No submitted scores on confirmed assessments were found for this class and term. Submit the draft scores first.");
        }

        // 8. Persist results in one service-level batch operation.
        termResultRepository.saveAll(resultsToSave);

        // 9. Recalculate leaderboard positions.
        List<TermResult> rankedResults =
                termResultRepository
                        .findByClassSectionIdAndTermIdOrderByAverageScoreDesc(
                                request.classSectionId(),
                                request.termId()
                        );

        rankedResults.sort(Comparator.comparing(TermResult::getAverageScore,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TermResult::getId));
        List<Integer> ranks = ReportCardMath.competitionRanks(rankedResults.stream()
                .map(TermResult::getAverageScore).toList());
        for (int i = 0; i < rankedResults.size(); i++) rankedResults.get(i).setPosition(ranks.get(i));

        // No save() calls needed here if these results are managed entities
        // loaded inside this transaction. JPA dirty checking persists positions.
    }

    @Transactional(readOnly = true)
    public ReportCardResponse loadReportCard(UUID studentId, UUID termId) {
        return loadReportCardInternal(studentId, termId, true);
    }

    @Transactional(readOnly = true)
    public StudentFeeClearanceResponse checkParentReportCardAccess(UUID studentId, UUID termId) {
        UUID organizationId = TenantContext.getOrganizationId();
        boolean linkedParent = isLinkedParent(studentId);

        StudentProfile student = (linkedParent
                ? studentRepository.findById(studentId)
                : studentRepository.findByIdInActiveBranch(studentId))
                .filter(candidate -> candidate.getOrganization() != null
                        && organizationId != null
                        && organizationId.equals(candidate.getOrganization().getId()))
                .orElseThrow(this::reportCardNotFound);

        Term term = termRepository.findByIdAndOrganizationId(termId, organizationId)
                .orElseThrow(this::reportCardNotFound);

        TermResult result = termResultRepository.findByStudentProfileIdAndTermId(studentId, termId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Report card results have not been compiled for this student and term yet."));

        boolean staffReader = isResultInScope(result, organizationId, BranchContext.getBranchId(), Set.of("RESULT_VIEW"));
        if (linkedParent) {
            verifyResultTenantBranch(result, true);
        } else {
            verifyResultScope(result, "RESULT_VIEW");
        }

        if (staffReader || !linkedParent || feeClearanceService == null) {
            return new StudentFeeClearanceResponse(
                    true,
                    "ALLOWED",
                    null,
                    student.getId(),
                    ((student.getFirstName() != null ? student.getFirstName() : "") + " "
                            + (student.getLastName() != null ? student.getLastName() : "")).trim(),
                    student.getAdmissionNumber(),
                    term.getAcademicSession() != null ? term.getAcademicSession().getId() : null,
                    term.getAcademicSession() != null ? term.getAcademicSession().getName() : null,
                    term.getId(),
                    term.getName(),
                    "PAID",
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    List.of(),
                    List.of(),
                    List.of(),
                    false);
        }

        return feeClearanceService.evaluate(student, term);
    }

    private ReportCardResponse loadReportCardInternal(UUID studentId, UUID termId, boolean enforceParentFeePolicy) {
        UUID organizationId = TenantContext.getOrganizationId();
        boolean linkedParent = isLinkedParent(studentId);

        // 1. Resolve the student inside the caller's tenant before touching result data.
        //    Linked parents are school-wide; staff remain constrained to the active branch.
        StudentProfile student = (linkedParent
                ? studentRepository.findById(studentId)
                : studentRepository.findByIdInActiveBranch(studentId))
                .filter(candidate -> candidate.getOrganization() != null
                        && organizationId != null
                        && organizationId.equals(candidate.getOrganization().getId()))
                .orElseThrow(this::reportCardNotFound);

        // 2. Resolve the academic term inside the caller's tenant.
        Term term = termRepository.findByIdAndOrganizationId(termId, organizationId)
                .orElseThrow(this::reportCardNotFound);

        // 3. A report card exists only after results have been compiled. No compiled result is a
        //    normal state of the data, not a server failure.
        TermResult result = termResultRepository.findByStudentProfileIdAndTermId(studentId, termId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Report card results have not been compiled for this student and term yet."));
        if (linkedParent) {
            verifyResultTenantBranch(result, true);
        } else {
            verifyResultScope(result, "RESULT_VIEW");
        }

        // Parents must satisfy the school's configured fee-clearance policy unless accessing as authorized staff.
        if (enforceParentFeePolicy && linkedParent && feeClearanceService != null) {
            boolean staffReader = isResultInScope(result, organizationId, BranchContext.getBranchId(), Set.of("RESULT_VIEW"));
            if (!staffReader) {
                feeClearanceService.assertParentCanViewReportCard(student, term);
            }
        }

        // 4. Run Real Subject Matrix Aggregation Engine Loops
        // Pulls all raw score component rows earned by this student inside this specific class section arm
        UUID resultBranch = result.getClassSection().getBranch().getId();
        List<StudentScore> rawScores = scoreRepository
                .findByStudentProfileIdAndClassSectionId(student.getId(), result.getClassSection().getId())
                .stream()
                .filter(score -> reportScoreInScope(score, term, organizationId, resultBranch))
                .toList();

        if (rawScores.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No submitted scores on confirmed assessments were found for this report's term and class section.");
        }

        // Group component scores by their parent Subject ID to calculate cumulative totals cleanly
        Map<UUID, List<StudentScore>> scoresBySubject = new HashMap<>();
        for (StudentScore score : rawScores) {
            AssessmentConfig config = score.getAssessmentConfig();
            validateReportComponent(score, config);
            scoresBySubject.computeIfAbsent(config.getSubject().getId(), k -> new ArrayList<>()).add(score);

        }

        List<SubjectResult> subjectResultList = new ArrayList<>();

        // Iterate through each subject to build up the real ScoreLine breakdowns
        for (Map.Entry<UUID, List<StudentScore>> entry : new TreeMap<>(scoresBySubject).entrySet()) {
            UUID subjectId = entry.getKey();
            List<StudentScore> componentScores = new ArrayList<>(entry.getValue());
            componentScores.sort(Comparator.comparing(
                    (StudentScore score) -> score.getAssessmentConfig().getSequence(),
                    Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(score -> score.getAssessmentConfig().getId()));

            // Lookup subject code name metadata catalog details
            String subjectName = componentScores.get(0).getAssessmentConfig().getSubject().getName();
            if (subjectName == null || subjectName.isBlank()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "A scored subject has no name. Update the subject catalog.");
            }

            List<ScoreLine> scoreLines = new ArrayList<>();
            BigDecimal weightedSubjectTotal = BigDecimal.ZERO;

            for (StudentScore sScore : componentScores) {
                AssessmentConfig config = sScore.getAssessmentConfig();

                // Calculate absolute weighted score equivalence: (Earned / Max) * Weight percentage rule
                BigDecimal contribution = ReportCardMath.weightedContribution(
                        sScore.getScoreEarned(), config.getMaxScore(), config.getWeightPercentage());

                weightedSubjectTotal = weightedSubjectTotal.add(contribution);

                scoreLines.add(new ScoreLine(
                        config.getId(),
                        config.getName(),
                        sScore.getScoreEarned(),
                        config.getMaxScore(),
                        config.getWeightPercentage()
                ));
            }

            // Dynamically append your database alpha Grade Label codes (e.g. A1, B3, F9)
            String subjectGradeLabel = "N/A";
            weightedSubjectTotal = weightedSubjectTotal.setScale(2, RoundingMode.HALF_UP);
            Optional<GradeScale> match = gradeScaleRepository.findMatchingGrade(organizationId, weightedSubjectTotal);
            if (match.isPresent()) {
                subjectGradeLabel = match.get().getGradeLabel();
            }

            subjectResultList.add(new SubjectResult(subjectName, scoreLines, weightedSubjectTotal.setScale(2, java.math.RoundingMode.HALF_UP), subjectGradeLabel));
        }

        // 5. Compute Integrated Attendance Analytics Counters
        List<AttendanceRecord> attendanceLogs =
                attendanceRepository.findByStudentProfileIdAndDateBetween(studentId, term.getStartDate(), term.getEndDate());

        long present = attendanceLogs.stream().filter(r -> r.getStatus() == com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus.PRESENT).count();
        long absent = attendanceLogs.stream().filter(r -> r.getStatus() == com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus.ABSENT).count();
        long late = attendanceLogs.stream().filter(r -> r.getStatus() == com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus.LATE).count();
        long excused = attendanceLogs.stream().filter(r -> r.getStatus() == com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus.EXCUSED).count();

        long totalTrackedDays = present + absent + late + excused;
        BigDecimal attendanceRate = BigDecimal.ZERO;

        if (totalTrackedDays > 0) {
            BigDecimal positiveDays = BigDecimal.valueOf(present + late);
            attendanceRate = positiveDays
                    .divide(BigDecimal.valueOf(totalTrackedDays), 4, java.math.RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100))
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        }

        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new RuntimeException("Organization record not found"));

        // 6. Map the complete structural response directly matching every single DDL column field
        ClassSection section = result.getClassSection();
        AcademicSession session = term.getAcademicSession();

        return new ReportCardResponse(
                result.getId(),

                new ReportCardResponse.TermSummary(
                        term.getId(),
                        term.getName()
                ),

                section == null
                        ? null
                        : new ReportCardResponse.ClassSectionSummary(
                        section.getId(),
                        section.getClasses() == null ? null : section.getClasses().getName(),
                        section.getName()
                ),

                session == null
                        ? null
                        : new ReportCardResponse.AcademicSessionSummary(
                        session.getId(),
                        session.getName()
                ),

                new ReportCardResponse.StudentSummary(
                        student.getId(),
                        student.getFirstName(),
                        student.getLastName(),
                        student.getAdmissionNumber(),
                        student.getGender() == null ? null : student.getGender().toString(),
                        student.getDateOfBirth() == null ? null : student.getDateOfBirth().toString()
                ),

                new ReportCardResponse.OrganizationSummary(
                        organization.getId(),
                        organization.getName(),
                        organization.getAddress(),
                        organization.getPhone(),
                        organization.getEmail(),
                        organization.getBrandingConfig()
                ),

                student.getFirstName() + " " + student.getLastName(),
                student.getAdmissionNumber(),

                result.getTotalScore(),
                result.getAverageScore(),
                result.getGpa(),
                result.getGradeScaleId(),
                result.getPosition(),
                result.getStatus(),

                subjectResultList,

                result.getCoscholasticMetadata() != null
                        ? result.getCoscholasticMetadata()
                        : Map.of(),

                result.getPerformanceMetadata() != null
                        ? result.getPerformanceMetadata()
                        : Map.of(),

                section == null || section.getClassTeacher() == null
                        ? null
                        : (
                        section.getClassTeacher().getFirstName() + " "
                                + section.getClassTeacher().getLastName()
                ).trim(),

                result.getTeacherRemark(),
                result.getPrincipalRemark(),

                present,
                absent,
                late,
                excused,
                attendanceRate,
                result.getGeneratedAt(),
                signatoryService.snapshotFor(result)
        );
    }

    @Transactional(readOnly = true)
    public ReportCardResponse loadStaffReportCard(UUID studentId, UUID termId) {
        return loadReportCardInternal(studentId, termId, false);
    }

    @Transactional
    public TermResultResponse updateResultStatus(UUID resultId, ResultStatusUpdateRequest request) {
        TermResult result = ownedResult(resultId, Set.of("RESULT_UPDATE", "RESULT_PUBLISH"));
        TermResultStatus current = result.getStatus() == null ? TermResultStatus.DRAFT : result.getStatus();
        TermResultStatus target = TermResultStatus.valueOf(request.status());
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();

        // Finalizing and any action against a finalized result require result_finalization entitlement.
        boolean finalizing = current == TermResultStatus.DRAFT && target == TermResultStatus.FINALIZED;
        if (finalizing || current == TermResultStatus.FINALIZED) {
            planEntitlementService.assertFeatureAllowed(
                    orgId, PlanEntitlementService.RESULT_FINALIZATION, "result finalization");
        }
        requireValidResultTransition(current, target);

        if (finalizing) {
            if (!isResultInScope(result, orgId, branchId, Set.of("RESULT_PUBLISH"))) {
                throw new org.springframework.security.access.AccessDeniedException("Finalizing results needs permission to publish them.");
            }
        } else if (!isResultInScope(result, orgId, branchId, Set.of("RESULT_UPDATE"))) {
            throw new org.springframework.security.access.AccessDeniedException("Updating draft results needs permission to edit results.");
        }

        // 2. Map remarks strings optionally if edited on screen (blank clears an existing draft remark)
        if (request.teacherRemark() != null) {
            String trimmed = request.teacherRemark().trim();
            result.setTeacherRemark(trimmed.isEmpty() ? null : trimmed);
        }
        if (request.principalRemark() != null) {
            String trimmed = request.principalRemark().trim();
            result.setPrincipalRemark(trimmed.isEmpty() ? null : trimmed);
        }

        // 3. DEFENSIVE METADATA MERGE: Update co-scholastic entries ONLY if filled on screen
        if (request.coscholasticMetadata() != null) {
            log.info("Grading Module: Merging optional co-scholastic behavioral traits for result row: [{}]", resultId);
            result.setCoscholasticMetadata(request.coscholasticMetadata());
        }

        // 4. Update performance stats optionally if additional metrics are calculated
        if (request.performanceMetadata() != null) {
            log.info("Grading Module: Injecting statistical summary analytics for result row: [{}]", resultId);
            result.setPerformanceMetadata(request.performanceMetadata());
        }

        if (finalizing) {
            captureTemplateSnapshot(result);
            signatoryService.captureSnapshot(result);
            result.setStatus(TermResultStatus.FINALIZED);
        }
        TermResult saved = termResultRepository.save(result);
        if (finalizing) {
            audit.record(actor(), "FINALIZE", "TERM_RESULT", saved.getId(), "Term result finalized");
        }
        return toTermResultResponse(saved);
    }

    /**
     * The one rule for result status: DRAFT -> FINALIZED, and nothing else.
     * A finalized result can't be changed or sent back to draft. A correction needs the audited override.
     * Sending DRAFT for a draft result is not a transition at all: it simply saves the remarks that came with it.
     */
    public static void requireValidResultTransition(TermResultStatus current, TermResultStatus target) {
        if (target == null) {
            throw new IllegalArgumentException("A status is required.");
        }
        if (current == TermResultStatus.FINALIZED) {
            throw new ConflictException("Finalized results can't be changed or returned to draft. A correction needs the audited override.");
        }
    }

    private com.empuci.school_mgt_system.modules.identity.entity.User actor() {
        UUID userId = securityHelper.getAuthenticatedUserId();
        return userRepository.findById(userId)
                .filter(u -> TenantContext.getOrganizationId() != null && TenantContext.getOrganizationId().equals(u.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    @Transactional
    public TermResultResponse overrideTermResult(UUID resultId, ResultOverrideRequest request, UUID adminUserId) {
        // 1. Fetch the targeted active report card result row
        TermResult result = ownedResult(resultId, Set.of("RESULT_OVERRIDE"));

        // 2. Write an immutable log tracking trace inside the secure score override logs ledger
        // We capture previous values, new values, who did it, and the mandatory textual reason string
        ResultOverrideLog log = ResultOverrideLog.builder()
                .termResult(result)
                .administrator(userRepository.findById(adminUserId).orElseThrow())
                .previousTotal(result.getTotalScore())
                .newTotal(request.totalScore())
                .reason(request.reason())
                .loggedAt(Instant.now())
                .build();

        resultOverrideLogRepository.save(log);

        // 3. Atomically overwrite the final report card fields with the administrative values
        result.setTotalScore(request.totalScore());
        result.setAverageScore(request.averageScore());
        if (request.position() != null) result.setPosition(request.position());
        if (request.teacherRemark() != null) result.setTeacherRemark(request.teacherRemark());
        if (request.principalRemark() != null) result.setPrincipalRemark(request.principalRemark());
        if (result.getStatus() != TermResultStatus.FINALIZED) {
            captureTemplateSnapshot(result);
            signatoryService.captureSnapshot(result);
        }
        result.setStatus(TermResultStatus.FINALIZED); // Automatically switches status to finalized to cement changes

        return toTermResultResponse(termResultRepository.save(result));
    }

    private static TermResultResponse toTermResultResponse(TermResult result) {
        StudentProfile student = result.getStudentProfile();
        Term term = result.getTerm();
        ClassSection classSection = result.getClassSection();
        GradeScale gradeScale = result.getGradeScale();
        return new TermResultResponse(
                result.getId(),
                result.getTotalScore(),
                result.getAverageScore(),
                result.getPosition(),
                result.getGpa(),
                result.getTeacherRemark(),
                result.getPrincipalRemark(),
                result.getGradeScaleId(),
                gradeScale == null ? null : new TermResultResponse.GradeScaleRef(
                        gradeScale.getId(), gradeScale.getName(), gradeScale.getGradeLabel()),
                result.getStatus(),
                result.getCoscholasticMetadata(),
                result.getPerformanceMetadata(),
                result.getGeneratedAt(),
                student == null ? null : new TermResultResponse.StudentRef(student.getId(), student.getAdmissionNumber()),
                term == null ? null : new TermResultResponse.Ref(term.getId(), term.getName()),
                classSection == null ? null : new TermResultResponse.Ref(classSection.getId(), classSection.getName())
        );
    }

    // Finalizes every generated result in the selected term that is within the caller's branch scope.
    @Transactional
    public void finalizeReportCard(UUID termId) {
        UUID branchId = BranchContext.getBranchId();
        UUID orgId = TenantContext.getOrganizationId();
        planEntitlementService.assertFeatureAllowed(
                orgId, PlanEntitlementService.REPORT_CARD_GENERATION, "report card generation");
        Term selectedTerm = termRepository.findByIdAndOrganizationId(termId, orgId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Term not found"));

        List<TermResult> draftResults = termResultRepository.findByTermIdAndStatus(selectedTerm.getId(), TermResultStatus.DRAFT)
                .stream()
                .filter(result -> result.getStudentProfile() != null
                        && result.getStudentProfile().getOrganization() != null
                        && orgId.equals(result.getStudentProfile().getOrganization().getId())
                        && result.getClassSection() != null
                        && result.getClassSection().getBranch() != null
                        && (branchId == null || branchId.equals(result.getClassSection().getBranch().getId())))
                .toList();

        if (draftResults.isEmpty()) {
            log.info("No draft report cards found for term: {}", termId);
            return;
        }

        // Check every scope before changing any result so a denied class cannot leave a partial term finalization.
        draftResults.stream().map(result -> result.getClassSection().getId()).distinct()
                .forEach(sectionId -> requireClassSectionResource("RESULT_PUBLISH", sectionId));

        // 2. Bulk update status in memory and execute a single high-speed database save batch
        for (TermResult result : draftResults) {
            captureTemplateSnapshot(result);
            signatoryService.captureSnapshot(result);
            result.setStatus(TermResultStatus.FINALIZED);
        }
        termResultRepository.saveAll(draftResults);

        // =========================================================================
        // 💡 OPTIMIZATION BULK LAYER: Fetch metadata collectively to avoid N+1 queries
        // =========================================================================
        List<UUID> studentIds = draftResults.stream().map(r -> r.getStudentProfile().getId()).toList();

        // Batch fetch all profiles and map them by Student ID for O(1) instant in-memory lookups
        Map<UUID, StudentProfile> studentMap = studentRepository.findAllById(studentIds)
                .stream().collect(Collectors.toMap(StudentProfile::getId, Function.identity()));

        // Batch fetch parent mappings for all students in this execution run
        List<ParentStudentMapping> mappings = parentStudentMappingRepository.findByStudentProfileIdIn(studentIds);
        Map<UUID, UUID> studentToParentUserIdMap = mappings.stream()
                .collect(Collectors.toMap(m -> m.getStudentProfile().getId(), m -> m.getParent().getId()));

        // Batch fetch parent user accounts collectively
        List<UUID> parentUserIds = mappings.stream().map(m -> m.getParent().getId()).toList();
        Map<UUID, User> parentUserMap = userRepository.findAllById(parentUserIds)
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));

        // =========================================================================
        // 3. Loop through results to generate individual notifications per parent
        // =========================================================================
        for (TermResult result : draftResults) {
            StudentProfile student = studentMap.get(result.getStudentProfile().getId());
            if (student == null) continue;

            UUID parentUserId = studentToParentUserIdMap.get(student.getId());
            if (parentUserId == null) continue;

            User parentUser = parentUserMap.get(parentUserId);
            if (parentUser == null) continue;

            // Use centralized portal URL builder with tenant slug
            String portalReportCardUrl = portalUrlBuilder.getReportCardUrl(student.getOrganization().getSlug());

            // A. Generate Personal In-app notification for the parent
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("Child Report Result Is Ready")
                    .message("Dear Parent, " + student.getFirstName() + "'s report card has been finalized. Please log in to view the detailed results.")
                    .targetRole(null)
                    .targetUser(parentUser)
                    .isRead(false)
                    .build());

            // B. Assemble variables inside a clean Thymeleaf map grid
            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("academicTermName", selectedTerm.getAcademicSession().getName() + " - " + selectedTerm.getName());

            // 💡 Fixed Empty Parameters: Extracting directly from your entity data properties
            emailVariables.put("termAverage", result.getAverageScore() != null ? result.getAverageScore() : "N/A");
            emailVariables.put("classPosition", result.getPosition() != null ? result.getPosition() : "N/A");
            emailVariables.put("teacherRemark", result.getTeacherRemark() != null ? result.getTeacherRemark() : "No remarks provided.");
            emailVariables.put("portalReportCardUrl", portalReportCardUrl);

            // C. Dispatch email notification to the parent
            try {
                notificationService.sendEmailNotification(new NotificationModel(
                        parentUser.getEmail(),
                        EmailContext.REPORT_CARD_FINALIZED, // 💡 Fix: Updated from incorrect PAYMENT_FAILED value
                        null,
                        emailVariables
                ), null);
            } catch (Exception ex) {
                // Log failure locally so one bad email address doesn't break the whole batch loop run
                log.error("Failed to deliver report email notification for student ID: {}", student.getId(), ex);
            }
        }

    }


    private boolean reportScoreInScope(StudentScore score, Term term, UUID organizationId, UUID branchId) {
        AssessmentConfig config = score.getAssessmentConfig();
        return Boolean.TRUE.equals(score.getSubmitted())
                && config != null && Boolean.TRUE.equals(config.getIsLocked())
                && config.getTerm() != null && term.getId().equals(config.getTerm().getId())
                && term.getAcademicSession() != null && config.getAcademicSession() != null
                && term.getAcademicSession().getId().equals(config.getAcademicSession().getId())
                && config.getOrganization() != null && organizationId.equals(config.getOrganization().getId())
                && config.getBranch() != null && branchId.equals(config.getBranch().getId());
    }

    private void validateReportComponent(StudentScore score, AssessmentConfig config) {
        if (config == null || config.getSubject() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A submitted score has no subject association. StudentScore currently has no independent subject field; repair the subject mapping before compiling report cards.");
        }
        try {
            ReportCardMath.weightedContribution(score.getScoreEarned(), config.getMaxScore(), config.getWeightPercentage());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A submitted score has invalid score/maximum/weight values.", ex);
        }
    }

    private void requireClassSectionResource(String permissionCode, UUID classSectionId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        if (userId == null || orgId == null
                || !authorizationService.hasResourceAccess(userId, orgId, BranchContext.getBranchId(),
                permissionCode, ResourceType.CLASS_SECTION, classSectionId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Class section not found");
        }
    }
    private TermResult ownedResult(UUID resultId, Set<String> permissionCodes) {
        TermResult result = termResultRepository.findById(resultId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Report card target record not found"));
        if (!isResultInScope(result, TenantContext.getOrganizationId(), BranchContext.getBranchId(), permissionCodes)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Report card target record not found");
        }
        return result;
    }

    private void verifyResultScope(TermResult result, String permissionCode) {
        if (!isResultInScope(result, TenantContext.getOrganizationId(), BranchContext.getBranchId(), Set.of(permissionCode))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Report card target record not found");
        }
    }

    private ResponseStatusException reportCardNotFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Report card not found for this student and term.");
    }

    private void verifyResultTenantBranch(TermResult result, boolean allowCrossBranch) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = allowCrossBranch ? null : BranchContext.getBranchId();
        if (result.getStudentProfile() == null || result.getStudentProfile().getOrganization() == null
                || !Objects.equals(orgId, result.getStudentProfile().getOrganization().getId())
                || result.getClassSection() == null || result.getClassSection().getBranch() == null
                || (branchId != null && !Objects.equals(branchId, result.getClassSection().getBranch().getId()))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Report card target record not found");
        }
    }
    private boolean isLinkedParent(UUID studentId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        boolean portalIdentity = securityHelper.hasAuthority("PARENT_PORTAL_VIEW")
                || securityHelper.hasAuthority("PARENT_VIEW");
        UUID organizationId = TenantContext.getOrganizationId();
        return userId != null && organizationId != null && portalIdentity
                && parentStudentMappingRepository
                .findByParentStudentAndOrganization(userId, studentId, organizationId)
                .isPresent();
    }

    private boolean isResultInScope(TermResult result, UUID orgId, UUID branchId, Set<String> permissionCodes) {
        if (result.getStudentProfile() == null || result.getStudentProfile().getOrganization() == null
                || !Objects.equals(orgId, result.getStudentProfile().getOrganization().getId())
                || result.getClassSection() == null || result.getClassSection().getBranch() == null
                || (branchId != null && !Objects.equals(branchId, result.getClassSection().getBranch().getId()))) {
            return false;
        }

        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID classSectionId = result.getClassSection().getId();
        if (userId == null || classSectionId == null) {
            return false;
        }

        return permissionCodes.stream().anyMatch(permissionCode ->
                hasResultStudentAccess(userId, orgId, branchId, permissionCode,
                        result.getStudentProfile().getId())
                        || hasResultSectionAccess(userId, orgId, branchId, permissionCode,
                        classSectionId)
                        || authorizationService.hasAssignmentResourceAccess(userId, orgId, branchId, permissionCode,
                        ResourceType.RESULT, result.getId()));
    }

    private boolean hasResultStudentAccess(UUID userId, UUID organizationId, UUID branchId,
                                           String permissionCode, UUID studentId) {
        if ("RESULT_VIEW".equals(permissionCode)) {
            return authorizationService.hasAssignmentResourceAccess(userId, organizationId, branchId, permissionCode,
                    ResourceType.STUDENT, studentId);
        }
        return authorizationService.hasResourceAccess(userId, organizationId, branchId, permissionCode,
                ResourceType.STUDENT, studentId);
    }

    private boolean hasResultSectionAccess(UUID userId, UUID organizationId, UUID branchId,
                                           String permissionCode, UUID classSectionId) {
        if ("RESULT_VIEW".equals(permissionCode)) {
            return authorizationService.hasResourceAccess(userId, organizationId, branchId, permissionCode,
                    ResourceType.CLASS_SECTION, classSectionId);
        }
        return authorizationService.hasAssignmentResourceAccess(userId, organizationId, branchId, permissionCode,
                ResourceType.CLASS_SECTION, classSectionId);
    }

    /**
     * Recalculates one student's draft result after a score override,
     * then updates positions for the student's class section and term.
     *
     * Must execute in the same transaction as the score override.
     */
    @Transactional
    public void recalculateStudentResult(UUID studentId, UUID termId) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID activeBranchId = BranchContext.getBranchId();

        // Find the student's existing result for this term.
        TermResult result = termResultRepository
                .findByStudentProfileIdAndTermId(studentId, termId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Generate the student's draft result before recalculating it."
                ));

        // Protect finalized results from ordinary score overrides.
        if (result.getStatus() == TermResultStatus.FINALIZED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This result is finalized. Use the authorized result correction workflow."
            );
        }

        // Validate the result's organization and branch.
        ClassSection section = result.getClassSection();

        if (section == null
                || section.getOrganization() == null
                || !organizationId.equals(section.getOrganization().getId())
                || section.getBranch() == null
                || (activeBranchId != null
                && !activeBranchId.equals(section.getBranch().getId()))) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Student result not found in the active organization or branch."
            );
        }

        Term term = termRepository.findById(termId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Term not found."
                ));

        if (term.getAcademicSession() == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The term has no academic session."
            );
        }

        UUID branchId = section.getBranch().getId();

        // Load the student's scores for this class section.
        List<StudentScore> eligibleScores = scoreRepository
                .findByStudentProfileIdAndClassSectionId(
                        studentId,
                        section.getId()
                )
                .stream()
                .filter(score -> reportScoreInScope(
                        score, term, organizationId, branchId
                ))
                .toList();

        if (eligibleScores.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No submitted scores on confirmed assessments were found."
            );
        }

        // Calculate weighted totals per subject.
        Map<UUID, BigDecimal> subjectTotals = new LinkedHashMap<>();

        for (StudentScore score : eligibleScores) {
            AssessmentConfig config = score.getAssessmentConfig();

            validateReportComponent(score, config);

            BigDecimal contribution = ReportCardMath.weightedContribution(
                    score.getScoreEarned(),
                    config.getMaxScore(),
                    config.getWeightPercentage()
            );

            subjectTotals.merge(
                    config.getSubject().getId(),
                    contribution,
                    BigDecimal::add
            );
        }

        if (subjectTotals.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No eligible subject scores were found."
            );
        }

        Map<UUID, BigDecimal> roundedSubjects =
                ReportCardMath.roundSubjectTotals(subjectTotals);

        BigDecimal totalScore = ReportCardMath.total(
                roundedSubjects.values()
        );

        BigDecimal averageScore = ReportCardMath.average(
                roundedSubjects.values()
        );

        // Update the student's existing draft result.
        result.setTotalScore(totalScore);
        result.setAverageScore(averageScore);
        result.setGeneratedAt(Instant.now());

        List<GradeScale> gradeScales =
                gradeScaleRepository.findByOrganizationId(organizationId);

        gradeScales.stream()
                .filter(scale ->
                        averageScore.compareTo(scale.getMinScore()) >= 0
                                && averageScore.compareTo(scale.getMaxScore()) <= 0
                )
                .findFirst()
                .ifPresentOrElse(
                        result::setGradeScale,
                        () -> {
                            throw new ResponseStatusException(
                                    HttpStatus.CONFLICT,
                                    "No grade scale matches the recalculated average."
                            );
                        }
                );

        termResultRepository.save(result);

        // The student's average may have changed, so recalculate
        // positions for every result in this class section and term.
        recalculateClassPositions(section.getId(), termId);
    }


    /**
     * Recalculates competition rankings for a class section and term.
     *
     * Example: 90, 90, 80 -> positions 1, 1, 3.
     * Does not change students' scores, averages, grades, or statuses.
     */
    @Transactional
    public void recalculateClassPositions(
            UUID classSectionId,
            UUID termId
    ) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID activeBranchId = BranchContext.getBranchId();

        ClassSection section = classSectionRepository
                .findById(classSectionId)
                .filter(candidate ->
                        candidate.getOrganization() != null
                                && organizationId.equals(
                                candidate.getOrganization().getId()
                        )
                                && candidate.getBranch() != null
                                && (activeBranchId == null
                                || activeBranchId.equals(
                                candidate.getBranch().getId()
                        ))
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Class section not found."
                ));

        List<TermResult> rankedResults = termResultRepository
                .findByClassSectionIdAndTermIdOrderByAverageScoreDesc(
                        section.getId(),
                        termId
                );

        // Keep the ordering deterministic when averages are equal.
        rankedResults.sort(
                Comparator.comparing(
                        TermResult::getAverageScore,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ).thenComparing(TermResult::getId)
        );

        List<Integer> positions = ReportCardMath.competitionRanks(
                rankedResults.stream()
                        .map(TermResult::getAverageScore)
                        .toList()
        );

        for (int i = 0; i < rankedResults.size(); i++) {
            rankedResults.get(i).setPosition(positions.get(i));
        }

        // Persist every changed position.
        termResultRepository.saveAll(rankedResults);
    }

}
