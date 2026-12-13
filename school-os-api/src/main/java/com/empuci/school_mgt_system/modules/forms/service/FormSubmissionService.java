package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.SubmissionResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormFieldRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormSubmissionRepository;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Mode;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Result;
import com.empuci.school_mgt_system.modules.forms.validation.FieldDefinition;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Submit, read and export responses to STANDALONE forms. */
@Service
public class FormSubmissionService {

    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_EXPORT_ROWS = 10_000;

    /** A finished export: the bytes plus a safe download name. */
    public record ExportFile(String fileName, byte[] content) {
    }

    private final CustomFormRepository formRepository;
    private final CustomFormFieldRepository fieldRepository;
    private final CustomFormSubmissionRepository submissionRepository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationEvaluator authorizationEvaluator;
    private final UserRepository userRepository;
    private final FormAudienceService formAudienceService;

    public FormSubmissionService(CustomFormRepository formRepository,
                                 CustomFormFieldRepository fieldRepository,
                                 CustomFormSubmissionRepository submissionRepository,
                                 SecurityContextHelper securityContextHelper,
                                 AuthorizationEvaluator authorizationEvaluator,
                                 UserRepository userRepository,
                                 FormAudienceService formAudienceService) {
        this.formRepository = formRepository;
        this.fieldRepository = fieldRepository;
        this.submissionRepository = submissionRepository;
        this.securityContextHelper = securityContextHelper;
        this.authorizationEvaluator = authorizationEvaluator;
        this.userRepository = userRepository;
        this.formAudienceService = formAudienceService;
    }

    // ------------------------------------------------------------------ submit

    @Transactional
    public SubmissionResponse submit(UUID formId, SubmissionRequest request) {
        UUID orgId = orgId();
        CustomForm form = requireForm(orgId, formId);
        if (form.getPurpose() != FormPurpose.STANDALONE
                || form.getStatus() == FormStatus.DRAFT || form.getStatus() == FormStatus.ARCHIVED) {
            throw notFound();
        }
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (!formAudienceService.canRespondentAccess(orgId, userId, form)) {
            throw notFound();
        }
        if (form.getStatus() != FormStatus.PUBLISHED || !CustomFormService.isOpen(form, Instant.now())) {
            throw new ConflictException("This form is not accepting responses.");
        }
        if (!form.isAllowMultipleSubmissions()
                && submissionRepository.existsByOrganizationIdAndFormIdAndSubmittedBy(orgId, formId, userId)) {
            throw new ConflictException("You have already responded to this form.");
        }

        List<FieldDefinition> definitions = definitions(orgId, formId, true);
        Result result = DynamicFieldValidator.validate(definitions, request.answers(), Mode.CREATE, "answers");
        if (!result.isValid()) {
            throw new CustomFieldValidationException(result.errors());
        }
        if (result.values().isEmpty()) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("answers", "Provide at least one answer.");
            throw new CustomFieldValidationException(errors);
        }

        CustomFormSubmission submission = new CustomFormSubmission();
        submission.setOrganizationId(orgId);
        submission.setFormId(formId);
        submission.setFormSchemaVersion(form.getSchemaVersion());
        submission.setBranchId(BranchContext.getBranchId());
        submission.setSubmittedBy(userId);
        submission.setAnswers(new LinkedHashMap<>(result.values()));
        submission = submissionRepository.save(submission);
        return toResponse(submission, null);
    }

    // ------------------------------------------------------------------ read

    @Transactional(readOnly = true)
    public Page<SubmissionResponse> list(UUID formId, int page, int size) {
        UUID orgId = orgId();
        requireForm(orgId, formId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        UUID branchId = BranchContext.getBranchId();
        Page<CustomFormSubmission> rows = branchId == null
                ? submissionRepository.findByOrganizationIdAndFormIdOrderByCreatedAtDesc(orgId, formId, pageable)
                : submissionRepository.findByOrganizationIdAndFormIdAndBranchIdOrderByCreatedAtDesc(
                        orgId, formId, branchId, pageable);
        List<FieldDefinition> definitions = definitions(orgId, formId, false);
        boolean sensitiveAllowed = canViewSensitive();
        return rows.map(s -> toResponse(s, project(definitions, s.getAnswers(), sensitiveAllowed)));
    }

    @Transactional(readOnly = true)
    public SubmissionResponse get(UUID formId, UUID submissionId) {
        UUID orgId = orgId();
        requireForm(orgId, formId);
        CustomFormSubmission submission = submissionRepository
                .findByIdAndOrganizationIdAndFormId(submissionId, orgId, formId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found"));
        UUID branchId = BranchContext.getBranchId();
        if (branchId != null && !branchId.equals(submission.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found");
        }
        return toResponse(submission,
                project(definitions(orgId, formId, false), submission.getAnswers(), canViewSensitive()));
    }

    // ------------------------------------------------------------------ export

    @Transactional(readOnly = true)
    public ExportFile export(UUID formId) throws IOException {
        UUID orgId = orgId();
        CustomForm form = requireForm(orgId, formId);
        boolean sensitiveAllowed = canViewSensitive();
        List<FieldDefinition> columns = definitions(orgId, formId, false).stream()
                .filter(d -> sensitiveAllowed || !d.sensitive()).toList();

        Pageable pageable = PageRequest.of(0, MAX_EXPORT_ROWS);
        UUID branchId = BranchContext.getBranchId();
        List<CustomFormSubmission> rows = (branchId == null
                ? submissionRepository.findByOrganizationIdAndFormIdOrderByCreatedAtAsc(orgId, formId, pageable)
                : submissionRepository.findByOrganizationIdAndFormIdAndBranchIdOrderByCreatedAtAsc(
                        orgId, formId, branchId, pageable)).getContent();

        Set<UUID> submitterIds = rows.stream().map(CustomFormSubmission::getSubmittedBy)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> submitterNames = new HashMap<>();
        for (User user : userRepository.findAllById(submitterIds)) {
            if (user.getOrganization() != null && orgId.equals(user.getOrganization().getId())) {
                submitterNames.put(user.getId(),
                        user.getFirstName() + " " + user.getLastName() + " (" + user.getEmail() + ")");
            }
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Submissions");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Row header = sheet.createRow(0);
            writeText(header, 0, "Submitted at", headerStyle);
            writeText(header, 1, "Submitted by", headerStyle);
            for (int c = 0; c < columns.size(); c++) {
                writeText(header, c + 2, columns.get(c).label(), headerStyle);
            }
            for (int c = 0; c < columns.size() + 2; c++) {
                sheet.setColumnWidth(c, 6000);
            }

            int rowIndex = 1;
            for (CustomFormSubmission submission : rows) {
                Row row = sheet.createRow(rowIndex++);
                writeText(row, 0, String.valueOf(submission.getCreatedAt()), null);
                writeText(row, 1, submission.getSubmittedBy() == null ? ""
                        : submitterNames.getOrDefault(submission.getSubmittedBy(), ""), null);
                Map<String, Object> answers = submission.getAnswers() == null ? Map.of() : submission.getAnswers();
                for (int c = 0; c < columns.size(); c++) {
                    writeValue(row, c + 2, answers.get(columns.get(c).key()));
                }
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return new ExportFile("form-" + form.getSlug() + "-submissions.xlsx", out.toByteArray());
        }
    }

    // ------------------------------------------------------------------ internals

    private static void writeText(Row row, int column, String text, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(neutralize(text));
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private static void writeValue(Row row, int column, Object value) {
        if (value == null) {
            return;
        }
        Cell cell = row.createCell(column);
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof Boolean flag) {
            cell.setCellValue(flag ? "Yes" : "No");
        } else if (value instanceof List<?> list) {
            cell.setCellValue(neutralize(list.stream().map(String::valueOf).collect(Collectors.joining("; "))));
        } else {
            cell.setCellValue(neutralize(String.valueOf(value)));
        }
    }

    /**
     * Spreadsheet-formula guard. Text written through POI is stored as a string cell and Excel does not
     * evaluate it, but a sheet that is later re-saved as CSV would. So text that could start a formula
     * (= @ tab CR, or + / - followed by something other than a digit, space, bracket or dot) gets a
     * leading apostrophe. Ordinary phone numbers such as +234... and negative numbers are left alone.
     */
    static String neutralize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        char first = text.charAt(0);
        boolean risky = first == '=' || first == '@' || first == '\t' || first == '\r';
        if ((first == '+' || first == '-') && text.length() > 1) {
            char second = text.charAt(1);
            risky = !(Character.isDigit(second) || second == ' ' || second == '(' || second == '.');
        }
        return risky ? "'" + text : text;
    }

    private Map<String, Object> project(List<FieldDefinition> definitions, Map<String, Object> answers,
                                        boolean sensitiveAllowed) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (answers == null) {
            return out;
        }
        for (FieldDefinition def : definitions) {
            if (def.sensitive() && !sensitiveAllowed) {
                continue;
            }
            if (answers.containsKey(def.key())) {
                out.put(def.key(), answers.get(def.key()));
            }
        }
        return out;
    }

    private List<FieldDefinition> definitions(UUID orgId, UUID formId, boolean activeOnly) {
        List<CustomFormField> fields =
                fieldRepository.findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(orgId, formId);
        return fields.stream().filter(f -> !activeOnly || f.isActive()).map(FormMapper::toDefinition).toList();
    }

    private boolean canViewSensitive() {
        return authorizationEvaluator.hasPermission(
                SecurityContextHolder.getContext().getAuthentication(), CustomFieldService.SENSITIVE_PERMISSION);
    }

    private static SubmissionResponse toResponse(CustomFormSubmission s, Map<String, Object> answers) {
        return new SubmissionResponse(s.getId(), s.getFormId(), s.getFormSchemaVersion(), s.getSubmittedBy(),
                s.getBranchId(), s.getCreatedAt(), answers);
    }

    private CustomForm requireForm(UUID orgId, UUID formId) {
        return formRepository.findByIdAndOrganizationId(formId, orgId).orElseThrow(FormSubmissionService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Form not found");
    }

    private static UUID orgId() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant context is required");
        }
        return orgId;
    }
}
