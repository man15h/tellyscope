// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.ApkBundle
import app.tellyscope.adb.TvFile
import app.tellyscope.adb.TvFolder

class FilesUiState {
    var picked by mutableStateOf<TvFile?>(null)
    var deleting by mutableStateOf<TvFile?>(null)
}

private fun folderName(f: TvFolder) = S("copy_folder_" + f.name.lowercase())

private val MEDIA = mapOf(
    "mp4" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "avi" to "video/x-msvideo", "mov" to "video/quicktime",
    "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "flac" to "audio/flac", "wav" to "audio/wav", "ogg" to "audio/ogg",
    "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif", "webp" to "image/webp",
)

private fun mime(name: String) = MEDIA[name.substringAfterLast('.', "").lowercase()]

fun LazyListScope.filesList(model: Model, ui: FilesUiState) {
    stickyHeader(key = "folders") {
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(vertical = 8.dp)) {
            Segments(TvFolder.entries.map(::folderName), model.folder.ordinal, Modifier.fillMaxWidth()) { model.select(TvFolder.entries[it]) }
        }
    }
    val files = model.files
    when {
        files == null -> item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        files.isEmpty() -> item {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (model.folder == TvFolder.MOVIES) TileIcons.Movie else TabIcons.Folder, null, Modifier.size(48.dp))
                Text(S("tabs_folder_empty", folderName(model.folder)), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(S("tabs_folder_empty_line"), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        else -> {
            items(files, key = { it.name }) { f ->
                Column(Modifier.fillMaxWidth().clickable { ui.picked = f }.padding(vertical = 8.dp)) {
                    Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    Text("${bytes(f.size)} · ${ago(f.modifiedMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Text(S("transfers_tap_to_save"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** A tapped file's sheet, and the question before a delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesDialogs(model: Model, ui: FilesUiState) {
    ui.picked?.let { f ->
        ModalBottomSheet(onDismissRequest = { ui.picked = null }) {
            Column(Modifier.padding(bottom = 16.dp)) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(f.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
                    Text(bytes(f.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                mime(f.name)?.let { type -> SheetItem(Icons.Default.PlayArrow, S("copy_open_on_tv")) { ui.picked = null; model.openOnTv(f, type) } }
                if (ApkBundle.isAppName(f.name)) SheetItem(Icons.Default.Add, S("transfers_install_on_tv")) { ui.picked = null; model.installFromTv(f) }
                SheetItem(TileIcons.Upload, S("transfers_save")) {
                    ui.picked = null
                    chooseSave(f.name)?.let { model.save(f, it) }
                }
                SheetItem(Icons.Default.Delete, S("transfers_delete"), MaterialTheme.colorScheme.error) { ui.picked = null; ui.deleting = f }
            }
        }
    }
    ui.deleting?.let { f ->
        ConfirmDialog(
            S("transfers_delete_title", f.name),
            S("transfers_delete_text", folderName(model.folder)),
            S("transfers_delete_button"),
            onConfirm = { model.delete(f) },
            onDismiss = { ui.deleting = null },
            destructive = true,
        )
    }
}

@Composable
private fun SheetItem(icon: ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    val base = ListItemDefaults.colors(containerColor = Color.Transparent)
    ListItem(
        headlineContent = { Text(label, color = tint ?: MaterialTheme.colorScheme.onSurface) },
        leadingContent = { Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
        colors = base,
    )
}
