
package com.empuci.schoolmgt.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidSecureSessionStore(
    context: Context
) : SessionStore {

    private val file = AtomicFile(
        File(context.noBackupFilesDir, "schoolos_session.enc")
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val keyAlias = "schoolos_session_key_v1"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

        val existing = keyStore.getKey(keyAlias, null) as? SecretKey

        if (existing != null) {
            return existing
        }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or
                        KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()
        )

        return generator.generateKey()
    }

    override suspend fun save(session: UserSession) =
        withContext(Dispatchers.IO) {

            val plaintext = json
                .encodeToString(session)
                .encodeToByteArray()

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")

            cipher.init(
                Cipher.ENCRYPT_MODE,
                getOrCreateKey()
            )

            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext)

            // Store IV followed by encrypted data.
            val encrypted = iv + ciphertext

            val stream = file.startWrite()

            try {
                stream.write(encrypted)
                file.finishWrite(stream)
            } catch (exception: Exception) {
                file.failWrite(stream)
                throw exception
            }
        }

    override suspend fun load(): UserSession? =
        withContext(Dispatchers.IO) {

            try {
                val encrypted = file.openRead().use {
                    it.readBytes()
                }

                if (encrypted.size <= 12) {
                    return@withContext null
                }

                val iv = encrypted.copyOfRange(0, 12)
                val ciphertext = encrypted.copyOfRange(
                    12,
                    encrypted.size
                )

                val cipher = Cipher.getInstance(
                    "AES/GCM/NoPadding"
                )

                cipher.init(
                    Cipher.DECRYPT_MODE,
                    getOrCreateKey(),
                    GCMParameterSpec(128, iv)
                )

                val plaintext = cipher.doFinal(ciphertext)

                json.decodeFromString<UserSession>(
                    plaintext.decodeToString()
                )
            } catch (exception: Exception) {
                // No session, invalid data, or unavailable key.
                // We will treat this as signed out.
                null
            }
        }

    override suspend fun clear() =
        withContext(Dispatchers.IO) {
            file.delete()
        }
}
