// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The TV side of Cast in the Play build: the helper dex (`app/src/helper`, `Cast`) run as the shell user,
 * so nothing is installed on the TV. Its stdin is the stream, in the receiver's packet layout, so there is
 * no socket or token: only this phone holds that pipe. [dex] is the helper jar bundled in the app's assets.
 */
class CastHelper(private val session: AdbSession, private val dex: ByteArray, private val startTimeout: Duration = START_TIMEOUT) {

    suspend fun start(): MirrorStart {
        var p: AdbPipe? = null
        // What it printed instead of an answer, the last few lines: for a report, when it doesn't start.
        val said = ArrayDeque<String>()
        try {
            // A bare app_process has no display to ask, so the size comes from `wm size`.
            val size = screenSize(session.shell("wm size").output)?.let { (w, h) -> " $w $h" }.orEmpty()
            session.push(dex, PATH)
            val started = session.exec("CLASSPATH=$PATH app_process / $MAIN $PATH$size 2>&1; rm -f $PATH")
            p = started
            // A vendor's graphics library may print its own lines first, as MediaTek's does: skip to ours.
            val first = withTimeoutOrNull(startTimeout) {
                runInterruptible(Dispatchers.IO) {
                    generateSequence { started.stdout.readUtf8Line() }.firstOrNull { line ->
                        (line == READY || line == OLD).also { ours ->
                            if (!ours && line.isNotBlank()) synchronized(said) {
                                said.addLast(line)
                                if (said.size > SAID_LINES) said.removeFirst()
                            }
                        }
                    }
                }
            }
            when (first) {
                READY -> return MirrorStart.Open(started)
                OLD -> {
                    started.close()
                    return MirrorStart.TooOld
                }
            }
        } catch (e: CancellationException) {
            p?.close()
            throw e
        } catch (_: Exception) {
            // Push refused, app_process blocked by the OEM, or the link went: it didn't start.
        }
        p?.close()
        // The shell line removes it too; this covers a run that never got that far.
        withContext(NonCancellable) { runCatching { session.shell("rm -f $PATH") } }
        return MirrorStart.NoAnswer(synchronized(said) { said.toList() })
    }

    companion object {
        const val PATH = "/data/local/tmp/tellyscope-cast.jar"
        const val MAIN = "app.tellyscope.helper.Cast"
        const val READY = "ready"
        const val OLD = "old"
        const val SAID_LINES = 5
        /** A VM start on a slow TV, as for the other helpers. */
        val START_TIMEOUT = 15.seconds

        /** `wm size`: "Physical size: 1920x1080", then "Override size: …" when one is set, which is what shows. */
        fun screenSize(out: String): Pair<Int, Int>? =
            Regex("""(\d+)x(\d+)""").findAll(out).lastOrNull()?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    }
}
