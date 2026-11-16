package com.empuci.school_mgt_system.modules.forms.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** The answers, keyed by field key. Anything not defined on the form is rejected. */
public record SubmissionRequest(
        @NotNull @Size(max = 100) Map<String, Object> answers
) {
}
