package com.adzanku.app;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.IBinder;
import android.os.PowerManager;

/** Foreground service yang memutar suara adzan sesuai waktu sholat. */
public class AdzanService extends Service {

    public static final String ACTION_PLAY = "com.adzanku.app.PLAY";
    public static final String ACTION_STOP = "com.adzanku.app.STOP";

    private static final int NOTIF_ID = 1001;
    private static final int[] RAW = {
            R.raw.adzan_subuh, R.raw.adzan_dzuhur, R.raw.adzan_ashar,
            R.raw.adzan_maghrib, R.raw.adzan_isya
    };

    private MediaPlayer player;
    private PowerManager.WakeLock wakeLock;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopAll();
            return START_NOT_STICKY;
        }

        int prayer = Math.max(0, Math.min(4, intent.getIntExtra("prayer", 0)));
        long start = intent.getLongExtra("start", System.currentTimeMillis());
        long end = intent.getLongExtra("end", System.currentTimeMillis());
        boolean test = intent.getBooleanExtra("test", false);

        Notifs.ensureChannels(this);
        startForeground(NOTIF_ID,
                Notifs.playing(this, prayer, start, end, test),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);

        if (!test) {
            // Ganti dengan notifikasi biasa yang tetap ada setelah adzan selesai.
            Notifs.postEntry(this, prayer, start, end);
        }

        releasePlayer();
        acquireWakeLock();
        try {
            player = createPlayer(prayer);
            player.setOnCompletionListener(mp -> stopAll());
            player.setOnErrorListener((mp, what, extra) -> {
                stopAll();
                return true;
            });
            player.start();
        } catch (Exception e) {
            stopAll();
        }
        return START_NOT_STICKY;
    }

    private MediaPlayer createPlayer(int prayer) throws Exception {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();

        String custom = new Prefs(this).soundUri(prayer);
        if (custom != null) {
            try {
                MediaPlayer mp = new MediaPlayer();
                mp.setAudioAttributes(attrs);
                mp.setDataSource(this, Uri.parse(custom));
                mp.prepare();
                return mp;
            } catch (Exception ignored) {
                // File pilihan pengguna hilang atau izin dicabut: pakai suara bawaan.
            }
        }
        MediaPlayer mp = new MediaPlayer();
        mp.setAudioAttributes(attrs);
        android.content.res.AssetFileDescriptor afd = getResources().openRawResourceFd(RAW[prayer]);
        mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
        afd.close();
        mp.prepare();
        return mp;
    }

    private void acquireWakeLock() {
        if (wakeLock == null) {
            PowerManager pm = getSystemService(PowerManager.class);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adzanku:adzan");
        }
        if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
    }

    private void stopAll() {
        releasePlayer();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        releasePlayer();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
