// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

/**
 * What the TV is playing, from its media sessions: the app ([packageName]), a [title] when the app
 * gives one, and whether it's [playing] or paused. Nothing else is read here: no length, and the cover
 * art comes from [ArtHelper].
 */
data class NowPlaying(val packageName: String, val title: String?, val playing: Boolean) {
    companion object {
        /** `dumpsys media_session`, which the shell user may read on every Android TV and Fire TV. */
        const val COMMAND = "dumpsys media_session 2>/dev/null"

        /**
         * The session that's playing, or else the first one paused; null when none is either. Sessions
         * are listed most recent first, so a paused app behind the one playing never wins.
         */
        fun parse(dump: String): NowPlaying? {
            val sessions = SESSION.split(dump).drop(1).mapNotNull(::session)
            return sessions.firstOrNull { it.playing } ?: sessions.firstOrNull()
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
            return NowPlaying(pkg, title(block), playing)
        }

        /**
         * The title from `description=`, which is the title, subtitle and description joined by
         * `", "`. A title can hold a comma itself, so everything before the last two parts is the title.
         */
        private fun title(block: String): String? {
            val m = METADATA.find(block) ?: return null
            if (m.groupValues[1].toIntOrNull() == 0) return null
            val parts = m.groupValues[2].trimEnd().split(", ")
            return parts.dropLast(2).ifEmpty { parts.take(1) }.joinToString(", ").takeUnless { it.isBlank() || it == "null" }
        }

        /** Each session starts with its owner; the stack's header comes before the first. */
        private val SESSION = Regex("""(?m)^\s*ownerPid=""")
        private val PACKAGE = Regex("""(?m)^\s*package=([A-Za-z0-9_.]+)""")
        /** `state=3`, or `state=PLAYING(3)` on newer Android. */
        private val STATE = Regex("""state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)""")
        /** `metadata: size=5, description=…`; Android 8 leaves out the space. */
        private val METADATA = Regex("""(?m)^\s*metadata:\s*size=(\d+), description=(.*)$""")

        private const val PAUSED = 2
        /** Playing, fast-forwarding, rewinding, buffering, and skipping to the previous, next or a queue item. */
        private val PLAYING = setOf(3, 4, 5, 6, 9, 10, 11)
    }
}
