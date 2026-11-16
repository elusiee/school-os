
package com.empuci.schoolmgt.core.security

interface SessionStore {

    suspend fun save(session: UserSession)

    suspend fun load(): UserSession?

    suspend fun clear()
}
