// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The moments what the TV plays changes, from the helper dex (`app/src/helper`, `Watch`) kept
 * running on the TV while the Remote is open, so the player reads the TV then rather than waiting
 * for its next read. [dex] is the helper jar bundled in the app's assets. While it runs, [control]
 * plays, pauses and skips an app behind the one in front.
 */
class SessionWatch(private val session: AdbSession, private val dex: ByteArray) {
    @Volatile private var running: AdbPipe? = null

    /**
     * One item per change. Ends when the helper can't start (push refused, `app_process` blocked,
     * no `ready` within [KeyHelper.START_TIMEOUT]) or stops; the player's own reads carry on either way.
     * Collecting it keeps the helper up; cancelling ends it.
     */
    fun changes(): Flow<Unit> = flow {
        var pipe: AdbPipe? = null
        try {
            session.push(dex, PATH)
            val p = session.exec("CLASSPATH=$PATH app_process / $MAIN $PATH 2>/dev/null; rm -f $PATH")
            pipe = p
            val first = withTimeoutOrNull(KeyHelper.START_TIMEOUT) { runInterruptible(Dispatchers.IO) { p.stdout.readUtf8Line() } }
            if (first != KeyHelper.READY) return@flow
            running = p
            while (true) {
                val line = runInterruptible(Dispatchers.IO) { p.stdout.readUtf8Line() } ?: break
                if (line == CHANGED) emit(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A helper that fails leaves the player to its own reads.
        } finally {
            running = null
            // Closing its stdin ends the helper; the shell line removes the jar, and this covers a run that never got that far.
            runCatching { pipe?.close() }
            withContext(NonCancellable) { runCatching { session.shell("rm -f $PATH") } }
        }
    }

    /**
     * Play/Pause, Next or Previous ([key]) to [packageName]'s media session, through the helper while
     * [changes] is collected. False when it isn't running, or for any other key, so the caller sends the key.
     */
    suspend fun control(packageName: String, key: RemoteKey): Boolean {
        if (key != RemoteKey.PLAY_PAUSE && key != RemoteKey.NEXT && key != RemoteKey.PREVIOUS) return false
        if (!Actions.PACKAGE.matches(packageName)) return false
        val p = running ?: return false
        return try {
            runInterruptible(Dispatchers.IO) { p.stdin.writeUtf8("${key.code} $packageName\n").flush() }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val PATH = "/data/local/tmp/tellyscope-watch.jar"
        const val MAIN = "app.tellyscope.helper.Watch"
        const val CHANGED = "c"
        /** Reads the sessions as [ArtHelper] does, so not before Android 10. */
        const val MIN_SDK = ArtHelper.MIN_SDK
    }
}
