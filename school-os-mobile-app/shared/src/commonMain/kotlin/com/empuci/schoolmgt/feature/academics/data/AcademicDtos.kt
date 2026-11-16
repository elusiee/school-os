package com.empuci.schoolmgt.feature.academics.data

import kotlinx.serialization.Serializable

@Serializable
data class AcademicSessionDto(
    val id: String? = null,
    val name: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val isCurrent: Boolean? = null,
    val isArchived: Boolean? = null
)

@Serializable
data class TermDto(
    val id: String? = null,
    val name: String? = null,
    val status: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val sequence: Int? = null
)

@Serializable
data class CreateAcademicSessionRequest(
    val name: String,
    val startDate: String,
    val endDate: String
)

@Serializable
data class CreateTermRequest(
    val name: String,
    val startDate: String,
    val endDate: String,
    val sequence: Int
)

@Serializable
data class UpdateTermStatusRequest(val status: String)
