package com.darajahabib.prayertimes;

/**
 * Prayer-time calculation.
 *
 * Port of the PrayTimes algorithm (Breathe Combine / praytimes.org) for the
 * common calculation methods. All results are local clock hours (0-24).
 */
public final class PrayerTimes {
    public static final int ASR_STANDARD = 0;
    public static final int ASR_HANAFI = 1;

    public static final int HL_MIDDLE = 0;
    public static final int HL_ANGLE = 1;
    public static final int HL_ONE_SEVENTH = 2;
    public static final int HL_OFF = 3;

    public static final int MWL = 0;
    public static final int ISNA = 1;
    public static final int EGYPT = 2;
    public static final int KARACHI = 3;
    public static final int UMM_ALQURA = 4;

    // Fajr sun angle; for Umm al-Qura, Isha is 90 minutes after Maghrib.
    private static final double[] FAJR_ANGLE = {18, 15, 19.5, 18, 18.5};
    private static final double[] ISHA_ANGLE = {17, 15, 17.5, 18, 0};
    private static final boolean[] ISHA_MIN = {false, false, false, false, true};

    private PrayerTimes() {
    }

    /**
     * @return {imsak, fajr, sunrise, dhuhr, asr, sunset, maghrib, isha} in local hours.
     */
    public static double[] compute(int year, int month, int day, double lat, double lng, double tz,
            int method, int asrType, int highLatMode, int imsakOffsetMin) {
        double jDate = julian(year, month, day) - lng / (15.0 * 24.0);

        double fajr = sunAngleTime(FAJR_ANGLE[method], 5.0 / 24.0, true, lat, jDate);
        double sunrise = sunAngleTime(riseSetAngle(0), 6.0 / 24.0, true, lat, jDate);
        double dhuhr = midDay(12.0 / 24.0, lat, jDate);
        double asr = asrTime(asrType, 13.0 / 24.0, lat, jDate);
        double sunset = sunAngleTime(riseSetAngle(0), 18.0 / 24.0, false, lat, jDate);
        double maghrib = sunset;
        double isha = ISHA_MIN[method]
                ? Double.NaN
                : sunAngleTime(ISHA_ANGLE[method], 18.0 / 24.0, false, lat, jDate);

        double tzAdjust = tz - lng / 15.0;
        fajr += tzAdjust;
        sunrise += tzAdjust;
        dhuhr += tzAdjust;
        asr += tzAdjust;
        sunset += tzAdjust;
        maghrib += tzAdjust;
        isha += tzAdjust;

        if (highLatMode != HL_OFF) {
            double night = diffHour(sunset, sunrise);
            fajr = adjustHL(fajr, sunrise, FAJR_ANGLE[method], night, true, highLatMode);
            if (!ISHA_MIN[method]) {
                isha = adjustHL(isha, sunset, ISHA_ANGLE[method], night, false, highLatMode);
            }
            maghrib = adjustHL(maghrib, sunset, 0, night, false, highLatMode);
        }
        if (ISHA_MIN[method]) {
            isha = maghrib + 90.0 / 60.0;
        }
        double imsak = fajr - imsakOffsetMin / 60.0;
        double midnight = sunset + diffHour(sunset, sunrise) / 2.0;

        return new double[]{
                fixHour(imsak), fixHour(fajr), fixHour(sunrise), fixHour(dhuhr),
                fixHour(asr), fixHour(sunset), fixHour(maghrib), fixHour(isha)
        };
    }

    private static double riseSetAngle(double elevation) {
        return 0.833 + 0.0347 * Math.sqrt(elevation);
    }

    private static double midDay(double time, double lat, double jDate) {
        double eqt = sunPosition(jDate + time)[1];
        return fixHour(12 - eqt);
    }

    private static double sunAngleTime(double angle, double time, boolean ccw, double lat, double jDate) {
        double decl = sunPosition(jDate + time)[0];
        double noon = midDay(time, lat, jDate);
        double val = (-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat));
        double t = Math.toDegrees(Math.acos(val)) / 15.0;
        return fixHour(noon + (ccw ? -t : t));
    }

    private static double asrTime(int asrType, double time, double lat, double jDate) {
        double decl = sunPosition(jDate + time)[0];
        double factor = asrType == ASR_HANAFI ? 2 : 1;
        double angle = -arccot(factor + tan(Math.abs(lat - decl)));
        return sunAngleTime(angle, time, false, lat, jDate);
    }

    /** @return {declination, equation of time} */
    private static double[] sunPosition(double jd) {
        double d = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * sin(g) + 0.020 * sin(2 * g));
        double e = 23.439 - 0.00000036 * d;

        double ra = arctan2(cos(e) * sin(l), cos(l)) / 15.0;
        double eqt = q / 15.0 - fixHour(ra);
        double decl = arcsin(sin(e) * sin(l));
        return new double[]{decl, eqt};
    }

    private static double julian(int year, int month, int day) {
        int y = year;
        int m = month;
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        int a = y / 100;
        int b = 2 - a + a / 4;
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5;
    }

    private static double adjustHL(double time, double base, double angle, double night,
            boolean ccw, int highLatMode) {
        double portion = nightPortion(angle, night, highLatMode);
        double diff = ccw ? timeDiff(time, base) : timeDiff(base, time);
        if (Double.isNaN(time) || diff > portion) {
            time = base + (ccw ? -portion : portion);
        }
        return time;
    }

    private static double nightPortion(double angle, double night, int highLatMode) {
        double fraction;
        switch (highLatMode) {
            case HL_ANGLE:
                fraction = angle / 60.0;
                break;
            case HL_ONE_SEVENTH:
                fraction = 1.0 / 7.0;
                break;
            case HL_OFF:
                return 0;
            default:
                fraction = 1.0 / 2.0;
        }
        return fraction * night;
    }

    private static double diffHour(double t1, double t2) {
        return fixHour(t2 - t1);
    }

    private static double timeDiff(double t1, double t2) {
        return fixHour(t2 - t1);
    }

    private static double fixHour(double h) {
        return fix(h, 24.0);
    }

    private static double fixAngle(double a) {
        return fix(a, 360.0);
    }

    private static double fix(double a, double mode) {
        double r = a % mode;
        if (r < 0) r += mode;
        return r;
    }

    /** Device UTC offset in hours for local midnight on the given date (DST aware). */
    public static double tzOffset(int year, int month, int day) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, 0, 0, 0);
        return java.util.TimeZone.getDefault().getOffset(c.getTimeInMillis()) / 3600000.0;
    }

    private static double sin(double d) {
        return Math.sin(Math.toRadians(d));
    }

    private static double cos(double d) {
        return Math.cos(Math.toRadians(d));
    }

    private static double tan(double d) {
        return Math.tan(Math.toRadians(d));
    }

    private static double arcsin(double x) {
        return Math.toDegrees(Math.asin(x));
    }

    private static double arccos(double x) {
        return Math.toDegrees(Math.acos(x));
    }

    private static double arctan(double x) {
        return Math.toDegrees(Math.atan(x));
    }

    private static double arccot(double x) {
        return arctan(1.0 / x);
    }

    private static double arctan2(double y, double x) {
        return Math.toDegrees(Math.atan2(y, x));
    }
}
