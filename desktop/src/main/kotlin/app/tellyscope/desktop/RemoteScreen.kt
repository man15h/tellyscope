// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.Action
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.DeviceState
import app.tellyscope.adb.HidDevice
import app.tellyscope.adb.Remote
import app.tellyscope.adb.RemoteKey
import kotlinx.coroutines.delay

private enum class Mode(val label: String, val line: String) {
    DPad("remote_dpad", "remote_mode_dpad_line"),
    Touchpad("remote_touchpad", "remote_mode_touchpad_line"),
    Pointer("remote_pointer", "remote_mode_pointer_line"),
}

private val KEYBOARD = mapOf(
    Key.DirectionUp to RemoteKey.UP,
    Key.DirectionDown to RemoteKey.DOWN,
    Key.DirectionLeft to RemoteKey.LEFT,
    Key.DirectionRight to RemoteKey.RIGHT,
    Key.Enter to RemoteKey.OK,
    Key.NumPadEnter to RemoteKey.OK,
    Key.Escape to RemoteKey.BACK,
    Key.Backspace to RemoteKey.DEL,
)

private val STREAMING = listOf(
    "com.google.android.youtube.tv", "com.netflix.ninja", "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus",
    "com.spotify.tv.android", "org.jellyfin.androidtv", "com.wbd.stream", "com.plexapp.android", "org.xbmc.kodi",
)

private val DPAD_MIN = 176.dp
private val DPAD_MAX = 288.dp

@Composable
fun RemoteScreen(model: Model, link: DeviceLink) {
    if (model.controllerOpen) {
        ControllerScreen(model, link)
        return
    }
    val state by link.state.collectAsState()
    val stats by link.stats.collectAsState()
    val live = state == DeviceState.ONLINE
    var mode by remember { mutableStateOf(Mode.DPad) }
    var keyboard by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val c = MaterialTheme.colorScheme

    LaunchedEffect(mode, keyboard) { if (!keyboard) focus.requestFocus() }
    LaunchedEffect(live) {
        if (live) model.warmUp()
        while (live) {
            model.refreshNowPlaying()
            delay(4_000)
        }
    }

    Surface(Modifier.fillMaxSize(), color = c.surfaceContainerLow) {
        Box(
            // Not preview: the text box keeps its own arrows, Enter and Backspace.
            Modifier.fillMaxSize().onKeyEvent { event ->
                val mapped = KEYBOARD[event.key] ?: return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) model.key(mapped)
                true
            }.focusRequester(focus).focusable(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.fillMaxSize().widthIn(max = 480.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Header(model, stats?.model ?: link.host, S("copy_state_" + state.name.lowercase()), live, mode, onMode = { mode = it })
                Column(
                    Modifier.weight(1f).fillMaxWidth().alpha(if (live) 1f else 0.38f),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        when (mode) {
                            Mode.DPad -> DPad(model, live, minOf(maxWidth, maxHeight).coerceIn(DPAD_MIN, DPAD_MAX))
                            Mode.Touchpad -> Touchpad(model)
                            Mode.Pointer -> Pointer(model)
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RoundKey(model, RemoteKey.BACK, live, Modifier.align(Alignment.CenterStart)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, S("remote_back")) }
                        RoundKey(model, RemoteKey.HOME, live, size = 80.dp, color = c.secondaryContainer) { Icon(Icons.Outlined.Home, S("remote_home"), Modifier.size(32.dp)) }
                        RoundKey(model, RemoteKey.MENU, live, Modifier.align(Alignment.CenterEnd)) { Icon(Icons.Default.Menu, S("remote_menu")) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundKey(model, RemoteKey.MUTE, live) { Icon(RemoteIcons.VolumeOff, S("remote_mute")) }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            KeySurface(model, RemoteKey.VOLUME_DOWN, live, RoundedCornerShape(32.dp, 4.dp, 4.dp, 32.dp), c.secondaryContainer, Modifier.weight(1f).height(64.dp)) {
                                Icon(RemoteIcons.VolumeDown, S("remote_volume_down"))
                            }
                            KeySurface(model, RemoteKey.VOLUME_UP, live, RoundedCornerShape(4.dp, 32.dp, 32.dp, 4.dp), c.secondaryContainer, Modifier.weight(1f).height(64.dp)) {
                                Icon(RemoteIcons.VolumeUp, S("remote_volume_up"))
                            }
                        }
                        Surface(onClick = { keyboard = !keyboard }, modifier = Modifier.size(64.dp), shape = CircleShape, color = c.surfaceContainerHigh) {
                            Box(contentAlignment = Alignment.Center) { Icon(RemoteIcons.Keyboard, S("remote_type_label")) }
                        }
                    }
                    if (keyboard) Keyboard(model)
                }
                Spacer(Modifier.height(16.dp))
                NowPlayingCard(model)
                AppButtons(model, live)
            }
            SnackbarHost(model.snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun Header(model: Model, name: String, state: String, live: Boolean, mode: Mode, onMode: (Mode) -> Unit) {
    var modes by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var restart by remember { mutableStateOf(false) }
    var off by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ model.remoteOpen = false }) { Icon(Icons.Default.Close, S.own("Close", "Cerrar")) }
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Box {
            IconButton({ modes = true }, enabled = live) { Icon(if (mode == Mode.DPad) RemoteIcons.Gamepad else RemoteIcons.TouchApp, S("remote_mode_button", S(mode.label))) }
            DropdownMenu(modes, { modes = false }) {
                for (m in Mode.entries) ModeItem(S(m.label), S(m.line)) { modes = false; onMode(m) }
                ModeItem(S("remote_controller"), S("remote_mode_controller_line")) { modes = false; model.controllerOpen = true }
            }
        }
        Box {
            IconButton({ menu = true }, enabled = live) { Icon(Icons.Default.MoreVert, S("tabs_more_options")) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    { Text(if (off) S.own("Screen on", "Encender pantalla") else S.own("Screen off", "Apagar pantalla")) },
                    { menu = false; model.screen(off); off = !off },
                )
                DropdownMenuItem({ Text(S("remote_restart")) }, { menu = false; restart = true })
            }
        }
    }
    if (restart) ConfirmDialog(
        S("remote_restart"),
        S.own("The TV restarts now. Whatever is playing stops.", "La TV se reinicia ahora. Lo que se esté reproduciendo se detiene."),
        S("remote_restart"),
        onConfirm = model::restart,
        onDismiss = { restart = false },
    )
}

@Composable
private fun ModeItem(title: String, line: String, onClick: () -> Unit) {
    DropdownMenuItem(
        {
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(title)
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        onClick,
    )
}

/** One remote key: sent on the press, and again while it's held if it repeats. */
@Composable
private fun KeySurface(
    model: Model,
    key: RemoteKey,
    enabled: Boolean,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var down by remember { mutableStateOf(false) }
    val held by rememberUpdatedState(down)
    Surface(
        modifier.pointerInput(key, enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures(onPress = {
                down = true
                model.hold(key) { down && held }
                tryAwaitRelease()
                down = false
            })
        },
        shape = shape,
        color = if (down) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else color,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun RoundKey(
    model: Model,
    key: RemoteKey,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    icon: @Composable () -> Unit,
) = KeySurface(model, key, enabled, CircleShape, color, modifier.size(size), icon)

@Composable
private fun DPad(model: Model, enabled: Boolean, size: Dp) {
    val scale = size / DPAD_MAX
    val c = MaterialTheme.colorScheme
    Surface(Modifier.size(size), shape = CircleShape, color = c.surfaceContainerHigh) {
        Box {
            val arrow = Modifier.size(80.dp * scale)
            val glyph = Modifier.size(40.dp * scale)
            KeySurface(model, RemoteKey.UP, enabled, CircleShape, Color.Transparent, arrow.align(Alignment.TopCenter)) { Icon(Icons.Default.KeyboardArrowUp, S("remote_up"), glyph) }
            KeySurface(model, RemoteKey.DOWN, enabled, CircleShape, Color.Transparent, arrow.align(Alignment.BottomCenter)) { Icon(Icons.Default.KeyboardArrowDown, S("remote_down"), glyph) }
            KeySurface(model, RemoteKey.LEFT, enabled, CircleShape, Color.Transparent, arrow.align(Alignment.CenterStart)) { Icon(Icons.Default.KeyboardArrowLeft, S("remote_left"), glyph) }
            KeySurface(model, RemoteKey.RIGHT, enabled, CircleShape, Color.Transparent, arrow.align(Alignment.CenterEnd)) { Icon(Icons.Default.KeyboardArrowRight, S("remote_right"), glyph) }
            // OK is the one filled key.
            KeySurface(model, RemoteKey.OK, enabled, CircleShape, c.primary, Modifier.size(112.dp * scale).align(Alignment.Center)) {}
        }
    }
}

/** A drag moves the TV's focus, one arrow for every stretch of it; a click is OK. */
@Composable
private fun Touchpad(model: Model) {
    val c = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { model.key(RemoteKey.OK) } }
            .pointerInput(Unit) {
                var moved = Offset.Zero
                val step = 40.dp.toPx()
                detectDragGestures(onDragStart = { moved = Offset.Zero }) { change, amount ->
                    change.consume()
                    moved += amount
                    val across = kotlin.math.abs(moved.x) > kotlin.math.abs(moved.y)
                    val far = if (across) moved.x else moved.y
                    if (kotlin.math.abs(far) >= step) {
                        model.key(if (across) (if (far > 0) RemoteKey.RIGHT else RemoteKey.LEFT) else (if (far > 0) RemoteKey.DOWN else RemoteKey.UP))
                        moved = Offset.Zero
                    }
                }
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = c.surfaceContainerHigh,
    ) {
        PadHint(S("remote_touchpad_swipe"), S("remote_touchpad_tap"))
    }
}

/** Drag to move a real pointer on the TV, click to click, wheel to scroll. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Pointer(model: Model) {
    val c = MaterialTheme.colorScheme
    var move by remember { mutableStateOf(Offset.Zero) }
    var wheel by remember { mutableStateOf(0) }
    var click by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        model.hid(HidDevice.MOUSE)
        onDispose { model.hid(null) }
    }
    // Moves pile up while one is on its way and go together as the next.
    LaunchedEffect(Unit) {
        while (true) {
            val dx = move.x.toInt()
            val dy = move.y.toInt()
            val turns = wheel
            if (click) {
                click = false
                model.mouse(0, 0, 1, 0)
                model.mouse(0, 0, 0, 0)
            }
            if (dx != 0 || dy != 0 || turns != 0) {
                move -= Offset(dx.toFloat(), dy.toFloat())
                wheel = 0
                model.mouse(dx, dy, 0, turns)
            }
            delay(8)
        }
    }
    Surface(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { click = true } }
            .pointerInput(Unit) {
                detectDragGestures { change, amount ->
                    change.consume()
                    move += amount * 1.5f
                }
            }
            .onPointerEvent(PointerEventType.Scroll) { e -> wheel -= e.changes.first().scrollDelta.y.toInt() },
        shape = MaterialTheme.shapes.extraLarge,
        color = c.surfaceContainerHigh,
    ) {
        PadHint(if (model.uhid == false) S("remote_pointer_refused") else S("remote_pointer_drag"), S("remote_pointer_tap"))
    }
}

@Composable
private fun PadHint(title: String, line: String) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Keyboard(model: Model) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val send = {
        if (Remote.sendable(text)) {
            model.type(text)
            text = ""
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            text,
            { text = it },
            Modifier.weight(1f).focusRequester(focus).onKeyEvent { e ->
                if (e.key != Key.Enter) return@onKeyEvent false
                if (e.type == KeyEventType.KeyDown) send()
                true
            },
            label = { Text(S("remote_type_label")) },
            singleLine = true,
        )
        FilledTonalButton(send, enabled = Remote.sendable(text)) { Text(S("remote_send")) }
    }
}

@Composable
private fun NowPlayingCard(model: Model) {
    val now = model.nowPlaying?.takeIf { !it.idle } ?: return
    val c = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            model.apps?.firstOrNull { it.packageName == now.packageName }?.let {
                AppIcon(it)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(now.title ?: model.label(now.packageName), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.artist ?: model.label(now.packageName), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
            }
            IconButton({ model.key(RemoteKey.PREVIOUS) }) { Icon(RemoteIcons.SkipPrevious, S("remote_previous")) }
            IconButton({ model.key(RemoteKey.PLAY_PAUSE) }) {
                Icon(if (now.playing) RemoteIcons.Pause else Icons.Default.PlayArrow, S(if (now.playing) "remote_pause" else "remote_play"))
            }
            IconButton({ model.key(RemoteKey.NEXT) }) { Icon(RemoteIcons.SkipNext, S("remote_next")) }
        }
    }
}

/** The streaming apps on this TV, then a key to open any app. */
@Composable
private fun AppButtons(model: Model, live: Boolean) {
    var all by remember { mutableStateOf(false) }
    val apps = model.apps.orEmpty()
    val streaming = STREAMING.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg && it.enabled } }.take(3)
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (app in streaming) {
            Surface(onClick = { model.act(Action.OPEN, app) }, enabled = live, modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape, color = c.surfaceContainerHigh) {
                Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(app.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Surface(onClick = { all = true }, enabled = live, modifier = Modifier.size(48.dp), shape = CircleShape, color = c.secondaryContainer) {
            Box(contentAlignment = Alignment.Center) { Icon(TabIcons.Apps, S("tabs_apps")) }
        }
    }
    if (all) AlertDialog(
        onDismissRequest = { all = false },
        title = { Text(S("tabs_apps")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (app in apps.filter { it.opens && it.enabled }.sortedBy { it.label.lowercase() }) {
                    Row(
                        Modifier.fillMaxWidth().clickable { all = false; model.act(Action.OPEN, app) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app)
                        Spacer(Modifier.width(12.dp))
                        Text(app.label)
                    }
                }
            }
        },
        confirmButton = { TextButton({ all = false }) { Text(S("device_cancel")) } },
    )
}
