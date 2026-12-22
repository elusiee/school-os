package com.empuci.schoolmgt.feature.forms.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.forms.data.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

@Composable
internal fun FieldListSection(
    fields: List<FieldDto>,
    editable: Boolean,
    onAdd: () -> Unit,
    onEdit: (FieldDto) -> Unit,
    onToggle: (FieldDto, Boolean) -> Unit,
    onMove: (FieldDto, Int) -> Unit,
) {
    val sorted = sortedFields(fields)
    SchoolOSSectionHeading("Fields", "${sorted.size} field${if (sorted.size == 1) "" else "s"} · active fields appear in this order")
    if (editable) {
        SchoolOSButton("Add field", onAdd, icon = Icons.Default.Add)
        Spacer(Modifier.height(SchoolOSSpace.sm))
    }
    if (sorted.isEmpty()) {
        Text("No fields yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    sorted.forEachIndexed { index, field ->
        SchoolOSCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text(field.displayLabel + if (field.required) " *" else "", style = MaterialTheme.typography.titleSmall)
                    Text("${field.key} · ${field.typeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val notes = buildList {
                        if (!field.active) add("Inactive")
                        if (field.sensitive) add("Sensitive")
                        if (field.required) add("Required")
                    }
                    if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    field.helpText?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (editable) {
                    Column {
                        SchoolOSIconAction(onClick = { onMove(field, -1) }, enabled = index > 0, description = "Move ${field.displayLabel} up", icon = Icons.Default.ExpandLess)
                        SchoolOSIconAction(onClick = { onMove(field, 1) }, enabled = index < sorted.lastIndex, description = "Move ${field.displayLabel} down", icon = Icons.Default.ExpandMore)
                    }
                    SchoolOSIconAction(onClick = { onEdit(field) }, description = "Edit ${field.displayLabel}", icon = Icons.Default.Edit)
                    SchoolOSIconAction(
                        onClick = { onToggle(field, !field.active) },
                        description = if (field.active) "Deactivate ${field.displayLabel}" else "Activate ${field.displayLabel}",
                        icon = if (field.active) Icons.Default.Close else Icons.Default.Check,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FieldEditorSheet(
    draft: FieldDraft,
    creating: Boolean,
    busy: Boolean,
    onDraft: (FieldDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val keyValid = draft.key.isBlank() || Regex("^[a-z][a-z0-9_]{0,63}$").matches(draft.key.trim())
    val optionsValid = !needsOptions(draft.type) || draftOptions(draft).isNotEmpty()
    val valid = draft.label.isNotBlank() && keyValid && optionsValid && !busy
    SchoolOSSheet(if (creating) "Add field" else "Edit field", onDismiss) {
        OutlinedTextField(draft.label, { onDraft(draft.copy(label = it)) }, label = { Text("Label") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(draft.key, { onDraft(draft.copy(key = it)) }, label = { Text("Key") }, modifier = Modifier.fillMaxWidth(),
            enabled = creating, singleLine = true, supportingText = { Text("Lowercase letters, digits and underscores. Fixed after saving.") })
        if (!keyValid) Text("Start with a lowercase letter, then use lowercase letters, digits or underscores (up to 64).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        SchoolOSDropdownField("Type", draft.type, FIELD_TYPES, { onDraft(draft.copy(type = it)) }, enabled = creating)
        OutlinedTextField(draft.helpText, { onDraft(draft.copy(helpText = it)) }, label = { Text("Help text") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        SchoolOSSwitchRow("Required", draft.required, onCheckedChange = { onDraft(draft.copy(required = it)) })
        SchoolOSSwitchRow("Sensitive", draft.sensitive, onCheckedChange = { onDraft(draft.copy(sensitive = it)) })
        if (needsLength(draft.type)) {
            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                OutlinedTextField(draft.minLength, { onDraft(draft.copy(minLength = it)) }, label = { Text("Shortest length") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(draft.maxLength, { onDraft(draft.copy(maxLength = it)) }, label = { Text("Longest length") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }
        if (needsRange(draft.type)) {
            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                OutlinedTextField(draft.minValue, { onDraft(draft.copy(minValue = it)) }, label = { Text("Smallest value") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(draft.maxValue, { onDraft(draft.copy(maxValue = it)) }, label = { Text("Largest value") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }
        if (needsPattern(draft.type)) {
            OutlinedTextField(draft.pattern, { onDraft(draft.copy(pattern = it)) }, label = { Text("Pattern") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        if (needsOptions(draft.type)) {
            OutlinedTextField(draft.options, { onDraft(draft.copy(options = it)) }, label = { Text("Options") }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                supportingText = { Text("One option per line") })
            if (!optionsValid) Text("Add at least one option.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            SchoolOSTextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
            SchoolOSTextButton(onClick = onSave, enabled = valid) { Text(if (creating) "Add field" else "Save field") }
        }
    }
}

@Composable
internal fun FormDetailsSheet(
    draft: FormDetailsDraft,
    busy: Boolean,
    audienceRoles: List<FormRoleSummaryDto> = emptyList(),
    onDraft: (FormDetailsDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val audienceValid = draft.accessMode != "PRIVATE" || draft.audienceMode != "SELECTED" || draft.targetRoleIds.isNotEmpty()
    val valid = draft.title.isNotBlank() && audienceValid && !busy && (draft.opensAt.isBlank() || draft.closesAt.isBlank() || draft.opensAt <= draft.closesAt)
    SchoolOSSheet(if (draft.formId == null) "New form" else "Edit form details", onDismiss) {
        OutlinedTextField(draft.title, { onDraft(draft.copy(title = it)) }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(draft.description, { onDraft(draft.copy(description = it)) }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        OutlinedTextField(draft.opensAt, { onDraft(draft.copy(opensAt = it)) }, label = { Text("Opens at") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            supportingText = { Text("Optional ISO date-time, e.g. 2026-12-07T10:00:00Z") })
        OutlinedTextField(draft.closesAt, { onDraft(draft.copy(closesAt = it)) }, label = { Text("Closes at") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        SchoolOSSwitchRow("Allow more than one response", draft.allowMultiple, onCheckedChange = { onDraft(draft.copy(allowMultiple = it)) })
        Text("Access", style = MaterialTheme.typography.titleSmall)
        SchoolOSChoiceChips(
            listOf("PRIVATE" to "School users", "PUBLIC" to "Public link"),
            draft.accessMode,
            { onDraft(draft.copy(accessMode = it)) },
            enabled = !busy
        )
        if (draft.accessMode == "PRIVATE") {
            Text("Audience", style = MaterialTheme.typography.titleSmall)
            SchoolOSChoiceChips(
                listOf("ALL" to "All roles", "SELECTED" to "Selected roles"),
                draft.audienceMode,
                { onDraft(draft.copy(audienceMode = it)) },
                enabled = !busy
            )
            if (draft.audienceMode == "SELECTED") {
                if (audienceRoles.isEmpty()) {
                    Text("No audience roles loaded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    audienceRoles.forEach { role ->
                        val selected = role.id in draft.targetRoleIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = {
                                    val next = if (selected) draft.targetRoleIds - role.id else draft.targetRoleIds + role.id
                                    onDraft(draft.copy(targetRoleIds = next))
                                },
                                enabled = !busy
                            )
                            Text(role.name.replace('_', ' '), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (draft.targetRoleIds.isEmpty()) {
                    Text("Select at least one role.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            SchoolOSTextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
            SchoolOSTextButton(onClick = onSave, enabled = valid) { Text("Save") }
        }
    }
}

data class FormDetailsDraft(
    val formId: String? = null,
    val title: String = "",
    val description: String = "",
    val opensAt: String = "",
    val closesAt: String = "",
    val allowMultiple: Boolean = true,
    val accessMode: String = "PRIVATE",
    val audienceMode: String = "ALL",
    val targetRoleIds: List<String> = emptyList(),
)

@Composable
internal fun FormPreviewSection(title: String?, description: String?, fields: List<FieldDto>) {
    SchoolOSSectionHeading("Preview", "How people see this form")
    SchoolOSCard {
        title?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        val active = activeFields(fields)
        if (active.isEmpty()) {
            Text("Active fields will show up here as you add them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Spacer(Modifier.height(SchoolOSSpace.sm))
            active.forEach { field ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text(field.displayLabel + if (field.required) " *" else "", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(field.typeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                field.helpText?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(SchoolOSSpace.xs))
            }
        }
    }
}

@Composable
internal fun DynamicFieldsSection(
    fields: List<FieldDto>,
    answers: Map<String, JsonElement>,
    errors: Map<String, String>,
    enabled: Boolean,
    onText: (String, String) -> Unit,
    onBoolean: (String, Boolean) -> Unit,
    onMulti: (String, String) -> Unit,
    onClear: (String) -> Unit,
) {
    if (fields.isEmpty()) {
        Text("This form has no questions at the moment.", style = MaterialTheme.typography.bodySmall)
        return
    }
    fields.forEach { field ->
        val key = field.key
        val label = field.displayLabel + if (field.required) " *" else ""
        val error = errors[key]
        when (field.type) {
            "BOOLEAN" -> {
                Text(label, style = MaterialTheme.typography.titleSmall)
                val value = (answers[key] as? JsonPrimitive)?.content
                SchoolOSSegmented(
                    value ?: "",
                    listOf("" to "Unanswered", "true" to "Yes", "false" to "No"),
                    { if (it.isEmpty()) onClear(key) else onBoolean(key, it == "true") },
                    enabled = enabled,
                )
            }
            "MULTI_SELECT" -> {
                Text(label, style = MaterialTheme.typography.titleSmall)
                val chosen = (answers[key] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                (field.options.orEmpty()).forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = option in chosen, onCheckedChange = { onMulti(key, option) }, enabled = enabled)
                        Text(option, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (enabled && chosen.isNotEmpty()) SchoolOSTextButton(onClick = { onClear(key) }) { Text("Clear selection") }
            }
            "SELECT" -> {
                SchoolOSDropdownField(label, (answers[key] as? JsonPrimitive)?.content.orEmpty(),
                    (field.options.orEmpty()).map { it to it }, { onText(key, it) }, enabled = enabled)
            }
            else -> {
                OutlinedTextField(
                    value = (answers[key] as? JsonPrimitive)?.content.orEmpty(),
                    onValueChange = { onText(key, it) },
                    label = { Text(label) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    singleLine = field.type != "TEXTAREA",
                    minLines = if (field.type == "TEXTAREA") 3 else 1,
                    isError = error != null,
                    supportingText = {
                        when {
                            error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                            !field.helpText.isNullOrBlank() -> Text(field.helpText.orEmpty())
                            else -> Unit
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(SchoolOSSpace.sm))
    }
}
