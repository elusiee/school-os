package com.empuci.schoolmgt.feature.academicsetup.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.academicsetup.data.*
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto

interface AcademicSetupRepository {
    suspend fun classes(scope: SchoolRequestScope): List<SchoolClassDto>
    suspend fun subjects(scope: SchoolRequestScope): List<SchoolSubjectDto>
    suspend fun classSections(): List<SchoolClassSectionDto>
    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto>
    suspend fun createClass(body: CreateClassRequest): SchoolClassDto
    suspend fun updateClass(id: String, body: UpdateClassRequest): SchoolClassDto
    suspend fun deleteClass(id: String)
    suspend fun reactivateClass(id: String): SchoolClassDto
    suspend fun reactivateSubject(id: String): SchoolSubjectDto
    suspend fun reactivateClassSection(id: String): SchoolClassSectionDto
    suspend fun createSubject(body: CreateSubjectRequest): SchoolSubjectDto
    suspend fun updateSubject(id: String, body: UpdateSubjectRequest): SchoolSubjectDto
    suspend fun deleteSubject(id: String)
    suspend fun createClassSection(body: CreateClassSectionRequest): SchoolClassSectionDto
    suspend fun updateClassSection(id: String, body: UpdateClassSectionRequest): SchoolClassSectionDto
    suspend fun deleteClassSection(id: String)
    suspend fun staffInCampus(): List<SchoolStaffDto>
    suspend fun sectionSubjectAssignments(sectionId: String): List<SectionSubjectMappingDto>
    suspend fun addSectionSubject(sectionId: String, subjectId: String, teacherId: String?)
    suspend fun removeSectionSubject(sectionId: String, subjectId: String)
    suspend fun assignClassTeacher(sectionId: String, body: AssignClassTeacherRequest): SchoolClassSectionDto
}

class AcademicSetupRepositoryImpl(private val api: AcademicSetupApi) : AcademicSetupRepository {
    override suspend fun classes(scope: SchoolRequestScope) = api.classes(scope)
    override suspend fun subjects(scope: SchoolRequestScope) = api.subjects(scope)
    override suspend fun classSections() = api.classSections()
    override suspend fun sessions(scope: SchoolRequestScope) = api.sessions(scope)
    override suspend fun createClass(body: CreateClassRequest) = api.createClass(body)
    override suspend fun updateClass(id: String, body: UpdateClassRequest) = api.updateClass(id, body)
    override suspend fun deleteClass(id: String) = api.deleteClass(id)
    override suspend fun reactivateClass(id: String) = api.reactivateClass(id)
    override suspend fun reactivateSubject(id: String) = api.reactivateSubject(id)
    override suspend fun reactivateClassSection(id: String) = api.reactivateClassSection(id)
    override suspend fun createSubject(body: CreateSubjectRequest) = api.createSubject(body)
    override suspend fun updateSubject(id: String, body: UpdateSubjectRequest) = api.updateSubject(id, body)
    override suspend fun deleteSubject(id: String) = api.deleteSubject(id)
    override suspend fun createClassSection(body: CreateClassSectionRequest) = api.createClassSection(body)
    override suspend fun updateClassSection(id: String, body: UpdateClassSectionRequest) = api.updateClassSection(id, body)
    override suspend fun deleteClassSection(id: String) = api.deleteClassSection(id)
    override suspend fun staffInCampus() = api.staffInCampus()
    override suspend fun sectionSubjectAssignments(sectionId: String) = api.sectionSubjectAssignments(sectionId)
    override suspend fun addSectionSubject(sectionId: String, subjectId: String, teacherId: String?) =
        api.addSectionSubject(sectionId, subjectId, teacherId)
    override suspend fun removeSectionSubject(sectionId: String, subjectId: String) =
        api.removeSectionSubject(sectionId, subjectId)
    override suspend fun assignClassTeacher(sectionId: String, body: AssignClassTeacherRequest) =
        api.assignClassTeacher(sectionId, body)
}
