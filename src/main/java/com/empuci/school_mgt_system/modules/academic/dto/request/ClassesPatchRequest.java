package com.empuci.school_mgt_system.modules.academic.dto.request;

import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;

public record ClassesPatchRequest(String name, Integer sequence, Boolean isActive, SectionCategory sectionCategory) {}
