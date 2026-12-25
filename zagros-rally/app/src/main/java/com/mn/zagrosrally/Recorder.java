package com.mn.zagrosrally;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Surface;
import android.view.WindowManager;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Films the game while it is played: the finished picture of the screen goes straight into the phone's own video chip, so the game itself has
 * nothing more to draw. With it goes the sound of the game alone, never the microphone. The film lands in the gallery, folder "Drive Kurdistan".
 * It runs only while the game is in front: leaving the game ends and saves the film, so nothing else is ever filmed.
 */
@android.annotation.TargetApi(29)
public class Recorder extends Service {
    /** What the game hears of it: on | off | err. Always on the main thread. */
    interface Ear {
        void rec(String what, Uri film, String why);
    }

    static Ear ear;
    static Recorder now;
    private static final String CODE = "code", DATA = "data", SHORT = "short", RATE = "rate", SOUND = "sound";
    private static final int FPS = 30, HZ = 44100;
    /** A little below the 4 GB an MP4 file may have. */
    private static final long FULL = 3_800_000_000L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaCodec video;
    private Surface surface;
    private MediaMuxer muxer;
    private ParcelFileDescriptor out;
    private Uri film;
    private Thread videoThread, audioThread;
    private volatile boolean ending, begun;
    private volatile String fault;

    // all of these only under "lock"
    private final Object lock = new Object();
    private final List<Sample> early = new ArrayList<>();
    private MediaFormat videoFormat, audioFormat;
    private boolean audioWanted, running;
    private int videoTrack, audioTrack = -1;
    private long base = -1, bytes, lastAudio = -1;

    private static final class Sample {
        final boolean video;
        final ByteBuffer data;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

        Sample(boolean video, ByteBuffer from, MediaCodec.BufferInfo i) {
            this.video = video;
            data = ByteBuffer.allocateDirect(i.size);
            data.put(from);
            data.flip();
            info.set(0, i.size, i.presentationTimeUs, i.flags);
        }
    }

    static void start(Activity a, int code, Intent data, int shortSide, int rate, boolean sound) {
        a.startForegroundService(new Intent(a, Recorder.class).putExtra(CODE, code).putExtra(DATA, data)
                .putExtra(SHORT, shortSide).putExtra(RATE, rate).putExtra(SOUND, sound));
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    @SuppressWarnings("deprecation") // the newer form of getParcelableExtra is only for Android 13 on
    public int onStartCommand(Intent i, int flags, int id) {
        try {
            NotificationManager n = getSystemService(NotificationManager.class);
            n.createNotificationChannel(new NotificationChannel("rec", getString(R.string.rec), NotificationManager.IMPORTANCE_LOW));
            Notification note = new Notification.Builder(this, "rec").setSmallIcon(R.drawable.rec).setContentTitle(getString(R.string.rec))
                    .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .setOngoing(true).build();
            startForeground(5, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            if (now != null || i == null) {
                if (now == null) stopSelf();
                return START_NOT_STICKY;
            }
            now = this;
            Intent data = i.getParcelableExtra(DATA);
            projection = getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra(CODE, 0), data);
            begin(i.getIntExtra(SHORT, 1080), i.getIntExtra(RATE, 14_000_000), i.getBooleanExtra(SOUND, true));
            begun = true;
            tell("on", null, "");
        } catch (Exception e) {
            fault = String.valueOf(e);
            finish();
        }
        return START_NOT_STICKY;
    }

    private void tell(String what, Uri u, String why) {
        main.post(() -> {
            if (ear != null) ear.rec(what, u, why);
        });
    }

    @SuppressWarnings("deprecation") // the size of the whole screen on Android 10
    private Point screen() {
        WindowManager w = getSystemService(WindowManager.class);
        Point p = new Point();
        DisplayManager d = getSystemService(DisplayManager.class);
        d.getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealSize(p);
        if (p.x <= 0) w.getDefaultDisplay().getRealSize(p);
        return new Point(Math.max(p.x, p.y), Math.min(p.x, p.y)); // the game always lies on its side
    }

    private void begin(int shortSide, int rate, boolean sound) throws IOException {
        Point s = screen();
        video = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        MediaCodecInfo.VideoCapabilities can = video.getCodecInfo().getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).getVideoCapabilities();
        int w = 0, h = 0;
        for (int side : new int[]{shortSide, 1080, 720, 480}) {
            if (side > shortSide) continue;
            float k = Math.min(1f, side / (float) s.y);
            w = Math.round(s.x * k / 8) * 8;
            h = Math.round(s.y * k / 8) * 8;
            if (can.isSizeSupported(w, h)) break;
        }
        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE, can.getBitrateRange().clamp(rate));
        f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        f.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, FPS); // the pictures between are not even encoded
        f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 200_000);
        video.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        surface = video.createInputSurface();
        video.start();

        ContentValues c = new ContentValues();
        c.put(MediaStore.MediaColumns.DISPLAY_NAME, "Drive Kurdistan " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(new Date()) + ".mp4");
        c.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        c.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Drive Kurdistan");
        c.put(MediaStore.MediaColumns.IS_PENDING, 1);
        film = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c);
        if (film == null) throw new IOException("no file");
        out = getContentResolver().openFileDescriptor(film, "rw");
        if (out == null) throw new IOException("no stream");
        muxer = new MediaMuxer(out.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

        AudioRecord ears = sound ? ears() : null;
        audioWanted = ears != null;

        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                finish(); // the player ended it from the phone's own bar, or the screen was locked
            }
        }, main);
        display = projection.createVirtualDisplay("film", w, h, getResources().getDisplayMetrics().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null);
        videoThread = new Thread(this::filming, "film");
        videoThread.start();
        if (ears != null) {
            audioThread = new Thread(() -> hearing(ears), "film-sound");
            audioThread.start();
        }
    }

    /** The sound the game itself plays; null when the player did not allow it. */
    private AudioRecord ears() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null;
        try {
            AudioFormat a = new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HZ).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build();
            int min = AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord r = new AudioRecord.Builder().setAudioFormat(a).setBufferSizeInBytes(Math.max(min * 2, 65536))
                    .setAudioPlaybackCaptureConfig(new AudioPlaybackCaptureConfiguration.Builder(projection).addMatchingUid(getApplicationInfo().uid)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()).build();
            if (r.getState() == AudioRecord.STATE_INITIALIZED) return r;
            r.release();
        } catch (RuntimeException e) {
            tell("log", null, "film sound " + e);
        }
        return null;
    }

    /** Takes the finished pictures from the video chip. */
    private void filming() {
        MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
        long until = 0;
        try {
            while (true) {
                if (ending) {
                    if (until == 0) {
                        until = System.nanoTime() + 2_500_000_000L;
                        video.signalEndOfInputStream();
                    } else if (System.nanoTime() > until) return;
                }
                int n = video.dequeueOutputBuffer(i, 50_000);
                if (n == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized (lock) {
                        videoFormat = video.getOutputFormat();
                        open();
                    }
                } else if (n >= 0) {
                    ByteBuffer b = video.getOutputBuffer(n);
                    if (b != null && i.size > 0 && (i.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) write(true, b, i);
                    video.releaseOutputBuffer(n, false);
                    if ((i.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
                }
            }
        } catch (RuntimeException e) {
            if (fault == null) fault = "film " + e;
            finish();
        }
    }

    private void hearing(AudioRecord ears) {
        MediaCodec a = null;
        try {
            a = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, HZ, 2);
            f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 160_000);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            a.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            a.start();
            ears.startRecording();
            byte[] pcm = new byte[4096];
            MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
            long from = -1, frames = 0;
            while (!ending) {
                int got = ears.read(pcm, 0, pcm.length);
                if (got < 0) throw new IllegalStateException("read " + got);
                if (got == 0) continue;
                // the clock of the pictures; counted by samples, and set again when the two have come apart
                long real = System.nanoTime() / 1000 - got / 4 * 1_000_000L / HZ, at = from + frames * 1_000_000L / HZ;
                if (from < 0 || Math.abs(real - at) > 150_000) {
                    from = from < 0 ? real : Math.max(real, at);
                    frames = 0;
                    at = from;
                }
                frames += got / 4;
                int n = a.dequeueInputBuffer(20_000);
                if (n >= 0) {
                    ByteBuffer b = a.getInputBuffer(n);
                    if (b == null) continue;
                    b.clear();
                    b.put(pcm, 0, got);
                    a.queueInputBuffer(n, 0, got, at, 0);
                }
                while ((n = a.dequeueOutputBuffer(i, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (n == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        synchronized (lock) {
                            audioFormat = a.getOutputFormat();
                            open();
                        }
                    } else if (n >= 0) {
                        ByteBuffer b = a.getOutputBuffer(n);
                        if (b != null && i.size > 0 && (i.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) write(false, b, i);
                        a.releaseOutputBuffer(n, false);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            tell("log", null, "film sound " + e);
        } finally {
            synchronized (lock) {
                if (audioFormat == null) { // a film without sound is better than none
                    audioWanted = false;
                    try {
                        open();
                    } catch (RuntimeException e) {
                        if (fault == null) fault = "open " + e;
                    }
                }
            }
            try {
                ears.release();
                if (a != null) a.release();
            } catch (RuntimeException ignored) {
                // it was not running
            }
        }
    }

    /** Opens the file as soon as both tracks are known. Under "lock". */
    private void open() {
        if (running || videoFormat == null || audioWanted && audioFormat == null) return;
        videoTrack = muxer.addTrack(videoFormat);
        if (audioFormat != null) audioTrack = muxer.addTrack(audioFormat);
        muxer.start();
        running = true;
        for (Sample s : early) if (s.video) {
            base = s.info.presentationTimeUs;
            break;
        }
        for (Sample s : early) put(s.video, s.data, s.info);
        early.clear();
    }

    private void write(boolean isVideo, ByteBuffer b, MediaCodec.BufferInfo i) {
        b.position(i.offset);
        b.limit(i.offset + i.size);
        synchronized (lock) {
            if (!running) {
                if (early.size() < 600) early.add(new Sample(isVideo, b, i));
                return;
            }
            put(isVideo, b, i);
        }
    }

    private void put(boolean isVideo, ByteBuffer b, MediaCodec.BufferInfo i) {
        if (base < 0 && isVideo) base = i.presentationTimeUs;
        long t = i.presentationTimeUs - base;
        if (base < 0 || t < 0 || !isVideo && (audioTrack < 0 || t <= lastAudio)) return;
        if (!isVideo) lastAudio = t;
        MediaCodec.BufferInfo o = new MediaCodec.BufferInfo();
        o.set(b.position(), b.remaining(), t, i.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME);
        muxer.writeSampleData(isVideo ? videoTrack : audioTrack, b, o);
        bytes += o.size;
        if (bytes > FULL) finish();
    }

    /** Ends the film and puts it into the gallery. May be called from anywhere and more than once. */
    void finish() {
        synchronized (this) {
            if (ending) return;
            ending = true;
        }
        new Thread(this::close, "film-end").start();
    }

    private static void quietly(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException ignored) {
            // it was never opened or is closed already
        }
    }

    private void close() {
        for (Thread t : new Thread[]{audioThread, videoThread}) {
            try {
                if (t != null) t.join(4000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (display != null) quietly(display::release);
        boolean good = false;
        synchronized (lock) {
            if (running && bytes > 0) {
                try {
                    muxer.stop();
                    good = true;
                } catch (RuntimeException e) {
                    if (fault == null) fault = "close " + e;
                }
            }
            running = false;
            videoFormat = null;
            if (muxer != null) quietly(muxer::release);
        }
        if (video != null) quietly(video::release);
        if (surface != null) quietly(surface::release);
        if (projection != null) quietly(projection::stop);
        try {
            if (out != null) out.close();
        } catch (IOException ignored) {
            // written already
        }
        if (film != null) {
            try {
                if (good) {
                    ContentValues c = new ContentValues();
                    c.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(film, c, null, null);
                } else getContentResolver().delete(film, null, null);
            } catch (RuntimeException e) {
                fault = "gallery " + e;
                good = false;
            }
        }
        tell(good ? "off" : "err", good ? film : null, fault == null ? begun ? "" : "not begun" : fault);
        main.post(() -> {
            if (now == this) now = null;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
    }

    @Override
    public void onTaskRemoved(Intent i) {
        finish();
    }

    /** Is there the phone for it? */
    static boolean can(Context c) {
        return c.getSystemService(MediaProjectionManager.class) != null;
    }
}
