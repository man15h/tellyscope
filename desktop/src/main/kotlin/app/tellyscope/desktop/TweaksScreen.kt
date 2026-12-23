// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Tweaks
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun LazyListScope.tweaks(model: Model) {
    item { HomeScreenCard(model) }
    item { TweaksCard(model) }
}

@Composable
private fun Panel(title: String, body: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            body()
        }
    }
}

@Composable
private fun HomeScreenCard(model: Model) {
    var asking by remember { mutableStateOf<String?>(null) }
    val launchers = model.launchers ?: return
    Panel(S("copy_home_screen")) {
        launchers.current?.let { Row_(model, it, S.own("Current", "Actual"), null) }
        for (pkg in launchers.others) Row_(model, pkg, null) { asking = pkg }
        if (launchers.others.isEmpty()) Text(
            S.own("Install another launcher to be able to switch.", "Instala otro launcher para poder cambiar."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    asking?.let { pkg ->
        ConfirmDialog(
            S("copy_home_screen"),
            S.own(
                "Makes ${model.label(pkg)} open when you press Home. If the current home screen came with the TV, it is disabled so the TV can't switch back by itself.",
                "Hace que ${model.label(pkg)} se abra al pulsar Inicio. Si la pantalla actual venía con la TV, se desactiva para que la TV no vuelva sola.",
            ),
            S("copy_confirm_home"),
            onConfirm = { model.makeHome(pkg) },
            onDismiss = { asking = null },
        )
    }
}

@Composable
private fun Row_(model: Model, pkg: String, note: String?, onUse: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        model.apps?.firstOrNull { it.packageName == pkg }?.let {
            AppIcon(it)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(model.label(pkg), style = MaterialTheme.typography.bodyLarge)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
        if (model.busy == "home" && onUse != null) CircularProgressIndicator(Modifier.padding(end = 8.dp))
        onUse?.let { FilledTonalButton(it, enabled = model.busy == null) { Text(S.own("Use", "Usar")) } }
    }
}

@Composable
private fun TweaksCard(model: Model) {
    var askDns by remember { mutableStateOf(false) }
    val t = model.tweaks
    val free = model.busy == null
    Panel(S("copy_tweaks")) {
        if (model.busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        val dnsOk = t?.sdk?.let { it >= 28 } != false
        SwitchRow(
            S("copy_dns_title"),
            when {
                !dnsOk -> S("copy_dns_too_old")
                t?.dnsHost != null -> S("copy_dns_state_on", t.dnsHost)
                else -> S("copy_dns_state_off")
            },
            t?.dnsHost != null,
            enabled = t != null && dnsOk && free,
        ) { on -> if (on) askDns = true else model.setDns(null) }
        val fast = t?.animationScale == FAST_ANIMATIONS
        SwitchRow(S("copy_animations_title"), S(if (fast) "copy_animations_state_on" else "copy_animations_state_off"), fast, enabled = t != null && free) {
            model.setFastAnimations(it)
        }
        val cachesOk = t?.sdk?.let { it >= 26 } != false
        ButtonRow(S("copy_caches_title"), S(if (cachesOk) "copy_caches_text" else "copy_caches_too_old"), S("copy_caches_button"), cachesOk && free) { model.clearCaches() }
        ButtonRow(S("copy_screenshot_title"), S("copy_screenshot_text"), S("copy_screenshot_button"), free) {
            val name = "tv-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".png"
            chooseSave(name)?.let(model::screenshot)
        }
    }
    if (askDns) {
        var host by remember { mutableStateOf(ADGUARD) }
        val valid = Tweaks.isHostname(host.trim())
        AlertDialog(
            onDismissRequest = { askDns = false },
            title = { Text(S("copy_dns_dialog")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(S("copy_dns_text"))
                    OutlinedTextField(host, { host = it }, label = { Text(S("copy_dns_field")) }, singleLine = true, isError = !valid, supportingText = { if (!valid) Text(S("copy_dns_bad")) })
                }
            },
            confirmButton = { Button({ askDns = false; model.setDns(host.trim()) }, enabled = valid) { Text(S("copy_dns_confirm")) } },
            dismissButton = { TextButton({ askDns = false }) { Text(S("device_cancel")) } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, state: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, onValueChange = onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(state, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ButtonRow(title: String, text: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(onClick, enabled = enabled) { Text(button) }
    }
}
