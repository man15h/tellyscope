// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

/**
 * What the TV is playing, from its media sessions or its audio: the app ([packageName]), a [title] when the app
 * gives one, its [artist] when it names one, and whether it's [playing] or paused. [idle]: the app is in front with nothing to play,
 * for its Search. [previous] is false when the app says it doesn't take Previous. [behind]: on an idle or paused
 * app, the app playing or paused behind it, which the Remote shows as a second card. [away]: the app isn't
 * the one in front, so a key would miss it. Nothing else is read here: no length, and the cover art comes
 * from [ArtHelper].
 */
data class NowPlaying(
    val packageName: String,
    val title: String?,
    val playing: Boolean,
    val idle: Boolean = false,
    val previous: Boolean = true,
    val artist: String? = null,
    val behind: NowPlaying? = null,
    val away: Boolean = false,
) {
    companion object {
        /** `dumpsys media_session`, which the shell user may read on every Android TV and Fire TV. */
        const val COMMAND = "dumpsys media_session 2>/dev/null"
        /** The TV's audio players, one line each, from Android 8. */
        const val AUDIO_COMMAND = "dumpsys audio 2>/dev/null | grep AudioPlaybackConfiguration"

        /**
         * The app whose media audio plays, as its uid, and whether it plays or is paused; null for
         * none. For a player that tells its media session nothing (Jellyfin's video), where [parse]
         * finds nothing. A playing one wins over a paused one; Android's own uids (below 10000) never count.
         */
        fun audio(dump: String): Pair<Int, Boolean>? {
            val players = AUDIO.findAll(dump).mapNotNull { m ->
                val uid = m.groupValues[1].toIntOrNull()?.takeIf { it >= FIRST_APP_UID } ?: return@mapNotNull null
                when (m.groupValues[2]) {
                    "started" -> uid to true
                    "paused" -> uid to false
                    else -> null
                }
            }.toList()
            return players.firstOrNull { it.second } ?: players.firstOrNull()
        }

        /**
         * The `actions=` of the session that's playing, or else the first one paused: what its app
         * says it takes, as PlaybackState's flags, such as [SKIP_TO_NEXT]. 0 when nothing plays or it
         * doesn't say.
         */
        fun actions(dump: String): Long = pick(dump)?.second?.let { ACTIONS.find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L

        /**
         * False when Android would send a media key to another app than the one [actions] reads: its
         * media button app can stay one that stopped, such as YouTube after Spotify took over, and
         * a key sent there wakes it. True when the dump doesn't say.
         */
        fun keysReachPlayer(dump: String): Boolean {
            val button = BUTTON.find(dump) ?: return true
            return button.groupValues[1] == player(dump)
        }

        /** The app whose session [actions] reads, or null when nothing plays. */
        fun player(dump: String): String? = pick(dump)?.first?.packageName

        /**
         * Every app playing or paused, one each, most recent first as the TV lists its sessions, for
         * [Remote.nowPlaying] to pick from.
         */
        fun all(dump: String): List<NowPlaying> =
            SESSION.split(dump).drop(1).mapNotNull(::session).distinctBy { it.packageName }

        /** The apps with a media session in any state, idle ones too: the apps that play things. */
        fun sessionApps(dump: String): Set<String> =
            SESSION.split(dump).drop(1).mapNotNullTo(HashSet()) { PACKAGE.find(it)?.groupValues?.get(1) }

        /** The session [actions] reads, with its lines. */
        private fun pick(dump: String): Pair<NowPlaying, String>? {
            val sessions = SESSION.split(dump).drop(1).mapNotNull { b -> session(b)?.let { it to b } }
            return sessions.firstOrNull { it.first.playing } ?: sessions.firstOrNull()
        }

        /** One session's lines, from its `ownerPid=` to the next; null when it's neither playing nor paused. */
        private fun session(block: String): NowPlaying? {
            val pkg = PACKAGE.find(block)?.groupValues?.get(1) ?: return null
            val state = STATE.find(block)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val playing = when (state) {
                PAUSED -> false
                in PLAYING -> true
                else -> return null
            }
            val (title, artist) = description(block)
            // YouTube's home screen plays a preview through a session with no title, which says it plays
            // and ignores Pause: the app counts as open with nothing to play.
            if (title == null && pkg in PREVIEWS) return NowPlaying(pkg, null, playing = false, idle = true)
            // An app that lists no actions hasn't said, so Previous stays.
            val actions = ACTIONS.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            return NowPlaying(pkg, title, playing, previous = actions == 0L || actions and SKIP_TO_PREVIOUS != 0L, artist = artist)
        }

        /**
         * The title and artist from `description=`, which is the title, subtitle and description joined by
         * `", "`. A title can hold a comma itself, so everything before the last two parts is the title,
         * and the subtitle, the artist or channel, is the one before last.
         */
        private fun description(block: String): Pair<String?, String?> {
            val m = METADATA.find(block) ?: return null to null
            if (m.groupValues[1].toIntOrNull() == 0) return null to null
            val parts = m.groupValues[2].trimEnd().split(", ")
            fun String.named() = takeUnless { it.isBlank() || it == "null" }
            val title = parts.dropLast(2).ifEmpty { parts.take(1) }.joinToString(", ").named()
            return title to parts.takeIf { it.size >= 3 }?.let { it[it.size - 2].named() }
        }

        /** Apps whose session with no title is a home-screen preview, not something put on to play. */
        private val PREVIEWS = setOf("com.google.android.youtube.tv")

        /** `Media button session is com.spotify.tv.android/tag (userId=0)`, or `is null`. */
        private val BUTTON = Regex("""Media button session is ([A-Za-z0-9_.]+)""")
        /** Each session starts with its owner; the stack's header comes before the first. */
        private val SESSION = Regex("""(?m)^\s*ownerPid=""")
        private val PACKAGE = Regex("""(?m)^\s*package=([A-Za-z0-9_.]+)""")
        /** `state=3`, or `state=PLAYING(3)` on newer Android. */
        private val STATE = Regex("""state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)""")
        private val ACTIONS = Regex("""state=PlaybackState \{[^}]*\bactions=(\d+)""")
        /** `metadata: size=5, description=…`; Android 8 leaves out the space. */
        private val METADATA = Regex("""(?m)^\s*metadata:\s*size=(\d+), description=(.*)$""")

        /** `AudioPlaybackConfiguration piid:623 type:android.media.AudioTrack u/pid:10082/27478 state:started attr:AudioAttributes: usage=USAGE_MEDIA …` */
        private val AUDIO = Regex("""AudioPlaybackConfiguration piid:\d+ type:\S+ u/pid:(\d+)/\d+ state:(\w+) attr:AudioAttributes: usage=USAGE_MEDIA\b""")
        private const val FIRST_APP_UID = 10_000

        /** PlaybackState's flags for Previous and Next. */
        const val SKIP_TO_PREVIOUS = 16L
        const val SKIP_TO_NEXT = 32L

        private const val PAUSED = 2
        /** Playing, fast-forwarding, rewinding, buffering, and skipping to the previous, next or a queue item. */
        private val PLAYING = setOf(3, 4, 5, 6, 9, 10, 11)
    }
}
