// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.tellyscope.data.KeyHaptics
import java.io.File

/**
 * Keeps the process, and so the connections to the TVs, alive after the user leaves the app.
 * It does no work of its own: it only shows the notification Android requires of a service that stays.
 * Its Turn off button stops it and turns the setting off.
 */
class KeepConnectedService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            KeyHaptics(File(filesDir, "remote.properties")).keepConnected = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.keep_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, KeepConnectedService::class.java).setAction(STOP), flags,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_connected)
            .setContentTitle(getString(R.string.keep_title))
            .setContentText(getString(R.string.keep_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.keep_turn_off), stop)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(ID, notification)
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "keep_connected"
        private const val ID = 1
        private const val STOP = "app.tellyscope.STOP_KEEP_CONNECTED"

        /** Runs the service, or stops it. Called while the app is on screen, which is when Android lets a foreground service start. */
        fun set(context: Context, on: Boolean) {
            val intent = Intent(context, KeepConnectedService::class.java)
            runCatching { if (on) ContextCompat.startForegroundService(context, intent) else context.stopService(intent) }
        }
    }
}
