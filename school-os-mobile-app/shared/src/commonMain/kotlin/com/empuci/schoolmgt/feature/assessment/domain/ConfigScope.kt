package com.empuci.schoolmgt.feature.assessment.domain

/** A real subject is always required for create; WholeClass expands to the selected catalog IDs. */
sealed interface ConfigScope {
    object WholeClass : ConfigScope
    data class Subject(val subjectId: String) : ConfigScope
}
