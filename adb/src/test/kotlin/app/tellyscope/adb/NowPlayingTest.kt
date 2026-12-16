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
