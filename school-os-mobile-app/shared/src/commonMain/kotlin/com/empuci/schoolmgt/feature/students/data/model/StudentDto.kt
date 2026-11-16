package com.empuci.schoolmgt.feature.students.data.model

import kotlinx.serialization.Serializable

/** Mirrors the documented StudentProfile response. Dates are ISO-8601 strings (yyyy-MM-dd). */
@Serializable
data class StudentDto(
    val id: String? = null,
    val admissionNumber: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val otherNames: String? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val enrollmentStatus: String? = null,
    val admissionDate: String? = null
) {
    val displayName: String
        get() = listOfNotNull(firstName, otherNames, lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Unnamed student" }
}
