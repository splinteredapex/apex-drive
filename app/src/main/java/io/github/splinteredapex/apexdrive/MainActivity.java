package io.github.splinteredapex.apexdrive;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/** The full-screen driving home screen. */
public class MainActivity extends Activity {
    private static WeakReference<MainActivity> current = new WeakReference<>(null);
    private static final String TILE_VOICE = "voice";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout tiles;
    private TextView setupBanner;
    private TextView speedValue;
    private TextView speedUnit;
    private TextView heading;
    private View speedBlock;
    private NowPlaying nowPlaying;
    private LocationManager locationManager;
    private long lastFixAt;
    private boolean resumed;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (Ui.update(MainActivity.this)) buildUi();
            Ui.applyBrightness(MainActivity.this);
            if (System.currentTimeMillis() - lastFixAt > 6000) showSpeed(null);
            handler.postDelayed(this, 30_000);
        }
    };

    private final LocationListener locationListener = new LocationListener() {
        @Override public void onLocationChanged(Location l) {
            lastFixAt = System.currentTimeMillis();
            showSpeed(l);
            double dLat = Math.abs(l.getLatitude() - Prefs.lastLat(MainActivity.this));
            double dLon = Math.abs(l.getLongitude() - Prefs.lastLon(MainActivity.this));
            if (dLat > 0.05 || dLon > 0.05) Prefs.setLastPosition(MainActivity.this, l.getLatitude(), l.getLongitude());
        }
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) { showSpeed(null); }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    };

    static void closeIfOpen() {
        MainActivity a = current.get();
        if (a != null && !a.isFinishing()) a.finishAndRemoveTask();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = new WeakReference<>(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(false);
        locationManager = getSystemService(LocationManager.class);
        nowPlaying = new NowPlaying(this);
        Ui.update(this);
        buildUi();
        handleCarStart(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleCarStart(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        goImmersive();
        if (Ui.update(this)) buildUi(); else refresh();
        Ui.applyBrightness(this);
        nowPlaying.start();
        startLocation();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 30_000);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        nowPlaying.stop();
        if (locationManager != null) locationManager.removeUpdates(locationListener);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goImmersive();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildUi();
        if (resumed) { nowPlaying.stop(); nowPlaying.start(); }
    }

    @Override
    protected void onDestroy() {
        if (current.get() == this) current = new WeakReference<>(null);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** When opened because the car connected: resume music, then open the chosen app. */
    private void handleCarStart(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(CarConnectionReceiver.EXTRA_FROM_CAR, false)) return;
        intent.removeExtra(CarConnectionReceiver.EXTRA_FROM_CAR);
        if (Prefs.resumeMusicOnConnect(this)) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { NowPlaying.sendMediaKey(MainActivity.this, KeyEvent.KEYCODE_MEDIA_PLAY); }
            }, 2500);
        }
        final String open = Prefs.openOnConnect(this);
        if (!Prefs.OPEN_NOTHING.equals(open)) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { openTile(open, open.equals(Prefs.TILE_MAPS) ? "Maps" : "Apex Logger"); }
            }, 4000);
        }
    }

    private void goImmersive() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    private boolean landscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private void buildUi() {
        boolean land = landscape();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.carbon(this));
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        final int pad = Ui.dp(this, land ? 12 : 16);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets cut = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
                v.setPadding(pad + cut.left, pad + cut.top, pad + cut.right, pad + cut.bottom);
                return WindowInsets.CONSUMED;
            }
        });

        speedBlock = buildSpeed(land);
        root.addView(buildTopBar(land), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, land ? 64 : 76)));
        if (!land) {
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(this, 12);
            root.addView(speedBlock, slp);
        }

        setupBanner = Ui.text(this, "", 17, Ui.ON_ACCENT, true);
        setupBanner.setBackground(Ui.pressable(this, Ui.LOGGER, 18));
        setupBanner.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
        setupBanner.setMinHeight(Ui.dp(this, 52));
        setupBanner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 10);
        root.addView(setupBanner, blp);

        tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        tlp.topMargin = Ui.dp(this, 6);
        root.addView(tiles, tlp);
        buildTiles(land);

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 6);
        nlp.leftMargin = nlp.rightMargin = Ui.dp(this, 6);
        root.addView(nowPlaying.build(land), nlp);

        setContentView(root);
        refresh();
    }

    private View buildTopBar(boolean land) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout clocks = new LinearLayout(this);
        clocks.setOrientation(LinearLayout.VERTICAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(land ? 38 : 44);
        time.setTextColor(Ui.TEXT);
        time.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d MMMM");
        date.setFormat24Hour("EEEE d MMMM");
        date.setTextSize(15);
        date.setTextColor(Ui.TEXT_DIM);
        clocks.addView(time);
        clocks.addView(date);
        bar.addView(clocks, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (land) {
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            slp.rightMargin = Ui.dp(this, 20);
            bar.addView(speedBlock, slp);
        }

        ImageView cog = new ImageView(this);
        cog.setImageResource(R.drawable.ic_cog);
        cog.setColorFilter(Ui.TEXT_DIM);
        int cp = Ui.dp(this, 13);
        cog.setPadding(cp, cp, cp, cp);
        cog.setBackground(Ui.pressablePanel(this, 18));
        cog.setContentDescription("Settings");
        cog.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        int cs = Ui.dp(this, 52);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cs, cs);
        clp.rightMargin = Ui.dp(this, 12);
        bar.addView(cog, clp);

        LinearLayout sos = new LinearLayout(this);
        sos.setOrientation(LinearLayout.HORIZONTAL);
        sos.setGravity(Gravity.CENTER);
        sos.setBackground(Ui.pressable(this, Ui.SOS, 20));
        sos.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 22), 0);
        sos.setContentDescription("SOS: navigate to Noble's Hospital");
        ImageView cross = new ImageView(this);
        cross.setImageResource(R.drawable.ic_hospital);
        cross.setColorFilter(0xFFFFFFFF);
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        xlp.rightMargin = Ui.dp(this, 10);
        sos.addView(cross, xlp);
        sos.addView(Ui.text(this, "SOS", 25, 0xFFFFFFFF, true));
        sos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Toast.makeText(MainActivity.this, "Navigating to Noble's Hospital", Toast.LENGTH_SHORT).show();
                Apps.navigateTo(MainActivity.this, Prefs.SOS_DESTINATION);
            }
        });
        bar.addView(sos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, land ? 56 : 64)));
        return bar;
    }

    /** Speed and heading. Its own strip in portrait; part of the top bar in landscape. */
    private View buildSpeed(boolean land) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.HORIZONTAL);
        s.setGravity(Gravity.CENTER_VERTICAL | (land ? Gravity.CENTER_HORIZONTAL : Gravity.START));
        if (!land) {
            s.setBackground(Ui.panel(this, 20));
            s.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
        }
        speedValue = Ui.text(this, "--", land ? 38 : 40, Ui.TEXT, true);
        speedValue.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        speedValue.setMinWidth(Ui.dp(this, 64));
        speedValue.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        speedUnit = Ui.text(this, Prefs.useMph(this) ? "mph" : "km/h", 16, Ui.TEXT_DIM, true);
        speedUnit.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), 0, 0);
        heading = Ui.text(this, "", land ? 18 : 20, Ui.LOGGER, true);
        heading.setPadding(Ui.dp(this, land ? 16 : 0), 0, 0, 0);
        s.addView(speedValue);
        s.addView(speedUnit);
        if (land) {
            s.addView(heading);
        } else {
            View spacer = new View(this);
            s.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            s.addView(heading);
        }
        return s;
    }

    private void showSpeed(Location l) {
        if (speedValue == null) return;
        boolean mph = Prefs.useMph(this);
        speedUnit.setText(mph ? "mph" : "km/h");
        if (l == null || !l.hasSpeed()) {
            speedValue.setText("--");
            heading.setText(hasLocation() ? "Waiting for GPS" : "");
            return;
        }
        double v = l.getSpeed() * (mph ? 2.23694 : 3.6);
        speedValue.setText(String.valueOf(v < 1 ? 0 : Math.round(v)));
        if (l.hasBearing() && v >= 3) {
            heading.setText(compass(l.getBearing()) + "  " + Math.round(l.getBearing()) + "°");
        } else {
            heading.setText("");
        }
    }

    private static String compass(float bearing) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return dirs[Math.round(((bearing % 360) + 360) % 360 / 45f) % 8];
    }

    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void startLocation() {
        boolean ok = hasLocation() && locationManager != null;
        speedBlock.setVisibility(ok ? View.VISIBLE : View.GONE);
        if (!ok) return;
        try {
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) last = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (last != null) Prefs.setLastPosition(this, last.getLatitude(), last.getLongitude());
            showSpeed(null);
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, locationListener, Looper.getMainLooper());
        } catch (SecurityException | IllegalArgumentException e) {
            speedBlock.setVisibility(View.GONE);
        }
    }

    private void buildTiles(boolean land) {
        tiles.removeAllViews();
        LinearLayout row1 = row();
        tiles.addView(row1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout row2 = row1;
        if (!land) {
            row2 = row();
            tiles.addView(row2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        addTile(row1, Prefs.TILE_MAPS, "Maps", R.drawable.ic_nav, Ui.MAPS, land);
        addTile(row1, Prefs.TILE_MUSIC, "Music", R.drawable.ic_music, Ui.MUSIC, land);
        addTile(row2, Prefs.TILE_LOGGER, "Apex Logger", R.drawable.ic_timer, Ui.LOGGER, land);
        addTile(row2, TILE_VOICE, "Voice", R.drawable.ic_mic, Ui.VOICE, land);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private void addTile(LinearLayout parent, final String tile, final String title, int iconRes, int accent, boolean land) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.pressablePanel(this, 28));
        int p = Ui.dp(this, 14);
        t.setPadding(p, p, p, p);
        t.setTag(tile);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.circle(Ui.withAlpha(accent, 0x2E)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accent);
        int badgeSize = Ui.dp(this, land ? 76 : 96);
        int iconSize = Ui.dp(this, land ? 42 : 52);
        badge.addView(icon, new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        blp.bottomMargin = Ui.dp(this, land ? 10 : 14);
        t.addView(badge, blp);

        TextView name = Ui.text(this, title, land ? 26 : 28, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(16, land ? 26 : 28, 1, TypedValue.COMPLEX_UNIT_SP);
        t.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, land ? 32 : 36)));
        TextView sub = Ui.text(this, "", 15, Ui.TEXT_DIM, false);
        sub.setTag("sub");
        sub.setGravity(Gravity.CENTER);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        t.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                openTile(tile, title);
            }
        });
        if (!TILE_VOICE.equals(tile)) {
            t.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    chooseApp(tile, title, false);
                    return true;
                }
            });
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int m = Ui.dp(this, 6);
        lp.setMargins(m, m, m, m);
        parent.addView(t, lp);
    }

    private void openTile(String tile, String title) {
        if (TILE_VOICE.equals(tile)) { openVoice(); return; }
        String pkg = Apps.resolveTile(this, tile);
        if (Apps.open(this, pkg)) return;
        if (Prefs.TILE_MUSIC.equals(tile) && Apps.openCategory(this, Intent.CATEGORY_APP_MUSIC)) return;
        if (Prefs.TILE_MAPS.equals(tile) && Apps.openCategory(this, Intent.CATEGORY_APP_MAPS)) return;
        chooseApp(tile, title, true);
    }

    private void openVoice() {
        String[] actions = {Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST};
        for (String action : actions) {
            try {
                startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        Toast.makeText(this, "No voice assistant found on this phone", Toast.LENGTH_LONG).show();
    }

    private void chooseApp(final String tile, final String title, final boolean openAfter) {
        AppPicker.show(this, "Choose the app for " + title, new AppPicker.Callback() {
            @Override public void onPicked(String pkg) {
                Prefs.setTilePackage(MainActivity.this, tile, pkg);
                refresh();
                if (openAfter && pkg != null) Apps.open(MainActivity.this, pkg);
            }
        });
    }

    private void refresh() {
        if (tiles == null) return;
        for (int r = 0; r < tiles.getChildCount(); r++) {
            ViewGroup row = (ViewGroup) tiles.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++) {
                View t = row.getChildAt(i);
                String tile = (String) t.getTag();
                TextView sub = t.findViewWithTag("sub");
                if (TILE_VOICE.equals(tile)) { sub.setText("Ask Google"); continue; }
                String pkg = Apps.resolveTile(this, tile);
                String label = pkg == null ? null : Apps.label(this, pkg);
                if (label != null) sub.setText(label);
                else if (Prefs.TILE_LOGGER.equals(tile)) sub.setText("Tap to choose the app");
                else sub.setText("Phone default");
            }
        }
        int left = SettingsActivity.stepsLeft(this);
        if (left == 0) {
            setupBanner.setVisibility(View.GONE);
        } else {
            setupBanner.setVisibility(View.VISIBLE);
            setupBanner.setText("Finish setup so Apex Drive opens by itself: "
                    + left + (left == 1 ? " step" : " steps") + " left  ›");
        }
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }
}
