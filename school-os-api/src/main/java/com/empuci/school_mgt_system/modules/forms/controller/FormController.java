package com.empuci.school_mgt_system.modules.forms.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.forms.dto.request.FieldCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldReorderRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldUpdateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormUpdateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormRoleSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.service.CustomFormService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Form definitions (the schema). Changing a form affects the whole school, so every write needs the
 * permission at ORGANIZATION scope: a branch-scoped administrator cannot alter school-wide forms.
 */
@RestController
@RequestMapping("/forms")
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "forms", displayName = "forms")
public class FormController {

    private final CustomFormService formService;

    public FormController(CustomFormService formService) {
        this.formService = formService;
    }

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_VIEW')")
    public List<FormSummaryResponse> list() {
        return formService.listStandaloneForms();
    }

    @GetMapping("/available")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMIT')")
    public List<FormSummaryResponse> available() {
        return formService.listAvailableForSubmission();
    }

    @GetMapping("/audience-roles")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_VIEW') or @authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_CREATE') or @authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    public List<FormRoleSummaryResponse> audienceRoles() {
        return formService.listAudienceRoles();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_CREATE')")
    public FormResponse create(@Valid @RequestBody FormCreateRequest request) {
        return formService.createForm(request);
    }

    @GetMapping("/{formId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_VIEW')")
    public FormResponse get(@PathVariable UUID formId) {
        return formService.getForm(formId);
    }

    @GetMapping("/{formId}/fill")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMIT')")
    public FormResponse getForFilling(@PathVariable UUID formId) {
        return formService.getFormForFilling(formId);
    }

    @PutMapping("/{formId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    public FormResponse update(@PathVariable UUID formId, @Valid @RequestBody FormUpdateRequest request) {
        return formService.updateForm(formId, request);
    }

    @PostMapping("/{formId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_PUBLISH')")
    public FormResponse publish(@PathVariable UUID formId) {
        return formService.publish(formId);
    }

    @PostMapping("/{formId}/close")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_PUBLISH')")
    public FormResponse close(@PathVariable UUID formId) {
        return formService.close(formId);
    }

    /** Archives the form (it is kept, with its submissions, but no longer editable or fillable). */
    @DeleteMapping("/{formId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_DELETE')")
    public ResponseEntity<Void> archive(@PathVariable UUID formId) {
        formService.archive(formId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{formId}/fields")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "custom_fields", displayName = "custom fields")
    public FormResponse addField(@PathVariable UUID formId, @Valid @RequestBody FieldCreateRequest request) {
        return formService.addField(formId, request);
    }

    @PutMapping("/{formId}/fields/{fieldId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "custom_fields", displayName = "custom fields")
    public FormResponse updateField(@PathVariable UUID formId, @PathVariable UUID fieldId,
                                    @Valid @RequestBody FieldUpdateRequest request) {
        return formService.updateField(formId, fieldId, request);
    }

    @PostMapping("/{formId}/fields/{fieldId}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "custom_fields", displayName = "custom fields")
    public FormResponse deactivateField(@PathVariable UUID formId, @PathVariable UUID fieldId) {
        return formService.setFieldActive(formId, fieldId, false);
    }

    @PostMapping("/{formId}/fields/{fieldId}/activate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    public FormResponse activateField(@PathVariable UUID formId, @PathVariable UUID fieldId) {
        return formService.setFieldActive(formId, fieldId, true);
    }

    @PutMapping("/{formId}/field-order")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'FORM_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "custom_fields", displayName = "custom fields")
    public FormResponse reorderFields(@PathVariable UUID formId, @Valid @RequestBody FieldReorderRequest request) {
        return formService.reorderFields(formId, request);
    }
}
