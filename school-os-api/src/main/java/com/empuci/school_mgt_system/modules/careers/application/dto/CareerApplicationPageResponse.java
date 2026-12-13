package com.empuci.school_mgt_system.modules.careers.application.dto;
import java.util.List;
public record CareerApplicationPageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {}
