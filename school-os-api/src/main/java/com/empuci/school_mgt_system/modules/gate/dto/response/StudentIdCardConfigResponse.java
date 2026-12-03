package com.empuci.school_mgt_system.modules.gate.dto.response;

public record StudentIdCardConfigResponse(
        String layout,
        String primaryColor,
        String accentColor,
        boolean showBranch,
        boolean showClass,
        String returnInstructions
) {
    public static StudentIdCardConfigResponse defaults() {
        return new StudentIdCardConfigResponse(
                "CLASSIC", "#164E63", "#38BDF8", true, true,
                "If found, please return this card to the school office.");
    }
}
