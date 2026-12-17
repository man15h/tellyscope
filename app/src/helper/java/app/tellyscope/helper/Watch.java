// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.helper;

import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Tells the Remote's player the moment what the TV plays changes. Runs on the TV as the shell user,
 * through {@code app_process}, and stays up for as long as the Remote is open: prints {@code ready},
 * then a {@code c} line each time an app's media session starts or ends, plays or pauses, or changes
 * its title; the app then reads the sessions as it always does. A position moving on its own prints
 * nothing. Reads the sessions as {@link Art} does, so Android 10 and later only.
 *
 * <p>It also plays, pauses and skips one app's player behind another: a line on stdin of a key code
 * (85 Play/Pause, 87 Next, 88 Previous) and a package goes to that app's session as a transport
 * control, which reaches it where a key would go to the app in front, and where Android's own
 * {@code cmd media_session dispatch} stops Spotify instead. Nothing answers; the change it makes
 * prints its {@code c}. Nothing else is written, and no network. The argument is the jar's own path,
 * deleted once the helper is up; it exits at the end of stdin.
 */
public final class Watch {
    /** Changes that come together, a new title and its playing state, print one line. */
    private static final long SETTLE_MS = 100;

    private static Handler main;
    private static final List<MediaController> watched = new ArrayList<>();
    private static final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { changed(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { changed(); }
        @Override public void onSessionDestroyed() { changed(); }
    };
    private static final Runnable report = Watch::report;
    private static String last = "";

    public static void main(String[] args) throws Exception {
        if (args.length != 1) return;
        Looper.prepareMainLooper();
        main = new Handler(Looper.getMainLooper());
        MediaSessionManager sessions = Labels.systemContext().getSystemService(MediaSessionManager.class);
        sessions.addOnActiveSessionsChangedListener(Watch::watch, null, main);
        watch(sessions.getActiveSessions(null));
        new File(args[0]).delete();
        System.out.println("ready");
        System.out.flush();
        Thread stdin = new Thread(() -> {
            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
                for (String line; (line = in.readLine()) != null; ) {
                    String command = line;
                    main.post(() -> control(command));
                }
            } catch (IOException ignored) {
                // A closed pipe ends it the same way.
            }
            System.exit(0);
        });
        stdin.setDaemon(true);
        stdin.start();
        Looper.loop();
    }

    /** {@code 85 com.spotify.tv.android}: Play/Pause, Next or Previous to that app's session, the playing one if it has several. */
    private static void control(String line) {
        String[] parts = line.trim().split(" ");
        if (parts.length != 2) return;
        MediaController pick = null;
        for (MediaController c : watched) {
            if (!parts[1].equals(c.getPackageName())) continue;
            if (pick == null || playing(c)) pick = c;
        }
        if (pick == null) return;
        MediaController.TransportControls t = pick.getTransportControls();
        switch (parts[0]) {
            case "85": if (playing(pick)) t.pause(); else t.play(); break;
            case "87": t.skipToNext(); break;
            case "88": t.skipToPrevious(); break;
            default: break;
        }
    }

    private static boolean playing(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private static void watch(List<MediaController> controllers) {
        for (MediaController c : watched) c.unregisterCallback(callback);
        watched.clear();
        if (controllers != null) for (MediaController c : controllers) {
            c.registerCallback(callback, main);
            watched.add(c);
        }
        changed();
    }

    private static void changed() {
        main.removeCallbacks(report);
        main.postDelayed(report, SETTLE_MS);
    }

    /** One line when an app, its state or its title differs from the last report. */
    private static void report() {
        StringBuilder now = new StringBuilder();
        for (MediaController c : watched) {
            PlaybackState s = c.getPlaybackState();
            MediaMetadata m = c.getMetadata();
            now.append(c.getPackageName()).append('\u0000')
                .append(s == null ? -1 : s.getState()).append('\u0000')
                .append(m == null ? "" : String.valueOf(m.getDescription().getTitle())).append('\n');
        }
        String current = now.toString();
        if (current.equals(last)) return;
        last = current;
        System.out.println("c");
        System.out.flush();
    }
}
