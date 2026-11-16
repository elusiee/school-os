package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.backhandler.BackHandler
import com.empuci.schoolmgt.core.ui.theme.*

/** One window breakpoint shared by form surfaces and footers. */
@Composable
internal fun schoolOSCompact(): Boolean = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.width.toDp() < SchoolOSSize.compactBreakpoint
}

@Composable
fun SchoolOSStickyActionBar(
    label: String, onSave: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, busy: Boolean = false,
    onCancel: (() -> Unit)? = null, cancelLabel: String = "Cancel"
) {
    val full = schoolOSCompact()
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant)) {
        CompositionLocalProvider(LocalSchoolOSFullWidthAction provides true, LocalSchoolOSFooterPrimary provides true, LocalSchoolOSStretch provides true) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SchoolOSSpace.screen,
                vertical = SchoolOSSpace.sm), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                if (onCancel != null) SchoolOSOutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), enabled = !busy) { Text(cancelLabel) }
                SchoolOSButton(onClick = onSave, modifier = Modifier.weight(if (onCancel != null) 1.6f else 1f), enabled = enabled && !busy, fullWidth = full) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = SchoolOSSize.progressStroke)
                        Spacer(Modifier.width(SchoolOSSpace.sm))
                    }
                    Text(if (busy) "Saving…" else label)
                }
            }
        }
    }
}

/** UI-only draft ownership. Saving never closes this surface; its caller observes existing success state. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SchoolOSFormContainer(
    title: String, onDismissRequest: () -> Unit, onSave: () -> Unit,
    valid: Boolean, changed: Boolean, busy: Boolean = false, error: String? = null,
    saveLabel: String = "Save", content: @Composable ColumnScope.() -> Unit
) {
    SchoolOSNavigationDraftGuard(changed, busy)
    var discard by rememberSaveable { mutableStateOf(false) }
    val compact = schoolOSCompact()
    val maxHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * SchoolOSSize.formHeightFraction
    fun requestDismiss() { if (!busy) { if (changed) discard = true else onDismissRequest() } }
    val latestBusy by rememberUpdatedState(busy)
    val latestChanged by rememberUpdatedState(changed)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { target ->
        if (target == SheetValue.Hidden && (latestBusy || latestChanged)) {
            if (!latestBusy) discard = true
            false
        } else true
    })
    val body: @Composable () -> Unit = {
        SchoolOSFormSurface(title, ::requestDismiss, onSave, valid, changed, busy, error, saveLabel, maxHeight, content = content)
        BackHandler { requestDismiss() }
    }
    if (compact) ModalBottomSheet(onDismissRequest = ::requestDismiss, sheetState = sheet,
        shape = SchoolOSShape.sheet, containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = SchoolOSSpace.none, dragHandle = null) { body() }
    else Dialog(onDismissRequest = ::requestDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = SchoolOSSize.formMax).fillMaxWidth().padding(SchoolOSSpace.lg),
            shape = SchoolOSShape.card, color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline)) { body() }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false },
        title = { Text("Discard changes?") }, text = { Text("Your unsaved changes will be lost.") },
        confirmButton = { SchoolOSTextButton(onClick = { discard = false; onDismissRequest() }) { Text("Discard") } },
        dismissButton = { SchoolOSTextButton(onClick = { discard = false }) { Text("Keep editing") } })
}

/** Shared production form surface, also usable in headless layout previews. */
@Composable
internal fun SchoolOSFormSurface(title: String, onDismissRequest: () -> Unit, onSave: () -> Unit,
    valid: Boolean, changed: Boolean, busy: Boolean, error: String?, saveLabel: String,
    maxHeight: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
        Column(modifier.fillMaxWidth().heightIn(max = maxHeight).imePadding()) {
            if (schoolOSCompact()) Box(Modifier.fillMaxWidth().padding(top = SchoolOSSpace.md, bottom = SchoolOSSpace.xs), contentAlignment = Alignment.Center) {
                Box(Modifier.width(SchoolOSSpace.xl + SchoolOSSpace.md).height(SchoolOSSpace.xs).background(MaterialTheme.colorScheme.outline, SchoolOSShape.pill))
            }
            Row(Modifier.fillMaxWidth().padding(start = SchoolOSSpace.screen, end = SchoolOSSpace.xs),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                SchoolOSIconAction(onClick = onDismissRequest, enabled = !busy, description = "Close form", icon = Icons.Default.Close)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (!error.isNullOrBlank()) SchoolOSErrorBanner(error,
                Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
                CompositionLocalProvider(LocalSchoolOSFormBusy provides busy) { content() }
            }
            SchoolOSStickyActionBar(saveLabel, onSave, enabled = valid && changed, busy = busy, onCancel = onDismissRequest)
        }
}

@Composable
fun SchoolOSErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.control,
        color = LocalSchoolOSStatus.current.error) {
        Row(Modifier.padding(SchoolOSSpace.md), verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Icon(Icons.Default.ErrorOutline, null, Modifier.size(SchoolOSSize.icon),
                tint = LocalSchoolOSStatus.current.onError)
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = LocalSchoolOSStatus.current.onError)
        }
    }
}

@Composable
fun SchoolOSFilterBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm),
            verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun SchoolOSCollapsibleSection(title: String, summary: String, modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().heightIn(min = SchoolOSSize.touch)
                .clickable { expanded = !expanded }.padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.md),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (!expanded) Text(summary, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (expanded) "Collapse $title" else "Expand $title", Modifier.size(SchoolOSSize.icon),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (expanded) Column(Modifier.fillMaxWidth().padding(start = SchoolOSSpace.lg, end = SchoolOSSpace.lg, bottom = SchoolOSSpace.lg),
                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md), content = content)
        }
    }
}

@Composable
fun SchoolOSKeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = SchoolOSSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
