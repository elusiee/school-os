@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.assessment.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate
import com.empuci.schoolmgt.feature.assessment.data.SUBJECT_WORKBOOK_LIMIT
import kotlinx.cinterop.*
import platform.Foundation.*
import platform.UIKit.*
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlinx.coroutines.*

private fun topController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}

private class SubjectPickerDelegate(
    val picked: (String, ByteArray) -> Unit,
    val failed: (String) -> Unit,
    val scope: CoroutineScope,
    val finished: () -> Unit
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) { finished(); return }
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val access = url.startAccessingSecurityScopedResource()
                    try {
                        val name = url.lastPathComponent.orEmpty()
                        require(name.endsWith(".xlsx", true)) { "Choose an .xlsx file. Older .xls files are not supported." }
                        val handle = NSFileHandle.fileHandleForReadingAtPath(url.path ?: error("Cannot open file"))
                            ?: error("Cannot read the selected spreadsheet.")
                        val data = try { handle.readDataOfLength((SUBJECT_WORKBOOK_LIMIT + 1).toULong()) }
                            finally { handle.closeFile() }
                        require(data.length > 0uL) { "The selected file is empty." }
                        require(data.length <= SUBJECT_WORKBOOK_LIMIT.toULong()) { "That file is too large. Maximum size is 10 MB." }
                        val bytes = ByteArray(data.length.toInt())
                        bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
                        name to bytes
                    } finally { if (access) url.stopAccessingSecurityScopedResource() }
                }
                picked(result.first, result.second)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e.message ?: "Cannot read the selected spreadsheet.") } finally { finished() }
        }
    }
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) { finished() }
}

@Composable
internal actual fun SubjectExcelPlatformFiles(enabled: Boolean, template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit, onError: (String) -> Unit) {
    val picked by rememberUpdatedState(onFilePicked)
    val failed by rememberUpdatedState(onError)
    val scope = rememberCoroutineScope()
    // UIKit holds the delegate weakly; retain it until file reading finishes.
    var delegate by remember { mutableStateOf<SubjectPickerDelegate?>(null) }
    var working by remember { mutableStateOf(false) }
    if (template != null) SchoolOSOutlinedButton(enabled = enabled && !working, onClick = {
        val presenter = topController()
        if (presenter == null) { failed("Cannot open the share sheet."); return@SchoolOSOutlinedButton }
        working = true
        scope.launch {
            try {
                val url = withContext(Dispatchers.Default) {
                    val folder = NSTemporaryDirectory() + "subject-grading-" + NSUUID().UUIDString
                    NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
                    val file = folder + "/subject_grading_template.xlsx"
                    val data = template.bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = template.bytes.size.toULong()) }
                    check(data.writeToFile(file, true)) { "Cannot save the subject template." }
                    NSURL.fileURLWithPath(file)
                }
                val share = UIActivityViewController(activityItems = listOf(url), applicationActivities = null)
                share.popoverPresentationController?.let { popover ->
                    popover.sourceView = presenter.view
                    popover.sourceRect = presenter.view.bounds
                }
                share.completionWithItemsHandler = { _, _, _, _ ->
                    NSFileManager.defaultManager.removeItemAtPath(url.URLByDeletingLastPathComponent?.path.orEmpty(), null)
                }
                presenter.presentViewController(share, true, null)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e.message ?: "Cannot share the template.") } finally { working = false }
        }
    }) { Text("Share subject template") }
    SchoolOSOutlinedButton(enabled = enabled && !working, onClick = {
        val presenter = topController()
        if (presenter == null) { failed("Cannot open the file picker."); return@SchoolOSOutlinedButton }
        working = true
        val retained = SubjectPickerDelegate({ name, bytes -> picked(name, bytes) }, { failed(it) }, scope,
            { working = false; delegate = null })
        delegate = retained
        val picker = UIDocumentPickerViewController(documentTypes = listOf("org.openxmlformats.spreadsheetml.sheet"),
            inMode = UIDocumentPickerMode.UIDocumentPickerModeImport)
        picker.delegate = retained
        picker.allowsMultipleSelection = false
        presenter.presentViewController(picker, true, null)
    }) { Text("Choose completed .xlsx file") }
}
