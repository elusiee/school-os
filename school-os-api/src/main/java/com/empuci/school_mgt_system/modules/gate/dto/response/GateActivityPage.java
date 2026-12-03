package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.List;

public record GateActivityPage(
        List<GateActivityResponse> content,
        PageInfo page
) {
    public record PageInfo(int size, int number, long totalElements, int totalPages) {}
}
