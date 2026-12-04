package com.empuci.schoolmgt.feature.timetables.data

import kotlinx.serialization.Serializable

@Serializable data class VenueDto(val id: String? = null, val name: String? = null, val venueType: String? = null, val capacity: Int? = null, val isExamVenue: Boolean? = null, val isActive: Boolean? = null)
@Serializable data class VenueRequest(val name: String, val venueType: String, val capacity: Int? = null, val isExamVenue: Boolean = false, val isActive: Boolean = true)

@Serializable data class PeriodDto(val id: String? = null, val name: String? = null, val sequence: Int? = null, val startTime: String? = null, val endTime: String? = null, val isBreak: Boolean? = null, val isActive: Boolean? = null)
@Serializable data class PeriodRequest(val name: String, val sequence: Int, val startTime: String, val endTime: String, val isBreak: Boolean = false, val isActive: Boolean = true)

@Serializable data class TimetableSummaryDto(val id: String? = null, val name: String? = null, val academicSessionId: String? = null, val termId: String? = null, val termName: String? = null, val hasPublishedVersion: Boolean? = null)
@Serializable data class CreateTimetableRequest(val name: String, val academicSessionId: String, val termId: String)
@Serializable data class UpdateTimetableRequest(val name: String)

@Serializable data class TimetableVersionDto(val id: String? = null, val versionNumber: Int? = null, val status: String? = null, val publishedAt: String? = null)
@Serializable data class TimetableEntryDto(val id: String? = null, val classSectionId: String? = null, val classSectionName: String? = null, val subjectId: String? = null, val subjectName: String? = null, val teacherId: String? = null, val teacherName: String? = null, val venueId: String? = null, val venueName: String? = null, val dayOfWeek: String? = null, val startPeriodId: String? = null, val startPeriodName: String? = null, val endPeriodId: String? = null, val endPeriodName: String? = null)
@Serializable data class TimetableEntryRequest(val classSectionId: String, val subjectId: String, val teacherId: String, val venueId: String? = null, val dayOfWeek: String, val startPeriodId: String, val endPeriodId: String, val groupId: String? = null)
@Serializable data class BulkEntriesRequest(val entries: List<TimetableEntryRequest>)

@Serializable data class TimetableDetailDto(val id: String? = null, val name: String? = null, val academicSessionId: String? = null, val termId: String? = null, val termName: String? = null, val versions: List<TimetableVersionDto> = emptyList())
@Serializable data class VersionDetailDto(val id: String? = null, val versionNumber: Int? = null, val status: String? = null, val entries: List<TimetableEntryDto> = emptyList())
