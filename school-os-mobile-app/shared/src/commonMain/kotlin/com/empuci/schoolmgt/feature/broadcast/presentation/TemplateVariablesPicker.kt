package com.empuci.schoolmgt.feature.broadcast.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TemplateVariablesPicker(enabled: Boolean, onInsert: (String, Set<String>) -> Unit, vm: TemplateVariablesViewModel = koinViewModel()) {
 var open by remember { mutableStateOf(false) }
 val s by vm.state.collectAsStateWithLifecycle()
 if(!s.allowed){s.error?.let{SchoolOSErrorBanner(it)};return}
 SchoolOSCenteredAction { SchoolOSOutlinedButton({ open = true; vm.load() }, enabled = enabled) { Text("Insert template variable") } }
 if(open) SchoolOSSheet("Template variables", { open = false }) {
  Text("Choose a field supplied by your server. It is added at the end of the selected message. Recipient values are resolved by the backend, not by the preview.", style = MaterialTheme.typography.bodySmall)
  if(s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
  s.error?.let { SchoolOSErrorBanner(it); SchoolOSOutlinedButton(vm::load, enabled = !s.loading) { Text("Retry") } }
  s.catalog?.let { catalog ->
   if(catalog.fields.isEmpty()) Text("Your server returned no template variables.")
   LazyColumn(Modifier.fillMaxWidth().heightIn(max = SchoolOSSize.pickerListMax), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
    items(catalog.fields, key = { it.name }) { field ->
     SchoolOSListRow(field.label, (if(field.recipient) "Recipient · " else "School · ") + field.description + if(field.example.isBlank()) "" else "\nExample: ${field.example}", onClick = if(enabled) {{ onInsert(field.name, catalog.fields.map { it.name }.toSet()); open = false }} else null)
    }
   }
   Text(if(catalog.customVariablesSupported) "The server advertises custom variable support. Custom fields can be created in the broadcast composer." else "The server does not advertise custom variables. Custom fields may be rejected by this server.", style = MaterialTheme.typography.bodySmall)
  }
 }
}
