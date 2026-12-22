package com.empuci.schoolmgt.feature.branches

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

@Composable fun BranchRoute(onBack: () -> Unit, vm: BranchViewModel = koinViewModel()) {
 val s by vm.state.collectAsStateWithLifecycle()
 Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SchoolOSTopBar("Campuses", leading = { SchoolOSIconAction(onClick = onBack, enabled = !s.busy, description = "Back", icon = Icons.Default.ArrowBack) }, actions = { SchoolOSIconAction(onClick = vm::load, enabled = !s.busy, description = "Refresh campuses", icon = Icons.Default.Refresh) }) }, bottomBar = { SchoolOSStickyActionBar("Add campus", vm::create, enabled = !s.busy) }) { padding ->
  LazyColumn(Modifier.fillMaxSize().padding(padding).padding(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
   item { Text("Manage campus names, addresses and timezones. Your school permissions determine which changes you can make.") }
   if(s.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
   s.error?.let { item { SchoolOSErrorBanner(it) } }; s.notice?.let { item { Text(it) } }
   if(s.rows.isEmpty() && !s.busy && s.error == null) item { Text("No campuses found.") }
   items(s.rows, key = { it.id }) { row -> Card(Modifier.fillMaxWidth(), shape = SchoolOSShape.card, border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) { Column(Modifier.padding(SchoolOSSpace.card)) {
    Text(row.name, style = MaterialTheme.typography.titleMedium); Text(row.address); Text(row.timezone)
    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
     SchoolOSTextButton({ vm.open(row.id) }, enabled = !s.busy) { Text("View / edit") }
     SchoolOSTextButton({ vm.setDefault(row.id) }, enabled = !s.busy) { Text("Set main") }
     SchoolOSTextButton({ vm.archive(row.id) }, enabled = !s.busy) { Text("Archive") }
    }
   } } }
  }
 }
 s.draft?.let { d -> SchoolOSFormContainer(if(d.id == null) "New campus" else "Edit campus", vm::close, vm::save, valid = d.name.isNotBlank(), changed = d != s.original, busy = s.busy, error = s.error) {
  SchoolOSTextField(d.name, { vm.edit(d.copy(name = it)) }, "Campus name")
  SchoolOSTextField(d.address, { vm.edit(d.copy(address = it)) }, "Address")
  SchoolOSTextField(d.timezone, { vm.edit(d.copy(timezone = it)) }, "Timezone (for example Africa/Lagos)")
  Text("Leave timezone blank when creating a campus to use the server default.", style = MaterialTheme.typography.bodySmall)
 } }
}
