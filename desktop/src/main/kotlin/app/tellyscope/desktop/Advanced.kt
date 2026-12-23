// SPDX-License-Identifier: GPL-3.0-only
// Advanced monitor: the numbers, on This TV, CPU, Memory and Network, and a shell.
package app.tellyscope.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.Stats
import app.tellyscope.adb.StatsProfile
import kotlinx.coroutines.launch

private const val KEPT = 60

@Composable
fun AdvancedPage(model: Model, link: DeviceLink, name: String) {
    val stats by link.stats.collectAsState()
    val recent = remember { mutableStateListOf<Stats>() }
    var tab by remember { mutableStateOf(0) }
    var shell by remember { mutableStateOf(false) }
    DisposableEffect(link) {
        val before = link.gate.profile.value
        link.gate.profile.value = StatsProfile.ADVANCED
        onDispose { link.gate.profile.value = before }
    }
    LaunchedEffect(stats) {
        stats?.let { recent.add(it) }
        while (recent.size > KEPT) recent.removeAt(0)
    }
    PageScaffold(model, S("copy_advanced_monitor"), name) {
        AppCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                TvCookie(model.session != null, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${link.host}:${link.port}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                }
                TextButton({ copyToClipboard("${link.host}:${link.port}") }) { Text(S.own("Copy", "Copiar")) }
                FilledTonalButton({ shell = !shell }) { Text(S("shell_open")) }
            }
        }
        if (shell) Shell(model)
        val tabs = listOf("advanced_this_tv", "advanced_cpu", "advanced_ram", "advanced_network")
        PrimaryTabRow(tab, containerColor = Color.Transparent) {
            tabs.forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(S(label), maxLines = 1) }) }
        }
        val s = stats
        if (s == null) {
            Text(S("advanced_loading"), style = MaterialTheme.typography.bodyMedium)
            return@PageScaffold
        }
        val memory = s.memory?.takeIf { it.totalKb > 0 }
        val usedKb = memory?.let { it.totalKb - it.availableKb }
        when (tab) {
            0 -> {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp)) {
                        Gauge(S("advanced_cpu"), s.cpuPercent?.let { it.toFloat() / 100 }, null, Modifier.weight(1f))
                        Gauge(S("advanced_memory"), memory?.let { usedKb!!.toFloat() / it.totalKb }, memory?.let { gbOf(usedKb!!, it.totalKb) }, Modifier.weight(1f))
                        val store = s.storage?.takeIf { it.totalKb > 0 }
                        Gauge(S("advanced_storage"), store?.let { it.usedKb.toFloat() / it.totalKb }, store?.let { gbOf(it.usedKb, it.totalKb) }, Modifier.weight(1f))
                    }
                }
                val facts = listOfNotNull(
                    s.androidVersion?.let { S("advanced_android") to S("tabs_android_version", it) },
                    s.softwareMonth?.let { S("advanced_updated") to it.toString() },
                    s.manufacturer?.let { S.own("Maker", "Fabricante") to it },
                    s.model?.let { S.own("Model", "Modelo") to it },
                    s.onScreen?.let { S("advanced_screen") to model.label(it) },
                )
                for (pair in facts.chunked(2)) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    for ((label, value) in pair) Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.titleMedium)
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            1 -> {
                Summary(s.cpuPercent?.let { S("advanced_percent", it.toInt()) } ?: "—") {
                    Graph(recent.map { it.cpuPercent?.toFloat() ?: 0f }, 100f)
                }
                Usage(model, s, { it.cpu }) { S("advanced_percent_whole", it.cpu) }
            }
            2 -> {
                Summary(memory?.let { S("advanced_percent", (usedKb!! * 100 / it.totalKb).toInt()) } ?: "—") {
                    memory?.let { Text(gbOf(usedKb!!, it.totalKb), style = MaterialTheme.typography.bodyMedium) }
                    Graph(recent.map { r -> r.memory?.takeIf { it.totalKb > 0 }?.let { (it.totalKb - it.availableKb) * 100f / it.totalKb } ?: 0f }, 100f)
                }
                Usage(model, s, { it.kb.toDouble() }) { bytes(it.kb * 1024) }
            }
            else -> Summary(s.netBytesPerSec?.let { S("copy_speed", bytes(it)) } ?: "—") {
                val values = recent.map { it.netBytesPerSec?.toFloat() ?: 0f }
                Graph(values, (values.maxOrNull() ?: 0f).coerceAtLeast(1f))
            }
        }
    }
}

private fun gbOf(used: Long, total: Long): String {
    val a = used / 1_048_576.0
    val b = total / 1_048_576.0
    return if (b < 10) S("copy_gb_of_small", a, b) else S("copy_gb_of", a, b)
}

@Composable
private fun Gauge(label: String, fraction: Float?, under: String?, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator({ fraction ?: 0f }, Modifier.size(80.dp), color = if ((fraction ?: 0f) >= 0.9f) c.error else c.primary, strokeWidth = 6.dp)
            Text(fraction?.let { S("advanced_percent", (it * 100).toInt()) } ?: "—", style = MaterialTheme.typography.titleLarge)
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(under.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Summary(value: String, body: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium)
            body()
        }
    }
}

/** The last readings, oldest on the left. */
@Composable
private fun Graph(values: List<Float>, max: Float) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        if (values.size < 2) return@Canvas
        val step = size.width / (KEPT - 1)
        fun at(i: Int) = Offset(size.width - (values.lastIndex - i) * step, size.height * (1 - (values[i] / max).coerceIn(0f, 1f)))
        val path = Path().apply {
            moveTo(at(0).x, at(0).y)
            for (i in 1..values.lastIndex) lineTo(at(i).x, at(i).y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
    }
}

private class Used(val name: String, val cpu: Double, val kb: Long)

/** The apps under a summary card, each with a bar against the biggest. */
@Composable
private fun Usage(model: Model, s: Stats, value: (Used) -> Double, text: (Used) -> String) {
    val system = S.own("Android system", "Sistema Android")
    val rows = s.processes.groupBy { it.packageName?.let(model::label) ?: system }
        .map { (name, ps) -> Used(name, ps.sumOf { it.cpuPercent ?: 0.0 }, ps.sumOf { it.rssKb }) }
        .sortedByDescending(value).take(25)
    if (rows.isEmpty()) return
    val max = rows.maxOf(value).coerceAtLeast(1.0)
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (r in rows) Column {
                Row {
                    Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text(r), style = MaterialTheme.typography.titleSmall)
                }
                LinearProgressIndicator({ (value(r) / max).toFloat() }, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** One command at a time on the TV, as the adb shell user. */
@Composable
private fun Shell(model: Model) {
    var command by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    fun run() {
        val line = command.trim()
        val s = model.session ?: return
        if (line.isEmpty() || running) return
        running = true
        command = ""
        model.scope.launch {
            try {
                val result = model.attempt { s.shell("$line 2>&1").output }
                output = ("$ $line\n${result.orEmpty().trimEnd()}\n$output").take(20_000)
            } finally {
                running = false
            }
        }
    }
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                command,
                { command = it },
                Modifier.fillMaxWidth().onKeyEvent { e ->
                    if (e.key != Key.Enter) return@onKeyEvent false
                    if (e.type == KeyEventType.KeyDown) run()
                    true
                },
                placeholder = { Text(S.own("Command, then Enter", "Comando y Enter")) },
                singleLine = true,
            )
            if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (output.isNotEmpty()) SelectionContainer {
                Text(output, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}
