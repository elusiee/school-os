package com.empuci.schoolmgt.feature.assets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.communication.BroadcastAttachmentPicker
import com.empuci.schoolmgt.feature.reports.ReportFileActions
import org.koin.compose.viewmodel.koinViewModel

private fun shortDate(iso: String?) = iso?.replace('T', ' ')?.take(16).orEmpty()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AssetLibraryRoute(onBack: () -> Unit, vm: AssetViewModel = koinViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var uploading by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Asset?>(null) }
    var deleting by remember { mutableStateOf<Asset?>(null) }
    var removingLogo by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    BackHandler(enabled = !uploading && selected == null && deleting == null && !removingLogo) { if (!s.busy) onBack() }
    LaunchedEffect(s.completed) { uploading = false; selected = null; deleting = null; removingLogo = false }
    LaunchedEffect(s.notice) { s.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }
    val ready = !s.loading && !s.busy && s.signedIn

    SchoolOSScreen("Files & logo", onBack = { if (!s.busy) onBack() }, subtitle = "Documents, images and your school logo",
        actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = ready, description = "Refresh", icon = Icons.Default.Refresh) },
        floatingAction = { SchoolOSFab("Upload file", Icons.Default.Add, { uploading = true }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen,
            top = SchoolOSSpace.sm, bottom = SchoolOSSize.floatingActionClearance), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (s.loading || s.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            s.error?.let { message -> item { SchoolOSErrorBanner(message) } }
            item { LogoCard(s, ready, onRemove = { removingLogo = true }) }
            s.usage?.let { u -> item {
                SchoolOSCard {
                    Text("Storage", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(SchoolOSSpace.sm))
                    LinearProgressIndicator(progress = { u.fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(SchoolOSSpace.xs))
                    Text("${formatBytes(u.usedBytes)} of ${formatBytes(u.limitBytes)} used", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } }
            item {
                SchoolOSSearchBar(s.search, vm::search, "Search files", onSearch = vm::refresh, enabled = ready)
            }
            item {
                SchoolOSChoiceChips(listOf<Pair<String?, String>>(null to "All") + ASSET_CATEGORIES.map { it.first to it.second }, s.category, vm::filter, enabled = ready)
            }
            if (s.rows.isEmpty() && !s.loading && s.error == null) item {
                SchoolOSEmptyState("No files yet", "Upload documents, images or a school logo to keep them with your school.")
            }
            items(s.rows, key = { it.id }) { a ->
                SchoolOSListRow(a.name, "${assetCategoryLabel(a.category)} · ${formatBytes(a.sizeBytes)} · ${shortDate(a.createdAt)}", onClick = { selected = a; vm.clearFile() },
                    trailing = { if (a.schoolLogo) SchoolOSStatusPill("School logo", SchoolOSStatus.Success) })
            }
            if (s.more) item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::more, enabled = ready) { Text("Load more") } } }
        }
    }

    if (uploading) UploadForm(s, vm) { uploading = false }
    selected?.let { a -> AssetSheet(a, s, vm, onClose = { selected = null; vm.clearFile() }, onDelete = { deleting = a; selected = null }) }
    deleting?.let { a ->
        AlertDialog(onDismissRequest = { if (!s.busy) deleting = null },
            title = { Text("Delete this file?") },
            text = { Text("${a.name} will be removed permanently." + if (a.schoolLogo) " It is currently your school logo, so the logo will be removed too." else "") },
            dismissButton = { SchoolOSTextButton(onClick = { deleting = null }, enabled = !s.busy) { Text("Keep") } },
            confirmButton = { SchoolOSButton(onClick = { vm.delete(a) }, enabled = !s.busy) { Text(if (s.busy) "Deleting…" else "Delete") } })
    }
    if (removingLogo) AlertDialog(onDismissRequest = { if (!s.busy) removingLogo = false },
        title = { Text("Remove the school logo?") },
        text = { Text("The file stays in your library. Documents and the sign-in screen go back to showing no logo.") },
        dismissButton = { SchoolOSTextButton(onClick = { removingLogo = false }, enabled = !s.busy) { Text("Keep") } },
        confirmButton = { SchoolOSButton(onClick = vm::removeLogo, enabled = !s.busy) { Text(if (s.busy) "Removing…" else "Remove logo") } })
}

@Composable
private fun LogoCard(s: AssetState, ready: Boolean, onRemove: () -> Unit) {
    SchoolOSCard {
        Text("School logo", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(SchoolOSSpace.md))
        val image = s.logoImage
        if (image != null) Image(image, "School logo", Modifier.fillMaxWidth().heightIn(max = 120.dp), contentScale = ContentScale.Fit)
        else Text(if (s.logo != null) "${s.logo.name} (preview unavailable for this format)" else "No logo set. Upload an image, open it and choose Use as school logo.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (s.logo != null) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onRemove, enabled = ready) { Text("Remove logo") } }
    }
}

@Composable
private fun AssetSheet(a: Asset, s: AssetState, vm: AssetViewModel, onClose: () -> Unit, onDelete: () -> Unit) {
    SchoolOSSheet(a.name, onClose) {
        SchoolOSInfoCard("File details", listOf("File name" to a.fileName, "Category" to assetCategoryLabel(a.category), "Type" to a.contentType,
            "Size" to formatBytes(a.sizeBytes), "Uploaded by" to a.uploadedBy, "Uploaded" to shortDate(a.createdAt), "School logo" to if (a.schoolLogo) "Yes" else "No"))
        s.error?.let { SchoolOSErrorBanner(it) }
        s.file?.let { f ->
            Text("${f.name} · ${formatBytes(f.bytes.size.toLong())} ready", style = MaterialTheme.typography.bodySmall)
            ReportFileActions(f, !s.busy, {}, vm::fileError, vm::fileSaved)
        }
        SchoolOSCenteredAction {
            if (s.file == null) SchoolOSButton(onClick = { vm.download(a) }, enabled = !s.loading && !s.busy) { Text(if (s.loading) "Downloading…" else "Download / share") }
            if (a.isImage && !a.schoolLogo) SchoolOSOutlinedButton(onClick = { vm.useAsLogo(a) }, enabled = !s.loading && !s.busy) { Text("Use as school logo") }
            SchoolOSOutlinedButton(onClick = onDelete, enabled = !s.loading && !s.busy) { Text("Delete file") }
        }
    }
}

@Composable
private fun UploadForm(s: AssetState, vm: AssetViewModel, onClose: () -> Unit) {
    var picked by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }
    var category by remember { mutableStateOf("DOCUMENT") }
    var name by remember { mutableStateOf("") }
    var pickerBusy by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    SchoolOSFormContainer("Upload a file", onClose, { picked?.let { (file, mime, bytes) -> vm.upload(file, mime, bytes, category, name) } },
        valid = picked != null && !pickerBusy, changed = picked != null || name.isNotBlank(), busy = s.busy, error = localError ?: s.error, saveLabel = "Upload") {
        SchoolOSFormSection("File", description = "Up to 10 MB. Images can later be used as the school logo.") {
            picked?.let { (file, _, bytes) -> Text("$file · ${formatBytes(bytes.size.toLong())}", style = MaterialTheme.typography.bodyMedium) }
            BroadcastAttachmentPicker(!s.busy && !pickerBusy, ASSET_UPLOAD_LIMIT, { file, mime, bytes ->
                val problem = runCatching { safeAssetFileName(file) }.exceptionOrNull()
                if (problem != null) {
                    localError = problem.message
                } else {
                    picked = Triple(file, mime, bytes); localError = null
                    if (name.isBlank()) name = file.substringBeforeLast('.')
                }
            }, { localError = it }, { pickerBusy = it })
        }
        SchoolOSFormSection("Details") {
            SchoolOSDropdownField("Category", assetCategoryLabel(category), ASSET_CATEGORIES, { category = it }, enabled = !s.busy)
            SchoolOSTextField(name, { name = it }, "Display name", enabled = !s.busy, supportingText = "Optional. Shown in the file list.")
        }
    }
}
