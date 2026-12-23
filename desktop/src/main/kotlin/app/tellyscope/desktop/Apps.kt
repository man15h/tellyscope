// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Action
import app.tellyscope.adb.Stats

enum class AppsTab(val label: String) { Running("apps_tab_running"), Installed("apps_tab_installed"), BuiltIn("apps_tab_built_in") }

/** What the Apps tab remembers while it's up: the search, the open row and the change waiting for a yes. */
class AppsUi {
    var query by mutableStateOf("")
    var open by mutableStateOf<String?>(null)
    var pending by mutableStateOf<Pair<String, Action>?>(null)
    var foldSystem by mutableStateOf(false)
}

fun LazyListScope.appsList(model: Model, ui: AppsUi, stats: Stats?, tab: AppsTab, onTab: (AppsTab) -> Unit) {
    stickyHeader(key = "appsTabs") {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Segments(AppsTab.entries.map { S(it.label) }, tab.ordinal, Modifier.fillMaxWidth()) { onTab(AppsTab.entries[it]) }
            TextField(
                ui.query,
                { ui.query = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text(S("tabs_search_apps")) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (ui.query.isNotEmpty()) IconButton({ ui.query = "" }) { Icon(Icons.Default.Close, S("tabs_clear_search")) } },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
            )
        }
    }
    val apps = model.apps
    if (apps == null) {
        item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text(S("copy_reading_apps"))
            }
        }
        return
    }
    val ram = stats?.processes.orEmpty().filter { it.packageName != null }.groupBy { it.packageName!! }.mapValues { e -> e.value.sumOf { it.rssKb } }
    val onScreen = stats?.onScreen
    val q = ui.query.trim().lowercase()
    val shown = apps.filter { a ->
        if (q.isNotEmpty()) q in a.label.lowercase() || q in a.packageName.lowercase()
        else when (tab) {
            AppsTab.Running -> (ram[a.packageName] ?: 0) > 0
            AppsTab.Installed -> !a.system
            AppsTab.BuiltIn -> a.system
        }
    }.sortedWith(compareBy({ it.protectedReason != null }, { !it.enabled }, { it.system }, { it.label.lowercase() }))
    // The ones that can't be changed go under their own header, except among the user's own apps.
    val (locked, rest) = if (q.isEmpty() && tab != AppsTab.Installed) shown.partition { it.system && it.protectedReason != null } else emptyList<TvApp>() to shown

    fun rows(list: List<TvApp>) = items(list, key = { it.packageName }) { app ->
        AppRow(model, ui, app, running = (ram[app.packageName] ?: 0) > 0, onScreen = onScreen)
    }
    rows(rest)
    if (locked.isNotEmpty()) {
        item(key = "system") {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { ui.foldSystem = !ui.foldSystem }.padding(top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(S("apps_system_count", S("copy_system"), locked.size), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(S("copy_system_why"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (ui.foldSystem) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp, null)
            }
        }
        if (!ui.foldSystem) rows(locked)
    }
}

@Composable
fun AppIcon(app: TvApp, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.medium
    app.icon?.let {
        Image(it, null, modifier.size(40.dp).clip(shape))
        return
    }
    val bg = app.tileColor?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.secondaryContainer
    val fg = app.tileAccent?.let { Color(it.toInt()) } ?: if (app.tileColor != null) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
    Box(modifier.size(40.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        Text(app.label.take(1).uppercase(), color = fg, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun AppRow(model: Model, ui: AppsUi, app: TvApp, running: Boolean, onScreen: String?) {
    val c = MaterialTheme.colorScheme
    val shown = app.enabled && app.packageName == onScreen
    val isRunning = running || shown
    val opens = app.opens && !shown
    val changeable = app.protectedReason == null || opens
    val open = ui.open == app.packageName
    val status = S(
        when {
            !app.enabled -> "device_app_disabled"
            shown -> "device_app_on_screen"
            isRunning && onScreen != null -> "device_app_background"
            isRunning -> "device_app_running"
            else -> "device_app_not_running"
        },
    )
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .clickable(enabled = changeable) { ui.open = if (open) null else app.packageName; ui.pending = null }
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, Modifier.alpha(if (app.enabled) 1f else 0.38f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    app.protectedReason?.let { S("device_app_protected", reasonText(it)) } ?: status,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
            if (model.busy == app.packageName) CircularProgressIndicator(Modifier.size(24.dp))
        }
        val proposed = ui.pending?.takeIf { it.first == app.packageName }?.second
        AnimatedVisibility(open && changeable) {
            Column(Modifier.padding(start = 52.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                val free = model.busy == null
                if (proposed == null) {
                    val red = ButtonDefaults.filledTonalButtonColors(containerColor = c.errorContainer, contentColor = c.onErrorContainer)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val changes = app.protectedReason == null
                        if (changes && !app.enabled) FilledTonalButton({ ui.pending = app.packageName to Action.ENABLE }, enabled = free) { Text(S("copy_button_enable")) }
                        if (opens) FilledTonalButton({ model.act(Action.OPEN, app) }, enabled = free) { Text(S("copy_button_open")) }
                        if (changes && app.enabled && isRunning) FilledTonalButton({ ui.pending = app.packageName to Action.STOP }, enabled = free) { Text(S("copy_button_stop")) }
                        if (changes && !app.system) FilledTonalButton({ ui.pending = app.packageName to Action.UNINSTALL }, enabled = free, colors = red) { Text(S("copy_button_uninstall")) }
                        else if (changes && app.enabled) FilledTonalButton({ ui.pending = app.packageName to Action.DISABLE }, enabled = free) { Text(S("copy_button_disable")) }
                    }
                } else {
                    val key = proposed.name.lowercase()
                    Text(S("copy_explain_$key", app.label, app.packageName), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton({ ui.pending = null }) { Text(S("device_cancel")) }
                        Button(
                            {
                                ui.pending = null
                                model.act(proposed, app)
                            },
                            enabled = free,
                        ) { Text(S("copy_confirm_$key")) }
                    }
                }
            }
        }
    }
}
