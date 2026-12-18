// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.data

import android.content.Context

/**
 * The real source of the last screen. While "Stay connected in the background" is on, a screen opened
 * after the app was left (back, or Android closing the activity) takes it over instead of connecting
 * to every TV again, so what stayed connected is still connected.
 */
object KeptSource {
    @Volatile private var last: AdbDeviceSource? = null

    fun get(context: Context, keep: Boolean): AdbDeviceSource {
        val kept = last
        // The screen that left it went to the background first, so it is still paused.
        if (keep && kept != null) return kept.also { it.pause(false) }
        return AdbDeviceSource(context).also { last = it }
    }
}
