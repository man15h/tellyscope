// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Peripheral
import app.tellyscope.adb.Stats
import kotlinx.coroutines.delay

data class Health(val ok: Boolean, val text: String)

private const val FULL = 0.9
private const val KB_PER_GB = 1_048_576.0

/** The hero's chip, by the phone app's rules. */
fun health(s: Stats, model: Model): Health {
    val storage = s.storage?.takeIf { it.totalKb > 0 }?.let { it.usedKb.toDouble() / it.totalKb }
    val ram = s.memory?.takeIf { it.totalKb > 0 }?.let { (it.totalKb - it.availableKb).toDouble() / it.totalKb }
    val most = s.processes.filter { it.packageName != null }.groupBy { it.packageName!! }
        .entries.sortedByDescending { e -> e.value.sumOf { it.rssKb } }.take(2).map { model.label(it.key) }
    return when {
        storage != null && storage >= FULL -> Health(false, S("copy_health_storage_full"))
        ram != null && ram >= FULL -> Health(
            false,
            when (most.size) {
                0 -> S("copy_health_memory_full")
                1 -> S("copy_health_memory_full_one", most[0])
                else -> S("copy_health_memory_full_two", most[0], most[1])
            },
        )
        else -> Health(true, S("copy_health_fine"))
    }
}

fun LazyListScope.overview(model: Model, stats: Stats?, onApps: () -> Unit) {
    item { SystemWidget(stats) }
    item { ActionTiles(model, onApps) }
    item { ConnectedDevicesCard(model) }
    item { AndroidCard(model, stats) }
}

@Composable
private fun SystemWidget(s: Stats?) {
    val c = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val used = s?.storage?.let { it.usedKb / KB_PER_GB }
            val total = s?.storage?.let { it.totalKb / KB_PER_GB }?.takeIf { it > 0 }
            if (used != null && total != null) {
                Row {
                    Text(S("device_internal_storage"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    val of = if (total < 10) S("copy_gb_of_small", used, total) else S("copy_gb_of", used, total)
                    Text(S("device_gb_used", of), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
                val free = (total - used).coerceAtLeast(0.0)
                Text(
                    if (free < 10) S("copy_free_gb_small", Math.floor(free * 10) / 10) else S("copy_free_gb", free.toInt()),
                    style = MaterialTheme.typography.titleLarge,
                )
                val full = used / total
                LinearProgressIndicator(
                    progress = { full.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).height(8.dp),
                    color = if (full >= FULL) c.error else c.primary,
                )
            }
            val dash = "\u2014"
            Row {
                Vital(S("device_cpu"), s?.cpuPercent?.let { S("device_percent", it.toInt()) } ?: dash, Modifier.weight(1f))
                val ram = s?.memory?.takeIf { it.totalKb > 0 }?.let { (it.totalKb - it.availableKb) * 100 / it.totalKb }
                Vital(S("device_ram"), ram?.let { S("device_percent", it.toInt()) } ?: dash, Modifier.weight(1f), Alignment.CenterHorizontally)
                Vital(S("device_network"), s?.netBytesPerSec?.let { S("copy_speed", bytes(it)) } ?: dash, Modifier.weight(1f), Alignment.End)
            }
        }
    }
}

@Composable
private fun Vital(label: String, value: String, modifier: Modifier, align: Alignment.Horizontal = Alignment.Start) {
    Column(modifier, horizontalAlignment = align) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}

/** The phone's three big tiles. Cast has no PC side, so the game controller takes its place. */
@Composable
private fun ActionTiles(model: Model, onApps: () -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Icons.Default.Add, S("transfers_install_app"), Modifier.weight(1f).fillMaxHeight()) { pickApps(model) }
        Tile(Broom, S("transfers_debloat"), Modifier.weight(1f).fillMaxHeight(), primary = true, onClick = onApps)
        Tile(RemoteIcons.Gamepad, S("remote_controller"), Modifier.weight(1f).fillMaxHeight()) {
            model.remoteOpen = true
            model.controllerOpen = true
            model.warmUp()
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, modifier: Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = if (primary) c.primary else c.secondaryContainer,
        contentColor = if (primary) c.onPrimary else c.onSecondaryContainer,
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 20.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(28.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun icon(kind: Peripheral.Kind): ImageVector = when (kind) {
    Peripheral.Kind.Remote -> TileIcons.Remote
    Peripheral.Kind.Headphones -> AccessIcons.Headphones
    Peripheral.Kind.Speaker, Peripheral.Kind.Sound -> AccessIcons.Speaker
    Peripheral.Kind.Keyboard -> AccessIcons.Keyboard
    Peripheral.Kind.Mouse -> AccessIcons.Mouse
    Peripheral.Kind.Controller -> AccessIcons.Controller
    Peripheral.Kind.Bluetooth -> AccessIcons.Bluetooth
    Peripheral.Kind.Usb -> AccessIcons.Usb
    Peripheral.Kind.Hdmi -> AccessIcons.Hdmi
    Peripheral.Kind.Camera -> AccessIcons.Camera
}

private const val COLLAPSED_ROWS = 3

@Composable
private fun ConnectedDevicesCard(model: Model) {
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    // Controllers and drives come and go while the page is up.
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            model.refreshPeripherals()
        }
    }
    val list = model.peripherals ?: return
    AppCard(Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text(S("copy_devices_title"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
            if (list.isEmpty()) Text(S("copy_no_devices"), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            for (p in if (open) list else list.take(COLLAPSED_ROWS)) {
                Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(p.kind), null, tint = if (p.live) c.primary else c.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                    Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    val free = p.free?.let { S("copy_peripheral_free", bytes(it)) }
                    val status = if (p.group == Peripheral.Group.Bluetooth) S("copy_peripheral_bluetooth", free ?: p.status.lowercase()) else free ?: p.status
                    Text(status, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            if (list.size > COLLAPSED_ROWS) {
                TextButton({ open = !open }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                    Text(if (open) S("copy_show_less") else S("copy_show_all", list.size))
                }
            }
        }
    }
}

@Composable
private fun AndroidCard(model: Model, s: Stats?) {
    if (s?.androidVersion == null) return
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                s.fireOsVersion?.let { S("tabs_fire_os_version", it) } ?: S("tabs_android_version", s.androidVersion!!),
                style = MaterialTheme.typography.titleMedium,
            )
            s.softwareMonth?.let { Text(S("tabs_updated", it.toString()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            FilledTonalButton(model::openUpdates) { Text(S("tabs_check_updates")) }
        }
    }
}
