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

    static long lastAutoLaunch(Context c) { return sp(c).getLong("last_auto_launch", 0); }

    static void setLastAutoLaunch(Context c, long t) { sp(c).edit().putLong("last_auto_launch", t).apply(); }
}
