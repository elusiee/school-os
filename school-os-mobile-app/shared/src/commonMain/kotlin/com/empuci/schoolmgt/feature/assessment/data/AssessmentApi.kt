package com.empuci.schoolmgt.feature.assessment.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import io.ktor.client.plugins.onUpload
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpHeaders
import io.ktor.http.Headers
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.decodeFromString

/** Only documented tenant-school endpoints; branch headers come from the existing client. */
class AssessmentApi(private val client: AuthenticatedSchoolApiClient) {

    suspend fun subjectTemplate(sectionId: String, subjectId: String, termId: String): GradingTemplate {
        val response = client.request("/grading/templates/subject/download", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(sectionId))
            url.parameters.append("subjectId", uuid(subjectId))
            url.parameters.append("termId", uuid(termId))
        }
        val bytes = response.body<ByteArray>()
        require(bytes.isNotEmpty()) { "The server returned an empty template." }
        return GradingTemplate("subject_grading_template.xlsx", bytes)
    }

    suspend fun uploadSubjectSheet(sectionId: String, subjectId: String, termId: String,
        fileName: String, bytes: ByteArray, progress: suspend (Long, Long?) -> Unit): String {
        validateSubjectWorkbook(fileName, bytes)
        val response = client.request("/grading/scores/subject/upload", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(sectionId))
            url.parameters.append("subjectId", uuid(subjectId))
            url.parameters.append("termId", uuid(termId))
            setBody(MultiPartFormDataContent(formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"subject_scores.xlsx\"")
                    append(HttpHeaders.ContentType, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                })
            }))
            onUpload { sent, total -> progress(sent, total) }
        }
        return response.bodyAsText() // Preserve the full plain-text report exactly.
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val idPattern = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private fun uuid(value: String): String = value.also {
        require(idPattern.matches(it)) { "Invalid school resource identifier" }
    }

    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto> =
        client.get("/academic-sessions", scope).body()

    suspend fun terms(sessionId: String, scope: SchoolRequestScope): List<TermDto> =
        client.get("/academic-sessions/${uuid(sessionId)}/terms", scope).body()

    suspend fun classes(scope: SchoolRequestScope): List<SchoolClassDto> =
        client.get("/academics/classes", scope).body()

    suspend fun subjects(scope: SchoolRequestScope): List<SchoolSubjectDto> =
        client.get("/academics/subjects", scope).body()

    /** Spring returns Page<AssessmentConfig>, despite the OpenAPI listing one entity. */
    suspend fun assessmentRules(scope: SchoolRequestScope, page: Int = 0, size: Int = 20): AssessmentPage {
        // SchoolApiConfig forbids '?' in endpoint strings. Ktor attaches encoded query parameters.
        val payload = client.request("/grading/assessments", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
        }.bodyAsText()
        return parseAssessmentPage(payload, page, size, json)
    }

    /** Sections and student rosters are campus-scoped; never mix campuses. */
    suspend fun sections(): List<SchoolClassSectionDto> =
        client.get("/academics/class-sections", SchoolRequestScope.ACTIVE_BRANCH).body()

    suspend fun students(sectionId: String): List<StudentDto> {
        val result = mutableListOf<StudentDto>()
        val size = 100
        for (page in 0 until 50) {
            val raw = client.request("/students", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
                url.parameters.append("classSectionId", uuid(sectionId))
                url.parameters.append("page", page.toString())
                url.parameters.append("size", size.toString())
            }.bodyAsText()
            val value = json.parseToJsonElement(raw)
            val rows = when (value) {
                is kotlinx.serialization.json.JsonArray -> value
                is JsonObject -> value["content"] as? kotlinx.serialization.json.JsonArray
                    ?: error("Unexpected student roster response")
                else -> error("Unexpected student roster response")
            }
            result += rows.map { json.decodeFromString<StudentDto>(it.toString()) }
            val more = (value as? JsonObject)?.let { obj ->
                val last = (obj["last"] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
                val total = (obj["totalPages"] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
                when { last != null -> !last; total != null -> page + 1 < total; else -> rows.size == size }
            } ?: false
            if (!more) return result.filter { it.id != null && (it.enrollmentStatus == null || it.enrollmentStatus == "ACTIVE") }
                .distinctBy { it.id }.sortedWith(compareBy({ it.lastName.orEmpty() }, { it.firstName.orEmpty() }))
        }
        error("Too many roster pages to load safely. No scores were sent.")
    }

    /** No automatic POST retry. A timeout may occur AFTER the backend saved the score. */
    suspend fun createScore(body: ScoreCreateRequest): ScoreSaveReceipt =
        json.decodeFromString(client.request("/grading/scores", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.bodyAsText())

    /** Administrative correction of a saved or submitted score; the server records the reason. */
    suspend fun overrideScore(studentProfileId: String, assessmentConfigId: String, newScore: String,
        reason: String, remark: String?) {
        val body = scoreOverrideBody(newScore, reason, remark)
        client.request("/grading/scores/override", HttpMethod.Put, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("studentProfileId", uuid(studentProfileId))
            url.parameters.append("assessmentConfigId", uuid(assessmentConfigId))
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }.bodyAsText()
    }

    suspend fun deleteScore(id: String) {
        client.request("/grading/scores/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
    }

    suspend fun submitScore(id: String): ScoreSaveReceipt =
        json.decodeFromString(client.request("/grading/scores/${uuid(id)}/submit", HttpMethod.Post,
            SchoolRequestScope.ACTIVE_BRANCH).bodyAsText())

    /** Read persisted drafts and submitted marks for the selected server-side register. */
    suspend fun existingScores(classSectionId: String, assessmentConfigId: String): List<ScoreSaveReceipt> {
        val payload = client.request("/grading/scores", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(classSectionId))
            url.parameters.append("assessmentConfigId", uuid(assessmentConfigId))
        }.bodyAsText()
        return json.decodeFromString(payload)
    }

    /** Download the official protected Excel template for one section and assessment item. */
    suspend fun bulkScoreTemplate(classSectionId: String, assessmentConfigId: String): GradingTemplate {
        val response = client.request("/grading/templates/download", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(classSectionId))
            url.parameters.append("assessmentConfigId", uuid(assessmentConfigId))
        }
        val bytes = response.body<ByteArray>()
        require(bytes.isNotEmpty() && bytes.size <= 8 * 1024 * 1024) {
            "Invalid grading template returned by the server (empty or over 8 MB)."
        }
        return GradingTemplate("grading_template.xlsx", bytes)
    }

    /**
     * Bulk grading on the backend uses UPSERT: existing scores can be replaced.
     * Never call this automatically or retry after an ambiguous response.
     */
    suspend fun uploadScoreSheet(
        classSectionId: String,
        assessmentConfigId: String,
        fileName: String,
        bytes: ByteArray
    ): String {
        require(bytes.isNotEmpty() && bytes.size <= 8 * 1024 * 1024) {
            "Choose a nonempty Excel file under 8 MB."
        }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
        require(safeName.matches(Regex("[A-Za-z0-9_. -]{1,100}")) &&
            (safeName.endsWith(".xlsx", true) || safeName.endsWith(".xls", true))) {
            "Choose a valid .xlsx or .xls file."
        }
        val response = client.request("/grading/scores/upload", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(classSectionId))
            url.parameters.append("assessmentConfigId", uuid(assessmentConfigId))
            setBody(MultiPartFormDataContent(formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    append(HttpHeaders.ContentType, "application/octet-stream")
                })
            }))
        }
        // The endpoint returns a plain-text summary, not a JSON object.
        return response.bodyAsText().trim().trim('"')
            .ifEmpty { "Upload completed. Check the saved scores on the server." }
    }


    /** Dedicated endpoint: NEVER infer eligible columns from the generic assessment list. */
    suspend fun subjectAssessments(sectionId: String, subjectId: String, termId: String): SubjectAssessments {
        val payload = client.request("/grading/scores/subject/assessments", HttpMethod.Get,
            SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(sectionId))
            url.parameters.append("subjectId", uuid(subjectId))
            url.parameters.append("termId", uuid(termId))
        }.bodyAsText()
        return parseSubjectAssessments(payload)
    }

    suspend fun subjectScores(sectionId: String, subjectId: String, termId: String): List<SubjectSavedScore> {
        val payload = client.request("/grading/scores/subject", HttpMethod.Get,
            SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("classSectionId", uuid(sectionId))
            url.parameters.append("subjectId", uuid(subjectId))
            url.parameters.append("termId", uuid(termId))
        }.bodyAsText()
        return parseSubjectScores(payload)
    }

    suspend fun saveStudentSubject(
        sectionId: String, subjectId: String, termId: String,
        studentId: String, scores: List<SubjectScoreItem>
    ): List<SubjectSavedScore> {
        require(scores.isNotEmpty()) { "Select at least one score." }
        val request = JsonObject(mapOf(
            "studentProfileId" to kotlinx.serialization.json.JsonPrimitive(uuid(studentId)),
            "classSectionId" to kotlinx.serialization.json.JsonPrimitive(uuid(sectionId)),
            "subjectId" to kotlinx.serialization.json.JsonPrimitive(uuid(subjectId)),
            "termId" to kotlinx.serialization.json.JsonPrimitive(uuid(termId)),
            "scores" to kotlinx.serialization.json.JsonArray(scores.map { subjectItemJson(it) })
        ))
        val payload = client.request("/grading/scores/subject", HttpMethod.Post,
            SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyAsText()
        return parseSubjectScores(payload)
    }

    suspend fun saveClassSubject(
        sectionId: String, subjectId: String, termId: String,
        students: List<StudentSubjectScores>
    ): List<SubjectSavedScore> {
        require(students.size in 1..300) { "The batch must contain 1 to 300 students." }
        require(students.all { it.scores.isNotEmpty() }) { "Each submitted student needs at least one score." }
        val request = JsonObject(mapOf(
            "classSectionId" to kotlinx.serialization.json.JsonPrimitive(uuid(sectionId)),
            "subjectId" to kotlinx.serialization.json.JsonPrimitive(uuid(subjectId)),
            "termId" to kotlinx.serialization.json.JsonPrimitive(uuid(termId)),
            "students" to kotlinx.serialization.json.JsonArray(students.map { row ->
                JsonObject(mapOf(
                    "studentProfileId" to kotlinx.serialization.json.JsonPrimitive(uuid(row.studentProfileId)),
                    "scores" to kotlinx.serialization.json.JsonArray(row.scores.map { subjectItemJson(it) })
                ))
            })
        ))
        val payload = client.request("/grading/scores/subject/batch", HttpMethod.Post,
            SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyAsText()
        return parseSubjectScores(payload)
    }

    /** Locked configurations cannot be edited. The UI only sends mutable fields. */
    suspend fun editAssessmentConfig(
        id: String, name: String, weight: ExactScore, maximum: ExactScore, sequence: Int
    ) {
        val payload = JsonObject(mapOf(
            "name" to kotlinx.serialization.json.JsonPrimitive(name),
            "weightPercentage" to weight.jsonNumber(),
            "maxScore" to maximum.jsonNumber(),
            "sequence" to kotlinx.serialization.json.JsonPrimitive(sequence)
        ))
        client.request("/assessment-configs/${uuid(id)}", HttpMethod.Patch,
            SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
    }

    suspend fun changeAssessmentConfirmation(id: String, lock: Boolean) {
        client.request("/assessment-configs/${uuid(id)}/${if (lock) "lock" else "unlock"}",
            HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH)
    }

    /** Response entities can contain lazy references; only confirmation is needed here. */
    suspend fun create(request: AssessmentSetupRequest): AssessmentSaveResult {
        require(request.subjectId != null || !request.subjectIds.isNullOrEmpty()) { "Choose at least one subject." }
        uuid(request.termId); uuid(request.classId)
        request.subjectId?.let { uuid(it) }
        request.subjectIds?.forEach { uuid(it) }
        val response = client.request("/grading/assessments", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(assessmentSetupPayload(request))
        }
        return AssessmentSaveResult(response.headers["X-Configs-Created"]?.toIntOrNull(),
            response.headers["X-Configs-Updated"]?.toIntOrNull(),
            response.headers["X-Configs-Unchanged"]?.toIntOrNull())
    }

    suspend fun lockConfigs(request: AssessmentConfigBulkLockRequest): BulkLockResponse {
        uuid(request.termId); uuid(request.classId); request.subjectId?.let { uuid(it) }
        return client.request("/assessment-configs/lock", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(assessmentLockPayload(request))
        }.body()
    }
}

/** Standalone and unit-testable; does not deserialize lazy Hibernate entity graphs. */
fun parseAssessmentPage(payload: String, page: Int, size: Int, json: Json = Json): AssessmentPage {
    val root = json.parseToJsonElement(payload)
    val objectRoot = root as? JsonObject
    val records = if (root is kotlinx.serialization.json.JsonArray) root
        else (objectRoot?.get("content") as? kotlinx.serialization.json.JsonArray)
            ?: kotlinx.serialization.json.JsonArray(emptyList())

    val rules = records.mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val id = item.valueString("id") ?: return@mapNotNull null
        AssessmentRule(
            id = id,
            name = item.valueString("name").orEmpty(),
            weight = item.valueString("weightPercentage") ?: "0",
            maxScore = item.valueString("maxScore") ?: "0",
            sequence = item.valueString("sequence")?.toIntOrNull() ?: 0,
            locked = item.valueString("isLocked") == "true",
            termId = item.nestedString("term", "id") ?: item.valueString("termId"),
            termName = item.nestedString("term", "name") ?: item.valueString("termName"),
            classId = item.nestedString("classes", "id") ?: item.valueString("classId"),
            className = item.nestedString("classes", "name") ?: item.valueString("className"),
            subjectId = item.nestedString("subject", "id") ?: item.valueString("subjectId"),
            subjectName = item.nestedString("subject", "name") ?: item.valueString("subjectName"),
            sessionName = item.nestedString("academicSession", "name") ?: item.valueString("academicSessionName"),
            subjectScopeKnown = item.containsKey("subject") || item.containsKey("subjectId") ||
                item.containsKey("subjectName"),
            academicSessionId = item.nestedString("academicSession", "id") ?: item.valueString("academicSessionId")
        )
    }
    val last = objectRoot?.get("last")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "true" }
    val totalPages = objectRoot?.get("totalPages")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull }
    val more = when {
        last != null -> !last
        totalPages != null -> page + 1 < totalPages
        else -> rules.size >= size
    }
    return AssessmentPage(rules, more)
}

private fun JsonObject.valueString(name: String): String? =
    this[name]?.takeIf { it != JsonNull }?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
private fun JsonObject.nestedString(name: String, property: String): String? =
    (this[name] as? JsonObject)?.valueString(property)

/** Exact wire scopes, independent of shared-client encodeDefaults/explicitNulls settings. */
internal fun assessmentSetupPayload(request: AssessmentSetupRequest): JsonObject {
    require(request.subjectId != null || !request.subjectIds.isNullOrEmpty()) { "Choose at least one subject." }
    require(request.subjectIds == null || request.subjectIds.isNotEmpty()) { "Choose at least one subject." }
    return JsonObject(buildMap {
        put("termId", kotlinx.serialization.json.JsonPrimitive(request.termId))
        put("classId", kotlinx.serialization.json.JsonPrimitive(request.classId))
        request.subjectId?.let { put("subjectId", kotlinx.serialization.json.JsonPrimitive(it)) }
        request.subjectIds?.let { ids -> put("subjectIds", kotlinx.serialization.json.JsonArray(
            ids.distinct().map { kotlinx.serialization.json.JsonPrimitive(it) })) }
        put("items", Json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(AssessmentItemRequest.serializer()), request.items))
    })
}

internal fun assessmentLockPayload(request: AssessmentConfigBulkLockRequest): JsonObject = JsonObject(buildMap {
    put("termId", kotlinx.serialization.json.JsonPrimitive(request.termId))
    put("classId", kotlinx.serialization.json.JsonPrimitive(request.classId))
    request.subjectId?.let { put("subjectId", kotlinx.serialization.json.JsonPrimitive(it)) }
})
