package io.github.splinteredapex.apexdrive;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Apex Logger card: satellite status and one "Start logging" button, enabled only with a
 * good GPS fix (at least {@link #MIN_SATS} satellites used, fix less than 5 s old).
 */
final class LoggerCard {
    static final int REQUEST_LOCATION = 78;
    private static final int MIN_SATS = 4;
    private static final long FIX_MAX_AGE = 5000;

    private final Activity a;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private TextView count;
    private TextView status;
    private TextView button;
    private int inView;
    private int used;
    private long fixAt;
    private int fixSats;
    private float fixAccuracy = Float.MAX_VALUE;
    private boolean running;
    private String shown;

    private final GnssStatus.Callback gnss = new GnssStatus.Callback() {
        @Override public void onSatelliteStatusChanged(GnssStatus s) {
            int v = 0, u = 0;
            for (int i = 0; i < s.getSatelliteCount(); i++) {
                if (s.getCn0DbHz(i) > 0) v++;
                if (s.usedInFix(i)) u++;
            }
            inView = v;
            used = u;
            render();
        }
        @Override public void onStopped() { inView = 0; used = 0; render(); }
    };

    private final LocationListener fixes = new LocationListener() {
        @Override public void onLocationChanged(Location l) {
            fixAt = System.currentTimeMillis();
            fixSats = l.getExtras() == null ? 0 : l.getExtras().getInt("satellites", 0);
            fixAccuracy = l.hasAccuracy() ? l.getAccuracy() : Float.MAX_VALUE;
            double dLat = Math.abs(l.getLatitude() - Prefs.lastLat(a));
            double dLon = Math.abs(l.getLongitude() - Prefs.lastLon(a));
            if (dLat > 0.05 || dLon > 0.05) Prefs.setLastPosition(a, l.getLatitude(), l.getLongitude());
            render();
        }
        @Override public void onProviderEnabled(String provider) { render(); }
        @Override public void onProviderDisabled(String provider) { inView = 0; used = 0; render(); }
        @Override public void onStatusChanged(String provider, int st, Bundle extras) {}
    };

    private final Runnable ageCheck = new Runnable() {
        @Override public void run() {
            render();
            if (running) handler.postDelayed(this, 1000);
        }
    };

    LoggerCard(Activity a) {
        this.a = a;
        lm = a.getSystemService(LocationManager.class);
    }

    View build(boolean compact) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.panel(a, 18));
        int p = Ui.dp(a, compact ? 14 : 18);
        card.setPadding(p, p, p, p);
        String pkg = Apps.resolveTile(a, Prefs.TILE_LOGGER);
        card.addView(Ui.cardHeader(a, R.drawable.ic_timer, "Apex Logger", pkg == null ? "Choose app  ›" : "Open  ›",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openLogger(); }
                }));

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        count = Ui.text(a, "--", compact ? 34 : 40, Ui.TEXT, 300);
        count.setFontFeatureSettings("tnum");
        status = Ui.label(a, "", Ui.TEXT_DIM);
        status.setPadding(0, Ui.dp(a, 6), 0, 0);
        info.addView(count);
        info.addView(status);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        button = Ui.text(a, "Start logging", 18, Ui.ON_ACCENT, 600);
        button.setGravity(Gravity.CENTER);
        button.setPadding(Ui.dp(a, 26), 0, Ui.dp(a, 26), 0);
        button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { press(v); }
        });
        row.addView(button, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, compact ? 60 : 68)));

        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        shown = null;
        render();
        return card;
    }

    private boolean hasPermission() {
        return a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Satellites used in the fix; some receivers only report the count with the location. */
    private int inFix() { return Math.max(used, fixSats); }

    private boolean ready() {
        if (!hasPermission() || System.currentTimeMillis() - fixAt >= FIX_MAX_AGE) return false;
        return inFix() >= MIN_SATS || (used == 0 && fixAccuracy <= 15f);
    }

    void start() {
        running = true;
        inView = 0;
        used = 0;
        if (hasPermission() && lm != null) {
            try {
                lm.registerGnssStatusCallback(gnss, handler);
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, fixes, Looper.getMainLooper());
                Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (last == null) last = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (last != null) Prefs.setLastPosition(a, last.getLatitude(), last.getLongitude());
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        handler.removeCallbacks(ageCheck);
        handler.post(ageCheck);
    }

    void stop() {
        running = false;
        handler.removeCallbacks(ageCheck);
        if (lm != null) {
            try {
                lm.unregisterGnssStatusCallback(gnss);
                lm.removeUpdates(fixes);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void render() {
        if (button == null) return;
        boolean perm = hasPermission();
        boolean gpsOn = lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean ok = ready();
        // Only touch the views when something changed, so the screen stays idle.
        String key = perm + "|" + gpsOn + "|" + ok + "|" + inFix() + "|" + inView;
        if (key.equals(shown)) return;
        shown = key;
        if (!perm) {
            count.setText("GPS");
            status.setText("Location access needed");
            button.setText("Allow");
        } else {
            int n = inFix();
            if (n == 0 && ok) count.setText(String.valueOf(inView));
            else count.setText(n + (inView > 0 ? " / " + inView : ""));
            if (!gpsOn) status.setText("Location is off");
            else if (ok) status.setText("GPS fix · ready");
            else if (used > 0) status.setText("Satellites in fix · need " + MIN_SATS);
            else status.setText("Searching for satellites");
            button.setText("Start logging");
        }
        boolean enabled = !perm || ok;
        button.setEnabled(enabled);
        button.setTextColor(enabled ? Ui.ON_ACCENT : Ui.TEXT_FAINT);
        button.setBackground(enabled ? Ui.pressable(a, Ui.ACCENT, 14) : Ui.outline(a, Ui.STROKE, 14));
        status.setTextColor(ok ? Ui.ACCENT : Ui.TEXT_DIM);
        button.setContentDescription(perm && !ok ? "Start logging (waiting for satellites)" : null);
    }

    private void press(View v) {
        if (!hasPermission()) {
            a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST_LOCATION);
            return;
        }
        if (!ready()) return;
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (ApexLogger.startLogging(a)) MainActivity.returnToFrontSoon(a, 3000);
    }

    private void openLogger() {
        String pkg = Apps.resolveTile(a, Prefs.TILE_LOGGER);
        if (!Apps.open(a, pkg)) {
            AppPicker.show(a, "App for Apex Logger", new AppPicker.Callback() {
                @Override public void onPicked(String picked) {
                    Prefs.setTilePackage(a, Prefs.TILE_LOGGER, picked);
                    if (a instanceof MainActivity) ((MainActivity) a).rebuild();
                }
            });
        }
    }
}
