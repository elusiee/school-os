package com.empuci.school_mgt_system.modules.organization.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Partial update for a campus.
 * <p>
 * {@code code} needs to distinguish "not sent" from "sent as null":
 * omitted means keep the current code, explicit null means clear it.
 */
@Getter
@Setter
@NoArgsConstructor
public class BranchUpdateRequest {

    @Size(min = 1, max = 200)
    private String name;

    @Size(max = 500)
    private String address;

    @Size(max = 64)
    private String timezone;

    @Size(max = 20, message = "Branch code must be at most 20 characters")
    private String code;

    @Setter(AccessLevel.NONE)
    @JsonIgnore
    private boolean codeProvided;

    @JsonSetter("code")
    public void setCode(String code) {
        this.code = code;
        this.codeProvided = true;
    }

    @JsonIgnore
    public boolean isCodeProvided() {
        return codeProvided;
    }
}
