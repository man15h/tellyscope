// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * The TV's remote. Keys are a fixed list of Android key codes, so nothing the user does reaches
 * the shell line except text, which [typeCommand] quotes. [repeats] keys repeat while held.
 */
enum class RemoteKey(val code: Int, val repeats: Boolean = false) {
    UP(19, repeats = true),
    DOWN(20, repeats = true),
    LEFT(21, repeats = true),
    RIGHT(22, repeats = true),
    OK(23),
    BACK(4),
    HOME(3),
    MENU(82),
    PLAY_PAUSE(85),
    PREVIOUS(88),
    NEXT(87),
    VOLUME_UP(24, repeats = true),
    VOLUME_DOWN(25, repeats = true),
    MUTE(164),
    /** Backspace in the focused text box. */
    DEL(67, repeats = true),
}

/** Android's KEYCODE_SLEEP: sleeps the device, unlike POWER (26), which toggles. */
const val KEYCODE_SLEEP = 223

/** A virtual device the key helper can add to the TV through `/dev/uhid`. */
enum class HidDevice { MOUSE, GAMEPAD }

/**
 * The game controller's buttons: [bit] in the virtual gamepad's report, and [code], the key a TV
 * without one gets instead.
 */
enum class GamepadButton(val bit: Int, val code: Int) {
    A(0, 96),
    B(1, 97),
    X(3, 99),
    Y(4, 100),
    SELECT(10, 109),
    START(11, 108),
}

/**
 * The virtual gamepad's state: [buttons] held as [GamepadButton.bit]s, the D-pad [hat] (0 to 7
 * clockwise from up, [HAT_CENTRE] when none is held) and the stick, [x] and [y] from -127 to 127.
 */
data class GamepadReport(val buttons: Int = 0, val hat: Int = HAT_CENTRE, val x: Int = 0, val y: Int = 0) {
    companion object {
        const val HAT_CENTRE = 8

        /** The hat for the D-pad arrows held; opposite arrows cancel out. */
        fun hat(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int {
            val v = (if (down) 1 else 0) - (if (up) 1 else 0)
            val h = (if (right) 1 else 0) - (if (left) 1 else 0)
            return when (v to h) {
                -1 to 0 -> 0
                -1 to 1 -> 1
                0 to 1 -> 2
                1 to 1 -> 3
                1 to 0 -> 4
                1 to -1 -> 5
                0 to -1 -> 6
                -1 to -1 -> 7
                else -> HAT_CENTRE
            }
        }
    }
}

/** What [Remote.openUpdates] opened on the TV. */
enum class UpdateScreen {
    /** A screen with Check for updates: Android's update screen, or Fire OS's About. */
    UPDATES,
    /** Fire TV's Settings, where the user goes on to About. */
    FIRE_SETTINGS,
    /** Nothing on a Fire TV. */
    FIRE_NONE,
    /** Nothing. */
    NONE,
}

class Remote(private val session: AdbSession, private val keys: KeyHelper? = null) {

    /**
     * False when the TV answered with an error. Throws if the link is gone. Goes through [keys]
     * while its helper runs, and `input keyevent` when it can't.
     */
    suspend fun press(key: RemoteKey): Boolean {
        skip(key)?.let { return it }
        if (key == RemoteKey.PLAY_PAUSE) return playPause()
        return send(key)
    }

    private suspend fun send(key: RemoteKey): Boolean =
        keys?.press(key.code) ?: (session.shell("input keyevent ${key.code}").exitCode == 0)

    /**
     * Play/Pause, and OK after it for a paused player in [PLAY_ON_SCREEN] the key didn't wake: back
     * in front, such a player opens on its own player screen with Play focused, so OK presses it.
     * Paused behind an app with no player, the Remote's player ([main]), it comes to the front first,
     * as when it's opened from the app row.
     */
    private suspend fun playPause(): Boolean {
        var front = Parsers.resumedPackage(session.shell(Commands.RESUMED).output)
        val dump = session.shell(NowPlaying.COMMAND).output
        if (front !in PLAY_ON_SCREEN) {
            val card = main(NowPlaying.all(dump), front, front != null && front in NowPlaying.sessionApps(dump))
            if (card == null || card.playing || card.packageName !in PLAY_ON_SCREEN) return send(RemoteKey.PLAY_PAUSE)
            val r = session.shell("monkey -p ${card.packageName} -c android.intent.category.LEANBACK_LAUNCHER --pct-syskeys 0 1 2>&1")
            if (r.exitCode != 0 || "No activities found" in r.output || "aborted" in r.output) return send(RemoteKey.PLAY_PAUSE)
            delay(OPEN_WAIT_MS)
            front = card.packageName
        }
        val paused = NowPlaying.all(dump).firstOrNull { it.packageName == front }?.playing == false
        if (!send(RemoteKey.PLAY_PAUSE)) return false
        if (!paused) return true
        delay(PLAY_WAIT_MS)
        val after = NowPlaying.all(session.shell(NowPlaying.COMMAND).output).firstOrNull { it.packageName == front }
        return if (after != null && !after.playing) send(RemoteKey.OK) else true
    }

    /**
     * Next or Previous sent to the media session of what plays, when its app says it takes it. Some
     * players (Prime Video) ignore the key on screen and only skip this way; an app that doesn't say
     * so keeps the key, which Jellyfin's video player takes. Null when it goes as a key instead:
     * not a skip, the app doesn't take it, Android would hand it to another app
     * ([NowPlaying.keysReachPlayer]), the app is in [SKIP_BY_KEY], or no `cmd media_session`
     * (Android 9 and older).
     */
    private suspend fun skip(key: RemoteKey): Boolean? {
        val (flag, name) = when (key) {
            RemoteKey.NEXT -> NowPlaying.SKIP_TO_NEXT to "next"
            RemoteKey.PREVIOUS -> NowPlaying.SKIP_TO_PREVIOUS to "previous"
            else -> return null
        }
        val dump = session.shell(NowPlaying.COMMAND).output
        if (NowPlaying.actions(dump) and flag == 0L || !NowPlaying.keysReachPlayer(dump)) return null
        if (NowPlaying.player(dump) in SKIP_BY_KEY) return null
        val r = session.shell("cmd media_session dispatch $name 2>&1")
        return if (r.exitCode == 0 && r.output.isBlank()) true else null
    }

    /** [press] [times] over, stopping at the first key the TV didn't take. */
    suspend fun press(key: RemoteKey, times: Int): Boolean = (1..times).all { press(key) }

    /**
     * One volume tap of [steps]: a single jump through [keys], so the TV's bar moves once, or one
     * key where the volume is held at full (see [KeyHelper.volume]); [steps] key presses, as
     * [press], when the helper isn't running or can't reach the volume.
     */
    suspend fun volume(key: RemoteKey, steps: Int): Boolean {
        require(key == RemoteKey.VOLUME_UP || key == RemoteKey.VOLUME_DOWN)
        if (keys?.volume(if (key == RemoteKey.VOLUME_UP) steps else -steps) == true) return true
        return press(key, steps)
    }

    /**
     * The Remote's player ([main]): the app in front when it's one of [known] or has a session, with
     * nothing to play if it has nothing, else the app playing or paused, from its media session, or
     * from its audio for an app whose session says nothing. Null when nothing plays and no player is in front.
     * An app in front with nothing to play, or paused, carries the app playing behind it, else the one most
     * recently paused, as [NowPlaying.behind], so its card stays when it's paused from there.
     */
    suspend fun nowPlaying(known: Set<String>): NowPlaying? {
        val dump = session.shell(NowPlaying.COMMAND).output
        val sessions = NowPlaying.all(dump).toMutableList()
        if (sessions.none { it.playing }) audio()?.takeIf { a -> sessions.none { it.packageName == a.packageName } }?.let {
            if (it.playing) sessions.add(0, it) else sessions.add(it)
        }
        val front = Parsers.resumedPackage(session.shell(Commands.RESUMED).output)
        val player = front != null && (front in known || front in NowPlaying.sessionApps(dump))
        val card = main(sessions, front, player)?.let { if (it.packageName == front) it else it.copy(away = true) } ?: return null
        if (card.playing) return card
        val others = sessions.filter { !it.idle && it.packageName != card.packageName }
        // Paused too, it stays: pausing it from its own card mustn't take the card away.
        val behind = others.firstOrNull { it.playing } ?: others.firstOrNull()
        return if (behind == null) card else card.copy(behind = behind)
    }

    /**
     * The app playing media audio, with no title, for a player whose media session says nothing
     * ([NowPlaying.audio]). Null when none plays or the uid names no single app.
     */
    private suspend fun audio(): NowPlaying? {
        val (uid, playing) = NowPlaying.audio(session.shell(NowPlaying.AUDIO_COMMAND).output) ?: return null
        val pkg = session.shell("cmd package list packages --uid $uid 2>/dev/null").output.lineSequence()
            .mapNotNull { PACKAGE_LINE.find(it)?.groupValues?.get(1) }.singleOrNull() ?: return null
        return NowPlaying(pkg, null, playing)
    }

    /**
     * Whether [packageName] takes Android's search request, so [search] can open it on its results.
     * Not every app answers the Search key, and this asks the app itself rather than the key. False
     * where `cmd package` can't say (Android 6 and older).
     */
    suspend fun searchable(packageName: String): Boolean = packageName in SEARCH_LINKS || searchActivity(packageName) != null

    /** Opens [packageName] on its search for [query], already checked with [sendable]. False when it didn't open. */
    suspend fun search(packageName: String, query: String): Boolean {
        require(Actions.PACKAGE.matches(packageName) && sendable(query))
        SEARCH_LINKS[packageName]?.let { link ->
            val url = link + URLEncoder.encode(query, "UTF-8").replace("+", "%20")
            return start("-a $VIEW -d ${shellQuote(url)} -p $packageName")
        }
        val activity = searchActivity(packageName) ?: return false
        return start("-n ${shellQuote(activity)} -a $SEARCH --es query ${shellQuote(query)}")
    }

    /**
     * The activity of [packageName] that takes the search request; null for none. [search] starts it
     * by name: a plain `am start -a` only finds one in the DEFAULT category, which an app can leave out.
     */
    private suspend fun searchActivity(packageName: String): String? {
        if (!Actions.PACKAGE.matches(packageName)) return null
        val out = session.shell("cmd package query-activities --brief -a $SEARCH -p $packageName 2>/dev/null").output
        return out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("$packageName/") && COMPONENT.matches(it) }
    }

    /** The top of the TV's media volume, from `dumpsys audio`; null when it doesn't say. */
    suspend fun volumeMax(): Int? = musicMax(session.shell("dumpsys audio 2>/dev/null | grep -A12 '^- STREAM_MUSIC:'").output)

    /** Media plays through a fixed-volume output, so the volume keys can't reach the TV: see [musicFixed]. */
    suspend fun volumeFixed(): Boolean =
        musicFixed(session.shell("dumpsys audio 2>/dev/null | grep -e mFixedVolumeDevices -e '^- STREAM_MUSIC:' -A12").output)

    /**
     * Home that opens [launcher], the activity Android resolves Home to (see [Actions.currentHome]).
     * For Fire TV, whose Home key goes to Amazon's launcher whatever the default is. Null, a name
     * that isn't a plain component, or a TV that won't start it fall back to the Home key.
     */
    suspend fun home(launcher: String?): Boolean {
        if (launcher != null && COMPONENT.matches(launcher)) {
            val r = session.shell("${Commands.OPEN_HOME} '$launcher' 2>&1")
            if (r.exitCode == 0 && "Error" !in r.output) return true
        }
        return press(RemoteKey.HOME)
    }

    /**
     * Opens the TV's own system update screen. Fire OS has none behind Android's intent, so a
     * [fireOs] TV tries its About screen, which has Check for updates, then Fire TV's Settings.
     */
    suspend fun openUpdates(fireOs: Boolean): UpdateScreen = when {
        start("-a android.settings.SYSTEM_UPDATE_SETTINGS") -> UpdateScreen.UPDATES
        !fireOs -> UpdateScreen.NONE
        start("-a android.settings.DEVICE_INFO_SETTINGS") -> UpdateScreen.UPDATES
        FIRE_SETTINGS.any { start("-n $it") } -> UpdateScreen.FIRE_SETTINGS
        else -> UpdateScreen.FIRE_NONE
    }

    /**
     * `am start` with [args]. A build without the screen, or one that keeps it to Amazon's own
     * apps, says so in the output, and older `am` exits 0 even then, so both are checked.
     */
    private suspend fun start(args: String): Boolean {
        val r = session.shell("am start $args 2>&1")
        return r.exitCode == 0 && !r.output.contains("Error") && !r.output.contains("Exception")
    }

    /**
     * Types [text] into whatever box has focus on the TV, through [keys] like [press]; check [sendable]
     * first. Only the helper can send what isn't [typeable], so without it that text answers false.
     */
    suspend fun type(text: String): Boolean =
        keys?.type(text) ?: (typeable(text) && session.shell(typeCommand(text)).exitCode == 0)

    /**
     * Turns the TV's picture off or back on, leaving the TV awake so the link stays up. Only the
     * key helper can: false when it isn't running or the TV refused. Throws if the link is gone.
     */
    suspend fun screen(on: Boolean): Boolean = keys?.screen(on) ?: false

    /** Whether the TV lets Tellyscope add a virtual mouse or gamepad. False when the key helper isn't running. */
    suspend fun uhid(): Boolean = keys?.uhid() ?: false

    /** See [KeyHelper.hid]; false when the TV refused or the key helper isn't running. */
    suspend fun hid(device: HidDevice?): Boolean = keys?.hid(device) ?: false

    /** See [KeyHelper.mouse]. */
    suspend fun mouse(dx: Int, dy: Int, buttons: Int, wheel: Int): Boolean = keys?.mouse(dx, dy, buttons, wheel) ?: false

    /** See [KeyHelper.gamepad]. */
    suspend fun gamepad(pad: GamepadReport): Boolean = keys?.gamepad(pad) ?: false

    /**
     * A gamepad key, pressed ([down]) or let go, for a TV without the virtual gamepad. Without the key
     * helper, `input gamepad keyevent` taps it on the press and the release sends nothing.
     */
    suspend fun gamepadKey(code: Int, down: Boolean): Boolean =
        keys?.gamepadKey(code, down) ?: (!down || session.shell("input gamepad keyevent $code").exitCode == 0)

    /** Puts the TV to sleep with KEYCODE_SLEEP, through [keys] while its helper runs. False when the TV refused. */
    suspend fun sleep(): Boolean =
        keys?.press(KEYCODE_SLEEP) ?: (session.shell("input keyevent $KEYCODE_SLEEP").exitCode == 0)

    /**
     * Powers the TV off: `reboot -p`, then `svc power shutdown` where a build refuses it. A command
     * counts only with exit 0 and no output (svc prints its refusal and still exits 0). A link that
     * drops on the way counts as powering off. Only the IR remote or the power button wake it after.
     */
    suspend fun powerOff(): Boolean {
        for (command in listOf("reboot -p 2>&1", "svc power shutdown 2>&1")) {
            val r = try {
                session.shell(command)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return true
            }
            if (r.exitCode == 0 && r.output.isBlank()) return true
        }
        return false
    }

    /**
     * Restarts the TV. adbd's `reboot:` service works for the shell user on stock builds; where a
     * build refuses it, `svc power reboot` goes through the power service instead. Returns false
     * only when the TV said no. A link that drops on the way counts as restarting.
     */
    suspend fun reboot(): Boolean {
        try {
            session.reboot()
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Refused, or the link went: the fallback tells which.
        }
        val r = try {
            session.shell("svc power reboot 2>&1")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return true
        }
        return r.exitCode == 0 && r.output.isBlank()
    }

    companion object {
        const val MAX_TEXT = 200

        /**
         * The one of [players] the Remote shows: the app in front ([front]) when it's a player, with
         * nothing to play if it has nothing ([frontPlays] says it's a player), else the one playing,
         * else the most recent paused. An app with nothing to play only shows while it's in front.
         */
        fun main(players: List<NowPlaying>, front: String?, frontPlays: Boolean): NowPlaying? =
            players.firstOrNull { it.packageName == front }
                ?: front?.takeIf { frontPlays }?.let { NowPlaying(it, null, playing = false, idle = true) }
                ?: players.firstOrNull { it.playing }
                ?: players.firstOrNull { !it.idle }

        /**
         * Players that ignore every key, from the remote or their media session, once another app has
         * taken the sound, until their own Play button is pressed on the TV: Spotify.
         */
        private val PLAY_ON_SCREEN = setOf("com.spotify.tv.android", "com.spotify.music")
        /**
         * Players a skip through their media session doesn't reach: Spotify pauses on the same song
         * and the app behind it comes to the front. The key skips, in front or not.
         */
        private val SKIP_BY_KEY = setOf("com.spotify.tv.android", "com.spotify.music")
        /** How long a player gets to answer Play/Pause before OK goes in its place. */
        private const val PLAY_WAIT_MS = 1_200L
        /** How long a [PLAY_ON_SCREEN] player brought to the front gets to open its player screen. */
        private const val OPEN_WAIT_MS = 1_500L

        /** `package:org.jellyfin.androidtv uid:10082`, from `cmd package list packages --uid`. */
        private val PACKAGE_LINE = Regex("""^package:([A-Za-z0-9_.]+)\b""")

        /** Android's search request; the words go in its `query` extra. */
        private const val SEARCH = "android.intent.action.SEARCH"
        private const val VIEW = "android.intent.action.VIEW"
        /**
         * Apps with no search activity that open on their results from a link, the words appended
         * URL-encoded. YouTube on Android TV takes no search request, but its results link opens it there;
         * Spotify opens on its search from its own link.
         */
        private val SEARCH_LINKS = mapOf(
            "com.google.android.youtube.tv" to "https://www.youtube.com/results?search_query=",
            "com.spotify.tv.android" to "spotify:search:",
            "com.spotify.music" to "spotify:search:",
        )

        /** Fire TV's Settings, from Amazon's launcher: Fire OS 6 and later, then Fire OS 5. */
        val FIRE_SETTINGS = listOf("com.amazon.tv.launcher/.ui.MainSettingsActivity", "com.amazon.tv.launcher/.ui.SettingsActivity")

        /** A held volume key moves about this share of the range each repeat, whatever the TV's own step count. */
        const val VOLUME_STEPS = 15

        /** `Max: 15` in the STREAM_MUSIC block of `dumpsys audio`. */
        fun musicMax(dump: String): Int? {
            val block = dump.substringAfter("- STREAM_MUSIC:", "").ifEmpty { return null }
            return Regex("""^\s*Max:\s*(\d+)""", RegexOption.MULTILINE).find(block)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
        }

        /**
         * Music plays through a fixed-volume output: `Devices: hdmi` in the STREAM_MUSIC block, whose
         * `400 (hdmi)` code is in `mFixedVolumeDevices`. A box on HDMI (a Fire TV stick) keeps its own
         * volume at full there and ignores the volume keys. Android 11 lists the fixed devices
         * (`0x1000,0x400`); 10 and older print one bitmask (`0x2c400`), so a device's bits are tested.
         */
        fun musicFixed(dump: String): Boolean {
            val block = dump.substringAfter("- STREAM_MUSIC:", "").ifEmpty { return false }
            val line = Regex("""mFixedVolumeDevices=(.*)""").find(dump)?.groupValues?.get(1).orEmpty()
            val fixed = Regex("""0x([0-9a-fA-F]+)""").findAll(line).map { it.groupValues[1].toLong(16) }.toSet()
            val devices = Regex("""^\s*Devices:\s*(.+)$""", RegexOption.MULTILINE).find(block)?.groupValues?.get(1).orEmpty()
                .split(Regex("""[\s,]+""")).filter { it.isNotEmpty() }
            val codes = Regex("""([0-9a-fA-F]+) \(([^)]+)\)""").findAll(block).associate { it.groupValues[2] to it.groupValues[1].toLong(16) }
            // A list names each device exactly; a lone value is the old bitmask, tested bit by bit.
            val listed = fixed.size > 1
            return devices.isNotEmpty() && devices.all { d ->
                codes[d]?.let { c -> c != 0L && fixed.any { if (listed) it == c else (it and c) == c } } == true
            }
        }

        /** Volume keys per held repeat: 1 on a 15-step TV, 3 on 50, 7 on 100. Never under 1. */
        fun volumeKeys(max: Int?): Int = ((max ?: VOLUME_STEPS) / VOLUME_STEPS.toDouble()).roundToInt().coerceAtLeast(1)

        /** `pkg/.Activity` or `pkg/pkg.Activity`; a nested class has a `$`, which the single quotes keep. */
        private val COMPONENT = Regex("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")

        /**
         * What `input text` can type: printable ASCII only (it has no key for anything else), and
         * never `%s`, which it reads as a space.
         */
        fun typeable(text: String): Boolean =
            text.isNotEmpty() && text.length <= MAX_TEXT && text.all { it in ' '..'~' } && "%s" !in text

        /**
         * What the key helper can send: any one line, typed or, past Latin, pasted (see [KeyHelper]).
         * A line break or other control character would end its line early.
         */
        fun sendable(text: String): Boolean =
            text.isNotEmpty() && text.length <= MAX_TEXT && text.none { it.isISOControl() }

        /** `input text` reads `%s` as a space, and the whole thing is single-quoted for the shell. */
        fun typeCommand(text: String): String {
            require(typeable(text)) { "input text can't type this" }
            return "input text " + shellQuote(text.replace(" ", "%s"))
        }
    }
}
