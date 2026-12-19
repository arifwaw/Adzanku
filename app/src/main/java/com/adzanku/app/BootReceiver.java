package com.adzanku.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Menjadwalkan ulang alarm setelah HP restart, jam/zona waktu berubah, atau aplikasi diperbarui. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        AdzanScheduler.scheduleNext(ctx);
    }
}
