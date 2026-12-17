package com.empuci.schoolmgt.core.security

import com.empuci.schoolmgt.feature.auth.data.model.RoleAssignmentDto

/** Only a menu visibility hint. Backend authorization remains mandatory. */
object PermissionEvaluator {
    fun applicableAssignments(
        session: UserSession,
        activeBranchId: String?
    ): List<RoleAssignmentDto> = session.user.assignments.filter { assignment ->
        val scope = assignment.scope
        val organizationMatches = scope.organization?.id == session.user.organizationId

        if (!organizationMatches) return@filter false

        when (scope.type) {
            "ORGANIZATION" -> true
            "BRANCH" -> activeBranchId != null && scope.branch?.id == activeBranchId
            else -> false // fail closed on unknown scope types
        }
    }

    fun hasPermissionForMenu(
        session: UserSession,
        activeBranchId: String?,
        permissionCode: String
    ): Boolean = applicableAssignments(session, activeBranchId).any {
        permissionCode in it.permissions
    }

    fun visiblePermissionCodes(
        session: UserSession,
        activeBranchId: String?
    ): List<String> = applicableAssignments(session, activeBranchId)
        .flatMap { it.permissions }
        .distinct()
        .sorted()

    fun isParentPortal(session: UserSession, activeBranchId: String?): Boolean {
        return hasPermissionForMenu(session, activeBranchId, "PARENT_PORTAL_VIEW")
    }

    /** Only explicitly represented branch assignments; org-wide branch discovery needs an API. */
    fun explicitBranches(session: UserSession): List<Pair<String, String>> =
        session.user.assignments.mapNotNull { assignment ->
            if (assignment.scope.type != "BRANCH" ||
                assignment.scope.organization?.id != session.user.organizationId
            ) return@mapNotNull null
            val branch = assignment.scope.branch ?: return@mapNotNull null
            branch.id to (branch.name ?: "Branch ${branch.id.take(8)}")
        }.distinctBy { it.first }
}
