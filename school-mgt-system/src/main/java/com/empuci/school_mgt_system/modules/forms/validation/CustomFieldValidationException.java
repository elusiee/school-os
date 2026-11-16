package com.empuci.school_mgt_system.modules.forms.validation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thrown when a dynamic payload does not satisfy the school's form definition. The handler in
 * GlobalExceptionHandler turns it into an HTTP 400 using the project's standard error envelope,
 * with {@link #getErrors()} as the per-field "errors" map.
 */
public class CustomFieldValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public CustomFieldValidationException(Map<String, String> errors) {
        super("Some custom fields are not valid.", null, false, false);
        this.errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
    }

    public Map<String, String> getErrors() {
        return errors;
    }

    /** All messages in one line, for places that only have a text log (for example bulk import). */
    public String summary() {
        return String.join(" ", errors.values());
    }
}
