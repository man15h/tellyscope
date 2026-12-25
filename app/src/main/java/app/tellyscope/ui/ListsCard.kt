// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tellyscope.R
import app.tellyscope.data.AppInfo
import app.tellyscope.data.Device
import app.tellyscope.data.DeviceKind
import app.tellyscope.data.DeviceState
import app.tellyscope.data.ListEntry
import app.tellyscope.data.RELEASES
import app.tellyscope.data.ResetApp
import app.tellyscope.data.Suggested
import app.tellyscope.data.SuggestedGroup
import app.tellyscope.data.Suggestions
import app.tellyscope.data.deviceKind
import app.tellyscope.data.listKind
import app.tellyscope.data.listMakers
import app.tellyscope.data.sourceName
import app.tellyscope.data.squash
import kotlinx.coroutines.launch

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Debloat opens on the apps to turn off, under a card naming what they came from: this TV's model
 * list, else its maker's lists, unticked, else the TV's own apps to pick by hand. "Not this TV?"
 * searches every list instead. The confirm names each app before anything runs; once it's
 * confirmed, MainActivity shows [DebloatRunScreen] in its place.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DebloatScreen(
    lists: Suggestions?,
    onPick: (String) -> Unit,
    /** The ticked apps, name and package, in the order the confirm lists them, and the unticked ones not to suggest again. */
    onDisable: (List<ResetApp>, List<String>) -> Unit,
    back: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    /** The user's own list source, null for the default; set in Settings. */
    source: String? = null,
    /** The TV's brand, then its manufacturer; the first that names a list starts the search. */
    tvMakers: List<String> = emptyList(),
    /** The TV, for the card when no list fits it. */
    tv: Device? = null,
    /** The TV's apps, to pick from by hand when no list fits it. */
    tvApps: List<AppInfo> = emptyList(),
    /** Something is running on this TV: Disable waits for it, like the Apps tab does. */
    busy: Boolean = false,
    /** Help add this TV to cleanyourtv, offered when a search finds no list. */
    onHelpAdd: () -> Unit = {},
    /** Loads this TV's list again after it didn't load. */
    onRetry: () -> Unit = {},
    /** Suggest again on an app in "Not suggested": back on the list. */
    onSuggestAgain: (String) -> Unit = {},
    /** Refresh in the top bar: the lists fetched again; null when it didn't run. */
    onRefresh: suspend () -> ListsRefresh? = { null },
    /** That refresh is running: the icon shows the loading shape, the list stays. */
    refreshing: Boolean = false,
) {
    val ready = lists as? Suggestions.Ready
    val devices = when (lists) {
        is Suggestions.NoList -> lists.devices
        is Suggestions.Ready -> lists.devices
        is Suggestions.Unavailable -> lists.devices
        null -> emptyList()
    }
    // A list picked in the search; until then, the one Tellyscope found.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    // A pick that didn't load puts the last list back, so the pick is forgotten once anything arrives.
    LaunchedEffect(lists) { if (lists != null) chosen = null }
    var searching by rememberSaveable { mutableStateOf(false) }
    var marked by rememberSaveable { mutableStateOf<String?>(null) }
    val makers = remember(devices) { listMakers(devices) }
    fun finds(term: String) = devices.filter { it.name.contains(term, ignoreCase = true) || makers.getValue(it.id).contains(term, ignoreCase = true) }
    // Nobody typed the prefill, so a maker no list names shows the full list, not "No results".
    val prefill = remember(devices) { tvMakers.map { it.trim() }.firstOrNull { it.isNotEmpty() && finds(it).isNotEmpty() } }
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    val q = typed ?: prefill.orEmpty()
    // Ticks start from the list. When the same list loads again, as after Refresh, an app on it before
    // keeps the tick it had, so nothing unticked by hand comes back ticked; a new app takes the list's.
    val before = remember { mutableStateOf<Ticks?>(null) }
    // It holds the old list's tick state, not a copy: a tap recomposes only the row, so a copy would go stale.
    val tickState = remember(lists) {
        val was = before.value?.takeIf { it.list != null && it.list == ready?.list?.id }
        mutableStateOf(ready?.groups.orEmpty().flatMap { it.packages }.filter { if (was != null && it.pkg in was.pkgs) it.pkg in was.ticked.value else it.ticked }.map { it.pkg }.toSet())
    }
    var ticked by tickState
    SideEffect { before.value = Ticks(ready?.list?.id, ready?.groups.orEmpty().flatMap { it.packages }.map { it.pkg }.toSet(), tickState) }
    var confirming by remember { mutableStateOf(false) }
    var unfolded by rememberSaveable { mutableStateOf(false) }
    val showing = ready?.takeIf { chosen == null || it.list.id == chosen }
    // With no list, every app that's on and not protected, by name.
    val groups = when {
        showing != null -> showing.groups
        lists is Suggestions.NoList -> listOf(
            SuggestedGroup(
                stringResource(R.string.lists_apps_on_tv),
                tvApps.filter { it.enabled && it.protectedReason == null && !it.builtInLauncher }.sortedBy { it.label.lowercase() }
                    .map { Suggested(it.packageName, it.label, note = null, optional = false, ticked = false, warn = it.warn) },
            ),
        )
        else -> null
    }
    if (confirming && groups != null) {
        // The dialog's list is exactly what gets disabled.
        val apps = groups.flatMap { it.packages }.filter { it.pkg in ticked }
        // Only a list suggests: apps picked by hand have nothing to stop suggesting.
        val unticked = if (showing == null) emptyList() else groups.flatMap { it.packages }.filter { it.pkg !in ticked }
        DisableDialog(
            apps,
            onDisable = { hide -> confirming = false; onDisable(apps.map { ResetApp(it.pkg, it.label) }, if (hide) unticked.map { it.pkg } else emptyList()) },
            onDismiss = { confirming = false },
            enabled = !busy,
            unticked = unticked,
        )
    }
    val use = { marked?.let { if (it != ready?.list?.id) { chosen = it; onPick(it) } }; searching = false }
    val keyboard = LocalSoftwareKeyboardController.current
    val goBack = { if (searching) searching = false else back() }
    val scope = rememberCoroutineScope()
    val res = LocalContext.current.resources
    fun refresh() {
        scope.launch {
            when (onRefresh()) {
                ListsRefresh.Failed -> {
                    val again = snackbar.showSnackbar(res.getString(R.string.lists_refresh_failed), actionLabel = res.getString(R.string.lists_try_again), duration = SnackbarDuration.Long)
                    if (again == SnackbarResult.ActionPerformed) refresh()
                }
                ListsRefresh.Same -> snackbar.showSnackbar(res.getString(R.string.lists_up_to_date), duration = SnackbarDuration.Short)
                ListsRefresh.Changed, null -> {}
            }
        }
    }
    BackHandler(onBack = goBack)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (searching) R.string.lists_which_tv else R.string.lists_debloat)) },
                navigationIcon = {
                    IconButton(onClick = goBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.lists_back)) }
                },
                actions = {
                    // The list and its ticks stay while it runs; a new list swaps in when it lands.
                    if (!searching) {
                        val label = stringResource(R.string.lists_refresh)
                        if (refreshing) {
                            LoadingIndicator(Modifier.padding(12.dp).size(24.dp).semantics { contentDescription = label })
                        } else {
                            IconButton(onClick = ::refresh) { Icon(Icons.Default.Refresh, contentDescription = label) }
                        }
                    }
                },
            )
        },
        bottomBar = {
            // Above the keyboard while the search is typed into. Nothing to disable until a list loads.
            if (searching || groups != null) ActionBar(Modifier.imePadding()) {
                if (searching) {
                    Button(onClick = use, enabled = marked != null) { Text(stringResource(R.string.lists_use_this)) }
                } else {
                    Button(
                        onClick = { confirming = true },
                        enabled = groups != null && ticked.isNotEmpty() && !busy,
                    ) { Text(pluralStringResource(R.plurals.lists_disable_apps, ticked.size, ticked.size)) }
                }
            }
        },
    ) { pad ->
        if (searching) {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    SearchField(
                        q, { typed = it },
                        placeholder = stringResource(R.string.lists_brand_or_model),
                        clear = stringResource(R.string.lists_clear_search),
                        modifier = Modifier.padding(bottom = 8.dp),
                        // The keyboard's action key closes it, and moves on once a TV is picked.
                        onSearch = { keyboard?.hide(); if (marked != null) use() },
                    )
                }
                val term = q.trim()
                val shown = if (term.isEmpty()) emptyList() else finds(term).sortedBy { it.name.lowercase() }
                // What found nothing: their search, or else the TV's own maker.
                val missed = term.ifEmpty { if (typed == null) tvMakers.firstOrNull()?.trim()?.ifEmpty { null } else null }
                if (shown.isNotEmpty()) {
                    items(shown, key = { it.id }) { d -> ListRow(d, makers.getValue(d.id), d.id == marked) { marked = d.id } }
                    return@LazyColumn
                }
                if (missed != null) item { Muted(stringResource(R.string.lists_no_match, missed)) }
                // Only a connected TV can say which apps it came with.
                if (missed != null && tv?.state == DeviceState.Online) item { HelpAddCard(onHelpAdd) }
                // Every list, by maker, with the maker in view while scrolling.
                devices.groupBy { makers.getValue(it.id).lowercase().filter(Char::isLetterOrDigit) }.toSortedMap().forEach { (key, group) ->
                    stickyHeader(key = "m:$key") {
                        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                            SectionHeader(makers.getValue(group.first().id))
                        }
                    }
                    items(group.sortedBy { it.name.lowercase() }, key = { it.id }) { d -> ListRow(d, makers.getValue(d.id), d.id == marked) { marked = d.id } }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (groups == null) {
                    item {
                        if (lists is Suggestions.Unavailable) {
                            ListFailed(onRetry, onNotThis = if (devices.isEmpty()) null else ({ marked = null; searching = true }))
                        } else {
                            ListLoading()
                        }
                    }
                    return@LazyColumn
                }
                item {
                    // A list's own kind: its model's entry, or for a maker's lists, the first of them.
                    val entry = showing?.let { r -> devices.firstOrNull { it.id == r.list.id } ?: devices.firstOrNull { squash(makers.getValue(it.id)) == squash(r.list.name) } }
                    val kind = entry?.let { listKind(it, makers.getValue(it.id)) } ?: tv?.let(::deviceKind) ?: DeviceKind.Tv
                    when {
                        showing == null -> MatchCard(kind, tv?.let(::name) ?: stringResource(R.string.lists_this_tv), stringResource(R.string.lists_match_none), Match.None) { marked = null; searching = true }
                        showing.byMaker -> MatchCard(kind, showing.list.name, stringResource(R.string.lists_match_by_maker, showing.list.name), Match.Loose) { marked = null; searching = true }
                        showing.sdkMatches -> MatchCard(kind, showing.list.name, stringResource(R.string.lists_match_exact, (showing.list.testedOs ?: showing.sdk?.let(::androidName)).toString()), Match.Exact) { marked = null; searching = true }
                        else -> MatchCard(
                            kind, showing.list.name,
                            showing.list.testedOs?.let { stringResource(R.string.lists_match_other_android, it) }
                                ?: stringResource(R.string.lists_match_no_android),
                            Match.Loose,
                        ) { marked = null; searching = true }
                    }
                    Text(
                        stringResource(
                            when {
                                showing == null -> R.string.lists_intro_by_hand
                                showing.sdkMatches && !showing.byMaker -> R.string.lists_intro_ticked
                                else -> R.string.lists_intro_unticked
                            },
                        ) + " " + stringResource(R.string.lists_intro_undo),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    // Nobody should debloat from a list they didn't mean to use.
                    if (source != null && showing != null) Text(
                        stringResource(R.string.lists_custom_source, sourceName(source)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (groups.all { it.packages.isEmpty() }) {
                        Muted(stringResource(if (showing == null) R.string.lists_all_needed else R.string.lists_all_off))
                    }
                }
                // A list's groups are a tree: each heading ticks its whole group. The TV's own apps, with no list, stay flat.
                val tree = showing != null
                groups.filter { it.packages.isNotEmpty() }.forEach { g ->
                    val pkgs = g.packages.map { it.pkg }
                    item(key = "g:" + g.title) {
                        if (tree) GroupRow(g.title, pkgs.count { it in ticked }, pkgs.size) {
                            ticked = if (pkgs.all { it in ticked }) ticked - pkgs.toSet() else ticked + pkgs
                        } else SectionHeader(g.title)
                    }
                    itemsIndexed(g.packages, key = { _, p -> p.pkg }) { i, p ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .then(if (tree) Modifier.treeLine(MaterialTheme.colorScheme.outlineVariant, last = i == g.packages.lastIndex).padding(start = Indent) else Modifier)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { ticked = if (p.pkg in ticked) ticked - p.pkg else ticked + p.pkg },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(p.pkg in ticked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    listOfNotNull(p.pkg, p.note, stringResource(R.string.lists_optional).takeIf { p.optional }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                p.warn?.let { WarnLine(it) }
                            }
                        }
                    }
                }
                // Apps the user asked not to see again, folded at the foot, each with its way back.
                val hidden = showing?.hidden.orEmpty()
                if (hidden.isNotEmpty()) {
                    item(key = "hidden") { HiddenRow(hidden.size, unfolded) { unfolded = !unfolded } }
                    if (unfolded) items(hidden, key = { "h:" + it.pkg }) { p -> HiddenApp(p) { onSuggestAgain(p.pkg) } }
                }
            }
        }
    }
}

/** What turning an app off breaks, in red under its name: a list's [Suggested.warn] or [AppInfo.warn]. */
@Composable
internal fun WarnLine(text: String) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(14.dp), tint = c.error)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = c.error)
    }
}

/** "Not suggested (N)", at the foot of the list: unfolds to the apps it hides. */
@Composable
private fun HiddenRow(count: Int, unfolded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (unfolded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, Modifier.padding(horizontal = 12.dp))
        Text(stringResource(R.string.lists_not_suggested, count), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun HiddenApp(p: Suggested, onSuggestAgain: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Indent + 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.label, style = MaterialTheme.typography.bodyLarge)
            Muted(p.pkg)
            p.warn?.let { WarnLine(it) }
        }
        FilledTonalButton(onClick = onSuggestAgain) { Text(stringResource(R.string.lists_suggest_again)) }
    }
}

/** The list on its way, in the middle of the page. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LazyItemScope.ListLoading() {
    Column(Modifier.fillParentMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LoadingIndicator(Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Muted(stringResource(R.string.lists_loading))
    }
}

/** A list that didn't load: try again, or pick another TV's when the index is there to search. */
@Composable
private fun LazyItemScope.ListFailed(onRetry: () -> Unit, onNotThis: (() -> Unit)?) {
    Column(
        Modifier.fillParentMaxSize().padding(horizontal = PageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        StatusHero(HeroTone.Failed, CloudOff)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lists_failed), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.lists_failed_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        TryAgainButton(stringResource(R.string.lists_try_again), onRetry)
        if (onNotThis != null) TextButton(onClick = onNotThis) { Text(stringResource(R.string.lists_not_this_tv)) }
    }
}

private val CloudOff = symbol(
    "CloudOff",
    "M792-56 686-160H260q-92 0-156-64T40-380q0-77 47.5-137T210-594q3-8 6-15.5t6-16.5L56-792l56-56 736 736-56 56ZM260-240h346L284-562q-2 11-3 21t-1 21h-20q-58 0-99 41t-41 99q0 58 41 99t99 41Zm185-161Zm419 191-58-56q17-14 25.5-32.5T840-340q0-42-29-71t-71-29h-60v-80q0-83-58.5-141.5T480-720q-27 0-52 6.5T380-693l-58-58q35-24 74.5-36.5T480-800q117 0 198.5 81.5T760-520q69 8 114.5 59.5T920-340q0 39-15 72.5T864-210ZM593-479Z",
)

/** How far a group's apps sit in from its heading: a checkbox and its gap, so theirs line up under its title. */
private val Indent = 32.dp

/** The gap between rows, which a group's line bridges. Matches the list's spacedBy. */
private val RowGap = 4.dp

/**
 * A group's heading: its checkbox ticks every app in it (optional ones too), or unticks them all
 * once they all are, with a dash while only some are.
 */
@Composable
private fun GroupRow(title: String, on: Int, of: Int, onToggle: () -> Unit) {
    val state = when (on) {
        of -> ToggleableState.On
        0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
    Row(
        Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 48.dp)
            .treeLine(MaterialTheme.colorScheme.outlineVariant, head = true)
            .clip(MaterialTheme.shapes.medium)
            .triStateToggleable(state, role = Role.Checkbox, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriStateCheckbox(state, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.lists_group_count, on, of), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * The line down a group, under the heading's checkbox. A [head]ing's starts just below its
 * checkbox; an app's bridges the gap above it, runs to its foot (to its middle on the
 * [last] one) and turns across to its checkbox.
 */
private fun Modifier.treeLine(color: Color, last: Boolean = false, head: Boolean = false) = drawBehind {
    // From the start edge, which is the right one in a right-to-left language.
    fun at(dx: Dp) = if (layoutDirection == LayoutDirection.Ltr) dx.toPx() else size.width - dx.toPx()
    val x = at(12.dp)
    val mid = size.height / 2
    val stroke = 1.dp.toPx()
    drawLine(color, Offset(x, if (head) mid + 12.dp.toPx() else -RowGap.toPx()), Offset(x, if (last) mid else size.height), stroke)
    if (!head) drawLine(color, Offset(x, mid), Offset(at(Indent - 4.dp), mid), stroke)
}

/** No list for this TV: send its model and stock apps to cleanyourtv, where the lists come from. */
@Composable
private fun HelpAddCard(onHelpAdd: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.padding(16.dp)) {
            Icon(AddToQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.lists_help_add_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.lists_help_add_text),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(onClick = onHelpAdd, modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) { Text(stringResource(R.string.lists_help_add_button)) }
            }
        }
    }
}

/** How well the list fits the TV: its model on its Android, near enough, or not at all. */
private enum class Match { Exact, Loose, None }

/** What the apps below came from, on top of the page, with the way out to every list. */
@Composable
private fun MatchCard(kind: DeviceKind, name: String, detail: String, match: Match, onNotThis: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg = when (match) {
        Match.Exact -> c.secondaryContainer
        Match.Loose -> c.tertiaryContainer
        Match.None -> c.surfaceContainerHigh
    }
    val fg = when (match) {
        Match.Exact -> c.onSecondaryContainer
        Match.Loose -> c.onTertiaryContainer
        Match.None -> c.primary
    }
    AppCard(Modifier.fillMaxWidth(), color = bg) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(DeviceIcons.of(kind), contentDescription = kind.word())
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onNotThis, colors = ButtonDefaults.textButtonColors(contentColor = fg)) { Text(stringResource(R.string.lists_not_this_tv)) }
        }
    }
}

/**
 * The confirm before a run. Apps with a warning come first, under one red line. With [unticked]
 * apps from a list, a checkbox (off to start) stops suggesting them on this TV; [onDisable] gets its tick.
 */
@Composable
internal fun DisableDialog(
    apps: List<Suggested>,
    onDisable: (hide: Boolean) -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
    unticked: List<Suggested> = emptyList(),
) {
    val c = MaterialTheme.colorScheme
    val warned = apps.filter { it.warn != null }
    var hide by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.lists_disable_apps_confirm, apps.size, apps.size)) },
        text = {
            // Every name, so a list can't slip something in behind a count.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.lists_disable_text))
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (warned.isNotEmpty()) item(key = "warned") {
                        Text(pluralStringResource(R.plurals.lists_disable_warned, warned.size, warned.size), color = c.error)
                    }
                    items(warned + (apps - warned.toSet()), key = { it.pkg }) { a ->
                        Column {
                            Text(a.label, style = MaterialTheme.typography.bodyLarge)
                            Text(a.pkg, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                            a.warn?.let { WarnLine(it) }
                        }
                    }
                }
                if (unticked.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium).toggleable(hide, role = Role.Checkbox) { hide = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(hide, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        unticked.singleOrNull()?.let { stringResource(R.string.lists_dont_suggest_one, it.label) }
                            ?: pluralStringResource(R.plurals.lists_dont_suggest, unticked.size, unticked.size),
                    )
                }
            }
        },
        confirmButton = { Button(onClick = { onDisable(hide) }, enabled = enabled) { Text(stringResource(R.string.lists_disable_yes)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lists_cancel)) } },
    )
}

internal val REPO = RELEASES.removeSuffix("/releases")

/** The project's GitHub Pages site: `https://OWNER.github.io/tellyscope/` for `github.com/OWNER/tellyscope`. */
internal val SITE = REPO.removePrefix("https://github.com/").split('/').let { (owner, repo) -> "https://$owner.github.io/$repo/" }

/** The demo video, the same one the README and the site play. */
internal const val DEMO_VIDEO = "https://youtu.be/N_PeDw5GiCc"

/**
 * About and licences: the installed version, links to the site, the repo and the demo video,
 * then the licences.
 * [commit] is the cleanyourtv commit the downloaded lists were built from; [version] is the
 * installed versionName, alpha suffix included.
 */
@Composable
fun AboutDialog(commit: String?, onDismiss: () -> Unit, version: String = installedVersion()) {
    val browser = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lists_about_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.lists_about_version, version), style = MaterialTheme.typography.titleSmall)
                AboutLink(stringResource(R.string.lists_about_website), SITE, browser::openUri)
                AboutLink("GitHub", REPO, browser::openUri)
                AboutLink(stringResource(R.string.lists_about_demo), DEMO_VIDEO, browser::openUri)
                Text(stringResource(R.string.lists_about_licence), style = MaterialTheme.typography.bodyMedium)
                Text(
                    commit?.let { stringResource(R.string.lists_about_lists_commit, it.take(12)) } ?: stringResource(R.string.lists_about_lists_pending),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.lists_about_libraries),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lists_about_close)) } },

    )
}

@Composable
private fun AboutLink(label: String, url: String, open: (String) -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { runCatching { open(url) } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(4.dp))
        Icon(OpenInNew, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun installedVersion(): String {
    val context = LocalContext.current
    @Suppress("DEPRECATION") // the flags overload is API 33+
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

/** "Android 11" for SDK 30; just the SDK where the release name isn't known. */
internal fun androidName(sdk: Int): String = when (sdk) {
    21 -> "Android 5.0"
    22 -> "Android 5.1"
    23 -> "Android 6"
    24 -> "Android 7"
    25 -> "Android 7.1"
    26 -> "Android 8"
    27 -> "Android 8.1"
    28 -> "Android 9"
    32 -> "Android 12L"
    in 29..31 -> "Android ${sdk - 19}"
    in 33..36 -> "Android ${sdk - 20}"
    else -> "API $sdk"
}

/** One list in the picker: the kind of device, the model and the Android it was tested on. The chosen one is tinted and ticked. */
@Composable
private fun ListRow(e: ListEntry, maker: String, selected: Boolean, onClick: (() -> Unit)?) {
    val kind = listKind(e, maker)
    val pick = if (onClick == null) Modifier else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    ListItem(
        headlineContent = { Text(e.name) },
        // The maker is already in the name; say what the list was tested on instead.
        supportingContent = { Text(listOfNotNull(kind.word(), e.sdk?.let(::androidName)).joinToString(" · ")) },
        leadingContent = { Icon(DeviceIcons.of(kind), contentDescription = kind.word()) },
        trailingContent = if (selected) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
        colors = if (selected) ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            headlineColor = MaterialTheme.colorScheme.onSecondaryContainer,
            supportingColor = MaterialTheme.colorScheme.onSecondaryContainer,
            leadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
            trailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) else ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).then(pick),
    )
}

/** Debloat's ticks as they were on [list] (its id), over the apps [pkgs], kept for when it loads again. */
private class Ticks(val list: String?, val pkgs: Set<String>, val ticked: State<Set<String>>)
