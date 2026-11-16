package com.empuci.schoolmgt.feature.onboarding

import com.empuci.schoolmgt.core.security.EndpointAccess
import com.empuci.schoolmgt.core.security.ModuleAccess
import com.empuci.schoolmgt.core.security.PERMISSION_CATALOG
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
    fun theTeacherRoleGetsUrlLevelPrerequisitesAutomatically() {
        val teacher = STARTER_ROLES.first { it.name == "Teacher" }.permissionCodes().toSet()
        assertTrue("ATTENDANCE_VIEW" in teacher && "ATTENDANCE_MARK" in teacher, "marking attendance also needs viewing it")
        assertFalse("STUDENT_CREATE" in teacher)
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
