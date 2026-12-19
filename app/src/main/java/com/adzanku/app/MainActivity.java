package com.adzanku.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_LOC = 1, REQ_NOTIF = 2, REQ_PICK = 100;

    private final DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            ui.postDelayed(this, 1000);
        }
    };

    private Prefs prefs;
    private TextView tvPlace, tvNext, tvCountdown, tvCurrent, tvReminderMin;
    private final TextView[] tvTime = new TextView[5];
    private final TextView[] tvSound = new TextView[5];
    private final LinearLayout[] rows = new LinearLayout[5];
    private int pickingFor = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);

        tvPlace = findViewById(R.id.tvPlace);
        tvNext = findViewById(R.id.tvNext);
        tvCountdown = findViewById(R.id.tvCountdown);
        tvCurrent = findViewById(R.id.tvCurrent);
        tvReminderMin = findViewById(R.id.tvReminderMin);

        int[] rowIds = {R.id.rowSubuh, R.id.rowDzuhur, R.id.rowAshar, R.id.rowMaghrib, R.id.rowIsya};
        for (int i = 0; i < 5; i++) {
            final int p = i;
            LinearLayout row = findViewById(rowIds[i]);
            rows[i] = row;
            ((TextView) row.findViewById(R.id.tvName)).setText(PrayerCalc.P_NAMES[i]);
            tvTime[i] = row.findViewById(R.id.tvTime);
            tvSound[i] = row.findViewById(R.id.tvSound);

            Switch sw = row.findViewById(R.id.swAdzan);
            sw.setChecked(prefs.adzanEnabled(i));
            sw.setOnCheckedChangeListener((CompoundButton v, boolean on) -> prefs.setAdzanEnabled(p, on));

            row.findViewById(R.id.btnTest).setOnClickListener(v -> testAdzan(p));
            row.findViewById(R.id.btnPick).setOnClickListener(v -> pickSound(p));
            tvSound[i].setOnClickListener(v -> {
                if (prefs.soundUri(p) != null) {
                    prefs.setSoundUri(p, null);
                    Toast.makeText(this, "Kembali ke suara bawaan " + PrayerCalc.P_NAMES[p], Toast.LENGTH_SHORT).show();
                    refresh();
                }
            });
        }

        findViewById(R.id.btnGps).setOnClickListener(v -> requestLocation());

        Switch swRem = findViewById(R.id.swReminder);
        swRem.setChecked(prefs.reminderEnabled());
        swRem.setOnCheckedChangeListener((v, on) -> {
            prefs.setReminderEnabled(on);
            AdzanScheduler.scheduleNext(this);
        });

        Button minus = findViewById(R.id.btnMinus);
        Button plus = findViewById(R.id.btnPlus);
        minus.setOnClickListener(v -> changeReminder(-5));
        plus.setOnClickListener(v -> changeReminder(5));

        Notifs.ensureChannels(this);
        askNotificationPermission();
        askExactAlarm();
        AdzanScheduler.scheduleNext(this);

        if (!prefs.hasLocation()) requestLocation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
    }

    private void changeReminder(int delta) {
        int m = Math.max(5, Math.min(60, prefs.reminderMinutes() + delta));
        prefs.setReminderMinutes(m);
        AdzanScheduler.scheduleNext(this);
        refresh();
    }

    // ---------- tampilan ----------

    private void refresh() {
        ZonedDateTime now = ZonedDateTime.now();
        List<AdzanScheduler.Slot> slots = AdzanScheduler.slots(prefs, now);
        long nowMs = now.toInstant().toEpochMilli();

        String place = prefs.placeName();
        String coords = String.format(Locale.US, "%.4f, %.4f", prefs.lat(), prefs.lng());
        tvPlace.setText((place.isEmpty() ? "Lokasi GPS" : place) + "\n" + coords);
        tvReminderMin.setText(prefs.reminderMinutes() + " menit sebelum habis");

        AdzanScheduler.Slot current = null, next = null;
        for (AdzanScheduler.Slot s : slots) {
            if (s.startMs() <= nowMs && nowMs < s.endMs()) current = s;
            if (s.startMs() > nowMs && (next == null || s.startMs() < next.startMs())) next = s;
        }

        // Jadwal hari ini pada daftar.
        for (int i = 0; i < 5; i++) {
            for (AdzanScheduler.Slot s : slots) {
                if (s.prayer == i && s.start.toLocalDate().equals(now.toLocalDate())) {
                    tvTime[i].setText(hm.format(s.start));
                }
            }
            tvSound[i].setText(prefs.soundUri(i) == null
                    ? "Suara: bawaan" : "Suara: pilihan Anda (ketuk untuk reset)");
            boolean active = current != null && current.prayer == i;
            rows[i].setBackgroundResource(active ? R.drawable.row_active : R.drawable.row_normal);
        }

        if (current != null) {
            Duration left = Duration.ofMillis(current.endMs() - nowMs);
            tvCurrent.setText("Sekarang waktu " + PrayerCalc.P_NAMES[current.prayer]
                    + " · tersisa " + fmt(left) + " (berakhir " + hm.format(current.end) + ")");
        } else {
            tvCurrent.setText("Belum masuk waktu sholat wajib");
        }

        if (next != null) {
            tvNext.setText("Menuju " + PrayerCalc.P_NAMES[next.prayer] + " · " + hm.format(next.start));
            tvCountdown.setText(fmt(Duration.ofMillis(next.startMs() - nowMs)));
        }
    }

    private static String fmt(Duration d) {
        long s = Math.max(0, d.getSeconds());
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
    }

    // ---------- izin ----------

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    private void askExactAlarm() {
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = getSystemService(AlarmManager.class);
            if (!am.canScheduleExactAlarms()) {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ---------- GPS ----------

    private void requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
            return;
        }
        fetchLocation();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_LOC) {
            boolean ok = false;
            for (int r : res) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
            if (ok) fetchLocation();
            else Toast.makeText(this, "Izin lokasi ditolak. Memakai lokasi sebelumnya.", Toast.LENGTH_LONG).show();
        }
    }

    @SuppressWarnings("MissingPermission")
    private void fetchLocation() {
        LocationManager lm = getSystemService(LocationManager.class);
        Toast.makeText(this, "Mencari lokasi GPS…", Toast.LENGTH_SHORT).show();

        // Pakai lokasi terakhir dulu agar cepat, lalu minta lokasi terbaru.
        Location best = null;
        for (String prov : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(prov);
            if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
        }
        if (best != null) applyLocation(best);

        String provider = null;
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) provider = LocationManager.GPS_PROVIDER;
        else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) provider = LocationManager.NETWORK_PROVIDER;
        if (provider == null) {
            if (best == null) {
                Toast.makeText(this, "Aktifkan GPS/Lokasi di pengaturan HP.", Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            }
            return;
        }
        lm.getCurrentLocation(provider, new CancellationSignal(), getMainExecutor(), loc -> {
            if (loc != null) applyLocation(loc);
            else if (prefs.hasLocation() == false)
                Toast.makeText(this, "Lokasi belum didapat, coba lagi di tempat terbuka.", Toast.LENGTH_LONG).show();
        });
    }

    private void applyLocation(Location loc) {
        prefs.setLocation(loc.getLatitude(), loc.getLongitude());
        AdzanScheduler.scheduleNext(this);
        refresh();
        final double lat = loc.getLatitude(), lng = loc.getLongitude();
        Executors.newSingleThreadExecutor().execute(() -> {
            String name = "";
            try {
                if (Geocoder.isPresent()) {
                    List<Address> a = new Geocoder(this, new Locale("id", "ID")).getFromLocation(lat, lng, 1);
                    if (a != null && !a.isEmpty()) {
                        Address ad = a.get(0);
                        String city = ad.getSubAdminArea() != null ? ad.getSubAdminArea() : ad.getLocality();
                        name = city == null ? "" : city;
                        if (ad.getAdminArea() != null) name += (name.isEmpty() ? "" : ", ") + ad.getAdminArea();
                    }
                }
            } catch (Exception ignored) {
            }
            final String n = name;
            ui.post(() -> {
                prefs.setPlaceName(n);
                refresh();
            });
        });
    }

    // ---------- suara ----------

    private void testAdzan(int p) {
        long now = System.currentTimeMillis();
        Intent s = new Intent(this, AdzanService.class)
                .setAction(AdzanService.ACTION_PLAY)
                .putExtra("prayer", p)
                .putExtra("start", now)
                .putExtra("end", now + 3600_000L)
                .putExtra("test", true);
        startForegroundService(s);
    }

    private void pickSound(int p) {
        pickingFor = p;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null && pickingFor >= 0) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            prefs.setSoundUri(pickingFor, uri.toString());
            Toast.makeText(this, "Suara adzan " + PrayerCalc.P_NAMES[pickingFor] + " diganti.", Toast.LENGTH_SHORT).show();
            refresh();
        }
    }
}
