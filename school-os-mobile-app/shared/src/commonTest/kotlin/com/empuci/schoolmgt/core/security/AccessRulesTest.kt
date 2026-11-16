package com.empuci.schoolmgt.core.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AccessRulesTest {
    @Test
    fun everyRuleIsUniqueLabelledAndUsesKnownPermissions() {
        val keys = ENDPOINT_RULES.map { it.method + " " + it.path }
        assertEquals(keys.size, keys.toSet().size, "duplicate endpoint rules")
        val known = PERMISSION_CATALOG.map { it.code }.toSet()
        ENDPOINT_RULES.forEach { rule ->
            assertTrue(rule.label.isNotBlank(), "no label for ${rule.method} ${rule.path}")
            (rule.all + rule.any).forEach { assertTrue(it in known, "unknown permission $it on ${rule.path}") }
            assertTrue(rule.all.isNotEmpty() || rule.any.isNotEmpty(), "rule without a permission: ${rule.path}")
        }
    }

    @Test
    fun everyModuleProbePointsAtARealOperation() {
        ModuleAccess.probes.forEach { (module, checks) ->
            checks.forEach { (method, path) -> assertNotNull(EndpointAccess.rule(method, path), "$module probes unknown $method $path") }
        }
    }

    @Test
    fun urlLevelPrerequisitesAreEnforced() {
        // Creating a user also needs the URL-level view permission on /users.
        val rule = EndpointAccess.rule("POST", "/users")!!
        assertTrue("USER_VIEW" in rule.all && "USER_CREATE" in rule.all)
        assertFalse(rule.decide(setOf("USER_CREATE")).allowed)
        assertEquals(listOf("USER_VIEW"), rule.decide(setOf("USER_CREATE")).missing)
        assertTrue(rule.decide(setOf("USER_VIEW", "USER_CREATE")).allowed)
    }

    @Test
    fun modulesFollowTheRealBackendRequirements() {
        assertFalse(ModuleAccess.visible("ATTENDANCE_VIEW", setOf("ATTENDANCE_MARK")), "marking alone is refused by the API")
        assertTrue(ModuleAccess.visible("ATTENDANCE_VIEW", setOf("ATTENDANCE_VIEW")))
        assertFalse(ModuleAccess.visible("LIBRARY_MODULE", emptySet()))
        assertTrue(ModuleAccess.visible("LIBRARY_MODULE", setOf("BOOK_VIEW")))
        assertFalse(ModuleAccess.visible("CAMPUSES_MODULE", setOf("STUDENT_VIEW")))
        assertTrue(ModuleAccess.visible("COMMUNICATION_MODULE", setOf("ANNOUNCEMENT_VIEW")))
        assertTrue(ModuleAccess.visible("STUDENT_VIEW", setOf("STUDENT_VIEW")))
    }

    @Test
    fun friendlyNamesFallBackToReadableCodes() {
        assertEquals("View Students", permissionName("STUDENT_VIEW"))
        assertEquals("Some new thing", permissionName("SOME_NEW_THING"))
        assertEquals("View Students or View Staff", describeMissing(listOf("STUDENT_VIEW or STAFF_VIEW")))
    }
}
