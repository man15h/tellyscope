// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Base64
import kotlin.time.Duration.Companion.seconds

/**
 * The cover art of what the TV plays, read on the TV by the helper dex (`app/src/helper`, `Art`):
 * push it, run it once with `app_process` as the shell user, delete it whatever happens, as
 * [LabelHelper] does. [dex] is the helper jar bundled in the app's assets.
 */
class ArtHelper(private val session: AdbSession, private val dex: ByteArray) {

    /**
     * The JPEG [packageName]'s media session shows as its art. Null when the app sends none, or the
     * helper couldn't run (push refused, `app_process` blocked, a run past [TIMEOUT]): the player
     * keeps the app's icon.
     */
    suspend fun read(packageName: String): ByteArray? {
        if (!Actions.PACKAGE.matches(packageName)) return null // it goes into a shell line
        return try {
            session.push(dex, PATH)
            val out = withTimeoutOrNull(TIMEOUT) {
                session.shell("CLASSPATH=$PATH app_process / $MAIN $packageName 2>/dev/null; rm -f $PATH").output
            }
            out?.let(::parse)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            // The shell line removes it too; this covers a run that never got that far.
            withContext(NonCancellable) { runCatching { session.shell("rm -f $PATH") } }
        }
    }

    companion object {
        const val PATH = "/data/local/tmp/tellyscope-art.jar"
        const val MAIN = "app.tellyscope.helper.Art"
        /**
         * Android 10, the first where the shell may read other apps' media sessions: STATUS_BAR_SERVICE
         * on 10 and 11, MEDIA_CONTENT_CONTROL from 12. Older, the helper would only throw, so it isn't run.
         */
        const val MIN_SDK = 29
        /** A VM start on a slow TV, as [KeyHelper.START_TIMEOUT]; past it the icon stays. */
        val TIMEOUT = 15.seconds

        /** The helper's one line of base64; null for none, or anything that doesn't decode. */
        fun parse(output: String): ByteArray? =
            output.trim().takeIf { it.isNotEmpty() }?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }
    }
}
