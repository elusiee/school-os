package com.empuci.schoolmgt.core.security

/** Result of checking one API operation against the permissions a user holds in the current context. */
data class AccessDecision(val allowed: Boolean, val missing: List<String>)

fun EndpointRule.decide(granted: Set<String>): AccessDecision {
    val missing = all.filter { it !in granted }.toMutableList()
    if (any.isNotEmpty() && any.none { it in granted }) missing += any.joinToString(" or ")
    return AccessDecision(missing.isEmpty(), missing)
}

private val catalogByCode: Map<String, PermissionInfo> = PERMISSION_CATALOG.associateBy { it.code }

/** Friendly name of a permission code, e.g. STUDENT_VIEW -> "View Students". */
fun permissionName(code: String): String = catalogByCode[code]?.name ?: code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/** "A or B" strings produced for any-of groups are mapped name by name. */
fun describeMissing(missing: List<String>): String = missing.joinToString(", ") { item ->
    item.split(" or ").joinToString(" or ") { permissionName(it) }
}

object EndpointAccess {
    private val index: Map<String, EndpointRule> = ENDPOINT_RULES.associateBy { it.method + " " + it.path }

    fun rule(method: String, path: String): EndpointRule? = index[method.uppercase() + " " + path]

    /** True only when the operation is known and the user holds everything it needs. */
    fun allowed(granted: Set<String>, method: String, path: String): Boolean =
        rule(method, path)?.decide(granted)?.allowed == true
}

/**
 * Which app modules a user should see. A module is shown when the user can call at least one of its landing
 * operations, using the real backend requirements (including the URL-level prerequisites), so nobody is shown
 * a screen whose first request would be refused.
 */
object ModuleAccess {
    internal val probes: Map<String, List<Pair<String, String>>> = mapOf(
        "CAMPUSES_MODULE" to listOf("GET" to "/branches"),
        "GRADE_SCALES_MODULE" to listOf("GET" to "/grade-scales"),
        "SETTINGS_MODULE" to listOf("GET" to "/organizations/settings"),
        "SCHOOL_VIEW" to listOf("GET" to "/organizations/me"),
        "STUDENT_VIEW" to listOf("GET" to "/students"),
        "ACADEMIC_SESSION_VIEW" to listOf("GET" to "/academic-sessions"),
        "CLASS_SECTION_VIEW" to listOf("GET" to "/academics/class-sections", "GET" to "/academics/classes", "GET" to "/academics/subjects"),
        "STAFF_VIEW" to listOf("GET" to "/staff"),
        "PARENT_VIEW" to listOf("GET" to "/users/branch/parents"),
        "PARENT_PORTAL_VIEW" to listOf("GET" to "/parents/me/children"),
        "MY_CHILDREN_MODULE" to listOf("GET" to "/parents/me/children"),
        "PARENT_PORTAL_SCHEDULE_MODULE" to listOf("GET" to "/parents/me/children", "GET" to "/children/{studentId}/timetable",
            "GET" to "/children/{studentId}/assessments", "GET" to "/parents/me/assignments", "GET" to "/me/timetable",
            "GET" to "/me/assessments"),
        "PUBLIC_SCHEDULE_SETTINGS_MODULE" to listOf("GET" to "/schedule-public-settings"),
        "ATTENDANCE_VIEW" to listOf("POST" to "/attendance/sync", "GET" to "/attendance/missed"),
        "ASSESSMENT_VIEW" to listOf("GET" to "/grading/assessments", "GET" to "/grading/scores/subject"),
        "ANNOUNCEMENT_VIEW" to listOf("GET" to "/notifications/broadcasts", "POST" to "/notifications/broadcast"),
        "REPORTS_AUDIT_MODULE" to listOf("GET" to "/reports/jobs", "GET" to "/audit/logs"),
        "LIBRARY_MODULE" to listOf("GET" to "/library/books", "GET" to "/library/loans", "GET" to "/library/reports"),
        "COMMUNICATION_MODULE" to listOf("GET" to "/communication/announcements", "GET" to "/communication/messages", "GET" to "/notifications"),
        "NEWS_MODULE" to listOf("GET" to "/communication/announcements"),
        "MESSAGES_MODULE" to listOf("GET" to "/communication/messages"),
        "NOTIFICATIONS_MODULE" to listOf("GET" to "/notifications"),
        "CALENDAR_MODULE" to listOf("GET" to "/calendar-events"),
        "ASSIGNMENTS_MODULE" to listOf("GET" to "/assignments", "GET" to "/assignments/reports/overview"),
        "TIMETABLE_AUTHORING_MODULE" to listOf("GET" to "/timetables", "GET" to "/venues", "GET" to "/timetable-periods"),
        "FORMS_MODULE" to listOf("GET" to "/forms", "GET" to "/forms/available", "GET" to "/custom-fields/user-registration"),
        "CHILD_SCHEDULE_MODULE" to listOf("GET" to "/parents/me/children", "GET" to "/children/{studentId}/timetable"),
        "CHILD_ASSIGNMENTS_MODULE" to listOf("GET" to "/parents/me/children", "GET" to "/parents/me/assignments"),
        "CUSTOM_FIELDS_MODULE" to listOf("GET" to "/custom-fields/user-registration", "GET" to "/custom-fields/student-onboarding"),
        "ASSESSMENT_SCHEDULING_MODULE" to listOf("GET" to "/assessments"),
        "FILES_MODULE" to listOf("GET" to "/assets"),
        "ORGANIZATION_OVERVIEW_MODULE" to listOf("GET" to "/dashboard/organization-overview"),
        "FINANCE_MODULE" to listOf("GET" to "/finance/bills", "GET" to "/fee-structures", "GET" to "/finance/transactions", "GET" to "/finance/reports"),
        "PAYMENT_SETTINGS_MODULE" to listOf("GET" to "/finance/payment-settings"),
        "SUBSCRIPTION_MODULE" to listOf("GET" to "/subscription/current"),
        "RESULT_VIEW" to listOf("GET" to "/report-card/results/staff/student/{studentId}/term/{termId}"),
        "MANAGE_ACCESS" to listOf("GET" to "/users", "GET" to "/roles"),
        "GATE_MODULE" to listOf("GET" to "/gate/dashboard", "GET" to "/gate/campus", "GET" to "/gate/activity",
            "GET" to "/gate/reports/pickups", "POST" to "/gate/pickups/verify", "POST" to "/gate/student-cards/scan"),
        "STUDENT_SAFETY_MODULE" to listOf("GET" to "/gate/campus", "GET" to "/gate/activity", "GET" to "/gate/reports/pickups"),
        "CHILD_SAFETY_MODULE" to listOf("GET" to "/parents/me/gate/children/{studentId}/summary",
            "GET" to "/parents/me/gate/children/{studentId}/timeline")
    )

    private val careerPermissions = setOf(
        "CAREER_VACANCY_VIEW",
        "CAREER_APPLICATION_VIEW",
        "CAREER_INTERVIEW_VIEW",
        "CAREER_INTERVIEW_ASSIGNED_VIEW",
        "CAREER_INTERVIEW_MANAGE",
        "CAREER_EVALUATION_TEMPLATE_MANAGE",
        "CAREER_EVALUATION_VIEW",
        "CAREER_EVALUATION_SUBMIT",
        "CAREER_OFFER_VIEW",
        "CAREER_ONBOARDING_VIEW",
        "CAREER_ONBOARDING_MANAGE",
        "CAREER_ONBOARDING_APPROVE",
        "CAREER_ONBOARDING_TEMPLATE_MANAGE"
    )

    fun visible(moduleId: String, granted: Set<String>): Boolean {
        if (moduleId == "CAREERS_MODULE") return granted.any { it in careerPermissions }
        val checks = probes[moduleId] ?: return moduleId in granted
        return checks.any { (method, path) -> EndpointAccess.allowed(granted, method, path) }
    }
}
