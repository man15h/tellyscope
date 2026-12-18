// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.ui

import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tellyscope.BuildConfig
import app.tellyscope.R
import app.tellyscope.adb.AppFacts
import app.tellyscope.adb.ConnectionRequest
import app.tellyscope.adb.InstallKind
import app.tellyscope.adb.StatsProfile
import app.tellyscope.adb.InstallResult
import app.tellyscope.adb.InstalledVersion
import app.tellyscope.adb.Peripheral
import app.tellyscope.adb.Progress
import app.tellyscope.adb.GamepadReport
import app.tellyscope.adb.HidDevice
import app.tellyscope.adb.NowPlaying
import app.tellyscope.adb.Remote
import app.tellyscope.adb.RemoteKey
import app.tellyscope.adb.Report
import app.tellyscope.adb.Reports
import app.tellyscope.adb.TvFacts
import app.tellyscope.adb.TvFile
import app.tellyscope.adb.TvFolder
import app.tellyscope.adb.Tweak
import app.tellyscope.adb.UpdateScreen
import app.tellyscope.adb.installKind
import app.tellyscope.data.Action
import app.tellyscope.data.ActionFailed
import app.tellyscope.data.AppInfo
import app.tellyscope.data.AppNames
import app.tellyscope.data.Changelog
import app.tellyscope.data.ConnectResult
import app.tellyscope.data.Device
import app.tellyscope.data.DeviceSource
import app.tellyscope.data.DeviceState
import app.tellyscope.data.Dock
import app.tellyscope.data.Docked
import app.tellyscope.data.HistoryEntry
import app.tellyscope.data.KeyHaptics
import app.tellyscope.data.RemotePad
import app.tellyscope.data.KnownLauncher
import app.tellyscope.data.LauncherDownload
import app.tellyscope.data.LauncherPick
import app.tellyscope.data.LauncherRelease
import app.tellyscope.data.MediaKind
import app.tellyscope.data.NetworkInfo
import app.tellyscope.data.NotAnApp
import app.tellyscope.data.PhoneStorage
import app.tellyscope.data.PickedApp
import app.tellyscope.data.PLAYER
import app.tellyscope.data.PlayerDownload
import app.tellyscope.data.PlayerRelease
import app.tellyscope.data.RateLimited
import app.tellyscope.data.RemoteButtons
import app.tellyscope.data.ResetApp
import app.tellyscope.data.ResetFailure
import app.tellyscope.data.ResetPart
import app.tellyscope.data.ResetPlan
import app.tellyscope.data.ResetProgress
import app.tellyscope.data.Restorable
import app.tellyscope.data.RestoreResult
import app.tellyscope.data.RestoreSummary
import app.tellyscope.data.ScanEvent
import app.tellyscope.data.ScanHit
import app.tellyscope.data.ScanKind
import app.tellyscope.data.ScanProgress
import app.tellyscope.data.SharedLists
import app.tellyscope.data.Snapshot
import app.tellyscope.data.StoreState
import app.tellyscope.data.Suggestions
import app.tellyscope.data.TvAccess
import app.tellyscope.data.TvSettings
import app.tellyscope.data.TvTweaks
import app.tellyscope.data.Update
import app.tellyscope.data.FoldBook
import app.tellyscope.data.SeenBook
import app.tellyscope.data.Updates
import app.tellyscope.data.UiText
import app.tellyscope.data.UiTextException
import app.tellyscope.data.WrongApk
import app.tellyscope.data.after
import app.tellyscope.data.handlers
import app.tellyscope.data.isFireOs
import app.tellyscope.data.media
import app.tellyscope.data.summary
import app.tellyscope.data.why
import app.tellyscope.mirror.MirrorService
import app.tellyscope.mirror.MirrorState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Per-row connect state on the scan screen. */
sealed interface RowState {
    data object Found : RowState
    data class Waiting(val since: Long) : RowState
    /** [error] is the plain sentence; [detail] is what the TV said, shown under Details. */
    data class Code(val input: String = "", val busy: Boolean = false, val error: UiText? = null, val detail: String? = null) : RowState
    data object NotAllowed : RowState
    /** The TV didn't answer at all; [offWifi] when this phone isn't on Wi-Fi, which is why. */
    data class Unreachable(val offWifi: Boolean) : RowState
    /** Connect asked for while off Wi-Fi: it goes on by itself once the phone is back on. */
    data object WaitingForWifi : RowState
}

data class ScanUi(
    val scanning: Boolean = false,
    val progress: ScanProgress? = null,
    /** Not on Wi-Fi or Ethernet, so there was no sweep. */
    val noLan: Boolean = false,
    /** On Wi-Fi or Ethernet under a VPN, so there was no sweep either; not off Wi-Fi. */
    val vpn: Boolean = false,
    val hits: List<ScanHit> = emptyList(),
    val rows: Map<String, RowState> = emptyMap(),
    /** Nothing found yet: when the next scan starts by itself. Null while a scan runs or once a TV turns up. */
    val nextScanAt: Long? = null,
) {
    /** Off Wi-Fi with nothing found: the scan screen asks the user to join one instead of listing. */
    val offWifi get() = noLan && hits.isEmpty()
}

/** How far back [DeviceUi.recent] and Advanced's graphs reach, by [Snapshot.at]. */
const val RECENT_MS = 60_000L

data class DeviceUi(
    val snapshot: Snapshot? = null,
    /** The last minute of readings, oldest first, for Advanced's graphs. */
    val recent: List<Snapshot> = emptyList(),
    val apps: List<AppInfo> = emptyList(),
    /** The first read of [apps] after opening the TV is still out; ends on success, empty or error. */
    val appsLoading: Boolean = false,
    /** Back from the background, the TV hasn't answered a fresh read yet: the page shows its last values. */
    val checking: Boolean = false,
    val network: NetworkInfo? = null,
    val history: List<HistoryEntry> = emptyList(),
    /** [DeviceSource.restorable], read with [history]. */
    val restorable: Restorable = Restorable(),
    /** Package whose action row is open, and the action awaiting confirmation. */
    val pending: Pair<String, Action>? = null,
    val busy: String? = null,
    /** The install dialog; null when it's closed. */
    val sideload: SideloadUi? = null,
    val files: FilesUi = FilesUi(),
    /** A file copy in progress; its dialog stays up until it finishes or Cancel is tapped. */
    val transfer: TransferUi? = null,
    /** Open on TV offering [PLAYER], while it's open; null otherwise. */
    val player: PlayerFlow? = null,
    /** The TV's debloat list; null while it loads. */
    val lists: Suggestions? = null,
    /** Debloat's Refresh is fetching the lists again; [lists] stays on screen meanwhile. */
    val listsRefreshing: Boolean = false,
    /** Private DNS and animation speed; null until read, or when the TV wouldn't say. */
    val tweaks: TvTweaks? = null,
    /** Another device asking the TV for debugging access; null when nothing is asking. */
    val request: ConnectionRequest? = null,
    /** The Remote's app shortcuts, in order. */
    val dock: List<Docked> = emptyList(),
    /** Who may use ADB on the TV and who is connected; null until first read. */
    val access: TvAccess? = null,
    /** What's plugged in or paired; null until first read. */
    val peripherals: List<Peripheral>? = null,
    /** "Remove all other access", while it runs; null otherwise. */
    val removal: Removal? = null,
    /** Install a home screen, while it's open; null otherwise. */
    val launcher: LauncherFlow? = null,
    /** Not now on the Apps tab's home-screen card, for this TV. True until read, so the card never flashes. */
    val launcherCardHidden: Boolean = true,
    /** Reset TV, while its screen is open; null otherwise. */
    val reset: ResetUi? = null,
    /** Debloat's run, from "Yes, disable them" until its screen closes; null otherwise. */
    val debloat: DebloatRun? = null,
    /** Restore everything's result while some of it didn't go back, until its dialog is closed; null otherwise. */
    val restored: RestoreResult? = null,
) {
    /** What Restore everything would do: [restorable] less what the last read of [apps] and [tweaks] shows as it was. */
    val restore: RestoreSummary
        get() = restorable.summary(apps, tweaks)
}

/**
 * Debloat turning off the ticked [apps], in order. [at] counts the ones the TV has answered for,
 * and [failed] holds why each refused one is still on. [ran] once the last has answered, or once
 * Stop ([stopping]) has let the running one finish; Try again runs the failed ones and [left].
 */
data class DebloatRun(
    val apps: List<ResetApp>,
    val at: Int = 0,
    val failed: Map<String, UiText> = emptyMap(),
    val ran: Boolean = false,
    val stopping: Boolean = false,
) {
    /** The apps Stop kept the run from reaching. */
    val left get() = apps.drop(at)
    val stopped get() = ran && left.isNotEmpty()
}

/**
 * Reset TV's screen. [plan] is what the TV said, null while it's read ([error] if that failed).
 * While a run goes, [running] is what it's doing and [progress] how far; [stopping] once Stop is
 * tapped. After one, [ran] is set, [failed] holds the steps that didn't work and [left] what Stop
 * kept it from; Try again runs just those, into History's [entry].
 */
data class ResetUi(
    val plan: ResetPlan? = null,
    val error: UiText? = null,
    val running: ResetPlan? = null,
    val progress: ResetProgress? = null,
    val ran: Boolean = false,
    val failed: List<ResetFailure> = emptyList(),
    val entry: Long? = null,
    val stopping: Boolean = false,
    val left: ResetPlan? = null,
)

/**
 * Install a home screen: pick a launcher ([Step.Pick]), install it from the Play Store the TV
 * opens at its page ([Step.Waiting], or [Step.NoStore] when the Store didn't open and the user
 * searches by hand), then switch to it ([Step.Installed]). [Step.Left]: the Store closed first.
 */
data class LauncherFlow(val step: Step = Step.Pick, val pkg: String = RECOMMENDED.first().pkg, val fire: FireInstall? = null) {
    enum class Step { Pick, Waiting, NoStore, Left, Installed }

    /** Fire OS: its launchers alone ([fireLaunchers]), with no Play Store; not Download directly beside the Store ([FireInstall.store]). */
    val fireOs get() = fire != null && !fire.store
}

/**
 * Install a launcher's APK on Fire OS ([fireInstall]), on [LauncherFlow.Step.Pick] in place of the picker: there's no
 * Play Store, so Tellyscope reads the latest release ([Step.Checking]), asks ([Step.Confirm]), downloads and
 * checks it ([Step.Downloading]), installs it over adb ([Step.Installing]), then moves to [LauncherFlow.Step.Installed].
 * A null [step] is the picker with nothing started. [error] is the TV's refusal, for [Step.Refused].
 * [store]: Download directly on a TV with the Play Store, from the picker ([downloadable]); its steps offer the
 * Store instead, and closing one goes back to the picker.
 * After [Step.NoDownload] the user can download it themselves and pick the file ([picked]): [Step.Reading] checks
 * it, then it installs the same way. [until]: GitHub refused the lookup until then, epoch millis, not the network.
 */
data class FireInstall(
    val step: Step? = null,
    val release: LauncherRelease? = null,
    val progress: Progress? = null,
    val error: UiText? = null,
    val store: Boolean = false,
    val picked: Boolean = false,
    val until: Long? = null,
    /** The APK's size once it's downloaded or picked, for the steps' first line. */
    val size: Long? = null,
    /**
     * `data/`'s address while it fails its check ([SharedLists.unverified]), null once it passes. Then nothing
     * downloads or installs until the user ticks that they trust the list and its signer ([trusted]).
     */
    val list: String? = null,
    val trusted: Boolean = false,
) {
    enum class Step { Checking, Confirm, Downloading, Reading, Installing, WrongApk, NoDownload, Refused }

    /** From a list that failed its check and not yet trusted: Download and install and Pick the downloaded file wait. */
    val gated get() = list != null && !trusted
}

/**
 * "Remove all other access", one step at a time. The TV's keys are cleared ([Step.Revoking], or
 * by hand in Developer options when the call isn't available: [Step.Manual]); Tellyscope then
 * reconnects and the TV asks to allow this phone ([Step.Allow]). [Step.Done] only after a re-read
 * shows nobody else; [Step.StillConnected] names who is left, [Step.Unconfirmed] means the TV
 * wouldn't say. From there, [Step.Restarting] restarts the TV to end the connection, then checks again.
 */
data class Removal(
    val step: Step,
    /** This phone's fingerprint, to compare with the TV's prompt. */
    val fingerprint: String? = null,
    /** The TV said no to this phone (Cancel, or the prompt timed out): offer to ask again. */
    val refused: Boolean = false,
    /** Who is still there, for [Step.StillConnected]: "a connection from …", or a computer's name. */
    val still: UiText? = null,
    /** [still] is a connection left open, which only a restart ends; false when a computer was allowed again. */
    val open: Boolean = false,
) {
    enum class Step { Confirm, Revoking, Manual, Allow, Checking, Done, StillConnected, Restarting, Unconfirmed }
}

data class SideloadUi(
    val step: Step = Step.Reading,
    /** Null while the picked file is still being read. */
    val app: PickedApp? = null,
    val installed: InstalledVersion? = null,
    /** Set only by the user's own tick on the downgrade warning. */
    val allowDowngrade: Boolean = false,
    val progress: Progress? = null,
    val error: UiText? = null,
    /** The TV's own words for a refusal, shown small under the explanation. */
    val detail: String? = null,
    /** The TV file being copied over, for [Step.Copying]'s title. */
    val name: String? = null,
) {
    /** [Copying] only for Install on TV in the Files tab: the phone reads the app from its own copy. */
    enum class Step { Copying, Reading, Ready, Installing, Installed, Failed }

    val kind: InstallKind? get() = app?.let { installKind(it.info, installed) }
}

/** Report a problem goes to Tellyscope's tracker; Help add this TV to cleanyourtv's. */
enum class ReportKind { Problem, NewTv }

/** The report screen. The form itself (dropdowns, what the user writes) lives on the screen. */
data class ReportUi(
    val kind: ReportKind,
    val app: AppFacts,
    /** How the TV is connected, or COULD_NOT_CONNECT with no TV online. */
    val connection: Reports.Connection,
    /** The TV, read when the screen opened; null while reading, with no TV online, or if it went away. */
    val tv: TvFacts? = null,
    val reading: Boolean = false,
    /** What the entry point already knows, to start the user's details: the app that failed to install. */
    val details: String = "",
    /** This session's messages, then the TV's own words for a failed install. */
    val log: UiText? = null,
    /** Opened on GitHub with something cut: the screen offers to add it as a comment. */
    val posted: Report? = null,
)

data class FilesUi(
    val folder: TvFolder = TvFolder.DOWNLOAD,
    /** Null while loading. */
    val list: List<TvFile>? = null,
    val error: UiText? = null,
    /** A Delete on TV that didn't work, until its dialog closes. */
    val deleteFailed: DeleteFailed? = null,
)

/** [detail]: the TV's own words, untranslated. [why]: Tellyscope's reason when the TV never answered, such as it going offline. */
data class DeleteFailed(val name: String, val detail: String?, val why: UiText? = null)

data class TransferUi(val name: String, val toTv: Boolean, val folder: TvFolder, val progress: Progress? = null)

/**
 * Open on TV for a video or a song nothing on the TV opens: [PLAYER] is offered ([Step.Ask]). From the Play Store ([store]), Tellyscope opens its page and waits ([Step.Waiting]);
 * from the Appstore, the user opens it first. The GitHub build can also download it ([download]): straight away
 * where there's no Play Store, after Download directly's warning ([Step.Warn]) where there is. Once it's in, the file
 * opens in it and the dialog closes. [opened]: the Play Store opened at its page, so the dialog says so.
 */
data class PlayerFlow(
    val folder: TvFolder,
    val file: TvFile,
    val kind: MediaKind,
    val mime: String,
    val store: PlayerStore,
    val download: Boolean,
    val step: Step = Step.Ask,
    val release: PlayerRelease? = null,
    val progress: Progress? = null,
    val opened: Boolean = true,
) {
    enum class Step { Ask, Warn, Waiting, Downloading, Installing }
}

/** How Debloat's Refresh went: a new list on screen, the same one, or none fetched. */
enum class ListsRefresh { Changed, Same, Failed }

/** Where the TV gets [PLAYER] from: its Play Store, Fire OS's Appstore, or neither. */
enum class PlayerStore { Play, Appstore, None }

/** Settings' own-lists address: [Checking] while the source is read, then [Refused] with why. */
sealed interface SourceCheck {
    data object Checking : SourceCheck
    data class Refused(val why: UiText) : SourceCheck
}

/**
 * What the Remote's player shows beside [NowPlaying], read on the TV: [art], the cover art as JPEG,
 * belongs to [title] as [packageName] played it, and [searchable] says the app takes a search with words.
 * [artReads] counts the reads for this title, since an app can set the title before its art is in.
 */
class PlayerExtras(val packageName: String, val title: String?, val art: ByteArray?, val searchable: Boolean, val artReads: Int = 1)

data class UiState(
    val scan: ScanUi = ScanUi(),
    val devices: List<Device> = emptyList(),
    val selectedId: String? = null,
    val device: DeviceUi = DeviceUi(),
    val query: String = "",
    /** When this state was made; it doesn't tick. Screens read the time with [clock]. */
    val now: Long = System.currentTimeMillis(),
    /** This phone is on no Wi-Fi or Ethernet, so an offline TV is out of reach rather than off. */
    val offWifi: Boolean = false,
    /** TVs asked to restart, by id. */
    val restarting: Map<String, Restart> = emptyMap(),
    /** The user's own debloat-list source; null for tellyscope-devices. */
    val listSource: String? = null,
    /** A new list source being checked, or why it was refused; null otherwise. */
    val sourceCheck: SourceCheck? = null,
    /** The every-30-minutes look at GitHub for a newer release; null when this build has none (screenshots, tests). */
    val checkUpdates: Boolean? = null,
    /** An alpha build, which checks every 5 minutes rather than every 30 minutes. */
    val alphaBuild: Boolean = false,
    /** A newer release to offer; cleared once the user answers. */
    val update: Update? = null,
    /** The newest release the last check found; unlike [update] it stays after Later, for What's new. */
    val available: Update? = null,
    /** What's new's CHANGELOG sections past the installed version, once [available] is set: empty until read, null if they couldn't be. */
    val newer: List<Changelog.Release>? = emptyList(),
    /** A Remote key press vibrates. */
    val keyHaptics: Boolean = true,
    /** The TVs stay connected after leaving the app (a notification shows while it's on). */
    val keepConnected: Boolean = false,
    /** The TVs whose picture the Remote turned off. */
    val screenOff: Set<String> = emptySet(),
    /** The Remote's Screen off button explains itself, the first time only. */
    val screenOffTip: Boolean = false,
    /** The Remote's mode button explains itself, the first time only. */
    val modeTip: Boolean = false,
    /** The TVs whose volume is fixed over HDMI: the Remote grays out mute and volume, with the reason. */
    val volumeFixed: Set<String> = emptySet(),
    /**
     * Each TV's main player, by id, read while its Remote is open: the app in front when it plays
     * things, even with nothing to play, else the one playing. A TV with no player has no entry.
     */
    val nowPlaying: Map<String, NowPlaying> = emptyMap(),
    /** For each TV in [nowPlaying], the player's cover art and search, read once per title and app. */
    val playerExtras: Map<String, PlayerExtras> = emptyMap(),
    /** The same for the app playing behind the one in front ([NowPlaying.behind]): its cover art, for its card. */
    val behindExtras: Map<String, PlayerExtras> = emptyMap(),
    /** What the Remote shows in the D-pad's place. Per phone, not per TV. */
    val pad: RemotePad = RemotePad.DPAD,
    /** Per TV, whether it allows a virtual mouse and gamepad, once asked: Pointer and the controller's stick need it. */
    val uhid: Map<String, Boolean> = emptyMap(),
    /** Debloat with nothing left on the list explains why it opens Apps, until Don't show again. */
    val debloatGate: Boolean = true,
    /** The Apps tabs whose System section the user folded away. */
    val foldedSystem: Set<AppsTab> = emptySet(),
    /** The report screen; null when it's closed. */
    val report: ReportUi? = null,
    /** When each TV's History was last opened, by id. */
    val historySeen: Map<String, Long> = emptyMap(),
) {
    /** The selected TV has a change since its History was last opened: ⋮ shows a dot. */
    val historyNew: Boolean get() = selectedId?.let { id -> device.history.any { it.at > (historySeen[id] ?: 0L) } } == true
    val selected: Device? get() = devices.firstOrNull { it.id == selectedId }
}

/** An action that went through on [deviceId]; the snackbar offers its undo. */
data class Done(val deviceId: String, val entry: HistoryEntry)

/**
 * A restart in progress: [down] once the TV has dropped, so its coming back can be told apart from
 * not having left. Each wait lasts [RESTART_WAIT_MS] from [waitFrom]: the first from [since], the
 * next from each Retry.
 */
data class Restart(val since: Long, val down: Boolean = false, val waitFrom: Long = since, val retried: Boolean = false) {
    enum class Phase { Waiting, Late, Lost }

    /**
     * Late once the first minute is up; Lost when a Retry's minute is up too. A TV that never
     * dropped stays Waiting: it ignored the restart, which [RESTART_GRACE_MS] reports instead.
     */
    fun phase(now: Long) = when {
        !down || now - waitFrom < RESTART_WAIT_MS -> Phase.Waiting
        retried -> Phase.Lost
        else -> Phase.Late
    }
}

/** The newest messages a report's log keeps. */
private const val LOG_LINES = 200

/** The gates book's key once the user said Don't show again on the Debloat gate. */
private const val DEBLOAT_GATE = "debloat"

/** Most TVs are back within this; after it the Remote asks whether to keep waiting. */
const val RESTART_WAIT_MS = 60_000L

/** [DeviceUi.busy] value while "Restore everything" runs. */
const val RESTORING = "restore"

/** [DeviceUi.busy] value while Reset TV runs. */
const val RESETTING = "reset"

/** [DeviceUi.busy] value while the ticked suggestions are being disabled. */
const val DISABLING = "lists"

/** [DeviceUi.busy] values for the TV tweaks; a setting change uses its [Tweak] name. */
const val CLEARING = "caches"
const val SCREENSHOT = "screenshot"

/** [DeviceUi.busy] value while the TV's connection prompt is being answered. */
const val ANSWERING = "request"

/** How long Fire OS takes to hand focus from its closed alert to the prompt under it. */
private const val ALERT_CLOSING_MS = 1_000L

/** Reads of the TV's app list on open before the Apps tab gives up, [APPS_RETRY_MS] apart. */
private const val APPS_READS = 3
private const val APPS_RETRY_MS = 2_000L

/** How often the open Remote asks the TV what it's playing. */
private const val PLAYING_EVERY_MS = 3_000L
/** How often it asks for [PLAYING_GAP_MS] after a media key. */
private const val PLAYING_QUICK_MS = 600L
/** How long the player card keeps its track through reads with nothing playing: Next and Previous leave the app with nothing for a few seconds. */
private const val PLAYING_GAP_MS = 8_000L
/** Reads of one title's art while the app sends none, one per [PLAYING_EVERY_MS]: an app can set the title before its art. */
private const val ART_READS = 3

/** Keys that change what the TV plays, so the player card reads it again. */
private val MEDIA_KEYS = setOf(RemoteKey.PLAY_PAUSE, RemoteKey.PREVIOUS, RemoteKey.NEXT)

/** How often Install a home screen asks the TV whether the launcher is in yet. */
const val STORE_POLL_MS = 3_000L

/** An empty scan starts again after this long, unless Rescan is tapped first. */
const val RESCAN_EVERY_MS = 10_000L

/** How often a connect waiting for Wi-Fi looks again. */
const val WIFI_POLL_MS = 2_000L

/** How long it keeps asking before it says the launcher didn't arrive. */
const val STORE_WAIT_MS = 10 * 60_000L

/** Where a removal ends, from the re-read after it: never Done on a guess. */
fun outcome(access: TvAccess?): Removal = when {
    access?.connected == null || access.allowed == null -> Removal(Removal.Step.Unconfirmed)
    access.onlyThisPhone -> Removal(Removal.Step.Done)
    else -> access.others.firstOrNull()?.let { Removal(Removal.Step.StillConnected, still = Copy.connectionFrom(it.address), open = true) }
        ?: Removal(Removal.Step.StillConnected, still = access.allowed.firstOrNull { !it.phone }?.let { it.name?.let(UiText::Raw) ?: Copy.UNNAMED_COMPUTER })
}

class TellyscopeViewModel(
    private val source: DeviceSource,
    private val storage: PhoneStorage? = null,
    private val allowTimeoutMs: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
    private val updates: Updates? = null,
    private val folds: FoldBook? = null,
    private val keyHaptics: KeyHaptics? = null,
    /** App-wide prompts the user turned off: [DEBLOAT_GATE]. */
    private val gates: FoldBook? = null,
    private val historySeen: SeenBook? = null,
    /** This build and phone, for reports. */
    private val appFacts: AppFacts = AppFacts("unknown", "unknown phone"),
    /**
     * A launcher's APK for Fire OS: a [LauncherDownload] from its developer's GitHub in the GitHub build, which is also
     * the [PlayerDownload] for VLC. The Play build's only checks a file the user picked.
     */
    private val launcherDownload: LauncherPick? = null,
    /** `data/`'s address while the launcher list fails its check, or null once it passes. */
    private val unverified: () -> String? = { SharedLists.unverified },
) : ViewModel() {

    private val _state = MutableStateFlow(UiState(now = clock()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The clock, every second. Apart from [state], so a tick redraws only what shows a time. */
    private val _now = MutableStateFlow(clock())
    val now: StateFlow<Long> = _now.asStateFlow()

    /** One-shot "done, undo?" messages for the snackbar, with the TV they happened on. */
    private val _done = MutableStateFlow<Done?>(null)
    val done: StateFlow<Done?> = _done.asStateFlow()

    /** One-shot snackbar lines: the TV refused, went away mid-action, or a restore or copy finished. */
    private val _notice = MutableStateFlow<UiText?>(null)
    val notice: StateFlow<UiText?> = _notice.asStateFlow()
    /** A notice [run] logged itself, with the app it was about, so the log doesn't get it twice. */
    private var noticeLogged: UiText? = null

    /** This session's messages, newest last, for a report's log. Kept in memory only. */
    private val sessionLog = ArrayDeque<UiText>()

    /** Last stats per TV, so an offline page shows where it stood instead of blanks. Lives as long as the app. */
    private val lastSnapshot = mutableMapOf<String, Snapshot>()
    /**
     * Each TV's app list and debloat list as last shown, so its page opens on them while fresh reads replace them.
     * Saved on the phone too ([saveLast]), so a launch starts from them, offline or not.
     */
    private val lastApps = mutableMapOf<String, List<AppInfo>>()
    private val lastLists = mutableMapOf<String, Suggestions>()
    /** One save at a time, each taking the page as it is then, so an older one never lands last. */
    private val lastSaving = Mutex()

    /** Keys go out one at a time, in the order pressed. */
    private val keys = Mutex()
    /** Where the controller's ✕ goes back to. */
    private var padBeforeController = RemotePad.DPAD
    /**
     * A volume tap is waiting for [keys]. Further taps while it waits are dropped rather than queued,
     * so a burst of taps can't keep a slow TV changing volume after the thumb stops.
     */
    private val volumeWaiting = AtomicBoolean(false)
    /** The Remote's read of what the TV plays; see [watchPlaying]. */
    private var playingJob: Job? = null
    /** The Remote is open and wants that read, so [resume] starts it again after [pause] stopped it. */
    private var playingWanted = false
    /**
     * [watchPlaying] reads again without waiting out its interval: true for a media key that went through,
     * which the app takes a moment to act on; false for a change the TV reported, already made.
     */
    private val playingPoke = Channel<Boolean>(Channel.CONFLATED)
    /**
     * Per TV, the letters the Remote typed that are still in the TV's text box, as far as the phone
     * knows. Backspace deletes only these: on an empty box Delete acts as Back, and YouTube closes.
     * Any other key may move the focus out of the box, and so may closing the Remote, so both forget them.
     */
    private val typed = mutableMapOf<String, Int>()

    private var scanJob: Job? = null
    private var wifiWait: Job? = null
    /** Rescan tapped while an empty scan waits: cuts the wait short. */
    private val scanNow = Channel<Unit>(Channel.CONFLATED)
    /** The add flow is open over a selected TV, so an empty scan keeps looking there too. */
    private var addingTv = false
    private var sideloadJob: Job? = null
    /** File copies by TV: each dialog shows only on its own TV's page, and its Cancel stops only that copy. */
    private val transferJobs = mutableMapOf<String, Job>()
    private val transfers = ConcurrentHashMap<String, TransferUi>() // progress arrives off the main thread
    /** History entries being undone, so a second tap can't run the same Undo again. */
    private val undoInFlight = mutableSetOf<Long>()
    private var liveJob: Job? = null
    private var mediumJob: Job? = null
    private var listsJob: Job? = null
    private var sourceJob: Job? = null
    private var requestJob: Job? = null
    private var accessJob: Job? = null
    private var networkJob: Job? = null
    /** Runs the removal across the reconnect it causes, so [select] doesn't stop it. */
    private var removalJob: Job? = null
    /** Watches the TV for a launcher's install from the Play Store. */
    private var launcherJob: Job? = null
    /** Open on TV: [PLAYER]'s install, then the file. */
    private var playerJob: Job? = null
    private var updateJob: Job? = null
    /** The clock and the device refresh, every second. */
    private var tickJob: Job? = null
    private var checkJob: Job? = null
    /** In the background since [pause]; [resume] starts everything again. */
    private var paused = false
    /** The scan was running, or asked for, while in the background, so [resume] starts it. */
    private var scanOnResume = false
    /** The fingerprint the user waved away on the phone; its prompt stays hidden while the TV shows it. */
    private var dismissedRequest: String? = null

    init {
        // A cast that ends on its own says why once, as a notice, and the Cast tile stays plain; what the
        // TV printed instead of starting goes in the log, for a report. The value already there when this
        // starts is an old cast's, so it's skipped.
        viewModelScope.launch {
            MirrorService.state.drop(1).collect { s ->
                if (s !is MirrorState.Ended) return@collect
                if (s.said.isNotEmpty()) log(UiText.Raw("Cast: ${s.said.joinToString(" | ")}"))
                endText(s.why)?.let { _notice.value = UiText(it) }
            }
        }
        viewModelScope.launch {
            // Remembered TVs open straight to their page (offline until they answer).
            val known = source.known()
            val lists = runCatching { source.listSource() }.getOrNull()
            // Read before the first page opens, so it shows the TV as last seen instead of loading.
            known.forEach { d ->
                runCatching { source.lastState(d.id) }.getOrNull()?.let { last ->
                    if (last.apps.isNotEmpty()) lastApps.putIfAbsent(d.id, last.apps)
                    last.lists?.let { lastLists.putIfAbsent(d.id, it) }
                }
            }
            _state.update { it.copy(devices = known, listSource = lists) }
            if (_state.value.selectedId == null) known.firstOrNull()?.let { select(it.id) }
        }
        startTick()
        updates?.let { u ->
            viewModelScope.launch(Dispatchers.IO) { _state.update { it.copy(checkUpdates = u.enabled, alphaBuild = u.alpha) } }
        }
        keyHaptics?.let { k ->
            viewModelScope.launch(Dispatchers.IO) { _state.update { it.copy(keyHaptics = k.on, keepConnected = k.keepConnected, screenOffTip = !k.screenOffTipSeen, modeTip = !k.modeTipSeen, pad = k.pad) } }
        }
        gates?.let { g ->
            viewModelScope.launch(Dispatchers.IO) { _state.update { it.copy(debloatGate = DEBLOAT_GATE !in g.folded()) } }
        }
        historySeen?.let { h ->
            viewModelScope.launch(Dispatchers.IO) { _state.update { it.copy(historySeen = h.seen()) } }
        }
        folds?.let { f ->
            viewModelScope.launch(Dispatchers.IO) {
                val folded = f.folded().mapNotNull { name -> AppsTab.entries.firstOrNull { it.name == name } }.toSet()
                _state.update { it.copy(foldedSystem = folded) }
            }
        }
        rescan()
        viewModelScope.launch { notice.collect { it?.takeUnless { n -> n === noticeLogged }?.let(::log) } }
        viewModelScope.launch { source.refreshListsOnNetwork() }
        viewModelScope.launch {
            // Off Wi-Fi or under a VPN a scan has nothing to sweep; start over the moment there's a LAN to sweep.
            source.lanUp().collect {
                if (_state.value.scan.let { it.noLan || it.vpn }) {
                    scanJob?.cancel()
                    rescan()
                }
            }
        }
    }

    private fun startTick() {
        tickJob = viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(1_000)
                _now.value = clock()
                val offWifi = !source.onLan()
                val lost = offWifi && !_state.value.offWifi
                _state.update { it.copy(offWifi = offWifi) }
                // Just off Wi-Fi: the TVs show offline now, not after the old connection's read times out.
                if (lost) source.lanLost()
                if (++tick % 3 == 0 || lost) refreshDevices()
            }
        }
    }

    /**
     * The app went to the background: nothing reads the TVs or sweeps the LAN until [resume].
     * What the user started goes on: a copy, an install, an action, the Play Store wait, a removal.
     */
    fun pause() {
        if (paused) return
        paused = true
        tickJob?.cancel()
        checkJob?.cancel()
        scanOnResume = scanJob?.isActive == true
        scanJob?.cancel()
        stopWatching()
        playingJob?.cancel()
        source.pause(true)
    }

    /** Back in the foreground: the TVs are read again and the page on screen picks up where it was, dialogs and all. */
    fun resume() {
        if (!paused) return
        paused = false
        source.pause(false)
        // The notification's Turn off changes it while the app is away.
        keyHaptics?.let { k -> viewModelScope.launch(Dispatchers.IO) { _state.update { it.copy(keepConnected = k.keepConnected) } } }
        startTick()
        if (scanOnResume) rescan()
        if (playingWanted) readPlaying()
        checkJob = viewModelScope.launch {
            // Its connection sat idle: the TV on screen keeps its last values, checking, until it answers
            // a fresh read. Read before that, it would fail and show offline and Try again for a moment.
            val id = _state.value.selectedId
            if (id != null) {
                val checking = source.checking(id)
                if (checking.first()) {
                    updateDevice(id) { it.copy(checking = true) }
                    try {
                        checking.first { !it }
                    } finally {
                        updateDevice(id) { it.copy(checking = false) }
                    }
                }
                // Another TV picked meanwhile is read already.
                if (_state.value.selectedId != id) return@launch
            }
            if (!refreshDevices()) _state.value.selected?.let(::watch)
        }
    }

    fun rescan() {
        if (paused) {
            scanOnResume = true
            return
        }
        if (scanJob?.isActive == true) {
            if (_state.value.scan.nextScanAt != null) scanNow.trySend(Unit)
            return
        }
        scanJob = viewModelScope.launch {
            // Empty scan with the guide on screen: keep looking so the user never has to press anything.
            // The retry stays in this job, as rescan() from here would see it still active.
            val done = { _state.value.let { it.scan.hits.isNotEmpty() || (it.selected != null && !addingTv) } }
            while (true) {
                _state.update { it.copy(scan = it.scan.copy(scanning = true, noLan = false, vpn = false)) }
                source.scan().collect { e ->
                    when (e) {
                        is ScanEvent.Progress -> _state.update { it.copy(scan = it.scan.copy(progress = e.progress)) }
                        is ScanEvent.Found -> _state.update { s ->
                            val known = s.devices.any { it.hit.ip == e.hit.ip }
                            if (known || s.scan.hits.any { it.ip == e.hit.ip }) s
                            else s.copy(scan = s.scan.copy(
                                hits = (s.scan.hits + e.hit).sortedWith(compareBy({ it.maker == null }, { ipKey(it.ip) })),
                                rows = s.scan.rows + (e.hit.ip to RowState.Found),
                            ))
                        }
                        ScanEvent.NoLan -> _state.update { it.copy(scan = it.scan.copy(noLan = true)) }
                        ScanEvent.Vpn -> _state.update { it.copy(scan = it.scan.copy(vpn = true)) }
                        ScanEvent.Done -> Unit
                    }
                }
                _state.update { it.copy(scan = it.scan.copy(scanning = false)) }
                if (done()) break
                scanNow.tryReceive() // drops a tap that raced the last wait's timeout
                _state.update { it.copy(scan = it.scan.copy(nextScanAt = clock() + RESCAN_EVERY_MS)) }
                try {
                    withTimeoutOrNull(RESCAN_EVERY_MS) { scanNow.receive() }
                } finally {
                    _state.update { it.copy(scan = it.scan.copy(nextScanAt = null)) }
                }
                if (done()) break
            }
        }
    }

    /** The add flow opened or closed over a selected TV. Closed, an empty scan stops waiting to look again. */
    fun addingTv(open: Boolean) {
        addingTv = open
        if (open) rescan()
        else if (_state.value.let { it.selected != null && it.scan.nextScanAt != null }) scanJob?.cancel()
    }

    fun connect(hit: ScanHit) {
        wifiWait?.cancel()
        // Off Wi-Fi every try fails at once: wait for the network instead, then ask the TV.
        if (!source.onLan()) {
            setRow(hit.ip, RowState.WaitingForWifi)
            wifiWait = viewModelScope.launch {
                // Polled rather than lanUp(), which stays silent while a VPN is up.
                while (!source.onLan()) delay(WIFI_POLL_MS)
                wifiWait = null
                connect(hit)
            }
            return
        }
        // Wireless-debugging TVs that already know our key connect straight away;
        // the rest answer NeedsPairing and get the code field.
        setRow(hit.ip, RowState.Waiting(clock()))
        viewModelScope.launch {
            val r = withTimeoutOrNull(allowTimeoutMs) { source.connect(hit) }
            when {
                r is ConnectResult.Online -> online(r.device)
                // Wi-Fi dropped mid-connect: the TV never had a chance to answer.
                !source.onLan() -> setRow(hit.ip, RowState.Unreachable(offWifi = true))
                r == ConnectResult.NeedsPairing -> setRow(hit.ip, RowState.Code())
                // A wireless-debugging TV never shows the Allow box: whatever went wrong, the way in is the code.
                hit.kind == ScanKind.Wireless -> setRow(hit.ip, RowState.Code(
                    error = if (r is ConnectResult.Unreachable) Copy.UNREACHABLE else Copy.PAIR_INSTEAD,
                    detail = (r as? ConnectResult.Unreachable)?.message ?: (r as? ConnectResult.WrongCode)?.message,
                ))
                r is ConnectResult.Unreachable -> setRow(hit.ip, RowState.Unreachable(offWifi = false))
                else -> setRow(hit.ip, RowState.NotAllowed)
            }
        }
    }

    /** The connect screen closed: stop waiting for Wi-Fi, so the TV isn't asked behind the user's back. */
    fun leaveConnect(hit: ScanHit) {
        wifiWait?.cancel()
        if (_state.value.scan.rows[hit.ip] == RowState.WaitingForWifi) setRow(hit.ip, RowState.Unreachable(offWifi = true))
    }

    fun codeChanged(hit: ScanHit, input: String) {
        setRow(hit.ip, RowState.Code(input.filter(Char::isDigit).take(6)))
    }

    fun pair(hit: ScanHit) {
        val row = _state.value.scan.rows[hit.ip] as? RowState.Code ?: return
        // Pairing through src/conscryptShim exports the TLS key with SSLSockets, which is Android 12+.
        if (BuildConfig.CONSCRYPT_SHIM && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            setRow(hit.ip, row.copy(busy = false, error = UiText(R.string.vm_pair_needs_android_12), detail = null))
            return
        }
        setRow(hit.ip, row.copy(busy = true, error = null, detail = null))
        viewModelScope.launch {
            when (val r = source.pair(hit, row.input)) {
                is ConnectResult.Online -> online(r.device)
                is ConnectResult.WrongCode -> setRow(hit.ip, row.copy(busy = false, error = Copy.WRONG_CODE, detail = r.message))
                is ConnectResult.Unreachable -> setRow(hit.ip, row.copy(busy = false, error = Copy.UNREACHABLE, detail = r.message))
                ConnectResult.NotAllowed -> setRow(hit.ip, row.copy(busy = false, error = Copy.PAIR_INSTEAD))
                ConnectResult.NeedsPairing -> setRow(hit.ip, row.copy(busy = false, error = UiText(R.string.vm_still_wants_code)))
            }
        }
    }

    /** "Add by IP": `ip` or `ip:port`. Returns an error line, or null when the connect started. */
    fun addByIp(text: String): UiText? {
        val m = Regex("""^(\d{1,3}(?:\.\d{1,3}){3})(?::(\d{1,5}))?$""").find(text.trim())
            ?: return UiText(R.string.vm_not_an_ip)
        val port = m.groupValues[2].toIntOrNull() ?: 5555
        if (port !in 1..65535) return UiText(R.string.vm_bad_port)
        val kind = if (port == 5555) app.tellyscope.data.ScanKind.Classic else app.tellyscope.data.ScanKind.Wireless
        val hit = ScanHit(m.groupValues[1], port, kind, null, null)
        _state.update { s ->
            if (s.scan.hits.any { it.ip == hit.ip }) s
            else s.copy(scan = s.scan.copy(hits = listOf(hit) + s.scan.hits))
        }
        connect(hit)
        return null
    }

    private fun online(device: Device) {
        _state.update { s ->
            s.copy(
                devices = s.devices.filterNot { it.id == device.id } + device,
                // Its code row goes too, so a later ask to pair again starts from empty boxes.
                scan = s.scan.copy(hits = s.scan.hits.filterNot { it.ip == device.hit.ip }, rows = s.scan.rows - device.hit.ip),
            )
        }
        // A TV that comes online mid-copy joins the list; switching pages would hide the copy's dialog and its Cancel.
        if (transferJobs[_state.value.selectedId]?.isActive != true) autoSelect(device.id)
    }

    /** Advanced is open: only it shows [DeviceUi.network], so only then is that read. */
    private var advancedOpen = false

    /**
     * The TV on screen refreshes at the open screen's rates; the others at the slowest.
     * Opening Advanced reads its network fresh; [watchAccess] keeps it up to date until it closes.
     */
    fun showStats(profile: StatsProfile) {
        source.showStats(_state.value.selectedId, profile)
        val open = profile == StatsProfile.ADVANCED
        if (open == advancedOpen) return
        advancedOpen = open
        networkJob?.cancel()
        val id = _state.value.selectedId ?: return
        // Not while the TV isn't being read: offline, or the app in the background.
        if (open && accessJob?.isActive == true) networkJob = viewModelScope.launch { readNetwork(id) }
    }

    private val terminals = mutableMapOf<String, ShellTerminal>()

    /** The selected TV's Shell. Its lines and recent commands stay while the app runs, so closing Shell and opening it again picks up where it was. */
    fun terminal(): ShellTerminal? {
        val id = _state.value.selectedId ?: return null
        return terminals.getOrPut(id) { ShellTerminal(source.shell(id), viewModelScope) }
    }

    override fun onCleared() {
        terminals.values.forEach(ShellTerminal::close)
        super.onCleared()
    }

    /** The user picks [id]. The TV already on screen stays as it is: picking it again would drop what runs on it. */
    fun select(id: String?) {
        if (id != null && id == _state.value.selectedId) return
        show(id)
    }

    /** A launcher install, Debloat or Reset under way on the TV on screen, which [show] would drop. */
    private val running: Boolean
        get() = launcherJob?.isActive == true || playerJob?.isActive == true || _state.value.device.busy.let { it == DISABLING || it == RESETTING }

    /**
     * TV [id] came online. It's shown afresh, unless it's the TV on screen and that would drop a run on it:
     * then the page stays and its reads start again under the run. Another TV is the one the user just
     * connected, so it's shown as [select] would, run or not.
     */
    private fun autoSelect(id: String) {
        val now = _state.value.selected?.takeIf { it.id == id }
        if (now == null || !running) return show(id)
        stopWatching()
        watch(now)
    }

    /** Opens [id]'s page afresh, its reads started again; on the TV already on screen too, after a reconnect. */
    private fun show(id: String?) {
        stopWatching()
        launcherJob?.cancel()
        playerJob?.cancel()
        // A copy still running on this TV keeps its dialog, after a reconnect or a look at another TV.
        val transfer = id?.let(transfers::get)
        _state.value.let { s ->
            // A forgotten TV is no longer in the list, and keeps nothing.
            val old = s.selectedId?.takeIf { old -> s.devices.any { it.id == old } } ?: return@let
            if (s.device.apps.isNotEmpty()) lastApps[old] = s.device.apps
            s.device.lists?.let { lastLists[old] = it }
        }
        // A removal survives the reconnect it causes; the TV coming back reselects it. So does the
        // install dialog: the link drops behind the file picker, and its return reselected the TV
        // a few seconds after the dialog opened, closing it (#290).
        _state.update {
            val same = it.selectedId == id
            val removal = it.device.removal.takeIf { _ -> same }
            val sideload = it.device.sideload.takeIf { _ -> same }
            // Offline too: the page shows what the TV had when last seen, greyed, rather than nothing.
            val apps = id?.let(lastApps::get).orEmpty()
            val lists = id?.let(lastLists::get)
            it.copy(selectedId = id, device = DeviceUi(snapshot = id?.let(lastSnapshot::get), apps = apps, lists = lists, transfer = transfer, removal = removal, sideload = sideload), query = "")
        }
        val device = _state.value.selected ?: return
        // History lives on the phone, so it shows (and undo is offered) even while the TV is off.
        viewModelScope.launch {
            val (history, restorable) = historyOf(device.id)
            val dock = source.dock(device.id)
            val hidden = source.launcherCardHidden(device.id)
            _state.update { if (it.selectedId == device.id) it.copy(device = it.device.copy(history = history, restorable = restorable, dock = dock, launcherCardHidden = hidden)) else it }
        }
        watch(device)
    }

    /** [DeviceSource.apps], up to [APPS_READS] times [APPS_RETRY_MS] apart; the last failure is thrown. */
    private suspend fun readApps(id: String): List<AppInfo> {
        repeat(APPS_READS - 1) {
            try {
                return source.apps(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                delay(APPS_RETRY_MS)
            }
        }
        return source.apps(id)
    }

    /** History and what Restore everything may turn on, read together so the count never lags the list. */
    private suspend fun historyOf(id: String) = source.history(id) to source.restorable(id)

    /** Stops the reads of the TV on screen that [watch] started. */
    private fun stopWatching() {
        liveJob?.cancel()
        mediumJob?.cancel()
        listsJob?.cancel()
        requestJob?.cancel()
        accessJob?.cancel()
        networkJob?.cancel()
    }

    /** Reads the TV on screen while it's online: stats, apps, tweaks, files, lists, prompts, access. Not in the background. */
    private fun watch(device: Device) {
        if (paused || device.state != DeviceState.Online) return
        val id = device.id
        // Only a page with no list yet says it's loading; back from the background, the list stays up.
        updateDevice(id) { it.copy(appsLoading = it.apps.isEmpty()) }
        liveJob = viewModelScope.launch {
            source.live(id).collect { snap ->
                lastSnapshot[id] = snap
                _state.update { it.copy(device = it.device.copy(snapshot = snap, recent = (it.device.recent + snap).filter { r -> snap.at - r.at <= RECENT_MS })) }
            }
        }
        // One read of the app list per open: Apps and the TV's list both use it. The list
        // download runs in its own job, so it never holds up apps or stats.
        val apps = CompletableDeferred<List<AppInfo>>()
        listsJob = viewModelScope.launch { loadLists(id) { apps.await() } }
        requestJob = viewModelScope.launch { watchRequests(id) }
        accessJob = viewModelScope.launch { watchAccess(id) }
        mediumJob = viewModelScope.launch {
            // A TV that drops mid-read throws; the live flow ends and the offline card takes over.
            try {
                // Read first: update {} may run its block again, and must never call the TV.
                // A read the network cuts short is tried again: a TV that stays online keeps its Apps tab empty otherwise.
                val read = try {
                    readApps(id)
                } catch (e: Exception) {
                    apps.completeExceptionally(e)
                    updateDevice(id) { it.copy(appsLoading = false) }
                    throw e
                }
                updateDevice(id) { it.copy(apps = read, appsLoading = false) }
                saveLast(id)
                apps.complete(read)
                pruneDock(id, read)
                val tweaks = source.tweaks(id)
                updateDevice(id) { it.copy(tweaks = tweaks) }
                loadFiles()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing to show: the stats stop and the offline card explains.
            }
        }
    }

    /**
     * Remembered TVs reconnect on their own; pick up their state and restart stats when one comes back.
     * True when that reselected the TV on screen.
     */
    private suspend fun refreshDevices(): Boolean {
        val known = source.known()
        val before = _state.value.selected?.state
        _state.update { s -> s.copy(devices = known, restarting = restarts(s.restarting, known)) }
        val now = _state.value.selected ?: return false
        if (now.state != DeviceState.Online || before == DeviceState.Online) return false
        autoSelect(now.id)
        return true
    }

    /** Reconnect button: a TV stopped at "not allowed" asks again; an offline one restarts its stats. */
    fun reconnect(id: String) {
        viewModelScope.launch {
            source.reconnect(id)
            // A TV that came back is selected already; again would read it all twice.
            if (!refreshDevices() || _state.value.selectedId != id) show(id)
        }
    }

    /** Cancel on the Allow step after Connect again: a logged-out TV shows its logout page again. */
    fun cancelReconnect(id: String) {
        viewModelScope.launch {
            source.cancelReconnect(id)
            refreshDevices()
        }
    }

    fun rename(id: String, name: String?) {
        viewModelScope.launch {
            source.rename(id, name)
            _state.update { it.copy(devices = source.known()) }
        }
    }

    fun forget(id: String) {
        viewModelScope.launch {
            source.forget(id)
            lastApps.remove(id)
            lastLists.remove(id)
            val known = source.known()
            val lists = runCatching { source.listSource() }.getOrNull()
            _state.update { it.copy(devices = known, listSource = lists) }
            // Next TV, online ones first; none left means back to the scan screen.
            select((known.firstOrNull { it.state == DeviceState.Online } ?: known.firstOrNull())?.id)
            // The scan skipped it while it was known, so look again; the TV turns up as a fresh hit.
            if (known.isEmpty()) rescan()
        }
    }

    fun query(q: String) = _state.update { it.copy(query = q) }

    /** First tap on an action button: show what it will do. */
    fun propose(pkg: String, action: Action) =
        _state.update { it.copy(device = it.device.copy(pending = pkg to action)) }

    fun cancel() = _state.update { it.copy(device = it.device.copy(pending = null)) }

    fun confirm() {
        val (pkg, action) = _state.value.device.pending ?: return
        run(pkg, action)
    }

    /** A pending switch to a launcher with an accessibility service, answered in the dialog that asks about it. */
    fun confirmHome(service: Boolean) {
        val (pkg, action) = _state.value.device.pending?.takeIf { it.second == Action.Home } ?: return
        run(pkg, action) { id -> source.makeHome(id, pkg, service) }
    }

    /** Turns on the accessibility service of [pkg], the launcher on Home, after a switch left it off. */
    fun homeServiceOn(pkg: String) {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { it.copy(busy = pkg) }
        viewModelScope.launch {
            val apps = try {
                source.homeServiceOn(id, pkg)
                source.apps(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notice.value = UiText.Capitalized(e.why(R.string.vm_didnt_work))
                rereadAfterFailure(id)
                return@launch
            }
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(apps = apps, busy = null, history = history, restorable = restorable) }
        }
    }

    /** Got it on the TV page's card about [pkg]'s service being off: it stays away until the next switch. */
    fun dismissServiceNote(pkg: String) {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { d -> d.copy(apps = d.apps.map { if (it.packageName == pkg) it.copy(homeServiceNote = false) else it }) }
        viewModelScope.launch {
            try {
                source.dismissServiceNote(id, pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Only the card's memory: at worst it shows again next time.
            }
        }
    }

    /**
     * Undoes [entry] on the TV it happened on. The snackbar passes [deviceId] because the user may
     * have switched TVs since; History only lists the selected TV's entries.
     */
    fun undo(entry: HistoryEntry, deviceId: String? = _state.value.selectedId) {
        if (deviceId == null || entry.undo == null || !undoInFlight.add(entry.id)) return
        viewModelScope.launch {
            // Both the snackbar and History offer Undo: an entry already undone from one is done.
            val now = source.history(deviceId).firstOrNull { it.id == entry.id } ?: entry
            val undo = now.undo
            val tweak = Tweak.entries.firstOrNull { it.name == now.packageName }
            when {
                now.undoneAt != null || undo == null -> undoInFlight -= entry.id
                now.action != Action.Change -> run(now.packageName, undo, undoing = now.id, id = deviceId)
                tweak != null -> change(tweak, now.previous.orEmpty(), undoing = now.id, id = deviceId)
                else -> {
                    // A setting this version doesn't know, from a newer one's History.
                    undoInFlight -= entry.id
                    _notice.value = Copy.CANT_UNDO
                }
            }
        }
    }

    /** Opens Install a home screen on its picker; not before the launcher list has been downloaded once. */
    fun openLauncherFlow() {
        val id = _state.value.selectedId ?: return
        val apps = _state.value.device.apps
        // The picker opens on the launcher Home opens now, when it has a row there.
        val home = apps.firstOrNull { it.home }?.packageName
        val fire = fireLauncher()?.takeIf { _state.value.selected?.let { d -> fireInstall(d, apps) } == true }
        if (fire != null) {
            val pkg = fireLaunchers().firstOrNull { it.pkg == home }?.pkg ?: fire.pkg
            updateDevice(id) { it.copy(launcher = LauncherFlow(pkg = pkg, fire = FireInstall(list = unverified()))) }
            return
        }
        if (RECOMMENDED.isEmpty()) {
            _notice.value = Copy.NO_LAUNCHER_LIST
            return
        }
        val listed = home?.takeIf { h -> RECOMMENDED.any { it.pkg == h } || otherLaunchers(apps).any { it.packageName == h } }
        updateDevice(id) { it.copy(launcher = listed?.let { pkg -> LauncherFlow(pkg = pkg) } ?: LauncherFlow()) }
    }

    /** Fire OS's picker, before anything started: [pkg], one of [fireLaunchers], is the one Install acts on. */
    fun chooseFireLauncher(pkg: String) {
        val id = _state.value.selectedId ?: return
        if (fireLaunchers().none { it.pkg == pkg }) return
        updateDevice(id) { d -> d.copy(launcher = d.launcher?.let { l -> if (l.fireOs && l.fire?.step == null) l.copy(pkg = pkg) else l }) }
    }

    private fun setFire(id: String, f: (FireInstall) -> FireInstall) =
        updateDevice(id) { d -> d.copy(launcher = d.launcher?.let { l -> l.fire?.let { l.copy(fire = f(it)) } }) }

    /** The download, when this build has one: never in the Play build. */
    private val downloader get() = launcherDownload as? LauncherDownload

    /** Download directly is offered beside the Play Store: there's a way to download, as on Fire OS. */
    val directDownload get() = downloader != null

    /** [pkg]'s entry on the launcher list, when it says how to check its APK: the only launchers installed from one. */
    private fun apkLauncher(pkg: String?): KnownLauncher? =
        RECOMMENDED.firstOrNull { it.pkg == pkg }?.launcher?.takeIf { it.signers.isNotEmpty() }

    /**
     * Install [pkg] on Fire OS, or Download directly in the picker: reads its latest release, for the
     * confirm dialog to show where it comes from.
     */
    fun checkLauncherApk(pkg: String) {
        val id = _state.value.selectedId ?: return
        val download = downloader ?: return
        val launcher = apkLauncher(pkg) ?: return
        val store = _state.value.device.launcher?.let { it.fire?.store ?: true } ?: return
        val list = unverified()
        launcherJob?.cancel()
        updateDevice(id) { d -> d.copy(launcher = d.launcher?.copy(pkg = pkg, fire = FireInstall(FireInstall.Step.Checking, store = store, list = list))) }
        launcherJob = viewModelScope.launch {
            val release = try {
                download.latest(launcher)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RateLimited) {
                return@launch setFire(id) { FireInstall(FireInstall.Step.NoDownload, store = store, until = e.until, list = list) }
            } catch (_: Exception) {
                return@launch setFire(id) { FireInstall(FireInstall.Step.NoDownload, store = store, list = list) }
            }
            setFire(id) { FireInstall(FireInstall.Step.Confirm, release, store = store, list = list) }
        }
    }

    /**
     * The list's check changed since the flow read it ([FireInstall.list]), so the signers may not be what the user
     * saw or ticked: back to Checking against the list as it is now (in the Play build, to the pick), and nothing installs.
     */
    private fun listChanged(id: String, flow: LauncherFlow): Boolean {
        val fire = flow.fire ?: return false
        val list = unverified()
        if (list == fire.list) return false
        if (downloader == null) setFire(id) { FireInstall(list = list) } else checkLauncherApk(flow.pkg)
        return true
    }

    /** The tick on a launcher from a list that failed its check ([FireInstall.list]): until it's on, nothing downloads or installs. */
    fun trustLauncherList(on: Boolean) {
        val id = _state.value.selectedId ?: return
        setFire(id) { if (it.list != null) it.copy(trusted = on) else it }
    }

    /**
     * Download and install: fetches the APK, which must be the launcher signed by its developer, then installs it
     * over adb like any sideload. Nothing reaches the TV unless the check passes.
     */
    fun installLauncherApk() {
        val id = _state.value.selectedId ?: return
        val download = downloader ?: return
        val flow = _state.value.device.launcher ?: return
        val launcher = apkLauncher(flow.pkg) ?: return
        val release = flow.fire?.takeIf { it.step == FireInstall.Step.Confirm && !it.gated }?.release ?: return
        if (listChanged(id, flow)) return
        launcherJob?.cancel()
        setFire(id) { it.copy(step = FireInstall.Step.Downloading, progress = null, picked = false, size = null, until = null) }
        launcherJob = viewModelScope.launch {
            val app = try {
                download.fetch(launcher, release) { p -> setFire(id) { it.copy(progress = p) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: WrongApk) {
                return@launch setFire(id) { it.copy(step = FireInstall.Step.WrongApk) }
            } catch (_: Exception) {
                return@launch setFire(id) { it.copy(step = FireInstall.Step.NoDownload) }
            }
            installFetched(id, launcher, app)
        }
    }

    /**
     * Pick the downloaded file, after Couldn't download: the file the user picked, checked like the download,
     * then installed the same way. Nothing reaches the TV unless it's the launcher signed by its developer.
     */
    fun pickedLauncherApk(uri: Uri) {
        val id = _state.value.selectedId ?: return
        val download = launcherDownload ?: return
        val flow = _state.value.device.launcher ?: return
        val launcher = apkLauncher(flow.pkg) ?: return
        // The picker answers on its own timing: only from a step that offers it, never over a running install.
        val fire = flow.fire ?: return
        val step = fire.step
        // With no download (the Play build), it's offered from the start.
        val start = downloader == null && step == null
        if (!start && step != FireInstall.Step.NoDownload && step != FireInstall.Step.WrongApk && step != FireInstall.Step.Refused) return
        if (fire.gated || listChanged(id, flow)) return
        launcherJob?.cancel()
        setFire(id) { it.copy(step = FireInstall.Step.Reading, picked = true, progress = null, size = null) }
        launcherJob = viewModelScope.launch {
            val app = try {
                download.open(uri, launcher)
            } catch (e: CancellationException) {
                throw e
            } catch (_: WrongApk) {
                return@launch setFire(id) { it.copy(step = FireInstall.Step.WrongApk) }
            } catch (_: Exception) {
                return@launch setFire(id) { it.copy(step = FireInstall.Step.Refused, error = Copy.CANT_READ_FILE) }
            }
            installFetched(id, launcher, app)
        }
    }

    /** The launcher, downloaded or picked and checked, onto the TV over adb like any sideload. */
    private suspend fun installFetched(id: String, launcher: KnownLauncher, app: PickedApp) {
        setFire(id) { it.copy(step = FireInstall.Step.Installing, progress = null, size = app.sizeBytes) }
        val result = try {
            source.install(id, app.files, app.info, allowDowngrade = false) { p -> setFire(id) { it.copy(progress = p) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return setFire(id) { it.copy(step = FireInstall.Step.Refused, error = Copy.SIDELOAD_LOST) }
        }
        when (result) {
            // The steps close with it: Installing would keep them up, and Close waits on that.
            InstallResult.Done -> launcherInstalled(id, launcher.pkg) { step ->
                updateDevice(id) { it.copy(launcher = it.launcher?.let { l -> l.copy(step = step, fire = if (l.fire?.store == true) null else FireInstall(list = l.fire?.list)) }) }
            }
            is InstallResult.Refused -> setFire(id) {
                it.copy(step = FireInstall.Step.Refused, error = Copy.installRefused(result.reason, launcher.name))
            }
        }
    }

    /** X or Stop on a Fire OS step: back to the start, or to the picker after Download directly. Not while the install runs. */
    fun dismissLauncherApk() {
        val id = _state.value.selectedId ?: return
        if (_state.value.device.launcher?.fire?.step == FireInstall.Step.Installing) return
        launcherJob?.cancel()
        updateDevice(id) { d -> d.copy(launcher = d.launcher?.let { l -> l.copy(fire = if (l.fire?.store == true) null else FireInstall(list = l.fire?.list)) }) }
    }

    /** Not now on the Apps tab's card: it stays away on this TV, and Tweaks keeps the way in. */
    fun hideLauncherCard() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { it.copy(launcherCardHidden = true) }
        viewModelScope.launch { runCatching { source.hideLauncherCard(id) } }
    }

    /** Back to the picker, [pkg] still chosen; Choose another from a dead end. */
    fun pickLauncher(pkg: String) {
        val id = _state.value.selectedId ?: return
        launcherJob?.cancel()
        updateDevice(id) { it.copy(launcher = LauncherFlow(LauncherFlow.Step.Pick, pkg)) }
    }

    fun closeLauncherFlow() {
        val id = _state.value.selectedId ?: return
        // An install under way finishes; cutting it off could leave the TV half done.
        if (_state.value.device.launcher?.fire?.step == FireInstall.Step.Installing) return
        launcherJob?.cancel()
        updateDevice(id) { it.copy(launcher = null) }
    }

    /**
     * Opens the Play Store on the TV at [pkg]'s page, then checks every few seconds whether it's
     * installed, or the Store has closed without it, which goes back to the picker. Where the Store
     * didn't open, it keeps checking while the user searches by hand. After [STORE_WAIT_MS] without it,
     * it stops at [LauncherFlow.Step.Left]. A Google sign-in or consent screen the Store opens counts
     * as the Store.
     */
    fun installLauncher(pkg: String) {
        val id = _state.value.selectedId ?: return
        launcherJob?.cancel()
        val step = { s: LauncherFlow.Step -> updateDevice(id) { it.copy(launcher = it.launcher?.let { _ -> LauncherFlow(s, pkg) }) } }
        // Already on the TV, installed since the picker was drawn (Open Store again after the wait): no Store detour.
        _state.value.device.apps.firstOrNull { it.packageName == pkg && it.enabled }?.let { have ->
            if (have.homeInstead != null) {
                step(LauncherFlow.Step.Installed)
            } else {
                updateDevice(id) { it.copy(launcher = null) }
                _notice.value = if (have.home) Copy.launcherIsHome(launcherName(pkg)) else Copy.launcherInstalled(launcherName(pkg))
            }
            return
        }
        step(LauncherFlow.Step.Waiting)
        launcherJob = viewModelScope.launch {
            val opened = try {
                source.openStore(id, pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (!opened) step(LauncherFlow.Step.NoStore)
            var seen = opened
            repeat((STORE_WAIT_MS / STORE_POLL_MS).toInt()) {
                delay(STORE_POLL_MS)
                val now = try {
                    source.storeState(id, pkg)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@repeat // a dropped read: the next one tells
                }
                when (now) {
                    StoreState.Installed -> return@launch launcherInstalled(id, pkg, step)
                    StoreState.InStore -> seen = true
                    StoreState.Elsewhere -> if (seen) {
                        // The Store closed without it: back to the picker, still chosen, and the snackbar says so.
                        step(LauncherFlow.Step.Pick)
                        _notice.value = Copy.wasntInstalled(launcherName(pkg))
                        return@launch
                    }
                }
            }
            step(LauncherFlow.Step.Left)
        }
    }

    /** [pkg] is now on the TV: rereads the apps, then on to Make it the home screen. */
    private suspend fun launcherInstalled(id: String, pkg: String, step: (LauncherFlow.Step) -> Unit) {
        val apps = try {
            source.apps(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        apps?.let { a -> updateDevice(id) { it.copy(apps = a) } }
        // No way to offer it as Home (the TV asks each time): say where to find it instead.
        if (apps?.firstOrNull { it.packageName == pkg }?.homeInstead == null) {
            updateDevice(id) { it.copy(launcher = null) }
            _notice.value = Copy.launcherInstalled(launcherName(pkg))
        } else {
            step(LauncherFlow.Step.Installed)
        }
    }

    /** Yes on the installed launcher, with its accessibility service or without; the flow closes and the switch runs. */
    fun switchToLauncher(service: Boolean) {
        makeHome(_state.value.device.launcher?.pkg ?: return, service)
    }

    /** Make Home on [pkg], from the picker or after its install: the flow closes and the switch runs. */
    fun makeHome(pkg: String, service: Boolean) {
        val id = _state.value.selectedId ?: return
        launcherJob?.cancel()
        updateDevice(id) { it.copy(launcher = null) }
        run(pkg, Action.Home, id = id) { source.makeHome(it, pkg, service) }
    }

    /** Open in the picker: shows the launcher [pkg] on the TV. The picker stays. */
    fun openLauncher(pkg: String) {
        val label = _state.value.device.apps.firstOrNull { it.packageName == pkg }?.label ?: launcherName(pkg)
        open(pkg, Copy.cantOpen(label))
    }

    /** Not now on the installed launcher: where to switch later. */
    fun launcherLater() {
        val pkg = _state.value.device.launcher?.pkg ?: return
        closeLauncherFlow()
        _notice.value = Copy.launcherLater(launcherName(pkg))
    }

    /** Ad-blocking Private DNS through [host], or back to Automatic with null. */
    fun setDns(host: String?) = change(Tweak.PRIVATE_DNS, TvSettings.dns(host))

    fun setFastAnimations(fast: Boolean) = change(Tweak.ANIMATIONS, TvSettings.animations(fast))

    private fun change(tweak: Tweak, values: Map<String, String?>, undoing: Long? = null, id: String? = _state.value.selectedId) {
        if (id == null) return
        updateDevice(id) { it.copy(busy = tweak.name) }
        viewModelScope.launch {
            val (entry, tweaks) = try {
                source.change(id, tweak, values, undoing) to source.tweaks(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A change can fail after it was recorded (a rollback that didn't take), so History is reread.
                val (history, restorable) = historyOf(id)
                updateDevice(id) { it.copy(busy = null, history = history, restorable = restorable) }
                undoing?.let(undoInFlight::remove) // a failed Undo can be tried again
                _notice.value = UiText.Capitalized(e.why(R.string.vm_didnt_work))
                return@launch
            }
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(tweaks = tweaks, busy = null, history = history, restorable = restorable) }
            if (undoing == null) _done.value = Done(id, entry)
        }
    }

    fun clearCaches() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { it.copy(busy = CLEARING) }
        viewModelScope.launch {
            _notice.value = try {
                Copy.cachesCleared(source.clearCaches(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UiText.Capitalized(e.why(R.string.vm_didnt_work))
            }
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(busy = null, history = history, restorable = restorable) }
        }
    }

    /** The "save as" picker's answer for a screenshot; null when the user backed out. */
    fun screenshotTo(uri: Uri?) {
        val id = _state.value.selectedId ?: return
        val storage = storage ?: return
        if (uri == null) return
        updateDevice(id) { it.copy(busy = SCREENSHOT) }
        viewModelScope.launch {
            try {
                storage.create(uri).use { sink -> source.screenshot(id, sink) }
                _notice.value = Copy.SCREENSHOT_SAVED
            } catch (e: CancellationException) {
                storage.delete(uri)
                throw e
            } catch (_: Exception) {
                storage.delete(uri)
                _notice.value = Copy.SCREENSHOT_FAILED
            } finally {
                updateDevice(id) { it.copy(busy = null) }
            }
        }
    }

    /** Changes [id]'s page only while it is still the one shown; a result for another TV is dropped. */
    private fun updateDevice(id: String, f: (DeviceUi) -> DeviceUi) =
        _state.update { s -> if (s.selectedId == id) s.copy(device = f(s.device)) else s }

    private fun run(
        pkg: String,
        action: Action,
        undoing: Long? = null,
        id: String? = _state.value.selectedId,
        act: suspend (String) -> HistoryEntry = { source.act(it, action, pkg, undoing) },
    ) {
        if (id == null) return
        updateDevice(id) { it.copy(pending = null, busy = pkg) }
        viewModelScope.launch {
            // The source throws with the user-facing reason when the TV refuses.
            val (entry, apps) = try {
                act(id) to source.apps(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything else (a dropped socket) still must not crash the app.
                undoing?.let(undoInFlight::remove) // a failed Undo can be tried again
                // A reset's Undo can get partway, so History shows where it ended.
                if (undoing != null) runCatching { historyOf(id) }.getOrNull()?.let { (h, r) -> updateDevice(id) { it.copy(history = h, restorable = r) } }
                val why = UiText.Capitalized(e.why(R.string.vm_didnt_work))
                // A refusal doesn't name the app, so a report wouldn't say which one it was.
                log(UiText.Join(listOf(UiText.Raw("${action.name} $pkg:"), why), " "))
                // What the TV printed, or where Home ended up after a rollback, is for the report only.
                (e as? ActionFailed)?.details?.takeIf { it.isNotBlank() }?.let { log(UiText.Raw(it)) }
                noticeLogged = why
                _notice.value = why
                rereadAfterFailure(id)
                return@launch
            }
            // A reset's Undo can put settings back too.
            val tweaks = if (action == Action.Reset) runCatching { source.tweaks(id) }.getOrNull() else null
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(apps = apps, tweaks = tweaks ?: it.tweaks, busy = null, history = history, restorable = restorable) }
            if (undoing == null) _done.value = Done(id, entry)
            if (action == Action.Uninstall) pruneDock(id, apps)
        }
    }

    /**
     * A change can fail halfway (a Home switch whose old launcher didn't come back, recorded first),
     * so the rows and History show what the TV has now. A TV that dropped keeps what was shown.
     */
    private suspend fun rereadAfterFailure(id: String) {
        val apps = runCatching { source.apps(id) }.getOrNull()
        val read = runCatching { historyOf(id) }.getOrNull()
        updateDevice(id) { it.copy(apps = apps ?: it.apps, busy = null, history = read?.first ?: it.history, restorable = read?.second ?: it.restorable) }
    }

    /** The user picked one or more files to install. Reads them, then asks the TV what it has. */
    fun pickedApp(uris: List<Uri>) {
        val id = _state.value.selectedId ?: return
        val storage = storage ?: return
        if (uris.isEmpty()) return
        setSideload(SideloadUi())
        sideloadJob = viewModelScope.launch {
            read(id, notAnApp = Copy.NOT_AN_APP, cantRead = Copy.CANT_READ) { storage.readApp(uris) }
        }
    }

    /**
     * Install on TV in an app file's sheet: copies the file to the phone, then goes on as [pickedApp] does. The phone
     * can't read an app on the TV, and a bundle has to be unpacked before its parts go back.
     */
    fun installFile(file: TvFile) {
        val id = _state.value.selectedId ?: return
        val storage = storage ?: return
        val folder = _state.value.device.files.folder
        setSideload(SideloadUi(SideloadUi.Step.Copying, name = file.name, progress = Progress(0, file.size)))
        sideloadJob = viewModelScope.launch {
            try {
                storage.appCopy(file.name).use { sink ->
                    source.pull(id, folder, file, sink) { p -> updateSideload { it.copy(progress = p) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch updateDevice(id) { it.copy(sideload = SideloadUi(SideloadUi.Step.Failed, error = Copy.getFailed(file.name))) }
            }
            updateSideload { it.copy(step = SideloadUi.Step.Reading, progress = null) }
            read(id, notAnApp = Copy.notAnAppFile(file.name), cantRead = Copy.getFailed(file.name)) { storage.readAppCopy(file.name) }
        }
    }

    /** Reads the app with [readApp], then asks the TV what it has: Ready, or Failed with what went wrong. */
    private suspend fun read(id: String, notAnApp: UiText, cantRead: UiText, readApp: suspend () -> PickedApp) {
        // The phone's file and the TV fail apart: nothing has been sent yet, so neither is "lost partway".
        val app = try {
            readApp()
        } catch (e: CancellationException) {
            throw e
        } catch (_: NotAnApp) {
            return updateDevice(id) { it.copy(sideload = SideloadUi(SideloadUi.Step.Failed, error = notAnApp)) }
        } catch (_: Exception) {
            return updateDevice(id) { it.copy(sideload = SideloadUi(SideloadUi.Step.Failed, error = cantRead)) }
        }
        val ui = try {
            SideloadUi(SideloadUi.Step.Ready, app, source.installed(id, app.info.packageName))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SideloadUi(SideloadUi.Step.Failed, error = Copy.UNREACHABLE)
        }
        updateDevice(id) { it.copy(sideload = ui) }
    }

    fun allowDowngrade(allow: Boolean) = updateSideload { it.copy(allowDowngrade = allow) }

    fun install() {
        val id = _state.value.selectedId ?: return
        val ready = _state.value.device.sideload?.takeIf { it.step == SideloadUi.Step.Ready } ?: return
        val app = ready.app ?: return
        if (ready.kind == InstallKind.DOWNGRADE && !ready.allowDowngrade) return
        setSideload(ready.copy(step = SideloadUi.Step.Installing))
        sideloadJob = viewModelScope.launch {
            val r = try {
                source.install(id, app.files, app.info, ready.allowDowngrade) { p -> updateSideload { it.copy(progress = p) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch updateDevice(id) { it.copy(sideload = ready.copy(step = SideloadUi.Step.Failed, error = Copy.SIDELOAD_LOST)) }
            }
            when (r) {
                InstallResult.Done -> {
                    updateDevice(id) { it.copy(sideload = ready.copy(step = SideloadUi.Step.Installed)) }
                    runCatching { source.apps(id) }.onSuccess { apps -> updateDevice(id) { it.copy(apps = apps) } }
                }
                is InstallResult.Refused -> updateDevice(id) {
                    log(UiText.Raw("Install ${app.info.packageName} ${app.info.versionName.orEmpty()}: ${r.detail ?: r.reason}"))
                    it.copy(sideload = ready.copy(step = SideloadUi.Step.Failed, error = Copy.installRefused(r.reason, app.label), detail = r.detail))
                }
            }
        }
    }

    private fun log(line: UiText) = synchronized(sessionLog) {
        sessionLog.addLast(UiText.Join(listOf(UiText.Raw(SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(clock()))), line), " "))
        while (sessionLog.size > LOG_LINES) sessionLog.removeFirst()
    }

    /**
     * Opens the report screen about the selected TV, reading it if it's online. [details] starts what
     * the user writes; [said] is what the TV answered, added to the log.
     */
    fun openReport(kind: ReportKind, details: String = "", said: String? = null) {
        val tv = _state.value.selected?.takeIf { it.state == DeviceState.Online }
        val log = synchronized(sessionLog) { sessionLog.toList() } + listOfNotNull(said?.let { UiText(R.string.vm_report_tv_said, it) })
        val connection = when (tv?.hit?.kind) {
            ScanKind.Classic -> Reports.Connection.PORT_5555
            ScanKind.Wireless -> Reports.Connection.WIRELESS_DEBUGGING
            null -> Reports.Connection.COULD_NOT_CONNECT
        }
        _state.update { it.copy(report = ReportUi(kind, appFacts, connection, reading = tv != null, details = details, log = log.takeIf { it.isNotEmpty() }?.let { UiText.Join(it, "\n") })) }
        tv ?: return
        viewModelScope.launch {
            val facts = try { source.facts(tv.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            _state.update { st -> st.copy(report = st.report?.copy(tv = facts, reading = false)) }
        }
    }

    /** The report went to GitHub: done, unless something was cut, which the screen then offers to add. */
    fun reportOpened(report: Report) {
        _state.update { st -> st.copy(report = if (report.rest == null) null else st.report?.copy(posted = report)) }
    }

    fun closeReport() = _state.update { it.copy(report = null) }

    /** Cancel or Done on the install dialog. Not while installing: the dialog has no button then. */
    fun closeSideload() {
        if (_state.value.device.sideload?.step == SideloadUi.Step.Installing) return
        sideloadJob?.cancel()
        storage?.clearApp()
        setSideload(null)
    }

    /** Open on TV in an app's row, kept in History like the other actions. */
    fun openApp(pkg: String) = run(pkg, Action.Open)

    /** "Open on TV" after a successful install. */
    fun openInstalled() {
        val pkg = _state.value.device.sideload?.app?.info?.packageName ?: return
        closeSideload()
        run(pkg, Action.Open)
    }

    /** The player's download, when this build has one: never in the Play build. */
    private val playerDownload get() = launcherDownload as? PlayerDownload

    private fun setPlayer(id: String, f: (PlayerFlow) -> PlayerFlow) = updateDevice(id) { d -> d.copy(player = d.player?.let(f)) }

    private fun appLabel(pkg: String) =
        if (pkg == PLAYER.pkg) PLAYER.name else _state.value.device.apps.firstOrNull { it.packageName == pkg }?.label ?: AppNames.fallback(pkg)

    /**
     * Open on TV in a file's row. A picture opens in whatever the TV has. A video or a song opens in [PLAYER] when it's
     * there, else in the TV's own player; with none, [PlayerFlow] offers [PLAYER].
     */
    fun openFile(file: TvFile) {
        val id = _state.value.selectedId ?: return
        val folder = _state.value.device.files.folder
        val (kind, mime) = media(file.name) ?: return
        if (playerJob?.isActive == true) return
        playerJob = viewModelScope.launch {
            val found = try {
                handlers(kind, source.fileHandlers(id, folder, file, mime))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _notice.value = Copy.REMOTE_LOST
                return@launch
            }
            when {
                PLAYER.pkg in found.players -> openIn(id, folder, file, mime, PLAYER.pkg)
                // The TV's default, or its chooser when it has several.
                found.players.isNotEmpty() -> openIn(id, folder, file, mime, null)
                // A gallery or a browser that only opens it still beats a prompt to install a player.
                found.others.isNotEmpty() -> openIn(id, folder, file, mime, found.others.first())
                kind == MediaKind.Image -> _notice.value = Copy.nothingOpens(file.name)
                else -> offerPlayer(id, PlayerFlow(folder, file, kind, mime, PlayerStore.None, download = false))
            }
        }
    }

    /** Opens [file] in [pkg], or the TV's pick when null, and the snackbar says how it went. */
    private suspend fun openIn(id: String, folder: TvFolder, file: TvFile, mime: String, pkg: String?) {
        val ok = try {
            source.openFile(id, folder, file, mime, pkg, allowReading = pkg == PLAYER.pkg)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        _notice.value = when {
            !ok -> Copy.cantOpenFile(file.name)
            pkg == null -> Copy.openedFile(file.name)
            else -> Copy.openedFileIn(file.name, appLabel(pkg))
        }
    }

    /** The prompt for [flow], where the TV's store or this build can get [PLAYER]; else the app that only opens it, if any. */
    private suspend fun offerPlayer(id: String, flow: PlayerFlow) {
        val device = _state.value.selected ?: return
        val apps = _state.value.device.apps
        val store = when {
            hasPlayStore(apps) -> PlayerStore.Play
            isFireOs(device, apps) && apps.any { it.packageName == AMAZON_APPSTORE && it.enabled } -> PlayerStore.Appstore
            else -> PlayerStore.None
        }
        val download = playerDownload != null
        // Nowhere to get it from.
        if (store == PlayerStore.None && !download) {
            _notice.value = Copy.nothingOpens(flow.file.name)
            return
        }
        updateDevice(id) { it.copy(player = flow.copy(store = store, download = download)) }
    }

    /**
     * Get it from Play Store, or Open Appstore: opens the TV's store, then checks every few seconds whether [PLAYER] is
     * in, and opens the file in it. The Play Store closing without it goes back to the prompt; after [STORE_WAIT_MS] it stops.
     */
    fun playerFromStore() {
        val id = _state.value.selectedId ?: return
        val p = _state.value.device.player ?: return
        if (p.store == PlayerStore.None) return
        val play = p.store == PlayerStore.Play
        playerJob?.cancel()
        setPlayer(id) { it.copy(step = PlayerFlow.Step.Waiting, opened = true) }
        playerJob = viewModelScope.launch {
            val opened = try {
                if (play) source.openStore(id, PLAYER.pkg) else source.launch(id, AMAZON_APPSTORE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (!opened) setPlayer(id) { it.copy(opened = false) }
            var seen = opened && play
            repeat((STORE_WAIT_MS / STORE_POLL_MS).toInt()) {
                delay(STORE_POLL_MS)
                val now = try {
                    source.storeState(id, PLAYER.pkg)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@repeat // a dropped read: the next one tells
                }
                when (now) {
                    StoreState.Installed -> return@launch playerInstalled(id, p)
                    StoreState.InStore -> seen = true
                    // Only the Play Store is seen on screen; the Appstore is waited out.
                    StoreState.Elsewhere -> if (seen && play) {
                        setPlayer(id) { it.copy(step = PlayerFlow.Step.Ask) }
                        _notice.value = Copy.wasntInstalled(PLAYER.name)
                        return@launch
                    }
                }
            }
            playerFailed(id, Copy.wasntInstalled(PLAYER.name))
        }
    }

    /** Download directly: the warning, with where the download comes from once it's read. */
    fun playerDirect() {
        val id = _state.value.selectedId ?: return
        val p = _state.value.device.player ?: return
        val download = playerDownload ?: return
        playerJob?.cancel()
        setPlayer(id) { it.copy(step = PlayerFlow.Step.Warn) }
        if (p.release == null) playerJob = viewModelScope.launch {
            val release = latestPlayer(id, download) ?: return@launch
            setPlayer(id) { it.copy(release = release) }
        }
    }

    /**
     * Download anyway, or Download and install where there's no Play Store: downloads [PLAYER], which must be
     * VideoLAN's, installs it over adb like any sideload, then opens the file in it. Nothing reaches the TV unless
     * the check passes.
     */
    fun playerDownload() {
        val id = _state.value.selectedId ?: return
        val p = _state.value.device.player ?: return
        val download = playerDownload ?: return
        if (p.step != PlayerFlow.Step.Ask && p.step != PlayerFlow.Step.Warn) return
        playerJob?.cancel()
        setPlayer(id) { it.copy(step = PlayerFlow.Step.Downloading, progress = null) }
        playerJob = viewModelScope.launch {
            val release = p.release ?: latestPlayer(id, download) ?: return@launch
            setPlayer(id) { it.copy(release = release) }
            val app = try {
                download.fetchPlayer(release) { pr -> setPlayer(id) { it.copy(progress = pr) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: WrongApk) {
                return@launch playerFailed(id, Copy.wrongApk(PLAYER.name))
            } catch (_: Exception) {
                return@launch playerFailed(id, Copy.noDownload(PLAYER.name))
            }
            setPlayer(id) { it.copy(step = PlayerFlow.Step.Installing, progress = null) }
            val result = try {
                source.install(id, app.files, app.info, allowDowngrade = false) {}
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch playerFailed(id, Copy.SIDELOAD_LOST)
            }
            when (result) {
                InstallResult.Done -> playerInstalled(id, p)
                is InstallResult.Refused -> playerFailed(id, Copy.installRefused(result.reason, PLAYER.name))
            }
        }
    }

    /** VideoLAN's latest build for the TV's CPU; null, with the prompt closed and the snackbar saying so, when it can't be read. */
    private suspend fun latestPlayer(id: String, download: PlayerDownload): PlayerRelease? = try {
        download.latestPlayer(source.abis(id))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        playerFailed(id, Copy.noDownload(PLAYER.name))
        null
    }

    /** [PLAYER] is on the TV: the dialog closes and [p]'s file opens in it. */
    private suspend fun playerInstalled(id: String, p: PlayerFlow) {
        updateDevice(id) { it.copy(player = null) }
        openIn(id, p.folder, p.file, p.mime, PLAYER.pkg)
    }

    private fun playerFailed(id: String, why: UiText) {
        updateDevice(id) { it.copy(player = null) }
        _notice.value = why
    }

    /** Cancel, or a tap outside the prompt. Not while installing: the dialog has no button then. */
    fun closePlayer() {
        val id = _state.value.selectedId ?: return
        if (_state.value.device.player?.step == PlayerFlow.Step.Installing) return
        playerJob?.cancel()
        updateDevice(id) { it.copy(player = null) }
    }

    fun folder(folder: TvFolder) {
        _state.update { it.copy(device = it.device.copy(files = FilesUi(folder))) }
        viewModelScope.launch { loadFiles() }
    }

    private suspend fun loadFiles() {
        val id = _state.value.selectedId ?: return
        val folder = _state.value.device.files.folder
        val ui = try {
            FilesUi(folder, source.files(id, folder))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            FilesUi(folder, emptyList(), Copy.FILES_LOST)
        }
        _state.update { s -> if (s.device.files.folder == folder) s.copy(device = s.device.copy(files = ui)) else s }
    }

    /** Copies a phone file into the folder on show. Never overwrites: a taken name gets " (1)". */
    fun push(uri: Uri) {
        val id = _state.value.selectedId ?: return
        val storage = storage ?: return
        val folder = _state.value.device.files.folder
        transferJobs[id] = viewModelScope.launch {
            val file = try {
                storage.open(uri)
            } catch (_: Exception) {
                _notice.value = Copy.CANT_READ
                return@launch
            }
            setTransfer(id, TransferUi(file.name, toTv = true, folder = folder))
            try {
                val saved = file.source.use { src ->
                    source.push(id, folder, file.name, file.size, src) { p -> updateTransfer(id) { it.copy(progress = p) } }
                }
                // Close the dialog before the reload: a Cancel tapped now would report a sent file as cancelled.
                setTransfer(id, null)
                _notice.value = Copy.sent(file.name, saved, folder)
                loadFiles()
            } catch (e: CancellationException) {
                _notice.value = Copy.CANCELLED_SEND
                throw e
            } catch (_: Exception) {
                _notice.value = if (source.onLan()) Copy.sendFailed(file.name) else Copy.sendFailedOffWifi(file.name)
            } finally {
                setTransfer(id, null)
            }
        }
    }

    /** The file whose "save as" picker is open. Kept here so it survives the activity being recreated behind the picker. */
    private var saving: TvFile? = null

    fun saving(file: TvFile) {
        saving = file
    }

    /** The picker's answer: copies the file there, or does nothing if the user backed out. */
    fun saveTo(uri: Uri?) {
        val file = saving ?: return
        saving = null
        if (uri != null) pull(file, uri)
    }

    /** A cancelled or failed copy removes the partial file. */
    private fun pull(file: TvFile, uri: Uri) {
        val id = _state.value.selectedId ?: return
        val storage = storage ?: return
        val folder = _state.value.device.files.folder
        setTransfer(id, TransferUi(file.name, toTv = false, folder = folder, progress = Progress(0, file.size)))
        transferJobs[id] = viewModelScope.launch {
            try {
                storage.create(uri).use { sink ->
                    source.pull(id, folder, file, sink) { p -> updateTransfer(id) { it.copy(progress = p) } }
                }
                _notice.value = Copy.saved(file.name)
            } catch (e: CancellationException) {
                storage.delete(uri)
                _notice.value = Copy.CANCELLED_SAVE
                throw e
            } catch (_: Exception) {
                storage.delete(uri)
                _notice.value = Copy.saveFailed(file.name)
            } finally {
                setTransfer(id, null)
            }
        }
    }

    /** Delete on TV, after its confirm. The row goes when it worked; otherwise the failed dialog shows what the TV said. */
    fun deleteFile(file: TvFile) {
        val id = _state.value.selectedId ?: return
        val folder = _state.value.device.files.folder
        viewModelScope.launch {
            try {
                source.deleteFile(id, folder, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failed = if (e is UiTextException) DeleteFailed(file.name, null, e.text) else DeleteFailed(file.name, e.message)
                updateFiles(folder) { it.copy(deleteFailed = failed) }
                return@launch
            }
            updateFiles(folder) { ui -> ui.copy(list = ui.list?.filterNot { it.name == file.name }) }
            _notice.value = Copy.deleted(file.name)
        }
    }

    /** OK, or Report a problem, on the failed delete. */
    fun closeDeleteFailed() = updateFiles(_state.value.device.files.folder) { it.copy(deleteFailed = null) }

    /** Only while [folder] is still the one on show: another folder's list has nothing to change. */
    private fun updateFiles(folder: TvFolder, f: (FilesUi) -> FilesUi) =
        _state.update { s -> if (s.device.files.folder == folder) s.copy(device = s.device.copy(files = f(s.device.files))) else s }

    /** Only the dialog's Cancel button calls this. */
    fun cancelTransfer() {
        transferJobs[_state.value.selectedId]?.cancel()
    }

    private fun setSideload(ui: SideloadUi?) = _state.update { it.copy(device = it.device.copy(sideload = ui)) }

    private fun updateSideload(f: (SideloadUi) -> SideloadUi) =
        _state.update { s -> s.device.sideload?.let { s.copy(device = s.device.copy(sideload = f(it))) } ?: s }

    private fun setTransfer(id: String, ui: TransferUi?) {
        if (ui == null) transfers -= id else transfers[id] = ui
        updateDevice(id) { it.copy(transfer = ui) }
    }

    private fun updateTransfer(id: String, f: (TransferUi) -> TransferUi) {
        val ui = transfers[id]?.let(f) ?: return
        setTransfer(id, ui)
    }

    fun doneShown() {
        _done.value = null
    }

    fun noticeShown() {
        _notice.value = null
    }

    /** Puts the selected TV back as it was before Tellyscope's first change. */
    fun restoreAll() {
        val id = _state.value.selectedId ?: return
        _state.update { it.copy(device = it.device.copy(busy = RESTORING)) }
        viewModelScope.launch {
            // What didn't go back gets a dialog that names each one; the rest is a snackbar.
            val r = try {
                source.restoreAll(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notice.value = UiText.Capitalized(e.why(R.string.vm_didnt_work))
                null
            }
            when {
                r == null -> Unit
                r.failed.isNotEmpty() -> updateDevice(id) { it.copy(restored = r) }
                r.done == 0 -> _notice.value = UiText(R.string.vm_nothing_to_put_back)
                else -> _notice.value = UiText.plural(R.plurals.vm_put_back, r.done)
            }
            val apps = runCatching { source.apps(id) }.getOrNull()
            val tweaks = runCatching { source.tweaks(id) }.getOrNull()
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(apps = apps ?: it.apps, tweaks = tweaks ?: it.tweaks, busy = null, history = history, restorable = restorable) }
        }
    }

    private suspend fun loadLists(id: String, apps: suspend () -> List<AppInfo>) = showLists(id, source.suggestions(id, apps))

    private fun showLists(id: String, lists: Suggestions) {
        // Once the list is known its keep entries show as protected, without reading the TV again.
        val keep = (lists as? Suggestions.Ready)?.list?.keep.orEmpty()
        _state.update { s ->
            if (s.selectedId != id) s
            else s.copy(device = s.device.copy(lists = lists, apps = s.device.apps.map { it.copy(listKeep = it.packageName in keep) }))
        }
        saveLast(id)
    }

    /** Saves [id]'s apps and lists as its page shows them, for the next launch; nothing before its apps are read. */
    private fun saveLast(id: String) {
        viewModelScope.launch {
            lastSaving.withLock {
                val d = _state.value.takeIf { it.selectedId == id }?.device?.takeIf { it.apps.isNotEmpty() } ?: return@withLock
                runCatching { source.saveLastState(id, d.apps, d.lists) }
            }
        }
    }

    /** The app list on screen, or a fresh read when there's none yet. */
    private suspend fun shownApps(id: String): List<AppInfo> =
        _state.value.takeIf { it.selectedId == id }?.device?.apps?.ifEmpty { null } ?: source.apps(id)

    /**
     * Another device's "Allow debugging?" prompt, checked every few seconds while the TV's page
     * is open. A failed check just waits for the next one.
     */
    private suspend fun watchRequests(id: String) {
        while (true) {
            readRequest(id)
            delay(5_000)
        }
    }

    private suspend fun readRequest(id: String) {
        val request = try {
            source.connectionRequest(id).also {
                // A prompt under Amazon's alert has no fingerprint to hide it by: Close hides it until the alert is gone.
                if (it == null && dismissedRequest == "") dismissedRequest = null
            }?.takeIf { it.fingerprint != dismissedRequest }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        updateDevice(id) { if (it.busy == ANSWERING) it else it.copy(request = request) }
    }

    /**
     * Press OK on the TV, on a prompt under Fire OS's remote alert: one Back, sent only while the alert has focus.
     * Then a fresh read, so the prompt itself, with its fingerprint, takes over without waiting for the next check.
     */
    fun closeAlert() {
        val id = _state.value.selectedId ?: return
        if (_state.value.device.request?.behindAlert != true) return
        updateDevice(id) { it.copy(busy = ANSWERING) }
        viewModelScope.launch {
            try {
                source.closeAlert(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            delay(ALERT_CLOSING_MS)
            updateDevice(id) { it.copy(busy = null) }
            readRequest(id)
        }
    }

    fun dismissRequest() {
        val id = _state.value.selectedId ?: return
        dismissedRequest = _state.value.device.request?.fingerprint
        updateDevice(id) { it.copy(request = null) }
    }

    /** The user's answer to [DeviceUi.request]; nothing is ever answered without it. */
    fun answerRequest(allow: Boolean, always: Boolean) {
        val id = _state.value.selectedId ?: return
        val request = _state.value.device.request ?: return
        updateDevice(id) { it.copy(busy = ANSWERING) }
        viewModelScope.launch {
            val ok = try {
                source.answerRequest(id, request, allow, always)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            _notice.value = when {
                !ok -> Copy.REQUEST_GONE
                allow -> Copy.REQUEST_ALLOWED
                else -> Copy.REQUEST_DENIED
            }
            updateDevice(id) { it.copy(busy = null, request = null) }
            // An allowed device joins who has access now, not at the next 10 s read.
            if (ok) readAccess(id)
        }
    }

    /**
     * Who has access every 10 s while the TV's page is open. What's plugged in only when it opens
     * and every 2 minutes after: that read is five `dumpsys` calls, too heavy for every tick.
     * A failed read keeps the last answer; a removal in progress does its own reads. While Advanced
     * is open its network goes first in the same tick, so access reuses the TCP tables it read.
     */
    private suspend fun watchAccess(id: String) {
        var tick = 0
        while (true) {
            if (advancedOpen) readNetwork(id)
            if (_state.value.device.removal == null) readAccess(id)
            if (tick++ % 12 == 0) {
                val found = try { source.peripherals(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                found?.let { p -> updateDevice(id) { it.copy(peripherals = p) } }
            }
            delay(10_000)
        }
    }

    /** A failed read keeps the last answer. */
    private suspend fun readNetwork(id: String) {
        val net = try { source.network(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        updateDevice(id) { it.copy(network = net) }
    }

    private suspend fun readAccess(id: String): TvAccess? {
        val access = try { source.access(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        access?.let { a -> updateDevice(id) { it.copy(access = a) } }
        return access
    }

    /** "It's mine": that address stops raising the warning on this TV. */
    fun markMine(address: String) {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            source.markMine(id, address)
            readAccess(id)
        }
    }

    /** "It's mine" on a new allowed computer: it stops showing as new on this TV. */
    fun markKeyMine(fingerprint: String) {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            source.markKeyMine(id, fingerprint)
            readAccess(id)
        }
    }

    /** Answer on a waiting connection: the TV's prompt again, even after it was dismissed. */
    fun showRequest() {
        val id = _state.value.selectedId ?: return
        dismissedRequest = null
        viewModelScope.launch { readRequest(id) }
    }

    private fun setRemoval(id: String, removal: Removal?) = updateDevice(id) { it.copy(removal = removal) }

    /** "Remove all other access…": asks first. */
    fun askRemoveAccess() {
        val id = _state.value.selectedId ?: return
        setRemoval(id, Removal(Removal.Step.Confirm))
    }

    /** Cancel, Stop waiting or Done: the flow closes. Keys already cleared stay cleared. */
    fun closeRemoval() {
        removalJob?.cancel()
        val id = _state.value.selectedId ?: return
        setRemoval(id, null)
        viewModelScope.launch { readAccess(id) }
    }

    /** Clears every key on the TV, or opens the manual guide when the TV won't take the call. */
    fun removeAccess() {
        val id = _state.value.selectedId ?: return
        removalJob?.cancel()
        removalJob = viewModelScope.launch {
            setRemoval(id, Removal(Removal.Step.Revoking))
            val ok = try { source.revokeAll(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            if (ok) relink(id) else setRemoval(id, Removal(Removal.Step.Manual))
        }
    }

    /** The manual guide's first step: Developer options open on the TV. */
    fun openDeveloperOptions() {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            val ok = try { source.openDeveloperOptions(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            if (!ok) _notice.value = Copy.DEV_OPTIONS_FAILED
        }
    }

    /** The user revoked on the TV by hand: reconnect and allow this phone, as after the call. */
    fun revokedByHand() {
        val id = _state.value.selectedId ?: return
        removalJob?.cancel()
        removalJob = viewModelScope.launch { relink(id) }
    }

    /** The TV refused this phone: show its prompt again. */
    fun askTvAgain() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { it.copy(removal = it.removal?.copy(refused = false)) }
        viewModelScope.launch { source.reconnect(id) }
    }

    /**
     * Reconnects so the TV asks to allow this phone, then checks on the new link. The link shows
     * online all through the reconnect, so only a read that works says the TV allowed this phone.
     */
    private suspend fun relink(id: String) {
        setRemoval(id, Removal(Removal.Step.Allow, fingerprint = source.phoneFingerprint()))
        source.reconnect(id)
        while (true) {
            val st = source.known().firstOrNull { it.id == id }?.state
            if (st == DeviceState.NotAllowed) updateDevice(id) { it.copy(removal = it.removal?.copy(refused = true)) }
            if (st == DeviceState.Online) readAccess(id)?.let { setRemoval(id, outcome(it)); return }
            delay(1_000)
        }
    }

    /** "Try again" after a computer was allowed again: clear again, no need to ask twice. */
    fun retryRemoval() = removeAccess()

    /** "Check again" after a connection was left open: reads the TV again, clears nothing. */
    fun checkAgain() {
        val id = _state.value.selectedId ?: return
        removalJob?.cancel()
        removalJob = viewModelScope.launch {
            setRemoval(id, Removal(Removal.Step.Checking))
            setRemoval(id, outcome(readAccess(id)))
        }
    }

    /**
     * "Restart the TV" after a connection was left open: a restart ends every connection.
     * Waits for the TV to come back, as the Remote does, then checks again. A refused restart
     * leaves the screen as it was, and the snackbar says why.
     */
    fun restartToRemove() {
        val id = _state.value.selectedId ?: return
        val before = _state.value.device.removal
        removalJob?.cancel()
        removalJob = viewModelScope.launch {
            setRemoval(id, Removal(Removal.Step.Restarting))
            if (!restart(id)) {
                setRemoval(id, before)
                return@launch
            }
            while (id in _state.value.restarting) delay(1_000)
            setRemoval(id, Removal(Removal.Step.Checking))
            setRemoval(id, outcome(readAccess(id)))
        }
    }

    /**
     * "Pick your TV": remember the choice for this TV and show its list. A list that doesn't load
     * isn't kept: the TV goes back to the one it had, and the snackbar names both, or only the
     * new one when it had none.
     */
    fun pickList(listId: String) {
        val id = _state.value.selectedId ?: return
        val before = _state.value.device.lists
        _state.update { it.copy(device = it.device.copy(lists = null)) }
        listsJob?.cancel()
        listsJob = viewModelScope.launch {
            val was = source.pickList(id, listId)
            val got = source.suggestions(id) { shownApps(id) }
            if (got !is Suggestions.Unavailable) return@launch showLists(id, got)
            source.pickList(id, was)
            val all = when (before) {
                is Suggestions.Ready -> before.devices
                is Suggestions.NoList -> before.devices
                is Suggestions.Unavailable -> before.devices
                null -> emptyList()
            } + got.devices
            val name = all.firstOrNull { it.id == listId }?.name ?: listId
            _notice.value =
                if (before is Suggestions.Ready) UiText(R.string.vm_list_not_loaded, name, before.list.name)
                else UiText(R.string.vm_pick_not_loaded, name)
            loadLists(id) { shownApps(id) }
        }
    }

    /** OK on Restore everything's result. */
    fun restoredShown() {
        _state.update { it.copy(device = it.device.copy(restored = null)) }
    }

    /** "Try again" on a list that didn't load. */
    fun retryLists() {
        val id = _state.value.selectedId ?: return
        _state.update { it.copy(device = it.device.copy(lists = null)) }
        listsJob?.cancel()
        listsJob = viewModelScope.launch { loadLists(id) { shownApps(id) } }
    }

    /**
     * Debloat's Refresh: the lists fetched again and this TV's matched afresh. The list on screen
     * stays until the new one lands; a failed fetch leaves it as it was. Runs in the caller's scope,
     * so the screen that asked shows how it went.
     */
    suspend fun refreshLists(): ListsRefresh? {
        val id = _state.value.selectedId ?: return null
        if (_state.value.device.listsRefreshing) return null
        val before = _state.value.device.lists
        updateDevice(id) { it.copy(listsRefreshing = true) }
        try {
            if (!source.reloadLists()) return ListsRefresh.Failed
            listsJob?.cancel()
            val fresh = source.suggestions(id) { shownApps(id) }
            if (_state.value.selectedId != id) return null
            showLists(id, fresh)
            return if (sameList(before, fresh)) ListsRefresh.Same else ListsRefresh.Changed
        } finally {
            updateDevice(id) { it.copy(listsRefreshing = false) }
        }
    }

    /** Whether a refresh changed nothing the Debloat screen shows: the same groups, or no list either time. */
    private fun sameList(a: Suggestions?, b: Suggestions): Boolean = when {
        a is Suggestions.Ready && b is Suggestions.Ready -> a.list.id == b.list.id && a.groups == b.groups
        a is Suggestions.NoList && b is Suggestions.NoList -> true
        else -> false
    }

    /**
     * Reads the debloat lists from [url] from now on, or from tellyscope-devices with null, then
     * reloads this TV's list. A refused source changes nothing and says why.
     */
    fun setListSource(url: String?) {
        sourceJob?.cancel()
        _state.update { it.copy(sourceCheck = SourceCheck.Checking) }
        sourceJob = viewModelScope.launch {
            try {
                source.setListSource(url)
            } catch (e: CancellationException) {
                // A Cancel that landed while the source was being saved is too late: it's saved, so the screen catches up.
                withContext(NonCancellable) { if (source.listSource() != _state.value.listSource) sourceTaken(close = false) }
                throw e
            } catch (e: Exception) {
                // The dialog stays open with the address, and says why under it.
                _state.update { it.copy(sourceCheck = SourceCheck.Refused(UiText.Capitalized(e.why(R.string.vm_didnt_work)))) }
                return@launch
            }
            // Taken: a Cancel now is too late to undo it, so the screen catches up regardless.
            withContext(NonCancellable) { sourceTaken(close = true) }
        }
    }

    /** Shows the source the lists now come from and reloads this TV's list; [close] ends the check too. */
    private suspend fun sourceTaken(close: Boolean) {
        val now = source.listSource()
        // Every TV's list came from the old source.
        lastLists.clear()
        val id = _state.value.selectedId
        _state.update { it.copy(sourceCheck = if (close) null else it.sourceCheck, listSource = now, device = it.device.copy(lists = null)) }
        _notice.value = Copy.listSource(now)
        listsJob?.cancel()
        if (id != null) listsJob = viewModelScope.launch { loadLists(id) { shownApps(id) } }
    }

    /** Cancel in the own-lists dialog: stops a check that's still running. */
    fun cancelListSource() {
        sourceJob?.cancel()
        _state.update { it.copy(sourceCheck = null) }
    }

    /**
     * Each time the app comes to the front: offers a newer release if the interval since the last
     * check has passed. One check at a time; an offer on screen stays until it is answered.
     */
    fun checkForUpdate() {
        val u = updates ?: return
        if (updateJob?.isActive == true || _state.value.update != null) return
        updateJob = viewModelScope.launch(Dispatchers.IO) {
            // Null on any failure: no offer looks the same as no newer release.
            u.check()?.let { found -> _state.update { it.copy(update = found, available = found) } }
        }
    }

    /** "Download APK", "Check release" or "Cancel": the offer goes away until the next check. */
    fun updateLater() {
        _state.update { it.copy(update = null) }
    }

    /** What's new's Update card: the update check's offer again. */
    fun reopenUpdate() {
        _state.update { it.copy(update = it.available) }
    }

    /** What's new is open and an update is known: read the versions in between from GitHub. */
    fun loadNewer() {
        val u = updates ?: return
        if (_state.value.available == null) return
        viewModelScope.launch(Dispatchers.IO) {
            val newer = u.newer()
            _state.update { it.copy(newer = newer) }
        }
    }

    /** Folds or opens [tab]'s System section, and keeps it that way across restarts. */
    fun foldSystem(tab: AppsTab, folded: Boolean) {
        _state.update { it.copy(foldedSystem = if (folded) it.foldedSystem + tab else it.foldedSystem - tab) }
        viewModelScope.launch(Dispatchers.IO) { folds?.set(tab.name, folded) }
    }

    fun setCheckUpdates(on: Boolean) {
        val u = updates ?: return
        _state.update { it.copy(checkUpdates = on) }
        viewModelScope.launch(Dispatchers.IO) { u.enabled = on }
    }

    fun setKeyHaptics(on: Boolean) {
        _state.update { it.copy(keyHaptics = on) }
        viewModelScope.launch(Dispatchers.IO) { keyHaptics?.on = on }
    }

    /** Keep the TVs connected after the app is left; MainActivity runs or stops the service that holds them. */
    fun setKeepConnected(on: Boolean) {
        _state.update { it.copy(keepConnected = on) }
        viewModelScope.launch(Dispatchers.IO) { keyHaptics?.keepConnected = on }
    }

    /** What the Remote shows in the D-pad's place, kept for this phone. */
    fun setPad(pad: RemotePad) {
        val was = _state.value.pad
        if (pad == RemotePad.CONTROLLER && was != RemotePad.CONTROLLER) padBeforeController = was
        _state.update { it.copy(pad = pad) }
        viewModelScope.launch(Dispatchers.IO) { keyHaptics?.pad = pad }
    }

    /** The controller's ✕: back to the pad the Remote had before it, or the D-pad when the app opened on the controller. */
    fun closeController() = setPad(padBeforeController)

    /**
     * Disables the ticked suggestions one by one, each recorded in History with its own undo; Debloat shows how far.
     * [hide] are the unticked ones the user asked not to see again, saved first so the list read after the run leaves them out.
     */
    fun disableSuggested(apps: List<ResetApp>, hide: List<String> = emptyList()) {
        val id = _state.value.selectedId ?: return
        // One run at a time on a TV, as with Reset: a second tap or a Debloat over a Reset does nothing.
        if (_state.value.device.busy != null) return
        _state.update { it.copy(device = it.device.copy(busy = DISABLING, debloat = DebloatRun(apps))) }
        viewModelScope.launch {
            // The TV is read for its key: one that dropped still runs, and says so per app below.
            if (hide.isNotEmpty()) try {
                source.hideSuggested(id, hide, hide = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
            // One change for the whole list: the TV's stats are read again once, after the last app.
            source.batch(id) {
                for (app in apps) {
                    // Stop lets the app being turned off finish, then starts no other.
                    if (stopping(id) { it.debloat?.stopping == true }) break
                    val why = try {
                        source.act(id, Action.Disable, app.packageName)
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // The TV refused this one or dropped; its row says why.
                        e.why(R.string.vm_tv_refused)
                    }
                    updateDevice(id) { d ->
                        d.copy(debloat = d.debloat?.let { r -> r.copy(at = r.at + 1, failed = if (why == null) r.failed else r.failed + (app.packageName to why)) })
                    }
                }
            }
            val read = runCatching { source.apps(id) }.getOrNull()
            val (history, restorable) = historyOf(id)
            updateDevice(id) { it.copy(apps = read ?: it.apps, busy = null, history = history, restorable = restorable, debloat = it.debloat?.copy(ran = true)) }
            loadLists(id) { read ?: source.apps(id) }
        }
    }

    /** Suggest again on an app in Debloat's "Not suggested": back on the list, unticked. */
    fun suggestAgain(pkg: String) {
        val id = _state.value.selectedId ?: return
        listsJob?.cancel()
        listsJob = viewModelScope.launch {
            try {
                source.hideSuggested(id, listOf(pkg), hide = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _notice.value = UiText.Capitalized(e.why(R.string.vm_didnt_work))
                return@launch
            }
            loadLists(id) { shownApps(id) }
        }
    }

    /** Try again on Debloat's result: just the apps the TV refused, and the ones Stop left. */
    fun retryDebloat() {
        val run = _state.value.device.debloat ?: return
        if (_state.value.device.busy != null) return
        disableSuggested(run.apps.filter { it.packageName in run.failed } + run.left)
    }

    /** Stop on Debloat's run: the app being turned off finishes, and the result shows what's left. */
    fun stopDebloat() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { if (it.busy == DISABLING) it.copy(debloat = it.debloat?.copy(stopping = true)) else it }
    }

    /** Whether [id], still the TV on screen, has had Stop tapped on the run that [stopped] reads. */
    private fun stopping(id: String, stopped: (DeviceUi) -> Boolean) =
        _state.value.let { it.selectedId == id && stopped(it.device) }

    /** Debloat closed: a finished run is forgotten, one still going shows again when it reopens. */
    fun closeDebloat() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { if (it.busy == DISABLING) it else it.copy(debloat = null) }
    }

    /**
     * Sends one key and waits for the TV to take it; false when it didn't. The remote screen holds
     * a D-pad key by calling this in a loop, which stops at the first false, so a lost TV shows once.
     */
    suspend fun press(key: RemoteKey): Boolean = send(key, held = false)

    /**
     * Play/Pause, Next or Previous for [packageName]'s card when it plays behind the app in front, which
     * would take the key: straight to its player where the TV lets the helper, else [press] the key.
     */
    suspend fun pressFor(packageName: String, key: RemoteKey): Boolean {
        val id = _state.value.selectedId ?: return false
        val sent = try {
            source.control(id, packageName, key)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!sent) return press(key)
        playingPoke.trySend(true)
        return true
    }

    /** [press] again for a key still held down; a held volume key moves further than a tap. */
    suspend fun repeat(key: RemoteKey): Boolean = send(key, held = true)

    private suspend fun send(key: RemoteKey, held: Boolean): Boolean {
        val id = _state.value.selectedId ?: return false
        val volume = key == RemoteKey.VOLUME_UP || key == RemoteKey.VOLUME_DOWN
        if (volume && !volumeWaiting.compareAndSet(false, true)) return true
        // Cleared once this tap has the lock, or here if it never gets it (the Remote closed while
        // it waited), so a cancelled tap can't silence the volume keys.
        var waiting = volume
        try {
            return keys.withLock {
                if (volume) { volumeWaiting.set(false); waiting = false }
                try {
                    // With the picture off, any key wakes it, the way a TV's own remote does, and does nothing else.
                    if (id in _state.value.screenOff) return@withLock wake(id)
                    if (key == RemoteKey.DEL) {
                        // Nothing typed from here to delete: the key does nothing, and a hold stops.
                        val left = typed[id] ?: 0
                        if (left == 0) return@withLock false
                        return@withLock (if (held) source.repeat(id, key) else source.press(id, key))
                            .also { if (it) typed[id] = left - 1 else _notice.value = Copy.KEY_REFUSED }
                    }
                    typed.remove(id)
                    (if (held) source.repeat(id, key) else source.press(id, key)).also {
                        if (!it) _notice.value = Copy.KEY_REFUSED
                        else if (key in MEDIA_KEYS) playingPoke.trySend(true)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _notice.value = Copy.REMOTE_LOST
                    false
                }
            }
        } finally {
            if (waiting) volumeWaiting.set(false)
        }
    }

    /** Turns the TV's picture off, or back on. The TV stays connected either way. */
    fun setScreenOff(off: Boolean) {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            keys.withLock {
                try {
                    if (!off) wake(id)
                    else if (source.screen(id, on = false)) _state.update { it.copy(screenOff = it.screenOff + id) }
                    else _notice.value = Copy.SCREEN_OFF_REFUSED
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _notice.value = Copy.REMOTE_LOST
                }
            }
        }
    }

    /**
     * Reads whether the selected TV's volume is fixed over HDMI, for the Remote. Read each time it
     * opens or the TV comes back, as the box's output changes with the TV it's plugged into.
     */
    fun checkVolume() {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            val fixed = try {
                source.volumeFixed(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            _state.update { it.copy(volumeFixed = if (fixed) it.volumeFixed + id else it.volumeFixed - id) }
        }
    }

    /**
     * While [open], reads what the selected TV plays into [UiState.nowPlaying] every [PLAYING_EVERY_MS],
     * and soon after a media key, so the Remote's player card follows it. False stops reading and forgets it.
     */
    fun watchPlaying(open: Boolean) {
        playingWanted = open
        // Dropped on the way out, so the next Remote doesn't open on a card that has since gone stale.
        if (!open) { playingJob?.cancel(); playingJob = null; _state.update { it.copy(nowPlaying = emptyMap(), playerExtras = emptyMap(), behindExtras = emptyMap()) }; return }
        if (!paused) readPlaying()
    }

    private fun readPlaying() {
        playingJob?.cancel()
        val id = _state.value.selectedId ?: return
        playingJob = viewModelScope.launch {
            var extras: Job? = null
            var behindExtras: Job? = null
            var seenAt = 0L
            var quickUntil = 0L
            // The TV says when what it plays changes, where it can, so the card follows it at once.
            launch { source.playingChanges(id).catch { }.collect { playingPoke.trySend(false) } }
            while (true) {
                try {
                    val known = RemoteButtons.streamingApps(_state.value.device.apps, SharedLists.state.value.streaming).mapTo(HashSet()) { it.packageName }
                    val now = source.nowPlaying(id, known)
                    // Skipping a track, the app has no session for a moment, or, in front, reads as open with
                    // nothing to play (YouTube): either keeps the last track on the card for a while.
                    val last = _state.value.nowPlaying[id]
                    val gap = now == null || now.idle && last != null && !last.idle && last.packageName == now.packageName
                    if (!gap) seenAt = System.currentTimeMillis()
                    if (!gap || System.currentTimeMillis() - seenAt >= PLAYING_GAP_MS) {
                        _state.update { it.copy(nowPlaying = if (now != null) it.nowPlaying + (id to now) else it.nowPlaying - id) }
                    }
                    // In their own job: the art's push and VM start take seconds, and Play/Pause doesn't wait on them.
                    if (now != null && !gap && extras?.isActive != true) extras = launch { readExtras(id, now) }
                    val behind = now?.behind
                    if (behind != null && behindExtras?.isActive != true) behindExtras = launch { readExtras(id, behind, behind = true) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A failed read keeps the last answer, as checkVolume does, so one hiccup doesn't hide the strip.
                }
                // A media key asks again once the app has had a moment to change its state, then keeps asking
                // often for a while, so the next track's title shows as soon as the app has it.
                val every = if (System.currentTimeMillis() < quickUntil) PLAYING_QUICK_MS else PLAYING_EVERY_MS
                if (withTimeoutOrNull(every) { playingPoke.receive() } == true) {
                    quickUntil = System.currentTimeMillis() + PLAYING_GAP_MS
                    delay(400)
                }
            }
        }
    }

    /**
     * The art and search for [now], when the player doesn't have them yet: the art again for each new
     * title, up to [ART_READS] times while it has none, and the search once per app. It runs beside
     * the poll, so a slow read only delays the art; a failed one is tried again on the next poll.
     * [behind]: for the app playing behind the one in front, kept in [UiState.behindExtras].
     */
    private suspend fun readExtras(id: String, now: NowPlaying, behind: Boolean = false) {
        val had = (if (behind) _state.value.behindExtras else _state.value.playerExtras)[id]
        val same = had?.takeIf { it.packageName == now.packageName && it.title == now.title }
        if (same != null && (same.art != null || same.artReads >= ART_READS)) return
        try {
            val searchable = if (had?.packageName == now.packageName) had.searchable else source.searchable(id, now.packageName)
            // An app with nothing to play has no art, and its first title reads it afresh.
            val art = if (now.idle) null else source.playingArt(id, now.packageName)
            val reads = (same?.artReads ?: 0) + if (now.idle) 0 else 1
            val extras = PlayerExtras(now.packageName, now.title, art, searchable, reads)
            _state.update { if (behind) it.copy(behindExtras = it.behindExtras + (id to extras)) else it.copy(playerExtras = it.playerExtras + (id to extras)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The player keeps what it had; the next poll asks again.
        }
    }

    /** Asks once whether the selected TV allows a virtual mouse and gamepad, for the Remote's Pointer and stick. */
    fun checkUhid() {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            val allowed = try {
                source.uhid(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            _state.update { it.copy(uhid = it.uhid + (id to allowed)) }
        }
    }

    /**
     * Adds the virtual mouse or gamepad to the selected TV, or takes it away with null, as Pointer or
     * the controller opens and closes. Not cancelled with the screen, so the pointer always goes away.
     */
    fun hid(device: HidDevice?) {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch { remoteCall { source.hid(id, device) } }
    }

    /** Moves the TV's pointer; false when the TV didn't take it. */
    suspend fun mouse(dx: Int, dy: Int, buttons: Int, wheel: Int): Boolean {
        val id = _state.value.selectedId ?: return false
        return remoteCall { source.mouse(id, dx, dy, buttons, wheel) }
    }

    suspend fun gamepad(pad: GamepadReport): Boolean {
        val id = _state.value.selectedId ?: return false
        return remoteCall { source.gamepad(id, pad) }
    }

    suspend fun gamepadKey(code: Int, down: Boolean): Boolean {
        val id = _state.value.selectedId ?: return false
        return remoteCall { source.gamepadKey(id, code, down) }
    }

    /** A pointer or controller call: a lost TV shows as one notice, as a key does, and answers false. */
    private suspend fun remoteCall(call: suspend () -> Boolean): Boolean = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        _notice.value = Copy.REMOTE_LOST
        false
    }

    /** Under [keys]. True once the picture is back on. Throws when the TV is gone. */
    private suspend fun wake(id: String): Boolean {
        val ok = source.screen(id, on = true)
        if (ok) _state.update { it.copy(screenOff = it.screenOff - id) } else _notice.value = Copy.SCREEN_ON_REFUSED
        return ok
    }

    fun debloatGateOff() {
        _state.update { it.copy(debloatGate = false) }
        viewModelScope.launch(Dispatchers.IO) { gates?.set(DEBLOAT_GATE, true) }
    }

    /** Opens Reset TV and reads what it would change. */
    fun openReset() {
        val id = _state.value.selectedId ?: return
        // Back during a run only closed the screen; opening it again shows that run.
        if (_state.value.device.busy == RESETTING && _state.value.device.reset != null) return
        updateDevice(id) { it.copy(reset = ResetUi()) }
        viewModelScope.launch {
            val ui = try {
                ResetUi(plan = source.resetPlan(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ResetUi(error = UiText.Capitalized(e.why(R.string.vm_tv_didnt_answer)))
            }
            updateDevice(id) { d -> d.copy(reset = d.reset?.let { ui }) }
        }
    }

    /** Reset TV on the selected TV: all of what it found, or with [retry] just the steps that failed. */
    fun runReset(retry: Boolean = false) {
        val id = _state.value.selectedId ?: return
        val ui = _state.value.device.reset ?: return
        val plan = ui.plan ?: return
        if (_state.value.device.busy != null) return
        // Finish the reset after a Stop runs what was left too, in the plan's order.
        val left = ui.left ?: ResetPlan()
        val todo = if (!retry) plan else ResetPlan(
            turnOn = ui.failed.filter { it.part == ResetPart.TurnOn }.mapNotNull { it.app } + left.turnOn,
            bringBack = ui.failed.filter { it.part == ResetPart.BringBack }.mapNotNull { it.app } + left.bringBack,
            // A Home failure with an app is its service, still on: Try again does just that.
            home = plan.home?.takeIf { ui.failed.any { it.part == ResetPart.Home } || left.home != null },
            dns = plan.dns?.takeIf { ui.failed.any { it.part == ResetPart.Dns } || left.dns != null },
            animations = plan.animations?.takeIf { ui.failed.any { it.part == ResetPart.Animations } || left.animations != null },
        )
        updateDevice(id) { it.copy(busy = RESETTING, reset = ui.copy(running = todo, progress = null, failed = emptyList(), stopping = false, left = null)) }
        viewModelScope.launch {
            val stop = { stopping(id) { it.reset?.stopping == true } }
            var gone = false
            val (entry, failed) = try {
                source.reset(id, todo, ui.entry, stop) { p -> updateDevice(id) { d -> d.copy(reset = d.reset?.copy(progress = p)) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The TV went away before any step could say: every step it was to run failed.
                gone = true
                val why = e.why(R.string.vm_tv_didnt_answer_reason)
                ui.entry to todo.turnOn.map { ResetFailure(ResetPart.TurnOn, it, why) } +
                    todo.bringBack.map { ResetFailure(ResetPart.BringBack, it, why) } +
                    listOfNotNull(
                        todo.home?.let { ResetFailure(ResetPart.Home, null, why) },
                        todo.dns?.let { ResetFailure(ResetPart.Dns, null, why) },
                        todo.animations?.let { ResetFailure(ResetPart.Animations, null, why) },
                    )
            }
            // Read again what Reset changed, as opening the TV does: the apps, then the list from them,
            // so the Debloat tile counts what came back on. A failed read is tried once more, then said.
            val apps = runCatching { source.apps(id) }.recoverCatching { source.apps(id) }.getOrNull()
            if (apps == null) _notice.value = Copy.RESET_APPS_STALE
            // And the settings it put back, for This TV's tweaks.
            val tweaks = if (todo.dns != null || todo.animations != null) runCatching { source.tweaks(id) }.getOrNull() else null
            val (history, restorable) = historyOf(id)
            updateDevice(id) { d ->
                // Stopped: what comes after the last step it started. Stop tapped on the last step leaves nothing.
                val rest = d.reset?.takeIf { it.stopping && !gone }?.let { r -> r.progress?.let(todo::after) ?: todo }?.takeIf { it.changes > 0 }
                d.copy(
                    apps = apps ?: d.apps, tweaks = tweaks ?: d.tweaks, history = history, restorable = restorable, busy = null,
                    reset = d.reset?.copy(running = null, progress = null, ran = true, failed = failed, entry = entry ?: ui.entry, stopping = false, left = rest),
                )
            }
            if (apps != null) loadLists(id) { apps }
        }
    }

    fun closeReset() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { if (it.busy == RESETTING) it else it.copy(reset = null) }
    }

    /** Stop on Reset's run: the step under way finishes, and the result shows what's left. */
    fun stopReset() {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { if (it.busy == RESETTING) it.copy(reset = it.reset?.copy(stopping = true)) else it }
    }

    /** History opened: its newest change is seen, so ⋮ loses its dot until the next one. */
    fun historyOpened() {
        val s = _state.value
        val id = s.selectedId ?: return
        val at = s.device.history.maxOfOrNull { it.at } ?: return
        if (at <= (s.historySeen[id] ?: 0L)) return
        _state.update { it.copy(historySeen = it.historySeen + (id to at)) }
        viewModelScope.launch(Dispatchers.IO) { historySeen?.set(id, at) }
    }

    fun screenOffTipSeen() {
        _state.update { it.copy(screenOffTip = false) }
        viewModelScope.launch(Dispatchers.IO) { keyHaptics?.screenOffTipSeen = true }
    }

    fun modeTipSeen() {
        _state.update { it.copy(modeTip = false) }
        viewModelScope.launch(Dispatchers.IO) { keyHaptics?.modeTipSeen = true }
    }

    /**
     * The Remote closed. A picture it turned off stays off without it, and only the Remote can turn
     * it back on, so that happens first.
     */
    fun closeRemote() {
        typed.clear()
        val off = _state.value.screenOff
        if (off.isEmpty()) return source.closeRemote()
        _state.update { it.copy(screenOff = emptySet()) }
        viewModelScope.launch {
            keys.withLock {
                for (id in off) {
                    try {
                        source.screen(id, on = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Gone: a restart or power cycle brings the picture back on its own.
                    }
                }
            }
            source.closeRemote()
        }
    }

    /** Types on the TV. Returns why it can't, or null once it's on its way. */
    fun type(text: String): UiText? {
        if (!Remote.sendable(text)) return Copy.cantType(text)
        val id = _state.value.selectedId ?: return null
        viewModelScope.launch {
            keys.withLock {
                _notice.value = try {
                    if (source.type(id, text)) {
                        // Backspace takes one character, and an emoji is two chars.
                        typed[id] = (typed[id] ?: 0) + text.codePointCount(0, text.length)
                        null
                    } else if (!Remote.typeable(text)) {
                        // Past Latin needs the key helper, which this TV wouldn't run.
                        Copy.cantType(text)
                    } else {
                        Copy.TYPE_REFUSED
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Copy.REMOTE_LOST
                }
            }
        }
        return null
    }

    /** Opens [pkg], a player on the TV, on its search for [query]. Returns why it can't, or null once it's on its way. */
    fun search(pkg: String, query: String): UiText? {
        if (!Remote.sendable(query)) return Copy.cantType(query)
        val id = _state.value.selectedId ?: return null
        val label = _state.value.device.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
        viewModelScope.launch {
            _notice.value = try {
                if (source.search(id, pkg, query)) null else Copy.searchRefused(label)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Copy.REMOTE_LOST
            }
        }
        return null
    }

    /** The TV shows its own update screen; Tellyscope can't see what it finds, so it only says where to look. */
    fun checkUpdates() {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            val opened = try {
                source.openUpdates(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _notice.value = Copy.REMOTE_LOST
                return@launch
            }
            _notice.value = when (opened) {
                UpdateScreen.UPDATES -> Copy.UPDATES_OPENED
                UpdateScreen.FIRE_SETTINGS -> Copy.FIRE_SETTINGS_OPENED
                UpdateScreen.FIRE_NONE -> Copy.NO_FIRE_UPDATE_SCREEN
                UpdateScreen.NONE -> Copy.NO_UPDATE_SCREEN
            }
        }
    }

    fun reboot() {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch { restart(id) }
    }

    /** Asks the TV to restart and starts the wait for it; false, with the snackbar saying why, when it won't. */
    private suspend fun restart(id: String): Boolean {
        val ok = try {
            source.reboot(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _notice.value = Copy.REMOTE_LOST
            return false
        }
        // A restart brings the picture back on by itself.
        if (ok) _state.update { it.copy(restarting = it.restarting + (id to Restart(clock())), screenOff = it.screenOff - id) }
        else _notice.value = Copy.REBOOT_REFUSED
        return ok
    }

    /** Retry once a restart runs late: the link tries the TV again, and the wait starts over for a minute. */
    fun retryRestart() {
        val id = _state.value.selectedId ?: return
        _state.update { s ->
            val r = s.restarting[id] ?: return@update s
            s.copy(restarting = s.restarting + (id to r.copy(waitFrom = clock(), retried = true)))
        }
        viewModelScope.launch { source.reconnect(id) }
    }

    /** Close on "Still can't reach": stop waiting, and the Remote shows the TV as offline. */
    fun stopWaiting() {
        val id = _state.value.selectedId ?: return
        _state.update { it.copy(restarting = it.restarting - id) }
    }

    /** The dock's add, swap, remove and reorder all land here, saved per TV. */
    fun setDock(dock: List<Docked>) {
        val id = _state.value.selectedId ?: return
        updateDevice(id) { it.copy(dock = dock) }
        viewModelScope.launch { source.setDock(id, dock) }
    }

    /** A Remote button: opens the app on the TV, without a history entry. */
    fun launch(app: Docked) {
        // An empty list hasn't been read yet, so the TV gets to try.
        val apps = _state.value.device.apps
        if (apps.isNotEmpty() && apps.none { it.packageName == app.packageName }) {
            _notice.value = Copy.notOnTv(app.label, fire = _state.value.selected?.let { isFireOs(it, apps) } == true)
            return
        }
        open(app.packageName, Copy.cantOpen(app.label))
    }

    /** The Apps tab's store row: opens [name], the TV's app store, without a history entry, and says whether it did. */
    fun openStore(pkg: String, name: String) = open(pkg, Copy.storeCantOpen(name), opened = Copy.storeOpened(name))

    /** The store row's Turn on: the same change, kept in History, as Turn on in the store's own row. */
    fun turnOnStore(pkg: String) = run(pkg, Action.Enable)

    private fun open(pkg: String, failed: UiText, opened: UiText? = null) {
        val id = _state.value.selectedId ?: return
        viewModelScope.launch {
            val ok = try {
                source.launch(id, pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _notice.value = Copy.REMOTE_LOST
                return@launch
            }
            if (!ok) _notice.value = failed else opened?.let { _notice.value = it }
        }
    }

    /**
     * An app uninstalled, here or on the TV itself, takes its button off the Remote, and the snackbar
     * says so. Not with [RemoteButtons.ANY_SERVICE], where any service can have a button.
     */
    private suspend fun pruneDock(id: String, apps: List<AppInfo>) {
        if (RemoteButtons.ANY_SERVICE) return
        val (kept, gone) = Dock.prune(source.dock(id), apps)
        if (gone.isEmpty()) return
        source.setDock(id, kept)
        updateDevice(id) { it.copy(dock = kept) }
        _notice.value = Copy.leftDock(gone.map { it.label })
    }

    /**
     * A restart ends when the TV is back online after dropping, or stops at a refusal. One still
     * online after [RESTART_GRACE_MS] never went down, so the TV ignored the request.
     */
    private fun restarts(current: Map<String, Restart>, known: List<Device>): Map<String, Restart> {
        val now = clock()
        return current.mapNotNull { (id, r) ->
            val device = known.firstOrNull { it.id == id } ?: return@mapNotNull null
            val state = device.state
            when {
                state == DeviceState.Online && r.down -> {
                    _notice.value = Copy.backOnline(name(device))
                    null
                }
                state == DeviceState.Online && now - r.since > RESTART_GRACE_MS -> {
                    _notice.value = Copy.REBOOT_IGNORED
                    null
                }
                state == DeviceState.Online -> id to r
                state == DeviceState.NotAllowed || state == DeviceState.NeedsPairing -> null
                else -> id to r.copy(down = true)
            }
        }.toMap()
    }

    private fun setRow(ip: String, row: RowState) =
        _state.update { it.copy(scan = it.scan.copy(rows = it.scan.rows + (ip to row))) }

    private companion object {
        const val RESTART_GRACE_MS = 60_000L
    }

    private fun ipKey(ip: String) = ip.split('.').fold(0L) { acc, o -> acc * 256 + (o.toLongOrNull() ?: 0) }
}
