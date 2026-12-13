package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

public record ItemRequest(String title, String description, Boolean required, Integer sortOrder, Boolean archived) {}
