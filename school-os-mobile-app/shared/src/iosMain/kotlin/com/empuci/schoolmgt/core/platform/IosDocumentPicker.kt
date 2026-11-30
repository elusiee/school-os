@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.core.platform

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

private val spreadsheetTypes = listOf(
    "com.microsoft.excel.xls",
    "org.openxmlformats.spreadsheetml.sheet",
    "org.openxmlformats.spreadsheetml.sheet.macroenabled",
    "public.comma-separated-values-text"
)

/** iOS document picker for bulk enrollment/grade spreadsheets. */
internal object IosDocumentPicker {

    fun pick(onPicked: (String, ByteArray) -> Unit, onError: (String) -> Unit) {
        val controller = UIDocumentPickerViewController(documentTypes = spreadsheetTypes, inMode = UIDocumentPickerMode.values()[0])
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                if (url == null) {
                    onError("No file was selected")
                    return
                }
                url.startAccessingSecurityScopedResource()
                val data: NSData? = NSFileManager.defaultManager.contentsAtPath(url.path ?: "")
                if (data == null) {
                    onError("Could not read the selected file")
                    return
                }
                onPicked(url.lastPathComponent ?: "import.xlsx", data.toByteArrayCompat())
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = Unit
        }
        controller.delegate = delegate
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (root == null) {
            onError("The app is not ready to open files. Try again.")
            return
        }
        root.presentViewController(controller, animated = true, completion = null)
    }

}

private fun NSData.toByteArrayCompat(): ByteArray {
    val size = length.toInt()
    val result = ByteArray(size)
    result.usePinned { pinned -> platform.posix.memcpy(pinned.addressOf(0), bytes, length) }
    return result
}
