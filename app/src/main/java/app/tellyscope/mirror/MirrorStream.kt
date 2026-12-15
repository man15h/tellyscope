// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.mirror

import okio.BufferedSink
import java.nio.ByteBuffer

/**
 * The phone's half of the mirroring stream: packets for the receiver on the TV, laid out as
 * `MirrorActivity` in :receiver reads them. The picture and the sound write from their own threads,
 * so each packet goes out whole under one lock. Throws [java.io.IOException] once the TV has gone.
 */
class MirrorStream(private val sink: BufferedSink) {
    private val lock = Any()

    /** The picture's size and the encoder's SPS and PPS; sent again whenever the size changes. */
    fun config(width: Int, height: Int, csd: ByteBuffer) = packet(CONFIG, 0, 8 + csd.remaining()) {
        it.writeInt(width).writeInt(height)
        it.writeAll(csd)
    }

    fun frame(data: ByteBuffer, ptsUs: Long) = packet(FRAME, ptsUs, data.remaining()) { it.writeAll(data) }

    fun audioFormat(rate: Int, channels: Int) = packet(AUDIO_FORMAT, 0, 8) { it.writeInt(rate).writeInt(channels) }

    fun audio(pcm: ByteArray, size: Int, ptsUs: Long) = packet(AUDIO, ptsUs, size) { it.write(pcm, 0, size) }

    private inline fun packet(type: Int, ptsUs: Long, size: Int, body: (BufferedSink) -> Unit) = synchronized(lock) {
        sink.writeByte(type).writeLong(ptsUs).writeInt(size)
        body(sink)
        sink.flush()
    }

    private fun BufferedSink.writeAll(src: ByteBuffer) {
        while (src.hasRemaining()) write(src)
    }

    companion object {
        const val CONFIG = 1
        const val FRAME = 2
        const val AUDIO_FORMAT = 3
        const val AUDIO = 4
    }
}
