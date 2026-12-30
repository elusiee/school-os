package com.empuci.schoolmgt.feature.attendance.domain

import com.empuci.schoolmgt.feature.attendance.data.*

interface AttendanceRepository {
    suspend fun sections(): List<AttendanceSectionDto>
    suspend fun students(sectionId: String): List<AttendanceStudentDto>
    suspend fun resolveStudentCard(request: AttendanceStudentCardScanRequest): AttendanceStudentCardScanResponse
    suspend fun submitDaily(request: AttendanceDailyBatchRequest)
}

class AttendanceRepositoryImpl(private val api: AttendanceApi) : AttendanceRepository {
    override suspend fun sections() = api.sections()
    override suspend fun students(sectionId: String) = api.students(sectionId)
    override suspend fun resolveStudentCard(request: AttendanceStudentCardScanRequest) = api.resolveStudentCard(request)
    override suspend fun submitDaily(request: AttendanceDailyBatchRequest) = api.submitDaily(request)
}
