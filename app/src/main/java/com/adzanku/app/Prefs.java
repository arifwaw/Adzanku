package com.adzanku.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Penyimpanan pengaturan sederhana (lokasi, suara per waktu, pengingat). */
public final class Prefs {

    // Default: Jakarta, dipakai sampai GPS berhasil memberi lokasi.
    public static final double DEFAULT_LAT = -6.2088;
    public static final double DEFAULT_LNG = 106.8456;

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences("adzanku", Context.MODE_PRIVATE);
    }

    public boolean hasLocation() {
        return sp.contains("lat") && sp.contains("lng");
    }

    public double lat() {
        return hasLocation() ? Double.parseDouble(sp.getString("lat", "0")) : DEFAULT_LAT;
    }

    public double lng() {
        return hasLocation() ? Double.parseDouble(sp.getString("lng", "0")) : DEFAULT_LNG;
    }

    public String placeName() {
        return sp.getString("place", hasLocation() ? "" : "Jakarta (default, belum ada GPS)");
    }

    public void setLocation(double lat, double lng) {
        sp.edit().putString("lat", Double.toString(lat)).putString("lng", Double.toString(lng)).apply();
    }

    public void setPlaceName(String name) {
        sp.edit().putString("place", name == null ? "" : name).apply();
    }

    public boolean adzanEnabled(int prayer) {
        return sp.getBoolean("adzan_" + prayer, true);
    }

    public void setAdzanEnabled(int prayer, boolean v) {
        sp.edit().putBoolean("adzan_" + prayer, v).apply();
    }

    /** URI suara pilihan pengguna, atau null jika memakai suara bawaan. */
    public String soundUri(int prayer) {
        return sp.getString("sound_" + prayer, null);
    }

    public void setSoundUri(int prayer, String uri) {
        SharedPreferences.Editor e = sp.edit();
        if (uri == null) e.remove("sound_" + prayer);
        else e.putString("sound_" + prayer, uri);
        e.apply();
    }

    public boolean reminderEnabled() {
        return sp.getBoolean("reminder_on", true);
    }

    public void setReminderEnabled(boolean v) {
        sp.edit().putBoolean("reminder_on", v).apply();
    }

    public int reminderMinutes() {
        return sp.getInt("reminder_min", 30);
    }

    public void setReminderMinutes(int m) {
        sp.edit().putInt("reminder_min", m).apply();
    }
}
