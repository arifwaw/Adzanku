package com.adzanku.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.graphics.drawable.Icon;
import android.media.RingtoneManager;
import android.net.Uri;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Channel notifikasi dan pembuat notifikasi. */
public final class Notifs {

    /** Notifikasi "waktu masuk" + pemutaran adzan (tanpa suara bawaan notifikasi). */
    public static final String CH_ADZAN = "adzan_masuk";
    /** Pengingat "waktu hampir habis" (dengan nada notifikasi). */
    public static final String CH_REMIND = "adzan_pengingat";

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private Notifs() {}

    public static void ensureChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);

        NotificationChannel a = new NotificationChannel(
                CH_ADZAN, "Waktu sholat masuk", NotificationManager.IMPORTANCE_LOW);
        a.setDescription("Notifikasi saat waktu sholat masuk dan saat adzan diputar");
        a.setSound(null, null);
        a.enableVibration(false);
        nm.createNotificationChannel(a);

        NotificationChannel r = new NotificationChannel(
                CH_REMIND, "Pengingat waktu hampir habis", NotificationManager.IMPORTANCE_HIGH);
        r.setDescription("Pengingat bahwa waktu sholat sebentar lagi berakhir");
        Uri tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        r.setSound(tone, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        r.enableVibration(true);
        r.setVibrationPattern(new long[] {0, 400, 200, 400});
        nm.createNotificationChannel(r);
    }

    private static PendingIntent openApp(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static String hm(long millis) {
        return HM.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    public static int entryId(int prayer) {
        return 3000 + prayer;
    }

    /** Notifikasi biasa "waktu X telah masuk" (tanpa tombol berhenti). */
    public static Notification entry(Context ctx, int prayer, long startMs, long endMs) {
        String name = PrayerCalc.P_NAMES[prayer];
        String text = "Pukul " + hm(startMs) + " · berakhir " + hm(endMs) + ". Yuk, segera sholat.";
        return new Notification.Builder(ctx, CH_ADZAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Waktu " + name + " telah masuk")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp(ctx))
                .setAutoCancel(true)
                .build();
    }

    /** Notifikasi layanan yang sedang memutar adzan, dengan tombol Hentikan. */
    public static Notification playing(Context ctx, int prayer, long startMs, long endMs, boolean test) {
        String name = PrayerCalc.P_NAMES[prayer];
        Intent stop = new Intent(ctx, AdzanService.class).setAction(AdzanService.ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                ctx, 11, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String title = test ? "Tes adzan " + name : "Adzan " + name;
        String text = test ? "Memutar suara contoh" : "Waktu " + name + " telah masuk · berakhir " + hm(endMs);
        return new Notification.Builder(ctx, CH_ADZAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(openApp(ctx))
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(ctx, R.drawable.ic_notif), "Hentikan", stopPi).build())
                .build();
    }

    public static void postEntry(Context ctx, int prayer, long startMs, long endMs) {
        ensureChannels(ctx);
        ctx.getSystemService(NotificationManager.class)
                .notify(entryId(prayer), entry(ctx, prayer, startMs, endMs));
    }

    /** Pengingat waktu hampir habis. */
    public static void postReminder(Context ctx, int prayer, long endMs) {
        ensureChannels(ctx);
        long left = Math.max(1, Math.round((endMs - System.currentTimeMillis()) / 60000.0));
        String name = PrayerCalc.P_NAMES[prayer];
        String text = "Waktu " + name + " tinggal " + left + " menit lagi (berakhir " + hm(endMs)
                + "). Segera tunaikan sholat.";
        Notification n = new Notification.Builder(ctx, CH_REMIND)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Waktu " + name + " hampir habis")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp(ctx))
                .setAutoCancel(true)
                .build();
        ctx.getSystemService(NotificationManager.class).notify(2000 + prayer, n);
    }
}
