package com.empuci.schoolmgt.core.navigation

/**
 * Typed top-level destinations for the school workspace.
 *
 * The route key is persisted with rememberSaveable so process recreation restores
 * the same screen; navigation code never manipulates a bag of booleans again.
 */
sealed interface AppRoute {

    val key: String
    val moduleId: String

    data object Home : AppRoute {
        override val key = "HOME"
        override val moduleId = "HOME"
    }

    data object Onboarding : AppRoute {
        override val key = "ONBOARDING"
        override val moduleId = "HOME"
    }

    data object Campuses : AppRoute {
        override val key = "CAMPUSES"
        override val moduleId = "CAMPUSES_MODULE"
    }

    data object GradeScales : AppRoute {
        override val key = "GRADE_SCALES"
        override val moduleId = "GRADE_SCALES_MODULE"
    }

    data object Settings : AppRoute {
        override val key = "SETTINGS"
        override val moduleId = "SETTINGS_MODULE"
    }

    data object Broadcast : AppRoute {
        override val key = "BROADCAST"
        override val moduleId = "ANNOUNCEMENT_VIEW"
    }

    data object Reports : AppRoute {
        override val key = "REPORTS"
        override val moduleId = "REPORTS_AUDIT_MODULE"
    }

    data object Library : AppRoute {
        override val key = "LIBRARY"
        override val moduleId = "LIBRARY_MODULE"
    }

    data object Legal : AppRoute {
        override val key = "LEGAL"
        override val moduleId = ""
    }

    data object Support : AppRoute {
        override val key = "SUPPORT"
        override val moduleId = ""
    }

    data class Communication(val tab: String, val generation: Int) : AppRoute {
        override val key = "COMMUNICATION:$tab:$generation"
        override val moduleId = "COMMUNICATION_MODULE"
    }

    data object Calendar : AppRoute {
        override val key = "CALENDAR"
        override val moduleId = "CALENDAR_MODULE"
    }

    data object Finance : AppRoute {
        override val key = "FINANCE"
        override val moduleId = "FINANCE_MODULE"
    }

    data object PaymentSettings : AppRoute {
        override val key = "PAYMENT_SETTINGS"
        override val moduleId = "PAYMENT_SETTINGS_MODULE"
    }

    data object Subscription : AppRoute {
        override val key = "SUBSCRIPTION"
        override val moduleId = "SUBSCRIPTION_MODULE"
    }

    data class ParentPortal(val childId: String? = null, val tab: String = "Timetable") : AppRoute {
        override val key = if (childId == null && tab == "Timetable") "PARENT_PORTAL" else "PARENT_PORTAL|${childId.orEmpty()}|$tab"
        override val moduleId = "PARENT_PORTAL_SCHEDULE_MODULE"
    }

    data class ChildSchedule(val childId: String? = null) : AppRoute {
        override val key = if (childId == null) "CHILD_SCHEDULE" else "CHILD_SCHEDULE|$childId"
        override val moduleId = "PARENT_PORTAL_VIEW"
    }

    data class ChildAssignments(val childId: String? = null) : AppRoute {
        override val key = if (childId == null) "CHILD_ASSIGNMENTS" else "CHILD_ASSIGNMENTS|$childId"
        override val moduleId = "PARENT_PORTAL_VIEW"
    }

    data object MyChildren : AppRoute {
        override val key = "MY_CHILDREN"
        override val moduleId = "PARENT_PORTAL_VIEW"
    }

    data object PublicScheduleSettings : AppRoute {
        override val key = "PUBLIC_SCHEDULE_SETTINGS"
        override val moduleId = "PUBLIC_SCHEDULE_SETTINGS_MODULE"
    }

    data object Assignments : AppRoute {
        override val key = "ASSIGNMENTS"
        override val moduleId = "ASSIGNMENTS_MODULE"
    }

    data object TimetableAuthoring : AppRoute {
        override val key = "TIMETABLE_AUTHORING"
        override val moduleId = "TIMETABLE_AUTHORING_MODULE"
    }

    data object Forms : AppRoute {
        override val key = "FORMS"
        override val moduleId = "FORMS_MODULE"
    }

    data object CustomFields : AppRoute {
        override val key = "CUSTOM_FIELDS"
        override val moduleId = "FORMS_MODULE"
    }

    data object AssessmentScheduling : AppRoute {
        override val key = "ASSESSMENT_SCHEDULING"
        override val moduleId = "ASSESSMENT_SCHEDULING_MODULE"
    }

    data object Files : AppRoute {
        override val key = "FILES"
        override val moduleId = "FILES_MODULE"
    }

    data object OrganizationOverview : AppRoute {
        override val key = "ORGANIZATION_OVERVIEW"
        override val moduleId = "ORGANIZATION_OVERVIEW_MODULE"
    }

    data object Gate : AppRoute {
        override val key = "GATE"
        override val moduleId = "GATE_MODULE"
    }

    data object ChildSafety : AppRoute {
        override val key = "CHILD_SAFETY"
        override val moduleId = "CHILD_SAFETY_MODULE"
    }

    data object StudentSafety : AppRoute {
        override val key = "STUDENT_SAFETY"
        override val moduleId = "STUDENT_SAFETY_MODULE"
    }

    data object Careers : AppRoute {
        override val key = "CAREERS"
        override val moduleId = "CAREERS_MODULE"
    }

    data object Security : AppRoute {
        override val key = "SECURITY"
        override val moduleId = "SECURITY"
    }

    data object TenantData : AppRoute {
        override val key = "TENANT_DATA"
        override val moduleId = "TENANT_DATA"
    }

    data object ReportCards : AppRoute {
        override val key = "REPORT_CARDS"
        override val moduleId = "RESULT_VIEW"
    }

    data object Assessment : AppRoute {
        override val key = "ASSESSMENT"
        override val moduleId = "ASSESSMENT_VIEW"
    }

    data object Attendance : AppRoute {
        override val key = "ATTENDANCE"
        override val moduleId = "ATTENDANCE_VIEW"
    }

    data object Parents : AppRoute {
        override val key = "PARENTS"
        override val moduleId = "PARENT_VIEW"
    }

    data object Staff : AppRoute {
        override val key = "STAFF"
        override val moduleId = "STAFF_VIEW"
    }

    data object AcademicSetup : AppRoute {
        override val key = "ACADEMIC_SETUP"
        override val moduleId = "CLASS_SECTION_VIEW"
    }

    data object Academics : AppRoute {
        override val key = "ACADEMICS"
        override val moduleId = "ACADEMIC_SESSION_VIEW"
    }

    data object AccessAdmin : AppRoute {
        override val key = "ACCESS_ADMIN"
        override val moduleId = "MANAGE_ACCESS"
    }

    data object Roles : AppRoute {
        override val key = "ROLES"
        override val moduleId = "ROLE_VIEW"
    }

    data object Students : AppRoute {
        override val key = "STUDENTS"
        override val moduleId = "STUDENT_VIEW"
    }

    data object MyAccess : AppRoute {
        override val key = "MY_ACCESS"
        override val moduleId = "MY_ACCESS"
    }

    data object Profile : AppRoute {
        override val key = "PROFILE"
        override val moduleId = "PROFILE"
    }

    data object School : AppRoute {
        override val key = "SCHOOL"
        override val moduleId = "SCHOOL_VIEW"
    }

    companion object {
        fun fromKey(key: String): AppRoute {
            all.firstOrNull { it.key == key }?.let { return it }
            if (key.startsWith("COMMUNICATION:")) {
                val parts = key.split(":")
                return Communication(parts.getOrNull(1) ?: "ANNOUNCEMENTS", parts.getOrNull(2)?.toIntOrNull() ?: 0)
            }
            if (key.startsWith("CHILD_SCHEDULE|")) return AppRoute.ChildSchedule(childId = key.substringAfter("|").takeIf { it.isNotBlank() })
            if (key == "CHILD_SCHEDULE") return AppRoute.ChildSchedule()
            if (key.startsWith("CHILD_ASSIGNMENTS|")) return AppRoute.ChildAssignments(childId = key.substringAfter("|").takeIf { it.isNotBlank() })
            if (key == "CHILD_ASSIGNMENTS") return AppRoute.ChildAssignments()
            if (key.startsWith("PARENT_PORTAL|")) {
                val parts = key.split("|")
                val child = parts.getOrNull(1)?.let { value -> if (value.isBlank()) null else value }
                val tab = parts.getOrNull(2)?.let { value -> if (value.isBlank()) "Timetable" else value } ?: "Timetable"
                return AppRoute.ParentPortal(childId = child, tab = tab)
            }
            if (key == "PARENT_PORTAL") return AppRoute.ParentPortal()
            return Home
        }

        fun fromModuleId(id: String): AppRoute? = when (id) {
            "HOME" -> Home
            "CAMPUSES_MODULE" -> Campuses
            "GRADE_SCALES_MODULE" -> GradeScales
            "SETTINGS_MODULE" -> Settings
            "ANNOUNCEMENT_VIEW" -> Broadcast
            "REPORTS_AUDIT_MODULE" -> Reports
            "LIBRARY_MODULE" -> Library
            "COMMUNICATION_MODULE", "NEWS_MODULE" -> Communication("ANNOUNCEMENTS", 0)
            "MESSAGES_MODULE" -> Communication("MESSAGES", 0)
            "NOTIFICATIONS_HISTORY", "NOTIFICATIONS_MODULE" -> Communication("INBOX", 0)
            "CALENDAR_MODULE" -> Calendar
            "FINANCE_MODULE" -> Finance
            "PAYMENT_SETTINGS_MODULE" -> PaymentSettings
            "SUBSCRIPTION_MODULE" -> Subscription
            "PARENT_PORTAL_VIEW", "MY_CHILDREN_MODULE" -> MyChildren
            "CHILD_SCHEDULE_MODULE" -> AppRoute.ChildSchedule()
            "CHILD_ASSIGNMENTS_MODULE" -> AppRoute.ChildAssignments()
            "PARENT_PORTAL_SCHEDULE_MODULE" -> AppRoute.ParentPortal()
            "PUBLIC_SCHEDULE_SETTINGS_MODULE" -> PublicScheduleSettings
            "ASSIGNMENTS_MODULE" -> Assignments
            "TIMETABLE_AUTHORING_MODULE" -> TimetableAuthoring
            "FORMS_MODULE" -> Forms
            "CUSTOM_FIELDS_MODULE" -> CustomFields
            "ASSESSMENT_SCHEDULING_MODULE" -> AssessmentScheduling
            "FILES_MODULE" -> Files
            "ORGANIZATION_OVERVIEW_MODULE" -> OrganizationOverview
            "GATE_MODULE" -> Gate
            "CAREERS_MODULE" -> Careers
            "CHILD_SAFETY_MODULE" -> ChildSafety
            "STUDENT_SAFETY_MODULE" -> StudentSafety
            "STUDENT_VIEW" -> Students
            "MANAGE_ACCESS" -> AccessAdmin
            "ROLE_VIEW" -> Roles
            "ACADEMIC_SESSION_VIEW" -> Academics
            "CLASS_SECTION_VIEW" -> AcademicSetup
            "STAFF_VIEW" -> Staff
            "PARENT_VIEW" -> Parents
            "ATTENDANCE_VIEW" -> Attendance
            "ASSESSMENT_VIEW" -> Assessment
            "RESULT_VIEW" -> ReportCards
            "MY_ACCESS" -> MyAccess
            "PROFILE" -> Profile
            "SECURITY" -> Security
            "TENANT_DATA" -> TenantData
            "SCHOOL_VIEW" -> School
            else -> null
        }

        private val all: List<AppRoute> = listOf(
            Home, Onboarding, Campuses, GradeScales, Settings, Broadcast, Reports, Library,
            Legal, Support, Calendar, Finance, PaymentSettings, Subscription, ParentPortal(), MyChildren, PublicScheduleSettings,
            Assignments, TimetableAuthoring, Forms, CustomFields, AssessmentScheduling, Files, OrganizationOverview, Gate, Careers, StudentSafety, ChildSafety, ReportCards, Assessment, Attendance, Parents,
            Staff, AcademicSetup, Academics, AccessAdmin, Roles, Students, MyAccess, Profile, Security, TenantData, School
        )
    }
}
