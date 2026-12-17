// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope

import app.tellyscope.mirror.MirrorStream
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

/** The packet layout the TV's receiver (MirrorActivity in :receiver) reads. */
class MirrorStreamTest {
    @Test fun configCarriesTheSizeThenTheCodecData() {
        val out = Buffer()
        MirrorStream(out).config(1080, 1920, ByteBuffer.wrap(byteArrayOf(0, 0, 0, 1, 0x67)))
        assertEquals(MirrorStream.CONFIG, out.readByte().toInt())
        assertEquals(0L, out.readLong())
        assertEquals(13, out.readInt())
        assertEquals(1080, out.readInt())
        assertEquals(1920, out.readInt())
        assertEquals(listOf<Byte>(0, 0, 0, 1, 0x67), out.readByteArray().toList())
    }

    @Test fun frameSendsOnlyWhatIsLeftInTheBuffer() {
        val out = Buffer()
        val data = ByteBuffer.wrap(byteArrayOf(9, 8, 7, 6)).apply { position(1) }
        MirrorStream(out).frame(data, 33_333)
        assertEquals(MirrorStream.FRAME, out.readByte().toInt())
        assertEquals(33_333L, out.readLong())
        assertEquals(3, out.readInt())
        assertEquals(listOf<Byte>(8, 7, 6), out.readByteArray().toList())
        assertTrue(!data.hasRemaining())
    }

    @Test fun audioSendsTheFormatThenPcm() {
        val out = Buffer()
        val s = MirrorStream(out)
        s.audioFormat(48_000, 2)
        s.audio(byteArrayOf(1, 2, 3, 4, 5), 4, 20_000)
        assertEquals(MirrorStream.AUDIO_FORMAT, out.readByte().toInt())
        assertEquals(0L, out.readLong())
        assertEquals(8, out.readInt())
        assertEquals(48_000, out.readInt())
        assertEquals(2, out.readInt())
        assertEquals(MirrorStream.AUDIO, out.readByte().toInt())
        assertEquals(20_000L, out.readLong())
        assertEquals(4, out.readInt())
        assertEquals(listOf<Byte>(1, 2, 3, 4), out.readByteArray().toList())
    }
}
