// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.mirror

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The phone's screen as H.264, written to [stream] on a thread of its own. The screen is scaled down so
 * its long side is at most [maxSide] (a TV is 1080p or 4K; more only costs Wi-Fi). Turning the phone
 * restarts the encoder at the new shape and moves the same virtual display onto it, since Android 14
 * lets a projection make only one. [onEnd] runs once, with the error when the stream broke.
 */
class ScreenEncoder(
    private val projection: MediaProjection,
    private val displays: DisplayManager,
    private val stream: MirrorStream,
    private val maxSide: Int = MAX_SIDE,
    private val bitRate: Int = BIT_RATE,
    private val onEnd: (Throwable?) -> Unit,
) {
    @Volatile private var stopped = false
    @Volatile private var turned = false
    /** [maxSide], or [FALLBACK_SIDE] once the phone's encoder turned the first size down. */
    private var limit = maxSide
    private var display: VirtualDisplay? = null
    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) turned = true
        }
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    fun start() {
        displays.registerDisplayListener(listener, main)
        thread = Thread(::run, "mirror-screen").also { it.start() }
    }

    fun stop() {
        stopped = true
        displays.unregisterDisplayListener(listener)
        thread?.join(2_000)
        display?.release()
        display = null
    }

    private fun run() {
        var error: Throwable? = null
        try {
            var size = size()
            while (!stopped) {
                turned = false
                if (!encode(size)) {
                    limit = FALLBACK_SIDE
                    size = size()
                } else if (turned) {
                    size = size()
                }
            }
        } catch (e: Throwable) {
            if (!stopped) error = e
        }
        if (!stopped) onEnd(error)
    }

    /**
     * Runs one encoder until the phone turns (a new size) or mirroring stops. False when the encoder
     * refused [size] and a smaller one is worth a try: some phones' encoders stop below 1080p.
     */
    private fun encode(size: Size): Boolean {
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            try {
                codec.configure(format(size), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            } catch (e: Exception) {
                if (limit > FALLBACK_SIDE) return false
                throw e
            }
            val surface = codec.createInputSurface()
            codec.start()
            val d = display
            if (d == null) {
                display = projection.createVirtualDisplay(
                    "Tellyscope", size.width, size.height, size.dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null,
                ) ?: throw IOException("no virtual display")
            } else {
                d.resize(size.width, size.height, size.dpi)
                d.surface = surface
            }
            val info = MediaCodec.BufferInfo()
            while (!stopped) {
                if (turned) {
                    turned = false
                    if (size() != size) {
                        turned = true
                        break
                    }
                }
                val i = codec.dequeueOutputBuffer(info, WAIT_US)
                if (i < 0) continue
                val out = codec.getOutputBuffer(i)
                if (out != null && info.size > 0) {
                    out.position(info.offset).limit(info.offset + info.size)
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        stream.config(size.width, size.height, out)
                    } else {
                        stream.frame(out, info.presentationTimeUs)
                    }
                }
                codec.releaseOutputBuffer(i, false)
            }
            // The display keeps the surface until the next one replaces it; detach first so it never draws into a released one.
            display?.surface = null
            surface.release()
            return true
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }

    private fun format(size: Size) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
        setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
        // A key frame now and then heals a dropped packet; the rest of the time the screen sends only what changed.
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEY_FRAME_SECONDS)
        // A still screen sends no frames at all otherwise, so the TV would show the last change late.
        setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, REPEAT_US)
    }

    /** The screen as it's held now, scaled to [maxSide], each side a multiple of 8 as encoders want. */
    @Suppress("DEPRECATION") // getRealMetrics: the whole screen, which WindowMetrics gives only from Android 11.
    private fun size(): Size {
        val m = DisplayMetrics()
        displays.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return scaled(m.widthPixels, m.heightPixels, limit, m.densityDpi)
    }

    data class Size(val width: Int, val height: Int, val dpi: Int)

    companion object {
        const val MAX_SIDE = 1920
        const val FALLBACK_SIDE = 1280
        const val BIT_RATE = 8_000_000
        private const val FRAME_RATE = 60
        private const val KEY_FRAME_SECONDS = 2
        private const val REPEAT_US = 100_000L
        private const val WAIT_US = 100_000L

        /** [width] by [height] shrunk to fit [maxSide] on the long side, keeping its shape, rounded down to multiples of 8. */
        fun scaled(width: Int, height: Int, maxSide: Int, dpi: Int): Size {
            val scale = minOf(1f, maxSide.toFloat() / max(width, height))
            fun side(v: Int) = max(8, (v * scale).roundToInt() / 8 * 8)
            return Size(side(width), side(height), max(1, (dpi * scale).roundToInt()))
        }
    }
}
