// SPDX-License-Identifier: GPL-3.0-only
// "Add your TV": the phone app's guide. Pick the brand, follow its steps one at a time, then pick
// the TV the scan found; a screen of its own follows the connection until the TV answers.
package app.tellyscope.desktop

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Connector
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.DeviceState
import app.tellyscope.adb.ScanHit
import kotlinx.coroutines.delay

/** How to switch on debugging, per brand, because the menu names differ. Keys of the phone's strings. */
private class TvBrand(val name: String, val unlock: String, val debug: String, val pair: String?, val adb: Boolean = false) {
    val debugTitle get() = if (adb) "guide_debug_title_adb" else "guide_debug_title_wireless"
    val debugDone get() = if (adb) "guide_debug_done_adb" else "guide_debug_done_wireless"
}

private val BRANDS = listOf(
    TvBrand("guide_brand_google_tv", "guide_unlock_google_tv", "guide_debug_google_tv", "guide_pair_google_tv"),
    TvBrand("guide_brand_android_tv", "guide_unlock_build", "guide_debug_android_tv", "guide_pair_android_tv"),
    TvBrand("guide_brand_fire_tv", "guide_unlock_fire_tv", "guide_debug_fire_tv", null, adb = true),
    TvBrand("guide_brand_xiaomi", "guide_unlock_build", "guide_debug_xiaomi", "guide_pair_android_tv"),
    TvBrand("guide_brand_xgimi", "guide_unlock_build", "guide_debug_xgimi", "guide_pair_android_tv"),
    TvBrand("guide_brand_other", "guide_unlock_other", "guide_debug_other", "guide_pair_other"),
)

/** Turns `**words**` into medium-weight spans: the menu names to look for on the TV. */
@Composable
private fun marked(text: String): AnnotatedString {
    val strong = SpanStyle(fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    return buildAnnotatedString {
        text.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(strong) { append(part) } else append(part) }
    }
}

@Composable
fun SetupScreen(model: Model) {
    val link = model.link
    var brand by remember { mutableStateOf(BRANDS.first()) }
    if (model.connecting && link != null) {
        ConnectStep(model, link, brand.pair ?: BRANDS.first().pair!!)
        return
    }
    var step by remember { mutableStateOf(if (model.found.isEmpty()) 0 else 2) }
    var byIp by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf<ScanHit?>(null) }
    LaunchedEffect(Unit) { model.scan() }
    val c = MaterialTheme.colorScheme

    fun connect(hit: ScanHit) {
        if (hit.kind == ScanHit.Kind.PAIRING) {
            pairing = hit
            return
        }
        model.host = hit.host
        model.port = hit.port.toString()
        model.setUp(hit.name.takeIf { hit.kind == ScanHit.Kind.WIRELESS })
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            // Back only when there's somewhere to go: the TV already open, or the one saved.
            if (model.adding || model.lastTv != null) IconButton({
                if (model.adding) model.adding = false else model.connectSaved()
            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, S("scan_back")) }
            Text(S("scan_title"), style = MaterialTheme.typography.headlineMedium)
            AppCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().background(c.secondaryContainer).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, null, Modifier.size(20.dp), tint = c.onSecondaryContainer)
                    Spacer(Modifier.width(12.dp))
                    Text(S("scan_same_wifi"), style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer)
                }
            }
            Column {
                Text(S("guide_pick_tv"), style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (b in BRANDS) {
                        FilterChip(
                            selected = b == brand,
                            // Another brand's menus differ, so its steps start over.
                            onClick = { if (b != brand) { brand = b; step = 0 } },
                            label = { Text(S(b.name)) },
                            leadingIcon = if (b == brand) ({ Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
            }
            Steps(brand, step, model.found.size, onStep = { step = it }) { FoundTvs(model, ::connect) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ byIp = true }) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(S("scan_add_by_ip"))
                }
                TextButton({ help = true }) { Text(S("scan_cant_find")) }
            }
        }
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text(S("guide_help_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val tips = listOfNotNull("guide_tip_same_wifi", "guide_tip_debugging_off", "guide_tip_vega".takeIf { brand.adb }, "guide_tip_by_ip")
                for (tip in tips) Text(S(tip), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button({ help = false; byIp = true }) { Text(S("guide_add_by_ip")) } },
        dismissButton = { TextButton({ help = false }) { Text(S("guide_close")) } },
    )
    if (byIp) ByIpDialog(model) { byIp = false }
    pairing?.let { hit -> PairDialog(model, hit.host, hit.port.toString(), brand.pair ?: BRANDS.first().pair!!) { pairing = null } }
}

/** One step open at a time: "Done, next" ticks it off; a ticked step opens again to read. */
@Composable
private fun Steps(brand: TvBrand, step: Int, found: Int, onStep: (Int) -> Unit, findTvs: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val steps = listOf(
        Triple(S("guide_unlock_title"), S(brand.unlock), S("guide_unlock_done")),
        Triple(S(brand.debugTitle), S(brand.debug), S(brand.debugDone)),
        Triple(S("guide_find_title"), "", ""),
    )
    var shown by remember(brand) { mutableStateOf(setOf<Int>()) }
    Column(Modifier.animateContentSize()) {
        steps.forEachIndexed { i, (title, body, done) ->
            val last = i == steps.lastIndex
            Row(Modifier.height(IntrinsicSize.Min)) {
                Column(Modifier.width(32.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    StepDot(i + 1, done = i < step, current = i == step)
                    if (!last) Box(Modifier.padding(vertical = 4.dp).width(2.dp).weight(1f).background(c.outlineVariant))
                }
                Column(
                    Modifier.padding(start = 16.dp, top = 4.dp, bottom = if (last) 8.dp else 24.dp).weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (i < step) {
                        val open = i in shown
                        Row(
                            Modifier.heightIn(min = 40.dp).clip(MaterialTheme.shapes.small).clickable { shown = if (open) shown - i else shown + i },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, S(if (open) "guide_hide_step" else "guide_show_step"), tint = c.onSurfaceVariant)
                        }
                        Text(if (open) marked(body) else AnnotatedString(done), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    } else {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = if (i > step) c.onSurfaceVariant else c.onSurface)
                        when {
                            i == step && last -> findTvs()
                            i == step -> {
                                Text(marked(body), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                                FilledTonalButton({ onStep(i + 1) }, Modifier.padding(top = 12.dp)) { Text(S("guide_done_next")) }
                            }
                            last && found > 0 -> TextButton({ onStep(i) }) {
                                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(S.plural("guide_skip_ahead", found))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDot(n: Int, done: Boolean, current: Boolean) {
    val c = MaterialTheme.colorScheme
    val filled = done || current
    Box(
        Modifier.size(32.dp)
            .background(if (filled) c.primary else c.surface, CircleShape)
            .border(2.dp, if (filled) c.primary else c.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Default.Check, S("guide_done"), Modifier.size(18.dp), tint = c.onPrimary)
        else Text("$n", style = MaterialTheme.typography.labelLarge, color = if (current) c.onPrimary else c.onSurfaceVariant)
    }
}

/** Step 3: what the scan has found so far, the last TV first. */
@Composable
private fun FoundTvs(model: Model, onPick: (ScanHit) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (hit in model.found.toList()) {
            AppCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(DeviceIcons.Tv, null, tint = c.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(hit.name ?: S("scan_android_device"), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(hit.host, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                    FilledTonalButton({ onPick(hit) }) { Text(S("scan_connect")) }
                }
            }
        }
        if (model.scanning) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(S(if (model.found.isEmpty()) "scan_looking_first" else "scan_looking_more"), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        } else {
            FilledTonalButton(model::scan) { Text(S("scan_rescan")) }
        }
    }
}

@Composable
private fun ByIpDialog(model: Model, onDismiss: () -> Unit) {
    var ip by remember { mutableStateOf(model.host) }
    var port by remember { mutableStateOf("5555") }
    var pair by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S("scan_add_by_ip")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S("scan_ip_hint"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ip, { ip = it }, Modifier.weight(1f), label = { Text("IP") }, singleLine = true)
                    OutlinedTextField(port, { port = it }, Modifier.width(96.dp), label = { Text(S.own("Port", "Puerto")) }, singleLine = true)
                }
                TextButton({ pair = true }) { Text(S.own("Pair with code", "Vincular con código")) }
            }
        },
        confirmButton = {
            Button({
                model.host = ip.trim()
                model.port = port.trim()
                onDismiss()
                model.setUp()
            }, enabled = ip.isNotBlank() && port.trim().toIntOrNull() != null) { Text(S("scan_connect")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(S("scan_cancel")) } },
    )
    if (pair) PairDialog(model, ip.trim(), "", "guide_pair_other") { pair = false; onDismiss() }
}

/** The TV's six digits. After pairing, the connection goes to the Wireless debugging port, not this one. */
@Composable
private fun PairDialog(model: Model, host: String, pairingPort: String, where: String, onPaired: () -> Unit = { model.scan() }, onDismiss: () -> Unit) {
    var port by remember { mutableStateOf(pairingPort) }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S("connect_code_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S("connect_code_text"))
                Text(marked(S(where)), style = MaterialTheme.typography.bodyMedium)
                if (pairingPort.isEmpty()) OutlinedTextField(port, { port = it }, label = { Text(S.own("Pairing port", "Puerto de vinculación")) }, singleLine = true)
                OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text(S("connect_code_description")) }, singleLine = true)
            }
        },
        confirmButton = {
            Button({
                model.host = host
                model.pair(port, code, onPaired)
                onDismiss()
            }, enabled = code.length == 6 && port.trim().toIntOrNull() != null) { Text(S("connect_pair")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(S("connect_cancel")) } },
    )
}

/** From Connect until the TV answers: the Allow box on the TV, the pairing code, or why it didn't. */
@Composable
private fun ConnectStep(model: Model, link: DeviceLink, pairWhere: String) {
    val state by link.state.collectAsState()
    var seconds by remember { mutableStateOf(0) }
    var pairing by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    LaunchedEffect(state) {
        if (state == DeviceState.ONLINE) {
            model.connecting = false
            return@LaunchedEffect
        }
        seconds = 0
        while (true) {
            delay(1_000)
            seconds++
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            IconButton({ model.disconnect() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, S("connect_back")) }
            Text(link.host, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            when (state) {
                DeviceState.WAITING -> {
                    Text(S("connect_allow_title"), style = MaterialTheme.typography.headlineMedium)
                    val key = remember { Connector.fingerprint() }
                    Text(marked(S(if (key != null) "connect_allow_text_key" else "connect_allow_text")), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                    if (key != null) AppCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(S("connect_phone_key"), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                            Text(key.split(':').chunked(8).joinToString("\n") { it.joinToString(":") }, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(S("connect_waiting", seconds), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                }
                DeviceState.FOUND, DeviceState.ONLINE -> {
                    CircularProgressIndicator()
                    Text(S("connect_connecting"), style = MaterialTheme.typography.headlineMedium)
                    Text(S("connect_reaching"), style = MaterialTheme.typography.bodyLarge)
                }
                DeviceState.NEEDS_PAIRING -> {
                    Text(S("connect_code_title"), style = MaterialTheme.typography.headlineMedium)
                    Text(marked(S(pairWhere)), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                    Button({ pairing = true }) { Text(S("connect_pair")) }
                }
                DeviceState.NOT_ALLOWED, DeviceState.OFFLINE -> {
                    val refused = state == DeviceState.NOT_ALLOWED
                    Surface(shape = CircleShape, color = c.errorContainer) { Icon(Icons.Default.Warning, null, Modifier.padding(16.dp).size(32.dp), tint = c.onErrorContainer) }
                    Text(S(if (refused) "connect_no_answer" else "connect_cant_reach"), style = MaterialTheme.typography.headlineMedium)
                    val checks = if (refused) listOf("connect_check_awake", "connect_check_denied", "connect_check_restart")
                    else listOf("connect_check_on", "connect_check_same_wifi", "connect_check_restart", "connect_check_new_address")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (check in checks) Text(S("connect_bullet", S(check)), style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ model.disconnect() }) { Text(S("connect_back_to_tvs")) }
                        Button({ link.connect(asked = true) }) { Text(S("connect_try_again")) }
                    }
                }
            }
        }
    }
    if (pairing) {
        val offered = model.found.firstOrNull { it.host == link.host && it.kind == ScanHit.Kind.PAIRING }?.port?.toString().orEmpty()
        PairDialog(model, link.host, offered, pairWhere, onPaired = { link.connect(asked = true) }) { pairing = false }
    }
}
