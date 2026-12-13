package com.empuci.schoolmgt.feature.parentportal.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

internal fun jsonText(value: JsonElement?): String? = (value as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

@Serializable
data class TimetableEntryDto(
    val id: String? = null,
    val groupId: String? = null,
    val classSectionName: String? = null,
    val subjectName: String? = null,
    val subjectCode: String? = null,
    val teacherName: String? = null,
    val venueName: String? = null,
    val dayOfWeek: String? = null,
    val startPeriodName: String? = null,
    val endPeriodName: String? = null,
    val startTime: String? = null,
    val endTime: String? = null
) {
    val whenText get() = listOfNotNull(dayOfWeek, listOfNotNull(startTime, endTime).joinToString("–").takeIf { it.isNotBlank() })
        .joinToString(" · ").ifBlank { "Time to be confirmed" }
    val subject get() = subjectName ?: subjectCode ?: "Subject"
}

@Serializable
data class PersonalTimetableDto(
    val timetableId: String? = null,
    val timetableName: String? = null,
    val classSectionName: String? = null,
    val termName: String? = null,
    val versionNumber: Int? = null,
    val publishedAt: String? = null,
    val entries: List<TimetableEntryDto> = emptyList()
) {
    val title get() = timetableName ?: classSectionName ?: "Timetable"
    val subtitle get() = listOfNotNull(termName, versionNumber?.let { "Version $it" }, publishedAt?.take(10)).joinToString(" · ")
}

@Serializable
data class AssessmentSessionDto(
    val id: String? = null,
    val assessmentName: String? = null,
    val assessmentType: String? = null,
    val subjectName: String? = null,
    val subjectCode: String? = null,
    val assessmentDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val durationMinutes: Int? = null,
    val venueName: String? = null,
    val status: String? = null,
    val notes: String? = null,
    val candidateCount: Int? = null
) {
    val whenText get() = listOfNotNull(assessmentDate?.take(10), listOfNotNull(startTime, endTime).joinToString("–").takeIf { it.isNotBlank() })
        .joinToString(" · ").ifBlank { "Date to be confirmed" }
    val title get() = assessmentName ?: subjectName ?: "Assessment"
}

@Serializable
data class StudentAssessmentScheduleDto(
    val studentProfileId: String? = null,
    val studentName: String? = null,
    val sessions: List<AssessmentSessionDto> = emptyList()
)

@Serializable
data class AssignmentAttachmentDto(
    val assetId: String? = null,
    val fileName: String? = null,
    val contentType: String? = null,
    val sizeBytes: Long? = null
)

@Serializable
data class ParentAssignmentDto(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val assignmentType: String? = null,
    val subjectName: String? = null,
    val issuerName: String? = null,
    val assignedDate: String? = null,
    val dueDate: String? = null,
    val allottedMarks: JsonElement? = null,
    val status: String? = null,
    val completionStatus: String? = null,
    val awardedScore: JsonElement? = null,
    val feedback: String? = null,
    val recordedAt: String? = null,
    val studentProfileId: String? = null,
    val attachments: List<AssignmentAttachmentDto> = emptyList()
) {
    val marksText get() = jsonText(allottedMarks)
    val scoreText get() = jsonText(awardedScore)
    val subtitle get() = listOfNotNull(subjectName, assignmentType, status ?: completionStatus,
        dueDate?.take(10)?.let { "Due $it" }).joinToString(" · ")
}

@Serializable
data class PublicScheduleSettingsDto(
    val branchId: String? = null,
    val publicTimetableEnabled: Boolean? = null,
    val publicShowTeacherNames: Boolean? = null,
    val publicShowRoomNames: Boolean? = null,
    val publicTimetableSearchEngineIndexing: Boolean? = null,
    val publicAssessmentsEnabled: Boolean? = null,
    val publicAssessmentsShowInvigilatorNames: Boolean? = null,
    val publicAssessmentsShowVenues: Boolean? = null,
    val publicAssessmentsSearchEngineIndexing: Boolean? = null,
    val publicFormsEnabled: Boolean? = null,
    val updatedAt: String? = null
)
