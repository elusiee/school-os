package com.empuci.schoolmgt.feature.students.data

import com.empuci.schoolmgt.feature.students.data.model.StudentPageDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.students.data.model.StudentCreateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentUpdateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentSectionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentSessionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentTermChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentTransferRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentEnrollmentRecord
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.students.domain.StudentRepository
import com.empuci.schoolmgt.feature.students.domain.StudentSearchCriteria

class StudentRepositoryImpl(
    private val api: StudentApi
) : StudentRepository {
    override suspend fun getDirectory(
        criteria: StudentSearchCriteria,
        page: Int,
        size: Int,
        scope: SchoolRequestScope
    ): StudentPageDto = api.getDirectory(criteria, page, size, scope)

override suspend fun enroll(request: StudentCreateRequest): StudentDto = api.enroll(request)
override suspend fun update(studentId: String, request: StudentUpdateRequest): StudentDto =
    api.update(studentId, request)
override suspend fun getStudent(studentId: String): StudentDto = api.getStudent(studentId)
    override suspend fun getPhoto(studentId: String): ByteArray? = api.getPhoto(studentId)
    override suspend fun uploadPhoto(studentId: String, fileName: String, bytes: ByteArray) = api.uploadPhoto(studentId, fileName, bytes)
    override suspend fun removePhoto(studentId: String) = api.removePhoto(studentId)
override suspend fun sections(): List<StudentSectionChoice> = api.sections()
override suspend fun sessions(): List<StudentSessionChoice> = api.sessions()
override suspend fun terms(sessionId: String): List<StudentTermChoice> = api.terms(sessionId)
override suspend fun transfer(studentId: String, request: StudentTransferRequest): StudentDto = api.transfer(studentId, request)
override suspend fun archive(studentId: String) = api.archive(studentId)
override suspend fun restore(studentId: String) = api.restore(studentId)
override suspend fun enrollmentHistory(studentId: String): List<StudentEnrollmentRecord> = api.enrollmentHistory(studentId)
override suspend fun bulkTemplate(): com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate = api.bulkTemplate()
override suspend fun bulkUpload(classSectionId: String, termId: String, fileName: String, bytes: ByteArray): String =
    api.bulkUpload(classSectionId, termId, fileName, bytes)

}
