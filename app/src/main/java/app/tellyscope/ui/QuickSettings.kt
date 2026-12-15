// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tellyscope.R
import app.tellyscope.data.Device

/**
 * The TV icon's quick settings on Overview, dropped down under it like Android's own: Bluetooth and
 * Turn off, each a round toggle that's filled while on. One the TV can't do is greyed, with no note.
 */
@Composable
internal fun TvQuickSettings(state: UiState, device: Device, actions: DeviceActions, expanded: Boolean, onDismiss: () -> Unit) {
    val bluetooth = state.bluetooth[device.id]
    val off = device.id in state.screenOff
    // As in the Remote: Android 14 moved the call that turns the picture off out of the shell's reach.
    val canTurnOff = (device.android?.substringBefore('.')?.toIntOrNull() ?: 0) < 14 || off
    DropdownMenu(expanded, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            QuickToggle(AccessIcons.Bluetooth, stringResource(R.string.quick_bluetooth), on = bluetooth == true, enabled = bluetooth != null) {
                actions.bluetooth(bluetooth != true)
            }
            QuickToggle(RemoteIcons.TvOff, stringResource(if (off) R.string.quick_turn_on else R.string.quick_turn_off), on = off, enabled = canTurnOff) {
                actions.screenOff(!off)
            }
        }
    }
}

@Composable
private fun QuickToggle(icon: ImageVector, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = when {
                !enabled -> c.onSurface.copy(alpha = 0.12f)
                on -> c.primary
                else -> c.surfaceContainerHighest
            },
            contentColor = when {
                !enabled -> c.onSurface.copy(alpha = 0.38f)
                on -> c.onPrimary
                else -> c.onSurfaceVariant
            },
            modifier = Modifier.size(56.dp),
        ) {
            Icon(icon, contentDescription = null, Modifier.padding(16.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            color = if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.38f),
        )
    }
}
