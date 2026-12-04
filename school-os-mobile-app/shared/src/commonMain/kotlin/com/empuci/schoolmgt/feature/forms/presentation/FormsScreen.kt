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
                    OutlinedTextField(value, { vm.setAnswer(key, it) }, label = { Text((field.label ?: key) + if (field.required == true) " *" else "") }, modifier = Modifier.fillMaxWidth(), singleLine = field.fieldType != "TEXTAREA", supportingText = { field.placeholder?.let { Text(it) } })
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                        if (state.can("FORM_SUBMIT")) SchoolOSButton(onClick = vm::submit, enabled = !state.busy) { Text("Submit") }
                        if (state.can("FORM_PUBLISH") && selected.status == "DRAFT") SchoolOSOutlinedButton(onClick = vm::publish, enabled = !state.busy) { Text("Publish") }
                        if (state.can("FORM_PUBLISH") && selected.status == "PUBLISHED") SchoolOSOutlinedButton(onClick = vm::closeForm, enabled = !state.busy) { Text("Close") }
                    }
                }
                if (state.submissions.isNotEmpty()) {
                    item { SchoolOSSectionHeading("Submissions", "${state.submissions.size} responses") }
                    items(state.submissions, key = { it.id ?: (it.submittedAt ?: "") }) { sub ->
                        SchoolOSListRow(sub.submittedBy ?: "Submission", sub.submittedAt ?: "", icon = Icons.Default.Description)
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
