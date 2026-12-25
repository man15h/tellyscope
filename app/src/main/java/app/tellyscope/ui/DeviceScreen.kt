// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tellyscope.R
import app.tellyscope.adb.StatsProfile
import app.tellyscope.adb.TvFile
import app.tellyscope.adb.TvFolder
import app.tellyscope.data.Action
import app.tellyscope.data.AppInfo
import app.tellyscope.data.AppNames
import app.tellyscope.data.Device
import app.tellyscope.data.DeviceState
import app.tellyscope.data.HistoryEntry
import app.tellyscope.data.Proc
import app.tellyscope.data.RestoreSummary
import app.tellyscope.data.Snapshot
import app.tellyscope.data.resolve
import app.tellyscope.ui.theme.SmallNumber
import androidx.compose.material.icons.filled.Refresh

data class DeviceActions(
    val select: (String) -> Unit = {},
    val addDevice: () -> Unit = {},
    /** Opens the selected TV's Shell directly. */
    val shell: () -> Unit = {},
    val settings: () -> Unit = {},
    val query: (String) -> Unit = {},
    val propose: (String, Action) -> Unit = { _, _ -> },
    /** Open in an app's row: runs at once, with no step to confirm. */
    val open: (String) -> Unit = {},
    val confirm: () -> Unit = {},
    /** The confirmed switch to a launcher with an accessibility service, with the service or without it. */
    val confirmHome: (service: Boolean) -> Unit = {},
    val cancel: () -> Unit = {},
    /** Turns on the accessibility service of the launcher on Home, after a switch left it off. */
    val homeServiceOn: (String) -> Unit = {},
    /** Got it on the TV page's card about that service being off. */
    val dismissServiceNote: (String) -> Unit = {},
    /** Opens Install a home screen, from the Apps tab's card or Tweaks. */
    val installLauncher: () -> Unit = {},
    /** Not now on the Apps tab's card about a better home screen. */
    val hideLauncherCard: () -> Unit = {},
    /** Don't show again on the Debloat gate: Debloat goes straight to Apps from then on. */
    val debloatGateOff: () -> Unit = {},
    val undo: (HistoryEntry) -> Unit = {},
    val reconnect: () -> Unit = {},
    /** A saved TV that asks to pair again: its code as typed, then Pair. */
    val pairCode: (String) -> Unit = {},
    val pair: () -> Unit = {},
    /** Opens the system Wi-Fi panel: Reconnect does this while the phone is off Wi-Fi. */
    val openWifi: () -> Unit = {},
    val forget: (String) -> Unit = {},
    val rename: (String, String?) -> Unit = { _, _ -> },
    val restoreAll: () -> Unit = {},
    /** Opens the system picker for an APK, split APKs or a bundle. */
    val pickApp: () -> Unit = {},
    val allowDowngrade: (Boolean) -> Unit = {},
    val install: () -> Unit = {},
    val closeSideload: () -> Unit = {},
    /** Report a problem from a failed install, with what the TV said. */
    val reportInstall: (SideloadUi) -> Unit = {},
    val openInstalled: () -> Unit = {},
    val folder: (TvFolder) -> Unit = {},
    /** Shows that folder, then opens the system picker for a file to send into it. */
    val pickFile: (TvFolder) -> Unit = {},
    /** Asks where to save [TvFile] on the phone, then copies it. */
    val saveFile: (TvFile) -> Unit = {},
    /** Install on TV in an app file's sheet: copies it to the phone, then the install dialog takes over. */
    val installFile: (TvFile) -> Unit = {},
    /** Delete on TV, once its confirm says yes. */
    val deleteFile: (TvFile) -> Unit = {},
    val closeDeleteFailed: () -> Unit = {},
    /** Report a problem from a failed delete, with what the TV said. */
    val reportDelete: (DeleteFailed) -> Unit = {},
    val cancelTransfer: () -> Unit = {},
    /** Open on TV in a media file's sheet, and the prompt that offers a player. */
    val player: PlayerActions = PlayerActions(),
    val remote: () -> Unit = {},
    /** Opens the Debloat flow: pick the TV's list, then review the apps it turns off. */
    val debloat: () -> Unit = {},
    /** Loads the TV's list again after it didn't load. */
    val retryLists: () -> Unit = {},
    /** Opens the Advanced monitor: every number, per-app CPU and RAM, processes and network. */
    val advanced: () -> Unit = {},
    /** Opens History: every change on this TV with its Undo, and Restore everything. */
    val history: () -> Unit = {},
    /** Opens Reset TV: what it would change back to how the TV shipped, before anything changes. */
    val reset: () -> Unit = {},
    /** Opens the TV's own system update screen. */
    val checkUpdates: () -> Unit = {},
    /** The Apps tab's store row: opens the TV's app store, by package and the name the row shows. */
    val openStore: (String, String) -> Unit = { _, _ -> },
    /** The store row's Turn on, for a store that's off: no step to confirm. */
    val turnOnStore: (String) -> Unit = {},
    /** Ad-blocking Private DNS through the given hostname; null goes back to Automatic. */
    val setDns: (String?) -> Unit = {},
    val setFastAnimations: (Boolean) -> Unit = {},
    val clearCaches: () -> Unit = {},
    /** Asks where to save a screenshot of the TV on the phone, then takes it. */
    val screenshot: () -> Unit = {},
    /** Allow or Deny on another device's debugging prompt, and whether to always allow it. */
    val answerRequest: (allow: Boolean, always: Boolean) -> Unit = { _, _ -> },
    /** Hides that prompt on the phone without answering it; the TV keeps asking. */
    val dismissRequest: () -> Unit = {},
    /** Press OK on the TV, on Fire OS's remote alert over that prompt. */
    val closeAlert: () -> Unit = {},
    /** Folds an Apps tab's System section away, or opens it; remembered across restarts. */
    val foldSystem: (AppsTab, Boolean) -> Unit = { _, _ -> },
    /** The open tab's refresh rates; the TV's stats reads follow them. */
    val showStats: (StatsProfile) -> Unit = {},
    /** Opens Who has access. */
    val whoHasAccess: () -> Unit = {},
    /** The access warning's buttons, shared with Who has access. */
    val access: AccessActions = AccessActions(),
)

/**
 * The TV's vitals in one small card: internal storage as a full bar, since it decides whether an
 * install fits, then CPU, RAM and network speed as plain numbers.
 */
@Composable
internal fun SystemWidget(s: Snapshot) = SystemWidget(s.storageUsedGb, s.storageTotalGb, s)

/**
 * The same card for a TV that's away: storage as it was the last visit, and the live numbers as
 * dashes, since old ones don't speak for a TV that isn't there. Or online before its first fresh
 * read: [live] its last reading, if any. [seen] tops the card, saying how old all the page's data is.
 */
@Composable
internal fun SystemWidget(usedGb: Double?, totalGb: Double?, live: Snapshot?, seen: String? = null) {
    val dash = "\u2014"
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (seen != null) {
                Text(seen, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val used = usedGb
            val total = totalGb?.takeIf { it > 0 }
            if (used != null && total != null) {
                Row {
                    Text(stringResource(R.string.device_internal_storage), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.device_gb_used, Copy.gbOf(used, total).resolve()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Copy.free(used, total)?.let { Text(it.resolve(), style = MaterialTheme.typography.titleLarge) }
                val full = used / total
                LinearProgressIndicator(
                    progress = { full.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).height(8.dp),
                    color = if (full >= Copy.FULL) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Row {
                Vital(stringResource(R.string.device_cpu), live?.let { stringResource(R.string.device_percent, it.cpuPercent) } ?: dash, Modifier.weight(1f))
                Vital(stringResource(R.string.device_ram), live?.takeIf { it.ramTotalMb > 0 }?.let { stringResource(R.string.device_percent, it.ramUsedMb * 100 / it.ramTotalMb) } ?: dash, Modifier.weight(1f), Alignment.CenterHorizontally)
                Vital(stringResource(R.string.device_network), live?.netBytesPerSec?.let { Copy.speed(it).resolve() } ?: dash, Modifier.weight(1f), Alignment.End)
            }
        }
    }
}

@Composable
private fun Vital(label: String, value: String, modifier: Modifier = Modifier, align: Alignment.Horizontal = Alignment.Start) {
    Column(modifier, horizontalAlignment = align) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}

/** Undoing a Turn on disables the app; it names the app and asks like any other Disable. */
@Composable
fun UndoDisableDialog(entry: HistoryEntry, onDisable: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_disable_title, entry.label)) },
        text = { Text(Copy.explain(Action.Disable, entry.label, entry.packageName).resolve()) },
        confirmButton = { Button(onClick = onDisable) { Text(Copy.confirm(Action.Disable).resolve()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.device_cancel)) } },
    )
}

/** Restore puts back only what Tellyscope changed, both ways; the dialog lists it before anything runs. */
@Composable
fun RestoreDialog(restore: RestoreSummary, onRestore: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.device_restore_text))
                for (line in Copy.restoreLines(restore)) Text(line.resolve())
            }
        },
        confirmButton = { Button(onClick = onRestore) { Text(stringResource(R.string.device_restore_button)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.device_cancel)) } },
    )
}

/** "XGIMI · Horizon Pro": many models already start with the maker's name, so it isn't said twice. */
internal fun made(maker: String?, model: String?): String {
    val m = if (maker != null && model != null && model.startsWith(maker, ignoreCase = true)) model.drop(maker.length).trim() else model
    return listOfNotNull(maker, m?.takeIf { it.isNotEmpty() }).joinToString(" · ")
}

/** The name the user gave the TV, else its model: a network id like "xgimi-projector" means little. */
internal fun name(d: Device) = d.nickname ?: d.model ?: networkName(d)

internal fun networkName(d: Device) = d.hit.hostname ?: d.model ?: d.hit.ip

/** Stored on this phone only, per TV; an empty name goes back to [fallback], the model or network name. */
@Composable
fun RenameDialog(current: String, fallback: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_rename_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.device_rename_text))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(app.tellyscope.data.NameBook.MAX_LENGTH) },
                    singleLine = true,
                    placeholder = { Text(fallback) },
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text(stringResource(R.string.device_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.device_cancel)) } },
    )
}

/** Forgetting only touches this phone; the TV keeps its own list of allowed computers. */
@Composable
fun ForgetDialog(name: String, onForget: () -> Unit, onDismiss: () -> Unit) {
    DestructiveDialog(
        icon = RemoteIcons.LinkOff,
        title = stringResource(R.string.device_forget_title, name),
        confirm = stringResource(R.string.device_forget),
        dismiss = stringResource(R.string.device_cancel),
        onConfirm = onForget,
        onDismiss = onDismiss,
        text = { Text(stringResource(R.string.device_forget_text)) },
    )
}

@Composable
internal fun StateDot(state: DeviceState) {
    val c = when (state) {
        DeviceState.Online -> MaterialTheme.colorScheme.primary
        DeviceState.Waiting, DeviceState.Found, DeviceState.NeedsPairing -> MaterialTheme.colorScheme.tertiary
        DeviceState.Offline -> MaterialTheme.colorScheme.outline
        DeviceState.NotAllowed -> MaterialTheme.colorScheme.error
    }
    Box(Modifier.size(10.dp).clip(CircleShape).background(c))
}

/** The TV refused (revoked access, a reset, or Deny); retrying stopped so the prompt doesn't nag. */
@Composable
internal fun NotAllowedCard(onConnect: () -> Unit) {
    AppCard(color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardTitle(Icons.Default.Warning, stringResource(R.string.device_not_allowed_title))
            Text(
                stringResource(R.string.device_not_allowed_text),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(R.string.device_connect_again)) }
            Text(
                stringResource(R.string.device_not_allowed_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun CardTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun OfflineCard(device: Device, now: Long, offWifi: Boolean, onReconnect: () -> Unit) {
    // Material 3 has no warning role; tertiary is the standard stand-in, kept apart from error.
    AppCard(color = MaterialTheme.colorScheme.tertiaryContainer) {
        // The text keeps the full width; Reconnect goes under it.
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardTitle(Icons.Default.Info, if (offWifi) Copy.PHONE_OFF_WIFI.resolve() else stringResource(R.string.device_offline))
            Text(
                if (offWifi) Copy.OFF_WIFI_LINE.resolve()
                else stringResource(R.string.device_offline_text, device.lastSeen?.let { Copy.ago(it, now).resolve() } ?: stringResource(R.string.device_a_while_ago)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onReconnect,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.device_reconnect))
            }
        }
    }
}

/** A saved TV that took back its pairing: Reconnect can't fix that, so the Offline card's place holds Pair. */
@Composable
internal fun PairCard(onPair: () -> Unit) {
    AppCard(color = MaterialTheme.colorScheme.tertiaryContainer) {
        // Laid out as the Offline card: the text keeps the full width, Pair goes under it.
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardTitle(Icons.Default.Info, stringResource(R.string.copy_state_needs_pairing))
            Text(stringResource(R.string.device_pair_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onPair,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary),
            ) { Text(stringResource(R.string.connect_pair)) }
        }
    }
}

/** Pair's dialog: it opens only to type the code, so the keypad comes up with it. */
@Composable
internal fun PairDialog(row: RowState.Code, onCode: (String) -> Unit, onPair: () -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    val missing = CODE_LENGTH - row.input.length
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_pair_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text(stringResource(R.string.device_pair_code))
                    // The menu names differ by brand and a saved TV doesn't say which it is; this path fits them all.
                    Text(marked(stringResource(R.string.guide_pair_other)))
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CodeBoxes(row.input, onChange = onCode, enabled = !row.busy, isError = row.error != null, modifier = Modifier.focusRequester(focus))
                }
                row.error?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = onPair, enabled = !row.busy && missing == 0) {
                Text(
                    when {
                        row.busy -> stringResource(R.string.connect_pairing)
                        missing > 0 -> pluralStringResource(R.plurals.connect_more_digits, missing, missing)
                        row.error == Copy.UNREACHABLE -> stringResource(R.string.connect_try_again)
                        else -> stringResource(R.string.connect_pair)
                    },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.device_cancel)) } },
    )
}

/** App names by memory use, largest first, for the health line. */
internal fun heaviest(snap: Snapshot, apps: List<AppInfo>): List<String> {
    val labels = apps.associate { it.packageName to it.label }
    return snap.procs.filter { it.packageName != null }
        .groupBy { labels[it.packageName] ?: AppNames.fallback(it.packageName!!) }
        .mapValues { (_, ps) -> ps.sumOf { it.ramMb } }
        .entries.sortedByDescending { it.value }.map { it.key }
}

@Composable
internal fun EmptyLine(q: String) {
    Text(
        if (q.isEmpty()) stringResource(R.string.device_nothing_here) else stringResource(R.string.device_nothing_matches, q),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun AppIcon(app: AppInfo, modifier: Modifier = Modifier, word: Boolean = false) {
    val image = remember(app.icon) {
        // A 192 px icon is tens of KB; anything far bigger is a TV sending something odd.
        app.icon?.takeIf { it.size <= 256 * 1024 }?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    if (image != null) {
        Image(image, contentDescription = null, modifier.size(40.dp).clip(MaterialTheme.shapes.medium))
        return
    }
    val bg = app.iconColor?.let { Color(it) } ?: MaterialTheme.colorScheme.secondaryContainer
    val fg = app.iconAccent?.let { Color(it) } ?: if (app.iconColor != null) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
    Box(modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(bg), contentAlignment = Alignment.Center) {
        // A tile with no name under it shows the name's first word, so two "P" apps aren't twins.
        if (word) Text(app.label.substringBefore(' '), color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.padding(horizontal = 2.dp))
        else Text(app.label.take(1).uppercase(), color = fg, style = MaterialTheme.typography.titleMedium)
    }
}

/** The name of the home screen [app] would replace, or null when it isn't offered as one. */
internal fun homeLabel(apps: List<AppInfo>, app: AppInfo): String? =
    app.homeInstead?.let { pkg -> apps.firstOrNull { it.packageName == pkg }?.label }

/** Uninstall has no undo, so it asks in a dialog that names the app, not inline. */
@Composable
fun UninstallDialog(app: AppInfo, onUninstall: () -> Unit, onDismiss: () -> Unit, enabled: Boolean = true) {
    DestructiveDialog(
        icon = Icons.Default.Delete,
        title = Copy.uninstallTitle(app.label).resolve(),
        confirm = Copy.confirm(Action.Uninstall).resolve(),
        dismiss = stringResource(R.string.device_cancel),
        onConfirm = onUninstall,
        onDismiss = onDismiss,
        confirmEnabled = enabled,
        text = {
            // The launcher on Home: what happens before it goes, in order.
            val what = (app.homeBack?.let { Copy.uninstallHome(app.label, it, app.homeService) } ?: Copy.explain(Action.Uninstall, app.label, app.packageName)).resolve()
            Text(what + if (app.listKeep) "\n\n${Copy.KEEP_WARNING.resolve()}" else "")
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun AppRow(
    app: AppInfo,
    procs: List<Proc>,
    pending: Pair<String, Action>?,
    busy: Boolean,
    actions: DeviceActions,
    /** Something else is running on this TV: every button waits for it, like the tweaks do. */
    locked: Boolean = false,
    /** Opens the Home screen card in Tweaks, where launchers are switched. */
    toHomeScreen: () -> Unit = {},
    /** The TV is away: what the row last heard is stale, so it greys out, says nothing and won't open. */
    offline: Boolean = false,
    /** The package on the TV's screen; null when the TV didn't say. */
    onScreen: String? = null,
    /** The package whose row is open. The list shares one, so opening a row closes the one before. */
    openRow: MutableState<String?> = remember { mutableStateOf(null) },
) {
    val open = openRow.value == app.packageName
    // A launcher can be protected and still open, for the way to the Home screen card.
    val launcher = app.answersHome || app.builtInLauncher
    val ram = procs.filter { it.packageName == app.packageName }.sumOf { it.ramMb }
    val shown = app.enabled && app.packageName == onScreen
    val running = ram > 0 || shown
    // Open only when there's somewhere to go: not for the app already on screen.
    val opens = app.opens && !shown
    // A protected app still unfolds when there's an Open to show.
    val changeable = (app.protectedReason == null || launcher || opens) && !offline
    val status = stringResource(
        when {
            !app.enabled -> R.string.device_app_disabled
            shown -> R.string.device_app_on_screen
            // Without the screen read, a running app may be on screen or not: plain Running.
            running && onScreen != null -> R.string.device_app_background
            running -> R.string.device_app_running
            else -> R.string.device_app_not_running
        },
    )
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(enabled = changeable) { openRow.value = if (open) null else app.packageName }.padding(vertical = 8.dp).alpha(if (offline) 0.38f else 1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, Modifier.alpha(if (app.enabled || offline) 1f else 0.38f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!offline) {
                    Text(
                        app.protectedReason?.let { stringResource(R.string.device_app_protected, it.resolve()) } ?: status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (app.homeServiceOff) Text(Copy.SERVICE_OFF.resolve(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Only while it's on: once it's off, what it took with it is already gone.
                    if (app.enabled && app.protectedReason == null) app.warn?.let { WarnLine(it) }
                }
            }
            if (busy && !offline) androidx.compose.material3.LoadingIndicator(Modifier.size(24.dp))
        }
        // Home switches are asked for in the Home screen card, not here.
        val proposed = pending?.takeIf { it.first == app.packageName }?.second?.takeUnless { it == Action.Home || it == Action.HomeBack }
        AnimatedVisibility((open || proposed != null) && changeable) {
            Column(Modifier.padding(start = 52.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // The label is whatever the app calls itself; the package id is what an action touches.
                Text(app.packageName, style = SmallNumber, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (proposed == null) {
                    // Uninstall has no undo, so it alone is red; Disable can be turned back on and stays tonal.
                    val red = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)
                    // At most three: Open and Stop, then one remove button. Uninstall for an app the user
                    // installed, Disable for one the TV came with; Turn on takes Open's place while it's off.
                    // Buttons that don't fit on one line, in a long translation or at large text, wrap to the next.
                    if (app.protectedReason == null) {
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!app.enabled) FilledTonalButton(onClick = { actions.propose(app.packageName, Action.Enable) }, enabled = !locked) { Text(Copy.button(Action.Enable).resolve()) }
                            if (opens) FilledTonalButton(onClick = { actions.open(app.packageName) }, enabled = !locked) { Text(Copy.button(Action.Open).resolve()) }
                            if (app.enabled && running) FilledTonalButton(onClick = { actions.propose(app.packageName, Action.Stop) }, enabled = !locked) { Text(Copy.button(Action.Stop).resolve()) }
                            if (app.removable) FilledTonalButton(onClick = { actions.propose(app.packageName, Action.Uninstall) }, enabled = !locked, colors = red) { Text(Copy.button(Action.Uninstall).resolve()) }
                            else if (app.enabled) FilledTonalButton(onClick = { actions.propose(app.packageName, Action.Disable) }, enabled = !locked) { Text(Copy.button(Action.Disable).resolve()) }
                        }
                    } else if (opens || (launcher && app.removable)) {
                        // Protected, but anything with an icon still opens; the launcher on Home also uninstalls, Home moving first.
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (opens) FilledTonalButton(onClick = { actions.open(app.packageName) }, enabled = !locked) { Text(Copy.button(Action.Open).resolve()) }
                            if (launcher && app.removable) FilledTonalButton(onClick = { actions.propose(app.packageName, Action.Uninstall) }, enabled = !locked, colors = red) { Text(Copy.button(Action.Uninstall).resolve()) }
                        }
                    }
                    if (launcher) TextButton(onClick = toHomeScreen) {
                        Text(Copy.HOME_SETTINGS.resolve())
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(18.dp))
                    }
                } else if (proposed == Action.Uninstall) {
                    UninstallDialog(app, onUninstall = actions.confirm, onDismiss = actions.cancel, enabled = !locked)
                } else {
                    Text(
                        if (app.listKeep && proposed != Action.Enable) Copy.explain(proposed, app.label, app.packageName).resolve() + "\n\n" + Copy.KEEP_WARNING.resolve()
                        else Copy.explain(proposed, app.label, app.packageName).resolve(),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (proposed == Action.Disable) app.warn?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                    ButtonRow {
                        TextButton(onClick = actions.cancel) { Text(stringResource(R.string.device_cancel)) }
                        Button(onClick = actions.confirm, enabled = !locked) { Text(Copy.confirm(proposed).resolve()) }
                    }
                }
            }
        }
    }
}

