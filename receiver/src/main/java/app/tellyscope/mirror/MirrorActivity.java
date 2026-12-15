// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.mirror;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.concurrent.ArrayBlockingQueue;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Shows the phone's screen on the TV. Tellyscope starts it over ADB with a one-time token and socket name
 * ({@code am start -n app.tellyscope.mirror/.MirrorActivity --es token <32 hex> --es socket <name>}), then
 * reaches it through ADB's {@code localabstract:} service, so nothing listens on the Wi-Fi. It plays what
 * the phone sends and closes when the phone stops, or when the TV leaves it (Home, Back, sleep).
 *
 * <p>Only the shell may start it: the activity needs {@code DUMP}, which apps you install can't hold. Each
 * start names its own socket ({@code tellyscope-mirror-} and 32 random hex digits), so nothing can bind it
 * ahead of this and pass the stream along. The token never crosses the socket: the phone sends
 * {@code TSM2} and a 16-byte nonce; this answers with its own nonce and its proof, an HMAC-SHA256 under
 * the token of {@code receiver}, the phone's nonce and its own; the phone sends its proof the same way
 * with {@code phone}, and gets one byte back, 1 if it was right or 0. Only the phone that started this
 * gets the picture.
 *
 * <p>The stream, all numbers big-endian, is then packets: a type byte, the presentation time in
 * microseconds (8 bytes), the payload size (4 bytes) and the payload. {@link #CONFIG} is the picture's
 * width and height (4 bytes each) and the H.264 SPS and PPS, sent again whenever the phone turns;
 * {@link #FRAME} is one H.264 frame; {@link #AUDIO_FORMAT} is the sample rate and channel count (4 bytes
 * each) and {@link #AUDIO} 16-bit PCM. The phone's side is {@code MirrorStream} in the app.
 */
public final class MirrorActivity extends Activity implements SurfaceHolder.Callback {
    static final String EXTRA_TOKEN = "token";
    static final String EXTRA_SOCKET = "socket";
    /** The socket's name: new for every cast and known only to the phone, so nothing can take it first. */
    private static final String SOCKET = "tellyscope-mirror-[0-9a-f]{32}";
    static final int CONFIG = 1;
    static final int FRAME = 2;
    static final int AUDIO_FORMAT = 3;
    static final int AUDIO = 4;
    private static final byte[] MAGIC = "TSM2".getBytes(StandardCharsets.US_ASCII);
    private static final int TOKEN_LENGTH = 32;
    private static final int NONCE = 16;
    private static final int PROOF = 32;
    /** How long the handshake may take; past it, whatever connected is dropped so the phone can get in. */
    private static final int HANDSHAKE_MS = 5_000;
    /** The phone gives up 15 s after starting this; with no phone by then, nothing ever will connect. */
    private static final long NO_PHONE_MS = 20_000;
    /** Far past any frame the phone's encoder makes at 1080p; a bigger size means a broken stream. */
    private static final int MAX_PACKET = 8 << 20;
    private static final long INPUT_WAIT_US = 50_000;
    private static final long OUTPUT_WAIT_US = 10_000;
    /** About a second of sound; past that, the oldest goes so the sound doesn't fall behind the picture. */
    private static final int AUDIO_QUEUE = 48;

    private FrameLayout root;
    private SurfaceView view;
    private volatile String token;
    /** The socket the phone will connect to, and the one now bound ({@code null} before and between). */
    private volatile String socket;
    private volatile String bound;
    private volatile boolean stopped;
    private Thread worker;
    private volatile LocalSocket client;
    /** Set when a new start drops the stream it replaces, so that one ending doesn't close the picture. */
    private volatile boolean replaced;
    /** Set once a phone proved the token: however its stream ends after that, the picture closes. */
    private volatile boolean accepted;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable noPhone = this::finish;

    private MediaCodec codec;
    private Thread drain;
    private volatile boolean draining;

    private AudioTrack track;
    private Thread player;
    private final ArrayBlockingQueue<byte[]> sound = new ArrayBlockingQueue<>(AUDIO_QUEUE);

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        token = getIntent().getStringExtra(EXTRA_TOKEN);
        socket = getIntent().getStringExtra(EXTRA_SOCKET);
        if (!valid(token, socket)) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        root.addView(view, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        setContentView(root);
        main.postDelayed(noPhone, NO_PHONE_MS);
    }

    /**
     * A new start while one is running: the phone reconnected. The old stream ends, and the new token and
     * socket count: waking the old socket makes {@link #serve} bind the new one.
     */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String t = intent.getStringExtra(EXTRA_TOKEN);
        String n = intent.getStringExtra(EXTRA_SOCKET);
        if (!valid(t, n)) return;
        token = t;
        socket = n;
        replaced = true;
        hangUp(client);
        wake(bound);
        main.removeCallbacks(noPhone);
        main.postDelayed(noPhone, NO_PHONE_MS);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        if (worker != null) return;
        worker = new Thread(this::serve, "mirror");
        worker.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
    }

    /** The TV left the picture (Home, another app, sleep): mirroring ends, and the phone sees the stream close. */
    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        stop();
        finish();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(noPhone);
        stop();
        super.onDestroy();
    }

    private void stop() {
        if (stopped) return;
        stopped = true;
        hangUp(client);
        wake(bound);
        if (worker != null) {
            try {
                worker.join(2_000);
            } catch (InterruptedException ignored) {
            }
        }
    }

    private static boolean valid(String token, String socket) {
        return token != null && token.length() == TOKEN_LENGTH && socket != null && socket.matches(SOCKET);
    }

    /** accept() doesn't wake for close() on every Android version; a connection of our own does. */
    private static void wake(String name) {
        if (name == null) return;
        LocalSocket w = new LocalSocket();
        try {
            w.connect(new LocalSocketAddress(name));
        } catch (IOException ignored) {
        }
        hangUp(w);
    }

    /** Binds the phone's socket, and binds again when a new start names another one. */
    private void serve() {
        while (!stopped) {
            String name = socket;
            // Closed by hand: LocalServerSocket is Closeable only from Android 9, so not try-with-resources.
            LocalServerSocket server;
            try {
                server = new LocalServerSocket(name);
            } catch (IOException e) {
                break; // Something holds the name already, or it couldn't be made: nothing to show.
            }
            bound = name;
            boolean done;
            try {
                done = serve(server, name);
            } finally {
                bound = null;
                try {
                    server.close();
                } catch (IOException ignored) {
                }
            }
            if (done) break;
        }
        if (!stopped) runOnUiThread(this::finish);
    }

    /** True when the picture should close; false when a new start named another socket. */
    private boolean serve(LocalServerSocket server, String name) {
        while (!stopped && name.equals(socket)) {
            LocalSocket c;
            try {
                c = server.accept();
            } catch (IOException e) {
                return true;
            }
            if (stopped || !name.equals(socket)) {
                hangUp(c);
                break;
            }
            client = c;
            replaced = false;
            accepted = false;
            try {
                play(c);
            } catch (IOException | RuntimeException ignored) {
                // The phone stopped, the Wi-Fi went, or the stream broke: the same end for the viewer.
            } finally {
                hangUp(c);
                stopDecoder();
                stopAudio();
            }
            // A wrong proof gets another chance; a phone that got in closes the picture when it goes, however
            // its stream ended, unless a new start replaced it (onNewIntent), which waits for the next phone.
            if (accepted && !replaced) return true;
        }
        return stopped;
    }

    /** The handshake, then the stream until it ends; {@link #accepted} says whether the phone got past the first. */
    private void play(LocalSocket c) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(c.getInputStream(), 1 << 16));
        OutputStream out = c.getOutputStream();
        String key = token;
        c.setSoTimeout(HANDSHAKE_MS);
        byte[] magic = new byte[MAGIC.length];
        in.readFully(magic);
        if (!MessageDigest.isEqual(magic, MAGIC)) return;
        byte[] phone = new byte[NONCE];
        in.readFully(phone);
        byte[] ours = new byte[NONCE];
        new SecureRandom().nextBytes(ours);
        out.write(ours);
        out.write(proof(key, "receiver", phone, ours));
        out.flush();
        byte[] given = new byte[PROOF];
        in.readFully(given);
        boolean ok = MessageDigest.isEqual(given, proof(key, "phone", phone, ours));
        out.write(ok ? 1 : 0);
        out.flush();
        if (!ok) return;
        c.setSoTimeout(0);
        accepted = true;
        main.removeCallbacks(noPhone);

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
                    // A newer phone's packet this receiver doesn't know: skipped, so the picture keeps going.
                    break;
            }
        }
    }

    /** HMAC-SHA256 under the token of {@code role}, the phone's nonce and this side's, as the phone's {@code MirrorReceiver.proof}. */
    private static byte[] proof(String token, String role, byte[] phone, byte[] ours) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.US_ASCII), "HmacSHA256"));
            mac.update(role.getBytes(StandardCharsets.US_ASCII));
            mac.update(phone);
            return mac.doFinal(ours);
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    private void configure(byte[] buf, int size) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(buf, 0, size);
        int width = b.getInt();
        int height = b.getInt();
        byte[] csd = new byte[b.remaining()];
        b.get(csd);
        stopDecoder();
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setByteBuffer("csd-0", ByteBuffer.wrap(csd));
        if (Build.VERSION.SDK_INT >= 30) format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1);
        MediaCodec c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        c.configure(format, view.getHolder().getSurface(), null, 0);
        c.start();
        codec = c;
        draining = true;
        drain = new Thread(() -> drain(c), "mirror-out");
        drain.start();
        runOnUiThread(() -> fit(width, height));
    }

    /** Fills the screen without stretching: an upright phone gets black bars on both sides. */
    private void fit(int width, int height) {
        int w = root.getWidth();
        int h = root.getHeight();
        if (w == 0 || h == 0) return;
        float scale = Math.min((float) w / width, (float) h / height);
        view.setLayoutParams(new FrameLayout.LayoutParams(
                Math.round(width * scale), Math.round(height * scale), Gravity.CENTER));
    }

    /**
     * Waits for a free input buffer rather than drop the frame: most frames only say what changed since the
     * last, so one lost would smear the picture until the next key frame.
     */
    private void decode(byte[] buf, int size, long pts) {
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

    /** Shows each decoded frame as soon as it's out, on its own thread so a slow read never holds the picture. */
    private void drain(MediaCodec c) {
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

    private void stopDecoder() {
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

    private void startAudio(byte[] buf) {
        ByteBuffer b = ByteBuffer.wrap(buf);
        int rate = b.getInt();
        int channels = b.getInt();
        stopAudio();
        int mask = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        int min = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) return;
        // The stream-type constructor, for TVs older than AudioTrack.Builder (Android 6).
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
        player = new Thread(() -> playSound(t), "mirror-sound");
        player.start();
    }

    private void queueSound(byte[] buf, int size) {
        if (track == null) return;
        byte[] chunk = new byte[size];
        System.arraycopy(buf, 0, chunk, 0, size);
        while (!sound.offer(chunk)) sound.poll();
    }

    private void playSound(AudioTrack t) {
        try {
            while (track == t) {
                byte[] chunk = sound.take();
                if (chunk.length == 0) break;
                t.write(chunk, 0, chunk.length);
            }
        } catch (InterruptedException | IllegalStateException ignored) {
        }
    }

    private void stopAudio() {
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

    /** Shuts the socket before closing it: a plain close doesn't wake a read blocked on it on every Android version. */
    private static void hangUp(LocalSocket s) {
        if (s == null) return;
        try {
            s.shutdownInput();
        } catch (IOException ignored) {
        }
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }
}
