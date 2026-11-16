package com.empuci.school_mgt_system.modules.forms.enums;

/**
 * What a form is attached to. USER_REGISTRATION and STUDENT_ONBOARDING are the two built-in forms
 * (one per school) that extend the users and student_profiles records. STANDALONE forms collect
 * independent submissions (surveys, event forms, and so on).
 */
public enum FormPurpose {
    USER_REGISTRATION,
    STUDENT_ONBOARDING,
    STANDALONE
}
