package com.empuci.schoolmgt.core.ui.components

import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.model.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CampusDiscoveryTest {

    private fun session(permissions: List<String>): UserSession = UserSession(
        schoolSlug = "greenfield-academy",
        accessToken = "token",
        refreshToken = "refresh",
        user = UserDto(
            id = "u", email = "a@b.c", firstName = "A", lastName = "B",
            organizationId = "org",
            assignments = listOf(
                RoleAssignmentDto(
                    assignmentId = "a",
                    role = RoleDto("r", "PARENT"),
                    scope = ScopeDto("ORGANIZATION", organization = ScopedEntityDto("org")),
                    permissions = permissions
                )
            )
        )
    )

    @Test
    fun parentPortalNeverNeedsCampusDiscovery() {
        val parent = session(listOf("PARENT_PORTAL_VIEW", "STUDENT_VIEW", "ASSESSMENT_VIEW", "ATTENDANCE_VIEW"))
        assertFalse(requiresCampusDiscovery(parent), "parents use relationship-scoped endpoints")
    }

    @Test
    fun organizationRolesWithoutBranchGrantsStillNeedDiscovery() {
        val staff = session(listOf("STUDENT_VIEW", "BRANCH_VIEW"))
        assertTrue(requiresCampusDiscovery(staff))
    }
}
