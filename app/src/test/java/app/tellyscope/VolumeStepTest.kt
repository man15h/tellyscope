// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import app.tellyscope.adb.AdbPipe
import app.tellyscope.adb.AdbSession
import app.tellyscope.adb.RemoteEntry
import app.tellyscope.adb.RemoteKey
import app.tellyscope.adb.ShellResult
import app.tellyscope.adb.TvFolder
import app.tellyscope.data.AdbDeviceSource
import app.tellyscope.data.ConnectResult
import app.tellyscope.data.ScanHit
import app.tellyscope.data.ScanKind
import app.tellyscope.data.UiTextException
import java.io.File
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Sink
import okio.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import app.tellyscope.adb.ConnectResult as AdbConnectResult

/** A TV with 100 volume steps and no key helper, so every volume key is an `input keyevent`. */
private class HundredSteps : AdbSession {
    val keys: MutableList<String> = Collections.synchronizedList(mutableListOf())

    override suspend fun shell(command: String): ShellResult = when {
        command.startsWith("dumpsys audio") -> ShellResult("- STREAM_MUSIC:\n   Muted: false\n   Min: 0\n   Max: 100\n", 0)
        command.startsWith("input keyevent") -> ShellResult("", 0).also { keys += command }
        else -> ShellResult("", 0)
    }

    override suspend fun push(bytes: ByteArray, remotePath: String) = Unit
    override suspend fun reboot() = Unit
    override suspend fun exec(command: String): AdbPipe = throw IOException("no exec")
    override fun install(source: Source, size: Long, vararg options: String) = Unit
    override fun installMultiple(apks: List<File>, vararg options: String) = Unit
    override fun push(source: Source, remotePath: String, mode: Int, lastModifiedMs: Long) = Unit
    override fun pull(sink: Sink, remotePath: String) = Unit
    override fun list(remoteDir: String) = emptyList<RemoteEntry>()
    override fun close() = Unit
}

/** A volume tap moves the TV one step (#491); holding the key moves a fifteenth of the range each repeat. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VolumeStepTest {
    private val tv = HundredSteps()
    private val source = AdbDeviceSource(RuntimeEnvironment.getApplication(), connector = { _, _ ->
        AdbConnectResult.Online(tv)
    }, fetch = { throw IOException("offline $it") })

    private suspend fun connected() {
        assertTrue(source.connect(ScanHit("tv", 5555, ScanKind.Classic, "tv", null)) is ConnectResult.Online)
        // The link opens its session on its own coroutine: wait for it, as ResetCancelTest does.
        withTimeout(10_000) {
            while (runCatching { source.files("tv", TvFolder.DOWNLOAD) }.exceptionOrNull() is UiTextException) delay(20)
        }
        tv.keys.clear()
    }

    @Test fun aTapMovesOneStep() = runBlocking {
        connected()
        assertTrue(source.press("tv", RemoteKey.VOLUME_UP))
        assertEquals(listOf("input keyevent 24"), tv.keys.toList())
        source.forget("tv")
    }

    @Test fun aHeldKeyMovesAFifteenthOfTheRangeEachRepeat() = runBlocking {
        connected()
        assertTrue(source.repeat("tv", RemoteKey.VOLUME_DOWN))
        assertEquals(List(7) { "input keyevent 25" }, tv.keys.toList())
        source.forget("tv")
    }
}
