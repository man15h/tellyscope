// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

sealed interface MirrorStart {
    /** The receiver took the token: [pipe] carries the stream (see `MirrorActivity` in :receiver for its layout). */
    class Open(val pipe: AdbPipe) : MirrorStart
    /** The TV wouldn't install the receiver. */
    data class NotInstalled(val refused: InstallResult.Refused) : MirrorStart
    /** The receiver didn't start, or never answered on its socket. */
    data object NoAnswer : MirrorStart
}

/**
 * The TV side of phone mirroring: the receiver app (`:receiver`, bundled in the phone app), installed
 * or updated from [apk] when the TV's copy is missing or older, then started with a one-time [token]
 * and reached through ADB's `localabstract:` service. Nothing opens a port on the Wi-Fi.
 */
class MirrorReceiver(private val session: AdbSession, private val startTimeout: Duration = START_TIMEOUT) {

    suspend fun start(apk: File, info: ApkInfo, token: String, onProgress: (Progress) -> Unit = {}): MirrorStart {
        require(info.packageName == PACKAGE) { "not the receiver: ${info.packageName}" }
        require(TOKEN.matches(token)) { "token must be 32 hex digits" }
        val sideload = Sideload(session)
        val have = sideload.installed(PACKAGE)
        if (have == null || have.versionCode < info.versionCode) {
            val r = sideload.install(listOf(apk), info, allowDowngrade = false, onProgress = onProgress)
            if (r is InstallResult.Refused) return MirrorStart.NotInstalled(r)
        }
        // The token is hex only (checked above), so it needs no quoting.
        session.shell("am start -n $PACKAGE/$ACTIVITY --es token $token 2>&1")
        return withTimeoutOrNull(startTimeout) { open(token) } ?: MirrorStart.NoAnswer
    }

    /** Takes the receiver off the TV. It's an app Tellyscope installed, so a plain uninstall. */
    suspend fun remove(): Boolean = "Success" in session.shell("pm uninstall $PACKAGE 2>&1").output

    /**
     * Tries the socket until the receiver is up: it binds only once its picture is on screen. A receiver
     * still running from before can answer 0 for a moment, until the new start hands it this token.
     */
    private suspend fun open(token: String): MirrorStart {
        while (true) {
            var pipe: AdbPipe? = null
            try {
                val p = session.connect("localabstract:$SOCKET").also { pipe = it }
                val answer = runInterruptible(Dispatchers.IO) {
                    p.stdin.writeUtf8(MAGIC).writeUtf8(token).flush()
                    p.stdout.readByte().toInt()
                }
                if (answer == 1) return MirrorStart.Open(p)
                p.close()
            } catch (e: CancellationException) {
                pipe?.close()
                throw e
            } catch (_: IOException) {
                // Not listening yet; a link that is gone fails every try, and the timeout ends it.
                pipe?.close()
            }
            delay(RETRY)
        }
    }

    companion object {
        const val PACKAGE = "app.tellyscope.mirror"
        const val ACTIVITY = ".MirrorActivity"
        const val SOCKET = "tellyscope-mirror"
        const val MAGIC = "TSM1"
        private val TOKEN = Regex("[0-9a-f]{32}")
        /** A slow TV's app start, as for the helpers. */
        val START_TIMEOUT = 15.seconds
        private val RETRY = 250.milliseconds
    }
}
