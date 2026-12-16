// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NowPlayingTest {

    private fun session(pkg: String, state: String, metadata: String, actions: Long = 566) = """
    $pkg/MediaSession (userId=0)
      ownerPid=1234, ownerUid=10087, userId=0
      package=$pkg
      launchIntent=null
      active=true
      flags=3
      state=PlaybackState {state=$state, position=61000, buffered position=0, speed=1.0, updated=5000, actions=$actions, custom actions=[], active item id=-1, error=null}
      volumeType=1, controlType=2, max=0, current=0
      $metadata
      queueTitle=null, size=0
    """

    private fun dump(vararg sessions: String) = "MEDIA SESSION SERVICE (dumpsys media_session)\n  Sessions Stack - have ${sessions.size} sessions:\n" + sessions.joinToString("")

    @Test fun aPlayingSessionGivesItsAppAndTitle() {
        val d = dump(session("com.google.android.youtube.tv", "3", "metadata: size=5, description=Lofi Girl, beats to relax, null"))
        assertEquals(NowPlaying("com.google.android.youtube.tv", "Lofi Girl", true), NowPlaying.parse(d))
    }

    @Test fun actionsAreThePlayingSessions() {
        // Prime Video takes Next but not Previous; the paused app ahead of it in the list doesn't count.
        val d = dump(
            session("org.jellyfin.androidtv", "2", "metadata: null", actions = 7095245),
            session("com.amazon.amazonvideo.livingroom", "3", "metadata: size=7, description=PrimeVideo, null, null", actions = 1049455),
        )
        val a = NowPlaying.actions(d)
        assertEquals(1049455L, a)
        assertEquals(NowPlaying.SKIP_TO_NEXT, a and NowPlaying.SKIP_TO_NEXT)
        assertEquals(0L, a and NowPlaying.SKIP_TO_PREVIOUS)
        assertEquals(0L, NowPlaying.actions(dump()))
    }

    @Test fun audioGivesThePlayingAppsUid() {
        val d = """
  AudioPlaybackConfiguration piid:15 type:android.media.SoundPool u/pid:1000/3998 state:started attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_SONIFICATION flags=0x800 tags= bundle=null
  AudioPlaybackConfiguration piid:575 type:android.media.MediaPlayer u/pid:10045/21005 state:paused attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_UNKNOWN flags=0x800 tags= bundle=null
  AudioPlaybackConfiguration piid:600 type:android.media.AudioTrack u/pid:10050/22000 state:started attr:AudioAttributes: usage=USAGE_ASSISTANCE_SONIFICATION content=CONTENT_TYPE_SONIFICATION flags=0x800 tags= bundle=null
  AudioPlaybackConfiguration piid:623 type:android.media.AudioTrack u/pid:10082/27478 state:started attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_MOVIE flags=0x800 tags= bundle=null
"""
        // Android's own uid and a sound that isn't media don't count; a playing app wins over a paused one.
        assertEquals(10082 to true, NowPlaying.audio(d))
        assertEquals(10045 to false, NowPlaying.audio(d.lines().take(3).joinToString("\n")))
        assertEquals(null, NowPlaying.audio(""))
    }

    @Test fun aTitleKeepsItsOwnCommas() {
        val d = dump(session("org.jellyfin.androidtv", "2", "metadata: size=4, description=Dune, Part Two, Jellyfin, null"))
        assertEquals(NowPlaying("org.jellyfin.androidtv", "Dune, Part Two", false), NowPlaying.parse(d))
    }

    @Test fun newerAndroidNamesTheStateAndOlderLeavesOutTheSpace() {
        val d = dump(session("com.netflix.ninja", "PLAYING(3)", "metadata:size=0, description=null, null, null"))
        assertEquals(NowPlaying("com.netflix.ninja", null, true), NowPlaying.parse(d))
    }

    @Test fun thePlayingSessionWinsOverAPausedOneAboveIt() {
        val d = dump(
            session("com.spotify.tv.android", "2", "metadata: size=3, description=Song, Artist, null"),
            session("com.google.android.youtube.tv", "6", "metadata: size=5, description=Video, null, null"),
        )
        assertEquals(NowPlaying("com.google.android.youtube.tv", "Video", true), NowPlaying.parse(d))
    }

    @Test fun stoppedOrNoSessionsIsNothing() {
        assertNull(NowPlaying.parse(dump(session("com.netflix.ninja", "1", "metadata: size=5, description=Show, null, null"))))
        assertNull(NowPlaying.parse(dump()))
        assertNull(NowPlaying.parse(""))
    }
}
