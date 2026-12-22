package com.empuci.schoolmgt.feature.students.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Fields defined by OpenAPI StudentCreateRequest; no IDs are typed into the UI. */
@Serializable
data class StudentCreateRequest(
    val admissionNumber: String? = null,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val dateOfBirth: String,
    val gender: String,
    val classSectionId: String,
    val admissionDate: String,
    val termId: String,
    val customFields: Map<String, JsonElement>? = null
)

/** Do not include admission number, DOB or class in updates: OpenAPI doesn't allow it. */
@Serializable
data class StudentUpdateRequest(
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val gender: String,
    val enrollmentStatus: String,
    val suspendedDays: Int? = null,
    val customFields: Map<String, JsonElement>? = null
)

@Serializable
data class StudentSectionChoice(
    val id: String? = null,
    val name: String? = null,
    val className: String? = null,
    val academicSessionId: String? = null,
    val academicSessionName: String? = null,
    val isActive: Boolean? = null
) {
    val title: String get() = listOfNotNull(className, name).filter { it.isNotBlank() }.joinToString(" • ")
}

@Serializable
data class StudentSessionChoice(
    val id: String? = null,
    val name: String? = null,
    val isCurrent: Boolean? = null,
    val isArchived: Boolean? = null
)

@Serializable
data class StudentTermChoice(
    val id: String? = null,
    val name: String? = null,
    val status: String? = null
)


/** Only the target section ID is accepted by the transfer API. */
@Serializable
data class StudentTransferRequest(val newClassSectionId: String)

/** Renderable history fields; no UUIDs or unsupported branch claims exposed in UI. */
data class StudentEnrollmentRecord(
    val sectionName: String? = null,
    val sessionName: String? = null,
    val transferredAt: String? = null
)
