// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.helper;

import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;

/**
 * Runs on the TV as the shell user, through {@code app_process}, and prints the cover art of the
 * media session of the package in its one argument: one line of base64 JPEG, or nothing when the
 * app sends none. {@code dumpsys media_session} names the art but can't show it; the shell may read
 * the sessions themselves from Android 10, on STATUS_BAR_SERVICE (10 and 11) or MEDIA_CONTENT_CONTROL
 * (12 and later). Older, getActiveSessions throws, so the app doesn't run it there. It only reads: no
 * writes, no network. The app pushes it, runs it once per title and deletes it.
 */
public final class Art {
    /** Long side, in px: sharp across a phone's width, and a few dozen KB as JPEG. */
    private static final int MAX_PX = 640;

    public static void main(String[] args) throws Exception {
        if (args.length != 1) return;
        Looper.prepareMainLooper();
        MediaSessionManager sessions = Labels.systemContext().getSystemService(MediaSessionManager.class);
        Bitmap art = art(sessions.getActiveSessions(null), args[0]);
        if (art == null) return;
        PrintStream out = new PrintStream(System.out, false, "UTF-8");
        out.print(jpeg(scaled(art)));
        out.print('\n');
        out.flush();
    }

    /** The app's session that plays, or else its first one; sessions come most recent first, as in dumpsys. */
    private static Bitmap art(List<MediaController> controllers, String pkg) {
        MediaController pick = null;
        for (MediaController c : controllers) {
            if (!pkg.equals(c.getPackageName())) continue;
            PlaybackState s = c.getPlaybackState();
            if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { pick = c; break; }
            if (pick == null) pick = c;
        }
        MediaMetadata m = pick == null ? null : pick.getMetadata();
        if (m == null) return null;
        for (String key : new String[] {MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap b = m.getBitmap(key);
            if (b != null && b.getWidth() > 1 && b.getHeight() > 1) return b;
        }
        return null;
    }

    private static Bitmap scaled(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        if (Math.max(w, h) <= MAX_PX) return b;
        float k = (float) MAX_PX / Math.max(w, h);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    private static String jpeg(Bitmap b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }
}
