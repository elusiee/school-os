package com.empuci.schoolmgt.feature.attendance.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.feature.attendance.data.AttendanceSectionDto
import com.empuci.schoolmgt.feature.attendance.data.nowAttendanceMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttendanceChooseDate(currentDate: String, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    SchoolOSDatePickerDialog(currentDate, "Attendance date", onDismiss, yearRange = 1900..2100, onChoose = onChoose)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttendanceSectionPicker(
    sections: List<AttendanceSectionDto>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val displayed = remember(sections, search) {
        sections.filter { it.label.contains(search.trim(), ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Choose a class section", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
            Text("Only sections available in your selected campus appear here.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            SchoolOSTextField(search, { search = it }, "Find a class", singleLine = true, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp),
                contentPadding = PaddingValues(bottom = 26.dp)) {
                if (displayed.isEmpty()) item {
                    Text("No matching sections", Modifier.padding(16.dp), color = AttendancePalette.muted)
                }
                items(displayed, key = { it.id ?: it.label }) { section ->
                    val id = section.id
                    SchoolOSTextButton(onClick = { if (id != null) onChoose(id) }, enabled = id != null, modifier = Modifier) {
                        Text(if (section.id == selectedId) "✓  ${section.label}" else section.label, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge)
                    }
                    HorizontalDivider(color = AttendancePalette.outline)
                }
            }
        }
    }
}

@Composable
internal fun AttendanceConfirm(
    title: String, body: String, action: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit
) {
    AlertDialog(onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, color = AttendancePalette.navy, fontWeight = FontWeight.Bold) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            SchoolOSTextButton(onClick = onConfirm) { Text(action) }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
