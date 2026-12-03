package io.github.splinteredapex.apexdrive;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;

/**
 * Uses Android's built-in car mode. Turning it on makes the phone itself open Apex Drive (it is
 * registered as the car home screen), and while it's on the Home button returns to Apex Drive.
 * No special permission is needed.
 */
final class DriveMode {
    private DriveMode() {}

    static void start(Context c) {
        UiModeManager um = c.getSystemService(UiModeManager.class);
        if (um == null) return;
        try {
            um.enableCarMode(UiModeManager.ENABLE_CAR_MODE_GO_CAR_HOME);
        } catch (RuntimeException ignored) {
        }
    }

    static void stop(Context c) {
        UiModeManager um = c.getSystemService(UiModeManager.class);
        if (um == null) return;
        try {
            um.disableCarMode(0);
        } catch (RuntimeException ignored) {
        }
    }

    static boolean isOn(Context c) {
        UiModeManager um = c.getSystemService(UiModeManager.class);
        return um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR;
    }
}
