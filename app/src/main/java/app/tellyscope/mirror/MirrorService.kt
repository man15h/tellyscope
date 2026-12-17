// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.mirror

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import app.tellyscope.BuildConfig
import app.tellyscope.MainActivity
import app.tellyscope.R
import app.tellyscope.adb.AdbSession
import app.tellyscope.adb.ApkInfo
import app.tellyscope.adb.CastHelper
import app.tellyscope.adb.ConnectResult
import app.tellyscope.adb.Connector
import app.tellyscope.adb.MirrorReceiver
import app.tellyscope.adb.MirrorStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom

/** Where mirroring the phone to a TV stands, for the screen to show. */
sealed interface MirrorState {
    data object Off : MirrorState
    data class Starting(val tv: String) : MirrorState
    /** Putting the receiver on the TV, the first time or after an update. */
    data class Installing(val tv: String) : MirrorState
    /** Casting; the notification says when the phone's sound stays on the phone (Android 9, or no permission). */
    data class Live(val tv: String) : MirrorState
    /** [said]: what the TV side printed instead of starting, for a report; empty otherwise. */
    data class Ended(val tv: String, val why: MirrorEnd, val said: List<String> = emptyList()) : MirrorState
}

enum class MirrorEnd {
    /** Stop, on the screen or in the notification. */
    STOPPED,
    /** The TV left the picture: Home, Back or another app on the TV, or it went to sleep. */
    TV_LEFT,
    /** Android ended the screen capture: its own Stop, or the phone locked on a version that ends it there. */
    CAPTURE_ENDED,
    /** No ADB link to the TV: off, asleep with Wi-Fi off, or the phone off the Wi-Fi. */
    TV_OFFLINE,
    /** The link dropped while mirroring. */
    LINK_LOST,
    /** The TV wouldn't install the receiver. */
    NOT_INSTALLED,
    /** The receiver didn't come up on the TV. */
    NO_ANSWER,
    /** The Play build's helper needs Android 10 on the TV. */
    TV_TOO_OLD,
}

/**
 * Mirrors the phone's screen, and its sound on Android 10+, to a TV, and keeps doing it with Tellyscope in
 * the background: a foreground service, as Android requires for a screen capture, with a notification
 * and its Stop for the whole time. It opens its own ADB link to the TV, so closing the app's screens
 * doesn't end it. The TV side is [MirrorReceiver]; the picture is [ScreenEncoder], the sound [SoundCapture].
 */
class MirrorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var projection: MediaProjection? = null
    private val stopAsked = CompletableDeferred<Unit>()
    private var tv: String? = null
    /** True while Cast holds the phone's media sound muted, so the end puts back only what it took. */
    @Volatile private var phoneMuted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAsked.complete(Unit)
            val j = job
            when {
                j == null -> stopSelf()
                // Still connecting or installing: nothing is live to wind down, so the start just ends here.
                _state.value !is MirrorState.Live -> {
                    j.cancel()
                    finish(tv.orEmpty(), MirrorEnd.STOPPED)
                }
            }
            return START_NOT_STICKY
        }
        // One at a time: a second start while mirroring is ignored, and the screen offers Stop instead.
        if (job != null) return START_NOT_STICKY
        val host = intent?.getStringExtra(EXTRA_HOST)
        val port = intent?.getIntExtra(EXTRA_PORT, -1) ?: -1
        val tv = intent?.getStringExtra(EXTRA_TV) ?: host
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java) }
        notifications()
        // Before anything else: a service started in the foreground must say so at once, even to stop.
        // And before the projection: Android 14 hands one out only to a service already in the foreground.
        val foreground = runCatching {
            ServiceCompat.startForeground(this, NOTE_ID, note(getString(R.string.mirror_starting, tv.orEmpty())), foregroundTypes())
        }.isSuccess
        // Android 14 refuses the screen-capture type without the user's consent, which a bad start lacks.
        if (!foreground || host == null || tv == null || port <= 0 || data == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        this.tv = tv
        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
        if (p == null) {
            finish(tv, MirrorEnd.CAPTURE_ENDED)
            return START_NOT_STICKY
        }
        projection = p
        job = scope.launch { mirror(host, port, tv, p) }
        return START_NOT_STICKY
    }

    private suspend fun mirror(host: String, port: Int, tv: String, p: MediaProjection) {
        _state.value = MirrorState.Starting(tv)
        val ended = CompletableDeferred<MirrorEnd>()
        // Registered before the virtual display, as Android 14 requires.
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { ended.complete(MirrorEnd.CAPTURE_ENDED) }
        }, Handler(Looper.getMainLooper()))

        val session = when (val r = Connector.connect(host, port, allowWaitMs = CONNECT_WAIT_MS)) {
            is ConnectResult.Online -> r.session
            else -> return finish(tv, MirrorEnd.TV_OFFLINE)
        }
        var encoder: ScreenEncoder? = null
        var sound: SoundCapture? = null
        try {
            val pipe = when (val s = start(session, tv)) {
                is MirrorStart.Open -> s.pipe
                is MirrorStart.NotInstalled -> return finish(tv, MirrorEnd.NOT_INSTALLED)
                is MirrorStart.NoAnswer -> return finish(tv, MirrorEnd.NO_ANSWER, s.said)
                MirrorStart.TooOld -> return finish(tv, MirrorEnd.TV_TOO_OLD)
            }
            pipe.use {
                val stream = MirrorStream(pipe.stdin)
                encoder = ScreenEncoder(p, getSystemService(DisplayManager::class.java), stream) { e ->
                    if (e == null) {
                        ended.complete(MirrorEnd.STOPPED)
                    } else {
                        // The TV leaving breaks the write too; give the end of its stream a moment to say so first.
                        scope.launch {
                            delay(LEFT_GRACE_MS)
                            ended.complete(MirrorEnd.LINK_LOST)
                        }
                    }
                }.also { it.start() }
                val withSound = Build.VERSION.SDK_INT >= 29 &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
                    SoundCapture(p, stream).let { s -> s.start().also { if (it) sound = s } }
                if (withSound) quietPhone()
                _state.value = MirrorState.Live(tv)
                notify(note(getString(if (withSound) R.string.mirror_note else R.string.mirror_note_silent, tv)))
                // The end of its stream is the TV leaving; a line the TV's own libraries print isn't.
                val tvLeft = scope.launch {
                    runCatching { runInterruptible(Dispatchers.IO) { pipe.awaitEnd() } }
                    ended.complete(MirrorEnd.TV_LEFT)
                }
                val why = select {
                    ended.onAwait { it }
                    stopAsked.onAwait { MirrorEnd.STOPPED }
                }
                tvLeft.cancel()
                finish(tv, why)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            finish(tv, MirrorEnd.LINK_LOST)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= 29) sound?.stop()
                restorePhone()
                encoder?.stop()
                runCatching { session.close() }
            }
        }
    }

    /**
     * The TV side: in the Play build the helper, which installs nothing, as Play wants no APK inside the app;
     * in the GitHub build the bundled receiver, copied out of the assets so the installer can read it.
     */
    private suspend fun start(session: AdbSession, tv: String): MirrorStart {
        if (BuildConfig.PLAY) {
            val dex = withContext(Dispatchers.IO) { assets.open(HELPER_ASSET).use { it.readBytes() } }
            return CastHelper(session, dex).start()
        }
        val apk = File(cacheDir, RECEIVER_ASSET)
        val info = withContext(Dispatchers.IO) {
            assets.open(RECEIVER_ASSET).use { i -> apk.outputStream().use(i::copyTo) }
            val pkg = packageManager.getPackageArchiveInfo(apk.path, 0) ?: error("receiver asset is not an APK")
            ApkInfo(pkg.packageName, PackageInfoCompat.getLongVersionCode(pkg), pkg.versionName)
        }
        val token = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        return MirrorReceiver(session).start(apk, info, token) { _state.value = MirrorState.Installing(tv) }
    }

    /**
     * Mutes the phone's media sound while the TV plays it. The capture copies each app's sound before the
     * phone's volume is applied, so the TV still gets it at full level. An app that refuses capture, silent
     * on the TV already, goes quiet on the phone too. Left alone when the user had it muted already.
     */
    private fun quietPhone() {
        val audio = getSystemService(AudioManager::class.java)
        if (audio.isVolumeFixed || audio.isStreamMute(AudioManager.STREAM_MUSIC)) return
        phoneMuted = runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0) }.isSuccess
    }

    /** The phone's sound back as it was, at the volume it had, when Cast ends. */
    private fun restorePhone() {
        if (!phoneMuted) return
        phoneMuted = false
        runCatching {
            getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }
    }

    /**
     * The screen capture, and the microphone type when the sound will be captured: Android 11+ keeps a
     * while-in-use permission like RECORD_AUDIO working in the background only for a service of that type.
     */
    private fun foregroundTypes(): Int {
        var types = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        if (Build.VERSION.SDK_INT >= 30 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        return types
    }

    private fun finish(tv: String, why: MirrorEnd, said: List<String> = emptyList()) {
        _state.value = MirrorState.Ended(tv, why, said)
        projection?.stop()
        projection = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        projection?.stop()
        restorePhone()
        if (_state.value !is MirrorState.Ended) _state.value = MirrorState.Off
        super.onDestroy()
    }

    private fun notifications() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.mirror_channel), NotificationManager.IMPORTANCE_LOW))
    }

    private fun notify(n: Notification) = getSystemService(NotificationManager::class.java).notify(NOTE_ID, n)

    private fun note(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(this, 1, Intent(this, MirrorService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.copy_stop), stop)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "app.tellyscope.mirror.STOP"
        private const val EXTRA_HOST = "host"
        private const val EXTRA_PORT = "port"
        private const val EXTRA_TV = "tv"
        private const val EXTRA_RESULT_CODE = "resultCode"
        private const val EXTRA_RESULT_DATA = "resultData"
        private const val CHANNEL = "mirroring"
        private const val NOTE_ID = 1
        const val RECEIVER_ASSET = "mirror-receiver.apk"
        private const val HELPER_ASSET = "label-helper.jar"
        /** The TV already allows this phone; a prompt now means something changed, and the screen says so instead. */
        private const val CONNECT_WAIT_MS = 10_000
        private const val LEFT_GRACE_MS = 500L

        private val _state = MutableStateFlow<MirrorState>(MirrorState.Off)
        val state: StateFlow<MirrorState> = _state.asStateFlow()

        /**
         * Starts mirroring to [tv] at [host]:[port] with the screen-capture consent the user just gave
         * ([resultCode] and [data] from MediaProjectionManager's capture intent).
         */
        fun start(context: Context, host: String, port: Int, tv: String, resultCode: Int, data: Intent) {
            val i = Intent(context, MirrorService::class.java)
                .putExtra(EXTRA_HOST, host)
                .putExtra(EXTRA_PORT, port)
                .putExtra(EXTRA_TV, tv)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, MirrorService::class.java).setAction(ACTION_STOP))
        }
    }
}
