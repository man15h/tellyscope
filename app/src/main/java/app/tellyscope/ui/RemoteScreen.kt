// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import app.tellyscope.data.Png
import app.tellyscope.data.SharedLists
import app.tellyscope.data.RemoteButtons
import app.tellyscope.data.StreamingService
import app.tellyscope.adb.GamepadReport
import app.tellyscope.adb.HidDevice
import app.tellyscope.adb.NowPlaying
import app.tellyscope.adb.RemoteKey
import app.tellyscope.data.RemotePad
import app.tellyscope.data.AppInfo
import app.tellyscope.data.AppNames
import app.tellyscope.data.DeviceState
import app.tellyscope.data.Dock
import app.tellyscope.data.Docked
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.tellyscope.data.Device
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.tellyscope.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.lerp
import app.tellyscope.data.UiText
import app.tellyscope.data.resolve

data class RemoteActions(
    /** Suspends until the TV answers, so a held key never queues up presses. False when it didn't take the key. */
    val press: suspend (RemoteKey) -> Boolean = { true },
    /** A media key for the card of the app playing behind the one in front, which would take a plain [press]. */
    val pressFor: suspend (String, RemoteKey) -> Boolean = { _, key -> press(key) },
    /** [press] for the repeats of a key held down. */
    val repeat: suspend (RemoteKey) -> Boolean = press,
    /** Returns why the text can't be typed, or null once it's sent. */
    val type: (String) -> UiText? = { null },
    val reboot: () -> Unit = {},
    val sleep: () -> Unit = {},
    val powerOff: () -> Unit = {},
    val back: () -> Unit = {},
    /** A restart running late: try the TV again and wait another minute. */
    val retryRestart: () -> Unit = {},
    /** Give up waiting for a restart that never came back. */
    val stopWaiting: () -> Unit = {},
    val launch: (Docked) -> Unit = {},
    val setDock: (List<Docked>) -> Unit = {},
    /** Turns the TV's picture off (true) or back on (false). */
    val screenOff: (Boolean) -> Unit = {},
    /** The first-visit tip on Screen off was shown. */
    val screenOffTipSeen: () -> Unit = {},
    /** The first-visit tip on the mode button was tapped away. */
    val modeTipSeen: () -> Unit = {},
    /** Read whether the TV's volume is fixed over HDMI, into [UiState.volumeFixed]. */
    val checkVolume: () -> Unit = {},
    /** Reads what the TV plays into [UiState.nowPlaying] while true, as the Remote opens; stops with false. */
    val watchPlaying: (Boolean) -> Unit = {},
    /** Opens the app (a package name) on its search for the words; returns why it can't, or null once it's sent. */
    val search: (String, String) -> UiText? = { _, _ -> null },
    /** What goes in the D-pad's place, kept for this phone. */
    val pad: (RemotePad) -> Unit = {},
    /** The game controller's ✕: back to the Remote. */
    val closeController: () -> Unit = {},
    /** Ask whether the TV allows a virtual mouse and gamepad, into [UiState.uhid]. */
    val checkUhid: () -> Unit = {},
    /** Adds the virtual mouse or gamepad to the TV, or takes it away with null. */
    val hid: (HidDevice?) -> Unit = {},
    /** Moves the TV's pointer by dx, dy with buttons held and wheel notches; false when the TV didn't take it. */
    val mouse: suspend (Int, Int, Int, Int) -> Boolean = { _, _, _, _ -> true },
    /** Sets the virtual gamepad. */
    val gamepad: suspend (GamepadReport) -> Boolean = { true },
    /** A gamepad key down (true) or up, on a TV without the virtual gamepad. */
    val gamepadKey: suspend (Int, Boolean) -> Boolean = { _, _ -> true },
)

/** A held key repeats after this, then every [REPEAT_EVERY_MS], or slower if the TV is slower. */
private const val REPEAT_AFTER_MS = 400L

/** Android's own key repeat rate. The key helper answers in about 20 ms, which would skip whole lists. */
internal const val REPEAT_EVERY_MS = 50L

/**
 * One [press], then [repeat]s while [held] for keys that repeat. Stops at the first key the TV
 * didn't take (refused, dropped, or no TV selected).
 */
internal suspend fun repeatWhileHeld(
    key: RemoteKey,
    held: () -> Boolean,
    nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
    repeat: (suspend (RemoteKey) -> Boolean)? = null,
    press: suspend (RemoteKey) -> Boolean,
) {
    if (!press(key) || !key.repeats) return
    val again = repeat ?: press
    delay(REPEAT_AFTER_MS)
    var last = nowMs()
    while (held() && again(key)) {
        delay((REPEAT_EVERY_MS - (nowMs() - last)).coerceAtLeast(0))
        last = nowMs()
    }
}

/** The D-pad's comfortable minimum: the hint and the gaps go first, and it only shrinks past this when nothing else is left. */
private val DPAD_MIN = 176.dp
private val DPAD_MAX = 288.dp
private val POWER_KEY = 48.dp

/** Whether a round [POWER_KEY] in a corner of a [width] by [height] box clears the round D-pad, [pad] across, in its middle by 8 dp. All in dp. */
internal fun cornersClear(width: Float, height: Float, pad: Float): Boolean {
    val key = POWER_KEY.value
    return hypot((width - key) / 2, (height - key) / 2) >= (pad + key) / 2 + 8
}

/** Shorter than this, mute and volume move beside the D-pad, into room it leaves empty, instead of a row under it. */
private const val SHORT_PHONE_DP = 760

/**
 * The remote, as a sheet over the TV's page with the ⋮ sheet's header. It never scrolls, which would
 * fight the drag that closes it: the D-pad takes the height that's left, so a short phone, large text
 * or the keyboard shrink it instead of pushing the buttons off-screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen(
    state: UiState,
    actions: RemoteActions,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val device = state.selected ?: return
    val restart = state.restarting[device.id]
    val live = device.state == DeviceState.Online && restart == null
    val screenOff = device.id in state.screenOff
    // Android 14 moved the call that turns the picture off out of the shell's reach.
    val screenControl = (device.android?.substringBefore('.')?.toIntOrNull() ?: 0) < 14 || screenOff
    // A box on HDMI with its volume fixed ignores mute and volume: they gray out, with the reason under them.
    LaunchedEffect(device.id, live) { if (live) { actions.checkVolume(); actions.checkUhid() } }
    val volumeFixed = live && device.id in state.volumeFixed
    val volume = live && !volumeFixed
    val volumeAlpha = if (volumeFixed) Modifier.alpha(0.38f) else Modifier
    var confirmReboot by rememberSaveable { mutableStateOf(false) }
    if (confirmReboot) RebootDialog(onRestart = { confirmReboot = false; actions.reboot() }, onDismiss = { confirmReboot = false })
    var confirmPowerOff by rememberSaveable { mutableStateOf(false) }
    if (confirmPowerOff) PowerOffDialog(onPowerOff = { confirmPowerOff = false; actions.powerOff() }, onDismiss = { confirmPowerOff = false })
    // Hide keeps a restart in the header; the dialog comes back when the wait moves on, or on a tap there.
    val stage = restart?.let { "${it.since}/${it.waitFrom}/${it.phase(state.clock())}" }
    var hidden by rememberSaveable { mutableStateOf<String?>(null) }
    if (restart != null && hidden != stage) {
        RestartDialog(
            restart, state.clock(), name(device),
            onHide = { hidden = stage },
            onRetry = actions.retryRestart,
            onStop = actions.stopWaiting,
        )
    }
    // Set once the D-pad hits its floor, and cleared once there's room for the hint again.
    var tight by remember { mutableStateOf(false) }
    // While typing, the keyboard needs the room: volume, the hint and the buttons step aside for the D-pad,
    // and back, home and menu shrink.
    val typing = WindowInsets.isImeVisible
    // The text box in window coordinates, so a tap on it (or its ⌫ and Send) keeps the keyboard up.
    var field by remember { mutableStateOf(Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val rowGap = if (tight || typing) 12.dp else 20.dp
    val short = LocalConfiguration.current.screenHeightDp < SHORT_PHONE_DP
    val cap = RemoteButtons.cap(LocalConfiguration.current.screenWidthDp)
    var editing by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // The text box shows only once the keyboard key opens it, and goes again with the phone's keyboard.
    var keyboard by rememberSaveable { mutableStateOf(false) }
    var keyboardShown by remember { mutableStateOf(false) }
    LaunchedEffect(typing) {
        if (typing) keyboardShown = true
        else if (keyboardShown) { keyboardShown = false; keyboard = false }
    }
    // A swipe pad can't be explored by touch, so TalkBack always gets the D-pad.
    val talkBack = talkBackOn()
    // Null until asked; a TV that refused gets the D-pad in Pointer's place.
    val uhid = state.uhid[device.id]
    val pad = when {
        talkBack -> RemotePad.DPAD
        state.pad == RemotePad.POINTER && uhid == false -> RemotePad.DPAD
        else -> state.pad
    }
    if (pad == RemotePad.CONTROLLER) {
        GameController(name(device), live, uhid == true, uhid != false, state.keyHaptics, actions)
        return
    }
    if (editing) ButtonsSheet(state.device.dock, state.device.apps, cap, actions.setDock, onDismiss = { editing = false })
    val services = SharedLists.state.collectAsState().value.streaming
    val streamingApps = remember(state.device.apps, services) { RemoteButtons.streamingApps(state.device.apps, services) }
    // Read only while the Remote is open on a TV that answers.
    DisposableEffect(device.id, live) {
        actions.watchPlaying(live)
        onDispose { actions.watchPlaying(false) }
    }
    val playing = if (live) state.nowPlaying[device.id] else null
    // The app whose player is open, by package, so it closes when another app takes the card.
    var player by rememberSaveable { mutableStateOf<String?>(null) }
    val playingApp = playing?.let { now -> state.device.apps.firstOrNull { it.packageName == now.packageName } }
    val extras = playing?.let { now -> state.playerExtras[device.id]?.takeIf { it.packageName == now.packageName } }
    // Art read for the title before stays off the next one until its own is in.
    val artBytes = extras?.takeIf { it.title == playing?.title }?.art
    val art = remember(artBytes) { artBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    val searchable = extras?.searchable == true
    // A second card for the app playing or paused behind an idle or paused one in front.
    val behind = playing?.behind
    val behindApp = behind?.let { b -> state.device.apps.firstOrNull { it.packageName == b.packageName } }
    val behindBytes = behind?.let { b -> state.behindExtras[device.id]?.takeIf { it.packageName == b.packageName && it.title == b.title }?.art }
    val behindArt = remember(behindBytes) { behindBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    val behindSearchable = behind?.let { b -> state.behindExtras[device.id]?.takeIf { it.packageName == b.packageName }?.searchable } == true
    // Its keys go to it, not to the app in front; so do the first card's when its app isn't in front.
    val behindPackage = behind?.packageName
    val pressBehind: suspend (RemoteKey) -> Boolean = { key -> if (behindPackage != null) actions.pressFor(behindPackage, key) else actions.press(key) }
    val awayPackage = playing?.takeIf { it.away }?.packageName
    val pressPlaying: suspend (RemoteKey) -> Boolean = { key -> if (awayPackage != null) actions.pressFor(awayPackage, key) else actions.press(key) }
    val opened = listOfNotNull(playing, behind).firstOrNull { it.packageName == player }
    // A player that leaves the card under it closes it, so it doesn't come back unasked with the next video.
    LaunchedEffect(opened == null) { if (opened == null) player = null }
    if (picking) OpenAppSheet(name(device), streamingApps, services, onOpen = { picking = false; actions.launch(Docked(it.packageName, it.label)) }, onDismiss = { picking = false })

    // The handle and the sheet's insets sit inside the content, so the open player's dimming reaches every edge.
    ModalBottomSheet(
        onDismissRequest = actions.back,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) { PlayerTransitions {
        val insets = BottomSheetDefaults.modalWindowInsets
        // The sheet is its own window, so the text box's focus lives here, not in the screen's.
        val focus = LocalFocusManager.current
        // A tap on empty space puts the keyboard away once the finger lifts. Keys and buttons consume
        // their lift, so the D-pad can move through results with the keyboard still up. Never consumed here.
        Box(
            Modifier.fillMaxSize()
                .onGloballyPositioned { origin = it.positionInWindow() }
                .pointerInput(typing) {
                    if (!typing) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (field.contains(origin + down.position)) return@awaitEachGesture
                        // Read the lift ourselves: waitForUpOrCancellation(Final) awaits one more Final event as its
                        // consume check, so on a still tap it swallows the up and never returns.
                        // Consumed means something else took it (a key, a button, a drag of the sheet): leave the keyboard be.
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: continue
                            if (change.isConsumed) break
                            if (change.changedToUp()) { focus.clearFocus(); break }
                        }
                    }
                },
        ) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(insets).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BottomSheetDefaults.DragHandle()
                RemoteHeader(state, device, restart, screenOff, onRestartTap = { hidden = null }) {
                    // The mode button, left out while TalkBack keeps the D-pad. Its tip comes first, then Screen off's.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!talkBack) ModeButton(pad, pointer = uhid != false, onPick = actions.pad, tip = state.modeTip, onTipSeen = actions.modeTipSeen)
                        HeaderMenu(screenControl, screenOff, live, showTip = state.screenOffTip && (talkBack || !state.modeTip), actions, onRestart = { confirmReboot = true }, onPowerOff = { confirmPowerOff = true }, onButtons = { editing = true })
                    }
                }
                // Once the D-pad is full size, the height left over is shared out evenly above, between and
                // under the rows, rather than pooling around the pad.
                CompositionLocalProvider(LocalKeyHaptics provides state.keyHaptics) { Column(
                    Modifier.weight(1f).alpha(if (live) 1f else 0.38f),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val padRow = if (pad == RemotePad.DPAD) Modifier.weight(1f, fill = false).heightIn(max = DPAD_MAX + 24.dp) else Modifier.weight(1f)
                    Row(padRow.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Mute over the keyboard key, matching the rocker on the other side.
                        if (short) Column(Modifier.width(56.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            RoundKey(RemoteKey.MUTE, stringResource(R.string.remote_mute), volume, actions.press, volumeAlpha, size = 56.dp) { Icon(RemoteIcons.VolumeOff, null) }
                            KeyboardKey(live, size = 56.dp) { keyboard = true }
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            val room = minOf(maxWidth, maxHeight)
                            val cramped = room < DPAD_MIN
                            val hintFits = room >= DPAD_MIN + 24.dp
                            LaunchedEffect(cramped, hintFits) { if (cramped) tight = true else if (hintFits) tight = false }
                            // 12 dp clear above and below while there's room; the gap gives way before the pad does,
                            // and the pad never outgrows its box, so it can't overlap the header or the keys.
                            val padSize = (room - 24.dp).coerceIn(DPAD_MIN, DPAD_MAX).coerceAtMost(room)
                            when (pad) {
                                RemotePad.TOUCHPAD -> Touchpad(live, actions.press, Modifier.fillMaxSize().padding(vertical = 12.dp))
                                RemotePad.POINTER -> Pointer(live, actions.hid, actions.mouse, Modifier.fillMaxSize().padding(vertical = 12.dp))
                                else -> DPad(live, actions.press, padSize)
                            }
                            // Sleep and Power off in the corners above the D-pad, only where they clear it;
                            // otherwise (and always) they stay in the ⋮ menu.
                            val clear = cornersClear(maxWidth.value, maxHeight.value, padSize.value)
                            if (pad != RemotePad.TOUCHPAD && pad != RemotePad.POINTER && clear) {
                                PowerKey(RemoteIcons.Bedtime, Copy.REMOTE_SLEEP.resolve(), live, Modifier.align(Alignment.TopStart)) { actions.sleep() }
                                PowerKey(RemoteIcons.PowerOff, Copy.REMOTE_POWER_OFF.resolve(), live, Modifier.align(Alignment.TopEnd)) { confirmPowerOff = true }
                            }
                        }
                        // Up above down, like the rocker on the side of a real remote.
                        if (short) Column(Modifier.width(56.dp).then(volumeAlpha), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val (outer, inner) = 28.dp to 4.dp
                            val tall = Modifier.fillMaxWidth().height(72.dp)
                            KeySurface(
                                RemoteKey.VOLUME_UP, stringResource(R.string.remote_volume_up), volume, actions.press, RoundedCornerShape(outer, outer, inner, inner),
                                MaterialTheme.colorScheme.secondaryContainer, tall, repeat = actions.repeat,
                            ) { Icon(RemoteIcons.VolumeUp, null) }
                            KeySurface(
                                RemoteKey.VOLUME_DOWN, stringResource(R.string.remote_volume_down), volume, actions.press, RoundedCornerShape(inner, inner, outer, outer),
                                MaterialTheme.colorScheme.secondaryContainer, tall, repeat = actions.repeat,
                            ) { Icon(RemoteIcons.VolumeDown, null) }
                        }
                    }
                    // While typing these shrink so the D-pad keeps its room; 48 dp is still a full touch target.
                    val side = if (typing) 48.dp else 64.dp
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RoundKey(RemoteKey.BACK, stringResource(R.string.remote_back), live, actions.press, Modifier.align(Alignment.CenterStart), size = side) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                        RoundKey(RemoteKey.HOME, stringResource(R.string.remote_home), live, actions.press, size = if (typing) 56.dp else 80.dp, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Outlined.Home, null, Modifier.size(if (typing) 24.dp else 32.dp))
                        }
                        RoundKey(RemoteKey.MENU, stringResource(R.string.remote_menu), live, actions.press, Modifier.align(Alignment.CenterEnd), size = side) { Icon(Icons.Default.Menu, null) }
                    }
                    // Beside the D-pad on a short phone, the volume keys have no row of their own: the reason goes under this one.
                    if (volumeFixed && short && !typing) VolumeFixedLine()
                    }
                    if (!typing && !short) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(rowGap))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundKey(RemoteKey.MUTE, stringResource(R.string.remote_mute), volume, actions.press, volumeAlpha) { Icon(RemoteIcons.VolumeOff, null) }
                        // One split pill: two halves of the same key, so the gap stays narrow.
                        Row(Modifier.weight(1f).then(volumeAlpha), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val (outer, inner) = 32.dp to 4.dp
                            KeySurface(
                                RemoteKey.VOLUME_DOWN, stringResource(R.string.remote_volume_down), volume, actions.press, RoundedCornerShape(outer, inner, inner, outer),
                                MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f).height(64.dp), repeat = actions.repeat,
                            ) { Icon(RemoteIcons.VolumeDown, null) }
                            KeySurface(
                                RemoteKey.VOLUME_UP, stringResource(R.string.remote_volume_up), volume, actions.press, RoundedCornerShape(inner, outer, outer, inner),
                                MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f).height(64.dp), repeat = actions.repeat,
                            ) { Icon(RemoteIcons.VolumeUp, null) }
                        }
                        // Typing still works where volume is fixed, so this key never grays with them.
                        KeyboardKey(live) { keyboard = true }
                    }
                    if (volumeFixed) VolumeFixedLine()
                    }
                    if (keyboard) Column {
                        Spacer(Modifier.height(rowGap))
                        Keyboard(
                            live, actions.type, actions.press, hint = !tight, onClose = { keyboard = false },
                            modifier = Modifier.onGloballyPositioned { field = it.boundsInWindow() },
                        )
                        DisposableEffect(Unit) { onDispose { field = Rect.Zero } }
                    }
                } }
                // Under the keys, out of a thumb's way.
                if (!typing) {
                    Spacer(Modifier.height(if (tight) 8.dp else 16.dp))
                    CompositionLocalProvider(LocalKeyHaptics provides state.keyHaptics) {
                        val buttons = @Composable {
                            ButtonsRow(RemoteButtons.shown(state.device.dock, services, cap), state.device.apps, live, actions, appsKey = streamingApps.isNotEmpty(), onEdit = { editing = true }, onApps = { picking = true })
                        }
                        val now = playing
                        // With nothing playing the app row sits in the strip's band, with the dots' room under it,
                        // so no key above moves when playback starts or stops.
                        if (now == null) Column {
                            Box(Modifier.fillMaxWidth().height(PLAYER_HEIGHT), contentAlignment = Alignment.Center) { buttons() }
                            Spacer(Modifier.height(DOTS_HEIGHT))
                        }
                        else PlayerDeck(
                            now.packageName,
                            players = listOfNotNull(
                                { small: Float ->
                                    PlayerCard(now, playingApp, art, live, pressPlaying, searchable, open = opened == now, onOpen = { player = now.packageName }, small = small)
                                },
                                behind?.let { b ->
                                    { small: Float ->
                                        PlayerCard(b, behindApp, behindArt, live, pressBehind, searchable = false, open = opened == b, onOpen = { player = b.packageName }, small = small)
                                    }
                                },
                            ),
                            apps = buttons,
                        )
                    }
                }
            }
            CompositionLocalProvider(LocalKeyHaptics provides state.keyHaptics) {
                val openBehind = opened != null && opened == behind
                PlayerPanel(
                    opened, if (openBehind) behindApp else playingApp, if (openBehind) behindArt else art, live,
                    if (openBehind) pressBehind else pressPlaying,
                    search = opened?.packageName?.takeIf { if (openBehind) behindSearchable else searchable }
                        ?.let { pkg -> { words: String -> actions.search(pkg, words) } },
                    typing = typing, insets = insets, onDismiss = { player = null },
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(insets))
        }
    } }
}

/**
 * The ⋮ sheet's header: the TV, and a second line for its state, a screen that's off or a restart.
 * [menu] sits at its end, centred on the name and its line.
 */
@Composable
private fun RemoteHeader(state: UiState, device: Device, restart: Restart?, screenOff: Boolean, onRestartTap: () -> Unit, menu: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Cookie(device, 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name(device), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                restart != null -> RestartStatus(late = restart.phase(state.clock()) != Restart.Phase.Waiting, onClick = onRestartTap)
                screenOff -> StateLine(Copy.SCREEN_OFF.resolve(), Copy.SCREEN_OFF_WAKE.resolve())
                device.state != DeviceState.Online -> StateLine(Copy.state(device.state).resolve(), Copy.REMOTE_OFFLINE_WAKE.resolve())
                else -> {
                    val health = state.device.snapshot?.let { Copy.health(it, heaviest(it, state.device.apps)).text.resolve() }
                    val line = listOf(makerLine(device), health.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Out by the button's own padding, so the glyph's edge lines up with the keys and buttons below.
        Box(Modifier.offset(x = 12.dp)) { menu() }
    }
}

/** Why mute and volume are gray: the box's volume is fixed over HDMI. Plain text, so TalkBack reads it after the keys. */
@Composable
private fun VolumeFixedLine() {
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.remote_volume_fixed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "**Screen off** · tap any key to wake": the state, then what to do about it. */
@Composable
private fun StateLine(what: String, then: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)) { append(what) }
            append(" · $then")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The four arrows around a big OK, shaped like the remote in the user's other hand; [size] across. */
@Composable
private fun DPad(enabled: Boolean, press: suspend (RemoteKey) -> Boolean, size: Dp = DPAD_MAX) {
    // Every part keeps its share of the full-size pad, so a smaller pad is the same pad, scaled.
    val scale = size / DPAD_MAX
    Surface(Modifier.size(size), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Box {
            val arrow = Modifier.size(80.dp * scale)
            val glyph = Modifier.size(40.dp * scale)
            val tint = MaterialTheme.colorScheme.onSurface
            // Not mirrored: these keys send the TV's left and right, whatever the phone's language.
            KeySurface(RemoteKey.UP, stringResource(R.string.remote_up), enabled, press, CircleShape, Color.Transparent, arrow.align(Alignment.TopCenter)) {
                Icon(Icons.Default.KeyboardArrowUp, null, glyph, tint = tint)
            }
            KeySurface(RemoteKey.DOWN, stringResource(R.string.remote_down), enabled, press, CircleShape, Color.Transparent, arrow.align(Alignment.BottomCenter)) {
                Icon(Icons.Default.KeyboardArrowDown, null, glyph, tint = tint)
            }
            KeySurface(RemoteKey.LEFT, stringResource(R.string.remote_left), enabled, press, CircleShape, Color.Transparent, arrow.align(Alignment.CenterStart)) {
                Icon(Icons.Default.KeyboardArrowLeft, null, glyph, tint = tint)
            }
            KeySurface(RemoteKey.RIGHT, stringResource(R.string.remote_right), enabled, press, CircleShape, Color.Transparent, arrow.align(Alignment.CenterEnd)) {
                Icon(Icons.Default.KeyboardArrowRight, null, glyph, tint = tint)
            }
            KeySurface(
                RemoteKey.OK, stringResource(R.string.remote_ok), enabled, press, CircleShape, MaterialTheme.colorScheme.primary,
                Modifier.size(112.dp * scale).align(Alignment.Center),
            ) {}
        }
    }
}

/** An icon-only key, grey unless it's one of the few that stand out; [label] is what TalkBack reads. */
@Composable
private fun RoundKey(
    key: RemoteKey,
    label: String,
    enabled: Boolean,
    press: suspend (RemoteKey) -> Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    icon: @Composable () -> Unit,
) = KeySurface(key, label, enabled, press, CircleShape, color, modifier.size(size), content = icon)

/** Off in Settings, a key press or a button tap doesn't vibrate. */
private val LocalKeyHaptics = staticCompositionLocalOf { true }

/**
 * One remote key. Not a Button: a held [RemoteKey.repeats] key has to keep sending until the
 * finger lifts, and each repeat waits for the TV to take the last one so nothing piles up.
 */
@Composable
private fun KeySurface(
    key: RemoteKey,
    label: String,
    enabled: Boolean,
    press: suspend (RemoteKey) -> Boolean,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    repeat: suspend (RemoteKey) -> Boolean = press,
    /** Send on lift, and not at all if a drag takes the finger: for a key that sits where a swipe starts. */
    onLift: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    val interactions = remember { MutableInteractionSource() }
    // The gesture below outlives a recomposition, so it reads the latest press: in the player deck
    // a page can change players under it, and a stale one would send the key to the wrong app.
    val pressNow by rememberUpdatedState(press)
    val repeatNow by rememberUpdatedState(repeat)
    Surface(
        shape = shape,
        color = color,
        modifier = modifier
            .clip(shape)
            .indication(interactions, ripple())
            .semantics {
                role = Role.Button
                contentDescription = label
                if (enabled) onClick { scope.launch { press(key) }; true }
            }
            .pointerInput(key, enabled, haptics, onLift) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val p = PressInteraction.Press(down.position)
                    interactions.tryEmit(p)
                    if (onLift) {
                        // Null when the drag around it consumed the move: the swipe only turns the page.
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            up.consume()
                            if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            scope.launch { pressNow(key) }
                            interactions.tryEmit(PressInteraction.Release(p))
                        } else interactions.tryEmit(PressInteraction.Cancel(p))
                        return@awaitEachGesture
                    }
                    if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    var held = true
                    scope.launch { repeatWhileHeld(key, { held }, repeat = repeatNow, press = pressNow) }
                    // Consumed so the Remote knows a key took the tap and keeps the keyboard up.
                    waitForUpOrCancellation()?.consume()
                    held = false
                    interactions.tryEmit(PressInteraction.Release(p))
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * The text box the keyboard key opens: focused at once, so the phone's keyboard comes up under it.
 * [onClose] once it loses focus, a tap outside. The hint shows under it until something is typed,
 * unless [hint] is off on a screen too short for it; as a placeholder it would be cut to half its length.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun Keyboard(
    enabled: Boolean,
    type: (String) -> UiText?,
    press: suspend (RemoteKey) -> Boolean,
    hint: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() {
        error = type(text)?.resolve(context)
        if (error == null) text = ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; error = null },
        enabled = enabled,
        label = { Text(stringResource(R.string.remote_type_label)) },
        supportingText = if (error != null || (hint && text.isEmpty())) ({ Text(error ?: Copy.TYPE_HINT.resolve()) }) else null,
        isError = error != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send() }),
        trailingIcon = {
            Row {
                // A key, not a button: holding it repeats like the D-pad. It deletes on the TV only;
                // the field above is the unsent draft, which the phone's keyboard edits.
                KeySurface(
                    RemoteKey.DEL, Copy.BACKSPACE.resolve(), enabled, press,
                    CircleShape, Color.Transparent, Modifier.size(48.dp),
                ) { Icon(RemoteIcons.Backspace, null, tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f)) }
                IconButton(onClick = ::send, enabled = enabled && text.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.remote_send))
                }
            }
        },
        modifier = modifier.fillMaxWidth().focusRequester(focus).onFocusChanged {
            if (it.isFocused) focused = true else if (focused) onClose()
        },
    )
}

/** TalkBack, or any service that explores by touch, is on; follows it being turned on or off. */
@Composable
private fun talkBackOn(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java) ?: return false
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/** Opens the text box, and with it the phone's keyboard. Not a [RemoteKey]: it sends nothing to the TV. */
@Composable
private fun KeyboardKey(enabled: Boolean, size: Dp = 64.dp, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    Surface(
        onClick = { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() },
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(RemoteIcons.Keyboard, stringResource(R.string.remote_type_label)) }
    }
}

/** Sleep or Power off beside the D-pad: one tap, no repeat. */
@Composable
private fun PowerKey(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    Surface(
        onClick = { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() },
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.size(POWER_KEY),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label) }
    }
}

/**
 * A touchpad swipe's arrow: one press, then repeats while [held], but only once the finger has been
 * still for [REPEAT_AFTER_MS]. A slow swipe still moving past the threshold sends just the one.
 */
internal suspend fun repeatWhileStill(
    key: RemoteKey,
    held: () -> Boolean,
    stillFor: () -> Long,
    press: suspend (RemoteKey) -> Boolean,
) {
    if (!press(key)) return
    while (true) {
        delay(REPEAT_EVERY_MS)
        if (!held()) return
        if (stillFor() >= REPEAT_AFTER_MS && !press(key)) return
    }
}

/** Swipes past this send an arrow; under the touch slop a lift is a tap, and in between nothing. */
private val SWIPE = 40.dp

/** The arrow a swipe of [dx], [dy] sends: whichever way it went furthest. */
internal fun swipeKey(dx: Float, dy: Float): RemoteKey =
    if (abs(dx) >= abs(dy)) (if (dx > 0) RemoteKey.RIGHT else RemoteKey.LEFT) else (if (dy > 0) RemoteKey.DOWN else RemoteKey.UP)

/**
 * The touchpad, in the D-pad's place: a swipe sends one arrow and, held, repeats it like a held
 * D-pad key; a tap sends OK. No pointer: TV apps move a focus highlight, not a cursor. Every
 * change is consumed, so a downward swipe never drags the sheet closed.
 */
@Composable
private fun Touchpad(enabled: Boolean, press: suspend (RemoteKey) -> Boolean, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    val c = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = c.surfaceContainerHigh,
        modifier = modifier.pointerInput(enabled, haptics) {
            if (!enabled) return@pointerInput
            val swipe = SWIPE.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var key: RemoteKey? = null
                var held = true
                var moved = Offset.Zero
                var tapped = false
                // Where the finger last settled, and when it last moved past the slop from there.
                var anchor = down.position
                var movedAt = 0L
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    moved = change.position - down.position
                    if ((change.position - anchor).getDistance() > viewConfiguration.touchSlop) {
                        anchor = change.position
                        movedAt = change.uptimeMillis
                    }
                    // Read before consuming: changedToUp() is false for a consumed change.
                    val up = change.changedToUp()
                    change.consume()
                    if (!change.pressed) { tapped = up; break }
                    if (key == null && moved.getDistance() >= swipe) {
                        val k = swipeKey(moved.x, moved.y).also { key = it }
                        if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        scope.launch { repeatWhileStill(k, { held }, stillFor = { SystemClock.uptimeMillis() - movedAt }, press = press) }
                    }
                }
                held = false
                if (tapped && key == null && moved.getDistance() < viewConfiguration.touchSlop) {
                    if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    scope.launch { press(RemoteKey.OK) }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(RemoteIcons.TouchApp, null, tint = c.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.remote_touchpad_swipe), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            Text(stringResource(R.string.remote_touchpad_tap), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
    }
}

/** Pointer counts per dp of drag: a thumb's sweep across the pad crosses about half a 1080p screen. */
private const val POINTER_SPEED = 3f

/** A two-finger drag this far in dp scrolls one wheel notch. */
private const val WHEEL_DP = 24f

/**
 * Moves and clicks not yet sent to the TV. Moves made while the TV is still taking the last one are
 * added up and go as one, so a slow link never leaves the pointer trailing the finger. Fractions of a
 * count stay for the next send.
 */
private class PointerMoves {
    private var x = 0f
    private var y = 0f
    private var wheel = 0f
    private var clicks = 0
    val ready = Channel<Unit>(Channel.CONFLATED)

    fun move(dx: Float, dy: Float) { x += dx; y += dy; ready.trySend(Unit) }
    fun scroll(notches: Float) { wheel += notches; ready.trySend(Unit) }
    fun click() { clicks++; ready.trySend(Unit) }

    /** Whole counts of x, y and wheel, and the clicks, taken out. */
    fun take(): IntArray {
        val out = intArrayOf(x.toInt(), y.toInt(), wheel.toInt(), clicks)
        x -= out[0]
        y -= out[1]
        wheel -= out[2]
        clicks = 0
        return out
    }
}

/**
 * Pointer, in the D-pad's place: the TV draws its own mouse pointer, for a virtual mouse added while
 * this is on screen and taken away after. Drag moves it, a tap clicks, two fingers scroll. Every change
 * is consumed, so a downward drag never pulls the sheet closed.
 */
@Composable
private fun Pointer(enabled: Boolean, hid: (HidDevice?) -> Unit, mouse: suspend (Int, Int, Int, Int) -> Boolean, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    val c = MaterialTheme.colorScheme
    val moves = remember { PointerMoves() }
    DisposableEffect(enabled) {
        if (enabled) hid(HidDevice.MOUSE)
        onDispose { if (enabled) hid(null) }
    }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            moves.ready.receive()
            val (dx, dy, wheel, clicks) = moves.take()
            if (dx != 0 || dy != 0 || wheel != 0) mouse(dx, dy, 0, wheel)
            repeat(clicks) { mouse(0, 0, 1, 0); mouse(0, 0, 0, 0) }
        }
    }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = c.surfaceContainerHigh,
        modifier = modifier.pointerInput(enabled, haptics) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var travelled = 0f
                var fingers = 1
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    fingers = maxOf(fingers, pressed.size)
                    if (pressed.size >= 2) {
                        // Two fingers: their average move turns the wheel. Up the pad goes down the page, as on a
                        // phone, and a HID wheel turned down is negative, so the move's sign carries over as is.
                        val dy = pressed.map { it.position.y - it.previousPosition.y }.average().toFloat()
                        moves.scroll(dy.toDp().value / WHEEL_DP)
                    } else if (fingers == 1) {
                        event.changes.firstOrNull { it.id == down.id && it.pressed }?.let {
                            val d = it.position - it.previousPosition
                            travelled += d.getDistance()
                            moves.move(d.x.toDp().value * POINTER_SPEED, d.y.toDp().value * POINTER_SPEED)
                        }
                    }
                    event.changes.forEach { it.consume() }
                    if (pressed.isEmpty()) break
                }
                // A tap is one finger that barely moved.
                if (fingers == 1 && travelled < viewConfiguration.touchSlop) {
                    if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    moves.click()
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(AccessIcons.Mouse, null, tint = c.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.remote_pointer_drag), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            Text(stringResource(R.string.remote_pointer_tap), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
    }
}

@Composable
fun RebootDialog(onRestart: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Copy.REBOOT_TITLE.resolve()) },
        text = { Text(Copy.REBOOT_TEXT.resolve()) },
        confirmButton = { Button(onClick = onRestart) { Text(stringResource(R.string.remote_restart)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.remote_cancel)) } },
    )
}

@Composable
fun PowerOffDialog(onPowerOff: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Copy.POWER_OFF_TITLE.resolve()) },
        text = { Text(Copy.POWER_OFF_TEXT.resolve()) },
        confirmButton = { Button(onClick = onPowerOff) { Text(Copy.REMOTE_POWER_OFF.resolve()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.remote_cancel)) } },
    )
}

/** Shown instead of the offline card while a TV restarts: it's expected, not an error. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RestartingCard(restart: Restart, now: Long) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LoadingIndicator(Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.remote_restarting), style = MaterialTheme.typography.titleMedium)
                Text(Copy.restarting((now - restart.since) / 60_000).resolve(), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * A restart from the Remote: waiting for a minute, then late, then, after a Retry's minute,
 * lost. Hide and the first Close leave it waiting in the top bar; the last Close stops waiting.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestartDialog(restart: Restart, now: Long, tvName: String, onHide: () -> Unit, onRetry: () -> Unit, onStop: () -> Unit) {
    val c = MaterialTheme.colorScheme
    when (restart.phase(now)) {
        Restart.Phase.Waiting -> AlertDialog(
            onDismissRequest = onHide,
            // In the dialog's 24 dp icon slot, where the late and lost glyphs take its place.
            icon = { LoadingIndicator(Modifier.size(24.dp)) },
            title = { Text(Copy.RESTARTING_TITLE.resolve()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Copy.RESTARTING_TEXT.resolve())
                    Text(Copy.waitingFor(tvName, now - restart.since).resolve(), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            },
            confirmButton = { Button(onClick = onHide) { Text(stringResource(R.string.remote_hide)) } },
        )
        Restart.Phase.Late -> AlertDialog(
            onDismissRequest = onHide,
            icon = { Icon(RemoteIcons.HourglassTop, contentDescription = null) },
            title = { Text(Copy.RESTART_LATE_TITLE.resolve()) },
            text = { Text(Copy.RESTART_LATE_TEXT.resolve()) },
            confirmButton = { Button(onClick = onRetry) { Text(stringResource(R.string.remote_retry)) } },
            dismissButton = { TextButton(onClick = onHide) { Text(stringResource(R.string.remote_hide)) } },
        )
        Restart.Phase.Lost -> AlertDialog(
            onDismissRequest = onStop,
            icon = { Icon(RemoteIcons.LinkOff, contentDescription = null, tint = c.error) },
            title = { Text(Copy.restartLost(tvName).resolve()) },
            text = { Text(Copy.RESTART_LOST_TEXT.resolve()) },
            confirmButton = { Button(onClick = onRetry) { Text(stringResource(R.string.remote_retry)) } },
            dismissButton = { TextButton(onClick = onStop) { Text(stringResource(R.string.remote_stop_waiting)) } },
        )
    }
}

/**
 * The header's ⋮: Screen off (or on again), Restart TV, then Remote buttons. It drops below the ⋮,
 * so the TV's name stays readable. Explains Screen off on the first visit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeaderMenu(screenControl: Boolean, off: Boolean, live: Boolean, showTip: Boolean, actions: RemoteActions, onRestart: () -> Unit, onPowerOff: () -> Unit, onButtons: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val tip = rememberTooltipState(isPersistent = true)
    LaunchedEffect(showTip, screenControl) {
        if (showTip && screenControl) {
            tip.show()
            actions.screenOffTipSeen()
        }
    }
    Box {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
            tooltip = {
                PlainTooltip {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(Copy.SCREEN_OFF.resolve(), style = MaterialTheme.typography.labelLarge)
                        Text(Copy.SCREEN_OFF_TIP.resolve())
                    }
                }
            },
            state = tip,
            enableUserInput = false,
        ) {
            IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = Copy.MORE.resolve()) }
        }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            if (screenControl) {
                // While the picture is off, the item turns it back on.
                if (off) DropdownMenuItem(
                    text = { Text(Copy.SCREEN_ON.resolve()) },
                    leadingIcon = { Icon(RemoteIcons.Tv, null) },
                    enabled = live,
                    onClick = { open = false; actions.screenOff(false) },
                )
                else DropdownMenuItem(
                    text = { Text(Copy.SCREEN_OFF.resolve()) },
                    leadingIcon = { Icon(RemoteIcons.TvOff, null) },
                    enabled = live,
                    onClick = { open = false; actions.screenOff(true) },
                )
            }
            DropdownMenuItem(
                text = { Text(Copy.REMOTE_RESTART.resolve()) },
                leadingIcon = { Icon(RemoteIcons.RestartAlt, null) },
                enabled = live,
                onClick = { open = false; onRestart() },
            )
            DropdownMenuItem(
                text = { Text(Copy.REMOTE_SLEEP.resolve()) },
                leadingIcon = { Icon(RemoteIcons.Bedtime, null) },
                enabled = live,
                onClick = { open = false; actions.sleep() },
            )
            DropdownMenuItem(
                text = { Text(Copy.REMOTE_POWER_OFF.resolve()) },
                leadingIcon = { Icon(RemoteIcons.PowerOff, null) },
                enabled = live,
                onClick = { open = false; onPowerOff() },
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text(Copy.REMOTE_BUTTONS.resolve()) },
                leadingIcon = { Icon(Icons.Default.Edit, null) },
                onClick = { open = false; onButtons() },
            )
        }
    }
}

/** The header's second line while a restart runs, overdue once [late]; a tap brings its dialog back. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestartStatus(late: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = stringResource(R.string.remote_show_restart), onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (late) {
            Icon(RemoteIcons.HourglassTop, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
        } else {
            LoadingIndicator(Modifier.size(18.dp))
        }
        Text(if (late) Copy.RESTART_LATE_STATUS.resolve() else Copy.RESTARTING_TITLE.resolve(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/**
 * The row under the keys: up to [cap] streaming buttons, sharing it equally, or one pill to pick some,
 * then the Apps key while the TV has a streaming app. A tap opens the service on the TV; holding one opens
 * the picker, as ⋮ › Remote buttons does.
 */
@Composable
private fun ButtonsRow(buttons: List<StreamingService>, apps: List<AppInfo>, enabled: Boolean, actions: RemoteActions, appsKey: Boolean, onEdit: () -> Unit, onApps: () -> Unit) {
    val installed = remember(apps) { apps.mapTo(HashSet()) { it.packageName } }
    Row(Modifier.fillMaxWidth().height(48.dp).alpha(if (enabled) 1f else 0.38f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (buttons.isEmpty()) AddButtons(enabled, onEdit, Modifier.weight(1f))
        buttons.forEach { s ->
            key(s.name) {
                ServiceButton(s, enabled, onOpen = { actions.launch(Docked(s.packageOn(installed), s.name)) }, onHold = onEdit, Modifier.weight(1f))
            }
        }
        if (appsKey) AppsKey(enabled, onApps)
    }
}

/** The key at the end of the row: a tonal pill, 40 dp tall in a 48 dp tall target, that lists the streaming apps to open. */
@Composable
private fun AppsKey(enabled: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        Surface(
            onClick = { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() },
            enabled = enabled,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(width = 56.dp, height = 40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(TabIcons.Apps, contentDescription = Copy.OPEN_AN_APP.resolve(), Modifier.size(24.dp))
            }
        }
    }
}

/**
 * Open an app: the TV's streaming apps ([RemoteButtons.streamingApps]), A to Z, with a search box, each
 * on its brand pill from [services]. A tap opens it on the TV the way a Remote button does, and closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenAppSheet(tv: String, all: List<AppInfo>, services: List<StreamingService>, onOpen: (AppInfo) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val shown = remember(all, q) { all.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = PageMargin).padding(bottom = 8.dp)) {
            Text(Copy.OPEN_AN_APP.resolve(), style = MaterialTheme.typography.titleLarge)
            Text(Copy.openAnAppHint(tv).resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SearchField(
            query, onQuery = { query = it },
            placeholder = stringResource(R.string.tabs_search_apps),
            clear = stringResource(R.string.tabs_clear_search),
            modifier = Modifier.padding(horizontal = PageMargin, vertical = 8.dp),
        )
        LazyColumn(Modifier.padding(bottom = 16.dp)) {
            if (shown.isEmpty() && q.isNotEmpty()) item {
                Text(
                    stringResource(R.string.device_nothing_matches, q),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PageMargin, vertical = 16.dp),
                )
            }
            items(shown, key = { it.packageName }) { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(SHEET_ROW)
                        .clickable(onClickLabel = Copy.OPEN_ON_TV.resolve()) { onOpen(app) }
                        .padding(horizontal = PageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    services.firstOrNull { app.packageName in it.packages }
                        ?.let { ServicePill(it, Modifier.width(SHEET_PILL).height(40.dp)) }
                        ?: AppIcon(app)
                    Spacer(Modifier.width(16.dp))
                    Text(app.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * One streaming button: its pill, 40 dp tall in a 48 dp tall target. Its name is for TalkBack.
 * The ripple is drawn on the pill, inside its shape, not across the whole target.
 */
@Composable
private fun ServiceButton(s: StreamingService, enabled: Boolean, onOpen: () -> Unit, onHold: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKeyHaptics.current
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxHeight()
            .combinedClickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = Copy.OPEN_ON_TV.resolve(),
                onLongClickLabel = Copy.REMOTE_BUTTONS.resolve(),
                onLongClick = { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress); onHold() },
                onClick = { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onOpen() },
            )
            .semantics { contentDescription = s.name },
        contentAlignment = Alignment.Center,
    ) {
        ServicePill(s, Modifier.fillMaxWidth().height(40.dp), interactions)
    }
}

/** Nothing picked yet: an outlined pill the size of a button, the way into the picker. */
@Composable
private fun AddButtons(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, c.outline),
        modifier = modifier.fillMaxHeight(),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Add, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(Copy.REMOTE_BUTTONS.resolve(), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        }
    }
}

/**
 * A service's brand pill, the same colour in both themes like a button on a real remote, drawn by
 * [RemoteButtons.look] against the sheet behind it.
 */
@Composable
private fun ServicePill(s: StreamingService, modifier: Modifier = Modifier, interactions: InteractionSource? = null) {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    val look = RemoteButtons.look(s, c.surfaceContainerLow.toArgb().toLong() and 0xFFFFFFFF, dark)
    // The name stands in until the logo is downloaded, or for good when it can't be.
    val logo = produceState<ImageBitmap?>(null, s.logo) {
        value = SharedLists.logo(s.logo)?.let(Png::decode)?.asImageBitmap()
    }.value
    val fill = look.fill2?.let { Brush.linearGradient(listOf(Color(look.fill), Color(it))) } ?: SolidColor(Color(look.fill))
    Box(
        modifier
            .clip(CircleShape)
            .background(fill)
            .then(if (look.outline) Modifier.border(1.dp, c.outline, CircleShape) else Modifier)
            .then(if (interactions != null) Modifier.indication(interactions, ripple()) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            // Drawn at four times its size in dp.
            Image(
                logo, contentDescription = null,
                modifier = Modifier.size((logo.width / 4f).dp, (logo.height / 4f).dp),
                colorFilter = look.ink?.let { ColorFilter.tint(Color(it)) },
            )
        } else {
            Text(s.name, style = MaterialTheme.typography.labelLarge, color = Color(look.ink ?: RemoteButtons.WHITE), maxLines = 1)
        }
    }
}

/**
 * Which services get a button, and in what order: ticked ones first, dragged by their handle to
 * reorder, then the rest by group. Past [cap] the others wait for one to be unticked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ButtonsSheet(dock: List<Docked>, apps: List<AppInfo>, cap: Int, setDock: (List<Docked>) -> Unit, onDismiss: () -> Unit) {
    val services = SharedLists.state.collectAsState().value.streaming
    val ticked = dock.mapNotNull { RemoteButtons.serviceOf(it, services) }.distinct()
    val rest = RemoteButtons.choices(services, apps) - ticked.toSet()
    val toggle = { s: StreamingService -> setDock(RemoteButtons.toggle(dock, s, services, cap, apps)) }
    // One entry per ticked service, in the same order, so a ticked row's index moves its entry.
    val mine = dock.filter { RemoteButtons.serviceOf(it, services) != null }.distinctBy { RemoteButtons.serviceOf(it, services) }
    // The ticked row being dragged, and how far.
    var lifted by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { SHEET_ROW.toPx() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = PageMargin).padding(bottom = 8.dp)) {
            Text(Copy.REMOTE_BUTTONS.resolve(), style = MaterialTheme.typography.titleLarge)
            Text(Copy.buttonsHint(cap).resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            ticked.forEachIndexed { i, s ->
                key(s.name) {
                    val up = lifted == s.name
                    val moves = listOfNotNull(
                        CustomAccessibilityAction(stringResource(R.string.remote_move_up)) { setDock(Dock.move(mine, i, i - 1)); true }.takeIf { i > 0 },
                        CustomAccessibilityAction(stringResource(R.string.remote_move_down)) { setDock(Dock.move(mine, i, i + 1)); true }.takeIf { i < ticked.lastIndex },
                    )
                    ServiceRow(
                        s, checked = true, enabled = true, onToggle = { toggle(s) },
                        modifier = Modifier
                            .offset { IntOffset(0, if (up) dragY.roundToInt() else 0) }
                            .zIndex(if (up) 1f else 0f)
                            .background(if (up) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                            .semantics { customActions = moves },
                    ) {
                        Icon(
                            RemoteIcons.DragHandle, contentDescription = null,
                            modifier = Modifier.size(48.dp).padding(12.dp).pointerInput(s.name, ticked.size) {
                                detectDragGestures(
                                    onDragStart = { lifted = s.name; dragY = 0f },
                                    onDragEnd = {
                                        val to = (i + (dragY / rowPx).roundToInt()).coerceIn(0, ticked.lastIndex)
                                        if (to != i) setDock(Dock.move(mine, i, to))
                                        lifted = null
                                        dragY = 0f
                                    },
                                    onDragCancel = { lifted = null; dragY = 0f },
                                ) { change, amount -> change.consume(); dragY += amount.y }
                            },
                        )
                    }
                }
            }
            rest.forEachIndexed { i, s ->
                if (i == 0 || rest[i - 1].group != s.group) {
                    SectionHeader(s.group, Modifier.padding(horizontal = PageMargin))
                }
                key(s.name) { ServiceRow(s, checked = false, enabled = ticked.size < cap, onToggle = { toggle(s) }) }
            }
        }
    }
}

private val SHEET_ROW = 56.dp

/** A pill's width on the picker and the Open an app sheet: the widest logo (71 dp) keeps 12 dp either side. */
private val SHEET_PILL = 96.dp

/** A row of the picker: its tick, its pill and its name, and [trailing] for a ticked one's drag handle. */
@Composable
private fun ServiceRow(
    s: StreamingService,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(SHEET_ROW)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .alpha(if (enabled) 1f else 0.38f)
            // The checkbox and the drag handle are 48 dp targets round a 24 dp glyph: their glyphs line up with the margin.
            .padding(horizontal = PageMargin - 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.size(48.dp))
        ServicePill(s, Modifier.width(SHEET_PILL).height(40.dp))
        Spacer(Modifier.width(16.dp))
        Text(s.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/** The gap between the player and the app row while a swipe moves them. */
private val PAGE_GAP = 8.dp
private val PLAYER_HEIGHT = 72.dp
/** The player card as a swipe takes it away: a round button the height of the app pills. */
private val PLAYER_SMALL = 48.dp

/** The page dots under the strip, gap included. */
private val DOTS_HEIGHT = 14.dp

/**
 * The bottom row while the TV has a player: the [players] cards, the first showing (a second is the app
 * behind an idle or paused one), and the app row a swipe to the right, as it is when nothing plays. The
 * dots under them say which shows and that there's more. While a swipe moves the row, the last card
 * shrinks toward the round button of an app pill, and grows back on the way in, following the finger.
 * A swipe only browses. When the card turns to another [app], one opened from the app row, the first
 * card comes back into view.
 */
@Composable
private fun PlayerDeck(app: String, players: List<@Composable (Float) -> Unit>, apps: @Composable () -> Unit) {
    val pager = rememberPagerState { players.size + 1 }
    LaunchedEffect(app) { if (pager.currentPage != 0) pager.animateScrollToPage(0) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, pageSpacing = PAGE_GAP, modifier = Modifier.fillMaxWidth()) { page ->
            Box(Modifier.fillMaxWidth().height(PLAYER_HEIGHT), contentAlignment = Alignment.Center) {
                // How far the last card is toward the apps: 0 in front, 1 a page off to the left. A swipe
                // between two cards keeps both whole.
                val toApps = if (page == players.lastIndex) (-pager.getOffsetDistanceInPages(page)).coerceIn(0f, 1f) else 0f
                if (page < players.size) players[page](toApps) else apps()
            }
        }
        Dots(pager.pageCount, pager.currentPage)
    }
}

/**
 * A dot for each of [count] pages, [current] lit. Past [MAX_DOTS] they scroll with the page, as
 * Android's pager draws them, and an end dot with more pages past it is drawn smaller.
 */
@Composable
private fun Dots(count: Int, current: Int) {
    val shown = minOf(count, MAX_DOTS)
    val first = (current - shown / 2).coerceIn(0, count - shown)
    val last = first + shown - 1
    Row(Modifier.height(DOTS_HEIGHT).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in first..last) {
            val more = (i == first && first > 0) || (i == last && last < count - 1)
            Dot(i == current, if (more) 4.dp else 6.dp)
        }
    }
}

private const val MAX_DOTS = 5

/** A page's dot; the lit one stretches into a pill, so the page showing stands out by its shape too. */
@Composable
private fun Dot(on: Boolean, size: Dp = 6.dp) {
    val c = MaterialTheme.colorScheme
    val width by animateDpAsState(if (on) size * 3 else size, label = "dot")
    Box(Modifier.width(width).height(size).clip(CircleShape).background(if (on) c.primary else c.outlineVariant))
}

/**
 * What the TV is playing, as a strip the way Android draws its media strip: the cover [art] in a
 * circle, or the app's icon when the app sends none, the title over the app, and Previous, Play/Pause
 * and Next. With a cover the strip takes a muted tone from it ([coverTone]), white on it, as Spotify's
 * own player does, and Play/Pause is a white circle. With none it sits on the Remote's own grey, and
 * Play/Pause is the one thing in the app's colour. Play/Pause is round while it plays and squarer
 * while paused, so the shape says which it is before the icon does. An app in
 * front with nothing to play has Search in their place, when it's [searchable]. A tap anywhere else
 * opens [PlayerPanel], which the strip grows into while it's [open].
 *
 * [small] runs from 0, the full strip, to 1, a round button the size of an app pill. In between
 * the strip narrows toward its right edge, the one by the app row, and its contents give way
 * to the app's icon.
 */
@Composable
private fun PlayerCard(
    now: NowPlaying,
    app: AppInfo?,
    art: Bitmap?,
    enabled: Boolean,
    press: suspend (RemoteKey) -> Boolean,
    searchable: Boolean,
    open: Boolean,
    onOpen: () -> Unit,
    small: Float = 0f,
) {
    val tint = playerTint(app, art)
    val tone = coverTone(art)
    val name = app?.label ?: AppNames.fallback(now.packageName)
    val paused = stringResource(if (now.idle) R.string.remote_nothing_playing else R.string.remote_paused)
    val openLabel = stringResource(R.string.remote_open_player)
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().height(PLAYER_HEIGHT), contentAlignment = Alignment.Center) {
        val full = maxWidth
        val height = lerp(PLAYER_HEIGHT, PLAYER_SMALL, small)
        AnimatedVisibility(!open, Modifier.align(Alignment.CenterEnd), enter = fadeIn(), exit = fadeOut()) {
            val visibility = this
            // Not clickable(): that would merge the keys into the strip for TalkBack. The keys take their own
            // taps, so a tap here is one that missed them.
            Surface(
                shape = RoundedCornerShape(height / 2), color = tone ?: c.surfaceContainerHighest, contentColor = if (tone != null) Color.White else c.onSurface,
                modifier = Modifier.shared(PLAYER_SURFACE, visibility, bounds = true)
                    .width(lerp(full, PLAYER_SMALL, small)).height(height)
                    .semantics { role = Role.Button; onClick(openLabel) { onOpen(); true } }
                    .pointerInput(onOpen) { detectTapGestures { onOpen() } },
            ) {
                // The strip keeps its full width as it narrows, cut at the left, so nothing in it squeezes.
                if (small < 0.5f) Row(
                    Modifier.wrapContentWidth(Alignment.End, unbounded = true).width(full).alpha(1f - small * 2).padding(start = 12.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (art != null) Cover(art, Modifier.shared(PLAYER_COVER, visibility).size(48.dp).clip(CircleShape))
                    else if (app != null) AppIcon(app, Modifier.shared(PLAYER_COVER, visibility).size(48.dp).clip(CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        // With no title, the app moves up to take its line.
                        Text(
                            now.title ?: name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.shared(PLAYER_TITLE, visibility, bounds = true),
                        )
                        val line = listOfNotNull(name.takeIf { now.title != null }, paused.takeIf { !now.playing }).joinToString(" · ")
                        val faint = if (tone != null) ON_COVER_FAINT else c.onSurfaceVariant
                        if (line.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                            if (now.playing) { PlayingBars(faint); Spacer(Modifier.width(6.dp)) }
                            Text(line, style = MaterialTheme.typography.bodySmall, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    // Nothing to play or pause: Search opens the player on its search box.
                    if (now.idle) {
                        if (searchable) Surface(
                            onClick = onOpen, enabled = enabled, shape = CircleShape, color = tint,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Search, stringResource(R.string.remote_search_in, name), Modifier.size(24.dp), tint = Color.White) }
                        }
                    }
                    // The strip is where a swipe to the apps starts, so these wait for the lift.
                    else PlayerKeys(now, enabled, press, tint, visibility, key = 48.dp, play = 48.dp, gap = 0.dp, onCover = tone != null, onLift = true)
                }
                else Box(contentAlignment = Alignment.Center) {
                    if (app != null) AppIcon(app, Modifier.size(28.dp).alpha(small * 2 - 1))
                }
            }
        }
    }
}
/**
 * Previous, Play/Pause and Next, in the strip or the open player, all three the same size; Previous is
 * dimmed for an app that says it doesn't take it. [onCover]: on a cover's tone Play/Pause is white.
 */
/** Previous, Play/Pause and Next, in the strip or the open player; Previous is dimmed for an app that says it doesn't take it. */
@Composable
private fun PlayerKeys(
    now: NowPlaying,
    enabled: Boolean,
    press: suspend (RemoteKey) -> Boolean,
    tint: Color,
    visibility: AnimatedVisibilityScope,
    key: Dp,
    play: Dp,
    gap: Dp,
    onCover: Boolean = false,
    onLift: Boolean = false,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        KeySurface(
            RemoteKey.PREVIOUS, stringResource(R.string.remote_previous), enabled && now.previous, press, CircleShape, Color.Transparent,
            Modifier.shared(PLAYER_PREVIOUS, visibility).size(key).alpha(if (now.previous) 1f else 0.38f), onLift = onLift,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(RemoteIcons.SkipPrevious, null, Modifier.size(key * 0.6f)) }
        }
        PlayPauseKey(
            now.playing, enabled, press, if (onCover) Color.White else tint, play, ink = if (onCover) Color.Black else Color.White,
            onLift = onLift, modifier = Modifier.shared(PLAYER_PLAY, visibility),
        )
        KeySurface(
            RemoteKey.NEXT, stringResource(R.string.remote_next), enabled, press, CircleShape, Color.Transparent,
            Modifier.shared(PLAYER_NEXT, visibility).size(key), onLift = onLift,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(RemoteIcons.SkipNext, null, Modifier.size(key * 0.6f)) }
        }
    }
}

/**
 * The player, opened from the strip: the strip itself grows up out of its place to the middle of
 * the Remote, its cover, title and keys moving with it, with the keys still in view and dimmed above
 * it. The cover [art] (or the app's icon in its place), the full title over the artist, Previous,
 * Play/Pause and Next big enough to find without looking, and a box that opens the app on its
 * [search] when the app takes one. An app with nothing to play has no keys, only the search. It's
 * the same height for every app: without the search box the cover takes the room. The chevron, a
 * tap on the dimmed keys, a swipe down or Back close it, shrinking back into the strip.
 */
@Composable
private fun BoxScope.PlayerPanel(
    now: NowPlaying?,
    app: AppInfo?,
    art: Bitmap?,
    enabled: Boolean,
    press: suspend (RemoteKey) -> Boolean,
    search: ((String) -> UiText?)?,
    typing: Boolean,
    insets: WindowInsets,
    onDismiss: () -> Unit,
) {
    // The last player opened, so the panel still has something to show while it shrinks away.
    var shown by remember { mutableStateOf<NowPlaying?>(null) }
    if (now != null) shown = now
    val open = now != null
    BackHandler(open, onDismiss)
    AnimatedVisibility(open, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
    }
    var drag by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(open) { if (open) drag = 0f }
    AnimatedVisibility(
        open,
        // With the keyboard up it sits on the keyboard, only as tall as what it holds: the cover gives way.
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(insets).imePadding().then(if (typing) Modifier else Modifier.fillMaxHeight(0.5f))
            .padding(horizontal = 16.dp).padding(bottom = 16.dp),
        enter = fadeIn(), exit = fadeOut(),
    ) {
        val visibility = this
        val p = shown ?: return@AnimatedVisibility
        val tint = playerTint(app, art)
        val tone = coverTone(art)
        val name = app?.label ?: AppNames.fallback(p.packageName)
        val c = MaterialTheme.colorScheme
        val faint = if (tone != null) ON_COVER_FAINT else c.onSurfaceVariant
        Surface(
            shape = MaterialTheme.shapes.extraLarge, color = tone ?: c.surfaceContainerHigh, contentColor = if (tone != null) Color.White else c.onSurface,
            modifier = Modifier.shared(PLAYER_SURFACE, visibility, bounds = true)
                .fillMaxWidth().then(if (typing) Modifier else Modifier.fillMaxHeight())
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = drag }
                // A swipe down past a fifth of its height, or a flick, closes it; a shorter one springs back.
                .draggable(
                    rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) },
                    Orientation.Vertical,
                    onDragStopped = { v ->
                        if (drag > height / 5f || v > FLICK) onDismiss()
                        else animate(drag, 0f) { value, _ -> drag = value }
                    },
                ),
        ) {
            // On a cover's tone it fades darker toward the bottom, as Spotify's own player does.
            Box(if (tone != null) Modifier.background(Brush.verticalGradient(listOf(tone, lerp(tone, Color.Black, 0.5f)))) else Modifier) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // The cover takes what the rest leaves, square within it.
                    if (!typing) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.shared(PLAYER_COVER, visibility).aspectRatio(1f, matchHeightConstraintsFirst = true)
                                .clip(MaterialTheme.shapes.large).background(c.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (art != null) Cover(art, Modifier.fillMaxSize())
                            else if (app != null) AppIcon(app, Modifier.size(64.dp))
                        }
                    }
                    Spacer(Modifier.height(if (typing) 24.dp else 12.dp))
                    // The strip cuts a long title short; here it gets two lines.
                    Text(
                        p.title ?: name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.shared(PLAYER_TITLE, visibility, bounds = true),
                    )
                    // The strip has room for the app only; here the artist comes first.
                    val line = listOfNotNull(p.artist, name.takeIf { p.title != null }, stringResource(R.string.remote_nothing_playing).takeIf { p.idle }, stringResource(R.string.remote_paused).takeIf { !p.playing && !p.idle }).joinToString(" · ")
                    if (line.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                        if (p.playing) { PlayingBars(faint); Spacer(Modifier.width(6.dp)) }
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!p.idle) {
                        Spacer(Modifier.height(12.dp))
                        PlayerKeys(p, enabled, press, tint, visibility, key = 64.dp, play = 64.dp, gap = 24.dp, onCover = tone != null)
                    }
                    if (search != null) {
                        Spacer(Modifier.height(12.dp))
                        PlayerSearch(name, enabled, search, tone, onSent = onDismiss)
                    }
                }
                IconButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(4.dp).animateEnterExit(enter = fadeIn(tween(delayMillis = 150)), exit = fadeOut(tween(100)))) {
                    Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.remote_close_player), tint = faint)
                }
            }
        }
    }
}

/** Pixels a second: a swipe down this fast closes the player however short it was. */
private const val FLICK = 2000f

/** The strip and the open player, as [PlayerTransitions] shares them: each part moves from one to the other. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalPlayerTransitions = staticCompositionLocalOf<SharedTransitionScope?> { null }

private const val PLAYER_SURFACE = "player"
private const val PLAYER_COVER = "player.cover"
private const val PLAYER_TITLE = "player.title"
private const val PLAYER_PREVIOUS = "player.previous"
private const val PLAYER_PLAY = "player.play"
private const val PLAYER_NEXT = "player.next"

/** A little past still, so the player lands with a give, like a phone's island. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val MORPH = BoundsTransform { _, _ -> spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow) }

/** Where the strip and the open player live, so the strip can grow into the player and back. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PlayerTransitions(content: @Composable () -> Unit) {
    SharedTransitionLayout { CompositionLocalProvider(LocalPlayerTransitions provides this, content = content) }
}

/**
 * This part of the strip or the open player, [key], while [visibility] shows it: when the other one takes
 * over, it moves and resizes into the other's place. [bounds] for a part that looks different in each,
 * whose two looks cross-fade on the way. Nothing outside [PlayerTransitions].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.shared(key: String, visibility: AnimatedVisibilityScope, bounds: Boolean = false): Modifier {
    val scope = LocalPlayerTransitions.current ?: return this
    return with(scope) {
        val state = rememberSharedContentState(key)
        if (bounds) this@shared.sharedBounds(state, visibility, boundsTransform = MORPH)
        else this@shared.sharedElement(state, visibility, boundsTransform = MORPH)
    }
}

/** Cover art, cropped to fill [modifier]'s box. */
@Composable
private fun Cover(art: Bitmap, modifier: Modifier) {
    val image = remember(art) { art.asImageBitmap() }
    Image(image, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}

/**
 * "Search YouTube": the words go to the app the player shows, which opens on its results. The player
 * closes once they're sent, so the D-pad is there to pick a result. A refusal shows under the box.
 * On a cover ([tone]) the box takes its colour.
 */
@Composable
private fun PlayerSearch(app: String, enabled: Boolean, search: (String) -> UiText?, tone: Color?, onSent: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    fun send() {
        val words = query.trim().ifEmpty { return }
        error = search(words)?.resolve(context)
        if (error == null) onSent()
    }
    val field = MaterialTheme.colorScheme.surfaceContainerHighest
    OutlinedTextField(
        value = query,
        onValueChange = { query = it; error = null },
        enabled = enabled,
        placeholder = { Text(stringResource(R.string.remote_search_in, app)) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        supportingText = if (error != null) ({ Text(error.orEmpty()) }) else null,
        isError = error != null,
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { send() }),
        colors = if (tone == null) OutlinedTextFieldDefaults.colors(
            focusedContainerColor = field, unfocusedContainerColor = field, errorContainerColor = field,
            unfocusedBorderColor = Color.Transparent,
        ) else {
            // A lighter shade of the cover's colour with white words, as the rest of the player.
            val shade = lerp(tone, Color.White, 0.2f)
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = shade, unfocusedContainerColor = shade, errorContainerColor = shade,
                unfocusedBorderColor = Color.Transparent, focusedBorderColor = Color.White,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
                focusedPlaceholderColor = ON_COVER_FAINT, unfocusedPlaceholderColor = ON_COVER_FAINT,
                focusedLeadingIconColor = ON_COVER_FAINT, unfocusedLeadingIconColor = ON_COVER_FAINT,
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Play/Pause in [tint], its icon in [ink]: round while it plays, squarer while paused. */
@Composable
private fun PlayPauseKey(playing: Boolean, enabled: Boolean, press: suspend (RemoteKey) -> Boolean, tint: Color, size: Dp, ink: Color = Color.White, onLift: Boolean = false, modifier: Modifier = Modifier) {
    // A share of its size, so it keeps its shape while the player resizes it.
    val corner by animateFloatAsState(if (playing) 50f else 30f, label = "playShape")
    KeySurface(
        RemoteKey.PLAY_PAUSE, stringResource(if (playing) R.string.remote_pause else R.string.remote_play), enabled, press,
        RoundedCornerShape(percent = corner.roundToInt()), tint, modifier.size(size), onLift = onLift,
    ) {
        Icon(if (playing) RemoteIcons.Pause else Icons.Default.PlayArrow, null, Modifier.size(size / 2), tint = ink)
    }
}

/**
 * The player's colour, on Play/Pause: the app icon's strongest colour, else the cover art's, darkened so
 * white reads on it in light and dark alike. The app's, so one app keeps one colour from video to video.
 * Grey-blue with neither.
 */
@Composable
private fun playerTint(app: AppInfo?, art: Bitmap?): Color = remember(app?.icon, app?.iconColor, art) {
    val vivid = app?.icon?.takeIf { it.size <= 256 * 1024 }?.let { bytes ->
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { vividColor(it) }
    } ?: app?.iconColor?.let { Color(it) } ?: art?.let { vividColor(it) }
    lerp(vivid ?: PLAYER_FALLBACK, Color.Black, 0.45f)
}

private val PLAYER_FALLBACK = Color(0xFF3D4A5C)

/** The strip's and the player's colour under a cover: its strongest colour, else its average, darkened so white reads on it. Null with no cover. */
@Composable
private fun coverTone(art: Bitmap?): Color? = remember(art) {
    art?.let { lerp(vividColor(it) ?: Color(Bitmap.createScaledBitmap(it, 1, 1, true).getPixel(0, 0)), Color.Black, 0.45f) }
}

/** Second lines and the close arrow on a cover's tone. */
private val ON_COVER_FAINT = Color.White.copy(alpha = 0.8f)

/** The average of the icon's saturated pixels, weighted by how saturated they are; null for a grey icon. */
private fun vividColor(icon: Bitmap): Color? {
    val small = Bitmap.createScaledBitmap(icon, 16, 16, true)
    var r = 0f; var g = 0f; var b = 0f; var weight = 0f
    val hsv = FloatArray(3)
    for (y in 0 until small.height) for (x in 0 until small.width) {
        val p = small.getPixel(x, y)
        if (android.graphics.Color.alpha(p) < 128) continue
        android.graphics.Color.colorToHSV(p, hsv)
        val w = hsv[1] * hsv[2]
        if (w < 0.25f) continue
        r += android.graphics.Color.red(p) * w; g += android.graphics.Color.green(p) * w; b += android.graphics.Color.blue(p) * w
        weight += w
    }
    if (weight == 0f) return null
    return Color(r / weight / 255f, g / weight / 255f, b / weight / 255f)
}

/** Three small bars that rise and fall while the TV plays. */
@Composable
private fun PlayingBars(color: Color) {
    val motion = rememberInfiniteTransition(label = "bars")
    Row(Modifier.height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(0, 180, 360).forEach { lag ->
            val h by motion.animateFloat(
                0.3f, 1f, infiniteRepeatable(tween(540, delayMillis = lag), RepeatMode.Reverse), label = "bar",
            )
            Box(Modifier.width(2.5.dp).fillMaxHeight(h).clip(RoundedCornerShape(1.dp)).background(color))
        }
    }
}

internal object RemoteIcons {
    // Absolute commands only: Compose's path parser misplaces a relative move after a close.
    val PowerOff = icon(
        "PowerOff",
        "M13 3L11 3L11 13L13 13L13 3Z" +
            "M17.83 5.17L16.41 6.59C17.99 7.86 19 9.81 19 12C19 15.87 15.87 19 12 19C8.13 19 5 15.87 5 12C5 9.81 6.01 7.86 7.58 6.58" +
            "L6.17 5.17C4.23 6.82 3 9.26 3 12C3 16.97 7.03 21 12 21C16.97 21 21 16.97 21 12C21 9.26 19.77 6.82 17.83 5.17Z",
    )
    val Bedtime = icon(
        "Bedtime",
        "M12.34 2.02C6.59 1.82 2 6.42 2 12C2 17.52 6.48 22 12 22C15.71 22 18.93 19.98 20.66 16.98C13.15 16.73 8.57 8.55 12.34 2.02Z",
    )
    val TvOff = icon(
        "TvOff",
        "M1 3.54L2.53 5.07C1.65 5.28 1 6.06 1 7L1 19C1 20.1 1.9 21 3 21L18.46 21L20.46 23L21.72 21.73L2.27 2.27L1 3.54Z" +
            "M3 19L3 7L4.46 7L16.46 19L3 19Z" +
            "M21 5L13.42 5L16.71 1.7L16 1L12 5L8 1L7.3 1.7L10.58 5L7.52 5L9.52 7L21 7L21 18.48L22.65 20.13C22.87 19.81 23 19.42 23 19L23 7C23 5.89 22.11 5 21 5Z",
    )
    val Tv = icon(
        "Tv",
        "M21 3L3 3C1.9 3 1 3.9 1 5L1 17C1 18.1 1.9 19 3 19L8 19L8 21L16 21L16 19L21 19C22.1 19 22.99 18.1 22.99 17L23 5C23 3.9 22.1 3 21 3Z" +
            "M21 17L3 17L3 5L21 5L21 17Z",
    )
    val Backspace = icon(
        "Backspace",
        "M22 3L7 3C6.31 3 5.77 3.35 5.41 3.88L0 12L5.41 20.11C5.77 20.64 6.31 21 7 21L22 21C23.1 21 24 20.1 24 19L24 5C24 3.9 23.1 3 22 3Z" +
            "M19 15.59L17.59 17L14 13.41L10.41 17L9 15.59L12.59 12L9 8.41L10.41 7L14 10.59L17.59 7L19 8.41L15.41 12L19 15.59Z",
    )
    val RestartAlt = icon(
        "RestartAlt",
        "M12 5L12 2L8 6L12 10L12 7C15.31 7 18 9.69 18 13C18 15.97 15.83 18.43 13 18.91L13 20.93C16.95 20.44 20 17.08 20 13C20 8.58 16.42 5 12 5Z" +
            "M6 13C6 11.35 6.67 9.85 7.76 8.76L6.34 7.34C4.9 8.79 4 10.79 4 13C4 17.08 7.05 20.44 11 20.93L11 18.91C8.17 18.43 6 15.97 6 13Z",
    )
    val HourglassTop = icon(
        "HourglassTop",
        "M6 2L6.01 8L10 12L6.01 16.01L6 22L18 22L18 16L14 12L18 8.01L18 2L6 2Z M16 16.5L16 20L8 20L8 16.5L12 12.5L16 16.5Z",
    )
    val LinkOff = icon(
        "LinkOff",
        "M17 7L13 7L13 8.9L17 8.9C18.71 8.9 20.1 10.29 20.1 12C20.1 13.43 19.12 14.63 17.79 14.98L19.25 16.44C20.88 15.61 22 13.95 22 12C22 9.24 19.76 7 17 7Z" +
            "M16 11L13.81 11L15.81 13L16 13Z" +
            "M2 4.27L5.11 7.38C3.29 8.12 2 9.91 2 12C2 14.76 4.24 17 7 17L11 17L11 15.1L7 15.1C5.29 15.1 3.9 13.71 3.9 12C3.9 10.41 5.11 9.1 6.66 8.93" +
            "L8.73 11L8 11L8 13L10.73 13L13 15.27L13 17L14.73 17L18.74 21L20 19.74L3.27 3L2 4.27Z",
    )
    val VolumeUp = icon(
        "VolumeUp",
        "M3 9L3 15L7 15L12 20L12 4L7 9Z M16.5 12C16.5 10.23 15.48 8.71 14 7.97L14 16.02C15.48 15.29 16.5 13.77 16.5 12Z" +
            "M14 3.23L14 5.29C16.89 6.15 19 8.83 19 12C19 15.17 16.89 17.85 14 18.71L14 20.77C18.01 19.86 21 16.28 21 12C21 7.72 18.01 4.14 14 3.23Z",
    )
    val VolumeDown = icon(
        "VolumeDown",
        "M18.5 12C18.5 10.23 17.48 8.71 16 7.97L16 16.02C17.48 15.29 18.5 13.77 18.5 12Z M5 9L5 15L9 15L14 20L14 4L9 9Z",
    )
    val VolumeOff = icon(
        "VolumeOff",
        "M16.5 12C16.5 10.23 15.48 8.71 14 7.97L14 10.18L16.45 12.63C16.48 12.43 16.5 12.22 16.5 12Z" +
            "M19 12C19 12.94 18.8 13.82 18.46 14.64L19.97 16.15C20.63 14.91 21 13.5 21 12C21 7.72 18.01 4.14 14 3.23L14 5.29C16.89 6.15 19 8.83 19 12Z" +
            "M4.27 3L3 4.27L7.73 9L3 9L3 15L7 15L12 20L12 13.27L16.25 17.52C15.58 18.04 14.83 18.45 14 18.7L14 20.76C15.38 20.45 16.63 19.81 17.69 18.95" +
            "L19.73 21L21 19.73L12 10.73L4.27 3Z M12 4L9.91 6.09L12 8.18L12 4Z",
    )
    val Pause = icon("Pause", "M6 19L10 19L10 5L6 5L6 19Z M14 5L14 19L18 19L18 5L14 5Z")
    val SkipPrevious = icon("SkipPrevious", "M6 6L8 6L8 18L6 18L6 6Z M9.5 12L18 18L18 6L9.5 12Z")
    val SkipNext = icon("SkipNext", "M6 18L14.5 12L6 6L6 18Z M16 6L16 18L18 18L18 6L16 6Z")
    val DragHandle = icon("DragHandle", "M20 9L4 9L4 11L20 11L20 9Z M4 15L20 15L20 13L4 13L4 15Z")

    val Keyboard = icon("Keyboard", "M20 5L4 5C2.9 5 2.01 5.9 2.01 7L2 17C2 18.1 2.9 19 4 19L20 19C21.1 19 22 18.1 22 17L22 7C22 5.9 21.1 5 20 5ZM11 8L13 8L13 10L11 10L11 8ZM11 11L13 11L13 13L11 13L11 11ZM8 8L10 8L10 10L8 10L8 8ZM8 11L10 11L10 13L8 13L8 11ZM7 13L5 13L5 11L7 11L7 13ZM7 10L5 10L5 8L7 8L7 10ZM16 17L8 17L8 15L16 15L16 17ZM16 13L14 13L14 11L16 11L16 13ZM16 10L14 10L14 8L16 8L16 10ZM19 13L17 13L17 11L19 11L19 13ZM19 10L17 10L17 8L19 8L19 10Z")
    val Gamepad = icon("Gamepad", "M15 7.5L15 2L9 2L9 7.5L12 10.5L15 7.5ZM7.5 9L2 9L2 15L7.5 15L10.5 12L7.5 9ZM9 16.5L9 22L15 22L15 16.5L12 13.5L9 16.5ZM16.5 9L13.5 12L16.5 15L22 15L22 9L16.5 9Z")
    val TouchApp = icon("TouchApp", "M9 11.24L9 7.5C9 6.12 10.12 5 11.5 5C12.88 5 14 6.12 14 7.5L14 11.24C15.21 10.43 16 9.06 16 7.5C16 5.01 13.99 3 11.5 3C9.01 3 7 5.01 7 7.5C7 9.06 7.79 10.43 9 11.24ZM18.84 15.87L14.3 13.61C14.13 13.54 13.95 13.5 13.76 13.5L13 13.5L13 7.5C13 6.67 12.33 6 11.5 6C10.67 6 10 6.67 10 7.5L10 18.24L6.57 17.52C6.49 17.51 6.42 17.49 6.33 17.49C6.02 17.49 5.74 17.62 5.54 17.82L4.75 18.62L9.69 23.56C9.96 23.83 10.34 24 10.75 24L17.54 24C18.29 24 18.87 23.45 18.98 22.72L19.73 17.45C19.74 17.38 19.75 17.31 19.75 17.25C19.75 16.63 19.37 16.09 18.84 15.87Z")

    private fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.NonZero, fill = SolidColor(Color.Black))
        .build()
}
