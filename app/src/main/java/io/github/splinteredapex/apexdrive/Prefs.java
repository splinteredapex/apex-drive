package io.github.splinteredapex.apexdrive;

import android.content.Context;
import android.content.SharedPreferences;

/** All user settings in one place. */
final class Prefs {
    static final String DEFAULT_CAR_NAME = "Car";
    static final String SOS_DESTINATION = "Noble's Hospital, Strang, Douglas, Isle of Man IM4 4RJ";

    static final String TILE_MUSIC = "music";
    static final String TILE_MAPS = "maps";
    static final String TILE_LOGGER = "logger";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("apexdrive", Context.MODE_PRIVATE);
    }

    static String carName(Context c) {
        String v = sp(c).getString("car_name", DEFAULT_CAR_NAME);
        return v == null || v.trim().isEmpty() ? DEFAULT_CAR_NAME : v.trim();
    }

    static void setCarName(Context c, String name) {
        sp(c).edit().putString("car_name", name == null ? "" : name.trim()).apply();
    }

    /** MAC address of the car, saved when picked from the paired list. Most reliable match. */
    static String carAddress(Context c) { return sp(c).getString("car_address", null); }

    static void setCarAddress(Context c, String address) {
        sp(c).edit().putString("car_address", address).apply();
    }

    static boolean closeOnDisconnect(Context c) { return sp(c).getBoolean("close_on_disconnect", true); }

    static void setCloseOnDisconnect(Context c, boolean v) {
        sp(c).edit().putBoolean("close_on_disconnect", v).apply();
    }

    static String tilePackage(Context c, String tile) { return sp(c).getString("tile_" + tile, null); }

    static void setTilePackage(Context c, String tile, String pkg) {
        sp(c).edit().putString("tile_" + tile, pkg).apply();
    }

    // When the car connects.
    static final String OPEN_NOTHING = "none";

    static boolean resumeMusicOnConnect(Context c) { return sp(c).getBoolean("resume_music", true); }

    static void setResumeMusicOnConnect(Context c, boolean v) { sp(c).edit().putBoolean("resume_music", v).apply(); }

    /** Which tile to open straight after connecting: none, maps or logger. */
    static String openOnConnect(Context c) { return sp(c).getString("open_on_connect", OPEN_NOTHING); }

    static void setOpenOnConnect(Context c, String tile) { sp(c).edit().putString("open_on_connect", tile).apply(); }

    // Display.
    static final String NIGHT_AUTO = "auto";
    static final String NIGHT_DAY = "day";
    static final String NIGHT_NIGHT = "night";

    static String nightMode(Context c) { return sp(c).getString("night_mode", NIGHT_AUTO); }

    static void setNightMode(Context c, String v) { sp(c).edit().putString("night_mode", v).apply(); }

    /** How much the app's own colours darken at full night: 0 = not at all, up to ~0.6. */
    static float nightDim(Context c) { return sp(c).getFloat("night_dim", 0.3f); }

    static void setNightDim(Context c, float v) { sp(c).edit().putFloat("night_dim", v).apply(); }

    static boolean useMph(Context c) { return sp(c).getBoolean("mph", true); }

    static void setUseMph(Context c, boolean v) { sp(c).edit().putBoolean("mph", v).apply(); }

    /** Last known position, for sunrise and sunset. Defaults to Douglas, Isle of Man. */
    static double lastLat(Context c) { return Double.longBitsToDouble(sp(c).getLong("lat", Double.doubleToLongBits(54.15))); }

    static double lastLon(Context c) { return Double.longBitsToDouble(sp(c).getLong("lon", Double.doubleToLongBits(-4.48))); }

    static void setLastPosition(Context c, double lat, double lon) {
        sp(c).edit().putLong("lat", Double.doubleToLongBits(lat)).putLong("lon", Double.doubleToLongBits(lon)).apply();
    }

    /** True between the car connecting and disconnecting. */
    static boolean driving(Context c) { return sp(c).getBoolean("driving", false); }

    static void setDriving(Context c, boolean v) { sp(c).edit().putBoolean("driving", v).apply(); }

    static long lastAutoLaunch(Context c) { return sp(c).getLong("last_auto_launch", 0); }

    static void setLastAutoLaunch(Context c, long t) { sp(c).edit().putLong("last_auto_launch", t).apply(); }
}
