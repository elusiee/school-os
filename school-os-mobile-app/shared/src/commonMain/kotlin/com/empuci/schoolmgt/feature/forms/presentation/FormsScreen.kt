package com.empuci.schoolmgt.feature.forms.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.forms.data.*
import com.empuci.schoolmgt.feature.reports.ReportFileActions
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.koin.compose.viewmodel.koinViewModel

private data class FieldEditTarget(val formId: String, val field: FieldDto?)

@Composable
fun FormsRoute(onBack: () -> Unit, initialTab: Int = 0, vm: FormsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var customKind by rememberSaveable { mutableStateOf(0) }
    var fieldEditor by remember { mutableStateOf<FieldEditTarget?>(null) }
    var formDetails by remember { mutableStateOf<FormDetailsDraft?>(null) }
    var publicLink by remember { mutableStateOf<String?>(null) }

    if (state.submissionFormId != null) {
        SubmissionsScreen(state, vm, onBack = vm::closeSubmissions)
        return
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar(title = state.selected?.title ?: "Forms", leading = {
            SchoolOSIconAction(onClick = { if (state.selected != null) vm.close() else onBack() }, description = "Back", icon = Icons.Default.ArrowBack)
        }, actions = {
            if (state.selected == null) {
                SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh)
                if (state.can("FORM_CREATE")) {
                    SchoolOSIconAction(onClick = { formDetails = FormDetailsDraft() }, description = "New form", icon = Icons.Default.Add)
                }
            }
        })
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md),
        ) {
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            val selected = state.selected
            if (selected != null) {
                item {
                    SchoolOSSectionHeading(
                        title = selected.title ?: "Form",
                        subtitle = listOfNotNull(
                            selected.status?.pretty(),
                            selected.purpose?.takeIf { it != "STANDALONE" }?.let { "Built-in" },
                            if (selected.allowMultipleSubmissions) "Multiple responses allowed" else "One response per person",
                            selected.opensAt?.take(16)?.replace('T', ' ')?.let { "Opens $it" },
                            selected.closesAt?.take(16)?.replace('T', ' ')?.let { "Closes $it" },
                        ).joinToString(" · "),
                    )
                    selected.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val formId = selected.id.orEmpty()
                if (formId != null && state.filling) {
                    item {
                        DynamicFieldsSection(
                            fields = activeFields(selected.fields),
                            answers = state.answers,
                            errors = state.fieldErrors,
                            enabled = !state.busy,
                            onText = vm::setAnswer,
                            onBoolean = { key, value -> vm.setBooleanAnswer(key, value) },
                            onMulti = vm::toggleMultiAnswer,
                            onClear = vm::clearAnswer,
                        )
                    }
                    item { SchoolOSButton("Submit", onClick = vm::submit, enabled = !state.busy) }
                } else {
                    item {
                        val canUpdate = state.can("FORM_UPDATE") && !selected.isArchived
                        val actions = buildList {
                            if (state.canEditSelectedDetails) add("Edit details")
                            if (state.can("FORM_SUBMISSION_VIEW")) add("Responses")
                            if (state.can("FORM_SUBMIT") && selected.isPublished) add("Fill in")
                            if (state.can("FORM_PUBLISH") && !selected.isBuiltIn && !selected.isArchived) {
                                add(if (selected.status == "CLOSED") "Reopen" else if (selected.isPublished) "Close" else "Publish")
                            }
                            if (state.can("FORM_DELETE") && !selected.isBuiltIn && !selected.isArchived) add("Archive")
                        }
                        if (selected.isPublished && canUpdate) {
                            Text("This form is live. Field changes affect new responses; earlier responses are not rewritten.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.height(SchoolOSSpace.sm))
                        }
                        SchoolOSActionRow {
                            actions.take(3).forEach { action ->
                                SchoolOSOutlinedButton(onClick = {
                                    when (action) {
                                        "Edit details" -> formDetails = FormDetailsDraft(
                                            formId = formId, title = selected.title.orEmpty(), description = selected.description.orEmpty(),
                                            opensAt = selected.opensAt.orEmpty(), closesAt = selected.closesAt.orEmpty(),
                                            allowMultiple = selected.allowMultipleSubmissions,
                                            accessMode = selected.accessMode ?: "PRIVATE",
                                            audienceMode = selected.audienceMode ?: "ALL",
                                            targetRoleIds = selected.targetRoleIds,
                                        )
                                        "Responses" -> vm.openSubmissions(formId)
                                        "Fill in" -> vm.openForFill(formId)
                                        "Close" -> vm.closeForm()
                                        "Reopen", "Publish" -> vm.publish()
                                        "Archive" -> vm.archive()
                                    }
                                }, modifier = Modifier.weight(1f), enabled = !state.busy) { Text(action) }
                            }
                        }
                        if (actions.size > 3) {
                            Spacer(Modifier.height(SchoolOSSpace.xs))
                            SchoolOSActionRow {
                                actions.drop(3).forEach { action ->
                                    SchoolOSTextButton(onClick = {
                                        if (action == "Reopen" || action == "Publish") vm.publish()
                                        else if (action == "Archive") vm.archive()
                                    }, enabled = !state.busy) { Text(action) }
                                }
                            }
                        }
                        if (state.can("FORM_PUBLISH") && !selected.isBuiltIn && (selected.status == "DRAFT" || selected.status == "CLOSED") && state.activeFieldCount == 0) {
                            Text("Add at least one active field before publishing.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected.isArchived) {
                            Text("This form is archived and read-only. Its responses are kept.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (formId != null) {
                        item {
                            FieldListSection(
                                fields = selected.fields,
                                editable = state.canEditSelectedFields,
                                onAdd = { fieldEditor = FieldEditTarget(formId, null) },
                                onEdit = { fieldEditor = FieldEditTarget(formId, it) },
                                onToggle = { field, active -> vm.toggleField(formId, field.id.orEmpty(), active) },
                                onMove = { field, delta -> vm.moveField(formId, field.id.orEmpty(), delta) },
                            )
                        }
                        item { FormPreviewSection(selected.title, selected.description, selected.fields) }
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                        listOf("Available", "Manage", "Custom fields").forEachIndexed { index, label ->
                            FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(label) })
                        }
                    }
                }
                when (tab) {
                    0 -> {
                        if (state.available.isEmpty() && !state.loading) item {
                            Text("Nothing to fill in right now. When your school opens a form for you, it will show up here.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        items(state.available, key = { it.id.orEmpty() }) { form ->
                            SchoolOSCard {
                                Text(form.title ?: "Form", style = MaterialTheme.typography.titleSmall)
                                form.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                form.closesAt?.let { Text("Open until ${it.replace('T', ' ').take(16)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.height(SchoolOSSpace.sm))
                                form.id?.let { id ->
                                    SchoolOSButton("Fill in", onClick = { vm.openForFill(id) }, enabled = !state.busy)
                                }
                            }
                        }
                    }
                    1 -> {
                        if (state.forms.isEmpty() && !state.loading) item {
                            Text("No forms yet. Create your first form; it starts as a draft.", style = MaterialTheme.typography.bodySmall)
                        }
                        items(state.forms, key = { it.id.orEmpty() }) { form ->
                            SchoolOSCard {
                                Text(form.title ?: "Form", style = MaterialTheme.typography.titleSmall)
                                form.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                Text(listOfNotNull(form.status?.pretty(), form.opensAt?.take(16)?.replace('T', ' ')?.let { "Opens $it" },
                                    form.closesAt?.take(16)?.replace('T', ' ')?.let { "Closes $it" }).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(SchoolOSSpace.sm))
                                form.id?.let { id ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                        SchoolOSOutlinedButton(onClick = { vm.openForm(id) }, enabled = !state.busy) { Text("Open") }
                                        if (state.can("FORM_SUBMISSION_VIEW")) {
                                            SchoolOSOutlinedButton(onClick = { vm.openSubmissions(id) }, enabled = !state.busy) { Text("Responses") }
                                        }
                                        if (state.can("FORM_SUBMIT") && form.status == "PUBLISHED") {
                                            SchoolOSTextButton(onClick = { vm.openForFill(id) }, enabled = !state.busy) { Text("Fill in") }
                                        }
                                        SchoolOSTextButton(onClick = {
                                            publicLink = "/${state.schoolSlug.orEmpty()}/public/forms/$id"
                                        }) { Text("Public link") }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        item {
                            SchoolOSSegmented(customKind, listOf(0 to "Users and staff", 1 to "Students"), { customKind = it })
                            Text("Extra information collected when people are added or students are enrolled. Shown under “Additional information”.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val form = if (customKind == 0) state.customUserForm else state.customStudentForm
                        if (form == null) {
                            item { Text("Custom fields are not available for this campus.", style = MaterialTheme.typography.bodySmall) }
                        } else {
                            item { SchoolOSSectionHeading(form.title ?: "Custom fields", "${sortedFields(form.fields).size} fields") }
                            form.id?.let { id ->
                                item {
                                    FieldListSection(
                                        fields = form.fields,
                                        editable = state.can("FORM_UPDATE"),
                                        onAdd = { fieldEditor = FieldEditTarget(id, null) },
                                        onEdit = { fieldEditor = FieldEditTarget(id, it) },
                                        onToggle = { field, active -> vm.toggleField(id, field.id.orEmpty(), active) },
                                        onMove = { field, delta -> vm.moveField(id, field.id.orEmpty(), delta) },
                                    )
                                }
                            }
                            item { FormPreviewSection(null, null, form.fields) }
                        }
                    }
                }
            }
        }
    }

    fieldEditor?.let { target ->
        var draft by remember(target) {
            mutableStateOf(target.field?.let { fieldDraft(it) } ?: FieldDraft())
        }
        FieldEditorSheet(
            draft = draft,
            creating = target.field == null,
            busy = state.busy,
            onDraft = { draft = it },
            onSave = {
                if (target.field == null) {
                    vm.addField(target.formId, draft.copy(key = draft.key.ifBlank { suggestKey(draft.label) }))
                } else {
                    target.field?.id?.let { vm.updateField(target.formId, it, draft) }
                }
                fieldEditor = null
            },
            onDismiss = { fieldEditor = null },
        )
    }

    formDetails?.let { target ->
        var draft by remember(target) { mutableStateOf(target) }
        FormDetailsSheet(draft, state.busy, state.audienceRoles, onDraft = { draft = it }, onSave = {
            if (draft.formId == null) {
                vm.createForm(draft.title, draft.description, draft.opensAt, draft.closesAt, draft.allowMultiple, draft.accessMode, draft.audienceMode, draft.targetRoleIds)
            } else {
                vm.updateFormDetails(draft.title, draft.description, draft.opensAt, draft.closesAt, draft.allowMultiple, draft.accessMode, draft.audienceMode, draft.targetRoleIds)
            }
            formDetails = null
        }, onDismiss = { formDetails = null })
    }

    publicLink?.let { link ->
        SchoolOSSheet("Public form link", onDismiss = { publicLink = null }) {
            Text("Anyone with this link can open the form when public form access is enabled and the form is published.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(link, {}, readOnly = true, modifier = Modifier.fillMaxWidth(), minLines = 2)
        }
    }
}

@Composable
private fun SubmissionsScreen(state: FormsState, vm: FormsViewModel, onBack: () -> Unit) {
    var fileMessage by remember { mutableStateOf<String?>(null) }
    val formId = state.submissionFormId.orEmpty()
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar("Responses", leading = {
            SchoolOSIconAction(onClick = onBack, description = "Back to form", icon = Icons.Default.ArrowBack)
        })
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md),
        ) {
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            fileMessage?.let { item { AssistChip(onClick = { fileMessage = null }, label = { Text(it) }) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item {
                if (state.can("FORM_SUBMISSION_EXPORT")) {
                    SchoolOSButton("Export responses", onClick = { vm.exportSubmissions(formId) }, enabled = !state.busy)
                }
                state.exportFile?.let { file ->
                    ReportFileActions(file, enabled = !state.busy, onBusy = {},
                        onError = { fileMessage = it }, onSaved = { fileMessage = it })
                }
            }
            if (state.submissions.isEmpty() && !state.loading) item {
                Text("No responses yet. They will appear here as people submit the form.", style = MaterialTheme.typography.bodySmall)
            }
            items(state.submissions, key = { it.id.orEmpty() }) { submission ->
                SchoolOSCard(onClick = { submission.id?.let(vm::openSubmission) }) {
                    Text("Submitted ${submission.submittedText}", style = MaterialTheme.typography.titleSmall)
                    Text("By ${submission.submittedBy?.take(8) ?: "-"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val summary = submission.answers?.entries?.take(3)?.joinToString(" · ") { "${it.key}: ${answerText(it.value)}" }
                    summary?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
            if (state.submissionPages > state.submissionPage + 1) {
                item { SchoolOSOutlinedButton(onClick = { vm.openSubmissions(formId, state.submissionPage + 1) }, enabled = !state.busy) { Text("Next page") } }
            }
        }
    }
    state.selectedSubmission?.let { submission ->
        SchoolOSSheet("Response", onDismiss = vm::closeSubmission) {
            Text("Submitted ${submission.submittedText}", style = MaterialTheme.typography.bodySmall)
            submission.answers?.forEach { (key, value) ->
                SchoolOSKeyValueRow(key, answerText(value))
            }
        }
    }
}

private fun answerText(value: JsonElement): String = when (value) {
    is JsonPrimitive -> value.content
    is JsonArray -> value.joinToString(", ") { answerText(it) }
    else -> value.toString()
}

private fun String.pretty(): String = lowercase().replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
