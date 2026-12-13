package com.empuci.school_mgt_system.modules.careers.recruitment.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record SchoolApplicationNoteRequest(@NotBlank @Size(max = 5000) String note) {}
