package com.empuci.schoolmgt.feature.students.domain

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

/** Query names match Spring's StudentSearchCriteria record. Null values are omitted. */
data class StudentSearchCriteria(
    val nameOrId: String? = null,
    val classId: String? = null,
    val classSectionId: String? = null,
    val enrollmentStatus: String? = null,
    val admissionDateFrom: String? = null,
    val admissionDateTo: String? = null,
    val hasLinkedParent: Boolean? = null,
    val attendanceStatus: String? = null,
    val financialStatus: String? = null
    // branchId is intentionally omitted: X-Active-Branch is the selected context.
    // Add a branchId filter only after confirming server-side semantics.
)

interface StudentRepository {
    suspend fun getDirectory(
        criteria: StudentSearchCriteria = StudentSearchCriteria(),
        page: Int = 0,
        size: Int = 20,
        scope: SchoolRequestScope
    ): StudentPageDto

suspend fun enroll(request: StudentCreateRequest): StudentDto
suspend fun update(studentId: String, request: StudentUpdateRequest): StudentDto
suspend fun getStudent(studentId: String): StudentDto
    suspend fun getPhoto(studentId: String): ByteArray?
    suspend fun uploadPhoto(studentId: String, fileName: String, bytes: ByteArray)
    suspend fun removePhoto(studentId: String)
suspend fun sections(): List<StudentSectionChoice>
suspend fun sessions(): List<StudentSessionChoice>
suspend fun terms(sessionId: String): List<StudentTermChoice>
suspend fun transfer(studentId: String, request: StudentTransferRequest): StudentDto
suspend fun archive(studentId: String)
suspend fun restore(studentId: String)
suspend fun enrollmentHistory(studentId: String): List<StudentEnrollmentRecord>
    suspend fun bulkTemplate(): com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate
    suspend fun bulkUpload(classSectionId: String, termId: String, fileName: String, bytes: ByteArray): String
}
