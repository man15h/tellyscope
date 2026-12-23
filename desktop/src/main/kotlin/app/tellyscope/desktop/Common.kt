// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface),
        content = content,
    )
}

/** The TV's cookie tile: red while it's connected, grey when it isn't. */
@Composable
fun TvCookie(online: Boolean, size: Dp) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(size).background(if (online) c.primaryContainer else c.surfaceContainerHighest, Cookie), contentAlignment = Alignment.Center) {
        Icon(DeviceIcons.Tv, null, Modifier.size(size / 2), tint = if (online) c.onPrimaryContainer else c.outline)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Segments(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(selected == i, { onSelect(i) }, SegmentedButtonDefaults.itemShape(i, labels.size)) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false) {
    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                { onDismiss(); onConfirm() },
                colors = if (destructive) ButtonDefaults.buttonColors(c.error, c.onError) else ButtonDefaults.buttonColors(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text(S("device_cancel")) } },
    )
}
