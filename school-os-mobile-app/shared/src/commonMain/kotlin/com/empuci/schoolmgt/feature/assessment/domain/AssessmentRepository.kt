package com.empuci.schoolmgt.feature.assessment.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.assessment.data.*

interface AssessmentRepository {
    suspend fun subjectTemplate(sectionId: String, subjectId: String, termId: String): GradingTemplate
    suspend fun uploadSubjectSheet(sectionId: String, subjectId: String, termId: String,
        fileName: String, bytes: ByteArray, progress: suspend (Long, Long?) -> Unit): String

    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto>
    suspend fun terms(sessionId: String, scope: SchoolRequestScope): List<TermDto>
    suspend fun classes(scope: SchoolRequestScope): List<SchoolClassDto>
    suspend fun subjects(scope: SchoolRequestScope): List<SchoolSubjectDto>
    suspend fun rules(scope: SchoolRequestScope, page: Int): AssessmentPage
    suspend fun create(request: AssessmentSetupRequest): AssessmentSaveResult
    suspend fun lockConfigs(scope: ConfigScope, termId: String, classId: String): BulkLockResponse
    suspend fun sections(): List<SchoolClassSectionDto>
    suspend fun students(sectionId: String): List<StudentDto>
    suspend fun subjectAssessments(sectionId: String, subjectId: String, termId: String): SubjectAssessments
    suspend fun subjectScores(sectionId: String, subjectId: String, termId: String): List<SubjectSavedScore>
    suspend fun saveStudentSubject(sectionId: String, subjectId: String, termId: String,
        studentId: String, scores: List<SubjectScoreItem>): List<SubjectSavedScore>
    suspend fun saveClassSubject(sectionId: String, subjectId: String, termId: String,
        students: List<StudentSubjectScores>): List<SubjectSavedScore>
    suspend fun editAssessmentConfig(id: String, name: String, weight: ExactScore, maximum: ExactScore, sequence: Int)
    suspend fun changeAssessmentConfirmation(id: String, lock: Boolean)
    suspend fun createScore(body: ScoreCreateRequest): ScoreSaveReceipt
    suspend fun submitScore(id: String): ScoreSaveReceipt
    suspend fun overrideScore(studentProfileId: String, assessmentConfigId: String, newScore: String, reason: String, remark: String?)
    suspend fun deleteScore(id: String)
    suspend fun existingScores(sectionId: String, ruleId: String): List<ScoreSaveReceipt>
    suspend fun bulkScoreTemplate(sectionId: String, ruleId: String): GradingTemplate
    suspend fun uploadScoreSheet(sectionId: String, ruleId: String, fileName: String, bytes: ByteArray): String
}
class AssessmentRepositoryImpl(private val api: AssessmentApi) : AssessmentRepository {
    override suspend fun subjectTemplate(sectionId: String, subjectId: String, termId: String) =
        api.subjectTemplate(sectionId, subjectId, termId)
    override suspend fun uploadSubjectSheet(sectionId: String, subjectId: String, termId: String,
        fileName: String, bytes: ByteArray, progress: suspend (Long, Long?) -> Unit) =
        api.uploadSubjectSheet(sectionId, subjectId, termId, fileName, bytes, progress)

    override suspend fun sessions(scope: SchoolRequestScope) = api.sessions(scope)
    override suspend fun terms(sessionId: String, scope: SchoolRequestScope) = api.terms(sessionId, scope)
    override suspend fun classes(scope: SchoolRequestScope) = api.classes(scope)
    override suspend fun subjects(scope: SchoolRequestScope) = api.subjects(scope)
    override suspend fun rules(scope: SchoolRequestScope, page: Int) = api.assessmentRules(scope, page)
    override suspend fun create(request: AssessmentSetupRequest): AssessmentSaveResult = api.create(request)
    override suspend fun lockConfigs(scope: ConfigScope, termId: String, classId: String) =
        api.lockConfigs(AssessmentConfigBulkLockRequest(termId, classId, (scope as? ConfigScope.Subject)?.subjectId))
    override suspend fun sections() = api.sections()
    override suspend fun students(sectionId: String) = api.students(sectionId)
    override suspend fun subjectAssessments(sectionId: String, subjectId: String, termId: String) =
        api.subjectAssessments(sectionId, subjectId, termId)
    override suspend fun subjectScores(sectionId: String, subjectId: String, termId: String) =
        api.subjectScores(sectionId, subjectId, termId)
    override suspend fun saveStudentSubject(sectionId: String, subjectId: String, termId: String,
        studentId: String, scores: List<SubjectScoreItem>) =
        api.saveStudentSubject(sectionId, subjectId, termId, studentId, scores)
    override suspend fun saveClassSubject(sectionId: String, subjectId: String, termId: String,
        students: List<StudentSubjectScores>) = api.saveClassSubject(sectionId, subjectId, termId, students)
    override suspend fun editAssessmentConfig(id: String, name: String, weight: ExactScore,
        maximum: ExactScore, sequence: Int) = api.editAssessmentConfig(id, name, weight, maximum, sequence)
    override suspend fun changeAssessmentConfirmation(id: String, lock: Boolean) =
        api.changeAssessmentConfirmation(id, lock)
    override suspend fun createScore(body: ScoreCreateRequest) = api.createScore(body)
    override suspend fun submitScore(id: String) = api.submitScore(id)
    override suspend fun overrideScore(studentProfileId: String, assessmentConfigId: String, newScore: String, reason: String, remark: String?) =
        api.overrideScore(studentProfileId, assessmentConfigId, newScore, reason, remark)
    override suspend fun deleteScore(id: String) = api.deleteScore(id)
    override suspend fun existingScores(sectionId: String, ruleId: String) = api.existingScores(sectionId, ruleId)
    override suspend fun bulkScoreTemplate(sectionId: String, ruleId: String) = api.bulkScoreTemplate(sectionId, ruleId)
    override suspend fun uploadScoreSheet(sectionId: String, ruleId: String, fileName: String, bytes: ByteArray) =
        api.uploadScoreSheet(sectionId, ruleId, fileName, bytes)
}
