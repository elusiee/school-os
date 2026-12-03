package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StudentIdCardConfigRequest(
        @NotBlank
        @Pattern(regexp = "CLASSIC|COMPACT", message = "Choose a supported student card layout")
        String layout,
        @NotBlank
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Use a color such as #164E63")
        String primaryColor,
        @NotBlank
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Use a color such as #38BDF8")
        String accentColor,
        boolean showBranch,
        boolean showClass,
        @Size(max = 180, message = "Return instructions must be 180 characters or fewer")
        String returnInstructions
) {}
