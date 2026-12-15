// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CastHelperTest {
    private val dex = byteArrayOf(1, 2, 3)

    @Test fun pushesRunsAndHandsOverThePipe() = runBlocking {
        val sh = FakeShell().apply { execOutput = "ready\n" }
        assertIs<MirrorStart.Open>(CastHelper(sh, dex).start())
        assertContentEquals(dex, sh.pushed[CastHelper.PATH])
        assertEquals(listOf("CLASSPATH=${CastHelper.PATH} app_process / ${CastHelper.MAIN} ${CastHelper.PATH} 2>/dev/null; rm -f ${CastHelper.PATH}"), sh.execs)
    }

    @Test fun aTvBeforeAndroid10IsTooOld() = runBlocking {
        val sh = FakeShell().apply { execOutput = "old\n" }
        assertEquals(MirrorStart.TooOld, CastHelper(sh, dex).start())
        assertTrue(sh.execClosed)
    }

    @Test fun aHelperThatCantRunIsNoAnswerAndLeavesNothing() = runBlocking {
        val sh = FakeShell()
        assertEquals(MirrorStart.NoAnswer, CastHelper(sh, dex).start())
        assertTrue(sh.ran.contains("rm -f ${CastHelper.PATH}"))
    }
}
