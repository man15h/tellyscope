// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.DeviceState
import app.tellyscope.adb.StatsProfile
import kotlin.math.atan2
import kotlin.math.sqrt

enum class Tab(val label: String, val profile: StatsProfile) {
    Overview("tabs_overview", StatsProfile.OVERVIEW),
    Apps("tabs_apps", StatsProfile.APPS),
    Files("tabs_files", StatsProfile.OTHER),
    Tweaks("tabs_tweaks", StatsProfile.OTHER),
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.Overview -> Icons.Default.Home
    Tab.Apps -> TabIcons.Apps
    Tab.Files -> TabIcons.Folder
    Tab.Tweaks -> TabIcons.Tune
}

/** The phone's TV page: four tabs over a bottom bar, the Remote's round button in its middle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvScreen(model: Model, link: DeviceLink) {
    val state by link.state.collectAsState()
    val stats by link.stats.collectAsState()
    val online = state == DeviceState.ONLINE
    var tab by remember { mutableStateOf(Tab.Overview) }
    var appsTab by remember { mutableStateOf(AppsTab.Running) }
    val apps = remember { AppsUi() }
    val files = remember { FilesUiState() }
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 150 } }
    val c = MaterialTheme.colorScheme
    val name = model.nickname ?: stats?.model ?: link.host
    val health = stats?.takeIf { online }?.let { health(it, model) }

    LaunchedEffect(link, tab) {
        link.gate.profile.value = tab.profile
        list.scrollToItem(0)
    }
    LaunchedEffect(link, online) {
        if (online) {
            model.remember()
            model.load()
        }
    }
    LaunchedEffect(tab, model.folder, online) { if (online && tab == Tab.Files) model.loadFiles() }

    Scaffold(
        snackbarHost = { SnackbarHost(model.snackbar, Modifier.padding(bottom = 30.dp)) },
        topBar = {
            TopAppBar(
                title = {
                    if (scrolled) Row(verticalAlignment = Alignment.CenterVertically) {
                        TvCookie(online, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = if (scrolled) c.surfaceContainer else c.surface),
                actions = { TvMenu(model, name, stats?.manufacturer ?: stats?.brand, health?.text ?: S("copy_state_" + state.name.lowercase()), online) },
            )
        },
        floatingActionButton = {
            if (online) when (tab) {
                Tab.Apps -> ExtendedFloatingActionButton(onClick = { pickApps(model) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text(S("tabs_install_app")) })
                Tab.Files -> ExtendedFloatingActionButton(
                    onClick = { chooseFiles(S("transfers_send_file")).takeIf { it.isNotEmpty() }?.let(model::send) },
                    icon = { Icon(TileIcons.Upload, null) },
                    text = { Text(S("transfers_send_file")) },
                )
                else -> {}
            }
        },
        bottomBar = { BottomBar(tab, online, onTab = { tab = it }, onRemote = { model.remoteOpen = true; model.warmUp() }) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.fillMaxSize().widthIn(max = 560.dp),
                state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 109.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero") { Hero(model, link, state, name, tab == Tab.Overview) }
                if (!online) {
                    item { OfflineCard(state) { link.connect(asked = true) } }
                } else when (tab) {
                    Tab.Overview -> overview(model, stats, onApps = { appsTab = AppsTab.BuiltIn; tab = Tab.Apps })
                    Tab.Apps -> appsList(model, apps, stats, appsTab) { appsTab = it }
                    Tab.Files -> filesList(model, files)
                    Tab.Tweaks -> tweaks(model)
                }
            }
        }
        if (online) FilesDialogs(model, files)
    }
}

@Composable
private fun Hero(model: Model, link: DeviceLink, state: DeviceState, name: String, chips: Boolean) {
    val stats by link.stats.collectAsState()
    val c = MaterialTheme.colorScheme
    val online = state == DeviceState.ONLINE
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvCookie(online, 80.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            (stats?.manufacturer ?: stats?.brand)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
        }
        val health = stats?.takeIf { online }?.let { health(it, model) }
        Surface(shape = CircleShape, color = if (health?.ok == false) c.errorContainer else c.secondaryContainer) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (health != null) {
                    Icon(if (health.ok) Icons.Default.CheckCircle else Icons.Default.Warning, null, Modifier.size(16.dp), tint = if (health.ok) c.primary else c.error)
                } else {
                    Box(Modifier.size(8.dp).background(c.outline, CircleShape))
                }
                Spacer(Modifier.width(8.dp))
                Text(health?.text ?: S("copy_state_" + state.name.lowercase()), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (chips) AssistChip(
            onClick = { model.adding = true },
            label = { Text(S("header_add_device_label")) },
            leadingIcon = { Icon(Icons.Default.Add, S("header_add_device_icon"), Modifier.size(18.dp)) },
        )
    }
}

@Composable
private fun OfflineCard(state: DeviceState, onRetry: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(S("copy_state_" + state.name.lowercase()), style = MaterialTheme.typography.titleMedium)
            Text(
                when (state) {
                    DeviceState.WAITING -> S.own("If the TV asks, allow debugging from this PC.", "Si la TV lo pide, permite la depuración desde este PC.")
                    DeviceState.NEEDS_PAIRING -> S.own("Tap + Device and pair with the code.", "Toca + Dispositivo y vincula con el código.")
                    else -> S.own("Check the TV is on and on the same network.", "Comprueba que la TV esté encendida y en la misma red.")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.FilledTonalButton(onRetry) { Text(S("tabs_try_again")) }
        }
    }
}

private val RemoteSize = 60.dp
private val RemoteRise = RemoteSize / 2

/** The bar with a round notch in the middle of its top edge, where the Remote's button sits. */
private val NotchedBarShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val notch = with(density) { (RemoteRise + 6.dp).toPx() }
        val fillet = with(density) { 6.dp.toPx() }
        val cx = size.width / 2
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

@Composable
private fun BottomBar(tab: Tab, online: Boolean, onTab: (Tab) -> Unit, onRemote: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.background(c.surfaceContainerHigh, NotchedBarShape)) {
        NavigationBar(containerColor = Color.Transparent) {
            val colors = NavigationBarItemDefaults.colors(
                selectedIconColor = c.onSecondaryContainer,
                selectedTextColor = c.secondary,
                indicatorColor = c.secondaryContainer,
                unselectedIconColor = c.onSurfaceVariant,
                unselectedTextColor = c.onSurfaceVariant,
            )
            for (t in Tab.entries) {
                if (t == Tab.Files) NavigationBarItem(false, onRemote, { Spacer(Modifier.size(24.dp)) }, label = { Text(S("tabs_remote")) }, enabled = online, colors = colors)
                NavigationBarItem(tab == t, { onTab(t) }, { Icon(t.icon(), null) }, label = { Text(S(t.label), maxLines = 1) }, colors = colors)
            }
        }
        Surface(
            onClick = onRemote,
            enabled = online,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = -RemoteRise).size(RemoteSize),
            shape = CircleShape,
            color = if (online) c.primary else c.surfaceContainerHighest,
            contentColor = if (online) c.onPrimary else c.outline,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(TileIcons.Remote, S("tabs_remote"), Modifier.size(26.dp)) }
        }
    }
}

fun pickApps(model: Model) {
    chooseFiles(S("tabs_install_app")).takeIf { it.isNotEmpty() }?.let(model::install)
}
