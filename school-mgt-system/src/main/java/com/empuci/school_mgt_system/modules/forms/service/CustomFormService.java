package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldReorderRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldUpdateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormUpdateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormFieldRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormRepository;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator;
import com.empuci.school_mgt_system.modules.forms.validation.FieldDefinitionRules;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Manages form DEFINITIONS (the schema): forms and their fields. Reading and writing submissions lives
 * in {@link FormSubmissionService}.
 *
 * <p>Tenant isolation: the organization comes only from {@link TenantContext} (set from the verified
 * JWT and URL slug), never from a request body, and every repository call includes it.
 */
@Service
public class CustomFormService {

    public static final int MAX_STANDALONE_FORMS = 200;
    private static final Set<String> RESERVED_SLUGS = Set.of("user-registration", "student-onboarding");

    private final CustomFormRepository formRepository;
    private final CustomFormFieldRepository fieldRepository;
    private final SecurityContextHelper securityContextHelper;

    public CustomFormService(CustomFormRepository formRepository,
                             CustomFormFieldRepository fieldRepository,
                             SecurityContextHelper securityContextHelper) {
        this.formRepository = formRepository;
        this.fieldRepository = fieldRepository;
        this.securityContextHelper = securityContextHelper;
    }

    // ------------------------------------------------------------------ reads

    @Transactional(readOnly = true)
    public List<FormSummaryResponse> listStandaloneForms() {
        return formRepository
                .findByOrganizationIdAndPurposeOrderByCreatedAtDesc(orgId(), FormPurpose.STANDALONE)
                .stream().map(FormMapper::toSummary).toList();
    }

    /** Published forms that are inside their opening window, for people who can submit but not manage. */
    @Transactional(readOnly = true)
    public List<FormSummaryResponse> listAvailableForSubmission() {
        Instant now = Instant.now();
        return formRepository
                .findByOrganizationIdAndPurposeAndStatusOrderByTitleAsc(orgId(), FormPurpose.STANDALONE,
                        FormStatus.PUBLISHED)
                .stream().filter(f -> isOpen(f, now)).map(FormMapper::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public FormResponse getForm(UUID formId) {
        UUID orgId = orgId();
        CustomForm form = requireForm(orgId, formId);
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    /** What a submitter sees: published, open, standalone forms only, active fields only. */
    @Transactional(readOnly = true)
    public FormResponse getFormForFilling(UUID formId) {
        UUID orgId = orgId();
        CustomForm form = requireForm(orgId, formId);
        if (form.getPurpose() != FormPurpose.STANDALONE || form.getStatus() != FormStatus.PUBLISHED
                || !isOpen(form, Instant.now())) {
            throw notFound();
        }
        List<CustomFormField> active = loadFields(orgId, formId).stream().filter(CustomFormField::isActive).toList();
        return FormMapper.toFormResponse(form, active);
    }

    /** The school's USER_REGISTRATION or STUDENT_ONBOARDING form, created on first use. */
    @Transactional
    public FormResponse getBuiltInForm(FormPurpose purpose) {
        UUID orgId = orgId();
        CustomForm form = ensureBuiltIn(orgId, purpose);
        return FormMapper.toFormResponse(form, loadFields(orgId, form.getId()));
    }

    // ------------------------------------------------------------------ form lifecycle

    @Transactional
    public FormResponse createForm(FormCreateRequest request) {
        UUID orgId = orgId();
        if (formRepository.countByOrganizationIdAndPurpose(orgId, FormPurpose.STANDALONE) >= MAX_STANDALONE_FORMS) {
            throw new ConflictException("The maximum number of forms (" + MAX_STANDALONE_FORMS + ") has been reached.");
        }
        String title = requireTitle(request.title());
        String description = FieldDefinitionRules.cleanPlainText(request.description(), true, 1000,
                "description", "Description");
        validateWindow(request.opensAt(), request.closesAt());

        CustomForm form = new CustomForm();
        form.setOrganizationId(orgId);
        form.setPurpose(FormPurpose.STANDALONE);
        form.setSlug(uniqueSlug(orgId, title));
        form.setTitle(title);
        form.setDescription(description);
        form.setStatus(FormStatus.DRAFT);
        form.setSchemaVersion(1);
        form.setAllowMultipleSubmissions(request.allowMultipleSubmissions() == null
                || request.allowMultipleSubmissions());
        form.setOpensAt(request.opensAt());
        form.setClosesAt(request.closesAt());
        form.setCreatedBy(securityContextHelper.getAuthenticatedUserId());
        form = formRepository.save(form);

        if (request.fields() != null) {
            int index = 0;
            for (FieldCreateRequest fieldRequest : request.fields()) {
                try {
                    buildField(orgId, form, fieldRequest, index);
                } catch (CustomFieldValidationException e) {
                    throw new CustomFieldValidationException(prefixErrors("fields[" + index + "].", e.getErrors()));
                }
                index++;
            }
        }
        return FormMapper.toFormResponse(form, loadFields(orgId, form.getId()));
    }

    @Transactional
    public FormResponse updateForm(UUID formId, FormUpdateRequest request) {
        UUID orgId = orgId();
        CustomForm form = requireStandaloneMutable(orgId, formId);
        form.setTitle(requireTitle(request.title()));
        form.setDescription(FieldDefinitionRules.cleanPlainText(request.description(), true, 1000,
                "description", "Description"));
        validateWindow(request.opensAt(), request.closesAt());
        form.setOpensAt(request.opensAt());
        form.setClosesAt(request.closesAt());
        form.setAllowMultipleSubmissions(request.allowMultipleSubmissions());
        form = formRepository.save(form);
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    @Transactional
    public FormResponse publish(UUID formId) {
        return transition(formId, FormStatus.PUBLISHED);
    }

    @Transactional
    public FormResponse close(UUID formId) {
        return transition(formId, FormStatus.CLOSED);
    }

    @Transactional
    public FormResponse archive(UUID formId) {
        return transition(formId, FormStatus.ARCHIVED);
    }

    private FormResponse transition(UUID formId, FormStatus target) {
        UUID orgId = orgId();
        CustomForm form = requireForm(orgId, formId);
        if (form.getPurpose() != FormPurpose.STANDALONE) {
            throw new ConflictException("Built-in forms cannot be published, closed or archived.");
        }
        FormStatus from = form.getStatus();
        boolean allowed = switch (target) {
            case PUBLISHED -> from == FormStatus.DRAFT || from == FormStatus.CLOSED;
            case CLOSED -> from == FormStatus.PUBLISHED;
            case ARCHIVED -> from != FormStatus.ARCHIVED;
            case DRAFT -> false;
        };
        if (!allowed) {
            throw new ConflictException("A " + from.name().toLowerCase(Locale.ROOT)
                    + " form cannot be changed to " + target.name().toLowerCase(Locale.ROOT) + ".");
        }
        List<CustomFormField> fields = loadFields(orgId, formId);
        if (target == FormStatus.PUBLISHED && fields.stream().noneMatch(CustomFormField::isActive)) {
            throw new ConflictException("Add at least one active field before publishing.");
        }
        form.setStatus(target);
        form = formRepository.save(form);
        return FormMapper.toFormResponse(form, fields);
    }

    // ------------------------------------------------------------------ field management

    @Transactional
    public FormResponse addField(UUID formId, FieldCreateRequest request) {
        UUID orgId = orgId();
        CustomForm form = requireMutable(orgId, formId);
        buildField(orgId, form, request, (int) fieldRepository.countByOrganizationIdAndFormId(orgId, formId));
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    @Transactional
    public FormResponse updateField(UUID formId, UUID fieldId, FieldUpdateRequest request) {
        UUID orgId = orgId();
        CustomForm form = requireMutable(orgId, formId);
        CustomFormField field = requireField(orgId, formId, fieldId);
        FieldDefinitionRules.Normalized n = FieldDefinitionRules.normalize(field.getFieldType(), request.label(),
                request.helpText(), request.minLength(), request.maxLength(), request.minValue(),
                request.maxValue(), request.pattern(), request.options());
        field.setLabel(n.label());
        field.setHelpText(n.helpText());
        field.setRequired(request.required());
        field.setSensitive(request.sensitive());
        field.setMinLength(n.minLength());
        field.setMaxLength(n.maxLength());
        field.setMinValue(n.minValue());
        field.setMaxValue(n.maxValue());
        field.setPattern(n.pattern());
        field.setOptions(n.options());
        fieldRepository.save(field);
        bumpVersion(form);
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    @Transactional
    public FormResponse setFieldActive(UUID formId, UUID fieldId, boolean active) {
        UUID orgId = orgId();
        CustomForm form = requireMutable(orgId, formId);
        CustomFormField field = requireField(orgId, formId, fieldId);
        if (field.isActive() != active) {
            field.setActive(active);
            fieldRepository.save(field);
            bumpVersion(form);
        }
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    @Transactional
    public FormResponse reorderFields(UUID formId, FieldReorderRequest request) {
        UUID orgId = orgId();
        CustomForm form = requireMutable(orgId, formId);
        List<CustomFormField> fields = loadFields(orgId, formId);
        Set<UUID> existing = new HashSet<>();
        for (CustomFormField f : fields) {
            existing.add(f.getId());
        }
        Set<UUID> requested = new HashSet<>(request.fieldIds());
        if (requested.size() != request.fieldIds().size() || !requested.equals(existing)) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("fieldIds", "Provide every field of the form exactly once.");
            throw new CustomFieldValidationException(errors);
        }
        Map<UUID, CustomFormField> byId = new LinkedHashMap<>();
        for (CustomFormField f : fields) {
            byId.put(f.getId(), f);
        }
        int position = 0;
        for (UUID id : request.fieldIds()) {
            byId.get(id).setSortOrder(position++);
        }
        fieldRepository.saveAll(byId.values());
        return FormMapper.toFormResponse(form, loadFields(orgId, formId));
    }

    // ------------------------------------------------------------------ internals

    private CustomFormField buildField(UUID orgId, CustomForm form, FieldCreateRequest r, int defaultSortOrder) {
        String key = FieldDefinitionRules.requireValidKey(r.fieldKey());
        FieldDefinitionRules.Normalized n = FieldDefinitionRules.normalize(r.type(), r.label(), r.helpText(),
                r.minLength(), r.maxLength(), r.minValue(), r.maxValue(), r.pattern(), r.options());
        if (fieldRepository.existsByOrganizationIdAndFormIdAndFieldKey(orgId, form.getId(), key)) {
            throw new ConflictException("A field with key '" + key + "' already exists on this form.");
        }
        if (fieldRepository.countByOrganizationIdAndFormId(orgId, form.getId())
                >= DynamicFieldValidator.MAX_FIELDS_PER_FORM) {
            throw new ConflictException("A form can have at most " + DynamicFieldValidator.MAX_FIELDS_PER_FORM
                    + " fields.");
        }
        CustomFormField field = new CustomFormField();
        field.setOrganizationId(orgId);
        field.setFormId(form.getId());
        field.setFieldKey(key);
        field.setFieldType(r.type());
        field.setLabel(n.label());
        field.setHelpText(n.helpText());
        field.setRequired(Boolean.TRUE.equals(r.required()));
        field.setSensitive(Boolean.TRUE.equals(r.sensitive()));
        field.setActive(true);
        field.setSortOrder(r.sortOrder() != null ? r.sortOrder() : defaultSortOrder);
        field.setMinLength(n.minLength());
        field.setMaxLength(n.maxLength());
        field.setMinValue(n.minValue());
        field.setMaxValue(n.maxValue());
        field.setPattern(n.pattern());
        field.setOptions(n.options());
        field = fieldRepository.save(field);
        bumpVersion(form);
        return field;
    }

    private void bumpVersion(CustomForm form) {
        form.setSchemaVersion(form.getSchemaVersion() + 1);
        formRepository.save(form);
    }

    private CustomForm ensureBuiltIn(UUID orgId, FormPurpose purpose) {
        if (purpose == FormPurpose.STANDALONE) {
            throw new IllegalArgumentException("STANDALONE forms are not built in");
        }
        String slug = purpose == FormPurpose.USER_REGISTRATION ? "user-registration" : "student-onboarding";
        String title = purpose == FormPurpose.USER_REGISTRATION ? "User Registration" : "Student Onboarding";
        formRepository.insertBuiltInIfAbsent(orgId, purpose.name(), slug, title);
        return formRepository.findByOrganizationIdAndPurpose(orgId, purpose)
                .orElseThrow(() -> new IllegalStateException("Built-in form could not be created"));
    }

    private List<CustomFormField> loadFields(UUID orgId, UUID formId) {
        return new ArrayList<>(fieldRepository.findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(orgId, formId));
    }

    private CustomFormField requireField(UUID orgId, UUID formId, UUID fieldId) {
        return fieldRepository.findByIdAndOrganizationIdAndFormId(fieldId, orgId, formId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Field not found"));
    }

    /** 404 (not 403) for another school's form id, so ids reveal nothing across tenants. */
    private CustomForm requireForm(UUID orgId, UUID formId) {
        return formRepository.findByIdAndOrganizationId(formId, orgId).orElseThrow(CustomFormService::notFound);
    }

    private CustomForm requireMutable(UUID orgId, UUID formId) {
        CustomForm form = requireForm(orgId, formId);
        if (form.getStatus() == FormStatus.ARCHIVED) {
            throw new ConflictException("Archived forms cannot be modified.");
        }
        return form;
    }

    private CustomForm requireStandaloneMutable(UUID orgId, UUID formId) {
        CustomForm form = requireMutable(orgId, formId);
        if (form.getPurpose() != FormPurpose.STANDALONE) {
            throw new ConflictException("Built-in forms cannot be renamed or rescheduled.");
        }
        return form;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Form not found");
    }

    static boolean isOpen(CustomForm form, Instant now) {
        boolean started = form.getOpensAt() == null || !now.isBefore(form.getOpensAt());
        boolean notEnded = form.getClosesAt() == null || now.isBefore(form.getClosesAt());
        return started && notEnded;
    }

    private static String requireTitle(String raw) {
        String title = FieldDefinitionRules.cleanPlainText(raw, false, 200, "title", "Title");
        if (title == null) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("title", "Title is required.");
            throw new CustomFieldValidationException(errors);
        }
        return title;
    }

    private static void validateWindow(Instant opensAt, Instant closesAt) {
        if (opensAt != null && closesAt != null && !closesAt.isAfter(opensAt)) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("closesAt", "The closing time must be after the opening time.");
            throw new CustomFieldValidationException(errors);
        }
    }

    private static Map<String, String> prefixErrors(String prefix, Map<String, String> errors) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : errors.entrySet()) {
            out.put(prefix + e.getKey(), e.getValue());
        }
        return out;
    }

    private String uniqueSlug(UUID orgId, String title) {
        String base = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.length() > 80) {
            base = base.substring(0, 80).replaceAll("-+$", "");
        }
        if (base.isEmpty()) {
            base = "form";
        }
        String candidate = base;
        int attempt = 2;
        while (RESERVED_SLUGS.contains(candidate) || formRepository.existsByOrganizationIdAndSlug(orgId, candidate)) {
            if (attempt > 500) {
                throw new ConflictException("Could not generate a unique address for this form. Choose a different title.");
            }
            candidate = base + "-" + attempt++;
        }
        return candidate;
    }

    private static UUID orgId() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant context is required");
        }
        return orgId;
    }
}
