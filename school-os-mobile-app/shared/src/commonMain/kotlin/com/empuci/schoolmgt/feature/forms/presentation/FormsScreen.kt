package com.empuci.schoolmgt.feature.forms.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.assignments.data.prettyLabel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun FormsRoute(onBack: () -> Unit, vm: FormsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    FormsScreen(state, onBack, vm)
}

@Composable
private fun FormsScreen(state: FormsState, onBack: () -> Unit, vm: FormsViewModel) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Available", "Manage", "Custom fields")
    val selected = state.selected
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar(title = selected?.title ?: "Forms", leading = {
            SchoolOSIconAction(onClick = { if (selected != null) vm.close() else onBack() }, enabled = !state.busy, description = "Back", icon = Icons.Default.ArrowBack)
        }, actions = { if (selected == null) SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh) })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            if (selected != null) {
                item { Text(listOfNotNull(selected.status?.prettyLabel(), selected.scope?.prettyLabel()).joinToString(" · "), style = MaterialTheme.typography.bodySmall) }
                item { selected.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) } }
                items(selected.fields, key = { it.id ?: it.key ?: it.label.orEmpty() }) { field ->
                    val key = field.key ?: field.id ?: field.label.orEmpty()
                    val value = state.answers[key] ?: ""
                    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                        OutlinedTextField(value, { vm.setAnswer(key, it) }, label = { Text((field.label ?: key) + if (field.required == true) " *" else "") }, modifier = Modifier.fillMaxWidth(), singleLine = field.fieldType != "TEXTAREA", supportingText = { field.placeholder?.let { Text(it) } })
                        if (state.can("FORM_UPDATE") && field.id != null) {
                            val active = field.active != false
                            SchoolOSTextButton(onClick = { vm.toggleField(field.id!!, !active) }) { Text(if (active) "Deactivate field" else "Activate field") }
                        }
                    }
                }
                if (state.can("FORM_UPDATE")) {
                    item { SchoolOSSectionHeading("Add field", "Simple field builder (MVP)") }
                    item { AddFieldBlock(onAdd = vm::addField, busy = state.busy) }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                        if (state.can("FORM_SUBMIT")) SchoolOSButton(onClick = vm::submit, enabled = !state.busy) { Text("Submit") }
                        if (state.can("FORM_PUBLISH") && selected.status == "DRAFT") SchoolOSOutlinedButton(onClick = vm::publish, enabled = !state.busy) { Text("Publish") }
                        if (state.can("FORM_PUBLISH") && selected.status == "PUBLISHED") SchoolOSOutlinedButton(onClick = vm::closeForm, enabled = !state.busy) { Text("Close") }
                    }
                }
                if (state.can("FORM_DELETE")) item { SchoolOSOutlinedButton(onClick = vm::deleteForm, enabled = !state.busy, fullWidth = true) { Text("Delete form") } }

                if (state.can("FORM_SUBMISSION_VIEW")) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                            SchoolOSSectionHeading("Submissions", "${state.submissions.size} responses")
                        }
                    }
                    if (state.can("FORM_SUBMISSION_EXPORT")) item { SchoolOSOutlinedButton(onClick = vm::exportSubmissions, enabled = !state.busy, fullWidth = true) { Text("Export CSV") } }
                    state.exportCsv?.let { csv -> item { SchoolOSPanel { Text("CSV export (copy/share from here)", style = MaterialTheme.typography.labelLarge); OutlinedTextField(csv, {}, modifier = Modifier.fillMaxWidth(), minLines = 4, readOnly = true); SchoolOSTextButton(onClick = vm::clearExport) { Text("Hide export") } } } }
                    items(state.submissions, key = { it.id ?: (it.submittedAt ?: "") }) { sub ->
                        SchoolOSListRow(sub.submittedBy ?: "Submission", sub.submittedAt ?: "", icon = Icons.Default.Description, onClick = { sub.id?.let(vm::openSubmission) })
                    }
                    state.selectedSubmission?.let { sub ->
                        item { SchoolOSSectionHeading("Submission detail", sub.submittedBy ?: sub.id.orEmpty()) }
                        item { SchoolOSPanel { Text(sub.submittedAt.orEmpty(), style = MaterialTheme.typography.bodySmall); sub.answers?.forEach { (k,v) -> SchoolOSKeyValueRow(k, v.toString().removeSurrounding("\"")) } ?: Text("No answers", style = MaterialTheme.typography.bodySmall) } }
                    }
                }
            } else {
                item { Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) { tabs.forEachIndexed { i, t -> FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(t) }) } } }
                when (tab) {
                    0 -> {
                        if (state.available.isEmpty() && !state.loading) item { Text("No forms available to fill.", style = MaterialTheme.typography.bodySmall) }
                        items(state.available, key = { it.id ?: it.title.orEmpty() }) { f -> SchoolOSListRow(f.title ?: "Form", listOfNotNull(f.status?.prettyLabel(), f.description).joinToString(" · "), icon = Icons.Default.EditNote, onClick = { f.id?.let(vm::openForFill) }) }
                    }
                    1 -> {
                        if (state.can("FORM_CREATE")) item { CreateFormBlock(onCreate = vm::createForm, busy = state.busy) }
                        if (state.forms.isEmpty() && !state.loading) item { Text("No forms found.", style = MaterialTheme.typography.bodySmall) }
                        items(state.forms, key = { it.id ?: it.title.orEmpty() }) { f -> SchoolOSListRow(f.title ?: "Form", listOfNotNull(f.status?.prettyLabel(), f.scope?.prettyLabel(), f.updatedAt?.take(10)).joinToString(" · "), icon = Icons.Default.Description, onClick = { f.id?.let(vm::openForm) }) }
                    }
                    2 -> {
                        item { SchoolOSSectionHeading("User registration fields", "${state.customUser.size} fields") }
                        items(state.customUser, key = { it.id ?: it.key ?: it.label.orEmpty() }) { f -> SchoolOSListRow(f.label ?: f.key ?: "Field", listOfNotNull(f.fieldType?.prettyLabel(), if (f.required == true) "Required" else null, if (f.active == false) "Inactive" else "Active").joinToString(" · "), icon = Icons.Default.Tune) }
                        item { SchoolOSSectionHeading("Student onboarding fields", "${state.customStudent.size} fields") }
                        items(state.customStudent, key = { it.id ?: it.key ?: it.label.orEmpty() }) { f -> SchoolOSListRow(f.label ?: f.key ?: "Field", listOfNotNull(f.fieldType?.prettyLabel(), if (f.required == true) "Required" else null, if (f.active == false) "Inactive" else "Active").joinToString(" · "), icon = Icons.Default.Tune) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateFormBlock(onCreate: (String, String, String) -> Unit, busy: Boolean) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf("ORGANIZATION") }
    SchoolOSPanel {
        SchoolOSSectionHeading("Create form", "Draft a new form")
        SchoolOSTextField(title, { title = it }, "Title")
        SchoolOSTextField(description, { description = it }, "Description (optional)")
        SchoolOSChoiceField("Scope", listOf("ORGANIZATION" to "Organization", "BRANCH" to "Branch"), scope, { scope = it })
        SchoolOSButton("Create form", onClick = { onCreate(title, description, scope); title = ""; description = "" }, enabled = !busy && title.isNotBlank(), fullWidth = true)
    }
}

@Composable
private fun AddFieldBlock(onAdd: (String, String, String, Boolean, String) -> Unit, busy: Boolean) {
    var key by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("TEXT") }
    var required by remember { mutableStateOf(false) }
    var placeholder by remember { mutableStateOf("") }
    SchoolOSPanel {
        SchoolOSTextField(key, { key = it }, "Field key")
        SchoolOSTextField(label, { label = it }, "Label")
        SchoolOSChoiceField("Type", listOf("TEXT" to "Text", "TEXTAREA" to "Long text", "NUMBER" to "Number", "DATE" to "Date", "SELECT" to "Select"), type, { type = it })
        SchoolOSSwitchRow("Required", required, { required = it })
        SchoolOSTextField(placeholder, { placeholder = it }, "Placeholder (optional)")
        SchoolOSButton("Add field", onClick = { onAdd(key, label, type, required, placeholder); key = ""; label = ""; placeholder = ""; required = false }, enabled = !busy && key.isNotBlank() && label.isNotBlank(), fullWidth = true)
    }
}
