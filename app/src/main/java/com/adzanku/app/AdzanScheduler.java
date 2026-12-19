package com.adzanku.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Menjadwalkan SATU alarm tepat waktu berikutnya (adzan atau pengingat).
 * Setiap alarm berbunyi, receiver menjadwalkan alarm berikutnya.
 */
public final class AdzanScheduler {

    public static final String ACTION_ALARM = "com.adzanku.app.ALARM";
    public static final int TYPE_ADZAN = 1;
    public static final int TYPE_REMINDER = 2;
    private static final int REQ_CODE = 7001;

    private AdzanScheduler() {}

    /** Satu slot waktu sholat wajib. */
    public static final class Slot {
        public final int prayer;
        public final ZonedDateTime start;
        public final ZonedDateTime end;

        Slot(int prayer, ZonedDateTime start, ZonedDateTime end) {
            this.prayer = prayer;
            this.start = start;
            this.end = end;
        }

        public long startMs() { return start.toInstant().toEpochMilli(); }
        public long endMs() { return end.toInstant().toEpochMilli(); }
    }

    /** Semua slot sholat dari kemarin sampai lusa, terurut menurut waktu mulai. */
    public static List<Slot> slots(Prefs p, ZonedDateTime now) {
        ZoneId zone = now.getZone();
        double lat = p.lat();
        double lng = p.lng();
        Map<LocalDate, PrayerCalc.Day> cache = new HashMap<>();
        LocalDate today = now.toLocalDate();
        for (int off = -1; off <= 3; off++) {
            LocalDate d = today.plusDays(off);
            cache.put(d, PrayerCalc.compute(d, lat, lng, zone));
        }
        List<Slot> out = new ArrayList<>();
        for (int off = -1; off <= 2; off++) {
            LocalDate d = today.plusDays(off);
            PrayerCalc.Day day = cache.get(d);
            PrayerCalc.Day next = cache.get(d.plusDays(1));
            for (int i = 0; i < 5; i++) {
                out.add(new Slot(i, day.t[PrayerCalc.P_SLOT[i]], PrayerCalc.endOf(i, day, next)));
            }
        }
        return out;
    }

    public static void scheduleNext(Context ctx) {
        scheduleNext(ctx, 0L);
    }

    /** @param afterMs hanya pilih kejadian yang lebih akhir dari waktu ini (dan dari sekarang). */
    public static void scheduleNext(Context ctx, long afterMs) {
        Prefs p = new Prefs(ctx);
        ZonedDateTime now = ZonedDateTime.now();
        long threshold = Math.max(now.toInstant().toEpochMilli(), afterMs);
        long reminderLead = p.reminderMinutes() * 60_000L;

        long bestTime = Long.MAX_VALUE;
        int bestType = 0;
        Slot best = null;

        for (Slot s : slots(p, now)) {
            long a = s.startMs();
            if (a > threshold && a < bestTime) {
                bestTime = a;
                bestType = TYPE_ADZAN;
                best = s;
            }
            if (p.reminderEnabled()) {
                long r = s.endMs() - reminderLead;
                // Hanya jika pengingat jatuh setelah waktu masuk sholat itu sendiri.
                if (r > threshold && r > a && r < bestTime) {
                    bestTime = r;
                    bestType = TYPE_REMINDER;
                    best = s;
                }
            }
        }

        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        PendingIntent pi = pending(ctx, bestType, best, bestTime);
        if (best == null) {
            am.cancel(pi);
            return;
        }
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestTime, pi);
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestTime, pi);
        }
    }

    private static PendingIntent pending(Context ctx, int type, Slot s, long at) {
        Intent i = new Intent(ctx, AlarmReceiver.class).setAction(ACTION_ALARM);
        i.putExtra("type", type);
        if (s != null) {
            i.putExtra("prayer", s.prayer);
            i.putExtra("start", s.startMs());
            i.putExtra("end", s.endMs());
        }
        i.putExtra("at", at);
        return PendingIntent.getBroadcast(
                ctx, REQ_CODE, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
