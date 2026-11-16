package com.empuci.schoolmgt.feature.assessment.presentation

import com.russhwolf.settings.Settings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Device-local autosave for unfinished subject marks.
 * Only pending cell edits and the last register selection are stored.
 * Server scores remain authoritative; local drafts are never sent automatically.
 */
internal object SubjectDraftPersistence {
    private val settings: Settings by lazy { Settings() }
    private val json = Json { ignoreUnknownKeys = true }

    data class Selection(
        val sectionId: String?,
        val subjectId: String?,
        val termId: String?
    )

    private fun prefix(userId: String, branchId: String) =
        "schoolos.subject-markbook.v1.${userId.lowercase()}.${branchId.lowercase()}"

    private fun selectionKey(userId: String, branchId: String) =
        "${prefix(userId, branchId)}.selection"

    private fun editsKey(
        userId: String,
        branchId: String,
        sectionId: String,
        subjectId: String,
        termId: String
    ) = "${prefix(userId, branchId)}.edits.${sectionId.lowercase()}.${subjectId.lowercase()}.${termId.lowercase()}"

    fun saveSelection(
        userId: String,
        branchId: String,
        sectionId: String?,
        subjectId: String?,
        termId: String?
    ): Boolean = runCatching {
        val value = listOf(sectionId.orEmpty(), subjectId.orEmpty(), termId.orEmpty())
            .joinToString("\u001F")
        settings.putString(selectionKey(userId, branchId), value)
    }.isSuccess

    fun loadSelection(userId: String, branchId: String): Selection? {
        val raw = runCatching {
            settings.getStringOrNull(selectionKey(userId, branchId))
        }.getOrNull() ?: return null
        val parts = raw.split("\u001F")
        if (parts.size != 3) return null
        return Selection(
            sectionId = parts[0].takeIf { it.isNotBlank() },
            subjectId = parts[1].takeIf { it.isNotBlank() },
            termId = parts[2].takeIf { it.isNotBlank() }
        )
    }

    fun saveEdits(
        userId: String,
        branchId: String,
        sectionId: String,
        subjectId: String,
        termId: String,
        edits: Map<String, String>
    ): Boolean = runCatching {
        val key = editsKey(userId, branchId, sectionId, subjectId, termId)
        if (edits.isEmpty()) settings.remove(key)
        else settings.putString(key, json.encodeToString(edits))
    }.isSuccess

    fun loadEdits(
        userId: String,
        branchId: String,
        sectionId: String,
        subjectId: String,
        termId: String
    ): Map<String, String> {
        val raw = runCatching {
            settings.getStringOrNull(editsKey(userId, branchId, sectionId, subjectId, termId))
        }.getOrNull() ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }
            .getOrDefault(emptyMap())
    }
}
