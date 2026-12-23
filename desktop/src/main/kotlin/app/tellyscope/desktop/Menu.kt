// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

const val REPO = "https://github.com/man15h/tellyscope"

fun copyToClipboard(text: String) {
    runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null) }
}

fun openLink(url: String) {
    runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
}

fun shareTellyscope(model: Model) {
    copyToClipboard(REPO)
    model.say(S.own("Link copied", "Enlace copiado"))
}

/** ⋮ and its bottom sheet: the TV on top, its items, the app-wide ones, and Reset and Forget on their own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvMenu(model: Model, name: String, maker: String?, status: String, online: Boolean) {
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme

    IconButton({ open = true }) { Icon(Icons.Default.MoreVert, S("tabs_more_options")) }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        fun pick(then: () -> Unit) {
            open = false
            then()
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(Modifier.padding(start = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TvCookie(online, 48.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(maker, status).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            SheetGroup(
                { MenuRow(Icons.Default.Edit, S("tabs_rename")) { pick { renaming = true } } },
                { MenuRow(Icons.Default.Refresh, S("copy_history")) { pick { model.page = Page.History } } },
                { MenuRow(AccessIcons.Shield, S("copy_who_has_access")) { pick { model.page = Page.Access } } },
                { MenuRow(Icons.AutoMirrored.Filled.List, S("copy_advanced_monitor")) { pick { model.page = Page.Advanced } } },
            )
            Text("Tellyscope", Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = c.primary)
            SheetGroup(
                { MenuRow(Icons.Default.Settings, S("tabs_settings")) { pick { model.page = Page.Settings } } },
                { MenuRow(Icons.Default.Share, S("copy_share")) { pick { shareTellyscope(model) } } },
                { MenuRow(Icons.Default.Info, S("tabs_about")) { pick { about = true } } },
            )
            Spacer(Modifier.height(16.dp))
            SheetGroup(
                { MenuRow(AccessIcons.LockReset, S("copy_reset_tv"), S("copy_reset_keeps")) { pick { model.page = Page.Reset } } },
                { MenuRow(Icons.Default.Delete, S("tabs_forget"), tint = c.error) { pick { forgetting = true } } },
            )
        }
    }
    if (renaming) {
        var text by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(S("device_rename_title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(S("device_rename_text"))
                    OutlinedTextField(text, { text = it.take(40) }, singleLine = true)
                }
            },
            confirmButton = { Button({ renaming = false; model.rename(text) }) { Text(S("device_save")) } },
            dismissButton = { TextButton({ renaming = false }) { Text(S("device_cancel")) } },
        )
    }
    if (forgetting) ConfirmDialog(
        S("device_forget_title", name),
        S("device_forget_text"),
        S("device_forget"),
        onConfirm = model::forget,
        onDismiss = { forgetting = false },
        destructive = true,
    )
    if (about) AboutDialog { about = false }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S("lists_about_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S("lists_about_version", APP_VERSION) + " · Windows", style = MaterialTheme.typography.titleSmall)
                TextButton({ openLink(REPO) }) { Text("GitHub") }
                Text(S("lists_about_licence"), style = MaterialTheme.typography.bodyMedium)
                Text("Kadb · Compose Multiplatform · Conscrypt · Material Icons", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(S("lists_about_close")) } },
    )
}

/** One group of the sheet: rows 2 dp apart, rounded at the group's ends. */
@Composable
fun SheetGroup(vararg rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row ->
            val top = if (i == 0) 16.dp else 4.dp
            val bottom = if (i == rows.lastIndex) 16.dp else 4.dp
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(top, top, bottom, bottom)) { row() }
        }
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, sub: String? = null, tint: Color? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint ?: c.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = tint ?: c.onSurface)
            sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
        }
    }
}
