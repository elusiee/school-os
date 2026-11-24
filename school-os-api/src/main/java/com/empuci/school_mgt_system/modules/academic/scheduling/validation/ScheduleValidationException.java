package com.empuci.school_mgt_system.modules.academic.scheduling.validation;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thrown when a timetable/assessment write or publication fails business validation.
 * Carries per-field or per-entity messages so the API can return actionable errors and the
 * whole transaction is rolled back.
 */
public class ScheduleValidationException extends RuntimeException {

    private final List<ValidationIssueResponse> issues;
    private final Map<String, String> fieldErrors;

    public ScheduleValidationException(String message, List<ValidationIssueResponse> issues) {
        super(message);
        this.issues = List.copyOf(issues);
        Map<String, String> errors = new LinkedHashMap<>();
        int index = 0;
        for (ValidationIssueResponse issue : issues) {
            String key = issue.field() != null && !issue.field().isBlank()
                    ? issue.field()
                    : issue.entityId() != null ? "entity." + issue.entityId() : "issue." + (++index);
            errors.putIfAbsent(key, issue.message());
        }
        this.fieldErrors = errors;
    }

    public List<ValidationIssueResponse> getIssues() {
        return issues;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
