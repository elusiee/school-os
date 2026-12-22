package com.empuci.schoolmgt.core.security

import com.russhwolf.settings.Settings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * iOS session persistence backed by the iOS Keychain (device-only, accessible after first unlock).
 * Automatically migrates and removes any legacy plaintext NSUserDefaults entry on first read.
 */
class IosSessionStore(
    private val settings: Settings = Settings()
) : SessionStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = "schoolos_session_v1"

    override suspend fun save(session: UserSession) {
        val encoded = json.encodeToString(session)
        if (!IosKeychainStore.write(key, encoded)) {
            error("Could not securely store session on this iOS device")
        }
        settings.remove(key)
    }

    override suspend fun load(): UserSession? {
        val raw = IosKeychainStore.read(key) ?: settings.getStringOrNull(key)?.also { legacy ->
            if (IosKeychainStore.write(key, legacy)) {
                settings.remove(key)
            }
        } ?: return null
        return try {
            json.decodeFromString<UserSession>(raw)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun clear() {
        IosKeychainStore.delete(key)
        settings.remove(key)
    }
}
