package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.grading.dto.*;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigCreateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentSearchCriteria;
import com.empuci.school_mgt_system.modules.grading.dto.request.ScoreOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.AssessmentConfigResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.StudentScoreResponse;
import com.empuci.school_mgt_system.modules.grading.entity.*;
import com.empuci.school_mgt_system.modules.grading.repository.*;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.security.BranchContext;

import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.CTSheetProtection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// ===== Extra imports needed =====
 import org.apache.poi.ss.usermodel.*;
 import org.apache.poi.ss.util.CellRangeAddressList;
 import org.apache.poi.xssf.usermodel.XSSFWorkbook;

 import java.io.ByteArrayOutputStream;
 import java.util.*;
 import java.util.stream.Collectors;

// ===== Extra imports needed =====
 import com.empuci.school_mgt_system.modules.academic.entity.Subject;
 import com.empuci.school_mgt_system.modules.grading.dto.ConfigureWeightsResult;
 import org.springframework.http.HttpStatus;
 import org.springframework.web.server.ResponseStatusException;
 import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class GradingService {

    private final AssessmentConfigRepository configRepository;
    private final StudentScoreRepository scoreRepository;
    private final ScoreOverrideLogRepository overrideLogRepository;
    private final TermRepository termRepository;
    private final StudentProfileRepository studentRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final ClassSectionRepository classSectionRepository;
    private final ClassesRepository classesRepository;
    private final SubjectRepository subjectRepository;
    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final SecurityContextHelper securityHelper;
    private final AuthorizationService authorizationService;
    private final ReportCardService reportCardService;

    private static final String SUBJECT_META_SHEET = "_meta";
    private static final String SUBJECT_GRADING_SHEET = "Grading Sheet";
    private static final int FIRST_SCORE_COL = 4;

    @Transactional(readOnly = true)
    public List<AssessmentConfigResponse> listAssessments(UUID activeBranchId, UUID classId, UUID subjectId, UUID academicSessionId, UUID termId) {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        return configRepository.findByBranchIdAndClassIdAndSubjectIdAndAcademicSessionIdAndTermIdAndIsLockedFalse(branchId, classId, subjectId, academicSessionId, termId)
                .stream()
                .filter(config -> hasCatalogAccess("ASSESSMENT_VIEW", ResourceType.ASSESSMENT_CONFIG, config.getId()))
                .map(this::toAssessmentConfigResponse)
                .toList();
    }

    @Transactional
    public ConfigureWeightsResult configureWeights(UUID activeBranchId, AssessmentConfigCreateRequest request) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        if (!authorizationService.getAccessibleResourceIds(securityHelper.getAuthenticatedUserId(), orgId,
                branchId, "ASSESSMENT_CONFIG_MANAGE", ResourceType.ASSESSMENT_CONFIG).unrestricted()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Creating assessment configurations requires unrestricted scope");
        }

        AcademicSession currentSession = academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("No active academic session found for the branch"));

        // 1. Subjects: single and/or many, de-duplicated, order kept
        Set<UUID> subjectIds = new LinkedHashSet<>();
        if (request.subjectId() != null) {
            subjectIds.add(request.subjectId());
        }
        if (request.subjectIds() != null) {
            request.subjectIds().stream().filter(Objects::nonNull).forEach(subjectIds::add);
        }
        if (subjectIds.isEmpty()) {
            throw new IllegalArgumentException("Select at least one subject. Assessment setups are created per subject.");
        }

        // 2. Items: positive values, unique sequence and name, weights sum to 100
        List<AssessmentItem> items = request.items();
        Set<Integer> sequences = new HashSet<>();
        Set<String> names = new HashSet<>();
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (AssessmentItem item : items) {
            if (item.weightPercentage().signum() <= 0 || item.maxScore().signum() <= 0) {
                throw new IllegalArgumentException("Weight percentage and max score must be greater than zero for '" + item.name() + "'");
            }
            if (!sequences.add(item.sequence())) {
                throw new IllegalArgumentException("Each assessment needs a unique sequence number. Duplicate: " + item.sequence());
            }
            if (!names.add(item.name().trim().toLowerCase())) {
                throw new IllegalArgumentException("Each assessment needs a unique name. Duplicate: " + item.name().trim());
            }
            totalWeight = totalWeight.add(item.weightPercentage());
        }
        if (totalWeight.compareTo(new BigDecimal("100.00")) != 0) {
            throw new IllegalArgumentException("Validation Failure: Total weight percentage across grading items must sum to exactly 100.00%");
        }

        // 3. Term, class and subjects must exist and be available
        var term = termRepository.findByIdAndOrganizationId(request.termId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Term not found"));
        if (term.getAcademicSession() == null
                || !currentSession.getId().equals(term.getAcademicSession().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Term must belong to the current academic session");
        }
        var classLevel = classesRepository.findByIdAndOrganizationId(request.classId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Class not found"));
        var branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));

        Map<UUID, Subject> subjects = subjectRepository.findAllById(subjectIds).stream()
                .filter(s -> s.getOrganization() != null && orgId.equals(s.getOrganization().getId()))
                .collect(Collectors.toMap(Subject::getId, s -> s));

        List<UUID> missing = subjectIds.stream().filter(id -> !subjects.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject(s) not found: " + missing);
        }
        List<String> inactive = subjects.values().stream()
                .filter(s -> Boolean.FALSE.equals(s.getIsActive()))
                .map(Subject::getName)
                .toList();
        if (!inactive.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Subject(s) are inactive: " + String.join(", ", inactive));
        }

        var organization = organizationRepository.findById(orgId).orElseThrow();
        // 4. Plan: create or update per subject, collecting every problem before saving anything
        List<String> conflicts = new ArrayList<>();
        List<AssessmentConfig> toSave = new ArrayList<>();
        List<AssessmentConfig> result = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0;

        for (UUID subjectId : subjectIds) {
            Subject subject = subjects.get(subjectId);

            List<AssessmentConfig> existing = configRepository.findByBranchIdAndTermIdAndClassIdAndSubjectId(
                    branchId, term.getId(), classLevel.getId(), subjectId);

            Map<Integer, AssessmentConfig> bySequence = new HashMap<>();
            for (AssessmentConfig e : existing) {
                if (bySequence.putIfAbsent(e.getSequence(), e) != null) {
                    conflicts.add(subject.getName() + ": existing assessments share sequence " + e.getSequence() + ". Fix the data first.");
                }
                if (!sequences.contains(e.getSequence())) {
                    conflicts.add(subject.getName() + ": existing assessment '" + e.getName() + "' (sequence "
                            + e.getSequence() + ") is not in the request. Include it, or remove it first, so weights stay at 100%.");
                }
            }

            for (AssessmentItem item : items) {
                String itemName = item.name().trim();
                AssessmentConfig current = bySequence.get(item.sequence());

                if (current == null) {
                    AssessmentConfig config = AssessmentConfig.builder()
                            .organization(organization)
                            .branch(branch)
                            .academicSession(currentSession)
                            .term(term)
                            .classes(classLevel)
                            .subject(subject)
                            .name(itemName)
                            .weightPercentage(item.weightPercentage())
                            .maxScore(item.maxScore())
                            .sequence(item.sequence())
                            .isLocked(false)
                            .build();
                    toSave.add(config);
                    result.add(config);
                    created++;
                    continue;
                }

                boolean same = current.getName().equals(itemName)
                        && current.getWeightPercentage().compareTo(item.weightPercentage()) == 0
                        && current.getMaxScore().compareTo(item.maxScore()) == 0;
                if (same) {
                    result.add(current);
                    unchanged++;
                    continue;
                }

                if (Boolean.TRUE.equals(current.getIsLocked())) {
                    conflicts.add(subject.getName() + " / " + current.getName()
                            + ": this assessment is locked, so its definition cannot change. Unlock it first.");
                    continue;
                }

                current.setName(itemName);
                current.setWeightPercentage(item.weightPercentage());
                current.setMaxScore(item.maxScore());
                toSave.add(current);
                result.add(current);
                updated++;
            }
        }

        if (!conflicts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing was saved. " + String.join("; ", conflicts));
        }

        configRepository.saveAll(toSave);
        return new ConfigureWeightsResult(
                result.stream().map(this::toAssessmentConfigResponse).toList(),
                created,
                updated,
                unchanged
        );
    }

    /**
     * Generates an Excel template for the specified class section and grading configuration.
     *
     * @param classSectionId The ID of the class section for which to generate the template.
     * @param configId The ID of the grading configuration to use.
     * @return A byte array containing the generated Excel file.
     * @throws IOException If an error occurs while generating the Excel file.
     * @throws RuntimeException If the specified grading configuration is not found.
     * @throws java.io.IOException If an error occurs while generating the Excel file.
     * Generates a protected XSSFWorkbook scoresheet template embedded with an explicit,
     * pre-filled, and system-locked Class Section column, as well as native cell-level data
     * validations to cap grades to the configuration threshold.
     */
    public byte[] generateExcelTemplate(UUID activeBranchId, UUID classSectionId, UUID configId) throws java.io.IOException {
        UUID branchId = activeBranchId != null ? activeBranchId : com.empuci.school_mgt_system.security.BranchContext.getBranchId();

        log.info("Grading Module: Compiling Excel template for Branch: [{}], ClassSection: [{}], Config: [{}]",
                branchId, classSectionId, configId);

        // 1. Fetch the classroom section arm to extract its structural display name
        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));
        requireResourceAccess("SCORE_UPLOAD", ResourceType.CLASS_SECTION, section.getId());

        // 2. Fetch the exact grading configuration rule to extract the score upper boundary
        com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig config = configRepository.findById(configId)
                .orElseThrow(() -> new RuntimeException("Assessment configuration rule missing"));
        // Section access plus the association check below is the authority here.
        // ASSESSMENT_CONFIG scopes are for catalog administration, not score entry.

        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            throw new IllegalStateException("Assessment '" + config.getName() + "' is not confirmed (locked). Scores can only be entered against locked assessments.");
        }
        String violation = findAssociationViolation(config, section, branchId,
                config.getSubject() != null ? config.getSubject().getId() : null,
                config.getTerm().getId());
        if (violation != null) {
            throw new IllegalStateException("Assessment '" + config.getName() + "' does not belong to the selected " + violation + ".");
        }

        java.math.BigDecimal maxAllowedScore = config.getMaxScore() != null ? config.getMaxScore() : java.math.BigDecimal.valueOf(100);

        // 3. Fetch students enrolled in this specific classroom arm section
        java.util.List<StudentProfile> students =
                studentRepository.findByBranchIdAndCurrentClassSectionId(branchId, classSectionId, org.springframework.data.domain.Pageable.unpaged())
                        .getContent();

        try (org.apache.poi.ss.usermodel.Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("Grading Sheet");

            // Define styles
            org.apache.poi.ss.usermodel.CellStyle lockedStyle = workbook.createCellStyle();
            lockedStyle.setLocked(true);

            org.apache.poi.ss.usermodel.CellStyle unlockedStyle = workbook.createCellStyle();
            unlockedStyle.setLocked(false); // Allows cell entry when sheet protection is active

            // Build Header Row (Adding dedicated Class Arm column)
            org.apache.poi.ss.usermodel.Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Student ID (System Locked)");
            headerRow.createCell(1).setCellValue("Admission Number");
            headerRow.createCell(2).setCellValue("Student Full Name");
            headerRow.createCell(3).setCellValue("Class Arm"); // ◄--- 🎯 DEDICATED COLUMN
            headerRow.createCell(4).setCellValue("Score Earned (Max: " + maxAllowedScore + ")");

            // Lock columns 0 to 3, unlock column 4
            for (int i = 0; i <= 3; i++) {
                headerRow.getCell(i).setCellStyle(lockedStyle);
            }
            headerRow.getCell(4).setCellStyle(unlockedStyle);

            int rowIdx = 1;
            for (StudentProfile student : students) {
                if (student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
                    continue;
                }

                org.apache.poi.ss.usermodel.Row row = sheet.createRow(rowIdx++);

                // System metadata tracking cells (locked)
                org.apache.poi.ss.usermodel.Cell idCell = row.createCell(0);
                idCell.setCellValue(student.getId().toString());
                idCell.setCellStyle(lockedStyle);

                org.apache.poi.ss.usermodel.Cell admissionCell = row.createCell(1);
                admissionCell.setCellValue(student.getAdmissionNumber());
                admissionCell.setCellStyle(lockedStyle);

                org.apache.poi.ss.usermodel.Cell nameCell = row.createCell(2);
                nameCell.setCellValue(student.getFirstName() + " " + student.getLastName());
                nameCell.setCellStyle(lockedStyle);

                // 🎯 PRE-FILLED & LOCKED CLASS ARM VALUE CELL
                org.apache.poi.ss.usermodel.Cell armCell = row.createCell(3);
                armCell.setCellValue(section.getName());
                armCell.setCellStyle(lockedStyle);

                // Input grade field cell (Explicitly Unlocked, shifted to column 4)
                org.apache.poi.ss.usermodel.Cell scoreCell = row.createCell(4);
                scoreCell.setCellValue("");
                scoreCell.setCellStyle(unlockedStyle);
            }

            // =====================================================================
            // 🎯 NATIVE EXCEL CELL DATA VALIDATION & SCORE CAPPING (Shifted to Column 4)
            // =====================================================================
            if (rowIdx > 1) {
                // Apply data boundary checks onto Column Index 4 (from row index 1 to the final student row)
                DataValidation dataValidation = getDataValidation(rowIdx, sheet, maxAllowedScore);

                // Configure Excel warning popup dialog prompts
                dataValidation.setErrorStyle(org.apache.poi.ss.usermodel.DataValidation.ErrorStyle.STOP);
                dataValidation.createErrorBox(
                        "Invalid Score Value",
                        "Data Entry Rejected: Input score cannot be negative or exceed the maximum allowed cap threshold of " + maxAllowedScore + " marks for " + section.getName() + "."
                );

                dataValidation.createPromptBox(
                        "Grade Entry Range",
                        "Please input a valid score between 0.0 and " + maxAllowedScore + " for " + section.getName()
                );

                dataValidation.setShowErrorBox(true);
                dataValidation.setShowPromptBox(true);

                sheet.addValidationData(dataValidation);
            }

            // =====================================================================
            // 🛡️ HARDENED SECURITY PROTECTION GATES (WITH COLUMNS RESIZING ENABLED)
            // =====================================================================
            CTSheetProtection sheetProtection = getSheetProtection((XSSFSheet) sheet);

            if (sheetProtection != null) {
                // Explicitly flip the formatting lock switches to FALSE to keep resizing functional!
                sheetProtection.setFormatColumns(false); // 🔓 UNLOCKS: Manual column resizing capability
                sheetProtection.setFormatRows(false);    // 🔓 UNLOCKS: Manual row resizing capability
            }


            // Optimize column grid layout widths
            sheet.autoSizeColumn(0);
            sheet.autoSizeColumn(1);
            sheet.autoSizeColumn(2);
            sheet.autoSizeColumn(3);
            sheet.autoSizeColumn(4);

            java.io.ByteArrayOutputStream outputStream = new java.io.ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    private static CTSheetProtection getSheetProtection(XSSFSheet sheet) {
        // 1. Initialize the standard baseline secure password hashing protection latch
        sheet.protectSheet("securePassword");

        // 2. 🎯 THE CRITICAL PLUG: Drill straight down into the low-level OpenXML schema sheet parameters
        return sheet.getCTWorksheet().getSheetProtection();
    }

    private static DataValidation getDataValidation(int rowIdx, Sheet sheet, BigDecimal maxAllowedScore) {
        org.apache.poi.ss.util.CellRangeAddressList scoreColumnRange =
                new org.apache.poi.ss.util.CellRangeAddressList(1, rowIdx - 1, 4, 4);

        DataValidationHelper validationHelper = sheet.getDataValidationHelper();

        // Enforce a strict numeric fractional constraint between 0.0 and your dynamic maxScore
        DataValidationConstraint scoreLimitConstraint =
                validationHelper.createDecimalConstraint(
                        DataValidationConstraint.OperatorType.BETWEEN,
                        "0.0",
                        maxAllowedScore.toString()
                );

        return validationHelper.createValidation(scoreLimitConstraint, scoreColumnRange);
    }


    // --- BULK EXCEL TEMPLATE UPLOAD PARSER (WITH UPSERT LOGIC) ---
    /**
     * Highly optimized, secure bulk student grade sheet upload engine.
     * Enforces explicit branch data containment and atomic per-row error tracking.
     */
    @Transactional
    public String uploadBulkScores(UUID activeBranchId, UUID classSectionId, UUID configId, MultipartFile file, UUID teacherUserId) throws IOException {

        // 🎯 FIX 1: Swapped out performance-heavy BigDecimal counters for light primitive integers
        int successfulUploads = 0;
        int failedUploads = 0;
        StringBuilder errorLogReport = new StringBuilder();

        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        requireResourceAccess("SCORE_UPLOAD", ResourceType.CLASS_SECTION, classSectionId);

        AssessmentConfig config = configRepository.findById(configId)
                .orElseThrow(() -> new RuntimeException("Assessment configuration rule missing"));

        ClassSection section = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));

        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            throw new IllegalStateException("Assessment '" + config.getName() + "' is not confirmed (locked). Scores cannot be uploaded against it.");
        }
        String violation = findAssociationViolation(config, section, branchId,
                config.getSubject() != null ? config.getSubject().getId() : null,
                config.getTerm().getId());
        if (violation != null) {
            throw new IllegalStateException("Assessment '" + config.getName() + "' does not belong to the selected " + violation + ".");
        }

        // Rule Barrier: Block updates if the term is locked
        Term term = termRepository.findById(config.getTerm().getId())
                .orElseThrow(() -> new RuntimeException("Target terminal calendar framework missing"));
        if (term.getStatus() != TermStatus.ACTIVE) {
            throw new IllegalStateException("Security Block: The academic term is locked. Scores cannot be uploaded by staff members.");
        }

        // 🎯 FIX 2: PERFORMANCE BOOST - Pre-fetch data blocks into memory to solve N+1 database queries
        java.util.List<StudentProfile> classStudents = studentRepository.findByCurrentClassSectionId(classSectionId);
        java.util.Map<UUID, StudentProfile> studentMemoryMap = classStudents.stream()
                .collect(java.util.stream.Collectors.toMap(StudentProfile::getId, student -> student));

        java.util.List<StudentScore> existingScores = scoreRepository.findByClassSectionIdAndAssessmentConfigId(classSectionId, configId);
        java.util.Map<UUID, StudentScore> scoreMemoryMap = existingScores.stream()
                .collect(java.util.stream.Collectors.toMap(score -> score.getStudentProfile().getId(), score -> score));

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

            for (int i = 1; i <= lastRowNum; i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                // Secure ID Cell Extraction
                Cell idCell = row.getCell(0);
                if (idCell == null || idCell.getCellType() == CellType.BLANK) {
                    continue;
                }

                String studentIdStr = "";
                if (idCell.getCellType() == CellType.STRING) {
                    studentIdStr = idCell.getStringCellValue().trim();
                } else if (idCell.getCellType() == CellType.NUMERIC) {
                    studentIdStr = String.valueOf((long) idCell.getNumericCellValue()).trim();
                }

                if (studentIdStr.isEmpty()) continue;

                // Secure Score Cell Extraction (Column Index 4)
                Cell scoreCell = row.getCell(4);
                if (scoreCell == null || scoreCell.getCellType() == CellType.BLANK) {
                    errorLogReport.append(String.format("Row %d: Skipped because the score cell is completely blank.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                UUID studentId;
                try {
                    studentId = UUID.fromString(studentIdStr);
                } catch (IllegalArgumentException e) {
                    errorLogReport.append(String.format("Row %d: Malformed row parameter. Student ID is not a valid UUID format.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                // 🎯 FIX 3: Dynamic in-memory multi-branch isolation check (No SQL queries emitted inside loop)
                StudentProfile student = studentMemoryMap.get(studentId);
                if (student == null) {
                    errorLogReport.append(String.format("Row %d: Student ID [%s] does not exist inside this designated class section context.\n", i + 1, studentIdStr));
                    failedUploads++;
                    continue;
                }

                if (student.getBranch() == null || !student.getBranch().getId().equals(branchId)) {
                    errorLogReport.append(String.format("Row %d: Access Denied. Student belongs to a different campus branch floor context.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                // Parse Numerical Values Safeguards
                BigDecimal scoreEarned;
                if (scoreCell.getCellType() == CellType.NUMERIC) {
                    scoreEarned = BigDecimal.valueOf(scoreCell.getNumericCellValue());
                } else if (scoreCell.getCellType() == CellType.STRING) {
                    try {
                        scoreEarned = new BigDecimal(scoreCell.getStringCellValue().trim());
                    } catch (NumberFormatException e) {
                        // 🎯 FIX 4: Properly capture number formatting failures instead of failing silently
                        errorLogReport.append(String.format("Row %d: Invalid decimal or text formatting found inside score column cell.\n", i + 1));
                        failedUploads++;
                        continue;
                    }
                } else {
                    errorLogReport.append(String.format("Row %d: Unsupported cell format type. Use clear standard text or numeric fields.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                // 🎯 FIX 5: TRAP UPPER BOUND OVERFLOWS WITHOUT DESTROYING THE ENTIRE TRANSACTION BATCH
                if (scoreEarned.compareTo(config.getMaxScore()) > 0) {
                    errorLogReport.append(String.format("Row %d: Data Violation. Input score [%s] exceeds maximum allowed cap of [%s].\n",
                            i + 1, scoreEarned, config.getMaxScore()));
                    failedUploads++;
                    continue;
                }

                // 🎯 FIX 6: In-memory upsert optimization rules (0 database select cost penalty)
                StudentScore studentScore = scoreMemoryMap.get(studentId);
                if (studentScore == null) {
                    studentScore = StudentScore.builder()
                            .studentProfile(student)
                            .assessmentConfig(config)
                            .classSection(classSectionRepository.findById(classSectionId).orElseThrow())
                            .recordedAt(Instant.now())
                            .build();
                }

                studentScore.setScoreEarned(scoreEarned);
                studentScore.setRecordedBy(teacherUserId);
                studentScore.setUpdatedAt(Instant.now());

                scoreRepository.save(studentScore);
                successfulUploads++;
            }
        }

        // 7. Compile the consolidated processing report summary
        String finalSummaryResult = String.format("Bulk Upload Summary: Successfully processed [%d] out of [%d] records, with [%d] failures.",
                successfulUploads, (successfulUploads + failedUploads), failedUploads);

        if (failedUploads > 0) {
            finalSummaryResult += "\n\nDetailed Rejection Reports:\n" + errorLogReport;
        }

        return finalSummaryResult;
    }



    /**
     * Executes an administrative academic score override pass.
     * Functions as a dynamic upsert, automatically validating maximum bounds
     * and writing comprehensive tracking metrics to the audit log streams.
     */
    @Transactional
    public StudentScoreResponse overrideStudentScore(
            UUID activeBranchId,
            UUID studentProfileId,
            UUID assessmentConfigId,
            ScoreOverrideRequest request,
            UUID adminUserId) {

        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();

        // 1. Fetch the student profile and verify data isolation bounds
        StudentProfile student = studentRepository.findById(studentProfileId)
                .orElseThrow(() -> new RuntimeException("Target student profile missing"));
        if (student.getCurrentClassSection() != null) {
            requireResourceAccess("SCORE_UPDATE", ResourceType.CLASS_SECTION, student.getCurrentClassSection().getId());
        } else {
            // No current section means no resource to verify: fail closed for scoped callers.
            UUID userId = securityHelper.getAuthenticatedUserId();
            UUID orgId = TenantContext.getOrganizationId();
            boolean orgWide = userId != null && orgId != null && authorizationService.hasOrganizationPermission(
                    userId, orgId, branchId, "SCORE_UPDATE");
            boolean unrestricted = userId != null && orgId != null && authorizationService
                    .getAccessibleResourceIds(userId, orgId, branchId, "SCORE_UPDATE", ResourceType.CLASS_SECTION)
                    .unrestricted();
            if (!orgWide && !unrestricted) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Grading resource not found");
            }
        }

        if (student.getBranch() == null || !student.getBranch().getId().equals(branchId)) {
            log.error("Security Alert: User [{}] attempted cross-branch grade injection for Student: [{}]", adminUserId, studentProfileId);
            throw new RuntimeException("Access Denied: Student profile does not belong to the active branch campus boundary.");
        }

        // 2. Fetch the target assessment config to enforce strict upper boundary caps
        AssessmentConfig config = configRepository.findById(assessmentConfigId)
                .orElseThrow(() -> new RuntimeException("Target assessment configuration rule missing"));
        requireResourceAccess("SCORE_UPDATE", ResourceType.ASSESSMENT_CONFIG, config.getId());

        if (request.newScore().compareTo(config.getMaxScore()) > 0) {
            throw new IllegalArgumentException("Data Violation: Input override score " + request.newScore() +
                    " exceeds the configured maximum allowed ceiling of " + config.getMaxScore() + " marks.");
        }

        // 3. 🔄 THE TRUE UPSERT CORE: Find the existing scorecard or build a brand-new instance
        java.math.BigDecimal previousScoreValue = java.math.BigDecimal.ZERO;
        boolean isNewInsertion = false;

        StudentScore score = scoreRepository.findByStudentProfileIdAndAssessmentConfigId(studentProfileId, assessmentConfigId)
                .orElse(null);

        if (score == null) {
            isNewInsertion = true;
            score = StudentScore.builder()
                    .studentProfile(student)
                    .assessmentConfig(config)
                    .classSection(student.getCurrentClassSection())
                    .recordedAt(Instant.now())
                    .build();
        } else {
            previousScoreValue = score.getScoreEarned();
        }

        // Save the modified values context out to PostgreSQL
        score.setScoreEarned(request.newScore());
        score.setUpdatedAt(Instant.now());
        StudentScore savedScore = scoreRepository.saveAndFlush(score);

        // 4. Save trace records into your secure historical override audit log table safely
        ScoreOverrideLog overrideLog = ScoreOverrideLog.builder()
                .studentScore(savedScore)
                .administrator(userRepository.findById(adminUserId).orElseThrow())
                .previousScore(previousScoreValue)
                .newScore(request.newScore())
                .reason(request.reason())
                .loggedAt(Instant.now())
                .build();

        overrideLogRepository.save(overrideLog);
        log.info("Grading Core: Audit log written. Successfully processed grade adjustment for Student: [{}] on Assessment: [{}]",
                studentProfileId, assessmentConfigId);

        // 5. TODO: Cascade-trigger your background service method here to automatically
        // 5. Recalculate the student's result and the entire class leaderboard.
        if (config.getTerm() == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The assessment configuration has no associated term."
            );
        }

        UUID termId = config.getTerm().getId();

        reportCardService.recalculateStudentResult(
                studentProfileId,
                termId
        );

        return toStudentScoreResponse(savedScore);
    }

    @Transactional(readOnly = true)
    public List<StudentScoreResponse> getCompleteStudentTermGrid(UUID studentProfileId, UUID sessionId, UUID termId) {
        // Enforce branch safety containment validation parameters here if necessary using securityHelper
        log.info("Grading Core: Compiling holistic terminal score sheet grid matrix for Student: [{}]", studentProfileId);
        return scoreRepository.findAllStudentScoresForTerm(studentProfileId, sessionId, termId)
                .stream()
                .map(this::toStudentScoreResponse)
                .toList();
    }

    private StudentScoreResponse toStudentScoreResponse(StudentScore score) {
        StudentProfile student = score.getStudentProfile();
        AssessmentConfig config = score.getAssessmentConfig();
        ClassSection classSection = score.getClassSection();
        return new StudentScoreResponse(
                score.getId(),
                score.getScoreEarned(),
                score.getRecordedBy(),
                score.getRecordedAt(),
                score.getUpdatedAt(),
                score.getSubmitted(),
                student == null ? null : new StudentScoreResponse.StudentRef(student.getId(), student.getAdmissionNumber()),
                config == null ? null : new StudentScoreResponse.AssessmentConfigRef(config.getId(), config.getName(), config.getMaxScore()),
                classSection == null ? null : new StudentScoreResponse.Ref(classSection.getId(), classSection.getName())
        );
    }


    /**
     * Highly flexible, role-aware assessment configuration directory query engine.
     * Enforces explicit branch data containment and supports clean cursor pagination out of the box.
     */

    @Transactional(readOnly = true)
    public Page<AssessmentConfigResponse> searchAssessmentConfigurations(
            AssessmentSearchCriteria criteria,
            Pageable pageable
    ) {
        UUID loggedInUserId = securityHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        UUID activeBranchId = BranchContext.getBranchId();

        var specification = AssessmentSpecification.buildDynamicQuery(
                criteria,
                activeBranchId,
                orgId
        );

        ResourceAccess configAccess = authorizationService.getAccessibleResourceIds(
                loggedInUserId, orgId, activeBranchId, "ASSESSMENT_VIEW", ResourceType.ASSESSMENT_CONFIG);
        if (!configAccess.unrestricted()) {
            Set<UUID> accessibleConfigIds = configAccess.resourceIds();
            specification = specification.and((root, query, cb) -> accessibleConfigIds.isEmpty()
                    ? cb.disjunction()
                    : root.get("id").in(accessibleConfigIds));
        }

        var page = configRepository.findAll(specification, pageable);
        List<AssessmentConfigResponse> content = page.getContent().stream()
                .map(this::toAssessmentConfigResponse)
                .toList();
        return new PageImpl<>(content, page.getPageable(), page.getTotalElements());
    }

    private boolean hasResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        return userId != null && orgId != null && authorizationService.hasResourceAccess(
                userId, orgId, BranchContext.getBranchId(), permissionCode, resourceType, resourceId);
    }

    /**
     * Assessment configuration is resource-scoped like any other classroom data. The former
     * catalog exception let a section-scoped teacher read every config in the branch.
     */
    private boolean hasCatalogAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        return hasResourceAccess(permissionCode, resourceType, resourceId);
    }

    private void requireResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        if (!hasResourceAccess(permissionCode, resourceType, resourceId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Grading resource not found");
        }
    }


    private AssessmentConfigResponse toAssessmentConfigResponse(
            AssessmentConfig config
    ) {
        return new AssessmentConfigResponse(
                config.getId(),
                config.getName(),
                config.getWeightPercentage(),
                config.getMaxScore(),
                config.getSequence(),
                config.getIsLocked(),

                config.getTerm() != null
                        ? config.getTerm().getId() : null,
                config.getTerm() != null
                        ? config.getTerm().getName() : null,

                config.getSubject() != null
                        ? config.getSubject().getId() : null,
                config.getSubject() != null
                        ? config.getSubject().getName() : null,

                config.getClasses() != null
                        ? config.getClasses().getId() : null,
                config.getClasses() != null
                        ? config.getClasses().getName() : null,

                config.getBranch() != null
                        ? config.getBranch().getId() : null,
                config.getOrganization() != null
                        ? config.getOrganization().getId() : null,
                config.getAcademicSession() != null
                        ? config.getAcademicSession().getId() : null,
                config.getDeliveryMode(),
                config.getAggregationPolicy()
        );
    }

    /**
     * Returns the name of the first association that does not match, or null if the config
     * genuinely belongs to this organization, branch, class, subject, term and academic session.
     * A config with no class applies to every class.
     */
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

    /** Human-readable download name: session-section-term-subject-Scores.xlsx. */
    @Transactional(readOnly = true)
    public String subjectTemplateFilename(UUID classSectionId, UUID subjectId, UUID termId) {
        String sectionName = classSectionRepository.findById(classSectionId)
                .map(section -> section.getName())
                .orElse("Section");
        String subjectName = subjectRepository.findById(subjectId)
                .map(subject -> subject.getName())
                .orElse("Subject");
        String sessionName = termRepository.findById(termId)
                .map(term -> term.getAcademicSession() == null ? "" : term.getAcademicSession().getName())
                .orElse("");
        String termName = termRepository.findById(termId)
                .map(term -> term.getName())
                .orElse("Term");
        return buildTemplateFilename(sessionName, sectionName, termName, subjectName);
    }

    /** Single-assessment variant of the same naming scheme. */
    @Transactional(readOnly = true)
    public String templateFilename(UUID classSectionId, UUID configId) {
        String sectionName = classSectionRepository.findById(classSectionId)
                .map(section -> section.getName())
                .orElse("Section");
        var config = configRepository.findById(configId);
        String subjectName = config.map(c -> c.getSubject() == null ? "Subject" : c.getSubject().getName()).orElse("Subject");
        String sessionName = config.map(c -> c.getTerm() == null || c.getTerm().getAcademicSession() == null
                ? "" : c.getTerm().getAcademicSession().getName()).orElse("");
        String termName = config.map(c -> c.getTerm() == null ? "Term" : c.getTerm().getName()).orElse("Term");
        return buildTemplateFilename(sessionName, sectionName, termName, subjectName);
    }

    private static String buildTemplateFilename(String session, String section, String term, String subject) {
        String cleaned = java.util.stream.Stream.of(session, section, term, subject, "Scores")
                .map(GradingService::safeFilePart)
                .filter(part -> !part.isEmpty())
                .reduce((a, b) -> a + "-" + b)
                .orElse("Scores");
        return cleaned + ".xlsx";
    }

    /** Slashes in session names such as 2025/2026 are illegal in Windows filenames. */
    private static String safeFilePart(String value) {
        if (value == null) return "";
        return value.replaceAll("[\\\\/:*?\"<>|]", "-").replaceAll("\\s+", " ").trim();
    }

    @Transactional(readOnly = true)
    public byte[] generateSubjectExcelTemplate(UUID activeBranchId, UUID classSectionId, UUID subjectId, UUID termId) throws IOException {
        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();

        log.info("Grading Module: Compiling SUBJECT Excel template for Branch: [{}], ClassSection: [{}], Subject: [{}], Term: [{}]",
                branchId, classSectionId, subjectId, termId);

        ClassSection section = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));
        requireResourceAccess("SCORE_UPLOAD", ResourceType.CLASS_SECTION, section.getId());

        // Subject + term + branch, for this class or for all classes, ordered by sequence
        List<AssessmentConfig> allConfigs = configRepository.findForSubjectSheet(
                subjectId, termId, branchId, section.getClasses().getId());

        if (allConfigs.isEmpty()) {
            throw new ResourceNotFoundException("No assessment configuration found for this subject, class and term");
        }

        // Only confirmed (locked) configurations are eligible for score entry
        List<AssessmentConfig> configs = allConfigs.stream()
                .filter(c -> Boolean.TRUE.equals(c.getIsLocked()))
                .collect(Collectors.toList());

        if (configs.isEmpty()) {
            throw new IllegalStateException("No confirmed (locked) assessments exist for this subject, class and term. Scores can only be entered against locked assessments.");
        }

        for (AssessmentConfig c : configs) {
            String violation = findAssociationViolation(c, section, branchId, subjectId, termId);
            if (violation != null) {
                throw new IllegalStateException("Assessment '" + c.getName() + "' does not belong to the selected " + violation + ".");
            }
        }

        List<StudentProfile> students =
                studentRepository.findByBranchIdAndCurrentClassSectionId(branchId, classSectionId, Pageable.unpaged())
                        .getContent();

        int lastCol = FIRST_SCORE_COL + configs.size() - 1;

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(SUBJECT_GRADING_SHEET);

            CellStyle lockedStyle = workbook.createCellStyle();
            lockedStyle.setLocked(true);
            CellStyle unlockedStyle = workbook.createCellStyle();
            unlockedStyle.setLocked(false);

            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Student ID (System Locked)");
            headerRow.createCell(1).setCellValue("Admission Number");
            headerRow.createCell(2).setCellValue("Student Full Name");
            headerRow.createCell(3).setCellValue("Class Arm");
            for (int i = 0; i < FIRST_SCORE_COL; i++) {
                headerRow.getCell(i).setCellStyle(lockedStyle);
            }

            List<BigDecimal> maxScores = new ArrayList<>();
            for (int c = 0; c < configs.size(); c++) {
                AssessmentConfig cfg = configs.get(c);
                BigDecimal max = cfg.getMaxScore() != null ? cfg.getMaxScore() : BigDecimal.valueOf(100);
                maxScores.add(max);

                Cell h = headerRow.createCell(FIRST_SCORE_COL + c);
                h.setCellValue(cfg.getName() + " (Max: " + max + ")");
                h.setCellStyle(unlockedStyle);
            }

            int rowIdx = 1;
            for (StudentProfile student : students) {
                if (student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
                    continue;
                }
                Row row = sheet.createRow(rowIdx++);

                Cell idCell = row.createCell(0);
                idCell.setCellValue(student.getId().toString());
                idCell.setCellStyle(lockedStyle);

                Cell admissionCell = row.createCell(1);
                admissionCell.setCellValue(student.getAdmissionNumber());
                admissionCell.setCellStyle(lockedStyle);

                Cell nameCell = row.createCell(2);
                nameCell.setCellValue(student.getFirstName() + " " + student.getLastName());
                nameCell.setCellStyle(lockedStyle);

                Cell armCell = row.createCell(3);
                armCell.setCellValue(section.getName());
                armCell.setCellStyle(lockedStyle);

                for (int c = 0; c < configs.size(); c++) {
                    Cell scoreCell = row.createCell(FIRST_SCORE_COL + c);
                    scoreCell.setCellValue("");
                    scoreCell.setCellStyle(unlockedStyle);
                }
            }

            if (rowIdx > 1) {
                for (int c = 0; c < configs.size(); c++) {
                    BigDecimal max = maxScores.get(c);
                    String cfgName = configs.get(c).getName();

                    DataValidation dv = getSubjectDataValidation(rowIdx, sheet, max, FIRST_SCORE_COL + c);
                    dv.setErrorStyle(DataValidation.ErrorStyle.STOP);
                    dv.createErrorBox(
                            "Invalid Score Value",
                            "Data Entry Rejected: " + cfgName + " score cannot be negative or exceed the maximum of "
                                    + max + " marks for " + section.getName() + "."
                    );
                    dv.createPromptBox(
                            cfgName + " Score Range",
                            "Please input a valid score between 0.0 and " + max + " for " + section.getName()
                    );
                    dv.setShowErrorBox(true);
                    dv.setShowPromptBox(true);
                    sheet.addValidationData(dv);
                }
            }

            CTSheetProtection sheetProtection = getSheetProtection((XSSFSheet) sheet);
            if (sheetProtection != null) {
                sheetProtection.setFormatColumns(false);
                sheetProtection.setFormatRows(false);
            }

            for (int i = 0; i <= lastCol; i++) {
                sheet.autoSizeColumn(i);
            }

            // Very-hidden metadata sheet: score column index -> config ID
            Sheet meta = workbook.createSheet(SUBJECT_META_SHEET);
            for (int c = 0; c < configs.size(); c++) {
                Row mRow = meta.createRow(c);
                mRow.createCell(0).setCellValue(FIRST_SCORE_COL + c);
                mRow.createCell(1).setCellValue(configs.get(c).getId().toString());
            }
            ((XSSFSheet) meta).protectSheet("securePassword");
            workbook.setSheetVisibility(workbook.getSheetIndex(meta), SheetVisibility.VERY_HIDDEN);
            workbook.setActiveSheet(0);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    private static DataValidation getSubjectDataValidation(int rowIdx, Sheet sheet, BigDecimal maxAllowedScore, int colIdx) {
        CellRangeAddressList range = new CellRangeAddressList(1, rowIdx - 1, colIdx, colIdx);
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidationConstraint constraint = helper.createDecimalConstraint(
                DataValidationConstraint.OperatorType.BETWEEN,
                "0.0",
                maxAllowedScore.toString()
        );
        return helper.createValidation(constraint, range);
    }

    @Transactional
    public String uploadSubjectBulkScores(UUID activeBranchId, UUID classSectionId, UUID subjectId, UUID termId,
                                          MultipartFile file, UUID teacherUserId) throws IOException {

        int successfulUploads = 0;
        int failedUploads = 0;
        int skipped = 0;
        StringBuilder errorLogReport = new StringBuilder();

        UUID branchId = activeBranchId != null ? activeBranchId : BranchContext.getBranchId();
        requireResourceAccess("SCORE_UPLOAD", ResourceType.CLASS_SECTION, classSectionId);

        ClassSection classSection = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));

        // Rule Barrier (separate from isLocked): score entry only while the term is active
        Term term = termRepository.findById(termId)
                .orElseThrow(() -> new RuntimeException("Target terminal calendar framework missing"));
        if (term.getStatus() != TermStatus.ACTIVE) {
            throw new IllegalStateException("Security Block: The academic term is locked. Scores cannot be uploaded by staff members.");
        }

        // Candidate configs: this subject + term + branch, for this class or all classes
        Map<UUID, AssessmentConfig> allowedConfigs = configRepository
                .findForSubjectSheet(subjectId, termId, branchId, classSection.getClasses().getId())
                .stream()
                .collect(Collectors.toMap(AssessmentConfig::getId, c -> c));

        if (allowedConfigs.isEmpty()) {
            throw new ResourceNotFoundException("No assessment configuration found for this subject, class and term");
        }

        // Pre-fetch to avoid N+1
        List<StudentProfile> classStudents = studentRepository.findByCurrentClassSectionId(classSectionId);
        Map<UUID, StudentProfile> studentMemoryMap = classStudents.stream()
                .collect(Collectors.toMap(StudentProfile::getId, s -> s));

        Map<UUID, Map<UUID, StudentScore>> scoreMemoryMap = new HashMap<>();
        for (UUID configId : allowedConfigs.keySet()) {
            Map<UUID, StudentScore> perConfig = scoreRepository
                    .findByClassSectionIdAndAssessmentConfigId(classSectionId, configId)
                    .stream()
                    .collect(Collectors.toMap(sc -> sc.getStudentProfile().getId(), sc -> sc));
            scoreMemoryMap.put(configId, perConfig);
        }

        List<StudentScore> toSave = new ArrayList<>();

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {

            Sheet meta = workbook.getSheet(SUBJECT_META_SHEET);
            if (meta == null) {
                throw new IllegalArgumentException("Invalid template: this file was not generated from the subject template. Please download a fresh one.");
            }

            Map<Integer, AssessmentConfig> columnConfigMap = new LinkedHashMap<>();
            int unlockedColumns = 0;

            for (int r = 0; r <= meta.getLastRowNum(); r++) {
                Row mRow = meta.getRow(r);
                if (mRow == null || mRow.getCell(0) == null || mRow.getCell(1) == null) continue;

                int col = (int) mRow.getCell(0).getNumericCellValue();
                UUID cfgId;
                try {
                    cfgId = UUID.fromString(mRow.getCell(1).getStringCellValue().trim());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Invalid template metadata. Please download a fresh template.");
                }

                AssessmentConfig cfg = allowedConfigs.get(cfgId);
                if (cfg == null) {
                    throw new IllegalArgumentException("This file contains an assessment that does not belong to the selected subject/class/term. Please download a fresh template.");
                }

                // Ownership and association checks. A mismatch means a tampered or wrong file, so reject the whole upload.
                String violation = findAssociationViolation(cfg, classSection, branchId, subjectId, termId);
                if (violation != null) {
                    throw new IllegalArgumentException("Assessment '" + cfg.getName() + "' does not belong to the selected " + violation + ". Please download a fresh template.");
                }

                // Scores are only accepted for confirmed (locked) configurations
                if (!Boolean.TRUE.equals(cfg.getIsLocked())) {
                    errorLogReport.append(String.format("Column [%s]: Rejected because this assessment is not confirmed (locked) yet.\n", cfg.getName()));
                    unlockedColumns++;
                    continue;
                }

                columnConfigMap.put(col, cfg);
            }

            if (columnConfigMap.isEmpty()) {
                if (unlockedColumns > 0) {
                    throw new IllegalStateException("None of the assessments in this file are confirmed (locked). Scores cannot be uploaded.");
                }
                throw new IllegalArgumentException("Invalid template metadata. Please download a fresh template.");
            }

            Sheet sheet = workbook.getSheet(SUBJECT_GRADING_SHEET) != null
                    ? workbook.getSheet(SUBJECT_GRADING_SHEET)
                    : workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

            for (int i = 1; i <= lastRowNum; i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                Cell idCell = row.getCell(0);
                if (idCell == null || idCell.getCellType() == CellType.BLANK) continue;

                String studentIdStr = "";
                if (idCell.getCellType() == CellType.STRING) {
                    studentIdStr = idCell.getStringCellValue().trim();
                } else if (idCell.getCellType() == CellType.NUMERIC) {
                    studentIdStr = String.valueOf((long) idCell.getNumericCellValue()).trim();
                }
                if (studentIdStr.isEmpty()) continue;

                UUID studentId;
                try {
                    studentId = UUID.fromString(studentIdStr);
                } catch (IllegalArgumentException e) {
                    errorLogReport.append(String.format("Row %d: Malformed row parameter. Student ID is not a valid UUID format.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                StudentProfile student = studentMemoryMap.get(studentId);
                if (student == null) {
                    errorLogReport.append(String.format("Row %d: Student ID [%s] does not exist inside this designated class section context.\n", i + 1, studentIdStr));
                    failedUploads++;
                    continue;
                }
                if (student.getBranch() == null || !student.getBranch().getId().equals(branchId)) {
                    errorLogReport.append(String.format("Row %d: Access Denied. Student belongs to a different campus branch floor context.\n", i + 1));
                    failedUploads++;
                    continue;
                }

                for (Map.Entry<Integer, AssessmentConfig> entry : columnConfigMap.entrySet()) {
                    int col = entry.getKey();
                    AssessmentConfig config = entry.getValue();
                    String label = config.getName();
                    BigDecimal maxScore = config.getMaxScore() != null ? config.getMaxScore() : BigDecimal.valueOf(100);

                    Cell scoreCell = row.getCell(col);
                    if (scoreCell == null || scoreCell.getCellType() == CellType.BLANK
                            || (scoreCell.getCellType() == CellType.STRING && scoreCell.getStringCellValue().trim().isEmpty())) {
                        skipped++;
                        continue;
                    }

                    BigDecimal scoreEarned;
                    if (scoreCell.getCellType() == CellType.NUMERIC) {
                        scoreEarned = BigDecimal.valueOf(scoreCell.getNumericCellValue());
                    } else if (scoreCell.getCellType() == CellType.STRING) {
                        try {
                            scoreEarned = new BigDecimal(scoreCell.getStringCellValue().trim());
                        } catch (NumberFormatException e) {
                            errorLogReport.append(String.format("Row %d [%s]: Invalid decimal or text formatting found inside score cell.\n", i + 1, label));
                            failedUploads++;
                            continue;
                        }
                    } else {
                        errorLogReport.append(String.format("Row %d [%s]: Unsupported cell format type. Use clear standard text or numeric fields.\n", i + 1, label));
                        failedUploads++;
                        continue;
                    }

                    if (scoreEarned.compareTo(BigDecimal.ZERO) < 0) {
                        errorLogReport.append(String.format("Row %d [%s]: Data Violation. Input score [%s] cannot be negative.\n", i + 1, label, scoreEarned));
                        failedUploads++;
                        continue;
                    }
                    if (scoreEarned.compareTo(maxScore) > 0) {
                        errorLogReport.append(String.format("Row %d [%s]: Data Violation. Input score [%s] exceeds maximum allowed cap of [%s].\n",
                                i + 1, label, scoreEarned, maxScore));
                        failedUploads++;
                        continue;
                    }

                    Map<UUID, StudentScore> perConfig = scoreMemoryMap.get(config.getId());
                    StudentScore studentScore = perConfig.get(studentId);
                    if (studentScore == null) {
                        studentScore = StudentScore.builder()
                                .studentProfile(student)
                                .assessmentConfig(config)
                                .classSection(classSection)
                                .recordedAt(Instant.now())
                                .build();
                        perConfig.put(studentId, studentScore);
                    }

                    studentScore.setScoreEarned(scoreEarned);
                    studentScore.setRecordedBy(teacherUserId);
                    studentScore.setUpdatedAt(Instant.now());

                    toSave.add(studentScore);
                    successfulUploads++;
                }
            }
        }

        scoreRepository.saveAll(toSave);

        String finalSummaryResult = String.format(
                "Bulk Upload Summary: Successfully processed [%d] out of [%d] scores, with [%d] failures. Blank cells skipped: [%d].",
                successfulUploads, (successfulUploads + failedUploads), failedUploads, skipped);

        if (errorLogReport.length() > 0) {
            finalSummaryResult += "\n\nDetailed Rejection Reports:\n" + errorLogReport;
        }

        return finalSummaryResult;
    }
}
