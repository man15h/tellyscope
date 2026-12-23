// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** The native Windows open dialog; empty when cancelled. */
fun chooseFiles(title: String): List<File> {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply { isMultipleMode = true }
    dialog.isVisible = true
    return dialog.files.toList()
}

/** The native save dialog, which asks before replacing a file; null when cancelled. */
fun chooseSave(name: String): File? {
    val dialog = FileDialog(null as Frame?, "Guardar como", FileDialog.SAVE).apply { file = name }
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}
