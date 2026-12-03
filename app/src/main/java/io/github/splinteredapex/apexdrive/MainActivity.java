package io.github.splinteredapex.apexdrive;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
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

/** The full-screen driving screen. */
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

    private void handleCarStart(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(CarConnectionReceiver.EXTRA_FROM_CAR, false)) return;
        intent.removeExtra(CarConnectionReceiver.EXTRA_FROM_CAR);
        onCarStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        goImmersive();
        if (Ui.update(this)) buildUi(); else refresh();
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
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // While the car is connected, Back doesn't close the driving screen.
        if (Prefs.driving(this)) return;
        super.onBackPressed();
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
        if (resumed) { nowPlaying.stop(); nowPlaying.start(); startLocation(); }
    }

    @Override
    protected void onDestroy() {
        if (current.get() == this) current = new WeakReference<>(null);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Opened because the car connected: resume music, then open the chosen app. */
    private void onCarStart() {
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
        final int pad = Ui.dp(this, land ? 14 : 18);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets cut = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
                v.setPadding(pad + cut.left, pad + cut.top, pad + cut.right, pad + cut.bottom);
                return WindowInsets.CONSUMED;
            }
        });

        speedBlock = buildSpeed(land);
        root.addView(buildTopBar(land), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        if (!land) {
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(this, 8);
            root.addView(speedBlock, slp);
        }

        setupBanner = Ui.text(this, "", 15, Ui.ACCENT, 500);
        setupBanner.setBackground(Ui.pressableOutline(this, Ui.withAlpha(Ui.ACCENT, 0x99), 14));
        setupBanner.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        setupBanner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 10);
        blp.leftMargin = blp.rightMargin = Ui.dp(this, 5);
        root.addView(setupBanner, blp);

        tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        tlp.topMargin = Ui.dp(this, 6);
        root.addView(tiles, tlp);
        buildTiles(land);

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 5);
        nlp.leftMargin = nlp.rightMargin = Ui.dp(this, 5);
        root.addView(nowPlaying.build(), nlp);

        setContentView(root);
        refresh();
    }

    private View buildTopBar(boolean land) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);

        LinearLayout clocks = new LinearLayout(this);
        clocks.setOrientation(LinearLayout.VERTICAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        time.setTextColor(Ui.TEXT);
        time.setTypeface(Ui.font(this, 300));
        time.setFontFeatureSettings("tnum");
        time.setIncludeFontPadding(false);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE d MMM");
        date.setFormat24Hour("EEE d MMM");
        date.setAllCaps(true);
        date.setLetterSpacing(0.14f);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        date.setTypeface(Ui.font(this, 600));
        date.setTextColor(Ui.TEXT_DIM);
        date.setPadding(0, Ui.dp(this, 4), 0, 0);
        clocks.addView(time);
        clocks.addView(date);
        bar.addView(clocks, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (land) {
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            slp.rightMargin = Ui.dp(this, 28);
            bar.addView(speedBlock, slp);
        }

        ImageView cog = new ImageView(this);
        cog.setImageResource(R.drawable.ic_cog);
        cog.setColorFilter(Ui.TEXT_DIM);
        int cp = Ui.dp(this, 12);
        cog.setPadding(cp, cp, cp, cp);
        cog.setBackground(Ui.pressable(this, 0x00000000, 24));
        cog.setContentDescription("Settings");
        cog.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        int cs = Ui.dp(this, 48);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cs, cs);
        clp.rightMargin = Ui.dp(this, 8);
        bar.addView(cog, clp);

        TextView sos = Ui.text(this, "SOS", 15, 0xFFFFFFFF, 700);
        sos.setLetterSpacing(0.18f);
        sos.setGravity(Gravity.CENTER);
        sos.setBackground(Ui.pressable(this, Ui.SOS, 14));
        sos.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), 0);
        sos.setContentDescription("SOS: navigate to Noble's Hospital");
        sos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Toast.makeText(MainActivity.this, "Navigating to Noble's Hospital", Toast.LENGTH_SHORT).show();
                Apps.navigateTo(MainActivity.this, Prefs.SOS_DESTINATION);
            }
        });
        bar.addView(sos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48)));
        return bar;
    }

    /** Instrument-style speed readout. Hero element in portrait; inline in landscape. */
    private View buildSpeed(boolean land) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.HORIZONTAL);
        s.setGravity(Gravity.BOTTOM | (land ? Gravity.END : Gravity.START));
        s.setPadding(Ui.dp(this, land ? 0 : 5), 0, Ui.dp(this, land ? 0 : 5), 0);

        speedValue = Ui.text(this, "--", land ? 44 : 96, Ui.TEXT, 200);
        speedValue.setFontFeatureSettings("tnum");
        speedValue.setLetterSpacing(-0.03f);
        s.addView(speedValue);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(Ui.dp(this, 10), 0, 0, Ui.dp(this, land ? 6 : 16));
        speedUnit = Ui.label(this, Prefs.useMph(this) ? "mph" : "km/h", Ui.ACCENT);
        heading = Ui.label(this, "", Ui.TEXT_DIM);
        heading.setPadding(0, Ui.dp(this, 6), 0, 0);
        side.addView(speedUnit);
        side.addView(heading);
        s.addView(side);
        return s;
    }

    private void showSpeed(Location l) {
        if (speedValue == null) return;
        boolean mph = Prefs.useMph(this);
        speedUnit.setText(mph ? "MPH" : "KM/H");
        if (l == null || !l.hasSpeed()) {
            speedValue.setText("--");
            heading.setText(hasLocation() ? "NO GPS" : "");
            return;
        }
        double v = l.getSpeed() * (mph ? 2.23694 : 3.6);
        speedValue.setText(String.valueOf(v < 1 ? 0 : Math.round(v)));
        if (l.hasBearing() && v >= 3) {
            heading.setText(compass(l.getBearing()) + "  " + String.format(java.util.Locale.ROOT, "%03d°", Math.round(l.getBearing()) % 360));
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
        addTile(row1, Prefs.TILE_MAPS, "Navigate", R.drawable.ic_nav);
        addTile(row1, Prefs.TILE_MUSIC, "Music", R.drawable.ic_music);
        addTile(row2, Prefs.TILE_LOGGER, "Apex Logger", R.drawable.ic_timer);
        addTile(row2, TILE_VOICE, "Voice", R.drawable.ic_mic);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    /** Card: line icon top-left, name and app bottom-left. */
    private void addTile(LinearLayout parent, final String tile, final String title, int iconRes) {
        FrameLayout t = new FrameLayout(this);
        t.setBackground(Ui.pressablePanel(this, 18));
        int p = Ui.dp(this, 18);
        t.setPadding(p, p, p, p);
        t.setTag(tile);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(Ui.TEXT);
        int is = Ui.dp(this, 30);
        t.addView(icon, new FrameLayout.LayoutParams(is, is, Gravity.TOP | Gravity.START));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, title, 21, Ui.TEXT, 600);
        name.setLetterSpacing(-0.01f);
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(14, 21, 1, TypedValue.COMPLEX_UNIT_SP);
        texts.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 28)));
        TextView sub = Ui.label(this, "", Ui.TEXT_DIM);
        sub.setTag("sub");
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        texts.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        t.addView(texts, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));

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
        int m = Ui.dp(this, 5);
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
        AppPicker.show(this, "App for " + title, new AppPicker.Callback() {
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
                String text;
                if (TILE_VOICE.equals(tile)) {
                    text = "Assistant";
                } else {
                    String pkg = Apps.resolveTile(this, tile);
                    String label = pkg == null ? null : Apps.label(this, pkg);
                    text = label != null ? label : (Prefs.TILE_LOGGER.equals(tile) ? "Tap to choose" : "Phone default");
                }
                sub.setText(text.toUpperCase(java.util.Locale.ROOT));
            }
        }
        boolean needsSetup = !SettingsActivity.hasBluetooth(this);
        setupBanner.setVisibility(needsSetup ? View.VISIBLE : View.GONE);
        setupBanner.setText("Allow Nearby devices so Apex Drive opens when your car connects  ›");
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }
}
