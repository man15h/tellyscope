// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope

import app.tellyscope.mirror.ScreenEncoder
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenSizeTest {
    @Test fun aTallPhoneFitsTheLongSideAndKeepsItsShape() {
        assertEquals(ScreenEncoder.Size(864, 1920, 336), ScreenEncoder.scaled(1080, 2400, 1920, 420))
        assertEquals(ScreenEncoder.Size(1920, 864, 336), ScreenEncoder.scaled(2400, 1080, 1920, 420))
    }

    @Test fun aSmallScreenIsNotBlownUp() {
        assertEquals(ScreenEncoder.Size(720, 1280, 320), ScreenEncoder.scaled(720, 1280, 1920, 320))
    }

    @Test fun sidesRoundDownToMultiplesOfEight() {
        val s = ScreenEncoder.scaled(1170, 2532, 1280, 460)
        assertEquals(0, s.width % 8)
        assertEquals(0, s.height % 8)
        assertEquals(584, s.width)
        assertEquals(1280, s.height)
    }
}
