// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.DeviceState
import app.tellyscope.adb.GamepadButton
import app.tellyscope.adb.GamepadReport
import app.tellyscope.adb.RemoteKey
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val END = 280.dp
private val DIMPLE = 208.dp

private enum class Arrow { UP, DOWN, LEFT, RIGHT }

/**
 * The phone's game controller, which a controller plugged into the PC drives too: whatever either
 * holds goes to the TV's virtual gamepad.
 */
@Composable
fun ControllerScreen(model: Model, link: DeviceLink) {
    val state by link.state.collectAsState()
    val stats by link.stats.collectAsState()
    val live = state == DeviceState.ONLINE
    var stick by remember { mutableStateOf(false) }
    var virtual by remember { mutableStateOf<Boolean?>(null) }
    var pc by remember { mutableStateOf<PadState?>(null) }
    var knob by remember { mutableStateOf(IntOffset.Zero) }
    val held = remember { mutableStateMapOf<Any, Boolean>() }
    val c = MaterialTheme.colorScheme

    // What the PC's controller holds, with whatever the mouse holds on screen on top.
    val hard = pc?.let(XInput::report) ?: GamepadReport()
    val screenButtons = GamepadButton.entries.filter { held[it] == true }.sumOf { 1 shl it.bit }
    val screenHat = GamepadReport.hat(held[Arrow.UP] == true, held[Arrow.DOWN] == true, held[Arrow.LEFT] == true, held[Arrow.RIGHT] == true)
    val report = hard.copy(
        buttons = hard.buttons or screenButtons,
        hat = if (screenHat != GamepadReport.HAT_CENTRE) screenHat else hard.hat,
        x = if (knob != IntOffset.Zero) knob.x else hard.x,
        y = if (knob != IntOffset.Zero) knob.y else hard.y,
    )

    val reports = remember(live) { if (live) model.gamepad { virtual = it } else null }
    DisposableEffect(reports) { onDispose { reports?.close() } }
    LaunchedEffect(reports, report) { reports?.trySend(report) }
    LaunchedEffect(Unit) {
        while (true) {
            pc = XInput.read()
            delay(if (pc == null) 500 else 8)
        }
    }

    fun on(bit: Int) = report.buttons and (1 shl bit) != 0
    val arrows = when (report.hat) {
        0 -> setOf(Arrow.UP)
        1 -> setOf(Arrow.UP, Arrow.RIGHT)
        2 -> setOf(Arrow.RIGHT)
        3 -> setOf(Arrow.RIGHT, Arrow.DOWN)
        4 -> setOf(Arrow.DOWN)
        5 -> setOf(Arrow.DOWN, Arrow.LEFT)
        6 -> setOf(Arrow.LEFT)
        7 -> setOf(Arrow.LEFT, Arrow.UP)
        else -> emptySet()
    }

    Surface(Modifier.fillMaxSize(), color = c.surfaceContainerLow) {
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ model.controllerOpen = false }) { Icon(Icons.Default.Close, S("remote_controller_close")) }
                Text("${stats?.model ?: link.host} · ${S("remote_controller")}", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                Segments(listOf(S("remote_controller_stick"), S("remote_dpad")), if (stick) 0 else 1, Modifier.width(220.dp)) {
                    stick = it == 0
                    knob = IntOffset.Zero
                }
            }
            Text(
                if (pc != null) S.own("PC controller connected: play with it", "Mando del PC conectado: juega con él")
                else S.own("No PC controller found (Xbox-style). Connect one by USB or Bluetooth, or click the buttons.", "No hay mando en el PC (tipo Xbox). Conéctalo por USB o Bluetooth, o haz clic en los botones."),
                Modifier.fillMaxWidth().padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (pc != null) c.primary else c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                Chip("LT", report.lt > 30)
                Chip("LB", on(6))
                Chip("RB", on(7))
                Chip("RT", report.rt > 30)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                val scale = minOf(1f, maxHeight / END, maxWidth / (END * 2.6f))
                fun Dp.s() = this * scale
                val band = c.surfaceContainer
                Box(Modifier.fillMaxWidth().height(END.s())) {
                    Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = END.s() / 2).height(END.s() * 0.72f).background(band))
                    Box(Modifier.align(Alignment.CenterStart).size(END.s()).background(band, CircleShape))
                    Box(Modifier.align(Alignment.CenterEnd).size(END.s()).background(band, CircleShape))
                }
                Row(Modifier.fillMaxWidth().height(END.s()), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(END.s()), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(DIMPLE.s()).background(c.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                            if (stick) Stick(168.dp.s(), 72.dp.s(), IntOffset(report.x, report.y)) { knob = it }
                            else Cross(52.dp.s(), arrows) { a, down -> held[a] = down }
                        }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        PadKey(false, CircleShape, DpSize(52.dp.s(), 52.dp.s()), onKey = { down -> if (down) model.key(RemoteKey.HOME) }) { Icon(Icons.Outlined.Home, S("remote_home")) }
                        Spacer(Modifier.height(24.dp.s()))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp.s())) {
                            for ((b, label) in listOf(GamepadButton.SELECT to "remote_select", GamepadButton.START to "remote_start")) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PadKey(on(b.bit), RoundedCornerShape(50), DpSize(64.dp.s(), 28.dp.s()), Modifier.rotate(-25f), onKey = { held[b] = it }) {}
                                    Text(S(label), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                                }
                            }
                        }
                        if (virtual == false) Text(
                            S("remote_controller_buttons_only"),
                            Modifier.padding(top = 8.dp).width(240.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Box(Modifier.size(END.s()), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(DIMPLE.s()).background(c.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                            val step = 54.dp.s()
                            // Where the phone's pad puts them.
                            for ((b, at) in listOf(GamepadButton.X to Offset(0f, -1f), GamepadButton.Y to Offset(-1f, 0f), GamepadButton.A to Offset(1f, 0f), GamepadButton.B to Offset(0f, 1f))) {
                                PadKey(
                                    on(b.bit), CircleShape, DpSize(52.dp.s(), 52.dp.s()), Modifier.offset(step * at.x, step * at.y),
                                    primary = b == GamepadButton.A, onKey = { held[b] = it },
                                ) { Text(b.name, style = MaterialTheme.typography.titleMedium) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean) {
    val c = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = if (on) c.primary else c.surfaceContainerHigh, contentColor = if (on) c.onPrimary else c.onSurfaceVariant) {
        Text(label, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PadKey(
    on: Boolean,
    shape: Shape,
    size: DpSize,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onKey: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var down by remember { mutableStateOf(false) }
    val lit = on || down
    Surface(
        modifier.size(size).pointerInput(Unit) {
            detectTapGestures(onPress = {
                down = true
                onKey(true)
                tryAwaitRelease()
                down = false
                onKey(false)
            })
        },
        shape = shape,
        color = if (lit) c.inversePrimary else if (primary) c.primary else c.secondaryContainer,
        contentColor = if (lit) Color.White else if (primary) c.onPrimary else c.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun Cross(arm: Dp, on: Set<Arrow>, arrow: (Arrow, Boolean) -> Unit) {
    val size = DpSize(arm, arm)
    Box(Modifier.size(arm * 3), contentAlignment = Alignment.Center) {
        Box(Modifier.size(arm).background(MaterialTheme.colorScheme.secondaryContainer))
        PadKey(Arrow.UP in on, RoundedCornerShape(12.dp, 12.dp, 0.dp, 0.dp), size, Modifier.align(Alignment.TopCenter), onKey = { arrow(Arrow.UP, it) }) { Icon(Icons.Default.KeyboardArrowUp, S("remote_up")) }
        PadKey(Arrow.DOWN in on, RoundedCornerShape(0.dp, 0.dp, 12.dp, 12.dp), size, Modifier.align(Alignment.BottomCenter), onKey = { arrow(Arrow.DOWN, it) }) { Icon(Icons.Default.KeyboardArrowDown, S("remote_down")) }
        PadKey(Arrow.LEFT in on, RoundedCornerShape(12.dp, 0.dp, 0.dp, 12.dp), size, Modifier.align(Alignment.CenterStart), onKey = { arrow(Arrow.LEFT, it) }) { Icon(Icons.Default.KeyboardArrowLeft, S("remote_left")) }
        PadKey(Arrow.RIGHT in on, RoundedCornerShape(0.dp, 12.dp, 12.dp, 0.dp), size, Modifier.align(Alignment.CenterEnd), onKey = { arrow(Arrow.RIGHT, it) }) { Icon(Icons.Default.KeyboardArrowRight, S("remote_right")) }
    }
}

/** The left stick: drag the knob; [at] is where it is, from either the mouse or the PC's controller. */
@Composable
private fun Stick(well: Dp, knobSize: Dp, at: IntOffset, onMove: (IntOffset) -> Unit) {
    val c = MaterialTheme.colorScheme
    val travel = (well - knobSize) / 2
    Box(
        Modifier.size(well).background(c.surfaceContainerHighest, CircleShape).pointerInput(Unit) {
            var from = Offset.Zero
            detectDragGestures(
                onDragStart = { from = Offset.Zero },
                onDragEnd = { onMove(IntOffset.Zero) },
                onDragCancel = { onMove(IntOffset.Zero) },
            ) { change, amount ->
                change.consume()
                from += amount
                val max = travel.toPx()
                val length = from.getDistance()
                val v = if (length > max) from * (max / length) else from
                onMove(IntOffset((v.x / max * 127).roundToInt(), (v.y / max * 127).roundToInt()))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset(travel * (at.x / 127f), travel * (at.y / 127f)).size(knobSize).background(c.primary, CircleShape))
    }
}
