package io.github.splinteredapex.apexdrive;

import java.util.Calendar;
import java.util.TimeZone;

/** How dark it is outside, from the sun's height above the horizon (NOAA approximation). */
final class Sun {
    private Sun() {}

    /** Sun elevation in degrees at this position and moment. */
    static double elevation(double latDeg, double lonDeg, long utcMillis) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.setTimeInMillis(utcMillis);
        int doy = cal.get(Calendar.DAY_OF_YEAR);
        double minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60.0;
        double g = 2 * Math.PI / 365.0 * (doy - 1 + (minutes / 60.0 - 12) / 24.0);
        double eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g)
                - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
        double decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g)
                - 0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g)
                - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        double trueSolarMinutes = minutes + eqTime + 4 * lonDeg;
        double hourAngle = Math.toRadians(trueSolarMinutes / 4.0 - 180);
        double lat = Math.toRadians(latDeg);
        double cosZenith = Math.sin(lat) * Math.sin(decl) + Math.cos(lat) * Math.cos(decl) * Math.cos(hourAngle);
        cosZenith = Math.max(-1, Math.min(1, cosZenith));
        return 90 - Math.toDegrees(Math.acos(cosZenith));
    }

    /**
     * 0 in daylight, 1 when fully dark, blended through dusk and dawn
     * (from the sun 4 degrees up down to 5 degrees below the horizon).
     */
    static float darkness(double latDeg, double lonDeg, long utcMillis) {
        double e = elevation(latDeg, lonDeg, utcMillis);
        double f = (4 - e) / 9.0;
        return (float) Math.max(0, Math.min(1, f));
    }
}
