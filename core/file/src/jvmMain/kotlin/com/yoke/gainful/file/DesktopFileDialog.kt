package com.yoke.gainful.file

import java.awt.Dialog
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File

internal val CSV_EXTENSIONS = setOf("csv")

// Save dialogs accept an extensionless name; the writer appends .csv.
internal val CSV_SAVE_EXTENSIONS = CSV_EXTENSIONS + ""
internal val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

internal fun createFileDialog(
    title: String,
    mode: Int,
): FileDialog {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
    return when (owner) {
        is Frame -> FileDialog(owner, title, mode)
        is Dialog -> FileDialog(owner, title, mode)
        else -> FileDialog(null as Frame?, title, mode)
    }
}

internal fun FileDialog.setExtensionFilter(extensions: Set<String>) {
    setFilenameFilter { _, name -> name.hasExtension(extensions) }
}

internal fun FileDialog.selectedFile(): File? =
    files?.firstOrNull() ?: file?.let { File(directory, it) }

internal fun String.hasExtension(extensions: Set<String>): Boolean =
    substringAfterLast('.', "").lowercase() in extensions

internal fun csvFileName(fileName: String): String =
    if (fileName.endsWith(".csv", ignoreCase = true)) fileName else "$fileName.csv"
