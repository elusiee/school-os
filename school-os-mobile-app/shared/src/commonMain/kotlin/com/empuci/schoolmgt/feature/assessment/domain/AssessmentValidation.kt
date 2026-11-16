package com.empuci.schoolmgt.feature.assessment.domain

import com.empuci.schoolmgt.feature.assessment.data.AssessmentItemRequest
import kotlinx.serialization.json.Json

/** Pure decimal-safe validation using hundredths, to match the backend's exact-100 rule. */
data class EditableAssessment(val name: String, val weight: String, val maxScore: String, val sequence: String = "")

data class AssessmentValidation(
    val weightHundredths: Int,
    val error: String?,
    val items: List<AssessmentItemRequest>
)

fun validateAssessmentItems(items: List<EditableAssessment>): AssessmentValidation {
    if (items.isEmpty()) return AssessmentValidation(0, "Add at least one assessment item.", emptyList())
    val parsed = mutableListOf<AssessmentItemRequest>()
    // Sum independently so the live total stays accurate even while a name/maximum is incomplete.
    val total = items.mapNotNull { parseHundredths(it.weight)?.takeIf { w -> w <= 10000 } }.sum()
    val names = items.map { it.name.trim().lowercase() }
    if (names.distinct().size != names.size) return AssessmentValidation(total, "Assessment names must be unique (ignoring case and spaces).", emptyList())
    val sequences = items.mapIndexed { index, item -> if (item.sequence.isBlank()) index + 1 else item.sequence.toIntOrNull() }
    if (sequences.any { it == null || it < 1 } || sequences.distinct().size != sequences.size)
        return AssessmentValidation(total, "Each item needs a unique positive sequence.", emptyList())
    var sum = 0
    items.forEachIndexed { index, item ->
        if (item.name.isBlank()) return AssessmentValidation(total, "Enter the name for item ${index + 1}.", emptyList())
        val weight = parseHundredths(item.weight)
            ?: return AssessmentValidation(total, "Enter a valid weight (up to 2 decimals) for ${item.name}.", emptyList())
        val max = parseHundredths(item.maxScore)
            ?: return AssessmentValidation(total, "Enter a valid maximum score for ${item.name}.", emptyList())
        if (weight <= 0 || weight > 10000 || max <= 0)
            return AssessmentValidation(total, "Weight must be 0-100% and maximum score must be greater than zero for ${item.name}.", emptyList())
        sum += weight
        parsed += AssessmentItemRequest(item.name.trim(),
            Json.parseToJsonElement(formatHundredths(weight)),
            Json.parseToJsonElement(formatHundredths(max)), sequences[index]!!)
    }
    return AssessmentValidation(total, if (sum == 10000) null else "Weights must total 100%. Currently ${formatHundredths(sum)}%.", parsed)
}

fun formatHundredths(n: Int): String = if (n % 100 == 0) "${n / 100}" else
    "${n / 100}.${(n % 100).toString().padStart(2, '0').trimEnd('0')}"

/** Avoids floating point sum errors and rejects locale/rounding surprises. */
fun parseHundredths(raw: String): Int? {
    val value = raw.trim()
    if (!Regex("[0-9]+(\\.[0-9]{1,2})?").matches(value)) return null
    val whole = value.substringBefore('.').toIntOrNull() ?: return null
    if (whole > 1000000) return null
    val fraction = value.substringAfter('.', "").padEnd(2, '0').toIntOrNull() ?: return null
    return whole * 100 + fraction
}
