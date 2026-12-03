package io.github.splinteredapex.apexdrive;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * Starts a recording in Apex Logger.
 *
 * Contract: Apex Drive starts Apex Logger's activity with action {@link #ACTION_START}. Apex Logger
 * begins recording at once (its own foreground service), then may close its screen. Older versions
 * that don't know the action are simply opened.
 */
final class ApexLogger {
    static final String ACTION_START = "io.github.splinteredapex.apexlogger.action.START_LOGGING";
    static final String EXTRA_SOURCE = "source";

    private ApexLogger() {}

    /** Returns true if Apex Logger accepted the start command (rather than just being opened). */
    static boolean startLogging(Context c) {
        String pkg = Apps.resolveTile(c, Prefs.TILE_LOGGER);
        if (pkg == null) {
            Toast.makeText(c, "Choose Apex Logger in Settings first", Toast.LENGTH_LONG).show();
            return false;
        }
        Intent start = new Intent(ACTION_START).setPackage(pkg)
                .putExtra(EXTRA_SOURCE, c.getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(start);
            return true;
        } catch (ActivityNotFoundException e) {
            Apps.open(c, pkg);
            Toast.makeText(c, "Press record in Apex Logger", Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
