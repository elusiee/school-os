package com.empuci.schoolmgt.feature.assessment.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Uses decimal JSON numbers, compatible with Spring BigDecimal. */
@Serializable
data class AssessmentItemRequest(
    val name: String,
    val weightPercentage: JsonElement,
    val maxScore: JsonElement,
    val sequence: Int
)

@Serializable
data class AssessmentSetupRequest(
    val termId: String,
    val classId: String,
    val subjectId: String? = null,
    val items: List<AssessmentItemRequest>,
    val subjectIds: List<String>? = null
)

/** Lightweight projection of the grading/assessments entity response. */
data class AssessmentRule(
    val id: String,
    val name: String,
    val weight: String,
    val maxScore: String,
    val sequence: Int,
    val locked: Boolean,
    val termId: String?,
    val termName: String?,
    val classId: String?,
    val className: String?,
    val subjectId: String?,
    val subjectName: String?,
    val sessionName: String?,
    val subjectScopeKnown: Boolean = true,
    /** Session ID from AssessmentConfigResponse; used to discover terms even without a current session. */
    val academicSessionId: String? = null
)

data class AssessmentPage(
    val rules: List<AssessmentRule>,
    val hasMore: Boolean
)

/** Canonical Excel file from the backend. Kept in memory only until the screen closes. */
data class GradingTemplate(val name: String, val bytes: ByteArray)

/** Save one student score as a draft. The server returns its ID for explicit submission. */
@Serializable
data class ScoreCreateRequest(
    val studentProfileId: String,
    val assessmentConfigId: String,
    val classSectionId: String,
    val scoreEarned: JsonElement
)

@Serializable
data class ScoreSaveReceipt(
    val id: String,
    val studentProfileId: String? = null,
    val assessmentConfigId: String? = null,
    val classSectionId: String? = null,
    val scoreEarned: JsonElement? = null,
    val submitted: Boolean = false
)

/** Counts are absent on older servers; never infer counts from the response list. */
data class AssessmentSaveResult(val created: Int?, val updated: Int?, val unchanged: Int?) {
    val message: String get() = if (created != null && updated != null && unchanged != null)
        "Created $created, updated $updated, unchanged $unchanged" else "Assessment setup saved."
}

@Serializable
data class AssessmentConfigBulkLockRequest(val termId: String, val classId: String, val subjectId: String? = null)

@Serializable
data class BulkLockResponse(val locked: Int, val alreadyLocked: Int)
