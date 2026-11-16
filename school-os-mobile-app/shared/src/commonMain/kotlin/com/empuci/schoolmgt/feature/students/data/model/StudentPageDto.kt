package com.empuci.schoolmgt.feature.students.data.model

import kotlinx.serialization.Serializable

/** Spring Data Page<T> in its common direct-properties JSON shape. */
@Serializable
data class StudentPageDto(
    val content: List<StudentDto> = emptyList(),
    val number: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val first: Boolean = true,
    val last: Boolean = true,
    val empty: Boolean = true
)
