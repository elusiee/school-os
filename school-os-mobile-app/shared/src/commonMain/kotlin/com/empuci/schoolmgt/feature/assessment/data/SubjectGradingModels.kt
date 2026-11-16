package com.empuci.schoolmgt.feature.assessment.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Decimal strings are validated, normalized and encoded as JSON NUMBERS, never Float/Double. */
data class ExactScore private constructor(val number: String) : Comparable<ExactScore> {
    companion object {
        private val decimal = Regex("[0-9]+(?:\\.[0-9]+)?")
        fun parse(input: String): ExactScore? {
            val trimmed = input.trim()
            if (!decimal.matches(trimmed)) return null
            val parts = trimmed.split('.', limit = 2)
            val integer = parts[0].trimStart('0').ifEmpty { "0" }
            val fraction = parts.getOrNull(1)?.trimEnd('0').orEmpty()
            return ExactScore(integer + (if (fraction.isNotEmpty()) ".$fraction" else ""))
        }
    }

    override fun compareTo(other: ExactScore): Int {
        val a = number.substringBefore('.')
        val b = other.number.substringBefore('.')
        if (a.length != b.length) return a.length.compareTo(b.length)
        val whole = a.compareTo(b)
        if (whole != 0) return whole
        val af = number.substringAfter('.', "")
        val bf = other.number.substringAfter('.', "")
        val length = maxOf(af.length, bf.length)
        return af.padEnd(length, '0').compareTo(bf.padEnd(length, '0'))
    }

    /** Parsing into JsonElement retains the literal number without intermediate floating-point conversion. */
    fun jsonNumber(): JsonElement = Json.parseToJsonElement(number)
}

data class EligibleSubjectAssessment(
    val id: String,
    val name: String,
    val maxScore: String,
    val weightPercentage: String,
    val sequence: Int
)

data class SubjectAssessments(
    val termActive: Boolean,
    val unconfirmedCount: Int,
    val assessments: List<EligibleSubjectAssessment>
)

data class SubjectSavedScore(
    val id: String,
    val studentProfileId: String,
    val assessmentConfigId: String,
    val classSectionId: String,
    val scoreEarned: String,
    val submitted: Boolean
)

data class SubjectScoreItem(val assessmentConfigId: String, val scoreEarned: ExactScore)
data class StudentSubjectScores(val studentProfileId: String, val scores: List<SubjectScoreItem>)

private fun JsonObject.string(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNull

internal fun parseSubjectAssessments(payload: String): SubjectAssessments {
    val obj = Json.parseToJsonElement(payload) as? JsonObject
        ?: error("Unexpected subject assessments response")
    val rows = obj["assessments"] as? JsonArray ?: JsonArray(emptyList())
    val assessments = rows.map { item ->
        val row = item as? JsonObject ?: error("Malformed assessment")
        EligibleSubjectAssessment(
            id = row.string("id") ?: error("Assessment ID missing"),
            name = row.string("name").orEmpty(),
            maxScore = row.string("maxScore") ?: error("Assessment maximum missing"),
            weightPercentage = row.string("weightPercentage") ?: "0",
            sequence = row.string("sequence")?.toIntOrNull() ?: 0
        ).also { require(ExactScore.parse(it.maxScore) != null) { "Invalid assessment maximum" } }
    }
    val active = (obj["termActive"] as? JsonPrimitive)?.booleanOrNull
        ?: error("Missing termActive in subject assessments response")
    return SubjectAssessments(
        termActive = active,
        unconfirmedCount = (obj["unconfirmedCount"] as? JsonPrimitive)?.intOrNull ?: 0,
        assessments = assessments.sortedWith(compareBy({ it.sequence }, { it.name }))
    )
}

internal fun parseSubjectScores(payload: String): List<SubjectSavedScore> {
    val arr = Json.parseToJsonElement(payload) as? JsonArray
        ?: error("Unexpected subject scores response")
    return arr.map { item ->
        val row = item as? JsonObject ?: error("Malformed saved score")
        SubjectSavedScore(
            id = row.string("id") ?: error("Saved score ID missing"),
            studentProfileId = row.string("studentProfileId") ?: error("Saved score student ID missing"),
            assessmentConfigId = row.string("assessmentConfigId") ?: error("Saved score assessment ID missing"),
            classSectionId = row.string("classSectionId") ?: error("Saved score section ID missing"),
            scoreEarned = row.string("scoreEarned") ?: error("Saved score mark missing"),
            submitted = (row["submitted"] as? JsonPrimitive)?.booleanOrNull ?: false
        )
    }
}

internal fun subjectItemJson(item: SubjectScoreItem) = JsonObject(mapOf(
    "assessmentConfigId" to JsonPrimitive(item.assessmentConfigId),
    "scoreEarned" to item.scoreEarned.jsonNumber()
))

/** PUT /grading/scores/override body: the corrected score plus a mandatory reason. */
internal fun scoreOverrideBody(newScore: String, reason: String, remark: String?): JsonObject {
    val score = ExactScore.parse(newScore)
    require(score != null) { "Enter a valid score" }
    require(reason.isNotBlank()) { "Explain why the score is being corrected" }
    return JsonObject(buildMap {
        put("newScore", score.jsonNumber())
        put("reason", JsonPrimitive(reason.trim()))
        remark?.takeIf { it.isNotBlank() }?.let { put("remark", JsonPrimitive(it.trim())) }
    })
}
