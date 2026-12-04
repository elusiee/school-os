package com.empuci.schoolmgt.feature.assignments.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class PageMetaDto(val size: Int = 20, val number: Int = 0, val totalElements: Long = 0, val totalPages: Int = 0)

@Serializable
data class PagedDto<T>(val content: List<T> = emptyList(), val page: PageMetaDto = PageMetaDto())

@Serializable
data class AssignmentSummaryDto(
    val id: String? = null,
    val title: String? = null,
    val assignmentType: String? = null,
    val audience: String? = null,
    val status: String? = null,
    val subjectName: String? = null,
    val branchName: String? = null,
    val createdByName: String? = null,
    val assignedDate: String? = null,
    val dueDate: String? = null,
    val allottedMarks: JsonElement? = null,
    val recipientCount: Int = 0,
    val submittedCount: Int = 0,
    val publishedAt: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class AssignmentTargetDto(val id: String? = null, val targetType: String? = null, val targetId: String? = null, val targetLabel: String? = null)

@Serializable
data class AssignmentAttachmentDto(val assetId: String? = null, val fileName: String? = null, val contentType: String? = null, val sizeBytes: Long? = null)

@Serializable
data class AssignmentDetailDto(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val assignmentType: String? = null,
    val audience: String? = null,
    val status: String? = null,
    val academicSessionId: String? = null,
    val academicSessionName: String? = null,
    val subjectId: String? = null,
    val subjectName: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val createdByName: String? = null,
    val assignedDate: String? = null,
    val dueDate: String? = null,
    val allottedMarks: JsonElement? = null,
    val publishedAt: String? = null,
    val recipientCount: Int = 0,
    val targets: List<AssignmentTargetDto> = emptyList(),
    val attachments: List<AssignmentAttachmentDto> = emptyList(),
)

@Serializable
data class RosterEntryDto(
    val studentProfileId: String? = null,
    val admissionNumber: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val classSectionName: String? = null,
    val status: String? = null,
    val awardedScore: JsonElement? = null,
    val feedback: String? = null,
    val recordedBy: String? = null,
    val recordedByName: String? = null,
    val recordedAt: String? = null,
) {
    val name get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class AssignmentStatsDto(
    val total: Long = 0,
    val submitted: Long = 0,
    val pending: Long = 0,
    val completionPercentage: Int = 0,
    val averageAwardedScore: JsonElement? = null,
)

@Serializable
data class AssignmentOverviewDto(
    val total: Long = 0,
    val drafts: Long = 0,
    val published: Long = 0,
    val archived: Long = 0,
    val recipients: Long = 0,
    val submitted: Long = 0,
    val pending: Long = 0,
)

@Serializable
data class AssignmentWriteRequest(
    val title: String,
    val description: String? = null,
    val assignmentType: String,
    val audience: String,
    val branchId: String? = null,
    val classId: String? = null,
    val classSectionIds: List<String>? = null,
    val subjectId: String? = null,
    val studentIds: List<String>? = null,
    val academicSessionId: String,
    val assignedDate: String,
    val dueDate: String? = null,
    val allottedMarks: Double? = null,
    val attachmentAssetIds: List<String>? = null,
)

@Serializable
data class RecordCompletionRequest(val status: String, val awardedScore: Double? = null, val feedback: String? = null)

fun JsonElement?.asText(): String? = this?.toString()?.trim('"')?.takeIf { it.isNotBlank() && it != "null" }
fun String.prettyLabel(): String = replace('_', ' ').lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
