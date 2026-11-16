package com.empuci.schoolmgt.feature.assessment.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.feature.assessment.data.AssessmentRule

/** Setup editing uses the complete subject form. Lock/unlock remains per assessment here. */
@Composable
internal fun AssessmentConfigControls(vm: AssessmentViewModel, permissions: Set<String>, rule: AssessmentRule,
    busy: Boolean, termActive: Boolean) {
    if (rule.subjectId == null) return
    var confirm by remember(rule.id, rule.locked) { mutableStateOf(false) }
    val permission = if (rule.locked) "ASSESSMENT_CONFIG_UNLOCK" else "ASSESSMENT_CONFIG_LOCK"
    if (permission !in permissions) return
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(if (rule.locked) "Unlock assessment?" else "Lock assessment?") },
        text = { Text(if (rule.locked) "Unlocking permits definition changes and pauses score entry until it is locked again."
            else "Lock ${rule.name} (${rule.weight}%). Locked definitions cannot be edited. Only users with ASSESSMENT_CONFIG_UNLOCK permission can reopen them.") },
        confirmButton = { SchoolOSTextButton(onClick = { confirm = false; vm.setAssessmentLocked(rule, !rule.locked) }, enabled = !busy) { Text(if (rule.locked) "Unlock" else "Lock") } },
        dismissButton = { SchoolOSTextButton(onClick = { confirm = false }) { Text("Cancel") } })
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SchoolOSIconAction(onClick = { confirm = true }, enabled = !busy && (!rule.locked || termActive), description = if (rule.locked) "Unlock" else "Lock assessment", icon = if (rule.locked) Icons.Filled.LockOpen else Icons.Filled.Lock)
    }
}
