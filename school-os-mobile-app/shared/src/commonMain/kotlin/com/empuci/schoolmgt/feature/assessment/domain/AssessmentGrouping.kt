package com.empuci.schoolmgt.feature.assessment.domain

import com.empuci.schoolmgt.feature.assessment.data.AssessmentRule

/** An absent subject id is class-wide ONLY when the response explicitly reports a null subject. */
fun subjectLabel(rule: AssessmentRule, subjectNames: Map<String, String>): String = when {
    !rule.subjectName.isNullOrBlank() -> rule.subjectName
    !rule.subjectId.isNullOrBlank() -> subjectNames[rule.subjectId]
        ?: "Subject (name unavailable)"
    rule.subjectScopeKnown -> "All subjects"
    else -> "Subject scope unavailable"
}

fun subjectFilterId(rule: AssessmentRule): String = when {
    !rule.subjectId.isNullOrBlank() -> rule.subjectId
    !rule.subjectName.isNullOrBlank() -> "name:${rule.subjectName.lowercase()}"
    rule.subjectScopeKnown -> "__all__"
    else -> "__unknown__"
}

data class AssessmentRuleGroup(
    val key: String,
    val className: String,
    val termName: String,
    val sessionName: String,
    val subjectName: String,
    val subjectKey: String,
    val rules: List<AssessmentRule>
) {
    val isLocked: Boolean get() = rules.any { it.locked }
    val totalWeight: String get() {
        val total = rules.mapNotNull { it.weight.toDoubleOrNull() }.sum()
        return if (total % 1.0 == 0.0) total.toInt().toString() else total.toString()
    }
}

fun groupAssessmentRules(
    rules: List<AssessmentRule>,
    subjectNames: Map<String, String>,
    filter: String = "__every__",
    search: String = ""
): List<AssessmentRuleGroup> {
    val q = search.trim().lowercase()
    return rules.groupBy { rule ->
        listOf(
            rule.sessionName.orEmpty(), rule.termId ?: rule.termName.orEmpty(),
            rule.classId ?: rule.className.orEmpty(), subjectFilterId(rule)
        ).joinToString("|")
    }.map { (key, items) ->
        val first = items.first()
        AssessmentRuleGroup(
            key = key, className = first.className?.takeIf { it.isNotBlank() } ?: "Class unavailable",
            termName = first.termName?.takeIf { it.isNotBlank() } ?: "Term unavailable",
            sessionName = first.sessionName.orEmpty(),
            subjectName = subjectLabel(first, subjectNames), subjectKey = subjectFilterId(first),
            rules = items.sortedWith(compareBy({ it.sequence }, { it.name }))
        )
    }.filter { group ->
        (filter == "__every__" || group.subjectKey == filter) &&
            (q.isEmpty() || listOf(group.subjectName, group.className, group.termName, group.sessionName)
                .any { it.lowercase().contains(q) })
    }.sortedWith(compareBy({ it.subjectName.lowercase() }, { it.className.lowercase() }, { it.termName.lowercase() }))
}
