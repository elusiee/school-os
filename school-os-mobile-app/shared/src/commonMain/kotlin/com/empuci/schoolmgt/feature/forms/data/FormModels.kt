package com.empuci.schoolmgt.feature.forms.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class FormSummaryDto(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val scope: String? = null,
    val purpose: String? = null,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val updatedAt: String? = null,
    val publishedAt: String? = null,
)

@Serializable
data class FieldDto(
    val id: String? = null,
    val fieldKey: String? = null,
    val label: String? = null,
    val type: String? = null,
    val helpText: String? = null,
    val required: Boolean = false,
    val sensitive: Boolean = false,
    val active: Boolean = true,
    val options: List<String>? = null,
    val sortOrder: Int = 0,
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val pattern: String? = null,
) {
    val key get() = fieldKey.orEmpty()
    val displayLabel get() = label?.takeIf { it.isNotBlank() } ?: fieldKey ?: "Field"
    val typeLabel get() = when (type) {
        "TEXTAREA" -> "Long text"
        "NUMBER" -> "Number"
        "DATE" -> "Date"
        "BOOLEAN" -> "Yes / No"
        "SELECT" -> "Choose one"
        "MULTI_SELECT" -> "Choose several"
        "EMAIL" -> "Email address"
        "PHONE" -> "Phone number"
        "URL" -> "Web link"
        else -> "Short text"
    }
}

@Serializable
data class FormDetailDto(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val scope: String? = null,
    val purpose: String? = null,
    val allowMultipleSubmissions: Boolean = true,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val accessMode: String? = null,
    val audienceMode: String? = null,
    val targetRoleIds: List<String> = emptyList(),
    val fields: List<FieldDto> = emptyList(),
) {
    val isBuiltIn get() = !purpose.isNullOrBlank() && purpose != "STANDALONE"
    val isArchived get() = status == "ARCHIVED"
    val isPublished get() = status == "PUBLISHED"
}

@Serializable
data class SubmissionDto(
    val id: String? = null,
    val formId: String? = null,
    val submittedBy: String? = null,
    val createdAt: String? = null,
    val submittedAt: String? = null,
    val answers: Map<String, JsonElement>? = null,
) {
    val submittedText get() = (createdAt ?: submittedAt ?: "").replace('T', ' ').take(16)
}

@Serializable
data class SubmissionPageDto(
    val content: List<SubmissionDto> = emptyList(),
    val number: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
)

@Serializable data class SubmissionRequest(val answers: Map<String, JsonElement>)

@Serializable
data class FormRoleSummaryDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val systemRole: Boolean = false
)

@Serializable
data class CreateFormRequest(
    val title: String,
    val description: String? = null,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val allowMultipleSubmissions: Boolean = true,
    val accessMode: String? = null,
    val audienceMode: String? = null,
    val targetRoleIds: List<String>? = null,
)

@Serializable
data class UpdateFormRequest(
    val title: String,
    val description: String? = null,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val allowMultipleSubmissions: Boolean,
    val accessMode: String? = null,
    val audienceMode: String? = null,
    val targetRoleIds: List<String>? = null,
)

@Serializable
data class CreateFieldRequest(
    val fieldKey: String,
    val label: String,
    val type: String,
    val required: Boolean = false,
    val sensitive: Boolean = false,
    val helpText: String? = null,
    val sortOrder: Int? = null,
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val pattern: String? = null,
    val options: List<String>? = null,
)

@Serializable
data class UpdateFieldRequest(
    val label: String,
    val helpText: String? = null,
    val required: Boolean = false,
    val sensitive: Boolean = false,
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val pattern: String? = null,
    val options: List<String>? = null,
)

@Serializable data class FieldOrderRequest(val fieldIds: List<String>)

/** UI draft for adding or editing a field. Numbers stay text until saved so half-typed values do not jump. */
data class FieldDraft(
    val key: String = "",
    val label: String = "",
    val type: String = "TEXT",
    val helpText: String = "",
    val required: Boolean = false,
    val sensitive: Boolean = false,
    val minLength: String = "",
    val maxLength: String = "",
    val minValue: String = "",
    val maxValue: String = "",
    val pattern: String = "",
    val options: String = "",
)

internal fun fieldDraft(field: FieldDto) = FieldDraft(
    key = field.fieldKey.orEmpty(),
    label = field.label.orEmpty(),
    type = field.type ?: "TEXT",
    helpText = field.helpText.orEmpty(),
    required = field.required,
    sensitive = field.sensitive,
    minLength = field.minLength?.toString().orEmpty(),
    maxLength = field.maxLength?.toString().orEmpty(),
    minValue = field.minValue?.toString().orEmpty(),
    maxValue = field.maxValue?.toString().orEmpty(),
    pattern = field.pattern.orEmpty(),
    options = field.options?.joinToString("\n").orEmpty(),
)

internal fun sortedFields(fields: List<FieldDto>): List<FieldDto> =
    fields.sortedWith(compareBy<FieldDto> { it.sortOrder }.thenBy { it.label.orEmpty() })

internal fun activeFields(fields: List<FieldDto>): List<FieldDto> =
    sortedFields(fields).filter { it.active && it.key.isNotBlank() }

internal fun suggestKey(label: String): String {
    val key = label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(64)
    if (key.isEmpty()) return ""
    return if (key[0].isLetter()) key else "field_$key".take(64).trimEnd('_')
}

internal val FIELD_TYPES = listOf(
    "TEXT" to "Short text",
    "TEXTAREA" to "Long text",
    "NUMBER" to "Number",
    "DATE" to "Date",
    "BOOLEAN" to "Yes / No",
    "SELECT" to "Choose one",
    "MULTI_SELECT" to "Choose several",
    "EMAIL" to "Email address",
    "PHONE" to "Phone number",
    "URL" to "Web link",
)

internal fun needsOptions(type: String) = type == "SELECT" || type == "MULTI_SELECT"
internal fun needsLength(type: String) = type == "TEXT" || type == "TEXTAREA"
internal fun needsRange(type: String) = type == "NUMBER"
internal fun needsPattern(type: String) = type == "TEXT" || type == "TEXTAREA"

internal fun draftOptions(draft: FieldDraft): List<String> =
    draft.options.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()

internal fun draftInt(value: String): Int? = value.trim().toIntOrNull()?.takeIf { it >= 0 }
internal fun draftDouble(value: String): Double? = value.trim().toDoubleOrNull()
