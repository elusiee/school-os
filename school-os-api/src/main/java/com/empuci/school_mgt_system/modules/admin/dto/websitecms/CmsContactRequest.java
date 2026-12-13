package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

public record CmsContactRequest(
        String name,
        String email,
        String school,
        String enquiryType,
        String message,
        String phone,
        Integer numberOfStudents,
        Integer numberOfBranches,
        String role,
        String preferredContactMethod,
        String recaptchaToken
) {}