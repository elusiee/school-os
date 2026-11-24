package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormFieldRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormRepository;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Mode;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Result;
import com.empuci.school_mgt_system.modules.forms.validation.FieldDefinition;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The hook used by the user, staff and student flows. They call it inside their own transaction so
 * custom attributes are validated and saved atomically with the record they extend.
 *
 * <p>It has no dependency on those services, so there is no circular wiring.
 */
@Service
public class CustomFieldService {

    static final String PREFIX = "customFields";
    static final String SENSITIVE_PERMISSION = "FORM_SENSITIVE_VIEW";

    private final CustomFormRepository formRepository;
    private final CustomFormFieldRepository fieldRepository;
    private final AuthorizationEvaluator authorizationEvaluator;

    public CustomFieldService(CustomFormRepository formRepository,
                              CustomFormFieldRepository fieldRepository,
                              AuthorizationEvaluator authorizationEvaluator) {
        this.formRepository = formRepository;
        this.fieldRepository = fieldRepository;
        this.authorizationEvaluator = authorizationEvaluator;
    }

    /** Active fields of the school's built-in form, or none if the school never defined any. */
    @Transactional(readOnly = true)
    public List<FieldDefinition> activeDefinitions(FormPurpose purpose) {
        UUID orgId = orgId();
        Optional<CustomForm> form = formRepository.findByOrganizationIdAndPurpose(orgId, purpose);
        if (form.isEmpty()) {
            return List.of();
        }
        return fieldRepository.findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(orgId, form.get().getId())
                .stream().filter(CustomFormField::isActive).map(FormMapper::toDefinition).toList();
    }

    /** Validates the payload for a brand-new record. Throws {@link CustomFieldValidationException} on any problem. */
    public Map<String, Object> validateForCreate(FormPurpose purpose, Map<String, Object> raw) {
        return normalizeForCreate(activeDefinitions(purpose), raw);
    }

    /** Validates a partial update and returns the merged map to store. A null payload means "no change". */
    public Map<String, Object> validateForUpdate(FormPurpose purpose, Map<String, Object> existing,
                                                 Map<String, Object> raw) {
        if (raw == null) {
            return copyOf(existing);
        }
        return normalizeForUpdate(activeDefinitions(purpose), existing, raw);
    }

    /** Same as {@link #validateForCreate} but with definitions already loaded (used per row in bulk import). */
    public Map<String, Object> normalizeForCreate(List<FieldDefinition> defs, Map<String, Object> raw) {
        Result result = DynamicFieldValidator.validate(defs, raw, Mode.CREATE, PREFIX);
        if (!result.isValid()) {
            throw new CustomFieldValidationException(result.errors());
        }
        return new LinkedHashMap<>(result.values());
    }

    public Map<String, Object> normalizeForUpdate(List<FieldDefinition> defs, Map<String, Object> existing,
                                                  Map<String, Object> raw) {
        Result result = DynamicFieldValidator.validate(defs, raw, Mode.PATCH, PREFIX);
        if (!result.isValid()) {
            throw new CustomFieldValidationException(result.errors());
        }
        Map<String, Object> merged = copyOf(existing);
        merged.putAll(result.values());
        merged.keySet().removeAll(result.cleared());
        if (DynamicFieldValidator.estimateBytes(merged) > DynamicFieldValidator.MAX_STORED_BYTES) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put(PREFIX, "The submitted data is too large.");
            throw new CustomFieldValidationException(errors);
        }
        return merged;
    }

    /**
     * What a caller may SEE of a stored map: only currently active fields (allow-list on the way out as
     * well), and sensitive ones only with FORM_SENSITIVE_VIEW.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> visibleTo(FormPurpose purpose, Map<String, Object> stored) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (stored == null || stored.isEmpty()) {
            return out;
        }
        boolean sensitiveAllowed = authorizationEvaluator.hasPermission(
                SecurityContextHolder.getContext().getAuthentication(), SENSITIVE_PERMISSION);
        for (FieldDefinition def : activeDefinitions(purpose)) {
            if (def.sensitive() && !sensitiveAllowed) {
                continue;
            }
            if (stored.containsKey(def.key())) {
                out.put(def.key(), stored.get(def.key()));
            }
        }
        return out;
    }

    private static Map<String, Object> copyOf(Map<String, Object> source) {
        return source == null ? new LinkedHashMap<>() : new LinkedHashMap<>(source);
    }

    private static UUID orgId() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant context is required");
        }
        return orgId;
    }
}
