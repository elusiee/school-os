package com.empuci.schoolmgt.core.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppRouteTest {

    private val routes = listOf(
        AppRoute.Home,
        AppRoute.Onboarding,
        AppRoute.Campuses,
        AppRoute.GradeScales,
        AppRoute.Settings,
        AppRoute.Broadcast,
        AppRoute.Reports,
        AppRoute.Library,
        AppRoute.Legal,
        AppRoute.Support,
        AppRoute.Communication("INBOX", 3),
        AppRoute.Gate,
        AppRoute.Careers,
        AppRoute.ChildSafety,
        AppRoute.Forms,
        AppRoute.CustomFields,
        AppRoute.MyChildren,
        AppRoute.ChildSchedule("child-1"),
        AppRoute.ChildAssignments("child-1"),
        AppRoute.PaymentSettings,
        AppRoute.Calendar,
        AppRoute.Finance,
        AppRoute.ReportCards,
        AppRoute.Assessment,
        AppRoute.Attendance,
        AppRoute.Parents,
        AppRoute.Staff,
        AppRoute.AcademicSetup,
        AppRoute.Academics,
        AppRoute.AccessAdmin,
        AppRoute.Students,
        AppRoute.MyAccess,
        AppRoute.Profile,
        AppRoute.School,
    )

    @Test
    fun everyRouteRoundTripsThroughItsKey() {
        routes.forEach { route -> assertEquals(route, AppRoute.fromKey(route.key)) }
    }

    @Test
    fun moduleIdsResolveToTypedRoutes() {
        assertEquals(AppRoute.Students, AppRoute.fromModuleId("STUDENT_VIEW"))
        assertEquals(AppRoute.Finance, AppRoute.fromModuleId("FINANCE_MODULE"))
        assertEquals(AppRoute.Gate, AppRoute.fromModuleId("GATE_MODULE"))
        assertEquals(AppRoute.Careers, AppRoute.fromModuleId("CAREERS_MODULE"))
        assertEquals(AppRoute.CustomFields, AppRoute.fromModuleId("CUSTOM_FIELDS_MODULE"))
        assertEquals(AppRoute.MyChildren, AppRoute.fromModuleId("MY_CHILDREN_MODULE"))
        assertEquals(AppRoute.MyChildren, AppRoute.fromModuleId("PARENT_PORTAL_VIEW"))
        assertEquals(AppRoute.ChildSchedule(), AppRoute.fromModuleId("CHILD_SCHEDULE_MODULE"))
        assertEquals(AppRoute.ChildAssignments(), AppRoute.fromModuleId("CHILD_ASSIGNMENTS_MODULE"))
        assertEquals(AppRoute.ChildSafety, AppRoute.fromModuleId("CHILD_SAFETY_MODULE"))
        assertNull(AppRoute.fromModuleId("UNKNOWN_MODULE"))
    }

    @Test
    fun unknownKeysFallBackToHome() {
        assertEquals(AppRoute.Home, AppRoute.fromKey("does-not-exist"))
    }
}
