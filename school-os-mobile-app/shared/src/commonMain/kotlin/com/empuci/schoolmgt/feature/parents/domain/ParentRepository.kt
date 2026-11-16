package com.empuci.schoolmgt.feature.parents.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.parents.data.*

interface ParentRepository {
    suspend fun parents(page: Int): ChoicePage<ParentChoiceDto>
    suspend fun students(search: String, page: Int): ChoicePage<ParentStudentChoiceDto>
    suspend fun linkedChildren(parentId: String): List<LinkedChildDto>
    suspend fun myChildren(scope: SchoolRequestScope): List<LinkedChildDto>
    suspend fun hasChildren(parentId: String): Boolean
    suspend fun link(request: ParentStudentMapRequest)
    suspend fun unlink(parentId: String, studentId: String)
}

class ParentRepositoryImpl(private val api: ParentApi) : ParentRepository {
    override suspend fun parents(page: Int) = api.parents(page)
    override suspend fun students(search: String, page: Int) = api.students(search, page)
    override suspend fun linkedChildren(parentId: String) = api.linkedChildren(parentId)
    override suspend fun myChildren(scope: SchoolRequestScope) = api.myChildren(scope)
    override suspend fun hasChildren(parentId: String) = api.hasChildren(parentId)
    override suspend fun link(request: ParentStudentMapRequest) = api.link(request)
    override suspend fun unlink(parentId: String, studentId: String) = api.unlink(parentId, studentId)
}
