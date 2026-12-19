package com.adzanku.app;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Perhitungan waktu sholat (metode Kemenag RI: Subuh 20 derajat, Isya 18 derajat,
 * Ashar mazhab Syafi'i, ihtiyat +2 menit). Murni Java, tanpa dependensi Android.
 */
public final class PrayerCalc {

    /** Indeks pada array 6 waktu (termasuk Terbit). */
    public static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, MAGHRIB = 4, ISHA = 5;

    /** Lima sholat wajib: indeks 0..4. */
    public static final String[] P_NAMES = {"Subuh", "Dzuhur", "Ashar", "Maghrib", "Isya"};
    public static final String[] P_KEYS = {"subuh", "dzuhur", "ashar", "maghrib", "isya"};
    /** Pemetaan indeks sholat (0..4) ke indeks array 6 waktu. */
    public static final int[] P_SLOT = {FAJR, DHUHR, ASR, MAGHRIB, ISHA};

    private static final double FAJR_ANGLE = 20.0;
    private static final double ISHA_ANGLE = 18.0;
    private static final double RISE_SET_ANGLE = 0.833;
    private static final int IHTIYAT_MIN = 2;

    private PrayerCalc() {}

    /** Jadwal satu hari: Subuh, Terbit, Dzuhur, Ashar, Maghrib, Isya. */
    public static final class Day {
        public final LocalDate date;
        public final ZonedDateTime[] t;

        Day(LocalDate date, ZonedDateTime[] t) {
            this.date = date;
            this.t = t;
        }
    }

    public static Day compute(LocalDate date, double lat, double lng, ZoneId zone) {
        double tz = zone.getRules()
                .getOffset(date.atTime(12, 0).atZone(zone).toInstant())
                .getTotalSeconds() / 3600.0;
        double jd = julian(date.getYear(), date.getMonthValue(), date.getDayOfMonth())
                - lng / (15.0 * 24.0);

        double[] h = new double[6];
        h[FAJR] = sunAngleTime(jd, lat, FAJR_ANGLE, 5 / 24.0, true);
        h[SUNRISE] = sunAngleTime(jd, lat, RISE_SET_ANGLE, 6 / 24.0, true);
        h[DHUHR] = midDay(jd, 12 / 24.0);
        h[ASR] = asrTime(jd, lat, 1.0, 13 / 24.0);
        h[MAGHRIB] = sunAngleTime(jd, lat, RISE_SET_ANGLE, 18 / 24.0, false);
        h[ISHA] = sunAngleTime(jd, lat, ISHA_ANGLE, 18 / 24.0, false);

        ZonedDateTime[] out = new ZonedDateTime[6];
        for (int i = 0; i < 6; i++) {
            double local = h[i] + tz - lng / 15.0;
            long minutes = Math.round(local * 60.0);
            minutes += (i == SUNRISE) ? -IHTIYAT_MIN : IHTIYAT_MIN;
            out[i] = date.atStartOfDay(zone).plusMinutes(minutes);
        }
        return new Day(date, out);
    }

    /**
     * Akhir waktu sholat: Subuh->Terbit, Dzuhur->Ashar, Ashar->Maghrib,
     * Maghrib->Isya, Isya->tengah malam (titik tengah Maghrib hingga Subuh esok).
     */
    public static ZonedDateTime endOf(int prayer, Day today, Day tomorrow) {
        switch (prayer) {
            case 0: return today.t[SUNRISE];
            case 1: return today.t[ASR];
            case 2: return today.t[MAGHRIB];
            case 3: return today.t[ISHA];
            default:
                long a = today.t[MAGHRIB].toInstant().toEpochMilli();
                long b = tomorrow.t[FAJR].toInstant().toEpochMilli();
                return ZonedDateTime.ofInstant(
                        java.time.Instant.ofEpochMilli(a + (b - a) / 2), today.t[MAGHRIB].getZone());
        }
    }

    // ---------- astronomi ----------

    private static double julian(int y, int m, int d) {
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        double a = Math.floor(y / 100.0);
        double b = 2 - a + Math.floor(a / 4.0);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }

    /** @return {deklinasi (derajat), equation of time (jam)} */
    private static double[] sunPosition(double jd) {
        double dd = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * dd);
        double q = fixAngle(280.459 + 0.98564736 * dd);
        double l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g));
        double e = 23.439 - 0.00000036 * dd;
        double ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0;
        double eqt = q / 15.0 - fixHour(ra);
        double decl = darcsin(dsin(e) * dsin(l));
        return new double[] {decl, eqt};
    }

    private static double midDay(double jd, double t) {
        return fixHour(12 - sunPosition(jd + t)[1]);
    }

    private static double sunAngleTime(double jd, double lat, double angle, double t, boolean ccw) {
        double decl = sunPosition(jd + t)[0];
        double noon = midDay(jd, t);
        double term = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat));
        term = Math.max(-1.0, Math.min(1.0, term));
        return noon + (ccw ? -1 : 1) * darccos(term) / 15.0;
    }

    private static double asrTime(double jd, double lat, double factor, double t) {
        double decl = sunPosition(jd + t)[0];
        double angle = -darccot(factor + dtan(Math.abs(lat - decl)));
        return sunAngleTime(jd, lat, angle, t, false);
    }

    // ---------- trigonometri derajat ----------

    private static double dtr(double d) { return d * Math.PI / 180.0; }
    private static double rtd(double r) { return r * 180.0 / Math.PI; }
    private static double dsin(double d) { return Math.sin(dtr(d)); }
    private static double dcos(double d) { return Math.cos(dtr(d)); }
    private static double dtan(double d) { return Math.tan(dtr(d)); }
    private static double darcsin(double x) { return rtd(Math.asin(x)); }
    private static double darccos(double x) { return rtd(Math.acos(x)); }
    private static double darctan2(double y, double x) { return rtd(Math.atan2(y, x)); }
    private static double darccot(double x) { return rtd(Math.atan(1.0 / x)); }

    private static double fixAngle(double a) {
        a = a - 360.0 * Math.floor(a / 360.0);
        return a < 0 ? a + 360.0 : a;
    }

    private static double fixHour(double a) {
        a = a - 24.0 * Math.floor(a / 24.0);
        return a < 0 ? a + 24.0 : a;
    }
}
