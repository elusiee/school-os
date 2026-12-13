package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormFieldResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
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
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PublicFormService {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final CustomFormRepository formRepository;
    private final CustomFormFieldRepository fieldRepository;
    private final CustomFormSubmissionRepository submissionRepository;

    @Transactional(readOnly = true)
    public PublicFormResponse getForm(String schoolSlug, UUID requestedBranchId, UUID formId) {
        ResolvedScope scope = resolve(schoolSlug, requestedBranchId);
        CustomForm form = requirePublicForm(scope.organization().getId(), formId);
        List<CustomFormField> active = fieldRepository
                .findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(scope.organization().getId(), formId)
                .stream().filter(CustomFormField::isActive).toList();
        return toPublicResponse(form, active);
    }

    @Transactional
    public void submit(String schoolSlug, UUID requestedBranchId, UUID formId, SubmissionRequest request) {
        ResolvedScope scope = resolve(schoolSlug, requestedBranchId);
        CustomForm form = requirePublicForm(scope.organization().getId(), formId);

        if (!form.isAllowMultipleSubmissions()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Sign in is required to submit this form.");
        }

        List<FieldDefinition> definitions = fieldRepository
                .findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(scope.organization().getId(), formId)
                .stream().filter(CustomFormField::isActive).map(FormMapper::toDefinition).toList();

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
        submission.setOrganizationId(scope.organization().getId());
        submission.setFormId(formId);
        submission.setFormSchemaVersion(form.getSchemaVersion());
        submission.setBranchId(scope.branch().getId());
        submission.setSubmittedBy(null);
        submission.setAnswers(new LinkedHashMap<>(result.values()));
        submissionRepository.save(submission);
    }

    private CustomForm requirePublicForm(UUID organizationId, UUID formId) {
        CustomForm form = formRepository.findByIdAndOrganizationId(formId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Form not found."));
        if (form.getPurpose() != FormPurpose.STANDALONE
                || form.getStatus() != FormStatus.PUBLISHED
                || form.getAccessMode() != FormAccessMode.PUBLIC
                || !isOpen(form, Instant.now())) {
            throw new ResourceNotFoundException("Form not found.");
        }
        return form;
    }

    private static boolean isOpen(CustomForm form, Instant now) {
        if (form.getOpensAt() != null && now.isBefore(form.getOpensAt())) {
            return false;
        }
        if (form.getClosesAt() != null && now.isAfter(form.getClosesAt())) {
            return false;
        }
        return true;
    }

    private ResolvedScope resolve(String schoolSlug, UUID requestedBranchId) {
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new ResourceNotFoundException("School workspace not found."));
        Branch branch;
        if (requestedBranchId != null) {
            branch = branchRepository.findByIdAndOrganizationId(requestedBranchId, organization.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        } else if (organization.getDefaultBranchId() != null) {
            branch = branchRepository
                    .findByIdAndOrganizationId(organization.getDefaultBranchId(), organization.getId())
                    .orElseGet(() -> defaultBranch(organization));
        } else {
            branch = defaultBranch(organization);
        }
        return new ResolvedScope(organization, branch);
    }

    private Branch defaultBranch(Organization organization) {
        return branchRepository.findFirstByOrganizationIdAndIsDefaultTrue(organization.getId())
                .or(() -> branchRepository.findByOrganizationId(organization.getId()).stream().findFirst())
                .orElseThrow(() -> new ResourceNotFoundException("This school has no branch configured."));
    }

    private static PublicFormResponse toPublicResponse(CustomForm form, List<CustomFormField> fields) {
        return new PublicFormResponse(
                form.getId(),
                form.getTitle(),
                form.getDescription(),
                form.isAllowMultipleSubmissions(),
                form.getOpensAt(),
                form.getClosesAt(),
                fields.stream().map(PublicFormService::toPublicField).toList());
    }

    private static PublicFormFieldResponse toPublicField(CustomFormField f) {
        return new PublicFormFieldResponse(
                f.getId(),
                f.getFieldKey(),
                f.getLabel(),
                f.getHelpText(),
                f.getFieldType(),
                f.isRequired(),
                f.getSortOrder(),
                f.getMinLength(),
                f.getMaxLength(),
                f.getMinValue(),
                f.getMaxValue(),
                f.getPattern(),
                f.getOptions() == null ? null : List.copyOf(f.getOptions()));
    }

    private record ResolvedScope(Organization organization, Branch branch) {
    }
}
