// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** runBlocking, not runTest: the receiver's socket is read on Dispatchers.IO, and runTest's virtual clock would fire the start timeout first. */
class MirrorReceiverTest {
    private val apk = File(createTempDirectory("mirror").toFile(), "mirror-receiver.apk").apply { writeBytes(ByteArray(4_000)) }
    private val info = ApkInfo(MirrorReceiver.PACKAGE, 2, "2")
    private val token = "0123456789abcdef0123456789abcdef"

    private fun installed(code: Int) = ShellResult(
        "Packages:\n  Package [${MirrorReceiver.PACKAGE}] (1a):\n    versionCode=$code minSdk=21\n    versionName=$code\n",
        0,
    )

    @Test fun installsWhenMissingThenStartsAndSendsTheToken() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += byteArrayOf(1)
        val r = MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token)
        assertIs<MirrorStart.Open>(r)
        assertEquals(1, sh.transfer.installs.size)
        assertTrue(sh.ran.any { it.startsWith("am start -n app.tellyscope.mirror/.MirrorActivity --es token $token") })
        assertEquals(listOf("localabstract:tellyscope-mirror"), sh.connects)
        assertEquals("TSM1$token", sh.socketInput.readUtf8())
    }

    @Test fun keepsTheTvsCopyWhenItIsCurrent() = runBlocking {
        val sh = FakeShell(mapOf("dumpsys package" to installed(2)))
        sh.socketAnswers += byteArrayOf(1)
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertTrue(sh.transfer.installs.isEmpty())
    }

    @Test fun updatesAnOlderCopy() = runBlocking {
        val sh = FakeShell(mapOf("dumpsys package" to installed(1)))
        sh.socketAnswers += byteArrayOf(1)
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertEquals(listOf("-r"), sh.transfer.installs.single().second)
    }

    @Test fun waitsForTheReceiverToListen() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += listOf(null, null, byteArrayOf(1))
        // Two retries 250 ms apart: well inside this wait.
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 3.seconds).start(apk, info, token))
        assertEquals(3, sh.connects.size)
    }

    @Test fun aRunningReceiverGetsTimeToTakeTheNewToken() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += listOf(byteArrayOf(0), byteArrayOf(1))
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertTrue(sh.socketClosed)
        assertEquals(2, sh.connects.size)
    }

    @Test fun aTokenRefusedUntilTheEndIsNoAnswer() = runBlocking {
        val sh = FakeShell()
        repeat(10) { sh.socketAnswers += byteArrayOf(0) }
        assertEquals(MirrorStart.NoAnswer, MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
    }

    @Test fun aReceiverThatNeverListensTimesOut() = runBlocking {
        val sh = FakeShell()
        assertEquals(MirrorStart.NoAnswer, MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
    }

    @Test fun aRefusedInstallStopsBeforeStarting() = runBlocking {
        val sh = FakeShell()
        sh.transfer.installFails = IllegalStateException("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures differ]")
        val r = MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token)
        assertEquals(InstallRefusal.SIGNATURE, assertIs<MirrorStart.NotInstalled>(r).refused.reason)
        assertTrue(sh.ran.none { it.startsWith("am start") })
    }
}
