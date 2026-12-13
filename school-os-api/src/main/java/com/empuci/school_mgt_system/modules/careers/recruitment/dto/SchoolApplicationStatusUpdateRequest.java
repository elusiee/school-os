package com.empuci.school_mgt_system.modules.careers.recruitment.dto;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
public record SchoolApplicationStatusUpdateRequest(@NotNull CareerApplicationStatus status, @Size(max = 1000) String note) {}
