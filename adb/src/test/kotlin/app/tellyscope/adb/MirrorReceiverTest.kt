// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** runBlocking, not runTest: the receiver's socket is read on Dispatchers.IO, and runTest's virtual clock would fire the start timeout first. */
class MirrorReceiverTest {
    private val apk = File(createTempDirectory("mirror").toFile(), "mirror-receiver.apk").apply { writeBytes(ByteArray(4_000) { it.toByte() }) }
    private val info = ApkInfo(MirrorReceiver.PACKAGE, 2, "2")
    private val token = "0123456789abcdef0123456789abcdef"
    private val tvApk = "/data/app/~~x/app.tellyscope.mirror-1/base.apk"
    private val ours = ByteArray(MirrorReceiver.NONCE) { 7 }

    /** The receiver as it should be: proves [key] over the phone's nonce and [ours], then answers the phone's proof with [verdict]. */
    private fun receiver(key: String = token, verdict: Int = 1): (ByteArray) -> ByteArray = { written ->
        val phone = written.copyOfRange(MirrorReceiver.MAGIC.length, MirrorReceiver.MAGIC.length + MirrorReceiver.NONCE)
        ours + MirrorReceiver.proof(key, MirrorReceiver.RECEIVER, phone, ours) + byteArrayOf(verdict.toByte())
    }

    /** A TV that has the receiver at [tvApk], with [bytes] in it. */
    private fun tvWith(bytes: ByteArray) = FakeShell(mapOf("pm path" to ok("package:$tvApk\n"), "pm uninstall" to ok("Success\n"))).apply {
        transfer.files[tvApk] = bytes
    }

    @Test fun installsWhenMissingThenStartsAndProvesTheToken() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += receiver()
        val r = MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token)
        assertIs<MirrorStart.Open>(r)
        assertEquals(1, sh.transfer.installs.size)
        // The socket is this cast's own, named in the start and connected to by the same name.
        val socket = Regex("--es socket (tellyscope-mirror-[0-9a-f]{32})").find(sh.ran.single { it.startsWith("am start") })!!.groupValues[1]
        assertTrue(sh.ran.any { it.startsWith("am start -n app.tellyscope.mirror/.MirrorActivity --es token $token --es socket $socket") })
        assertEquals(listOf("localabstract:$socket"), sh.connects)
        // The magic and the phone's nonce, then its proof over both nonces; never the token itself.
        val sent = sh.socketInput.readByteArray()
        assertEquals(MirrorReceiver.MAGIC.length + MirrorReceiver.NONCE + MirrorReceiver.PROOF, sent.size)
        assertEquals(MirrorReceiver.MAGIC, sent.copyOfRange(0, 4).decodeToString())
        val phone = sent.copyOfRange(4, 4 + MirrorReceiver.NONCE)
        assertContentEquals(MirrorReceiver.proof(token, MirrorReceiver.PHONE, phone, ours), sent.copyOfRange(4 + MirrorReceiver.NONCE, sent.size))
    }

    @Test fun keepsTheTvsCopyWhenItIsTheBundledOne() = runBlocking {
        val sh = tvWith(apk.readBytes())
        sh.socketAnswers += receiver()
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertTrue(sh.transfer.installs.isEmpty())
        assertTrue(sh.ran.none { it.startsWith("pm uninstall") })
    }

    @Test fun replacesAnyOtherCopy() = runBlocking {
        // Older, another build's key, or another app under the name: all differ from the bundled bytes.
        val sh = tvWith(ByteArray(4_000))
        sh.socketAnswers += receiver()
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        val uninstall = sh.ran.indexOfFirst { it.startsWith("pm uninstall app.tellyscope.mirror") }
        assertTrue(uninstall >= 0)
        assertTrue(uninstall < sh.ran.indexOfFirst { it.startsWith("am start") })
        assertEquals(1, sh.transfer.installs.size)
    }

    @Test fun aCopyThatCantBeReadIsReplaced() = runBlocking {
        val sh = FakeShell(mapOf("pm path" to ok("package:$tvApk\n"), "pm uninstall" to ok("Success\n")))
        sh.socketAnswers += receiver()
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertEquals(1, sh.transfer.installs.size)
    }

    @Test fun waitsForTheReceiverToListen() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += listOf(null, null, receiver())
        // Two retries 250 ms apart: well inside this wait.
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 3.seconds).start(apk, info, token))
        assertEquals(3, sh.connects.size)
    }

    @Test fun aRunningReceiverGetsTimeToTakeTheNewToken() = runBlocking {
        val sh = FakeShell()
        sh.socketAnswers += listOf(receiver(key = "f".repeat(32)), receiver())
        assertIs<MirrorStart.Open>(MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertTrue(sh.socketClosed)
        assertEquals(2, sh.connects.size)
    }

    @Test fun somethingElseOnTheSocketGetsNoProof() = runBlocking {
        val sh = FakeShell()
        // Answers 1 straight away, as a squatter that doesn't know the token would.
        repeat(10) { sh.socketAnswers += { _: ByteArray -> ByteArray(MirrorReceiver.NONCE + MirrorReceiver.PROOF) + byteArrayOf(1) } }
        assertEquals(MirrorStart.NoAnswer(), MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
        assertEquals(MirrorReceiver.MAGIC.length + MirrorReceiver.NONCE.toLong(), sh.socketInput.size)
    }

    @Test fun aProofRefusedUntilTheEndIsNoAnswer() = runBlocking {
        val sh = FakeShell()
        repeat(10) { sh.socketAnswers += receiver(verdict = 0) }
        assertEquals(MirrorStart.NoAnswer(), MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
    }

    @Test fun aReceiverThatNeverListensTimesOut() = runBlocking {
        val sh = FakeShell()
        assertEquals(MirrorStart.NoAnswer(), MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token))
    }

    @Test fun aRefusedInstallStopsBeforeStarting() = runBlocking {
        val sh = FakeShell()
        sh.transfer.installFails = IllegalStateException("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures differ]")
        val r = MirrorReceiver(sh, startTimeout = 500.milliseconds).start(apk, info, token)
        assertEquals(InstallRefusal.SIGNATURE, assertIs<MirrorStart.NotInstalled>(r).refused.reason)
        assertTrue(sh.ran.none { it.startsWith("am start") })
    }
}
