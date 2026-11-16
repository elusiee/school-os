package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.empuci.schoolmgt.core.ui.theme.*

/** The display is readable; callbacks retain the existing timezone-free ISO calendar date. */
@Composable
fun SchoolOSDateField(value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val active = enabled && !LocalSchoolOSFormBusy.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Surface(Modifier.fillMaxWidth().heightIn(min = SchoolOSSize.touch)
            .clickable(enabled = active, role = Role.Button, onClickLabel = "Choose $label") { focus.clearFocus(); keyboard?.hide(); open = true },
            shape = SchoolOSShape.control, color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline)) {
            Row(Modifier.padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Text(if (value.isBlank()) "Choose date" else SchoolOSCalendar.friendly(value),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = if (active && value.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.Default.CalendarMonth, null, Modifier.size(SchoolOSSize.icon), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (open) SchoolOSDatePickerDialog(value, label, { open = false }) {
        open = false
        if (active) onValueChange(it)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSDatePickerDialog(value: String, title: String, onDismiss: () -> Unit,
    yearRange: IntRange = 1..9999, onChoose: (String) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = SchoolOSCalendar.epochMillis(value), yearRange = yearRange)
    DatePickerDialog(onDismissRequest = onDismiss, shape = SchoolOSShape.card,
        colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        confirmButton = { SchoolOSTextButton(onClick = {
            state.selectedDateMillis?.let { onChoose(SchoolOSCalendar.isoFromEpochMillis(it)) }
        }, enabled = state.selectedDateMillis != null) { Text("Use date") } },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } }) {
        DatePicker(state = state, showModeToggle = false,
            colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            title = { Text(title, Modifier.padding(start = SchoolOSSpace.xl, top = SchoolOSSpace.lg),
                style = MaterialTheme.typography.titleSmall) })
    }
}
