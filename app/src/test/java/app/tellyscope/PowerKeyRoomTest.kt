// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import app.tellyscope.ui.cornersClear
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sleep and Power off sit in the corners over the D-pad only where they don't touch it. */
class PowerKeyRoomTest {
    @Test fun aFullSizePadLeavesTheCornersClear() {
        assertTrue(cornersClear(width = 328f, height = 312f, pad = 288f))
        assertTrue(cornersClear(width = 379f, height = 312f, pad = 288f))
    }

    @Test fun aPadThatFillsATightBoxDoesNot() {
        assertFalse(cornersClear(width = 176f, height = 176f, pad = 176f))
    }
}
