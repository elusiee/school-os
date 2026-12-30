package com.empuci.schoolmgt.core.security

import com.empuci.schoolmgt.feature.auth.data.model.RoleAssignmentDto
import com.empuci.schoolmgt.feature.auth.data.model.RoleDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopeDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopedEntityDto
import com.empuci.schoolmgt.feature.auth.data.model.UserDto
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
    fun pickupPolicyEndpointsRequireTheMatchingManagementPermission() {
        val schoolRead = EndpointAccess.rule("GET", "/gate/students/{studentId}/pickup-requirement")!!
        val schoolWrite = EndpointAccess.rule("PUT", "/gate/students/{studentId}/pickup-requirement")!!
        val parentRead = EndpointAccess.rule("GET", "/parents/me/gate/pickup-preferences")!!
        val parentWrite = EndpointAccess.rule("PUT", "/parents/me/gate/pickup-preferences")!!

        assertEquals(listOf("GATE_STUDENT_DISMISSAL_MANAGE"), schoolRead.all)
        assertEquals(listOf("GATE_STUDENT_DISMISSAL_MANAGE"), schoolWrite.all)
        assertEquals(listOf("PARENT_PORTAL_VIEW"), parentRead.all)
        assertEquals(listOf("PARENT_PORTAL_VIEW"), parentWrite.all)
        assertTrue(parentRead.schoolWide)
        assertTrue(parentWrite.schoolWide)
    }

    @Test
    fun friendlyNamesFallBackToReadableCodes() {
        assertEquals("View Students", permissionName("STUDENT_VIEW"))
        assertEquals("Some new thing", permissionName("SOME_NEW_THING"))
        assertEquals("View Students or View Staff", describeMissing(listOf("STUDENT_VIEW or STAFF_VIEW")))
    }

    @Test
    fun parentPortalModeRequiresTheExplicitPortalPermission() {
        fun session(roleName: String, permissions: List<String>, systemRole: Boolean = true) = UserSession(
            schoolSlug = "school",
            accessToken = "access",
            refreshToken = "refresh",
            user = UserDto(
                id = "user",
                email = "parent@example.test",
                firstName = "Parent",
                lastName = "User",
                organizationId = "org",
                assignments = listOf(
                    RoleAssignmentDto(
                        assignmentId = "assignment",
                        role = RoleDto(id = "role", name = roleName, systemRole = systemRole),
                        scope = ScopeDto(
                            type = "ORGANIZATION",
                            organization = ScopedEntityDto(id = "org")
                        ),
                        permissions = permissions
                    )
                )
            )
        )

        assertTrue(PermissionEvaluator.isParentPortal(session("PARENT", listOf("PARENT_PORTAL_VIEW")), null))
        assertFalse(PermissionEvaluator.isParentPortal(session("PARENT", listOf("DASHBOARD_VIEW")), null))
        assertTrue(hasSchoolOwnerOrganizationRole(session("SCHOOL_OWNER", emptyList())))
        assertFalse(hasSchoolOwnerOrganizationRole(session("SCHOOL_OWNER", emptyList(), systemRole = false)))
        assertTrue(ModuleAccess.visible("CAREERS_MODULE", setOf("CAREER_VACANCY_VIEW")))
        assertFalse(ModuleAccess.visible("CAREERS_MODULE", setOf("STUDENT_VIEW")))
    }

    @Test
    fun roleFocusNarrowsVisiblePermissionsAndParentMode() {
        val session = UserSession(
            schoolSlug = "school",
            accessToken = "access",
            refreshToken = "refresh",
            user = UserDto(
                id = "user",
                email = "both@example.test",
                firstName = "Multi",
                lastName = "Role",
                organizationId = "org",
                assignments = listOf(
                    RoleAssignmentDto(
                        assignmentId = "a-teacher",
                        role = RoleDto(id = "r1", name = "TEACHER", systemRole = true),
                        scope = ScopeDto(type = "ORGANIZATION", organization = ScopedEntityDto(id = "org")),
                        permissions = listOf("ATTENDANCE_VIEW", "CAREER_INTERVIEW_ASSIGNED_VIEW")
                    ),
                    RoleAssignmentDto(
                        assignmentId = "a-parent",
                        role = RoleDto(id = "r2", name = "PARENT", systemRole = true),
                        scope = ScopeDto(type = "ORGANIZATION", organization = ScopedEntityDto(id = "org")),
                        permissions = listOf("PARENT_PORTAL_VIEW")
                    )
                )
            )
        )
        assertTrue(PermissionEvaluator.isParentPortal(session, null, activeAssignmentId = null))
        assertFalse(PermissionEvaluator.isParentPortal(session, null, activeAssignmentId = "a-teacher"))
        assertTrue(PermissionEvaluator.isParentPortal(session, null, activeAssignmentId = "a-parent"))
        assertEquals(
            listOf("ATTENDANCE_VIEW", "CAREER_INTERVIEW_ASSIGNED_VIEW"),
            PermissionEvaluator.visiblePermissionCodes(session, null, activeAssignmentId = "a-teacher")
        )
    }
}
