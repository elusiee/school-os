package com.empuci.schoolmgt.feature.gradescales

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable fun GradeScaleRoute(onBack: () -> Unit, vm: GradeScaleViewModel = koinViewModel()) {
 val s by vm.state.collectAsStateWithLifecycle()
 var deleting by remember { mutableStateOf<GradeScale?>(null) }
 Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SchoolOSTopBar("Grade scales", leading = { SchoolOSIconAction(onClick = onBack, enabled = !s.busy, description = "Back", icon = Icons.Default.ArrowBack) }, actions = { SchoolOSIconAction(onClick = vm::load, enabled = !s.busy, description = "Reload grade scales", icon = Icons.Default.Refresh) }) }, bottomBar = { SchoolOSStickyActionBar("Add grade scale", vm::create, enabled = !s.busy) }) { padding ->
  LazyColumn(Modifier.fillMaxSize().padding(padding).padding(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
   item { Text("Define the score ranges and labels used for grading. Your school permissions determine which changes you can make.") }
   if(s.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
   s.error?.let { item { SchoolOSErrorBanner(it) } }
   s.notice?.let { item { Text(it) } }
   if(s.rows.isEmpty() && !s.busy && s.error == null) item { Text("No grade scales yet.") }
   items(s.rows, key = { it.id }) { scale ->
    Card(Modifier.fillMaxWidth(), shape = SchoolOSShape.card, border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
     Text(scale.name, style = MaterialTheme.typography.titleMedium)
     Text("${scale.gradeLabel}: ${scale.minScore}–${scale.maxScore}")
     if(scale.remark.isNotBlank()) Text(scale.remark)
     SchoolOSActionGroup { SchoolOSTextButton({ vm.open(scale.id) }, enabled = !s.busy) { Text("View / edit") }; SchoolOSTextButton({ deleting = scale }, enabled = !s.busy) { Text("Delete") } }
    } }
   }
  }
 }
 s.draft?.let { d -> SchoolOSFormContainer(if(d.id == null) "New grade scale" else "Edit grade scale", vm::close, vm::save, valid = d.error() == null, changed = d != s.original, busy = s.busy, error = s.error) {
  SchoolOSTextField(d.name, { vm.edit(d.copy(name = it)) }, "Name")
  SchoolOSTextField(d.gradeLabel, { vm.edit(d.copy(gradeLabel = it)) }, "Grade label")
  SchoolOSTextField(d.minScore, { vm.edit(d.copy(minScore = it)) }, "Minimum score")
  SchoolOSTextField(d.maxScore, { vm.edit(d.copy(maxScore = it)) }, "Maximum score")
  SchoolOSTextField(d.remark, { vm.edit(d.copy(remark = it)) }, "Remark (optional)")
  d.error()?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
 } }
 deleting?.let { scale -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete ${scale.name}?") }, text = { Text("This removes the saved grade scale. The server may reject deletion if it is in use.") }, dismissButton = { SchoolOSTextButton({ deleting = null }) { Text("Cancel") } }, confirmButton = { SchoolOSButton({ deleting = null; vm.delete(scale.id) }, enabled = !s.busy) { Text("Delete") } }) }
}
