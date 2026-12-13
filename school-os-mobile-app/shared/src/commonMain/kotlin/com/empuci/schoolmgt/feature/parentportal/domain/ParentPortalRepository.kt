package com.empuci.schoolmgt.feature.parentportal.domain

import com.empuci.schoolmgt.feature.parentportal.data.*

interface ParentPortalRepository {
    suspend fun myTimetable(termId: String? = null): List<PersonalTimetableDto>
    suspend fun myAssessments(termId: String?, from: String?, to: String?): List<AssessmentSessionDto>
    suspend fun myInvigilation(from: String?, to: String?): List<AssessmentSessionDto>
    suspend fun childTimetable(childId: String, termId: String? = null): List<PersonalTimetableDto>
    suspend fun childAssessments(childId: String, from: String?, to: String?): StudentAssessmentScheduleDto
    suspend fun assignments(childId: String): List<ParentAssignmentDto>
    suspend fun assignmentDetail(childId: String, assignmentId: String): ParentAssignmentDto
    suspend fun attachment(childId: String, assignmentId: String, assetId: String): ByteArray
    suspend fun publicSettings(): PublicScheduleSettingsDto
    suspend fun updateTimetableSettings(enabled: Boolean, showTeachers: Boolean, showRooms: Boolean, indexing: Boolean): PublicScheduleSettingsDto
    suspend fun updateAssessmentSettings(enabled: Boolean, showInvigilators: Boolean, showVenues: Boolean, indexing: Boolean): PublicScheduleSettingsDto
    suspend fun updateFormSettings(enabled: Boolean): PublicScheduleSettingsDto
}

class ParentPortalRepositoryImpl(private val api: ParentPortalApi) : ParentPortalRepository {
    override suspend fun myTimetable(termId: String?) = api.myTimetable(termId)
    override suspend fun myAssessments(termId: String?, from: String?, to: String?) = api.myAssessments(termId, from, to)
    override suspend fun myInvigilation(from: String?, to: String?) = api.myInvigilation(from, to)
    override suspend fun childTimetable(childId: String, termId: String?) = api.childTimetable(childId, termId)
    override suspend fun childAssessments(childId: String, from: String?, to: String?) = api.childAssessments(childId, from, to)
    override suspend fun assignments(childId: String) = api.assignments(childId)
    override suspend fun assignmentDetail(childId: String, assignmentId: String) = api.assignmentDetail(childId, assignmentId)
    override suspend fun attachment(childId: String, assignmentId: String, assetId: String) = api.attachment(childId, assignmentId, assetId)
    override suspend fun publicSettings() = api.publicSettings()
    override suspend fun updateTimetableSettings(enabled: Boolean, showTeachers: Boolean, showRooms: Boolean, indexing: Boolean) =
        api.updateTimetableSettings(enabled, showTeachers, showRooms, indexing)
    override suspend fun updateAssessmentSettings(enabled: Boolean, showInvigilators: Boolean, showVenues: Boolean, indexing: Boolean) =
        api.updateAssessmentSettings(enabled, showInvigilators, showVenues, indexing)
    override suspend fun updateFormSettings(enabled: Boolean) = api.updateFormSettings(enabled)
}
