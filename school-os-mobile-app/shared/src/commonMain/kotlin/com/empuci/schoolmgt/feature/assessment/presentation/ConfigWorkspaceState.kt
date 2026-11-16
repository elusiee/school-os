package com.empuci.schoolmgt.feature.assessment.presentation

import com.empuci.schoolmgt.feature.assessment.data.AssessmentRule
import com.empuci.schoolmgt.feature.assessment.domain.*

internal fun defaultConfigItems() = listOf(
    EditableAssessment("CA 1", "10", "10", "1"),
    EditableAssessment("CA 2", "10", "10", "2"),
    EditableAssessment("Examination", "80", "80", "3")
)

data class ConfigWorkspaceState(
    val editorOpen: Boolean = false,
    val termSessionNames: Map<String, String> = emptyMap(),
    val scope: ConfigScope = ConfigScope.Subject(""),
    val lockScope: ConfigScope = ConfigScope.Subject(""),
    val selectedSubjectIds: Set<String> = emptySet(),
    val selectionInitialized: Boolean = false,
    val items: List<EditableAssessment> = defaultConfigItems(),
    val configsComplete: Boolean = false,
    val conflict: String? = null,
    val conflictWholeClass: Boolean = false
) {
    val validation get() = validateAssessmentItems(items)
}

data class ConfigSubjectGroup(val key: String, val subjectId: String?, val name: String,
    val classLabel: String, val rules: List<AssessmentRule>, val legacy: Boolean = false) {
    val status: String get() = when {
        subjectId == null -> "Needs cleanup"
        rules.isEmpty() -> "Not configured"
        rules.all { it.locked } -> "Locked"
        else -> "Draft"
    }
}
