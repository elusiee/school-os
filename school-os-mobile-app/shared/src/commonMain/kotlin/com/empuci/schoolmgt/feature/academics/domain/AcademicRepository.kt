package com.empuci.schoolmgt.feature.academics.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.academics.data.*

interface AcademicRepository {
    suspend fun session(id: String, scope: SchoolRequestScope): AcademicSessionDto
    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto>
    suspend fun createSession(request: CreateAcademicSessionRequest): AcademicSessionDto
    suspend fun updateSession(id: String, request: kotlinx.serialization.json.JsonObject): AcademicSessionDto
    suspend fun activateSession(id: String): AcademicSessionDto
    suspend fun reactivateSession(id: String): AcademicSessionDto
    suspend fun deleteSession(id: String)
    suspend fun terms(sessionId: String, scope: SchoolRequestScope): List<TermDto>
    suspend fun createTerm(sessionId: String, request: CreateTermRequest): TermDto
    suspend fun updateTerm(termId: String, request: kotlinx.serialization.json.JsonObject): TermDto
    suspend fun activateTerm(termId: String): TermDto
    suspend fun restoreTerm(termId: String): TermDto
    suspend fun updateTermStatus(termId: String, status: String): TermDto
    suspend fun deleteTerm(id: String)
}

class AcademicRepositoryImpl(private val api: AcademicApi) : AcademicRepository {
    override suspend fun session(id: String, scope: SchoolRequestScope) = api.session(id, scope)
    override suspend fun sessions(scope: SchoolRequestScope) = api.sessions(scope)
    override suspend fun createSession(request: CreateAcademicSessionRequest) = api.createSession(request)
    override suspend fun updateSession(id: String, request: kotlinx.serialization.json.JsonObject) = api.updateSession(id, request)
    override suspend fun activateSession(id: String) = api.activateSession(id)
    override suspend fun reactivateSession(id: String) = api.reactivateSession(id)
    override suspend fun deleteSession(id: String) = api.deleteSession(id)
    override suspend fun terms(sessionId: String, scope: SchoolRequestScope) = api.terms(sessionId, scope)
    override suspend fun createTerm(sessionId: String, request: CreateTermRequest) = api.createTerm(sessionId, request)
    override suspend fun updateTerm(termId: String, request: kotlinx.serialization.json.JsonObject) = api.updateTerm(termId, request)
    override suspend fun activateTerm(termId: String) = api.activateTerm(termId)
    override suspend fun restoreTerm(termId: String) = api.restoreTerm(termId)
    override suspend fun updateTermStatus(termId: String, status: String) = api.updateTermStatus(termId, status)
    override suspend fun deleteTerm(id: String) = api.deleteTerm(id)
}
