// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.mirror

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * What the phone's apps play, as 16-bit PCM, sent to the TV with the picture. Android 10 and later only,
 * and only from apps that allow capture: the rest (most paid video) stays silent on the TV. Never the
 * microphone: a playback capture can't hear it, though Android files it under the same permission.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class SoundCapture(private val projection: MediaProjection, private val stream: MirrorStream) {
    @Volatile private var stopped = false
    private var thread: Thread? = null
    private var record: AudioRecord? = null

    /** False when the phone wouldn't open the capture; the picture goes on without sound. Needs RECORD_AUDIO, which the caller checks. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        val r = try {
            AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(config)
                .setAudioFormat(format)
                .setBufferSizeInBytes(CHUNK * 4)
                .build()
        } catch (_: Exception) {
            return false
        }
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return false
        }
        record = r
        r.startRecording()
        thread = Thread({ run(r) }, "mirror-sound").also { it.start() }
        return true
    }

    fun stop() {
        stopped = true
        record?.let { runCatching { it.stop() } }
        thread?.join(1_000)
        record?.release()
        record = null
    }

    private fun run(r: AudioRecord) {
        val buf = ByteArray(CHUNK)
        try {
            stream.audioFormat(RATE, CHANNELS)
            while (!stopped) {
                val n = r.read(buf, 0, buf.size)
                if (n <= 0) {
                    if (n < 0) break
                    continue
                }
                stream.audio(buf, n, System.nanoTime() / 1_000)
            }
        } catch (_: Exception) {
            // The TV went: the picture's thread sees the same broken stream and ends mirroring.
        }
    }

    companion object {
        const val RATE = 48_000
        const val CHANNELS = 2
        /** 20 ms of 16-bit stereo: short enough that the sound keeps up with the picture. */
        private const val CHUNK = RATE / 50 * CHANNELS * 2
    }
}
