package com.empuci.school_mgt_system.modules.academic.questionbank.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeWeekRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumSchemeService;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.*;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.*;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.*;
import com.empuci.school_mgt_system.modules.academic.questionbank.repository.*;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Arrays;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuestionBankService {

    private static final Set<String> STANDARD_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");
    private static final String LEGACY_TOPIC_MANAGEMENT_DISABLED =
            "Standalone Question Bank topics are read-only. Manage curriculum topics in Scheme of Work.";
    private static final List<String> IMPORT_HEADERS = List.of(
            "questionType", "subjectId", "classId", "maxMarks", "difficulty", "promptJson",
            "optionsJson", "answerKeyJson", "markingRulesJson", "tagsJson", "topicIdsJson", "mediaJson",
            "curriculumContextJson");
    private static final List<String> IMPORT_TEMPLATE_HEADERS = IMPORT_HEADERS.stream()
            .filter(header -> !"topicIdsJson".equals(header))
            .toList();
    private static final UUID EMPTY_SCOPE_SENTINEL = new UUID(0L, 0L);

    private final QuestionBankQuestionRepository questionRepository;
    private final QuestionBankVersionRepository versionRepository;
    private final QuestionBankTopicRepository topicRepository;
    private final QuestionBankDifficultyRepository difficultyRepository;
    private final CurriculumSchemeRevisionRepository curriculumRevisionRepository;
    private final CurriculumSchemeWeekRepository curriculumWeekRepository;
    private final CurriculumSchemeItemRepository curriculumItemRepository;
    private final CurriculumSchemeService curriculumSchemeService;
    private final SubjectRepository subjectRepository;
    private final ClassesRepository classesRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final AssetValidator assetValidator;
    private final VirusScanner virusScanner;
    private final AuthorizationService authorizationService;
    private final AuthorizationEvaluator authorizationEvaluator;
    private final SecurityContextHelper securityContextHelper;
    private final QuestionBankContentValidator contentValidator;
    private final AuditService auditService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.assets.max-file-bytes:10485760}")
    private long importMaxFileBytes;

    public byte[] csvImportTemplate() {
        requirePermission("QUESTION_BANK_IMPORT");
        return (String.join(",", IMPORT_TEMPLATE_HEADERS) + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public QuestionBankVersion requireApprovedVersionForAssessment(
            UUID versionId, UUID subjectId, UUID classId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        requireTenantSubject(subjectId);
        if (classId != null) requireTenantClass(classId);
        QuestionBankVersion version = versionRepository
                .findByIdAndOrganizationId(versionId, caller.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question version not found."));
        requireApprovedPaperAccess(version, subjectId, classId);
        return version;
    }

    @Transactional(readOnly = true)
    public List<QuestionBankVersion> findApprovedVersionsForAssessment(
            UUID subjectId,
            UUID classId,
            List<UUID> topicIds,
            String difficulty,
            QuestionType questionType,
            BigDecimal minimumMarks,
            BigDecimal maximumMarks) {
        return findApprovedVersionsForAssessment(subjectId, classId, topicIds, difficulty,
                questionType, minimumMarks, maximumMarks, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<QuestionBankVersion> findApprovedVersionsForAssessment(
            UUID subjectId,
            UUID classId,
            List<UUID> topicIds,
            String difficulty,
            QuestionType questionType,
            BigDecimal minimumMarks,
            BigDecimal maximumMarks,
            UUID curriculumRevisionId,
            UUID curriculumWeekId,
            UUID curriculumItemId) {
        return findApprovedVersionsForAssessment(subjectId, classId, topicIds, difficulty,
                questionType, minimumMarks, maximumMarks, curriculumRevisionId,
                curriculumWeekId, curriculumItemId, null, null);
    }

    @Transactional(readOnly = true)
    public List<QuestionBankVersion> findApprovedVersionsForAssessment(
            UUID subjectId,
            UUID classId,
            List<UUID> topicIds,
            String difficulty,
            QuestionType questionType,
            BigDecimal minimumMarks,
            BigDecimal maximumMarks,
            UUID curriculumRevisionId,
            UUID curriculumWeekId,
            UUID curriculumItemId,
            UUID expectedAcademicSessionId,
            UUID expectedTermId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        requireTenantSubject(subjectId);
        if (classId != null) requireTenantClass(classId);
        if ((curriculumRevisionId == null && (curriculumWeekId != null || curriculumItemId != null))
                || (curriculumWeekId == null && curriculumItemId != null)) {
            throw new IllegalArgumentException("Curriculum blueprint filters must follow revision, week, then item.");
        }
        if (minimumMarks != null && maximumMarks != null
                && minimumMarks.compareTo(maximumMarks) > 0) {
            throw new IllegalArgumentException("minimumMarks cannot exceed maximumMarks.");
        }
        if (curriculumRevisionId != null) {
            validateCurriculumBlueprintContext(
                    caller.organizationId(), curriculumRevisionId, curriculumWeekId,
                    curriculumItemId, subjectId, classId, expectedAcademicSessionId, expectedTermId);
        }
        List<UUID> requestedTopics = topicIds == null ? List.of() : topicIds.stream().distinct().toList();
        for (UUID topicId : requestedTopics) {
            requireTopic(topicId);
        }
        Page<QuestionBankVersion> page = curriculumRevisionId == null
                ? versionRepository.findApprovedCandidatesForPaper(
                        caller.organizationId(), subjectId, classId, questionType,
                        normalizeDifficultyFilter(difficulty), minimumMarks, maximumMarks,
                        PageRequest.of(0, 1001))
                : versionRepository.findApprovedCandidatesForPaperCurriculum(
                        caller.organizationId(), subjectId, classId, questionType,
                        normalizeDifficultyFilter(difficulty), minimumMarks, maximumMarks,
                        curriculumRevisionId, curriculumWeekId, curriculumItemId, PageRequest.of(0, 1001));
        if (page.getTotalElements() > 1000) {
            throw new IllegalArgumentException(
                    "Blueprint matches more than 1000 questions; narrow its criteria.");
        }
        return page.getContent().stream()
                .filter(version -> requestedTopics.isEmpty()
                        || hasAnyTopic(version.getId(), requestedTopics, caller.organizationId()))
                .filter(version -> {
                    try {
                        requireApprovedPaperAccess(version, subjectId, classId);
                        return true;
                    } catch (ResourceNotFoundException | AccessDeniedException ignored) {
                        return false;
                    }
                })
                .toList();
    }

    private void validateCurriculumBlueprintContext(
            UUID organizationId, UUID revisionId, UUID weekId, UUID itemId, UUID subjectId, UUID classId,
            UUID expectedAcademicSessionId, UUID expectedTermId) {
        curriculumSchemeService.requirePublishedRevisionAccess(revisionId);
        var revision = curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, organizationId)
                .filter(value -> value.getStatus() == CurriculumSchemeStatus.PUBLISHED)
                .filter(value -> value.getSubjectId().equals(subjectId)
                        && (classId == null || value.getClassId().equals(classId))
                        && (expectedAcademicSessionId == null
                            || value.getAcademicSessionId().equals(expectedAcademicSessionId))
                        && (expectedTermId == null || value.getTermId().equals(expectedTermId)))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Curriculum blueprint context must reference a published scheme for this assessment session, term, subject, and class."));
        if (weekId != null && curriculumWeekRepository
                .findByOrganizationIdAndRevisionIdOrderByWeekOrder(organizationId, revisionId).stream()
                .noneMatch(week -> week.getId().equals(weekId))) {
            throw new IllegalArgumentException("The selected curriculum week is outside the scheme revision.");
        }
        if (itemId != null) {
            var item = curriculumItemRepository.findByIdAndOrganizationId(itemId, organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("The selected curriculum item was not found."));
            if (!revisionId.equals(item.getRevisionId())
                    || weekId != null && !weekId.equals(item.getWeekId())) {
                throw new IllegalArgumentException("The selected curriculum item is outside the selected context.");
            }
        }
    }

    private void requireApprovedPaperAccess(
            QuestionBankVersion version, UUID subjectId, UUID classId) {
        QuestionBankQuestion question = loadQuestion(version.getQuestionId());
        if (question.getArchivedAt() != null
                || version.getStatus() != QuestionVersionStatus.APPROVED
                || !subjectId.equals(version.getSubjectId())
                || version.getClassId() != null && !version.getClassId().equals(classId)
                || !(canViewApprovedVersion(
                    version.getRequestedShareScope(), version.getRequestedBranchId())
                    || version.getRequestedShareScope() == QuestionShareScope.PRIVATE
                        && canAccessQuestion(question, "QUESTION_BANK_VIEW"))
                || !canAccessQuestion(question, "QUESTION_BANK_VIEW")) {
            throw new ResourceNotFoundException("Approved question version not found.");
        }
    }

    private boolean hasAnyTopic(UUID versionId, List<UUID> topicIds, UUID organizationId) {
        if (topicIds.isEmpty()) return true;
        String placeholders = String.join(",", java.util.Collections.nCopies(topicIds.size(), "?"));
        List<Object> parameters = new ArrayList<>();
        parameters.add(organizationId);
        parameters.add(versionId);
        parameters.addAll(topicIds);
        Integer matches = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM question_bank_version_topics
                WHERE organization_id = ? AND version_id = ? AND topic_id IN (%s)
                """.formatted(placeholders), Integer.class, parameters.toArray());
        return matches != null && matches > 0;
    }

    public byte[] excelImportTemplate() {
        requirePermission("QUESTION_BANK_IMPORT");
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Questions");
            Row header = sheet.createRow(0);
            for (int i = 0; i < IMPORT_TEMPLATE_HEADERS.size(); i++) {
                header.createCell(i).setCellValue(IMPORT_TEMPLATE_HEADERS.get(i));
                sheet.setColumnWidth(i, 22 * 256);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("The Excel question import template could not be generated.", e);
        }
    }

    @Transactional
    public QuestionImportPreviewResponse previewImport(MultipartFile file) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_IMPORT");
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Please choose a CSV or Excel file.");
        if (file.getSize() > importMaxFileBytes) {
            throw new IllegalArgumentException("The import file exceeds the configured upload limit.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("The question import file could not be read.", e);
        }
        AssetValidator.Detected detected = assetValidator.validate(
                file.getOriginalFilename(), bytes, AssetCategory.IMPORT_FILE, importMaxFileBytes);
        virusScanner.assertClean(bytes);

        List<List<String>> rows = detected.extension().equals("csv")
                ? parseCsv(bytes) : parseWorkbook(bytes);
        if (rows.isEmpty()) throw new IllegalArgumentException("The import file has no header row.");
        List<String> headers = normalizeHeaders(rows.getFirst());
        List<ImportInputRow> dataRows = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.stream().anyMatch(value -> value != null && !value.isBlank())) {
                dataRows.add(new ImportInputRow(row, i + 1));
            }
        }
        if (dataRows.isEmpty()) throw new IllegalArgumentException("The import file has no question rows.");
        if (dataRows.size() > 500) throw new IllegalArgumentException("An import can contain at most 500 question rows.");
        validateImportHeaders(headers);

        String fileHash = sha256(bytes);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UUID batchId = UUID.randomUUID();
        jdbcTemplate.update("""
                DELETE FROM question_bank_import_batches
                WHERE organization_id = ? AND status = 'PREVIEWED' AND expires_at <= ?
                """, caller.organizationId(), now);
        jdbcTemplate.update("""
                INSERT INTO question_bank_import_batches
                    (id, organization_id, created_by, branch_id, file_name, file_sha256, status, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, 'PREVIEWED', ?, ?)
                """, batchId, caller.organizationId(), caller.userId(), caller.branchId(),
                detected.safeFileName(), fileHash, now, now.plus(Duration.ofHours(24)));

        List<QuestionImportPreviewResponse.Row> previewRows = new ArrayList<>();
        int validCount = 0;
        for (ImportInputRow input : dataRows) {
            List<String> errors = new ArrayList<>();
            QuestionUpsertRequest request = null;
            QuestionBankContentValidator.ValidatedContent content = null;
            List<QuestionImportPreviewResponse.DuplicateCandidate> duplicates = List.of();
            try {
                request = parseImportRequest(headers, input.values());
                requirePermission("QUESTION_BANK_CREATE");
                validateAcademicScope(request.subjectId(), request.classId(), "QUESTION_BANK_IMPORT");
                content = validateContent(request);
                normalizeDifficulty(request.difficulty(), caller.organizationId());
                validateQuestionReferences(caller.organizationId(), request, content, QuestionShareScope.PRIVATE);
                duplicates = findDuplicateCandidates(request, content);
            } catch (IllegalArgumentException | AccessDeniedException | ResourceNotFoundException
                     | ResponseStatusException e) {
                errors.add(e.getMessage() == null ? "The row is invalid." : e.getMessage());
            }

            boolean valid = errors.isEmpty() && request != null;
            if (valid) validCount++;
            String payload = valid ? serialize(request) : "{}";
            jdbcTemplate.update("""
                    INSERT INTO question_bank_import_rows
                        (batch_id, organization_id, row_number, payload_json, errors_json, duplicate_candidates_json, status)
                    VALUES (?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?)
                    """, batchId, caller.organizationId(), input.rowNumber(), payload, serialize(errors), serialize(duplicates),
                    valid ? "VALID" : "INVALID");
            String promptText = content == null ? "" : content.promptText();
            previewRows.add(new QuestionImportPreviewResponse.Row(
                    input.rowNumber(), valid, request == null ? null : request.questionType().name(),
                    promptText.length() > 500 ? promptText.substring(0, 500) : promptText,
                    List.copyOf(errors), duplicates));
        }
        audit(null, "QUESTION_IMPORT_PREVIEWED", "QUESTION_BANK_IMPORT_BATCH", batchId,
                "rows=" + dataRows.size() + "; valid=" + validCount);
        return new QuestionImportPreviewResponse(
                batchId, fileHash, validCount, dataRows.size() - validCount, List.copyOf(previewRows));
    }

    @Transactional(readOnly = true)
    public QuestionImportPreviewResponse getImportPreview(UUID batchId) {
        requirePermission("QUESTION_BANK_IMPORT");
        ImportBatch batch = requireImportBatch(batchId);
        if (!batch.expiresAt().isAfter(Instant.now()) || !"PREVIEWED".equals(batch.status())) {
            throw new ConflictException("This question import preview has expired or was already confirmed.");
        }
        return importPreviewResponse(batch);
    }

    @Transactional
    public QuestionImportConfirmResponse confirmImport(UUID batchId, QuestionImportConfirmRequest request) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_IMPORT");
        requirePermission("QUESTION_BANK_CREATE");
        ImportBatch batch = lockImportBatch(batchId);
        if (!batch.expiresAt().isAfter(Instant.now()) || !"PREVIEWED".equals(batch.status())) {
            throw new ConflictException("This question import preview has expired or was already confirmed.");
        }
        List<ImportStoredRow> rows = loadImportRows(batchId);
        Map<Integer, QuestionImportConfirmRequest.RowDecision> decisions = request.decisions().stream()
                .collect(Collectors.toMap(
                        QuestionImportConfirmRequest.RowDecision::rowNumber, Function.identity(),
                        (left, right) -> { throw new IllegalArgumentException("An import row was selected more than once."); }));
        Set<Integer> validRows = rows.stream().filter(r -> "VALID".equals(r.status()))
                .map(ImportStoredRow::rowNumber).collect(Collectors.toSet());
        if (!decisions.keySet().equals(validRows)) {
            throw new IllegalArgumentException("Choose CREATE, CREATE_SEPARATE or SKIP for every valid preview row.");
        }

        List<UUID> created = new ArrayList<>();
        int skipped = 0;
        for (ImportStoredRow row : rows) {
            if (!"VALID".equals(row.status())) continue;
            QuestionImportDecision decision = decisions.get(row.rowNumber()).decision();
            if (decision == QuestionImportDecision.SKIP) {
                jdbcTemplate.update("""
                        UPDATE question_bank_import_rows SET status = 'SKIPPED', payload_json = '{}'::jsonb
                        WHERE batch_id = ? AND row_number = ?
                        """, batchId, row.rowNumber());
                skipped++;
                continue;
            }
            QuestionUpsertRequest payload = readImportRequest(row.payloadJson());
            QuestionBankContentValidator.ValidatedContent content = validateContent(payload);
            List<QuestionImportPreviewResponse.DuplicateCandidate> currentDuplicates =
                    findDuplicateCandidates(payload, content);
            if (!currentDuplicates.isEmpty() && decision != QuestionImportDecision.CREATE_SEPARATE) {
                throw new ConflictException(
                        "A new or unresolved duplicate candidate exists for row " + row.rowNumber()
                                + "; preview the batch again and explicitly choose CREATE_SEPARATE or SKIP.");
            }
            QuestionResponse createdQuestion = create(payload);
            jdbcTemplate.update("""
                    UPDATE question_bank_import_rows
                    SET status = 'IMPORTED', question_id = ?, payload_json = '{}'::jsonb
                    WHERE batch_id = ? AND row_number = ?
                    """, createdQuestion.id(), batchId, row.rowNumber());
            created.add(createdQuestion.id());
        }
        jdbcTemplate.update("""
                UPDATE question_bank_import_batches SET status = 'CONFIRMED'
                WHERE id = ? AND organization_id = ? AND created_by = ?
                """, batchId, caller.organizationId(), caller.userId());
        audit(null, "QUESTION_IMPORT_CONFIRMED", "QUESTION_BANK_IMPORT_BATCH", batchId,
                "created=" + created.size() + "; skipped=" + skipped);
        return new QuestionImportConfirmResponse(batchId, created.size(), skipped, List.copyOf(created));
    }

    private List<List<String>> parseCsv(byte[] bytes) {
        String text = StandardCharsets.UTF_8.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        boolean quoteClosed = false;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quoted) {
                if (current == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                        quoteClosed = true;
                    }
                } else {
                    cell.append(current);
                }
                if (cell.length() > 50000) throw new IllegalArgumentException("A CSV cell is too large.");
                continue;
            }
            if (quoteClosed && current != ',' && current != '\r' && current != '\n'
                    && !Character.isWhitespace(current)) {
                throw new IllegalArgumentException("CSV contains characters after a closing quote.");
            }
            if (current == '"') {
                if (cell.length() != 0 || quoteClosed) {
                    throw new IllegalArgumentException("CSV contains an unexpected quote.");
                }
                quoted = true;
            } else if (current == ',') {
                addCsvCell(row, cell);
                quoteClosed = false;
            } else if (current == '\n' || current == '\r') {
                if (current == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                addCsvCell(row, cell);
                rows.add(List.copyOf(row));
                row.clear();
                quoteClosed = false;
                if (rows.size() > 501) throw new IllegalArgumentException("An import can contain at most 500 question rows.");
            } else {
                cell.append(current);
                if (cell.length() > 50000) throw new IllegalArgumentException("A CSV cell is too large.");
            }
        }
        if (quoted) throw new IllegalArgumentException("CSV has an unclosed quoted field.");
        if (cell.length() > 0 || !row.isEmpty() || quoteClosed) {
            addCsvCell(row, cell);
            rows.add(List.copyOf(row));
        }
        return rows;
    }

    private static void addCsvCell(List<String> row, StringBuilder cell) {
        if (row.size() >= 12) throw new IllegalArgumentException("An import row may contain at most 12 columns.");
        row.add(cell.toString());
        cell.setLength(0);
    }

    private List<List<String>> parseWorkbook(byte[] bytes) {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() == 0) throw new IllegalArgumentException("Excel workbook has no worksheets.");
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) throw new IllegalArgumentException("Excel worksheet has no header row.");
            int columns = Math.min(header.getLastCellNum(), 12);
            if (header.getLastCellNum() > 12) throw new IllegalArgumentException("An import may contain at most 12 columns.");
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            List<List<String>> rows = new ArrayList<>();
            for (int rowIndex = header.getRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row source = sheet.getRow(rowIndex);
                List<String> values = new ArrayList<>();
                for (int col = 0; col < columns; col++) {
                    Cell cell = source == null ? null : source.getCell(col);
                    if (cell != null && cell.getCellType() == CellType.FORMULA) {
                        throw new IllegalArgumentException("Excel import files may not contain formulas.");
                    }
                    values.add(cell == null ? "" : formatter.formatCellValue(cell));
                }
                rows.add(List.copyOf(values));
                if (rows.size() > 501) throw new IllegalArgumentException("An import can contain at most 500 question rows.");
            }
            return rows;
        } catch (IOException e) {
            throw new IllegalArgumentException("The Excel workbook could not be read.", e);
        }
    }

    private List<String> normalizeHeaders(List<String> source) {
        List<String> headers = source.stream().map(value -> value == null ? "" : value.trim())
                .map(value -> value.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""))
                .toList();
        if (headers.size() > IMPORT_HEADERS.size()) {
            throw new IllegalArgumentException("An import contains too many columns.");
        }
        if (new HashSet<>(headers).size() != headers.size()) {
            throw new IllegalArgumentException("Import headers must be unique.");
        }
        return headers;
    }

    private static void validateImportHeaders(List<String> headers) {
        Set<String> required = Set.of("questiontype", "subjectid", "maxmarks", "promptjson");
        Set<String> allowed = IMPORT_HEADERS.stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        if (!headers.containsAll(required)) {
            throw new IllegalArgumentException("Import headers must include questionType, subjectId, maxMarks and promptJson.");
        }
        if (!allowed.containsAll(headers)) throw new IllegalArgumentException("The import contains an unsupported column.");
    }

    private QuestionUpsertRequest parseImportRequest(List<String> headers, List<String> values) {
        if (values.size() > headers.size()
                && values.subList(headers.size(), values.size()).stream().anyMatch(value -> !value.isBlank())) {
            throw new IllegalArgumentException("The row contains values beyond the header columns.");
        }
        Map<String, String> row = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            row.put(headers.get(i), i < values.size() ? values.get(i).trim() : "");
        }
        QuestionType type;
        try {
            type = QuestionType.valueOf(requiredCell(row, "questiontype").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("questionType must be one of the nine supported question types.");
        }
        UUID subjectId = parseUuidCell(requiredCell(row, "subjectid"), "subjectId");
        UUID classId = optionalUuidCell(row.get("classid"), "classId");
        BigDecimal maxMarks;
        try {
            maxMarks = new BigDecimal(requiredCell(row, "maxmarks"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("maxMarks must be a decimal number.");
        }
        JsonNode prompt = readJsonCell(requiredCell(row, "promptjson"), "promptJson");
        JsonNode options = readOptionalJsonCell(row.get("optionsjson"), "optionsJson");
        JsonNode answerKey = readOptionalJsonCell(row.get("answerkeyjson"), "answerKeyJson");
        JsonNode markingRules = readOptionalJsonCell(row.get("markingrulesjson"), "markingRulesJson");
        Set<String> tags = readStringSet(readOptionalJsonCell(row.get("tagsjson"), "tagsJson"), "tagsJson");
        Set<UUID> topicIds = readUuidSet(readOptionalJsonCell(row.get("topicidsjson"), "topicIdsJson"), "topicIdsJson");
        List<QuestionMediaReferenceRequest> media = readMediaJson(
                readOptionalJsonCell(row.get("mediajson"), "mediaJson"));
        CurriculumQuestionContextRequest curriculumContext = readCurriculumContext(
                readOptionalJsonCell(row.get("curriculumcontextjson"), "curriculumContextJson"));
        return new QuestionUpsertRequest(type, subjectId, classId, maxMarks,
                emptyToNull(row.get("difficulty")), prompt, options, answerKey, markingRules,
                tags, topicIds, media, QuestionShareScope.PRIVATE, null, false, curriculumContext);
    }

    private CurriculumQuestionContextRequest readCurriculumContext(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (!node.isObject()) {
            throw new IllegalArgumentException(
                    "curriculumContextJson must be an object with revisionId, weekId and itemId.");
        }
        return new CurriculumQuestionContextRequest(
                parseUuidCell(requiredJsonString(node, "revisionId"), "curriculumContextJson.revisionId"),
                parseUuidCell(requiredJsonString(node, "weekId"), "curriculumContextJson.weekId"),
                parseUuidCell(requiredJsonString(node, "itemId"), "curriculumContextJson.itemId"),
                optionalJsonUuid(node, "academicSessionId"),
                optionalJsonUuid(node, "termId"));
    }

    private UUID optionalJsonUuid(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException(
                    "curriculumContextJson." + field + " must be a UUID when provided.");
        }
        return parseUuidCell(value.asString(), "curriculumContextJson." + field);
    }

    private String requiredJsonString(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException(
                    "curriculumContextJson must contain a UUID " + field + ".");
        }
        return value.asString();
    }

    private Set<String> readStringSet(JsonNode node, String field) {
        if (node == null || node.isNull()) return Set.of();
        if (!node.isArray()) throw new IllegalArgumentException(field + " must be a JSON array.");
        Set<String> values = new LinkedHashSet<>();
        for (JsonNode value : node) {
            if (!value.isString() || value.asString().isBlank() || value.asString().length() > 50) {
                throw new IllegalArgumentException(field + " entries must be strings up to 50 characters.");
            }
            values.add(value.asString().trim());
        }
        return Set.copyOf(values);
    }

    private Set<UUID> readUuidSet(JsonNode node, String field) {
        if (node == null || node.isNull()) return Set.of();
        if (!node.isArray()) throw new IllegalArgumentException(field + " must be a JSON array.");
        Set<UUID> values = new LinkedHashSet<>();
        for (JsonNode value : node) {
            if (!value.isString()) throw new IllegalArgumentException(field + " entries must be UUIDs.");
            values.add(parseUuidCell(value.asString(), field));
        }
        return Set.copyOf(values);
    }

    private List<QuestionMediaReferenceRequest> readMediaJson(JsonNode node) {
        if (node == null || node.isNull()) return List.of();
        if (!node.isArray()) throw new IllegalArgumentException("mediaJson must be a JSON array.");
        List<QuestionMediaReferenceRequest> media = new ArrayList<>();
        for (JsonNode value : node) {
            if (!value.isObject() || !value.has("assetId") || !value.has("role")) {
                throw new IllegalArgumentException("Each mediaJson entry needs assetId and role.");
            }
            UUID assetId = parseUuidCell(value.get("assetId").asString(), "media.assetId");
            QuestionMediaRole role;
            try {
                role = QuestionMediaRole.valueOf(value.get("role").asString().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("media.role must be INLINE, ATTACHMENT, AUDIO or VIDEO.");
            }
            int sortOrder = value.has("sortOrder") ? value.get("sortOrder").asInt(-1) : 0;
            if (sortOrder < 0) throw new IllegalArgumentException("media.sortOrder must be zero or greater.");
            media.add(new QuestionMediaReferenceRequest(assetId, role, sortOrder));
        }
        return List.copyOf(media);
    }

    private JsonNode readOptionalJsonCell(String value, String field) {
        if (value == null || value.isBlank()) return null;
        return readJsonCell(value, field);
    }

    private JsonNode readJsonCell(String value, String field) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalArgumentException(field + " must contain valid JSON.", e);
        }
    }

    private static String requiredCell(Map<String, String> row, String field) {
        String value = row.get(field);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " is required.");
        return value;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static UUID optionalUuidCell(String value, String field) {
        return value == null || value.isBlank() ? null : parseUuidCell(value, field);
    }

    private static UUID parseUuidCell(String value, String field) {
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(field + " must be a valid UUID.", e);
        }
    }

    private List<QuestionImportPreviewResponse.DuplicateCandidate> findDuplicateCandidates(
            QuestionUpsertRequest request,
            QuestionBankContentValidator.ValidatedContent content) {
        Caller caller = caller();
        List<QuestionBankVersion> candidates = versionRepository
                .findByOrganizationIdAndSubjectIdAndClassIdAndQuestionTypeAndStatusInOrderByCreatedAtDesc(
                        caller.organizationId(), request.subjectId(), request.classId(), request.questionType(),
                        List.of(QuestionVersionStatus.APPROVED), org.springframework.data.domain.PageRequest.of(0, 300));
        if (candidates.isEmpty()) return List.of();
        Map<UUID, QuestionBankQuestion> questions = questionRepository
                .findByIdInAndOrganizationId(candidates.stream().map(QuestionBankVersion::getQuestionId).distinct().toList(),
                        caller.organizationId()).stream()
                .collect(Collectors.toMap(QuestionBankQuestion::getId, Function.identity()));
        Set<UUID> seenQuestions = new HashSet<>();
        List<QuestionImportPreviewResponse.DuplicateCandidate> found = new ArrayList<>();
        for (QuestionBankVersion candidate : candidates) {
            if (!seenQuestions.add(candidate.getQuestionId())) continue;
            QuestionBankQuestion question = questions.get(candidate.getQuestionId());
            if (question == null || question.getArchivedAt() != null
                    || !canAccessQuestion(question, "QUESTION_BANK_VIEW")) continue;
            boolean exact = candidate.getPromptHash().equals(content.promptHash());
            double similarity = tokenSimilarity(content.promptText(), candidate.getPromptText());
            if (!exact && similarity < 0.72) continue;
            found.add(new QuestionImportPreviewResponse.DuplicateCandidate(
                    question.getId(), candidate.getVersionNumber(), Math.round(similarity * 100.0) / 100.0,
                    exact, candidate.getPromptText().length() > 500
                            ? candidate.getPromptText().substring(0, 500) : candidate.getPromptText()));
            if (found.size() == 5) break;
        }
        return List.copyOf(found);
    }

    private static double tokenSimilarity(String leftText, String rightText) {
        Set<String> left = tokens(leftText);
        Set<String> right = tokens(rightText);
        if (left.isEmpty() || right.isEmpty()) return 0;
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        return (double) intersection.size() / union.size();
    }

    private static Set<String> tokens(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(value -> value.length() > 1)
                .collect(Collectors.toSet());
    }

    private ImportBatch requireImportBatch(UUID batchId) {
        return readImportBatch(batchId, false);
    }

    private ImportBatch lockImportBatch(UUID batchId) {
        return readImportBatch(batchId, true);
    }

    private ImportBatch readImportBatch(UUID batchId, boolean forUpdate) {
        Caller caller = caller();
        List<ImportBatch> matches = jdbcTemplate.query("""
                SELECT id, file_sha256, status, expires_at
                FROM question_bank_import_batches
                WHERE id = ? AND organization_id = ? AND created_by = ?
                """ + (forUpdate ? " FOR UPDATE" : ""), (rs, row) -> new ImportBatch(
                rs.getObject("id", UUID.class),
                rs.getString("file_sha256"),
                rs.getString("status"),
                rs.getTimestamp("expires_at").toInstant()),
                batchId, caller.organizationId(), caller.userId());
        return matches.stream().findFirst().orElseThrow(() ->
                new ResourceNotFoundException("Question import preview not found"));
    }

    private QuestionImportPreviewResponse importPreviewResponse(ImportBatch batch) {
        Caller caller = caller();
        List<ImportStoredRow> rows = loadImportRows(batch.id());
        List<QuestionImportPreviewResponse.Row> previews = new ArrayList<>();
        int validCount = 0;
        for (ImportStoredRow row : rows) {
            boolean valid = "VALID".equals(row.status());
            if (valid) validCount++;
            QuestionType type = null;
            String prompt = "";
            if (valid) {
                QuestionUpsertRequest payload = readImportRequest(row.payloadJson());
                type = payload.questionType();
                prompt = contentValidator.validate(payload).promptText();
            }
            previews.add(new QuestionImportPreviewResponse.Row(
                    row.rowNumber(), valid, type == null ? null : type.name(),
                    prompt.length() > 500 ? prompt.substring(0, 500) : prompt,
                    readStringArray(row.errorsJson()),
                    readDuplicateCandidates(row.duplicateCandidatesJson())));
        }
        return new QuestionImportPreviewResponse(batch.id(), batch.fileSha256(), validCount,
                rows.size() - validCount, List.copyOf(previews));
    }

    private List<ImportStoredRow> loadImportRows(UUID batchId) {
        return jdbcTemplate.query("""
                SELECT row_number, payload_json::text, errors_json::text,
                       duplicate_candidates_json::text, status
                FROM question_bank_import_rows
                WHERE batch_id = ?
                ORDER BY row_number
                """, (rs, row) -> new ImportStoredRow(
                rs.getInt("row_number"), rs.getString("payload_json"), rs.getString("errors_json"),
                rs.getString("duplicate_candidates_json"), rs.getString("status")), batchId);
    }

    private QuestionUpsertRequest readImportRequest(String json) {
        try {
            return objectMapper.readValue(json, QuestionUpsertRequest.class);
        } catch (Exception e) {
            throw new IllegalStateException("Stored question import preview data is invalid.", e);
        }
    }

    private List<String> readStringArray(String json) {
        JsonNode values = readJson(json);
        if (!values.isArray()) throw new IllegalStateException("Stored import errors are invalid.");
        List<String> result = new ArrayList<>();
        values.forEach(value -> {
            if (!value.isString()) throw new IllegalStateException("Stored import error is invalid.");
            result.add(value.asString());
        });
        return List.copyOf(result);
    }

    private List<QuestionImportPreviewResponse.DuplicateCandidate> readDuplicateCandidates(String json) {
        JsonNode values = readJson(json);
        if (!values.isArray()) throw new IllegalStateException("Stored duplicate candidates are invalid.");
        List<QuestionImportPreviewResponse.DuplicateCandidate> result = new ArrayList<>();
        for (JsonNode value : values) {
            result.add(new QuestionImportPreviewResponse.DuplicateCandidate(
                    UUID.fromString(value.path("questionId").asString()),
                    value.path("versionNumber").asInt(),
                    value.path("similarity").asDouble(),
                    value.path("exactMatch").asBoolean(),
                    value.path("promptText").asString()));
        }
        return List.copyOf(result);
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("Question import data could not be encoded.", e);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable.", e);
        }
    }

    private record ImportInputRow(List<String> values, int rowNumber) {}
    private record ImportBatch(UUID id, String fileSha256, String status, Instant expiresAt) {}
    private record ImportStoredRow(
            int rowNumber, String payloadJson, String errorsJson,
            String duplicateCandidatesJson, String status) {}

    @Transactional
    public QuestionResponse create(QuestionUpsertRequest request) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_CREATE");
        requireNoNewLegacyTopicAssociations(request.topicIds());
        QuestionShareScope requestedScope = resolveShareScope(request.shareScope(), request.branchId());
        validateAcademicScope(request.subjectId(), request.classId(), "QUESTION_BANK_CREATE");
        validateCurriculumContext(caller.organizationId(), request);
        QuestionBankContentValidator.ValidatedContent content = validateContent(request);
        boolean directPublish = request.publishShared();
        if (directPublish) {
            requireOrganizationPermission("QUESTION_BANK_PUBLISH_SHARED");
            requireSharedScope(requestedScope);
        }
        QuestionUpsertRequest normalizedRequest = withScope(
                request, requestedScope, requestedScope == QuestionShareScope.BRANCH
                        ? resolveBranch(requestedScope, request.branchId()) : null);

        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setOrganizationId(caller.organizationId());
        question.setOwnerUserId(caller.userId());
        question.setCreatedBy(caller.userId());
        question.setShareScope(directPublish ? requestedScope : QuestionShareScope.PRIVATE);
        question.setBranchId(directPublish && requestedScope == QuestionShareScope.BRANCH
                ? resolveBranch(requestedScope, request.branchId()) : null);
        question = questionRepository.saveAndFlush(question);

        QuestionVersionStatus initialStatus = directPublish
                ? QuestionVersionStatus.APPROVED
                : requestedScope == QuestionShareScope.PRIVATE
                    ? QuestionVersionStatus.APPROVED
                    : QuestionVersionStatus.DRAFT;
        QuestionBankVersion version = buildVersion(
                question, null, 1, caller.userId(), normalizedRequest, requestedScope, content,
                initialStatus);
        if (initialStatus == QuestionVersionStatus.APPROVED) {
            version.setReviewedBy(caller.userId());
            version.setReviewedAt(Instant.now());
        }
        version = versionRepository.saveAndFlush(version);
        persistAssociations(
                caller.organizationId(), version.getId(), normalizedRequest, content, requestedScope, Set.of());
        audit(question, directPublish ? "QUESTION_SHARED_PUBLISHED" : "QUESTION_CREATED",
                "QUESTION_BANK_QUESTION", question.getId(), "version=" + version.getVersionNumber());
        return toResponse(question, version);
    }

    @Transactional(readOnly = true)
    public Page<QuestionResponse> search(
            UUID subjectId,
            UUID classId,
            QuestionType questionType,
            String difficulty,
            UUID topicId,
            String query,
            Pageable pageable) {
        return search(subjectId, classId, questionType, difficulty, topicId,
                null, null, null, null, null, query, pageable);
    }

    @Transactional(readOnly = true)
    public Page<QuestionResponse> search(
            UUID subjectId,
            UUID classId,
            QuestionType questionType,
            String difficulty,
            UUID topicId,
            UUID curriculumRevisionId,
            UUID curriculumWeekId,
            UUID curriculumItemId,
            String query,
            Pageable pageable) {
        return search(subjectId, classId, questionType, difficulty, topicId,
                null, null, curriculumRevisionId, curriculumWeekId, curriculumItemId, query, pageable);
    }

    @Transactional(readOnly = true)
    public Page<QuestionResponse> search(
            UUID subjectId,
            UUID classId,
            QuestionType questionType,
            String difficulty,
            UUID topicId,
            UUID academicSessionId,
            UUID termId,
            UUID curriculumRevisionId,
            UUID curriculumWeekId,
            UUID curriculumItemId,
            String query,
            Pageable pageable) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        if (subjectId != null) requireTenantSubject(subjectId);
        if (classId != null) requireTenantClass(classId);
        if (topicId != null) requireTopic(topicId);
        if (termId != null && academicSessionId == null) {
            throw new IllegalArgumentException("Select an academic session before filtering by term.");
        }
        if (curriculumRevisionId == null && (curriculumWeekId != null || curriculumItemId != null)
                || curriculumWeekId == null && curriculumItemId != null) {
            throw new IllegalArgumentException("Curriculum filters must follow revision, week, then item.");
        }
        if (curriculumRevisionId != null) {
            curriculumSchemeService.requireCurrentPublishedRevisionAccess(curriculumRevisionId);
            var revision = curriculumRevisionRepository.findByIdAndOrganizationId(
                    curriculumRevisionId, caller.organizationId())
                    .filter(value -> value.getStatus() == CurriculumSchemeStatus.PUBLISHED)
                    .orElseThrow(() -> new ResourceNotFoundException("Published curriculum revision not found."));
            if (subjectId != null && !subjectId.equals(revision.getSubjectId())
                    || classId != null && !classId.equals(revision.getClassId())
                    || academicSessionId != null && !academicSessionId.equals(revision.getAcademicSessionId())
                    || termId != null && !termId.equals(revision.getTermId())) {
                throw new ResourceNotFoundException("Published curriculum revision not found.");
            }
            validateCurriculumBlueprintContext(caller.organizationId(), curriculumRevisionId,
                    curriculumWeekId, curriculumItemId, revision.getSubjectId(), revision.getClassId(), null, null);
        }

        ResourceAccess scopes = authorizationService.getAccessibleResourceIds(
                caller.userId(), caller.organizationId(), caller.branchId(),
                "QUESTION_BANK_VIEW", ResourceType.QUESTION_BANK_QUESTION);
        Collection<UUID> scopeIds = scopes.resourceIds().isEmpty()
                ? List.of(EMPTY_SCOPE_SENTINEL) : scopes.resourceIds();
        String normalizedSearch = normalizeSearch(query);
        Page<QuestionBankQuestion> questions = questionRepository.searchVisible(
                caller.organizationId(), caller.userId(), caller.branchId(),
                hasOrganizationPermission("QUESTION_BANK_VIEW"),
                !scopes.resourceIds().isEmpty(), scopeIds,
                subjectId, classId, questionType, normalizeDifficultyFilter(difficulty),
                topicId, academicSessionId, termId,
                curriculumRevisionId, curriculumWeekId, curriculumItemId,
                academicSessionId != null || termId != null || curriculumRevisionId != null
                        || curriculumWeekId != null || curriculumItemId != null,
                normalizedSearch == null,
                normalizedSearch == null ? "%" : "%" + normalizedSearch.toLowerCase(Locale.ROOT) + "%",
                pageable);
        List<UUID> ids = questions.getContent().stream().map(QuestionBankQuestion::getId).toList();
        Map<UUID, List<QuestionBankVersion>> versionsByQuestion = versionRepository
                .findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(ids, caller.organizationId())
                .stream().collect(Collectors.groupingBy(QuestionBankVersion::getQuestionId));
        return questions.map(question -> {
            QuestionBankVersion version = visibleVersion(question, versionsByQuestion.getOrDefault(question.getId(), List.of()));
            return version == null ? null : toResponse(question, version);
        });
    }

    @Transactional(readOnly = true)
    public QuestionResponse get(UUID questionId) {
        QuestionBankQuestion question = loadQuestion(questionId);
        if (question.getArchivedAt() != null) throw new ResourceNotFoundException("Question not found");
        requireQuestionAccess(question, "QUESTION_BANK_VIEW", true);
        return toResponse(question, visibleVersion(question,
                versionRepository.findByQuestionIdOrderByVersionNumberDesc(questionId)));
    }

    @Transactional(readOnly = true)
    public List<QuestionResponse> versions(UUID questionId) {
        QuestionBankQuestion question = loadQuestion(questionId);
        if (question.getArchivedAt() != null) throw new ResourceNotFoundException("Question not found");
        Caller caller = caller();
        requireQuestionAccess(question, "QUESTION_BANK_VIEW", true);
        boolean canReview = hasPermission("QUESTION_BANK_REVIEW")
                && hasReviewTargetAccess(latestVersion(question), "QUESTION_BANK_REVIEW");
        return versionRepository.findByQuestionIdOrderByVersionNumberDesc(questionId).stream()
                .filter(v -> question.getOwnerUserId().equals(caller.userId())
                        || v.getStatus() == QuestionVersionStatus.APPROVED
                            && canViewApprovedVersion(v.getRequestedShareScope(), v.getRequestedBranchId())
                        || canReview && v.getStatus() == QuestionVersionStatus.SUBMITTED)
                .map(v -> toResponse(question, v))
                .toList();
    }

    @Transactional
    public QuestionResponse createVersion(UUID questionId, QuestionUpsertRequest request) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_UPDATE");
        QuestionBankQuestion question = loadQuestion(questionId);
        requireQuestionAccess(question, "QUESTION_BANK_UPDATE", true);
        if (question.getArchivedAt() != null) {
            throw new ConflictException("Archived questions cannot be edited; restore the question first.");
        }
        List<QuestionBankVersion> history = versionRepository.findByQuestionIdOrderByVersionNumberDesc(questionId);
        QuestionBankVersion previous = history.isEmpty() ? null : history.getFirst();
        if (previous == null || previous.getStatus() == QuestionVersionStatus.DRAFT
                || previous.getStatus() == QuestionVersionStatus.SUBMITTED) {
            throw new ConflictException("Resolve the current draft or review submission before creating another version.");
        }
        Set<UUID> previousTopicIds = readTopicIds(caller.organizationId(), previous.getId());
        Set<UUID> requestedTopicIds = request.topicIds() == null
                ? Set.of() : new java.util.LinkedHashSet<>(request.topicIds());
        if (!requestedTopicIds.equals(previousTopicIds)) {
            throw new AccessDeniedException(LEGACY_TOPIC_MANAGEMENT_DISABLED);
        }

        if (request.publishShared()) {
            throw new ConflictException(
                    "Editing an approved question creates a revision that must go through approval.");
        }
        QuestionShareScope requestedScope;
        if (question.getShareScope() != QuestionShareScope.PRIVATE) {
            requestedScope = question.getShareScope();
        } else {
            requestedScope = resolveShareScope(
                    request.shareScope() == null ? QuestionShareScope.PRIVATE : request.shareScope(),
                    request.branchId());
        }
        validateAcademicScope(request.subjectId(), request.classId(), "QUESTION_BANK_UPDATE");
        validateCurriculumContext(caller.organizationId(), request);
        QuestionBankContentValidator.ValidatedContent content = validateContent(request);
        QuestionUpsertRequest normalizedRequest = withScope(
                request, requestedScope, requestedScope == QuestionShareScope.BRANCH
                        ? resolveBranch(requestedScope,
                            request.branchId() == null ? question.getBranchId() : request.branchId()) : null);
        QuestionVersionStatus revisionStatus = requestedScope == QuestionShareScope.PRIVATE
                ? QuestionVersionStatus.APPROVED
                : QuestionVersionStatus.DRAFT;
        QuestionBankVersion version = buildVersion(
                question, previous.getId(), previous.getVersionNumber() + 1, caller.userId(),
                normalizedRequest, requestedScope, content,
                revisionStatus);
        if (revisionStatus == QuestionVersionStatus.APPROVED) {
            version.setReviewedBy(caller.userId());
            version.setReviewedAt(Instant.now());
        }
        version = versionRepository.saveAndFlush(version);
        persistAssociations(
                caller.organizationId(), version.getId(), normalizedRequest, content, requestedScope, previousTopicIds);
        questionRepository.save(question);
        audit(question, "QUESTION_VERSION_CREATED",
                "QUESTION_BANK_VERSION", version.getId(), "version=" + version.getVersionNumber());
        return toResponse(question, version);
    }

    @Transactional
    public QuestionResponse submit(UUID questionId, UUID versionId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_SHARE");
        QuestionBankQuestion question = loadQuestion(questionId);
        requireQuestionAccess(question, "QUESTION_BANK_SHARE", true);
        QuestionBankVersion version = loadVersion(question, versionId);
        if (version.getStatus() != QuestionVersionStatus.DRAFT) {
            throw new ConflictException("Only a draft version can be submitted. Create a new version to revise a rejected submission.");
        }
        if (!version.getCreatedBy().equals(caller.userId()) && !question.getOwnerUserId().equals(caller.userId())) {
            throw new AccessDeniedException("Only the version author or current owner can submit this version.");
        }
        requireSharedScope(version.getRequestedShareScope());
        assertShareTargetPermission(version.getRequestedShareScope(), version.getRequestedBranchId(),
                "QUESTION_BANK_SHARE");
        version.setStatus(QuestionVersionStatus.SUBMITTED);
        version.setSubmittedBy(caller.userId());
        version.setSubmittedAt(Instant.now());
        version.setReviewedAt(null);
        version.setReviewedBy(null);
        version.setReviewNote(null);
        versionRepository.save(version);
        audit(question, "QUESTION_SUBMITTED", "QUESTION_BANK_VERSION", version.getId(),
                "scope=" + version.getRequestedShareScope());
        return toResponse(question, version);
    }

    @Transactional(readOnly = true)
    public Page<QuestionResponse> reviewQueue(Pageable pageable) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_REVIEW");
        ResourceAccess scopes = authorizationService.getAccessibleResourceIds(
                caller.userId(), caller.organizationId(), caller.branchId(),
                "QUESTION_BANK_REVIEW", ResourceType.QUESTION_BANK_QUESTION);
        Collection<UUID> scopeIds = scopes.resourceIds().isEmpty()
                ? List.of(EMPTY_SCOPE_SENTINEL) : scopes.resourceIds();
        Page<QuestionBankVersion> pending = versionRepository.findReviewQueue(
                caller.organizationId(), caller.branchId(),
                hasOrganizationPermission("QUESTION_BANK_REVIEW"),
                caller.branchId() == null && hasOrganizationPermission("QUESTION_BANK_REVIEW"),
                scopes.unrestricted(),
                !scopes.resourceIds().isEmpty(), scopeIds, pageable);
        List<UUID> questionIds = pending.getContent().stream().map(QuestionBankVersion::getQuestionId).distinct().toList();
        Map<UUID, QuestionBankQuestion> questions = questionIds.isEmpty() ? Map.of()
                : questionRepository.findByIdInAndOrganizationId(questionIds, caller.organizationId()).stream()
                .collect(Collectors.toMap(QuestionBankQuestion::getId, Function.identity()));
        return pending.map(version -> {
            QuestionBankQuestion question = questions.get(version.getQuestionId());
            return question == null ? null : toResponse(question, version);
        });
    }

    @Transactional
    public QuestionResponse approve(UUID questionId, UUID versionId) {
        return review(questionId, versionId, QuestionVersionStatus.APPROVED, null);
    }

    @Transactional
    public QuestionResponse reject(UUID questionId, UUID versionId, QuestionReviewRequest request) {
        return review(questionId, versionId, QuestionVersionStatus.REJECTED, request.reason().trim());
    }

    private QuestionResponse review(UUID questionId, UUID versionId,
                                    QuestionVersionStatus decision, String reason) {
        Caller caller = caller();
        String permission = decision == QuestionVersionStatus.APPROVED
                ? "QUESTION_BANK_APPROVE" : "QUESTION_BANK_REJECT";
        requirePermission(permission);
        QuestionBankQuestion question = loadQuestion(questionId);
        QuestionBankVersion version = loadVersion(question, versionId);
        if (version.getStatus() != QuestionVersionStatus.SUBMITTED) {
            throw new ConflictException("Only a submitted version can be reviewed.");
        }
        if (version.getCreatedBy().equals(caller.userId())) {
            throw new AccessDeniedException("A question author cannot approve or reject their own submission.");
        }
        if (!hasReviewTargetAccess(version, permission)) {
            throw new AccessDeniedException("The submission is outside the reviewer's organization or branch scope.");
        }
        assertShareTargetPermission(version.getRequestedShareScope(), version.getRequestedBranchId(), permission);
        version.setStatus(decision);
        version.setReviewedBy(caller.userId());
        version.setReviewedAt(Instant.now());
        version.setReviewNote(reason);
        if (decision == QuestionVersionStatus.APPROVED) {
            applyShareScope(question, version.getRequestedShareScope(), version.getRequestedBranchId());
            questionRepository.save(question);
        }
        versionRepository.save(version);
        audit(question, decision == QuestionVersionStatus.APPROVED ? "QUESTION_APPROVED" : "QUESTION_REJECTED",
                "QUESTION_BANK_VERSION", version.getId(), reason == null ? "approved" : "reason=" + reason);
        return toResponse(question, version);
    }

    @Transactional
    public QuestionResponse archive(UUID questionId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_ARCHIVE");
        QuestionBankQuestion question = loadQuestion(questionId);
        requireQuestionAccess(question, "QUESTION_BANK_ARCHIVE", true);
        if (question.getArchivedAt() != null) return getInternal(question);
        if (Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM assessment_paper_snapshot_questions sq
                    JOIN question_bank_versions v ON v.id = sq.question_version_id
                    WHERE v.organization_id = ? AND v.question_id = ?
                )
                """, Boolean.class, caller.organizationId(), questionId))) {
            throw new ConflictException(
                    "A question used by a published assessment paper cannot be archived.");
        }
        if (!hasOrganizationPermission("QUESTION_BANK_ARCHIVE")
                && question.getOwnerUserId().equals(caller.userId())) {
            List<QuestionBankVersion> versions = versionRepository.findByQuestionIdOrderByVersionNumberDesc(questionId);
            if (versions.stream().anyMatch(v -> v.getStatus() == QuestionVersionStatus.APPROVED
                    || v.getStatus() == QuestionVersionStatus.SUBMITTED)) {
                throw new ConflictException("Only an unused draft question may be archived by its owner.");
            }
        }
        question.setArchivedAt(Instant.now());
        questionRepository.save(question);
        audit(question, "QUESTION_ARCHIVED", "QUESTION_BANK_QUESTION", question.getId(), null);
        return getInternal(question);
    }

    @Transactional
    public QuestionResponse restore(UUID questionId) {
        requirePermission("QUESTION_BANK_RESTORE");
        QuestionBankQuestion question = loadQuestion(questionId);
        if (!hasOrganizationPermission("QUESTION_BANK_RESTORE")) {
            requireQuestionAccess(question, "QUESTION_BANK_RESTORE", true);
        }
        if (question.getArchivedAt() == null) return getInternal(question);
        question.setArchivedAt(null);
        questionRepository.save(question);
        audit(question, "QUESTION_RESTORED", "QUESTION_BANK_QUESTION", question.getId(), null);
        return getInternal(question);
    }

    @Transactional
    public QuestionResponse reassign(UUID questionId, QuestionReassignRequest request) {
        requireOrganizationPermission("QUESTION_BANK_REASSIGN");
        Caller caller = caller();
        QuestionBankQuestion question = loadQuestion(questionId);
        User newOwner = userRepository.findByIdAndOrganizationId(request.newOwnerUserId(), caller.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question owner not found"));
        UUID previousOwnerId = question.getOwnerUserId();
        question.setOwnerUserId(newOwner.getId());
        questionRepository.save(question);
        audit(question, "QUESTION_OWNER_REASSIGNED", "QUESTION_BANK_QUESTION", question.getId(),
                "previous_owner=" + previousOwnerId + "; new_owner=" + newOwner.getId());
        return getInternal(question);
    }

    @Transactional(readOnly = true)
    public List<QuestionTopicResponse> topics(UUID subjectId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        if (subjectId != null) requireTenantSubject(subjectId);
        UUID activeBranch = caller.branchId();
        return topicRepository.findByOrganizationIdOrderByNameAsc(caller.organizationId()).stream()
                .filter(topic -> topic.getBranchId() == null || topic.getBranchId().equals(activeBranch)
                        || activeBranch == null && hasOrganizationPermission("QUESTION_BANK_VIEW"))
                .filter(topic -> subjectId == null || topic.getSubjectId() == null
                        || subjectId.equals(topic.getSubjectId()))
                .map(topic -> new QuestionTopicResponse(topic.getId(), topic.getBranchId(), topic.getSubjectId(),
                        topic.getName(), topic.getTopicKind(), topic.getCreatedAt(), topic.getArchivedAt() != null))
                .toList();
    }

    @Transactional
    public QuestionTopicResponse createTopic(QuestionTopicRequest request) {
        requireOrganizationPermission("QUESTION_BANK_TOPIC_MANAGE");
        throw new AccessDeniedException(LEGACY_TOPIC_MANAGEMENT_DISABLED);
    }

    @Transactional
    public QuestionTopicResponse archiveTopic(UUID topicId) {
        requireOrganizationPermission("QUESTION_BANK_TOPIC_MANAGE");
        throw new AccessDeniedException(LEGACY_TOPIC_MANAGEMENT_DISABLED);
    }

    @Transactional(readOnly = true)
    public List<QuestionDifficultyResponse> difficulties() {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        List<QuestionDifficultyResponse> standard = List.of(
                new QuestionDifficultyResponse(null, "Easy", true),
                new QuestionDifficultyResponse(null, "Medium", true),
                new QuestionDifficultyResponse(null, "Hard", true));
        List<QuestionDifficultyResponse> custom = difficultyRepository
                .findByOrganizationIdAndArchivedAtIsNullOrderByLabelAsc(caller.organizationId()).stream()
                .map(d -> new QuestionDifficultyResponse(d.getId(), d.getLabel(), false))
                .toList();
        List<QuestionDifficultyResponse> results = new ArrayList<>(standard);
        results.addAll(custom);
        return List.copyOf(results);
    }

    @Transactional
    public QuestionDifficultyResponse createDifficulty(QuestionDifficultyRequest request) {
        requireOrganizationPermission("QUESTION_BANK_DIFFICULTY_MANAGE");
        Caller caller = caller();
        String label = request.label().trim();
        if (STANDARD_DIFFICULTIES.contains(label.toUpperCase(Locale.ROOT))) {
            throw new ConflictException("Easy, Medium and Hard are standard difficulty levels.");
        }
        if (difficultyRepository.existsByOrganizationIdAndLabelIgnoreCaseAndArchivedAtIsNull(
                caller.organizationId(), label)) {
            throw new ConflictException("A difficulty label with this name already exists.");
        }
        QuestionBankDifficulty difficulty = new QuestionBankDifficulty();
        difficulty.setOrganizationId(caller.organizationId());
        difficulty.setLabel(label);
        difficulty.setCreatedBy(caller.userId());
        difficulty = difficultyRepository.saveAndFlush(difficulty);
        audit(null, "QUESTION_DIFFICULTY_CREATED", "QUESTION_BANK_DIFFICULTY", difficulty.getId(),
                "label=" + label);
        return new QuestionDifficultyResponse(difficulty.getId(), difficulty.getLabel(), false);
    }

    @Transactional
    public QuestionDifficultyResponse archiveDifficulty(UUID difficultyId) {
        requireOrganizationPermission("QUESTION_BANK_DIFFICULTY_MANAGE");
        Caller caller = caller();
        QuestionBankDifficulty difficulty = difficultyRepository
                .findByIdAndOrganizationIdAndArchivedAtIsNull(difficultyId, caller.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Difficulty label not found"));
        if (difficulty.getArchivedAt() == null) {
            difficulty.setArchivedAt(Instant.now());
            difficultyRepository.save(difficulty);
            audit(null, "QUESTION_DIFFICULTY_ARCHIVED", "QUESTION_BANK_DIFFICULTY", difficulty.getId(), null);
        }
        return new QuestionDifficultyResponse(difficulty.getId(), difficulty.getLabel(), false);
    }

    @Transactional
    public com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse uploadMedia(
            MultipartFile file, String name) {
        requirePermission("QUESTION_BANK_CREATE");
        return assetService.uploadQuestionMedia(file, name, BranchContext.getBranchId());
    }

    @Transactional(readOnly = true)
    public AssetContent mediaContent(UUID assetId) {
        Caller caller = caller();
        requirePermission("QUESTION_BANK_VIEW");
        Asset asset = assetRepository.findByIdAndOrganizationId(assetId, caller.organizationId())
                .filter(a -> a.getCategory() == AssetCategory.QUESTION_MEDIA)
                .orElseThrow(() -> new ResourceNotFoundException("Question media not found"));
        List<MediaQuestionAccess> references = jdbcTemplate.query("""
                SELECT DISTINCT q.id, v.status, v.created_by,
                                v.requested_share_scope, v.requested_branch_id
                FROM question_bank_version_media m
                JOIN question_bank_versions v
                  ON v.organization_id = m.organization_id AND v.id = m.version_id
                JOIN question_bank_questions q
                  ON q.organization_id = v.organization_id AND q.id = v.question_id
                WHERE m.organization_id = ? AND m.asset_id = ?
                """, (rs, row) -> new MediaQuestionAccess(
                rs.getObject("id", UUID.class),
                QuestionVersionStatus.valueOf(rs.getString("status")),
                rs.getObject("created_by", UUID.class),
                QuestionShareScope.valueOf(rs.getString("requested_share_scope")),
                rs.getObject("requested_branch_id", UUID.class)), caller.organizationId(), assetId);
        boolean allowed = references.stream().anyMatch(reference -> {
            QuestionBankQuestion question = questionRepository
                    .findByIdAndOrganizationId(reference.questionId(), caller.organizationId()).orElse(null);
            return question != null && question.getArchivedAt() == null
                    && (reference.status() == QuestionVersionStatus.APPROVED
                        && canAccessQuestion(question, "QUESTION_BANK_VIEW")
                        && canViewApprovedVersion(reference.requestedShareScope(), reference.requestedBranchId())
                        && question.getOwnerUserId().equals(caller.userId())
                        || question.getOwnerUserId().equals(caller.userId())
                        || reference.status() == QuestionVersionStatus.SUBMITTED
                        && hasPermission("QUESTION_BANK_REVIEW")
                        && hasReviewTargetAccess(reference.requestedShareScope(),
                            reference.requestedBranchId(), "QUESTION_BANK_REVIEW"));
        });
        if (!allowed) throw new ResourceNotFoundException("Question media not found");
        return assetService.contentOf(asset);
    }

    @Transactional(readOnly = true)
    public AssetContent paperMediaContent(UUID questionVersionId, UUID assetId, UUID organizationId) {
        Caller caller = caller();
        if (!caller.organizationId().equals(organizationId)) {
            throw new ResourceNotFoundException("Question media not found");
        }
        Boolean referenced = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM assessment_paper_snapshot_questions sq
                    JOIN question_bank_version_media m
                      ON m.organization_id = ? AND m.version_id = sq.question_version_id
                    WHERE sq.question_version_id = ? AND m.asset_id = ?
                )
                """, Boolean.class, organizationId, questionVersionId, assetId);
        if (!Boolean.TRUE.equals(referenced)) {
            throw new ResourceNotFoundException("Question media not found");
        }
        Asset asset = assetRepository.findByIdAndOrganizationId(assetId, organizationId)
                .filter(value -> value.getCategory() == AssetCategory.QUESTION_MEDIA)
                .orElseThrow(() -> new ResourceNotFoundException("Question media not found"));
        return assetService.contentOf(asset);
    }

    private QuestionBankVersion buildVersion(
            QuestionBankQuestion question,
            UUID previousVersionId,
            int versionNumber,
            UUID authorId,
            QuestionUpsertRequest request,
            QuestionShareScope requestedScope,
            QuestionBankContentValidator.ValidatedContent content,
            QuestionVersionStatus status) {
        QuestionBankVersion version = new QuestionBankVersion();
        version.setOrganizationId(question.getOrganizationId());
        version.setQuestionId(question.getId());
        version.setVersionNumber(versionNumber);
        version.setPreviousVersionId(previousVersionId);
        version.setQuestionType(request.questionType());
        version.setSubjectId(request.subjectId());
        version.setClassId(request.classId());
        if (request.curriculumContext() != null) {
            version.setCurriculumSchemeRevisionId(request.curriculumContext().revisionId());
            version.setCurriculumWeekId(request.curriculumContext().weekId());
            version.setCurriculumItemId(request.curriculumContext().itemId());
            var revision = curriculumRevisionRepository.findByIdAndOrganizationId(
                            request.curriculumContext().revisionId(), question.getOrganizationId())
                    .orElseThrow(() -> new IllegalArgumentException("The selected curriculum revision was not found."));
            version.setAcademicSessionId(revision.getAcademicSessionId());
            version.setTermId(revision.getTermId());
        }
        version.setMaxMarks(request.maxMarks());
        version.setDifficulty(normalizeDifficulty(request.difficulty(), question.getOrganizationId()));
        version.setPromptJson(content.prompt().toString());
        version.setOptionsJson(content.options().toString());
        version.setAnswerKeyJson(content.answerKey() == null || content.answerKey().isNull()
                ? null : content.answerKey().toString());
        version.setMarkingRulesJson(content.markingRules().toString());
        version.setTagsJson(serializeTags(request.tags()));
        version.setTagsText(String.join(" ", normalizeTags(request.tags())));
        version.setPromptText(content.promptText());
        version.setPromptHash(content.promptHash());
        version.setStatus(status);
        version.setRequestedShareScope(requestedScope);
        version.setRequestedBranchId(requestedScope == QuestionShareScope.BRANCH
                ? resolveBranch(requestedScope, request.branchId()) : null);
        version.setCreatedBy(authorId);
        return version;
    }

    private void persistAssociations(
            UUID organizationId,
            UUID versionId,
            QuestionUpsertRequest request,
            QuestionBankContentValidator.ValidatedContent content,
            QuestionShareScope shareScope,
            Set<UUID> preservedLegacyTopicIds) {
        validateQuestionReferences(organizationId, request, content, shareScope, preservedLegacyTopicIds);
        Set<UUID> topicIds = request.topicIds() == null ? Set.of() : request.topicIds();
        for (UUID topicId : topicIds) {
            jdbcTemplate.update("""
                    INSERT INTO question_bank_version_topics (organization_id, version_id, topic_id)
                    VALUES (?, ?, ?)
                    """, organizationId, versionId, topicId);
        }
        List<QuestionMediaReferenceRequest> media = request.media() == null ? List.of() : request.media();
        for (QuestionMediaReferenceRequest reference : media) {
            jdbcTemplate.update("""
                    INSERT INTO question_bank_version_media
                        (organization_id, version_id, asset_id, media_role, sort_order)
                    VALUES (?, ?, ?, ?, ?)
                    """, organizationId, versionId, reference.assetId(), reference.role().name(), reference.sortOrder());
        }
    }

    private void validateCurriculumContext(UUID organizationId, QuestionUpsertRequest request) {
        if (request.curriculumContext() == null) return;
        var context = request.curriculumContext();
        curriculumSchemeService.requireCurrentPublishedRevisionAccess(context.revisionId());
        var revision = curriculumRevisionRepository
                .findByIdAndOrganizationId(context.revisionId(), organizationId)
                .filter(value -> value.getStatus() == CurriculumSchemeStatus.PUBLISHED)
                .filter(value -> value.getClassId().equals(request.classId())
                        && value.getSubjectId().equals(request.subjectId())
                        && (context.academicSessionId() == null
                            || context.academicSessionId().equals(value.getAcademicSessionId()))
                        && (context.termId() == null || context.termId().equals(value.getTermId())))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Curriculum context must reference the published scheme for the selected class, subject, session and term."));
        boolean weekInRevision = curriculumWeekRepository
                .findByOrganizationIdAndRevisionIdOrderByWeekOrder(organizationId, revision.getId())
                .stream().anyMatch(week -> week.getId().equals(context.weekId()));
        if (!weekInRevision) {
            throw new IllegalArgumentException("The selected curriculum week is outside the scheme revision.");
        }
        var item = curriculumItemRepository.findByIdAndOrganizationId(context.itemId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("The selected curriculum item was not found."));
        if (!revision.getId().equals(item.getRevisionId())
                || !context.weekId().equals(item.getWeekId())) {
            throw new IllegalArgumentException("The selected curriculum item is outside the selected week.");
        }
    }

    private void validateQuestionReferences(
            UUID organizationId,
            QuestionUpsertRequest request,
            QuestionBankContentValidator.ValidatedContent content,
            QuestionShareScope shareScope) {
        validateQuestionReferences(organizationId, request, content, shareScope, Set.of());
    }

    private void validateQuestionReferences(
            UUID organizationId,
            QuestionUpsertRequest request,
            QuestionBankContentValidator.ValidatedContent content,
            QuestionShareScope shareScope,
            Set<UUID> preservedLegacyTopicIds) {
        Set<UUID> topicIds = request.topicIds() == null ? Set.of() : request.topicIds();
        if (topicIds.size() > 20) throw new IllegalArgumentException("A question may have at most 20 topics.");
        if (!topicIds.equals(preservedLegacyTopicIds)) {
            throw new AccessDeniedException(LEGACY_TOPIC_MANAGEMENT_DISABLED);
        }

        List<QuestionMediaReferenceRequest> media = request.media() == null ? List.of() : request.media();
        if (media.size() > 20) throw new IllegalArgumentException("A question may reference at most 20 media assets.");
        Set<UUID> mediaIds = new LinkedHashSet<>();
        for (QuestionMediaReferenceRequest reference : media) {
            if (reference == null || reference.assetId() == null || reference.role() == null
                    || reference.sortOrder() < 0) {
                throw new IllegalArgumentException("Question media references need an asset, role and non-negative sort order.");
            }
            if (!mediaIds.add(reference.assetId())) {
                throw new IllegalArgumentException("Question media references must be unique.");
            }
            Asset asset = assetRepository.findByIdAndOrganizationId(reference.assetId(), organizationId)
                    .filter(a -> a.getCategory() == AssetCategory.QUESTION_MEDIA)
                    .orElseThrow(() -> new ResourceNotFoundException("Question media not found"));
            validateAssetForQuestion(asset, reference, shareScope, request.branchId());
        }

        Set<UUID> embedded = new LinkedHashSet<>();
        for (JsonNode block : content.prompt().get("blocks")) {
            if ("media".equals(block.path("type").asString())) {
                embedded.add(UUID.fromString(block.path("assetId").asString()));
            }
        }
        if (!mediaIds.containsAll(embedded)) {
            throw new IllegalArgumentException("Every embedded media block must reference a listed INLINE media asset.");
        }
        for (UUID id : embedded) {
            QuestionMediaReferenceRequest reference = media.stream()
                    .filter(m -> m.assetId().equals(id)).findFirst().orElseThrow();
            if (reference.role() != QuestionMediaRole.INLINE) {
                throw new IllegalArgumentException("Embedded media blocks must use the INLINE media role.");
            }
        }
    }

    private void validateAssetForQuestion(Asset asset, QuestionMediaReferenceRequest reference,
                                          QuestionShareScope scope, UUID targetBranch) {
        if (asset.getContentType() == null) {
            throw new IllegalArgumentException("The question media asset has no validated content type.");
        }
        String contentType = asset.getContentType().toLowerCase(Locale.ROOT);
        boolean supported = switch (reference.role()) {
            case INLINE -> contentType.startsWith("image/");
            case AUDIO -> contentType.startsWith("audio/");
            case VIDEO -> contentType.startsWith("video/");
            case ATTACHMENT -> contentType.equals("application/pdf") || contentType.equals("text/plain");
        };
        if (!supported) throw new IllegalArgumentException("The media file type does not match its question media role.");
        UUID assetBranch = asset.getBranchId();
        UUID resolvedTargetBranch = scope == QuestionShareScope.BRANCH
                ? resolveBranch(scope, targetBranch) : null;
        if (assetBranch != null && (scope == QuestionShareScope.ORGANIZATION
                || resolvedTargetBranch != null && !resolvedTargetBranch.equals(assetBranch))) {
            throw new IllegalArgumentException("A branch-restricted asset cannot be shared outside its branch.");
        }
    }

    private QuestionBankContentValidator.ValidatedContent validateContent(QuestionUpsertRequest request) {
        normalizeTags(request.tags());
        QuestionBankContentValidator.ValidatedContent content = contentValidator.validate(request);
        if (request.answerKey() != null && !request.answerKey().isNull()
                || request.markingRules() != null && request.markingRules().has("rubric")) {
            requirePermission("QUESTION_BANK_ANSWER_KEY_VIEW");
        }
        if (request.markingRules() != null && request.markingRules().has("negativeMarking")
                && request.markingRules().get("negativeMarking").isNumber()
                && request.markingRules().get("negativeMarking").decimalValue().signum() > 0) {
            requireOrganizationPermission("QUESTION_BANK_NEGATIVE_MARKING_CONFIGURE");
        }
        return content;
    }

    private static QuestionUpsertRequest withScope(
            QuestionUpsertRequest request, QuestionShareScope scope, UUID branchId) {
        return new QuestionUpsertRequest(
                request.questionType(), request.subjectId(), request.classId(), request.maxMarks(),
                request.difficulty(), request.prompt(), request.options(), request.answerKey(),
                request.markingRules(), request.tags(), request.topicIds(), request.media(),
                scope, branchId, request.publishShared(), request.curriculumContext());
    }

    private void validateAcademicScope(UUID subjectId, UUID classId, String permission) {
        requireTenantSubject(subjectId);
        requireResourceAccess(permission, ResourceType.SUBJECT, subjectId);
        if (classId != null) {
            requireTenantClass(classId);
            requireResourceAccess(permission, ResourceType.CLASS, classId);
        }
    }

    private Subject requireTenantSubject(UUID subjectId) {
        return subjectRepository.findByIdAndOrganizationId(subjectId, caller().organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject not found"));
    }

    private Classes requireTenantClass(UUID classId) {
        return classesRepository.findByIdAndOrganizationId(classId, caller().organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private QuestionBankTopic requireTopic(UUID topicId) {
        return topicRepository.findByIdAndOrganizationId(topicId, caller().organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question topic not found"));
    }

    private static void requireNoNewLegacyTopicAssociations(Set<UUID> topicIds) {
        if (topicIds != null && !topicIds.isEmpty()) {
            throw new AccessDeniedException(LEGACY_TOPIC_MANAGEMENT_DISABLED);
        }
    }

    private void requireTenantBranch(UUID branchId) {
        if (branchRepository.findByIdAndOrganizationId(branchId, caller().organizationId()).isEmpty()) {
            throw new ResourceNotFoundException("Branch not found");
        }
    }

    private QuestionShareScope resolveShareScope(QuestionShareScope requested, UUID requestedBranchId) {
        QuestionShareScope scope = requested == null ? QuestionShareScope.PRIVATE : requested;
        if (scope == QuestionShareScope.ORGANIZATION) {
            requireOrganizationPermission("QUESTION_BANK_SHARE");
        } else if (scope == QuestionShareScope.BRANCH) {
            UUID branchId = resolveBranch(scope, requestedBranchId);
            requireTenantBranch(branchId);
        } else if (requestedBranchId != null) {
            throw new IllegalArgumentException("A private question cannot specify a sharing branch.");
        }
        return scope;
    }

    private UUID resolveBranch(QuestionShareScope scope, UUID requestedBranchId) {
        if (scope != QuestionShareScope.BRANCH) return null;
        UUID activeBranch = BranchContext.getBranchId();
        UUID target = requestedBranchId == null ? activeBranch : requestedBranchId;
        if (target == null) throw new IllegalArgumentException("A branch-shared question needs a target branch.");
        if (activeBranch != null && !activeBranch.equals(target)
                && !hasOrganizationPermission("QUESTION_BANK_SHARE")) {
            throw new AccessDeniedException("A branch-scoped user may share only within the active branch.");
        }
        return target;
    }

    private void requireSharedScope(QuestionShareScope scope) {
        if (scope == null || scope == QuestionShareScope.PRIVATE) {
            throw new IllegalArgumentException("A shared question must target a branch or the organization.");
        }
    }

    private void assertShareTargetPermission(QuestionShareScope scope, UUID branchId, String permission) {
        if (scope == QuestionShareScope.ORGANIZATION) {
            requireOrganizationPermission(permission);
            return;
        }
        if (scope == QuestionShareScope.BRANCH) {
            if (branchId == null) throw new IllegalArgumentException("A branch share needs a branch.");
            if (BranchContext.getBranchId() != null && BranchContext.getBranchId().equals(branchId)
                    && hasPermission(permission)) return;
            if (!hasOrganizationPermission(permission)) {
                throw new AccessDeniedException("The requested branch is outside the user's permission scope.");
            }
        }
    }

    private void applyShareScope(QuestionBankQuestion question, QuestionShareScope scope, UUID branchId) {
        requireSharedScope(scope);
        question.setShareScope(scope);
        question.setBranchId(scope == QuestionShareScope.BRANCH
                ? resolveBranch(scope, branchId) : null);
    }

    private boolean hasReviewTargetAccess(QuestionBankVersion version, String permission) {
        if (version == null) return false;
        return hasReviewTargetAccess(version.getRequestedShareScope(),
                version.getRequestedBranchId(), permission);
    }

    private boolean hasReviewTargetAccess(
            QuestionShareScope scope, UUID branchId, String permission) {
        if (scope == QuestionShareScope.ORGANIZATION) {
            return hasOrganizationPermission(permission);
        }
        if (scope == QuestionShareScope.BRANCH && branchId != null) {
            UUID active = BranchContext.getBranchId();
            if (active != null && active.equals(branchId) && hasPermission(permission)) return true;
            return hasOrganizationPermission(permission);
        }
        return false;
    }

    private boolean canViewApprovedVersion(QuestionShareScope scope, UUID branchId) {
        if (scope == QuestionShareScope.ORGANIZATION) return true;
        if (scope != QuestionShareScope.BRANCH || branchId == null) return false;
        UUID activeBranch = BranchContext.getBranchId();
        return hasOrganizationPermission("QUESTION_BANK_VIEW")
                || activeBranch != null && activeBranch.equals(branchId);
    }

    private QuestionBankQuestion loadQuestion(UUID questionId) {
        return questionRepository.findByIdAndOrganizationId(questionId, caller().organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
    }

    private QuestionBankVersion loadVersion(QuestionBankQuestion question, UUID versionId) {
        return versionRepository.findByIdAndQuestionIdAndOrganizationId(
                        versionId, question.getId(), caller().organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question version not found"));
    }

    private QuestionBankVersion latestVersion(QuestionBankQuestion question) {
        return versionRepository.findByQuestionIdOrderByVersionNumberDesc(question.getId())
                .stream().findFirst().orElse(null);
    }

    private QuestionBankVersion visibleVersion(QuestionBankQuestion question, List<QuestionBankVersion> versions) {
        if (versions == null || versions.isEmpty()) return null;
        Caller caller = caller();
        if (question.getOwnerUserId().equals(caller.userId())) return versions.getFirst();
        if (hasPermission("QUESTION_BANK_REVIEW")) {
            QuestionBankVersion submitted = versions.stream()
                    .filter(v -> v.getStatus() == QuestionVersionStatus.SUBMITTED)
                    .filter(v -> hasReviewTargetAccess(v, "QUESTION_BANK_REVIEW"))
                    .findFirst().orElse(null);
            if (submitted != null) return submitted;
        }
        return versions.stream().filter(v -> v.getStatus() == QuestionVersionStatus.APPROVED)
                .filter(v -> canViewApprovedVersion(v.getRequestedShareScope(), v.getRequestedBranchId()))
                .findFirst().orElse(null);
    }

    private void requireQuestionAccess(QuestionBankQuestion question, String permission, boolean allowOwner) {
        requirePermission(permission);
        if (!canAccessQuestion(question, permission)
                && !(allowOwner && question.getOwnerUserId().equals(caller().userId()))) {
            throw new ResourceNotFoundException("Question not found");
        }
    }

    private boolean canAccessQuestion(QuestionBankQuestion question, String permission) {
        Caller caller = caller();
        if (question.getOwnerUserId().equals(caller.userId())) return true;
        if (question.getShareScope() == QuestionShareScope.ORGANIZATION) return true;
        if (question.getShareScope() == QuestionShareScope.BRANCH) {
            UUID branchId = caller.branchId();
            if (branchId != null && branchId.equals(question.getBranchId())) return true;
            if (hasOrganizationPermission(permission)) return true;
        }
        return hasScopedQuestionAccess(question.getId(), permission);
    }

    private boolean hasScopedQuestionAccess(UUID questionId, String permission) {
        Caller caller = caller();
        ResourceAccess access = authorizationService.getAccessibleResourceIds(
                caller.userId(), caller.organizationId(), caller.branchId(),
                permission, ResourceType.QUESTION_BANK_QUESTION);
        return access.resourceIds().contains(questionId);
    }

    private void requireQuestionAction(QuestionBankQuestion question, String permission, boolean allowOwner) {
        requirePermission(permission);
        if (!canQuestionAction(question, permission, allowOwner)) {
            throw new AccessDeniedException("The question is outside the user's permission scope.");
        }
    }

    private void requireQuestionAccess(QuestionBankQuestion question, String permission, boolean allowOwner,
                                       boolean archivedAllowed) {
        requireQuestionAccess(question, permission, allowOwner);
        if (!archivedAllowed && question.getArchivedAt() != null) {
            throw new ResourceNotFoundException("Question not found");
        }
    }

    private boolean canQuestionAction(QuestionBankQuestion question, String permission, boolean allowOwner) {
        Caller caller = caller();
        if (allowOwner && question.getOwnerUserId().equals(caller.userId())) return true;
        ResourceAccess access = authorizationService.getAccessibleResourceIds(
                caller.userId(), caller.organizationId(), caller.branchId(),
                permission, ResourceType.QUESTION_BANK_QUESTION);
        if (access.resourceIds().contains(question.getId())) return true;
        return access.unrestricted() && question.getShareScope() != QuestionShareScope.PRIVATE;
    }

    private void requireResourceAccess(String permission, ResourceType type, UUID id) {
        Caller caller = caller();
        if (!authorizationService.hasResourceAccess(
                caller.userId(), caller.organizationId(), caller.branchId(), permission, type, id)) {
            throw new AccessDeniedException("The academic resource is outside the user's permission scope.");
        }
    }

    private void requirePermission(String permission) {
        caller();
        if (!hasPermission(permission)) throw new AccessDeniedException("Permission required: " + permission);
    }

    private void requireOrganizationPermission(String permission) {
        caller();
        if (!hasOrganizationPermission(permission)) {
            throw new AccessDeniedException("Organization-scoped permission required: " + permission);
        }
    }

    private boolean hasPermission(String permission) {
        return authorizationEvaluator.hasPermission(
                SecurityContextHolder.getContext().getAuthentication(), permission);
    }

    private boolean hasOrganizationPermission(String permission) {
        return authorizationEvaluator.hasOrganizationPermission(
                SecurityContextHolder.getContext().getAuthentication(), permission);
    }

    private Caller caller() {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        UUID tenantId = TenantContext.getOrganizationId();
        if (user == null || user.userId() == null || user.organizationId() == null
                || tenantId == null || !tenantId.equals(user.organizationId())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated school context is required.");
        }
        return new Caller(user.userId(), user.organizationId(), BranchContext.getBranchId());
    }

    private String normalizeDifficulty(String difficulty, UUID organizationId) {
        if (difficulty == null || difficulty.isBlank()) return null;
        String normalized = difficulty.trim();
        String upper = normalized.toUpperCase(Locale.ROOT);
        if (STANDARD_DIFFICULTIES.contains(upper)) return upper;
        return difficultyRepository.findByOrganizationIdAndArchivedAtIsNullOrderByLabelAsc(organizationId).stream()
                .map(QuestionBankDifficulty::getLabel)
                .filter(label -> label.equalsIgnoreCase(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown question difficulty label."));
    }

    private String normalizeDifficultyFilter(String difficulty) {
        return difficulty == null || difficulty.isBlank()
                ? null
                : difficulty.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeSearch(String search) {
        if (search == null || search.isBlank()) return null;
        String normalized = search.trim();
        if (normalized.length() > 120) throw new IllegalArgumentException("Question search must be 120 characters or fewer.");
        return normalized;
    }

    private String serializeTags(Set<String> tags) {
        try {
            return objectMapper.writeValueAsString(normalizeTags(tags));
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not encode question tags", e);
        }
    }

    private List<String> normalizeTags(Set<String> tags) {
        if (tags == null) return List.of();
        if (tags.size() > 30) throw new IllegalArgumentException("A question may have at most 30 tags.");
        if (tags.stream().anyMatch(tag -> tag == null || tag.isBlank() || tag.trim().length() > 50)) {
            throw new IllegalArgumentException("Question tags must be non-empty and 50 characters or fewer.");
        }
        return tags.stream()
                .map(String::trim)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private QuestionResponse toResponse(QuestionBankQuestion question, QuestionBankVersion version) {
        if (version == null) throw new ResourceNotFoundException("Question version not found");
        boolean owner = question.getOwnerUserId().equals(caller().userId());
        boolean canViewAnswerKey = hasPermission("QUESTION_BANK_ANSWER_KEY_VIEW")
                && (owner || canQuestionAction(question, "QUESTION_BANK_ANSWER_KEY_VIEW", false)
                    || version.getStatus() == QuestionVersionStatus.SUBMITTED
                        && hasPermission("QUESTION_BANK_REVIEW")
                        && hasReviewTargetAccess(version, "QUESTION_BANK_ANSWER_KEY_VIEW"));
        JsonNode answerKey = null;
        JsonNode markingRules = null;
        if (version.getAnswerKeyJson() != null && canViewAnswerKey) {
            answerKey = readJson(version.getAnswerKeyJson());
        }
        if (canViewAnswerKey) markingRules = readJson(version.getMarkingRulesJson());
        return new QuestionResponse(
                question.getId(), question.getOwnerUserId(), question.getCreatedBy(),
                question.getShareScope(), question.getBranchId(), question.getArchivedAt() != null,
                version.getVersionNumber(), version.getId(), version.getQuestionType(),
                version.getSubjectId(), version.getClassId(), version.getMaxMarks(),
                version.getDifficulty(), readJson(version.getPromptJson()), readJson(version.getOptionsJson()),
                answerKey, markingRules, readTags(version.getTagsJson()),
                readTopicIds(question.getOrganizationId(), version.getId()),
                readMedia(question.getOrganizationId(), version.getId()), version.getStatus(),
                version.getCreatedBy(), version.getSubmittedBy(), version.getSubmittedAt(),
                version.getReviewedBy(), version.getReviewedAt(), version.getReviewNote(),
                question.getCreatedAt(), question.getUpdatedAt(), version.getAcademicSessionId(),
                version.getTermId(), version.getCurriculumSchemeRevisionId(), version.getCurriculumWeekId(),
                version.getCurriculumItemId());
    }

    private JsonNode readJson(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalStateException("Stored question JSON is invalid", e);
        }
    }

    private Set<String> readTags(String value) {
        JsonNode tags = readJson(value);
        if (!tags.isArray()) throw new IllegalStateException("Stored question tags are invalid");
        Set<String> results = new LinkedHashSet<>();
        tags.forEach(tag -> {
            if (!tag.isString()) throw new IllegalStateException("Stored question tag is invalid");
            results.add(tag.asString());
        });
        return Set.copyOf(results);
    }

    private Set<UUID> readTopicIds(UUID organizationId, UUID versionId) {
        return Set.copyOf(jdbcTemplate.queryForList("""
                SELECT topic_id FROM question_bank_version_topics
                WHERE organization_id = ? AND version_id = ?
                ORDER BY topic_id
                """, UUID.class, organizationId, versionId));
    }

    private List<QuestionMediaReferenceRequest> readMedia(UUID organizationId, UUID versionId) {
        return jdbcTemplate.query("""
                SELECT asset_id, media_role, sort_order
                FROM question_bank_version_media
                WHERE organization_id = ? AND version_id = ?
                ORDER BY sort_order, asset_id
                """, (rs, row) -> new QuestionMediaReferenceRequest(
                rs.getObject("asset_id", UUID.class),
                QuestionMediaRole.valueOf(rs.getString("media_role")),
                rs.getInt("sort_order")), organizationId, versionId);
    }

    private List<QuestionBankVersion> latestVersions(List<QuestionBankVersion> versions) {
        return versions.stream().sorted(Comparator.comparingInt(QuestionBankVersion::getVersionNumber).reversed()).toList();
    }

    private QuestionResponse getInternal(QuestionBankQuestion question) {
        return toResponse(question, latestVersion(question));
    }

    private QuestionTopicResponse toTopicResponse(QuestionBankTopic topic) {
        return new QuestionTopicResponse(topic.getId(), topic.getBranchId(), topic.getSubjectId(),
                topic.getName(), topic.getTopicKind(), topic.getCreatedAt(), topic.getArchivedAt() != null);
    }

    private void audit(QuestionBankQuestion question, String action, String entityType, UUID entityId, String details) {
        Caller caller = caller();
        User actor = userRepository.findByIdAndOrganizationId(caller.userId(), caller.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Question author not found"));
        UUID branchId = question == null ? BranchContext.getBranchId() : question.getBranchId();
        auditService.record(actor, branchId, action, entityType, entityId, details);
    }

    private record Caller(UUID userId, UUID organizationId, UUID branchId) {}
    private record MediaQuestionAccess(
            UUID questionId, QuestionVersionStatus status, UUID createdBy,
            QuestionShareScope requestedShareScope, UUID requestedBranchId) {}
}
