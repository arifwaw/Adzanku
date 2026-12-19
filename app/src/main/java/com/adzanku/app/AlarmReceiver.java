package com.adzanku.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        int type = intent.getIntExtra("type", 0);
        int prayer = intent.getIntExtra("prayer", 0);
        long start = intent.getLongExtra("start", System.currentTimeMillis());
        long end = intent.getLongExtra("end", System.currentTimeMillis());
        long at = intent.getLongExtra("at", 0L);

        Notifs.ensureChannels(ctx);
        Prefs prefs = new Prefs(ctx);

        if (type == AdzanScheduler.TYPE_ADZAN) {
            boolean started = false;
            if (prefs.adzanEnabled(prayer)) {
                try {
                    Intent s = new Intent(ctx, AdzanService.class)
                            .setAction(AdzanService.ACTION_PLAY)
                            .putExtra("prayer", prayer)
                            .putExtra("start", start)
                            .putExtra("end", end);
                    ctx.startForegroundService(s);
                    started = true;
                } catch (Exception e) {
                    started = false;
                }
            }
            if (!started) {
                Notifs.postEntry(ctx, prayer, start, end);
            }
        } else if (type == AdzanScheduler.TYPE_REMINDER) {
            Notifs.postReminder(ctx, prayer, end);
        }

        AdzanScheduler.scheduleNext(ctx, at);
    }
}
