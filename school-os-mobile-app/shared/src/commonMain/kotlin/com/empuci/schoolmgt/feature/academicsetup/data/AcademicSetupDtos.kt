package com.empuci.schoolmgt.feature.academicsetup.data

import kotlinx.serialization.Serializable

@Serializable
data class SchoolClassDto(
    val id: String? = null,
    val sectionCategory: String? = null,
    val name: String? = null,
    val sequence: Int? = null,
    val isActive: Boolean? = null
)

@Serializable
data class SchoolSubjectDto(
    val id: String? = null,
    val name: String? = null,
    val code: String? = null,
    val isActive: Boolean? = null
)

@Serializable
data class SchoolClassSectionDto(
    val id: String? = null,
    val name: String? = null,
    val capacity: Int? = null,
    val isActive: Boolean? = null,
    val classId: String? = null,
    val className: String? = null,
    val academicSessionId: String? = null,
    val academicSessionName: String? = null,
    val classTeacherId: String? = null,
    val classTeacherName: String? = null
)

@Serializable
data class CreateClassRequest(
    val name: String,
    val sequence: Int,
    val sectionCategory: String
)

@Serializable
data class UpdateClassRequest(
    val name: String,
    val sequence: Int,
    val sectionCategory: String,
    val isActive: Boolean
)

@Serializable
data class CreateSubjectRequest(val name: String, val code: String)

@Serializable
data class UpdateSubjectRequest(
    val name: String,
    val code: String,
    val isActive: Boolean
)

@Serializable
data class CreateClassSectionRequest(
    val classId: String,
    val academicSessionId: String,
    val name: String,
    val capacity: Int
)

/** Does not send classTeacherId, so a profile edit cannot unintentionally unassign a teacher. */
@Serializable
data class UpdateClassSectionRequest(
    val name: String,
    val capacity: Int,
    val isActive: Boolean
)


/** GET /staff. ID must be the User ID referenced by teacher_id in the database. */
@Serializable
data class SchoolStaffDto(
    val id: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val otherNames: String? = null,
    val email: String? = null,
    val active: Boolean? = null,
    val roles: List<String>? = null
) {
    val displayName: String get() = listOfNotNull(firstName, lastName)
        .filter { it.isNotBlank() }.joinToString(" ").ifBlank { email ?: "Unnamed staff member" }
}

/**
 * Matches the current flat ClassSectionSubjectResponse and tolerates the older
 * nested response documented by previous SchoolOS releases.
 * An assignment's teacherId identifies the subject teacher, not the class teacher.
 */
@Serializable
data class SectionSubjectMappingDto(
    val id: String? = null,
    val classSectionId: String? = null,
    val classSectionName: String? = null,
    val subjectId: String? = null,
    val subjectName: String? = null,
    val teacherId: String? = null,
    val teacherName: String? = null,
    val subject: SchoolSubjectDto? = null,
    val teacher: SchoolStaffDto? = null
) {
    val resolvedSubjectId: String? get() = subjectId ?: subject?.id
    val resolvedSubjectName: String get() = subjectName?.takeIf { it.isNotBlank() }
        ?: subject?.name?.takeIf { it.isNotBlank() } ?: "Unnamed subject"
    val resolvedTeacherId: String? get() = teacherId ?: teacher?.id
    fun resolvedTeacherName(knownStaff: List<SchoolStaffDto>): String =
        teacherName?.takeIf { it.isNotBlank() }
            ?: teacher?.displayName
            ?: knownStaff.firstOrNull { it.id != null && it.id == resolvedTeacherId }?.displayName
            ?: if (resolvedTeacherId == null) "Not assigned" else "Assigned (name unavailable)"
}

@Serializable
data class AssignSectionSubjectRequest(
    val subjectId: String,
    val teacherId: String? = null
)

/** Supply current section fields so setting its teacher does not overwrite them. */
@Serializable
data class AssignClassTeacherRequest(
    val name: String,
    val capacity: Int,
    val isActive: Boolean,
    val classTeacherId: String
)
