// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.helper;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Surface;
import android.view.SurfaceControl;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * Cast in the Play build: shows the phone's screen on the TV with nothing installed. Runs as the shell
 * user through {@code app_process}, like {@link Keys}, and draws on a layer of its own above everything,
 * which the shell may make from Android 10. The stream is its stdin, the same packets the receiver app
 * reads (see {@code MirrorActivity} in :receiver), so there is no socket and no token: only the phone that
 * started it can write there. Prints {@code ready} once the layer is up, or {@code old} before Android 10.
 * It exits, taking the layer away, at the end of stdin or when the remote's Back is pressed; the phone
 * sees its stdout close. The arguments are the jar's own path, deleted once it's up, and the screen's width
 * and height from {@code wm size}: a bare {@code app_process} has no display to ask. While it runs, a
 * Wakeup key every {@link #AWAKE_MS} counts as use, so the screensaver and the sleep timer don't start;
 * Android keeps that key from apps.
 *
 * <p>Back is read from the remote's input device, as {@code getevent} does, so it can't be kept from the
 * app under the picture: that app takes a step back too.
 */
public final class Cast {
    static final int CONFIG = 1;
    static final int FRAME = 2;
    static final int AUDIO_FORMAT = 3;
    static final int AUDIO = 4;
    /** Far past any frame the phone's encoder makes at 1080p; a bigger size means a broken stream. */
    private static final int MAX_PACKET = 8 << 20;
    private static final long INPUT_WAIT_US = 50_000;
    private static final long OUTPUT_WAIT_US = 10_000;
    /** About a second of sound; past that, the oldest goes so the sound doesn't fall behind the picture. */
    private static final int AUDIO_QUEUE = 48;
    /** Linux's EV_KEY and KEY_BACK, and a press (1, not a release or a repeat). */
    private static final int EV_KEY = 1;
    private static final int KEY_BACK = 158;
    /** Well under any screensaver or sleep delay a TV offers. */
    private static final long AWAKE_MS = 30_000;

    private static volatile boolean stopped;
    private static SurfaceControl picture;
    private static SurfaceControl backdrop;
    private static Surface surface;
    private static int screenW;
    private static int screenH;

    private static MediaCodec codec;
    private static Thread drain;
    private static volatile boolean draining;

    private static volatile AudioTrack track;
    private static Thread player;
    private static final ArrayBlockingQueue<byte[]> sound = new ArrayBlockingQueue<>(AUDIO_QUEUE);

    public static void main(String[] args) throws Exception {
        if (args.length > 0) new File(args[0]).delete();
        if (Build.VERSION.SDK_INT < 29) {
            System.out.println("old");
            return;
        }
        int w = args.length > 2 ? Integer.parseInt(args[1]) : 0;
        int h = args.length > 2 ? Integer.parseInt(args[2]) : 0;
        if (w <= 0 || h <= 0) {
            // No size from the phone: the system's metrics, which a bare app_process may not have either.
            DisplayMetrics m = Resources.getSystem().getDisplayMetrics();
            w = m.widthPixels;
            h = m.heightPixels;
        }
        if (w <= 0 || h <= 0) return;
        screenW = Math.max(w, h);
        screenH = Math.min(w, h);
        boolean ready = false;
        try {
            show();
            ready = true;
            System.out.println("ready");
            System.out.flush();
            for (File f : inputs()) watchBack(f);
            keepAwake();
            play(new DataInputStream(new BufferedInputStream(System.in, 1 << 16)));
        } catch (IOException | RuntimeException e) {
            // The phone stopped, the link went, or the stream broke: the same end for the viewer. Before
            // "ready" it couldn't draw, and why is what the phone keeps for a report.
            if (!ready) System.err.println(e);
        } finally {
            stopped = true;
            stopDecoder();
            stopAudio();
            hide();
        }
        // The Back watchers block in read(); exiting is what ends them.
        System.exit(0);
    }

    /** A black backdrop over the whole screen, and the picture's layer above it, sized when the first config comes. */
    private static void show() {
        backdrop = new SurfaceControl.Builder().setName("tellyscope-cast-backdrop").setBufferSize(screenW, screenH)
                .setFormat(PixelFormat.TRANSLUCENT).build();
        paintBackdrop(null);
        picture = new SurfaceControl.Builder().setName("tellyscope-cast").setBufferSize(screenW, screenH).build();
        surface = new Surface(picture);
        new SurfaceControl.Transaction()
                .setLayer(backdrop, Integer.MAX_VALUE - 1).setVisibility(backdrop, true)
                .setLayer(picture, Integer.MAX_VALUE).setVisibility(picture, true)
                .apply();
    }

    /**
     * Black, with a clear {@code hole} where the picture goes. A TV's hardware decoder may put its frames on a
     * video plane under every layer, such as Amlogic's, and shows them only where the layers above are clear.
     */
    private static void paintBackdrop(Rect hole) {
        Surface b = new Surface(backdrop);
        Canvas c = b.lockCanvas(null);
        c.drawColor(Color.BLACK, PorterDuff.Mode.SRC);
        if (hole != null) {
            c.save();
            c.clipRect(hole);
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            c.restore();
        }
        b.unlockCanvasAndPost(c);
        b.release();
    }

    /** Takes the layers away; once only, from the stream's end or from Back, whichever comes first. */
    private static synchronized void hide() {
        if (picture == null) return;
        new SurfaceControl.Transaction().reparent(picture, null).reparent(backdrop, null).apply();
        surface.release();
        picture.release();
        backdrop.release();
        picture = null;
    }

    private static void play(DataInputStream in) throws IOException {
        byte[] buf = new byte[1 << 16];
        while (!stopped) {
            int type = in.read();
            if (type < 0) break;
            long pts = in.readLong();
            int size = in.readInt();
            if (size < 0 || size > MAX_PACKET) throw new IOException("bad packet size " + size);
            if (size > buf.length) buf = new byte[size];
            in.readFully(buf, 0, size);
            switch (type) {
                case CONFIG:
                    configure(buf, size);
                    break;
                case FRAME:
                    decode(buf, size, pts);
                    break;
                case AUDIO_FORMAT:
                    startAudio(buf);
                    break;
                case AUDIO:
                    queueSound(buf, size);
                    break;
                default:
                    // A newer phone's packet this helper doesn't know: skipped, so the picture keeps going.
                    break;
            }
        }
    }

    /** Fits the picture to the screen without stretching: an upright phone gets black bars on both sides. */
    private static void configure(byte[] buf, int size) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(buf, 0, size);
        int width = b.getInt();
        int height = b.getInt();
        byte[] csd = new byte[b.remaining()];
        b.get(csd);
        stopDecoder();
        float scale = Math.min((float) screenW / width, (float) screenH / height);
        int w = Math.round(width * scale);
        int h = Math.round(height * scale);
        int x = (screenW - w) / 2;
        int y = (screenH - h) / 2;
        @SuppressWarnings("deprecation") // setGeometry is the API 29 call; its replacements came in 31 and 33.
        SurfaceControl.Transaction t = new SurfaceControl.Transaction()
                .setBufferSize(picture, width, height)
                .setGeometry(picture, new Rect(0, 0, width, height), new Rect(x, y, x + w, y + h), Surface.ROTATION_0);
        t.apply();
        paintBackdrop(new Rect(x, y, x + w, y + h));
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setByteBuffer("csd-0", ByteBuffer.wrap(csd));
        MediaCodec c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        // Asking a decoder without the feature for it fails configure(), as Android's OMX.google one does.
        if (Build.VERSION.SDK_INT >= 30 && c.getCodecInfo().getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                .isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency)) {
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1);
        }
        c.configure(format, surface, null, 0);
        c.start();
        codec = c;
        draining = true;
        drain = new Thread(() -> drain(c), "cast-out");
        drain.start();
    }

    /** Waits for a free input buffer rather than drop the frame, which would smear the picture until the next key frame. */
    private static void decode(byte[] buf, int size, long pts) {
        MediaCodec c = codec;
        if (c == null) return;
        int i = -1;
        while (!stopped && i < 0) i = c.dequeueInputBuffer(INPUT_WAIT_US);
        if (i < 0) return;
        ByteBuffer input = c.getInputBuffer(i);
        if (input == null || input.capacity() < size) {
            c.queueInputBuffer(i, 0, 0, pts, 0);
            return;
        }
        input.clear();
        input.put(buf, 0, size);
        c.queueInputBuffer(i, 0, size, pts, 0);
    }

    private static void drain(MediaCodec c) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (draining) {
                int o = c.dequeueOutputBuffer(info, OUTPUT_WAIT_US);
                if (o >= 0) c.releaseOutputBuffer(o, true);
            }
        } catch (IllegalStateException ignored) {
            // Released under us: the stream ended.
        }
    }

    private static void stopDecoder() {
        draining = false;
        if (drain != null) {
            try {
                drain.join(1_000);
            } catch (InterruptedException ignored) {
            }
            drain = null;
        }
        if (codec != null) {
            try {
                codec.stop();
            } catch (IllegalStateException ignored) {
            }
            codec.release();
            codec = null;
        }
    }

    private static void startAudio(byte[] buf) {
        ByteBuffer b = ByteBuffer.wrap(buf);
        int rate = b.getInt();
        int channels = b.getInt();
        stopAudio();
        int mask = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        int min = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) return;
        @SuppressWarnings("deprecation")
        AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, rate, mask, AudioFormat.ENCODING_PCM_16BIT,
                min * 2, AudioTrack.MODE_STREAM);
        if (t.getState() != AudioTrack.STATE_INITIALIZED) {
            t.release();
            return;
        }
        t.play();
        track = t;
        sound.clear();
        player = new Thread(() -> playSound(t), "cast-sound");
        player.start();
    }

    private static void queueSound(byte[] buf, int size) {
        if (track == null) return;
        byte[] chunk = new byte[size];
        System.arraycopy(buf, 0, chunk, 0, size);
        while (!sound.offer(chunk)) sound.poll();
    }

    private static void playSound(AudioTrack t) {
        try {
            while (track == t) {
                byte[] chunk = sound.take();
                if (chunk.length == 0) break;
                t.write(chunk, 0, chunk.length);
            }
        } catch (InterruptedException | IllegalStateException ignored) {
        }
    }

    private static void stopAudio() {
        AudioTrack t = track;
        if (t == null) return;
        track = null;
        sound.clear();
        sound.offer(new byte[0]);
        if (player != null) {
            try {
                player.join(1_000);
            } catch (InterruptedException ignored) {
            }
            player = null;
        }
        try {
            t.stop();
        } catch (IllegalStateException ignored) {
        }
        t.release();
    }

    /** Nothing on screen is in use while the picture is up, so this stands in for the viewer. */
    private static void keepAwake() {
        Thread t = new Thread(() -> {
            while (!stopped) {
                try {
                    Runtime.getRuntime().exec(new String[] {"input", "keyevent", "KEYCODE_WAKEUP"}).waitFor();
                    Thread.sleep(AWAKE_MS);
                } catch (IOException | InterruptedException e) {
                    return;
                }
            }
        }, "cast-awake");
        t.setDaemon(true);
        t.start();
    }

    /** The TV's input devices; one the shell can't read is skipped when opened. */
    private static File[] inputs() {
        File[] all = new File("/dev/input").listFiles((d, n) -> n.startsWith("event"));
        return all == null ? new File[0] : all;
    }

    /**
     * Ends the cast on a Back press from {@code device}. Each read is one Linux input_event, laid out for
     * this process: a timeval of two longs, then type and code (16 bits each) and value (32), little-endian.
     */
    private static void watchBack(File device) {
        Thread t = new Thread(() -> {
            int timeval = android.os.Process.is64Bit() ? 16 : 8;
            byte[] e = new byte[timeval + 8];
            try (FileInputStream in = new FileInputStream(device)) {
                while (!stopped) {
                    int n = 0;
                    while (n < e.length) {
                        int r = in.read(e, n, e.length - n);
                        if (r < 0) return;
                        n += r;
                    }
                    ByteBuffer b = ByteBuffer.wrap(e, timeval, 8).order(ByteOrder.LITTLE_ENDIAN);
                    int type = b.getShort() & 0xffff;
                    int code = b.getShort() & 0xffff;
                    int value = b.getInt();
                    if (type == EV_KEY && code == KEY_BACK && value == 1) {
                        // The stream's read is blocked on stdin, which closing doesn't wake: exit from here.
                        stopped = true;
                        hide();
                        System.exit(0);
                    }
                }
            } catch (IOException ignored) {
                // Not readable by the shell, or gone: this device just isn't watched.
            }
        }, "cast-back-" + device.getName());
        t.setDaemon(true);
        t.start();
    }
}
