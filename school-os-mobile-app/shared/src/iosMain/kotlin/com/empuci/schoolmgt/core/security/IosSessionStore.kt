package com.empuci.schoolmgt.core.security

import com.russhwolf.settings.Settings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * iOS session persistence backed by the platform settings store (NSUserDefaults
 * via multiplatform-settings). Keeps the app restore flow working on iOS; a
 * Keychain-backed implementation should replace this before production release.
 */
class IosSessionStore(
    private val settings: Settings = Settings()
) : SessionStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = "schoolos_session_v1"

    override suspend fun save(session: UserSession) {
        settings.putString(key, json.encodeToString(session))
    }

    override suspend fun load(): UserSession? = settings.getStringOrNull(key)?.let { raw ->
        try {
            json.decodeFromString<UserSession>(raw)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun clear() {
        settings.remove(key)
    }
}
