package com.empuci.schoolmgt.feature.onboarding

import com.empuci.schoolmgt.core.security.EndpointAccess
import com.empuci.schoolmgt.core.security.ModuleAccess
import com.empuci.schoolmgt.core.security.PERMISSION_CATALOG
import com.empuci.schoolmgt.core.security.PERMISSION_MODULE_TITLES
import com.empuci.schoolmgt.core.security.decide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OnboardingGuideTest {
    @Test
    fun stepsAreUniqueOrderedAndPointAtRealModules() {
        val ids = GUIDE_STEPS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        GUIDE_STEPS.forEachIndexed { index, step ->
            step.needs.forEach { need ->
                val position = ids.indexOf(need)
                assertTrue(position in 0 until index, "${step.id} needs $need which does not come earlier")
            }
            assertTrue(step.how.isNotEmpty() && step.why.isNotBlank(), "${step.id} has no instructions")
            assertTrue(step.target in ModuleAccess.probes, "${step.id} opens an unknown module ${step.target}")
        }
        assertTrue(GUIDE_STEPS.count { !it.optional } >= 10)
    }

    @Test
    fun everyStarterRoleCanDoEverythingItPromises() {
        val known = PERMISSION_CATALOG.map { it.code }.toSet()
        STARTER_ROLES.forEach { role ->
            val codes = role.permissionCodes()
            assertTrue(codes.isNotEmpty() && codes.all { it in known }, "${role.name} has unknown permissions")
            role.operations.forEach { (method, path) ->
                val rule = EndpointAccess.rule(method, path)
                assertNotNull(rule, "${role.name} uses unknown $method $path")
                assertTrue(rule.decide(codes.toSet()).allowed, "${role.name} cannot $method $path")
            }
        }
        assertEquals(STARTER_ROLES.size, STARTER_ROLES.map { it.name }.toSet().size)
    }

    @Test
    fun teacherStarterMatchesTheApprovedThirtyPermissionProfile() {
        val teacher = STARTER_ROLES.first { it.name == "Teacher" }.permissionCodes().toSet()
        val approved = setOf(
            "DASHBOARD_VIEW", "ACADEMIC_SESSION_VIEW", "TERM_VIEW", "CLASS_VIEW", "CLASS_SECTION_VIEW",
            "SUBJECT_VIEW", "STUDENT_VIEW", "ATTENDANCE_VIEW", "ATTENDANCE_MARK", "ATTENDANCE_UPDATE",
            "ASSESSMENT_VIEW", "ASSESSMENT_SCHEDULE_VIEW", "SCORE_VIEW", "SCORE_CREATE", "SCORE_UPDATE",
            "SCORE_SUBMIT", "ASSIGNMENT_VIEW", "ASSIGNMENT_CREATE", "ASSIGNMENT_UPDATE", "ASSIGNMENT_PUBLISH",
            "ASSIGNMENT_TRACK", "ASSIGNMENT_SCORE", "TIMETABLE_VIEW", "ANNOUNCEMENT_VIEW", "MESSAGE_VIEW",
            "MESSAGE_SEND", "NOTIFICATION_VIEW", "RESULT_VIEW", "ASSET_UPLOAD", "ASSET_VIEW"
        )
        assertEquals(30, teacher.size)
        assertEquals(approved, teacher)
        assertFalse("STUDENT_CREATE" in teacher)
        assertFalse("SCORE_DELETE" in teacher)
        assertFalse("ASSESSMENT_CONFIG_MANAGE" in teacher)
    }

    @Test
    fun permissionCatalogueIncludesTheLatestBackendSeedCodes() {
        val codes = PERMISSION_CATALOG.map { it.code }
        val expected = setOf(
            "ASSESSMENT_MANAGE_VENUES", "ASSESSMENT_VIEW_ALL",
            "CAREER_APPLICATION_MANAGE", "CAREER_APPLICATION_VIEW", "CAREER_EVALUATION_SUBMIT",
            "CAREER_EVALUATION_TEMPLATE_MANAGE", "CAREER_EVALUATION_VIEW", "CAREER_INTERVIEW_ASSIGNED_VIEW",
            "CAREER_INTERVIEW_MANAGE", "CAREER_INTERVIEW_VIEW", "CAREER_OFFER_MANAGE", "CAREER_OFFER_VIEW",
            "CAREER_ONBOARDING_APPROVE", "CAREER_ONBOARDING_MANAGE", "CAREER_ONBOARDING_TEMPLATE_MANAGE",
            "CAREER_ONBOARDING_VIEW", "CAREER_VACANCY_MANAGE", "CAREER_VACANCY_VIEW", "FORM_SENSITIVE_VIEW",
            "REPORT_CARD_ASSESSMENT_MANAGE", "REPORT_CARD_CUSTOM_DATA_ENTRY", "REPORT_CARD_TEMPLATE_ACTIVATE",
            "REPORT_CARD_TEMPLATE_ASSIGN", "REPORT_CARD_TEMPLATE_CREATE", "REPORT_CARD_TEMPLATE_UPDATE",
            "REPORT_CARD_TEMPLATE_VIEW", "TIMETABLE_VIEW_ALL"
        )
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(expected.all { it in codes })
        assertTrue("CAREERS" in PERMISSION_MODULE_TITLES)
        assertTrue("TIMETABLE" in PERMISSION_MODULE_TITLES)
    }

    @Test
    fun progressFollowsDetectionAndPrerequisites() {
        val owner = setOf("BRANCH_VIEW", "ACADEMIC_SESSION_VIEW", "CLASS_VIEW", "CLASS_SECTION_VIEW", "SUBJECT_VIEW", "ROLE_VIEW", "USER_VIEW", "STAFF_VIEW", "STUDENT_VIEW")
        val fresh = GuideState(eligible = true, granted = owner)
        assertEquals(StepStatus.READY, fresh.status(guideStep("campus")!!))
        assertEquals(StepStatus.WAITING, fresh.status(guideStep("session")!!))
        val afterCampus = fresh.copy(detected = mapOf("campus" to true))
        assertEquals(StepStatus.DONE, afterCampus.status(guideStep("campus")!!))
        assertEquals(StepStatus.READY, afterCampus.status(guideStep("session")!!))
        assertEquals("session", afterCampus.next?.id)
        val confirmed = afterCampus.copy(confirmed = setOf("session"))
        assertEquals(StepStatus.DONE, confirmed.status(guideStep("session")!!))
        assertEquals(2, confirmed.requiredDone)
        assertEquals(StepStatus.NO_ACCESS, GuideState(eligible = true).status(guideStep("campus")!!))
    }

    @Test
    fun listResponsesCanBeArraysOrPages() {
        assertEquals(2, parseItems("""[{"id":"a"},{"id":"b"}]""").size)
        assertEquals(1, parseItems("""{"content":[{"id":"a"}],"page":{"number":0}}""").size)
        assertTrue(parseItems("""{"message":"nothing"}""").isEmpty())
    }
}
