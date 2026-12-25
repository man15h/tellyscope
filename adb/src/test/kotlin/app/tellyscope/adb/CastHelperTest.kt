// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CastHelperTest {
    private val dex = byteArrayOf(1, 2, 3)

    @Test fun pushesRunsWithTheScreenSizeAndHandsOverThePipe() = runBlocking {
        val sh = FakeShell(mapOf("wm size" to ok("Physical size: 1920x1080\n"))).apply { execOutput = "ready\n" }
        assertIs<MirrorStart.Open>(CastHelper(sh, dex).start())
        assertContentEquals(dex, sh.pushed[CastHelper.PATH])
        assertEquals(listOf("CLASSPATH=${CastHelper.PATH} app_process / ${CastHelper.MAIN} ${CastHelper.PATH} 1920 1080 2>&1; rm -f ${CastHelper.PATH}"), sh.execs)
    }

    @Test fun aVendorLibrarysLinesBeforeReadyAreSkipped() = runBlocking<Unit> {
        // What a MediaTek TV's graphics library prints to stdout as the helper starts.
        val sh = FakeShell().apply { execOutput = "Init wrapper sys mutex successful. Pid:26047\nopen mma dev failed\nready\n" }
        assertIs<MirrorStart.Open>(CastHelper(sh, dex).start())
    }

    @Test fun aLineAfterReadyIsNotTheEnd() = runBlocking {
        val sh = FakeShell().apply { execOutput = "ready\nopen mma dev failed\n" }
        val pipe = assertIs<MirrorStart.Open>(CastHelper(sh, dex).start()).pipe
        assertFalse(pipe.stdout.exhausted())
        pipe.awaitEnd()
        assertTrue(pipe.stdout.exhausted())
    }

    @Test fun whatItPrintedInsteadOfReadyIsKeptForAReport() = runBlocking {
        val sh = FakeShell().apply { execOutput = "line 1\nline 2\n\nline 3\nline 4\nline 5\nException in thread \"main\" java.lang.UnsatisfiedLinkError\n" }
        val r = assertIs<MirrorStart.NoAnswer>(CastHelper(sh, dex).start())
        assertEquals(listOf("line 2", "line 3", "line 4", "line 5", "Exception in thread \"main\" java.lang.UnsatisfiedLinkError"), r.said)
    }

    @Test fun anOverriddenSizeIsWhatShows() {
        assertEquals(1280 to 720, CastHelper.screenSize("Physical size: 1920x1080\nOverride size: 1280x720\n"))
        assertEquals(null, CastHelper.screenSize(""))
    }

    @Test fun aTvBeforeAndroid10IsTooOld() = runBlocking {
        val sh = FakeShell().apply { execOutput = "old\n" }
        assertEquals(MirrorStart.TooOld, CastHelper(sh, dex).start())
        assertTrue(sh.execClosed)
    }

    @Test fun aHelperThatCantRunIsNoAnswerAndLeavesNothing() = runBlocking {
        val sh = FakeShell()
        assertEquals(MirrorStart.NoAnswer(), CastHelper(sh, dex).start())
        assertTrue(sh.ran.contains("rm -f ${CastHelper.PATH}"))
    }
}
