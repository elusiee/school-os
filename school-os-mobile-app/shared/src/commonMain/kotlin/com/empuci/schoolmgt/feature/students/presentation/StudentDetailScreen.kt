package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.students.data.model.StudentDto

private fun pretty(value: String?): String? = value?.lowercase()?.replaceFirstChar { it.uppercase() }

/** Shows the directory snapshot while the authorized detail request refreshes it. */
@Composable
fun StudentDetailScreen(
    student: StudentDto,
    onBack: () -> Unit,
    onEdit: (() -> Unit)? = null,
    loading: Boolean = false, error: String? = null, onRefresh: () -> Unit = {},
    onMovement: (() -> Unit)? = null
) {
    SchoolOSScreen("Student profile", onBack, subtitle = student.admissionNumber?.let { "Admission $it" },
        actions = { if (onEdit != null) SchoolOSIconAction(onClick = onEdit, description = "Edit profile", icon = Icons.Filled.Edit) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)
        ) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { SchoolOSErrorBanner(it) }
            SchoolOSProfileHeader(student.displayName, subtitle = student.admissionNumber?.let { "Admission $it" },
                tags = listOfNotNull(pretty(student.enrollmentStatus), pretty(student.gender)))
            if (onMovement != null || onEdit != null) SchoolOSActionRow {
                if (onMovement != null) SchoolOSOutlinedButton(onClick = onMovement, modifier = Modifier.weight(1f)) { Text("Enrollment history") }
                if (onEdit != null) SchoolOSButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit profile") }
            }
            SchoolOSInfoCard("Personal details", listOf(
                "First name" to student.firstName, "Other names" to student.otherNames, "Last name" to student.lastName,
                "Gender" to pretty(student.gender), "Date of birth" to student.dateOfBirth))
            SchoolOSInfoCard("Enrollment", listOf(
                "Admission number" to student.admissionNumber, "Status" to pretty(student.enrollmentStatus),
                "Admission date" to student.admissionDate))
            SchoolOSCenteredAction { SchoolOSTextButton(onRefresh, enabled = !loading) { Text("Refresh profile") } }
            Text("Profile changes are checked by the server against the selected campus and your permissions.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
