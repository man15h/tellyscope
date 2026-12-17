// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.flow.count
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** runBlocking, not runTest, as in [KeyHelperTest]: the reads run on a real IO thread under a real timeout. */
class SessionWatchTest {
    private val dex = byteArrayOf(1, 2, 3)

    @Test fun eachChangeLineIsAChangeAndTheJarGoes() = runBlocking {
        val sh = FakeShell().apply { execOutput = "ready\nc\nsomething else\nc\n" }
        assertEquals(2, SessionWatch(sh, dex).changes().count())
        assertContentEquals(dex, sh.pushed[SessionWatch.PATH])
        assertTrue(sh.execs.single().contains("app_process / ${SessionWatch.MAIN} ${SessionWatch.PATH}"))
        assertTrue(sh.execClosed)
        assertEquals("rm -f ${SessionWatch.PATH}", sh.ran.last())
    }

    @Test fun aHelperThatDoesNotStartGivesNothing() = runBlocking {
        // No "ready": a TV that blocks app_process prints nothing, or an error.
        assertEquals(0, SessionWatch(FakeShell().apply { execOutput = "c\n" }, dex).changes().count())
        val refused = FakeShell()
        assertEquals(0, SessionWatch(refused, dex).changes().count())
        assertEquals("rm -f ${SessionWatch.PATH}", refused.ran.last())
    }

    @Test fun controlWaitsForARunningHelper() = runBlocking {
        // Not collected, nothing runs: the caller presses the key instead.
        val sh = FakeShell().apply { execOutput = "ready\n" }
        assertFalse(SessionWatch(sh, dex).control("com.spotify.tv.android", RemoteKey.PLAY_PAUSE))
        assertTrue(sh.execs.isEmpty())
    }
}
