// SPDX-License-Identifier: GPL-3.0-only
// Apps, Files and Tweaks icons are the Material Icons "apps", "folder" and "tune", Upload is
// "upload" and Movie is "movie" (Apache-2.0), see NOTICE.

package app.tellyscope.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tellyscope.R
import app.tellyscope.adb.StatsProfile
import app.tellyscope.adb.TvFolder
import app.tellyscope.data.Action
import app.tellyscope.data.AppInfo
import app.tellyscope.data.DeviceState
import app.tellyscope.data.Snapshot
import app.tellyscope.data.Suggestions
import app.tellyscope.data.resolve
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.sqrt
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateContentSize

/** The TV page's destinations, one job each, in the bottom bar. */
enum class TvTab(@StringRes val label: Int) { Overview(R.string.tabs_overview), Apps(R.string.tabs_apps), Files(R.string.tabs_files), Tweaks(R.string.tabs_tweaks) }

internal object TabIcons {
    val Apps = icon(
        "Apps",
        "M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z",
    )
    val Folder = icon("Folder", "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    val Tune = icon(
        "Tune",
        "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z",
    )

    private fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.NonZero, fill = SolidColor(Color.Black))
        .build()
}

private fun TvTab.icon() = when (this) {
    TvTab.Overview -> Icons.Default.Home
    TvTab.Apps -> TabIcons.Apps
    TvTab.Files -> TabIcons.Folder
    TvTab.Tweaks -> TabIcons.Tune
}

/**
 * The TV page as four tabs under a bottom bar, in place of one long scroll of folded sections.
 * Every tab leads with the TV itself, big and centred, Overview with a chip per TV to switch; scrolling
 * folds it into the app bar, with the overflow on the right. On Apps, "Search apps" pins under the
 * three buttons; opening it takes the top of the screen and hides the TV until it closes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun DeviceTabsScreen(
    state: UiState,
    actions: DeviceActions,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    startTab: TvTab = TvTab.Overview,
    /** The tab shown, so a screen opened from here can come back to it. */
    onTab: (TvTab) -> Unit = {},
) {
    val device = state.selected ?: return
    val ui = state.device
    val fire = fireInstall(device, ui.apps)
    // Up here, not in the list: the permission and consent answers arrive after Overview may have scrolled it away.
    val cast = rememberCast(device, name(device))
    var tab by rememberSaveable { mutableStateOf(startTab) }
    LaunchedEffect(tab) { onTab(tab) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var appsTab by rememberSaveable { mutableStateOf(AppsTab.Running) }
    // One app row open at a time, across every list and search.
    val openRow = rememberSaveable { mutableStateOf<String?>(null) }
    val q = state.query.trim().lowercase()
    val offline = device.state != DeviceState.Online
    // Back from the background, until the TV answers again: Overview keeps its last values, the other tabs wait.
    val checking = ui.checking && !offline
    // When the TV last answered, over Overview's saved stats while it's away or not yet read.
    val ago = device.lastSeen?.let { Copy.ago(it, state.clock()).resolve() }
    // Off Wi-Fi the phone is what's cut off, so the empty tabs say so rather than blame the TV.
    val offWifi = offline && state.offWifi
    val awayIcon = if (offWifi) DeviceIcons.WifiOff else DeviceIcons.Tv
    val awayTitle = (if (offWifi) Copy.PHONE_OFF_WIFI else Copy.TV_OFFLINE).resolve()
    // Pair's dialog; it closes once the TV no longer asks for the code, so a later ask doesn't reopen it unbidden.
    var pairing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(device.state) { if (device.state != DeviceState.NeedsPairing) pairing = false }
    val list = rememberLazyListState()
    val closeSearch = { searching = false; actions.query("") }
    BackHandler(enabled = searching, onBack = closeSearch)
    // The hero tops every tab and collapses into the bar as the tab scrolls.
    var heroHeight by remember { mutableIntStateOf(0) }
    val collapse by remember { derivedStateOf { collapsedFraction(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, heroHeight) } }
    // The ⋮ sheet: from the bar's ⋮, or More under the TV's name on Overview.
    var menuOpen by remember { mutableStateOf(false) }
    val morph = remember { HeroMorph() }
    // A tab shorter than the screen gets blank space at its end, so its hero can still fold fully into the bar.
    // Measured only while the hero and the space are both in view, and kept while scrolled; a different list
    // (another tab, sub-tab or folder, or items coming and going) starts again from none.
    var tail by remember { mutableIntStateOf(0) }
    var measuredFor by remember { mutableStateOf<List<Any>>(emptyList()) }
    val folder by rememberUpdatedState(ui.files.folder)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo }.collect { info ->
            val content = listOf(tab, appsTab, folder, searching, info.totalItemsCount)
            if (content != measuredFor) { measuredFor = content; tail = 0 }
            val items = info.visibleItemsInfo
            val hero = items.firstOrNull { it.key == "hero" } ?: return@collect
            val end = items.firstOrNull { it.key == "tail" } ?: return@collect
            tail = tailSpace(hero.size, info.mainAxisItemSpacing, end.offset - hero.offset, info.afterContentPadding, info.viewportSize.height)
        }
    }
    // The tabs share one list, so each opens at the top with its hero, not where the last one was left.
    var shown by rememberSaveable { mutableStateOf(tab) }
    var gate by rememberSaveable { mutableStateOf(false) }
    if (gate) {
        val toApps = { gate = false; tab = TvTab.Apps }
        DebloatGate(
            // Only where the picker can install one: the Play Store is on and no launcher was added yet.
            launcher = offerChoose(ui.apps, fire),
            onChoose = { gate = false; actions.installLauncher() },
            onApps = toApps,
            onNeverAgain = { actions.debloatGateOff(); toApps() },
            onDismiss = { gate = false },
        )
    }
    // Each tab refreshes what it shows at its own rate: Overview and Apps (Running, sorted by RAM) need
    // memory per app only, Files and Tweaks no processes at all.
    DisposableEffect(tab, device.id) {
        actions.showStats(
            when (tab) {
                TvTab.Overview -> StatsProfile.OVERVIEW
                TvTab.Apps -> StatsProfile.APPS
                TvTab.Files, TvTab.Tweaks -> StatsProfile.OTHER
            },
        )
        onDispose { actions.showStats(StatsProfile.OTHER) }
    }
    LaunchedEffect(tab) {
        if (tab == shown) return@LaunchedEffect
        shown = tab
        list.scrollToItem(0)
    }
    // Opening search starts the results from the top; closing it brings the TV back into view.
    var wasSearching by rememberSaveable { mutableStateOf(searching) }
    LaunchedEffect(searching) {
        if (searching == wasSearching) return@LaunchedEffect
        wasSearching = searching
        list.scrollToItem(0)
    }

    Box {
        Scaffold(
            // Lifted by the Remote's rise, so a message isn't hidden behind the button.
            snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = RemoteRise)) },
            // Install on Apps and upload on Files as a round icon-only FAB: an extended one with a long label
            // reaches the Remote's raised button in the bar. The label stays as the content description.
            floatingActionButton = {
                if (!offline) when (tab) {
                    TvTab.Apps -> FloatingActionButton(onClick = actions.pickApp) { Icon(Icons.Default.Add, stringResource(R.string.tabs_install_app)) }
                    TvTab.Files -> FloatingActionButton(onClick = { actions.pickFile(ui.files.folder) }) { Icon(TileIcons.Upload, stringResource(R.string.transfers_send_file)) }
                    else -> {}
                }
            },
            topBar = {
                if (searching) {
                    SearchHeader(state.query, actions.query, onClose = closeSearch)
                } else {
                    TopAppBar(
                        // Each tab shows the TV big below, and in the bar once it has scrolled under it.
                        title = { TvBarTitle(device, collapse = { collapse }, morph = morph) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceContainer, collapse),
                        ),
                        // On Overview, More under the name stands in for ⋮ until the name has scrolled up into the bar.
                        actions = { AppMenu(state, actions, menuOpen, { menuOpen = it }, showButton = tab != TvTab.Overview || collapse > 0.5f) },
                    )
                }
            },
            bottomBar = {
                // The Remote sits in the middle of the bar on every tab: an action, never a selected tab. Its round
                // button sits in a notch cut into the bar's top edge, and is the same action as the label slot under it.
                // The bar's own container is clear, so the notched shape behind it is what shows.
                Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, NotchedBarShape)) {
                    ShortNavigationBar(containerColor = Color.Transparent) {
                        TvTab.entries.forEach { t ->
                            if (t == TvTab.Files) ShortNavigationBarItem(
                                selected = false,
                                onClick = actions.remote,
                                icon = { Spacer(Modifier.size(24.dp)) },
                                label = { Text(stringResource(R.string.tabs_remote)) },
                                enabled = !offline,
                                modifier = Modifier.testTag("barRemote"),
                            )
                            ShortNavigationBarItem(
                                selected = tab == t,
                                onClick = {
                                    // Leaving Apps closes the search, so the list isn't still filtered on return.
                                    if (t != TvTab.Apps && searching) closeSearch()
                                    tab = t
                                },
                                icon = { Icon(t.icon(), contentDescription = null) },
                                label = { Text(stringResource(t.label)) },
                            )
                        }
                    }
                    RemoteButton(enabled = !offline, onClick = actions.remote, modifier = Modifier.align(Alignment.TopCenter))
                }
            },
        ) { pad ->
            // Worked out again only when what they're made from changes, not on every redraw of the page.
            val procs = ui.snapshot?.procs.orEmpty()
            val debloat = remember(ui.history, ui.apps, ui.lists) { debloatState(ui) }
            val found = if (tab == TvTab.Apps && searching) {
                remember(ui.apps, q) {
                    ui.apps.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.contains(q) }
                        .sortedWith(compareBy({ !it.enabled }, { it.system }, { it.label }))
                }
            } else {
                emptyList()
            }
            val split = if (tab == TvTab.Apps && !searching) {
                remember(ui.apps, procs, appsTab) { splitApps(ui.apps, procs, appsTab) }
            } else {
                null
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(pad)
                    // Sideways swipes step through Running, Installed and Built-in, as the buttons do.
                    .then(if (tab == TvTab.Apps && !searching) Modifier.swipeTabs(appsTab.ordinal, AppsTab.entries.size) { appsTab = AppsTab.entries[it] } else Modifier),
                state = list,
                // No top padding: the Apps tabs pin at the list's top edge, flush under the bar; the hero carries the 4dp.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 109.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val snap = ui.snapshot
                val live = snap?.takeIf { !offline }
                if (!searching) item(key = "hero") { Box(Modifier.padding(top = 4.dp)) { TvHero(state, live, actions, chips = tab == TvTab.Overview, collapse = { collapse }, morph = morph, onHeight = { heroHeight = it }, onMore = { menuOpen = true }) } }
                when (tab) {
                    TvTab.Overview -> {
                        val restart = state.restarting[device.id]
                        if (restart != null) {
                            item { RestartingCard(restart, state.clock()) }
                        } else if (device.state == DeviceState.NotAllowed) {
                            item { NotAllowedCard(actions.reconnect) }
                        } else if (device.state == DeviceState.NeedsPairing && !offWifi) {
                            item(key = "pair") { PairCard(onPair = { pairing = true }) }
                        } else if (offline) {
                            item { OfflineCard(device, state.clock(), offWifi, if (offWifi) actions.openWifi else actions.reconnect) }
                        }
                        // A switch that left the launcher's service off: Home may go back to the TV's own.
                        ui.apps.firstOrNull { it.homeServiceNote }?.takeIf { !offline }?.let { a ->
                            item(key = "serviceOff") { ServiceOffCard(a, onTurnOn = { actions.homeServiceOn(a.packageName) }, onDismiss = { actions.dismissServiceNote(a.packageName) }) }
                        }
                        // Another computer connected needs acting on now, so it sits with the cards above the stats.
                        ui.access?.takeIf { it.warning && !offline }?.let { a -> item(key = "accessWarning") { AccessWarning(a, actions.access, onWho = actions.whoHasAccess) } }
                        // Away, storage is the last one seen, this session's or the saved one after a restart.
                        val used = snap?.storageUsedGb ?: device.lastKnown?.storageUsedGb
                        val total = snap?.storageTotalGb ?: device.lastKnown?.storageTotalGb
                        if (live != null && checking) {
                            item { SystemWidget(live.storageUsedGb, live.storageTotalGb, live, seen = ago?.let { stringResource(R.string.device_last_seen_updating, it) }) }
                        } else if (live != null) {
                            item { SystemWidget(live) }
                        } else if (!offline && ago != null && used != null && total != null) {
                            // Just opened: the page is the saved copy until the TV's first read lands.
                            item { SystemWidget(used, total, null, seen = stringResource(R.string.device_last_seen_updating, ago)) }
                        } else if (offline && used != null && total != null) {
                            item { SystemWidget(used, total, null, seen = ago?.let { stringResource(R.string.device_last_seen, it) } ?: stringResource(R.string.device_as_of, stringResource(R.string.tabs_last_visit))) }
                        } else if (offline) {
                            item { Muted(Copy.noStats(device.state).resolve()) }
                        }
                        if (!offline) {
                            item {
                                ActionTiles(
                                    actions,
                                    count = debloat.count,
                                    todo = debloat.todo,
                                    disabling = ui.busy == DISABLING,
                                    // With nothing left on the list, Debloat leads to the apps for one-off changes,
                                    // through a gate that says so until the user turns it off. A list that didn't
                                    // load opens Debloat, which offers Try again.
                                    onDebloat = when {
                                        debloat.todo || ui.lists is Suggestions.Unavailable -> actions.debloat
                                        state.debloatGate && ui.lists is Suggestions.Ready -> ({ gate = true })
                                        else -> ({ tab = TvTab.Apps })
                                    },
                                    cast = cast,
                                    loading = ui.lists == null,
                                )
                            }
                            // A better home screen is a suggestion, so it sits with the actions rather than among the apps.
                            if (offerLauncherCard(ui, debloat, fire)) item(key = "launcherCard") {
                                LauncherCard(ui.apps.firstOrNull { it.home }?.label, onNotNow = actions.hideLauncherCard, onChoose = actions.installLauncher, fire = fire)
                            }
                        }
                        // The list, what's plugged in, and Android.
                        item { SuggestedCard(ui.lists, debloat, offline, onChanges = actions.history, onRetry = actions.retryLists) }
                        ui.peripherals?.takeIf { !offline }?.let { p -> item(key = "connectedDevices") { ConnectedDevicesCard(p) } }
                        item { AndroidCard(state, snap, offline, onUpdates = actions.checkUpdates) }
                    }
                    TvTab.Apps -> {
                        fun rows(apps: List<AppInfo>) = items(apps, key = { it.packageName }) { app ->
                            AppRow(app, procs, ui.pending, ui.busy == app.packageName, actions, locked = ui.busy != null, toHomeScreen = { if (searching) closeSearch(); tab = TvTab.Tweaks }, offline = offline, onScreen = ui.snapshot?.onScreen, openRow = openRow)
                        }
                        // Until the first read lands, an empty list means "not yet", not "none".
                        val loading = ui.appsLoading && !offline
                        if (searching) {
                            // One flat list of every matching app, whichever button it sits under; each row says
                            // whether it's running, off or protected.
                            if (checking) item { AppsLoading(Copy.CHECKING) }
                            else {
                                if (found.isEmpty()) item { if (loading) AppsLoading() else EmptyLine(q) }
                                rows(found)
                            }
                        } else {
                            tvStore(device, ui.apps)?.let { store -> item(key = "store") { StoreCard(store, offline, locked = ui.busy != null, actions) } }
                            stickyHeader(key = "appsTabs") {
                                PinnedSegments(
                                    AppsTab.entries.map { stringResource(it.label) }, appsTab.ordinal,
                                    lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceContainer, collapse), inset = 16.dp,
                                    below = { SearchPill(enabled = !offline) { searching = true } },
                                ) { appsTab = AppsTab.entries[it] }
                            }
                            if (checking) item { AppsLoading(Copy.CHECKING) }
                            else if (split != null) {
                                if (split.apps.isEmpty() && split.system.isEmpty()) item {
                                    // Away, the TV can't say what it has, rather than it has nothing.
                                    when {
                                        loading -> AppsLoading()
                                        offline || (appsTab == AppsTab.Running && live == null) -> EmptyState(
                                            awayIcon, awayTitle,
                                            when {
                                                offWifi -> Copy.OFF_WIFI_LINE
                                                appsTab == AppsTab.Running -> Copy.RUNNING_OFFLINE
                                                else -> Copy.APPS_OFFLINE
                                            }.resolve(),
                                        )
                                        else -> EmptyLine(q)
                                    }
                                }
                                rows(split.apps)
                                if (split.system.isNotEmpty()) {
                                    val folded = appsTab in state.foldedSystem
                                    item(key = "system") { SystemHeader(split.system.size, folded) { actions.foldSystem(appsTab, it) } }
                                    if (!folded) rows(split.system)
                                }
                            }
                        }
                    }
                    TvTab.Files -> {
                        // Pinned under the bar once the hero has folded into it, like the Apps tabs.
                        stickyHeader(key = "folders") {
                            PinnedSegments(TvFolder.entries.map { Copy.folder(it).resolve() }, ui.files.folder.ordinal, lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceContainer, collapse), inset = 16.dp) {
                                if (!offline && !checking) actions.folder(TvFolder.entries[it])
                            }
                        }
                        val folder = ui.files.folder
                        when {
                            offline -> item { EmptyState(awayIcon, awayTitle, if (offWifi) Copy.OFF_WIFI_LINE.resolve() else stringResource(R.string.tabs_files_offline)) }
                            checking -> item { AppsLoading(Copy.CHECKING) }
                            ui.files.error == null && ui.files.list?.isEmpty() == true -> item {
                                EmptyState(
                                    if (folder == TvFolder.MOVIES) TileIcons.Movie else TabIcons.Folder,
                                    stringResource(R.string.tabs_folder_empty, Copy.folder(folder).resolve()),
                                    stringResource(R.string.tabs_folder_empty_line),
                                )
                            }
                            else -> item { FilesBlock(ui.files, state.clock(), actions) }
                        }
                    }
                    TvTab.Tweaks -> {
                        if (offline) item { EmptyState(awayIcon, awayTitle, if (offWifi) Copy.OFF_WIFI_LINE.resolve() else stringResource(R.string.tabs_tweaks_offline)) }
                        else if (checking) item { AppsLoading(Copy.CHECKING) }
                        else {
                            if (homeLaunchers(ui.apps).isNotEmpty()) item { Panel(Copy.HOME_SCREEN.resolve()) { HomeScreenBlock(ui, actions, fire) } }
                            item { Panel(Copy.TWEAKS.resolve()) { TweaksBlock(ui, actions) } }
                        }
                    }
                }
                item(key = "tail") { Spacer(Modifier.height(with(LocalDensity.current) { tail.toDp() }).testTag("tail")) }
            }
            if (!offline) ui.request?.let { RequestDialog(it, ui.busy == ANSWERING, actions.answerRequest, actions.dismissRequest, actions.closeAlert) }
            ui.sideload?.let { SideloadDialog(it, actions) }
            ui.transfer?.let { TransferDialog(it, actions.cancelTransfer) }
            ui.player?.let { PlayerDialog(it, name(device), actions.player) }
            if (pairing) PairDialog(state.scan.rows[device.hit.ip] as? RowState.Code ?: RowState.Code(), actions.pairCode, actions.pair, onDismiss = { pairing = false })
        }
        // Over everything, so the cookie and name can pass from the list into the bar.
        if (!searching) HeroMorphOverlay(device, morph) { collapse }
    }
}

/** A titled card for a tab's block, not folded: each tab has room for it. */
@Composable
private fun Panel(title: String, body: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
            body()
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * The overflow, as a bottom sheet: the TV on top, so it's clear which TV its items touch, then this
 * TV's items, the app-wide ones, and Forget on its own. ⋮ carries a dot: red while others are
 * connected, else the primary colour for a change since History was last opened.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppMenu(state: UiState, actions: DeviceActions, open: Boolean, onOpen: (Boolean) -> Unit, showButton: Boolean = true) {
    var about by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val device = state.selected ?: return
    if (about) AboutDialog(
        when (val l = state.device.lists) {
            is Suggestions.NoList -> l.commit
            is Suggestions.Ready -> l.commit
            else -> null
        },
        onDismiss = { about = false },
    )
    if (forgetting) ForgetDialog(name(device), onForget = { forgetting = false; actions.forget(device.id) }, onDismiss = { forgetting = false })
    if (renaming) RenameDialog(device.nickname.orEmpty(), device.model ?: networkName(device), onSave = { renaming = false; actions.rename(device.id, it) }, onDismiss = { renaming = false })
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val others = state.device.access?.others.orEmpty().size
    val fresh = state.historyNew
    if (showButton) IconButton(onClick = { onOpen(true) }) {
        // The access warning shows on ⋮ too, so it's there from every tab; it outranks a new change.
        BadgedBox(badge = { MenuDot(others > 0, fresh) }) { Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.tabs_more_options)) }
    }
    if (!open) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // The sheet slides away before what was picked opens.
    val pick = { then: () -> Unit -> scope.launch { sheet.hide() }.invokeOnCompletion { onOpen(false); then() } }
    ModalBottomSheet(onDismissRequest = { onOpen(false) }, sheetState = sheet) {
        // Taller than a short screen, so it scrolls: else the sheet only drags and Forget stays cut off.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(Modifier.padding(start = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cookie(device, 48.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(name(device), style = MaterialTheme.typography.titleLarge)
                    val health = state.device.snapshot?.takeIf { device.state == DeviceState.Online }?.let { Copy.health(it, heaviest(it, state.device.apps)).text.resolve() }
                    val line = listOf(makerLine(device), health.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            val off = state.device.restore.count
            SheetGroup(
                { MenuRow(Icons.Default.Edit, stringResource(R.string.tabs_rename)) { pick { renaming = true } } },
                { MenuRow(HistoryIcons.History, Copy.HISTORY.resolve(), Copy.toPutBack(off).resolve().takeIf { off > 0 }, dot = { if (fresh) MenuDot(false, true) }) { pick(actions.history) } },
                {
                    MenuRow(
                        AccessIcons.Shield, Copy.WHO_HAS_ACCESS.resolve(),
                        Copy.othersConnected(others).resolve().takeIf { others > 0 }, subColor = c.error,
                        dot = { if (state.device.access?.warning == true) MenuDot(true, false) },
                    ) { pick(actions.whoHasAccess) }
                },
                { MenuRow(Icons.AutoMirrored.Filled.List, Copy.ADVANCED_MONITOR.resolve()) { pick(actions.advanced) } },
            )
            SectionHeader("Tellyscope", Modifier.padding(start = 16.dp))
            SheetGroup(
                { MenuRow(Icons.Default.Settings, stringResource(R.string.tabs_settings)) { pick(actions.settings) } },
                { MenuRow(Icons.Default.Share, Copy.SHARE.resolve()) { pick { shareTellyscope(context) } } },
                { MenuRow(Icons.Default.Info, stringResource(R.string.tabs_about)) { pick { about = true } } },
            )
            Spacer(Modifier.height(16.dp))
            // Apart, and Forget in red, so neither is one slip from an everyday item.
            SheetGroup(
                { MenuRow(HistoryIcons.History, Copy.RESET_TV.resolve(), Copy.RESET_KEEPS.resolve()) { pick(actions.reset) } },
                { MenuRow(Icons.Default.Delete, stringResource(R.string.tabs_forget), tint = c.error) { pick { forgetting = true } } },
            )
        }
    }
}

/** ⋮'s dot: red for [warning], else the primary colour for something [fresh]; nothing otherwise. */
@Composable
internal fun MenuDot(warning: Boolean, fresh: Boolean) {
    if (warning) Badge() else if (fresh) Badge(containerColor = MaterialTheme.colorScheme.primary)
}

/** One group of the sheet: rows 2 dp apart, rounded at the group's ends. */
@Composable
private fun SheetGroup(vararg rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = groupShape(i, rows.size)) { row() }
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    text: String,
    sub: String? = null,
    subColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** Icon and text in this colour, for Forget; else the usual ones. */
    tint: Color? = null,
    dot: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgedBox(badge = { dot() }) { Icon(icon, contentDescription = null, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = tint ?: MaterialTheme.colorScheme.onSurface)
            sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = subColor) }
        }
    }
}

/** One group of the menu, as a slightly darker rounded block inside it. */
@Composable
internal fun MenuBlock(items: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.padding(horizontal = 8.dp),
    ) { Column { items() } }
}

/** "Search apps" under the Apps buttons, pinned with them; a tap opens the search at the top. */
@Composable
private fun SearchPill(enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        // The same field as the open search: 56 dp, the magnifier where the TextField puts its leading icon.
        Row(Modifier.heightIn(min = 56.dp).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.tabs_search_apps), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Search, open: the field on top with ← to close and ✕ to clear, and the results get the rest of
 * the screen. The keyboard comes up with it.
 */
@Composable
private fun SearchHeader(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        SearchField(
            query, onQuery,
            placeholder = stringResource(R.string.tabs_search_apps),
            clear = stringResource(R.string.tabs_clear_search),
            modifier = Modifier.focusRequester(focus),
            onClose = onClose,
            close = stringResource(R.string.tabs_close_search),
        )
    }
}

/** Where the suggested list stands on this TV, worked out from the live app list. */
internal data class DebloatState(
    /** Apps on the list that are installed here and Tellyscope may turn off, on or off. */
    val total: Int,
    /** Of those, the ones still on. */
    val on: Int,
    /** Apps Tellyscope turned off that are on again, often after a TV update. */
    val back: Int,
    /** Apps on the list still on, plus any that came back: the number on the Debloat tile. */
    val count: Int,
    /** Debloat has something to show: apps to turn off, or that this TV has no list. */
    val todo: Boolean,
    /** Of [total], the ones off right now, however they were turned off. */
    val off: Int = 0,
    /** Apps on the list the user asked not to see again, left out of the rest. */
    val hidden: Int = 0,
)

/**
 * Debloat with everything on the list already off. [launcher]: a minimal home screen is the next
 * step, so it leads; otherwise Apps does. Don't show again also goes on to Apps.
 */
@Composable
internal fun DebloatGate(launcher: Boolean, onChoose: () -> Unit, onApps: () -> Unit, onNeverAgain: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Broom, contentDescription = null) },
        title = { Text(Copy.GATE_TITLE.resolve()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Copy.GATE_DONE.resolve())
                Text((if (launcher) Copy.GATE_LAUNCHER else Copy.GATE_APPS).resolve())
            }
        },
        // Three actions stack full width; two sit side by side.
        confirmButton = {
            if (launcher) {
                Column(Modifier.fillMaxWidth()) {
                    Button(onClick = onChoose, Modifier.fillMaxWidth()) { Text(Copy.CHOOSE_HOME.resolve()) }
                    TextButton(onClick = onApps, Modifier.fillMaxWidth()) { Text(Copy.GO_TO_APPS.resolve()) }
                    TextButton(onClick = onNeverAgain, Modifier.fillMaxWidth()) { Text(Copy.DONT_SHOW_AGAIN.resolve()) }
                }
            } else {
                Button(onClick = onApps) { Text(Copy.GO_TO_APPS.resolve()) }
            }
        },
        dismissButton = if (launcher) null else ({ TextButton(onClick = onNeverAgain) { Text(Copy.DONT_SHOW_AGAIN.resolve()) } }),
    )
}

internal fun debloatState(ui: DeviceUi): DebloatState {
    // History lives on this phone, so it only knows what this phone turned off.
    val ours = ui.history.filter { it.action == Action.Disable && it.undoneAt == null }.map { it.packageName }.toSet()
    val back = ui.apps.filter { it.enabled && it.packageName in ours }.map { it.packageName }.toSet()
    val ready = ui.lists as? Suggestions.Ready
    val hidden = ready?.hidden.orEmpty().map { it.pkg }.toSet()
    val listed = ready?.list?.let { l -> l.groups.flatMap { g -> g.packages.map { it.pkg } }.filter { it !in l.keep && it !in hidden }.toSet() }.orEmpty()
    val candidates = ui.apps.filter { it.packageName in listed && (!it.enabled || it.protectedReason == null) }
    val on = candidates.filter { it.enabled }.map { it.packageName }.toSet()
    val count = (on + back).size
    val off = candidates.count { !it.enabled }
    return DebloatState(candidates.size, on.size, back.size, count, count > 0 || ui.lists is Suggestions.NoList, off, hidden.size)
}

/**
 * The home screen card waits until the list has loaded and the TV has been debloated: at least one app on the list is
 * off, even one turned off before Tellyscope, or nothing on it is left on. Apps someone keeps on don't hold it back. A
 * TV with no list has nothing to debloat, so it gets the card once that's known.
 */
internal fun offerLauncherCard(ui: DeviceUi, debloat: DebloatState, fire: Boolean = false) =
    when (ui.lists) {
        is Suggestions.Ready -> debloat.off > 0 || !debloat.todo
        is Suggestions.NoList -> true
        else -> false
    } && offerLauncher(ui.apps, ui.launcherCardHidden, fire)

/** The Remote's round button, centred on the bottom bar's top edge, so it rises by half its size. */
private val RemoteSize = 60.dp
private val RemoteRise = RemoteSize / 2

/**
 * The bottom bar with a round notch cut into the middle of its top edge for the Remote's button: 6dp wider than the
 * button all round, with the corners where it meets the edge rounded at 6dp.
 */
private val NotchedBarShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val notch = with(density) { (RemoteRise + 6.dp).toPx() }
        val fillet = with(density) { 6.dp.toPx() }
        val cx = size.width / 2
        // Each rounded corner is a circle touching the top edge and the notch's circle.
        val dx = sqrt((notch + fillet) * (notch + fillet) - fillet * fillet)
        val meet = Math.toDegrees(atan2(fillet, dx).toDouble()).toFloat()
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(cx - dx, 0f)
            arcTo(Rect(Offset(cx - dx, fillet), fillet), -90f, 90f - meet, false)
            arcTo(Rect(Offset(cx, 0f), notch), 180f - meet, -(180f - 2 * meet), false)
            arcTo(Rect(Offset(cx + dx, fillet), fillet), -180f + meet, 90f - meet, false)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

// The Remote's round button in the bar's notch. Offline it stays, greyed, so the bar doesn't shift; the grey is solid
// (over the bar's surfaceContainerHigh), so the page under the notch doesn't show through it.
// TalkBack reads the slot's label instead, so the button itself is left out.
@Composable
private fun RemoteButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(modifier.offset(y = -RemoteRise).clearAndSetSemantics {}) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(RemoteSize),
            shape = CircleShape,
            color = if (enabled) c.primary else c.onSurface.copy(alpha = 0.12f).compositeOver(c.surfaceContainerHigh),
            contentColor = if (enabled) c.onPrimary else c.onSurface.copy(alpha = 0.38f),
            shadowElevation = if (enabled) 6.dp else 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(TileIcons.Remote, null, Modifier.size(26.dp)) }
        }
    }
}

/**
 * The list in one line of plain text, with See changes beside it once the list has loaded: a
 * loader while it loads, Try again when it didn't. When apps Tellyscope turned off are on again,
 * one red line says so; the Debloat tile above carries the count and the fix.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SuggestedCard(lists: Suggestions?, d: DebloatState, offline: Boolean, onChanges: () -> Unit, onRetry: () -> Unit) {
    val c = MaterialTheme.colorScheme
    // Folded by default: the first line alone, cut to one line, with its arrow; a tap on it unfolds or folds the card.
    // The red line about apps that came back on shows either way.
    var folded by rememberSaveable { mutableStateOf(true) }
    AppCard(Modifier.animateContentSize()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = if (folded) 8.dp else 12.dp)) {
            // As tall as a row with a button, so the card keeps its height when the button comes.
            Row(Modifier.heightIn(min = 48.dp).clickable { folded = !folded }.testTag("suggestedFold"), verticalAlignment = Alignment.CenterVertically) {
                if (lists == null && !offline) {
                    LoadingIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    when (lists) {
                        is Suggestions.Ready -> when {
                            d.total == 0 -> stringResource(R.string.tabs_suggested_none, lists.list.name)
                            d.on == 0 -> pluralStringResource(R.plurals.tabs_suggested_all_off, d.total, d.total)
                            else -> pluralStringResource(R.plurals.tabs_suggested_some_off, d.total, d.total - d.on, d.total)
                        }
                        is Suggestions.NoList -> stringResource(R.string.tabs_suggested_no_list)
                        is Suggestions.Unavailable -> stringResource(R.string.tabs_suggested_unavailable)
                        null -> stringResource(if (offline) R.string.tabs_suggested_offline else R.string.tabs_suggested_loading)
                    },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (folded) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    if (folded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp, contentDescription = null,
                    Modifier.padding(horizontal = 8.dp), tint = c.onSurfaceVariant,
                )
            }
            if (!folded && lists is Suggestions.Ready && d.hidden > 0) {
                Text(pluralStringResource(R.plurals.tabs_not_suggested, d.hidden, d.hidden), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            if (d.back > 0) {
                val required = stringResource(R.string.tabs_action_required)
                val cameBack = pluralStringResource(R.plurals.tabs_came_back_on, d.back, d.back)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(required) }
                        append(" ")
                        append(cameBack)
                    },
                    Modifier.padding(end = 8.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodyLarge, color = c.error,
                )
            }
            val note = when {
                lists is Suggestions.Unavailable -> stringResource(R.string.tabs_note_unavailable)
                lists is Suggestions.NoList -> stringResource(R.string.tabs_note_no_list)
                lists is Suggestions.Ready && lists.byMaker -> stringResource(R.string.tabs_note_by_maker, lists.list.name)
                lists is Suggestions.Ready && !d.todo -> stringResource(R.string.tabs_note_gate)
                else -> null
            }
            if (!folded) note?.let { Text(it, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
            if (!folded && lists is Suggestions.Ready) {
                Text(stringResource(R.string.tabs_lists_credit), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            // The text keeps the full width; the card's button goes under it.
            if (!folded && lists != null) {
                Spacer(Modifier.height(8.dp))
                when (lists) {
                    is Suggestions.Unavailable -> TryAgainButton(stringResource(R.string.tabs_try_again), onRetry, enabled = !offline)
                    else -> FilledTonalButton(onClick = onChanges) { Text(stringResource(R.string.tabs_see_changes)) }
                }
            }
        }
    }
}

/** Which Android, or Fire OS, and when it last updated, with a way to make the TV look for a newer one. */
@Composable
private fun AndroidCard(state: UiState, snap: Snapshot?, offline: Boolean, onUpdates: () -> Unit) {
    val device = state.selected ?: return
    AppCard {
        StatusRow(
            Icons.Default.Info,
            device.fireOs?.let { stringResource(R.string.tabs_fire_os_version, it) }
                ?: device.android?.let { stringResource(R.string.tabs_android_version, it) } ?: "Android",
            (snap?.softwareMonth ?: device.lastKnown?.softwareMonth)?.let { stringResource(R.string.tabs_updated, Copy.month(it)) },
            stringResource(R.string.tabs_check_updates), !offline,
            stacked = true,
            onClick = onUpdates,
        )
    }
}

/** The TV's app store, on top of Apps: Open shows it on the TV, and Turn on puts back one that's off. */
@Composable
private fun StoreCard(store: AppInfo, offline: Boolean, locked: Boolean, actions: DeviceActions) {
    val name = stringResource(if (store.packageName == AMAZON_APPSTORE) R.string.tabs_store_amazon else R.string.tabs_store_play)
    AppCard {
        if (store.enabled) {
            StatusRow(TileIcons.Store, name, stringResource(R.string.tabs_store_sub), Copy.button(Action.Open).resolve(), !offline && !locked) {
                actions.openStore(store.packageName, name)
            }
        } else {
            StatusRow(TileIcons.Store, name, stringResource(R.string.tabs_store_off), Copy.button(Action.Enable).resolve(), !offline && !locked) {
                actions.turnOnStore(store.packageName)
            }
        }
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: String, sub: String?, button: String, enabled: Boolean, stacked: Boolean = false, onClick: () -> Unit) {
    // Stacked: the text keeps the full width and the button goes under it, lined up with the text.
    Column {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = sub?.let { { Text(it) } },
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingContent = if (stacked) null else ({ FilledTonalButton(onClick = onClick, enabled = enabled) { Text(button) } }),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        if (stacked) FilledTonalButton(onClick = onClick, enabled = enabled, modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp)) { Text(button) }
    }
}


internal object TileIcons {
    // Absolute commands only: Compose's path parser misplaces a relative move after a close.
    // Material's show_chart: a rising line, for Advanced monitoring.
    val Monitor = icon("Monitor", "M3.5 18.49L9.5 12.48L13.5 16.48L22 6.92L20.59 5.51L13.5 13.48L9.5 9.48L2 16.99Z")
    // Material's more_horiz: three dots in a row, for More under the TV's name.
    val More = icon("More", "M6 10A2 2 0 1 0 6 14A2 2 0 1 0 6 10Z M12 10A2 2 0 1 0 12 14A2 2 0 1 0 12 10Z M18 10A2 2 0 1 0 18 14A2 2 0 1 0 18 10Z")
    val Upload = icon("Upload", "M9 16H15V10H19L12 3L5 10H9ZM5 18H19V20H5Z")
    // Material's settings_remote: a remote with a ring button and two signal arcs.
    val Remote = icon(
        "Remote",
        "M9 9H15A1 1 0 0 1 16 10V22A1 1 0 0 1 15 23H9A1 1 0 0 1 8 22V10A1 1 0 0 1 9 9Z" +
            "M12 11A2 2 0 1 0 12 15A2 2 0 1 0 12 11Z" +
            "M7.05 6.05L8.46 7.46A5 5 0 0 1 15.54 7.46L16.95 6.05A7 7 0 0 0 7.05 6.05Z" +
            "M4.22 3.22L5.63 4.63A9 9 0 0 1 18.37 4.63L19.78 3.22A11 11 0 0 0 4.22 3.22Z",
    )
    // A storefront after Material's: a scalloped awning over a shop with an open door.
    val Store = icon(
        "Store",
        "M4 4H20L22 9A2.5 2.5 0 0 1 17 9A2.5 2.5 0 0 1 12 9A2.5 2.5 0 0 1 7 9A2.5 2.5 0 0 1 2 9Z" +
            "M4 13H20V20H4Z" +
            "M10 15V20H14V15Z",
    )
    val Movie = icon("Movie", "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4h-4z")

    private fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.NonZero, fill = SolidColor(Color.Black))
        .build()
}
