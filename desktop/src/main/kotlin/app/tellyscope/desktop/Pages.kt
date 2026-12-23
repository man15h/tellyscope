// SPDX-License-Identifier: GPL-3.0-only
// The screens behind ⋮: History, Who has access, Settings and Reset TV.
package app.tellyscope.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Access
import app.tellyscope.adb.AllowedKey
import app.tellyscope.adb.DeviceLink

/** A page over the TV's: a bar with Back and the TV's name, then a column that scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(model: Model, title: String, subtitle: String?, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        // Reset TV's title is long: smaller rather than cut.
                        Text(title, maxLines = 1, style = if (title.length > 28) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                },
                navigationIcon = { IconButton({ model.page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, S("settings_back_to_tv")) } },
            )
        },
        bottomBar = bottom,
        snackbarHost = { SnackbarHost(model.snackbar) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun Empty(icon: ImageVector, title: String, line: String) {
    Column(Modifier.fillMaxWidth().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Muted(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
fun HistoryPage(model: Model, name: String) {
    PageScaffold(model, S("copy_history"), name) {
        val entries = model.history
        if (entries.isEmpty()) {
            Empty(Icons.Default.Refresh, S("history_empty_title"), S("history_empty_text"))
            return@PageScaffold
        }
        val restorable = entries.filter { !it.undone && noUndo(it) == null }
        if (restorable.size > 1) {
            FilledTonalButton({ model.undo(restorable.first(), restorable) }, enabled = model.busy == null) {
                Text(S("history_restore_all", restorable.size))
            }
        }
        for (e in entries) {
            val why = noUndo(e)
            AppCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(model.describe(e), style = MaterialTheme.typography.bodyLarge)
                        Muted(listOfNotNull(ago(e.at), if (e.undone) S("history_undone") else why).joinToString(" · "))
                    }
                    if (!e.undone && why == null) TextButton({ model.undo(e) }, enabled = model.busy == null) { Text(S("copy_undo")) }
                }
            }
        }
    }
}

@Composable
fun AccessPage(model: Model, link: DeviceLink, name: String) {
    var access by remember { mutableStateOf<TvAccess?>(null) }
    var round by remember { mutableStateOf(0) }
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(round, model.session) {
        val s = model.session ?: return@LaunchedEffect
        model.attempt { access = readAccess(s, link.port) }
    }
    val c = MaterialTheme.colorScheme
    PageScaffold(
        model,
        S("copy_who_has_access"),
        name,
        bottom = {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muted(S("copy_access_foot_all"))
                FilledTonalButton(
                    { asking = true },
                    enabled = model.session != null && model.busy == null,
                    colors = ButtonDefaults.filledTonalButtonColors(c.errorContainer, c.onErrorContainer),
                ) { Text(S("copy_remove_access")) }
            }
        },
    ) {
        Muted(S("copy_access_intro"))
        val a = access
        if (a == null) {
            Loading()
            return@PageScaffold
        }
        Heading(S("copy_connected_now"))
        val connected = a.connected
        if (connected == null) Muted(S("copy_cant_check_connected"))
        else for ((address, n) in connected) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(S.plural("copy_connected_from", n, address, n), style = MaterialTheme.typography.bodyLarge)
                    if (address in a.here) Text(S("copy_this_phone"), style = MaterialTheme.typography.bodySmall, color = c.primary)
                }
            }
        }
        Heading(S("copy_allowed_computers"))
        val allowed = a.allowed
        when {
            allowed == null -> Muted(S("copy_cant_check_allowed"))
            allowed.isEmpty() -> Muted(S("copy_nobody_allowed"))
            else -> for (key in allowed) KeyCard(key, key.fingerprint == a.fingerprint)
        }
        TextButton({ round++ }) { Text(S("tabs_try_again")) }
    }
    if (asking) ConfirmDialog(
        S("copy_confirm_title"),
        S("copy_confirm_text") + "\n\n" + S("copy_confirm_remote"),
        S("copy_confirm_button"),
        onConfirm = {
            model.change("access") { s ->
                if (Access(s).revokeAll()) {
                    model.say(S.own("Access removed. Allow this PC again on the TV.", "Acceso quitado. Vuelve a permitir este PC en la TV."))
                    model.page = null
                    link.disconnect()
                    link.connect(asked = true)
                } else {
                    // Where the TV takes no order for it, its own Developer options do.
                    Access(s).openDeveloperOptions()
                    model.say(S.own("Choose \"Revoke USB debugging authorisations\" on the TV", "Elige «Revocar autorizaciones de depuración USB» en la TV"))
                }
            }
        },
        onDismiss = { asking = false },
        destructive = true,
    )
}

@Composable
private fun KeyCard(key: AllowedKey, thisPc: Boolean) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(key.name ?: S("copy_unnamed_computer"), style = MaterialTheme.typography.bodyLarge)
            if (thisPc) Text(S("copy_this_phone"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            key.lastSeen?.let { Muted(ago(it)) }
            Text(key.fingerprint, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SettingsPage(model: Model) {
    var picking by remember { mutableStateOf(false) }
    val system = S.own("Same as Windows", "La de Windows")
    PageScaffold(model, S("settings_title"), null) {
        AppCard(Modifier.fillMaxWidth()) {
            SettingsRow(S.own("Language", "Idioma"), S.LANGUAGES.firstOrNull { it.first == S.chosen }?.second ?: system) { picking = true }
            HorizontalDivider(color = MaterialTheme.colorScheme.surface)
            SettingsRow(S("settings_whats_new"), S("settings_whats_new_text")) { openLink("$REPO/releases") }
            HorizontalDivider(color = MaterialTheme.colorScheme.surface)
            SettingsRow(S("settings_report"), S.own("Opens an issue on Tellyscope's GitHub in your browser.", "Abre una incidencia en el GitHub de Tellyscope en tu navegador.")) {
                openLink("$REPO/issues/new")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surface)
            SettingsRow(S("copy_share"), S.own("Copies the link to Tellyscope's page on GitHub.", "Copia el enlace a la página de Tellyscope en GitHub.")) { shareTellyscope(model) }
            HorizontalDivider(color = MaterialTheme.colorScheme.surface)
            SettingsRow(S.own("Data folder", "Carpeta de datos"), dataDir.path) {
                runCatching { dataDir.mkdirs(); java.awt.Desktop.getDesktop().open(dataDir) }
            }
        }
    }
    if (picking) LanguageDialog(model, system) { picking = false }
}

@Composable
private fun LanguageDialog(model: Model, system: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S.own("Language", "Idioma")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((tag, name) in listOf<Pair<String?, String>>(null to system) + S.LANGUAGES) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onDismiss(); model.setLanguage(tag) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(S.chosen == tag, onClick = null, Modifier.padding(8.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(S("device_cancel")) } },
    )
}

@Composable
private fun SettingsRow(title: String, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(text) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** What a reset has done so far, kept while its page is up. */
private class ResetRun {
    var plan by mutableStateOf<ResetPlan?>(null)
    var progress by mutableStateOf<ResetProgress?>(null)
    var running by mutableStateOf(false)
    var stopping by mutableStateOf(false)
    var failed by mutableStateOf<List<String>?>(null)
}

@Composable
fun ResetPage(model: Model, name: String) {
    val run = remember { ResetRun() }
    LaunchedEffect(model.session) {
        val s = model.session ?: return@LaunchedEffect
        if (run.plan == null) model.attempt { run.plan = resetPlan(s) }
    }
    val c = MaterialTheme.colorScheme
    val plan = run.plan
    PageScaffold(
        model,
        S("copy_reset_tv"),
        name,
        bottom = {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                when {
                    run.running -> TextButton({ run.stopping = true }, enabled = !run.stopping) { Text(S("copy_stop")) }
                    run.failed != null || plan?.changes == 0 -> Button({ model.page = null }) { Text(S("screen_done")) }
                    plan != null -> {
                        TextButton({ model.page = null }) { Text(S("screen_cancel")) }
                        Button(
                            {
                                run.running = true
                                model.change("reset") { s ->
                                    try {
                                        run.failed = model.runReset(s, plan, { run.stopping }) { run.progress = it }
                                    } finally {
                                        run.running = false
                                        model.loadApps()
                                        model.refreshTweaks()
                                    }
                                }
                            },
                            enabled = model.busy == null,
                        ) { Text(S("copy_reset_button")) }
                    }
                }
            }
        },
    ) {
        val failed = run.failed
        when {
            plan == null -> {
                Loading()
                Muted(S("reset_reading"))
            }
            run.running -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                val p = run.progress
                Muted(
                    when (p?.part) {
                        ResetPart.TurnOn -> S("copy_resetting_turn_on", p.done + 1, p.of)
                        ResetPart.BringBack -> S("copy_resetting_bring_back", p.done + 1, p.of)
                        ResetPart.Home -> S("copy_resetting_home", plan.homeTo?.let(model::label).orEmpty())
                        ResetPart.Dns -> S("copy_resetting_dns")
                        ResetPart.Animations -> S("copy_resetting_animations")
                        null -> S("copy_resetting")
                    },
                )
            }
            failed != null -> {
                val ok = failed.isEmpty() && !run.stopping
                Empty(
                    if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                    S(if (ok) "copy_reset_done" else if (run.stopping) "copy_reset_stopped" else "copy_reset_partly"),
                    if (failed.isEmpty()) S("copy_reset_kept_data") else failed.joinToString("\n"),
                )
            }
            plan.changes == 0 -> Empty(Icons.Default.CheckCircle, S("copy_nothing_to_reset_title"), S("copy_nothing_to_reset_on"))
            else -> {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(S.plural("copy_reset_found", plan.changes), style = MaterialTheme.typography.titleMedium, color = c.primary)
                        Muted(S("copy_reset_found_text"))
                    }
                }
                if (plan.turnOn.isNotEmpty()) Part(model, S.plural("copy_turn_on_apps", plan.turnOn.size), S("copy_turn_on_text"), plan.turnOn)
                if (plan.bringBack.isNotEmpty()) Part(model, S.plural("copy_bring_back_apps", plan.bringBack.size), S("copy_bring_back_text"), plan.bringBack)
                if (plan.homeTo != null) {
                    val from = plan.homeFrom?.let(model::label).orEmpty()
                    Part(model, S("copy_reset_home", model.label(plan.homeTo)), S("copy_reset_home_text", from), emptyList())
                }
                plan.dns?.let { Part(model, S("copy_reset_dns"), S("copy_reset_was", it["private_dns_specifier"] ?: it["private_dns_mode"].orEmpty()), emptyList()) }
                plan.animations?.let { Part(model, S("copy_reset_animations"), S("copy_reset_was", "${it["window_animation_scale"] ?: "1"}×"), emptyList()) }
                Muted(S("copy_reset_leaves"))
            }
        }
    }
}

/** One part of the reset; a click lists the apps it changes. */
@Composable
private fun Part(model: Model, title: String, text: String, apps: List<String>) {
    var open by remember { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(enabled = apps.isNotEmpty()) { open = !open }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Muted(text)
            }
            if (apps.isNotEmpty()) {
                Spacer(Modifier.width(16.dp))
                Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
            }
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (pkg in apps) Column {
                Text(model.label(pkg), style = MaterialTheme.typography.bodyLarge)
                Muted(pkg)
            }
        }
    }
}
