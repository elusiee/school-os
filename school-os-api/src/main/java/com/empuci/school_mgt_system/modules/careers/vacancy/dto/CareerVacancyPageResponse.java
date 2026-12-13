package com.empuci.school_mgt_system.modules.careers.vacancy.dto;

import java.util.List;

public record CareerVacancyPageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {}
