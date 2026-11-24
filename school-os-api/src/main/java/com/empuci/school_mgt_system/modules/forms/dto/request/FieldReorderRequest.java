package com.empuci.school_mgt_system.modules.forms.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Every field id of the form, exactly once, in the desired order. */
public record FieldReorderRequest(
        @NotEmpty @Size(max = 100) List<@NotNull UUID> fieldIds
) {
}
