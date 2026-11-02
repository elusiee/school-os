package com.empuci.school_mgt_system.modules.academic.dto.request;
import java.util.UUID;

public record ClassSectionPatchRequest(String name, UUID classTeacherId, Integer capacity, Boolean isActive) {}
