// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import okio.Buffer
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

sealed interface MirrorStart {
    /** The receiver proved it holds the token, and took the phone's proof: [pipe] carries the stream (see `MirrorActivity` in :receiver for its layout). */
    class Open(val pipe: AdbPipe) : MirrorStart
    /** The TV wouldn't install the receiver. */
    data class NotInstalled(val refused: InstallResult.Refused) : MirrorStart
    /** The receiver didn't start, or never answered on its socket; [said] is the TV side's last lines, for a report. */
    data class NoAnswer(val said: List<String> = emptyList()) : MirrorStart
    /** The TV is older than Android 10, where the Play build's helper can't draw ([CastHelper]). */
    data object TooOld : MirrorStart
}

/**
 * The TV side of phone mirroring: the receiver app (`:receiver`, bundled in the phone app), installed
 * from [apk] unless the TV's copy is that same file, then started with a one-time [token] and socket
 * name and reached through ADB's `localabstract:` service. Nothing opens a port on the Wi-Fi, and the token never
 * crosses the socket: each side proves it holds it, so whatever else answers there gets nothing.
 */
class MirrorReceiver(private val session: AdbSession, private val startTimeout: Duration = START_TIMEOUT) {

    suspend fun start(apk: File, info: ApkInfo, token: String, onProgress: (Progress) -> Unit = {}): MirrorStart {
        require(info.packageName == PACKAGE) { "not the receiver: ${info.packageName}" }
        require(TOKEN.matches(token)) { "token must be 32 hex digits" }
        val path = installedPath()
        if (path == null || !sameFile(path, apk)) {
            // Older, signed by the other build's key (alpha and release differ), or another app under its name:
            // gone first, so the install can't be refused for its signature.
            if (path != null) remove()
            val r = Sideload(session).install(listOf(apk), info, allowDowngrade = false, onProgress = onProgress)
            if (r is InstallResult.Refused) return MirrorStart.NotInstalled(r)
        }
        // A socket name of this cast's own, so nothing can bind it ahead of the receiver and relay the stream.
        // Both are hex only, so they need no quoting.
        val socket = SOCKET + "-" + ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        session.shell("am start -n $PACKAGE/$ACTIVITY --es token $token --es socket $socket 2>&1")
        return withTimeoutOrNull(startTimeout) { open(token, socket) } ?: MirrorStart.NoAnswer()
    }

    /** Takes the receiver off the TV. It's an app Tellyscope installed, so a plain uninstall. */
    suspend fun remove(): Boolean = "Success" in session.shell("pm uninstall $PACKAGE 2>&1").output

    /** Where the TV keeps the receiver's APK, or null when it has none. */
    private suspend fun installedPath(): String? =
        session.shell("pm path $PACKAGE 2>/dev/null").output.lineSequence()
            .map { it.trim() }.firstOrNull { it.startsWith("package:") }?.removePrefix("package:")

    /** Whether the TV's APK at [path] is [apk], byte for byte. A copy that can't be read counts as different. */
    private suspend fun sameFile(path: String, apk: File): Boolean = try {
        runInterruptible(Dispatchers.IO) { Buffer().also { session.pull(it, path) }.readByteArray().contentEquals(apk.readBytes()) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /**
     * Tries the socket until the receiver is up: it binds only once its picture is on screen. The phone sends
     * a nonce, the receiver answers with its own and its proof of the token over both, and only then does
     * the phone send its proof and get 1 back. A receiver still running from before proves an old token for
     * a moment, until the new start hands it this one; anything else holding the socket never proves it.
     */
    private suspend fun open(token: String, socket: String): MirrorStart {
        while (true) {
            var pipe: AdbPipe? = null
            try {
                val p = session.connect("localabstract:$socket").also { pipe = it }
                val answer = runInterruptible(Dispatchers.IO) {
                    val ours = ByteArray(NONCE).also(SecureRandom()::nextBytes)
                    p.stdin.writeUtf8(MAGIC).write(ours).flush()
                    val theirs = p.stdout.readByteArray(NONCE.toLong())
                    val shown = p.stdout.readByteArray(PROOF.toLong())
                    if (!MessageDigest.isEqual(shown, proof(token, RECEIVER, ours, theirs))) return@runInterruptible 0
                    p.stdin.write(proof(token, PHONE, ours, theirs)).flush()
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
            } catch (_: IllegalStateException) {
                // Kadb's way of saying the same, on some links.
                pipe?.close()
            }
            delay(RETRY)
        }
    }

    companion object {
        const val PACKAGE = "app.tellyscope.mirror"
        const val ACTIVITY = ".MirrorActivity"
        /** The start of every cast's socket name; the rest is random. */
        const val SOCKET = "tellyscope-mirror"
        const val MAGIC = "TSM2"
        private val TOKEN = Regex("[0-9a-f]{32}")
        const val NONCE = 16
        const val PROOF = 32
        const val RECEIVER = "receiver"
        const val PHONE = "phone"

        /** HMAC-SHA256 under the token of [role], then the phone's nonce and the receiver's. The receiver does the same. */
        fun proof(token: String, role: String, phoneNonce: ByteArray, receiverNonce: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(token.toByteArray(Charsets.US_ASCII), "HmacSHA256"))
                update(role.toByteArray(Charsets.US_ASCII))
                update(phoneNonce)
                doFinal(receiverNonce)
            }
        /** A slow TV's app start, as for the helpers. */
        val START_TIMEOUT = 15.seconds
        private val RETRY = 250.milliseconds
    }
}
