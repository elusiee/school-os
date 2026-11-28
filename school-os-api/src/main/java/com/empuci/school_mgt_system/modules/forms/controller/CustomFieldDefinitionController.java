package com.empuci.school_mgt_system.modules.forms.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.forms.dto.response.FormResponse;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.service.CustomFormService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The custom-field definitions a client needs to render the user-registration and student-onboarding
 * forms. Anyone who can create or edit those records may read them. The returned form's id and field ids
 * are what the /forms/{formId}/fields endpoints use to change the definition.
 */
@RestController
@RequestMapping("/custom-fields")
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "custom_fields", displayName = "custom fields")
public class CustomFieldDefinitionController {

    private final CustomFormService formService;

    public CustomFieldDefinitionController(CustomFormService formService) {
        this.formService = formService;
    }

    @GetMapping("/user-registration")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'USER_CREATE') or @authorizationEvaluator.hasPermission(authentication, 'USER_UPDATE') or @authorizationEvaluator.hasPermission(authentication, 'STAFF_CREATE') or @authorizationEvaluator.hasPermission(authentication, 'STAFF_UPDATE')")
    public FormResponse userRegistration() {
        return formService.getBuiltInForm(FormPurpose.USER_REGISTRATION);
    }

    @GetMapping("/student-onboarding")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'STUDENT_CREATE') or @authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public FormResponse studentOnboarding() {
        return formService.getBuiltInForm(FormPurpose.STUDENT_ONBOARDING);
    }
}
