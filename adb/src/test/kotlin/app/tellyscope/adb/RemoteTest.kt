// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemoteTest {

    @Test fun keysSendTheirCode() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).press(RemoteKey.DOWN))
        assertTrue(Remote(sh).press(RemoteKey.MUTE))
        assertEquals(listOf("input keyevent 20", "input keyevent 164"), sh.ran)
    }

    @Test fun withoutTheHelperAGamepadKeyIsTappedOnThePressOnly() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).gamepadKey(GamepadButton.A.code, down = true))
        assertTrue(Remote(sh).gamepadKey(GamepadButton.A.code, down = false))
        assertEquals(listOf("input gamepad keyevent 96"), sh.ran)
    }

    @Test fun withoutTheHelperThereIsNoVirtualDevice() = runTest {
        val sh = FakeShell()
        assertFalse(Remote(sh).uhid())
        assertFalse(Remote(sh).hid(HidDevice.MOUSE))
        assertTrue(sh.ran.isEmpty())
    }

    @Test fun theHatPointsWhereTheArrowsHeldDo() {
        assertEquals(GamepadReport.HAT_CENTRE, GamepadReport.hat(up = false, down = false, left = false, right = false))
        assertEquals(0, GamepadReport.hat(up = true, down = false, left = false, right = false))
        assertEquals(1, GamepadReport.hat(up = true, down = false, left = false, right = true))
        assertEquals(4, GamepadReport.hat(up = false, down = true, left = false, right = false))
        assertEquals(7, GamepadReport.hat(up = true, down = false, left = true, right = false))
        // Opposite arrows cancel out.
        assertEquals(GamepadReport.HAT_CENTRE, GamepadReport.hat(up = true, down = true, left = false, right = false))
        assertEquals(6, GamepadReport.hat(up = true, down = true, left = true, right = false))
    }

    @Test fun keysGoThroughTheHelperWhileItRuns() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "ready\n1\n" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).press(RemoteKey.LEFT))
        assertEquals("21\n", sh.execInput.readUtf8())
        assertTrue(sh.ran.none { it.startsWith("input") })
    }

    @Test fun textGoesThroughTheHelperWhileItRuns() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "ready\n1\n" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).type("hello tv"))
        assertEquals("thello tv\n", sh.execInput.readUtf8())
        assertTrue(sh.ran.none { it.startsWith("input") })
    }

    @Test fun textFallsBackToInputWhenTheHelperCannotStart() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).type("hi"))
        assertEquals(Remote.typeCommand("hi"), sh.ran.last())
    }

    @Test fun keysFallBackToInputWhenTheHelperCannotStart() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).press(RemoteKey.HOME))
        assertEquals("input keyevent 3", sh.ran.last())
    }

    @Test fun backspaceIsOneDelete() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).press(RemoteKey.DEL))
        assertEquals(listOf("input keyevent 67"), sh.ran)
    }

    @Test fun backspaceGoesThroughTheHelperWhileItRuns() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "ready\n1\n" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).press(RemoteKey.DEL))
        assertEquals("67\n", sh.execInput.readUtf8())
        assertTrue(sh.ran.none { it.startsWith("input") })
    }

    @Test fun fireHomeStartsTheDefaultLauncher() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).home("com.spocky.projengmenu/.ui.home.MainActivity"))
        assertEquals(
            listOf("am start -a android.intent.action.MAIN -c android.intent.category.HOME -n 'com.spocky.projengmenu/.ui.home.MainActivity' 2>&1"),
            sh.ran,
        )
    }

    @Test fun fireHomeWithoutALauncherSendsTheKey() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).home(null))
        assertEquals(listOf("input keyevent 3"), sh.ran)
    }

    @Test fun fireHomeFallsBackToTheKeyWhenTheTvWontStartIt() = runTest {
        val sh = FakeShell(mapOf("am start" to ShellResult("Error: Activity class {x/.Gone} does not exist.", 0)))
        assertTrue(Remote(sh).home("x/.Gone"))
        assertEquals("input keyevent 3", sh.ran.last())
    }

    @Test fun fireHomeNeverPutsAnOddNameOnTheShellLine() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).home("x/.A'; reboot; '"))
        assertEquals(listOf("input keyevent 3"), sh.ran)
    }

    @Test fun keyRefusedByTheTvIsFalse() = runTest {
        val sh = FakeShell(mapOf("input keyevent" to ShellResult("Error: Unknown command", 1)))
        assertFalse(Remote(sh).press(RemoteKey.HOME))
    }

    @Test fun spacesBecomePercentS() {
        assertEquals("input text 'star%swars'", Remote.typeCommand("star wars"))
    }

    @Test fun percentBeforeASpaceStillTypesBoth() {
        // input text only rewrites "%s"; the leading % of "%%s" stays a plain %.
        assertEquals("input text '50%%soff'", Remote.typeCommand("50% off"))
    }

    @Test fun shellCharactersStayInsideTheQuotes() {
        assertEquals("input text '\$(reboot);`id`&&\"x\"|\\'", Remote.typeCommand("\$(reboot);`id`&&\"x\"|\\"))
    }

    @Test fun singleQuoteIsClosedEscapedAndReopened() {
        assertEquals("input text 'it'\\''s'", Remote.typeCommand("it's"))
    }

    @Test fun refusesWhatInputTextCannotType() {
        listOf("", "café", "line\nbreak", "tab\there", "emoji 🙂", "100%sure", "x".repeat(Remote.MAX_TEXT + 1))
            .forEach { assertFalse(Remote.typeable(it), it) }
        assertTrue(Remote.typeable("x".repeat(Remote.MAX_TEXT)))
        assertFailsWith<IllegalArgumentException> { Remote.typeCommand("café") }
    }

    @Test fun helperSendsAnyOneLine() {
        listOf("Привет", "مرحبا", "café", "emoji 🙂", "100%sure", "x".repeat(Remote.MAX_TEXT))
            .forEach { assertTrue(Remote.sendable(it), it) }
        listOf("", "line\nbreak", "tab\there", "cr\rhere", "x".repeat(Remote.MAX_TEXT + 1))
            .forEach { assertFalse(Remote.sendable(it), it) }
    }

    @Test fun nonLatinWithoutTheHelperIsFalseAndRunsNothing() = runTest {
        val sh = FakeShell()
        assertFalse(Remote(sh).type("Привет"))
        assertEquals(emptyList<String>(), sh.ran)
    }

    @Test fun typeRunsTheQuotedCommand() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).type("hello there"))
        assertEquals(listOf("input text 'hello%sthere'"), sh.ran)
    }

    @Test fun sleepSendsKeycodeSleep() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).sleep())
        assertEquals(listOf("input keyevent 223"), sh.ran)
    }

    @Test fun powerOffUsesRebootP() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).powerOff())
        assertEquals(listOf("reboot -p 2>&1"), sh.ran)
    }

    @Test fun refusedPowerOffFallsBackToSvcShutdown() = runTest {
        val sh = FakeShell(mapOf("reboot -p" to ShellResult("reboot: Operation not permitted\n", 1)))
        assertTrue(Remote(sh).powerOff())
        assertEquals(listOf("reboot -p 2>&1", "svc power shutdown 2>&1"), sh.ran)
    }

    @Test fun powerOffBothRefusedIsFalse() = runTest {
        val sh = FakeShell(mapOf(
            "reboot -p" to ShellResult("reboot: Operation not permitted\n", 1),
            "svc power" to ShellResult("Failed to shutdown: permission denied\n", 0),
        ))
        assertFalse(Remote(sh).powerOff())
    }

    @Test fun linkDroppingDuringPowerOffCountsAsDone() = runTest {
        val sh = FakeShell().apply { failWith = IOException("gone") }
        assertTrue(Remote(sh).powerOff())
    }

    @Test fun rebootUsesTheAdbService() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).reboot())
        assertTrue(sh.rebooted)
        assertTrue(sh.ran.isEmpty())
    }

    @Test fun refusedServiceFallsBackToSvc() = runTest {
        val sh = FakeShell().apply { rebootFails = IllegalStateException("closed") }
        assertTrue(Remote(sh).reboot())
        assertEquals(listOf("svc power reboot 2>&1"), sh.ran)
    }

    @Test fun svcSayingNoIsFalse() = runTest {
        val sh = FakeShell(mapOf("svc power" to ShellResult("Failed to reboot: permission denied\n", 0)))
            .apply { rebootFails = IllegalStateException("closed") }
        assertFalse(Remote(sh).reboot())
    }

    @Test fun linkDroppingDuringFallbackCountsAsRestarting() = runTest {
        val sh = FakeShell().apply {
            rebootFails = IllegalStateException("closed")
            failWith = IOException("connection reset")
        }
        assertTrue(Remote(sh).reboot())
    }

    @Test fun volumeMaxIsReadFromTheMusicStream() {
        val dump = """
            - STREAM_SYSTEM:
               Min: 0
               Max: 7
            - STREAM_MUSIC:
               Muted: false
               Muted Internally: false
               Min: 0
               Max: 15
               streamVolume:15
               Current: 2 (speaker): 3, 400 (hdmi): 15, 40000000 (default): 3
               Devices: hdmi
            - STREAM_ALARM:
               Max: 7
        """.trimIndent()
        assertEquals(15, Remote.musicMax(dump))
        assertEquals(null, Remote.musicMax("Error: dumpsys not allowed"))
    }

    @Test fun hdmiOutputIsFixedVolume() {
        // A Fire TV stick: on the TV over HDMI, and on its own (TV off, no HDMI) its speaker stream.
        fun dump(devices: String) = """
            - STREAM_MUSIC:
               Min: 0
               Max: 15
               Current: 2 (speaker): 0, 400 (hdmi): 15, 40000000 (default): 3
               Devices: $devices
            - STREAM_ALARM:
               Max: 7
            --
              mFixedVolumeDevices=0x1000,0x800,0x400,0x200000,0x40000,0x40001,0x80000
              mExtVolumeController=null
        """.trimIndent()
        assertTrue(Remote.musicFixed(dump("hdmi")))
        assertFalse(Remote.musicFixed(dump("speaker")))
        assertFalse(Remote.musicFixed(dump("hdmi").substringBefore("--")))
        assertFalse(Remote.musicFixed("Error: dumpsys not allowed"))
        // Android 10 and older: one bitmask, here 0x20000|0x8000|0x4000|0x400.
        val mask = dump("hdmi").replace("0x1000,0x800,0x400,0x200000,0x40000,0x40001,0x80000", "0x2c400")
        assertTrue(Remote.musicFixed(mask))
        assertFalse(Remote.musicFixed(mask.replace("0x2c400", "0x2c000")))
        // In a list, 0x40001 is its own device, not bit 0x1 (here the code of "earpiece").
        val earpiece = dump("earpiece").replace("400 (hdmi)", "1 (earpiece)")
        assertFalse(Remote.musicFixed(earpiece))
    }

    @Test fun volumeFixedReadsTheAudioDump() = runTest {
        val dump = """
            - STREAM_MUSIC:
               Max: 15
               Current: 2 (speaker): 0, 400 (hdmi): 15
               Devices: hdmi
            --
              mFixedVolumeDevices=0x400
        """.trimIndent()
        val read = "dumpsys audio 2>/dev/null | grep -e mFixedVolumeDevices -e '^- STREAM_MUSIC:' -A12"
        assertTrue(Remote(FakeShell(mapOf(read to ShellResult(dump, 0)))).volumeFixed())
        assertFalse(Remote(FakeShell(mapOf(read to ShellResult(dump.replace("Devices: hdmi", "Devices: speaker"), 0)))).volumeFixed())
    }

    @Test fun volumeTapsCoverAboutFifteenSteps() {
        assertEquals(1, Remote.volumeKeys(15))
        assertEquals(1, Remote.volumeKeys(7))
        assertEquals(2, Remote.volumeKeys(30))
        assertEquals(3, Remote.volumeKeys(50))
        assertEquals(7, Remote.volumeKeys(100))
        assertEquals(1, Remote.volumeKeys(null))
    }

    @Test fun volumeKeysRepeatAndStopAtTheFirstRefusal() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).press(RemoteKey.VOLUME_UP, 3))
        assertEquals(List(3) { "input keyevent 24" }, sh.ran)
        val refused = FakeShell(mapOf("input keyevent 25" to ShellResult("", 1)))
        assertFalse(Remote(refused).press(RemoteKey.VOLUME_DOWN, 3))
        assertEquals(listOf("input keyevent 25"), refused.ran)
    }

    @Test fun volumeTapIsOneJumpThroughTheHelper() = runBlocking { // see KeyHelperTest
        val sh = FakeShell().apply { execOutput = "ready\n1\n" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).volume(RemoteKey.VOLUME_UP, 7))
        assertEquals("v7\n", sh.execInput.readUtf8())
        assertTrue(sh.ran.none { it.startsWith("input") })
    }

    @Test fun volumeTheHelperCannotReachSendsTheKeys() = runBlocking {
        // A build whose IAudioService the helper can't call: the tap's keys go as before.
        val sh = FakeShell().apply { execOutput = "ready\n0\n1\n1\n1\n" }
        assertTrue(Remote(sh, KeyHelper(sh, byteArrayOf(1))).volume(RemoteKey.VOLUME_DOWN, 3))
        assertEquals("v-3\n25\n25\n25\n", sh.execInput.readUtf8())
    }

    @Test fun volumeWithoutTheHelperSendsTheKeys() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).volume(RemoteKey.VOLUME_UP, 2))
        assertEquals(List(2) { "input keyevent 24" }, sh.ran)
    }

    @Test fun updatesOpenAndroidsUpdateScreen() = runTest {
        val sh = FakeShell()
        assertEquals(UpdateScreen.UPDATES, Remote(sh).openUpdates(fireOs = false))
        assertEquals(listOf("am start -a android.settings.SYSTEM_UPDATE_SETTINGS 2>&1"), sh.ran)
    }

    @Test fun anAndroidTvWithoutAnUpdateScreenTriesNothingElse() = runTest {
        val sh = FakeShell(mapOf("am start" to ShellResult("Error: Activity not started, unable to resolve Intent", 0)))
        assertEquals(UpdateScreen.NONE, Remote(sh).openUpdates(fireOs = false))
        assertEquals(1, sh.ran.size)
    }

    @Test fun aFireTvOpensAboutWhenItCan() = runTest {
        val sh = FakeShell(mapOf("am start -a android.settings.SYSTEM_UPDATE_SETTINGS" to ShellResult("Error: Activity not started, unable to resolve Intent", 0)))
        assertEquals(UpdateScreen.UPDATES, Remote(sh).openUpdates(fireOs = true))
        assertEquals("am start -a android.settings.DEVICE_INFO_SETTINGS 2>&1", sh.ran.last())
    }

    @Test fun aFireTvThatGuardsAboutOpensSettings() = runTest {
        val sh = FakeShell(
            mapOf(
                "am start -a" to ShellResult("Error: Activity not started, unable to resolve Intent", 0),
                "am start -n ${Remote.FIRE_SETTINGS[0]}" to
                    ShellResult("java.lang.SecurityException: Permission Denial: starting Intent requires com.amazon.tv.permission.LAUNCHER_SETTINGS", 255),
            ),
        )
        assertEquals(UpdateScreen.FIRE_SETTINGS, Remote(sh).openUpdates(fireOs = true))
        assertEquals("am start -n ${Remote.FIRE_SETTINGS[1]} 2>&1", sh.ran.last())
    }

    @Test fun aFireTvThatOpensNothingSaysWhereToLook() = runTest {
        val sh = FakeShell(mapOf("am start" to ShellResult("Error: Activity class does not exist.", 0)))
        assertEquals(UpdateScreen.FIRE_NONE, Remote(sh).openUpdates(fireOs = true))
        assertEquals(2 + Remote.FIRE_SETTINGS.size, sh.ran.size)
    }

    @Test fun aPlayerWithASilentSessionIsFoundByItsAudio() = runTest {
        val jellyfin = "  AudioPlaybackConfiguration piid:623 type:android.media.AudioTrack u/pid:10082/27478 state:started attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_MOVIE"
        val sh = FakeShell(mapOf(
            NowPlaying.AUDIO_COMMAND to ok(jellyfin),
            "cmd package list packages --uid 10082" to ok("package:org.jellyfin.androidtv uid:10082\n"),
        ))
        // Nothing in front: its keys go to its session.
        assertEquals(NowPlaying("org.jellyfin.androidtv", null, true, away = true), Remote(sh).nowPlaying(emptySet()))
        // A playing session wins, and the audio isn't read.
        val both = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 0)), NowPlaying.AUDIO_COMMAND to ok(jellyfin)))
        assertEquals("com.amazon.amazonvideo.livingroom", Remote(both).nowPlaying(emptySet())?.packageName)
        assertEquals(listOf(NowPlaying.COMMAND, Commands.RESUMED), both.ran)
        // Nothing playing anywhere.
        assertEquals(null, Remote(FakeShell()).nowPlaying(emptySet()))
    }

    @Test fun thePlayerInFrontShowsEvenWithNothingToPlay() = runTest {
        val youTube = "  mResumedActivity: ActivityRecord{1a2b u0 com.google.android.youtube.tv/.MainActivity t12}\n"
        val sh = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 0)), Commands.RESUMED to ok(youTube)))
        // Prime, still playing behind it, comes along as the second card.
        val behind = Remote(sh).nowPlaying(setOf("com.google.android.youtube.tv"))?.behind
        assertEquals(NowPlaying("com.google.android.youtube.tv", null, playing = false, idle = true, behind = behind), Remote(sh).nowPlaying(setOf("com.google.android.youtube.tv")))
        assertEquals("com.amazon.amazonvideo.livingroom", behind?.packageName)
        // The home screen isn't a player, so the one playing stays the main one.
        val home = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 0)), Commands.RESUMED to ok(youTube.replace("youtube.tv", "tvlauncher"))))
        assertEquals("com.amazon.amazonvideo.livingroom", Remote(home).nowPlaying(setOf("com.google.android.youtube.tv"))?.packageName)
        assertEquals(true, Remote(home).nowPlaying(setOf("com.google.android.youtube.tv"))?.away)
    }

    @Test fun anAppBehindAPausedOneComesAlong() = runTest {
        val youTube = "  mResumedActivity: ActivityRecord{1a2b u0 com.google.android.youtube.tv/.MainActivity t12}\n"
        val paused = """
            ownerPid=2345, ownerUid=10080, userId=0
              package=com.google.android.youtube.tv
              state=PlaybackState {state=2, position=1000, buffered position=0, speed=0.0, updated=5000, actions=3125244, custom actions=[], active item id=0, error=null}
              metadata: size=2, description=A video, A channel, null
        """
        val vlc = """
            ownerPid=3456, ownerUid=10090, userId=0
              package=org.videolan.vlc
              state=PlaybackState {state=3, position=1000, buffered position=0, speed=1.0, updated=5000, actions=3125244, custom actions=[], active item id=0, error=null}
              metadata: size=3, description=A song, An artist, An album
        """
        val sh = FakeShell(mapOf(NowPlaying.COMMAND to ok(paused + vlc), Commands.RESUMED to ok(youTube)))
        val card = Remote(sh).nowPlaying(setOf("com.google.android.youtube.tv"))
        assertEquals("com.google.android.youtube.tv", card?.packageName)
        assertEquals("org.videolan.vlc", card?.behind?.packageName)
        // Paused from its own card, it keeps the card.
        val both = FakeShell(mapOf(NowPlaying.COMMAND to ok(paused + vlc.replace("state=3", "state=2")), Commands.RESUMED to ok(youTube)))
        assertEquals("org.videolan.vlc", Remote(both).nowPlaying(setOf("com.google.android.youtube.tv"))?.behind?.packageName)
        // Behind one playing, none.
        val playing = FakeShell(mapOf(NowPlaying.COMMAND to ok(paused.replace("state=2", "state=3") + vlc), Commands.RESUMED to ok(youTube)))
        assertEquals(null, Remote(playing).nowPlaying(setOf("com.google.android.youtube.tv"))?.behind)
    }

    @Test fun theCardShowsTheAppInFrontElseTheOnePlaying() {
        val spotify = NowPlaying("com.spotify.tv.android", "Song", false)
        val prime = NowPlaying("com.amazon.amazonvideo.livingroom", null, true)
        val vlc = NowPlaying("org.videolan.vlc", null, false)
        val all = listOf(spotify, prime, vlc)
        assertEquals(vlc, Remote.main(all, "org.videolan.vlc", frontPlays = true))
        assertEquals(prime, Remote.main(all, "com.android.settings", frontPlays = false))
        assertEquals(spotify, Remote.main(listOf(spotify, vlc), null, frontPlays = false))
        assertEquals(null, Remote.main(emptyList(), "com.android.settings", frontPlays = false))
        // YouTube's home-screen preview only shows while YouTube is in front.
        val preview = NowPlaying("com.google.android.youtube.tv", null, playing = false, idle = true)
        assertEquals(spotify, Remote.main(listOf(preview, spotify), "com.android.tv.launcher", frontPlays = false))
        assertEquals(null, Remote.main(listOf(preview), "com.android.tv.launcher", frontPlays = false))
    }

    @Test fun nextGoesToTheSessionWhenTheAppTakesIt() = runTest {
        // Prime Video: Next (32) but not Previous (16).
        val sh = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 1049455))))
        assertTrue(Remote(sh).press(RemoteKey.NEXT))
        assertEquals("cmd media_session dispatch next 2>&1", sh.ran.last())
        assertTrue(Remote(sh).press(RemoteKey.PREVIOUS))
        assertEquals("input keyevent 88", sh.ran.last())
    }

    @Test fun aSkipStaysAKeyWhenAndroidWouldWakeAnotherApp() = runTest {
        // YouTube stopped, but Android still holds it as the app for media keys: Next would open it.
        val sh = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 1049455, button = "com.google.android.youtube.tv"))))
        assertTrue(Remote(sh).press(RemoteKey.NEXT))
        assertEquals("input keyevent 87", sh.ran.last())
        val none = FakeShell(mapOf(NowPlaying.COMMAND to ok(playing(actions = 1049455, button = "null"))))
        assertTrue(Remote(none).press(RemoteKey.NEXT))
        assertEquals("input keyevent 87", none.ran.last())
    }

    @Test fun spotifySkipsByKeyThoughItsSessionTakesNext() = runTest {
        // Its session takes Next and gets the media keys, but a skip sent there doesn't reach it.
        val spotify = playing(actions = 3125242, button = "com.spotify.tv.android")
            .replace("package=com.amazon.amazonvideo.livingroom", "package=com.spotify.tv.android")
        val sh = FakeShell(mapOf(NowPlaying.COMMAND to ok(spotify)))
        assertTrue(Remote(sh).press(RemoteKey.NEXT))
        assertEquals(listOf(NowPlaying.COMMAND, "input keyevent 87"), sh.ran)
    }

    @Test fun aSkipStaysAKeyWithNoSessionOrNoMediaSessionCommand() = runTest {
        val none = FakeShell()
        assertTrue(Remote(none).press(RemoteKey.NEXT))
        assertEquals(listOf(NowPlaying.COMMAND, "input keyevent 87"), none.ran)
        // Android 9 and older: no `cmd media_session`.
        val old = FakeShell(mapOf(
            NowPlaying.COMMAND to ok(playing(actions = 566)),
            "cmd media_session" to ShellResult("cmd: Can't find service: media_session", 20),
        ))
        assertTrue(Remote(old).press(RemoteKey.NEXT))
        assertEquals("input keyevent 87", old.ran.last())
        // Other keys never read the sessions; Play/Pause asks which app is in front and what plays.
        val plain = FakeShell()
        assertTrue(Remote(plain).press(RemoteKey.PLAY_PAUSE))
        assertEquals(listOf(Commands.RESUMED, NowPlaying.COMMAND, "input keyevent 85"), plain.ran)
    }

    @Test fun aPausedSpotifyThatIgnoresPlayGetsOk() = runTest {
        val front = "  mResumedActivity: ActivityRecord{1a2b u0 com.spotify.tv.android/com.spotify.app.androidtv.MainActivity t12}\n"
        val paused = """
            ownerPid=1234, ownerUid=10073, userId=0
              package=com.spotify.tv.android
              state=PlaybackState {state=2, position=6388, buffered position=0, speed=0.0, updated=5000, actions=3125244, custom actions=[], active item id=0, error=null}
        """
        val sh = FakeShell(mapOf(Commands.RESUMED to ok(front), NowPlaying.COMMAND to ok(paused)))
        assertTrue(Remote(sh).press(RemoteKey.PLAY_PAUSE))
        assertEquals(listOf(Commands.RESUMED, NowPlaying.COMMAND, "input keyevent 85", NowPlaying.COMMAND, "input keyevent 23"), sh.ran)
        // Playing, Pause goes as the key alone.
        val playing = FakeShell(mapOf(Commands.RESUMED to ok(front), NowPlaying.COMMAND to ok(paused.replace("state=2", "state=3"))))
        assertTrue(Remote(playing).press(RemoteKey.PLAY_PAUSE))
        assertEquals(listOf(Commands.RESUMED, NowPlaying.COMMAND, "input keyevent 85"), playing.ran)
    }

    @Test fun aPausedSpotifyBehindTheHomeScreenComesToTheFrontForPlay() = runTest {
        val home = "  mResumedActivity: ActivityRecord{1a2b u0 com.google.android.tvlauncher/.MainActivity t3}\n"
        val paused = """
            ownerPid=1234, ownerUid=10073, userId=0
              package=com.spotify.tv.android
              state=PlaybackState {state=2, position=6388, buffered position=0, speed=0.0, updated=5000, actions=3125244, custom actions=[], active item id=0, error=null}
        """
        val monkey = "monkey -p com.spotify.tv.android -c android.intent.category.LEANBACK_LAUNCHER --pct-syskeys 0 1 2>&1"
        val sh = FakeShell(mapOf(Commands.RESUMED to ok(home), NowPlaying.COMMAND to ok(paused)))
        assertTrue(Remote(sh).press(RemoteKey.PLAY_PAUSE))
        assertEquals(listOf(Commands.RESUMED, NowPlaying.COMMAND, monkey, "input keyevent 85", NowPlaying.COMMAND, "input keyevent 23"), sh.ran)
        // Another app playing in front keeps the key: Spotify isn't the Remote's player then.
        val youtube = paused + """
            ownerPid=2345, ownerUid=10080, userId=0
              package=com.google.android.youtube.tv
              state=PlaybackState {state=3, position=1000, buffered position=0, speed=1.0, updated=5000, actions=3125244, custom actions=[], active item id=0, error=null}
              metadata: size=2, description=A video, A channel, null
        """
        val yt = FakeShell(mapOf(Commands.RESUMED to ok(home.replace("com.google.android.tvlauncher/.MainActivity", "com.google.android.youtube.tv/.MainActivity")), NowPlaying.COMMAND to ok(youtube)))
        assertTrue(Remote(yt).press(RemoteKey.PLAY_PAUSE))
        assertEquals(listOf(Commands.RESUMED, NowPlaying.COMMAND, "input keyevent 85"), yt.ran)
    }

    @Test fun searchOpensTheAppsSearchByNameWithTheWordsQuoted() = runTest {
        val sh = FakeShell(mapOf("cmd package query-activities" to ok("$VLC_SEARCH\n")))
        assertTrue(Remote(sh).search("org.videolan.vlc", "it's lofi"))
        assertEquals("am start -n '$VLC_SEARCH' -a android.intent.action.SEARCH --es query 'it'\\''s lofi' 2>&1", sh.ran.last())
    }

    @Test fun youTubeSearchesByItsResultsLink() = runTest {
        val sh = FakeShell()
        // YouTube on Android TV has no search activity; its link opens the results instead.
        assertTrue(Remote(sh).searchable("com.google.android.youtube.tv"))
        assertTrue(Remote(sh).search("com.google.android.youtube.tv", "it's lofi & more"))
        assertEquals(
            listOf("am start -a android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=it%27s%20lofi%20%26%20more' -p com.google.android.youtube.tv 2>&1"),
            sh.ran,
        )
    }

    @Test fun spotifySearchesByItsOwnLink() = runTest {
        val sh = FakeShell()
        assertTrue(Remote(sh).searchable("com.spotify.tv.android"))
        assertTrue(Remote(sh).search("com.spotify.tv.android", "blinding lights"))
        assertEquals(listOf("am start -a android.intent.action.VIEW -d 'spotify:search:blinding%20lights' -p com.spotify.tv.android 2>&1"), sh.ran)
    }

    @Test fun anAppThatCantResolveTheSearchSaysNo() = runTest {
        val sh = FakeShell(mapOf("cmd package query-activities" to ok("No activities found\n")))
        assertFalse(Remote(sh).search("com.netflix.ninja", "dark"))
        assertTrue(sh.ran.none { it.startsWith("am start") })
        val refused = FakeShell(mapOf(
            "cmd package query-activities" to ok("com.netflix.ninja/.Search\n"),
            "am start" to ShellResult("Error: Activity not started, unable to resolve Intent", 0),
        ))
        assertFalse(Remote(refused).search("com.netflix.ninja", "dark"))
    }

    @Test fun searchableAsksTheAppNotTheKey() = runTest {
        val yes = FakeShell(mapOf("cmd package query-activities" to ok("$VLC_SEARCH\n")))
        assertTrue(Remote(yes).searchable("org.videolan.vlc"))
        // No DEFAULT category: an app can leave it out, and [Remote.search] starts the activity by name.
        assertTrue(yes.ran.single().contains("-a android.intent.action.SEARCH -p org.videolan.vlc"))
        assertFalse(Remote(FakeShell(mapOf("cmd package query-activities" to ok("No activities found\n")))).searchable("com.netflix.ninja"))
        // Not a package name: nothing runs.
        val odd = FakeShell()
        assertFalse(Remote(odd).searchable("x; reboot"))
        assertTrue(odd.ran.isEmpty())
    }

    private fun playing(actions: Long, button: String = "com.amazon.amazonvideo.livingroom") = """
          Media button session is $button/session (userId=0)
        ownerPid=1234, ownerUid=10021, userId=0
          package=com.amazon.amazonvideo.livingroom
          state=PlaybackState {state=3, position=0, buffered position=0, speed=1.0, updated=5000, actions=$actions, custom actions=[], active item id=-1, error=null}
    """

    private companion object {
        const val VLC_SEARCH = "org.videolan.vlc/.StartActivity"
    }
}
