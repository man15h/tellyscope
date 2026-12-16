// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.adb

import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArtHelperTest {
    private val dex = byteArrayOf(1, 2, 3)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

    @Test fun pushesRunsAndDeletes() = runTest {
        val sh = FakeShell(mapOf("CLASSPATH=" to ok(Base64.getEncoder().encodeToString(jpeg) + "\n")))
        assertContentEquals(jpeg, ArtHelper(sh, dex).read("com.google.android.youtube.tv"))
        assertContentEquals(dex, sh.pushed[ArtHelper.PATH])
        val run = sh.ran.single { it.startsWith("CLASSPATH=") }
        assertTrue(run.contains("app_process / ${ArtHelper.MAIN} com.google.android.youtube.tv "))
        assertEquals("rm -f ${ArtHelper.PATH}", sh.ran.last())
    }

    @Test fun anAppWithNoArtIsNull() = runTest {
        assertNull(ArtHelper(FakeShell(mapOf("CLASSPATH=" to ok(""))), dex).read("com.netflix.ninja"))
    }

    @Test fun refusedPushIsNullAndStillCleansUp() = runTest {
        val sh = FakeShell().apply { failPush = IOException("read-only file system") }
        assertNull(ArtHelper(sh, dex).read("com.a.b"))
        assertEquals(listOf("rm -f ${ArtHelper.PATH}"), sh.ran)
    }

    @Test fun packageNamesNeverReachTheShellUnchecked() = runTest {
        val sh = FakeShell()
        assertNull(ArtHelper(sh, dex).read("x; reboot"))
        assertTrue(sh.ran.isEmpty())
    }

    @Test fun garbageIsNull() {
        assertNull(ArtHelper.parse("not base64!"))
    }
}
