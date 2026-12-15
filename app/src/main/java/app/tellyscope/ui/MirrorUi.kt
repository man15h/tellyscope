// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.tellyscope.R
import app.tellyscope.data.Device
import app.tellyscope.mirror.MirrorEnd
import app.tellyscope.mirror.MirrorService
import app.tellyscope.mirror.MirrorState

/**
 * ⋮'s Mirror row for [device], named [tv]: the first cut, to try mirroring on real TVs before the
 * screen from the mockup replaces it. Asks for the sound and notification permissions (either may be
 * refused: mirroring then has no sound, or no notification), then Android's screen-capture consent,
 * then starts [MirrorService]. While it runs, the same row stops it.
 */
internal class MirrorRow(val text: String, val sub: String?, val onClick: () -> Unit)

@Composable
internal fun rememberMirrorRow(device: Device, tv: String): MirrorRow {
    val context = LocalContext.current
    val state by MirrorService.state.collectAsState()
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) {
            MirrorService.start(context, device.hit.ip, device.hit.port, tv, r.resultCode, data)
        }
    }
    val askCapture = { capture.launch(context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { askCapture() }
    val running = state is MirrorState.Starting || state is MirrorState.Installing || state is MirrorState.Live
    if (running) {
        return MirrorRow(context.getString(R.string.mirror_row_stop), null) { MirrorService.stop(context) }
    }
    val sub = (state as? MirrorState.Ended)?.why?.let(::endText)?.let(context::getString)
    return MirrorRow(context.getString(R.string.mirror_row), sub) {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isEmpty()) askCapture() else permissions.launch(wanted.toTypedArray())
    }
}

/** Why the last mirror ended, under the row; nothing after the user's own Stop. */
@StringRes
private fun endText(why: MirrorEnd): Int? = when (why) {
    MirrorEnd.STOPPED -> null
    MirrorEnd.TV_LEFT -> R.string.mirror_end_tv_left
    MirrorEnd.CAPTURE_ENDED -> R.string.mirror_end_capture
    MirrorEnd.TV_OFFLINE -> R.string.mirror_end_offline
    MirrorEnd.LINK_LOST -> R.string.mirror_end_link
    MirrorEnd.NOT_INSTALLED -> R.string.mirror_end_not_installed
    MirrorEnd.NO_ANSWER -> R.string.mirror_end_no_answer
}

internal object MirrorIcons {
    val Cast = ImageVector.Builder("Cast", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            PathParser().parsePathString(
                "M21 3H3c-1.1 0-2 .9-2 2v3h2V5h18v14h-7v2h7c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zM1 18v3h3c0-1.66-1.34-3-3-3z" +
                    "M1 14v2c2.76 0 5 2.24 5 5h2c0-3.87-3.13-7-7-7zM1 10v2c4.97 0 9 4.03 9 9h2c0-6.08-4.93-11-11-11z",
            ).toNodes(),
            pathFillType = PathFillType.NonZero, fill = SolidColor(Color.Black),
        )
        .build()
}
