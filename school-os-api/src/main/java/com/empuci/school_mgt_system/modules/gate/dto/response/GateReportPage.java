package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.List;

public record GateReportPage<T>(List<T> content, PageInfo page) {
    public record PageInfo(int size, int number, long totalElements, int totalPages) {}
}
