package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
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

    private LinearLayout root;
    private LinearLayout tiles;
    private TextView setupBanner;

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
        buildUi();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        goImmersive();
        refresh();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goImmersive();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildTiles();
    }

    @Override
    protected void onDestroy() {
        if (current.get() == this) current = new WeakReference<>(null);
        super.onDestroy();
    }

    private void goImmersive() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        final int pad = Ui.dp(this, 16);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets cut = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
                v.setPadding(pad + cut.left, pad + cut.top, pad + cut.right, pad + cut.bottom);
                return WindowInsets.CONSUMED;
            }
        });

        root.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 76)));

        setupBanner = Ui.text(this, "", 18, Ui.BG, true);
        setupBanner.setBackground(Ui.pressable(this, Ui.LOGGER, 18));
        setupBanner.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 14));
        setupBanner.setMinHeight(Ui.dp(this, 60));
        setupBanner.setLineSpacing(0, 1.15f);
        setupBanner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 12);
        root.addView(setupBanner, blp);

        tiles = new LinearLayout(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        tlp.topMargin = Ui.dp(this, 8);
        root.addView(tiles, tlp);
        buildTiles();

        setContentView(root);
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout clocks = new LinearLayout(this);
        clocks.setOrientation(LinearLayout.VERTICAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(44);
        time.setTextColor(Ui.TEXT);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d MMMM");
        date.setFormat24Hour("EEEE d MMMM");
        date.setTextSize(16);
        date.setTextColor(Ui.TEXT_DIM);
        clocks.addView(time);
        clocks.addView(date);
        bar.addView(clocks, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView settings = new ImageView(this);
        settings.setImageResource(R.drawable.ic_tune);
        settings.setColorFilter(Ui.TEXT_DIM);
        int sp = Ui.dp(this, 14);
        settings.setPadding(sp, sp, sp, sp);
        settings.setBackground(Ui.pressable(this, Ui.SURFACE, 20));
        settings.setContentDescription("Setup");
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        slp.rightMargin = Ui.dp(this, 12);
        bar.addView(settings, slp);

        LinearLayout sos = new LinearLayout(this);
        sos.setOrientation(LinearLayout.HORIZONTAL);
        sos.setGravity(Gravity.CENTER);
        sos.setBackground(Ui.pressable(this, Ui.SOS, 20));
        sos.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 22), 0);
        sos.setContentDescription("SOS: navigate to Noble's Hospital");
        ImageView cross = new ImageView(this);
        cross.setImageResource(R.drawable.ic_hospital);
        cross.setColorFilter(Ui.TEXT);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
        clp.rightMargin = Ui.dp(this, 10);
        sos.addView(cross, clp);
        sos.addView(Ui.text(this, "SOS", 26, Ui.TEXT, true));
        sos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Toast.makeText(MainActivity.this, "Navigating to Noble's Hospital", Toast.LENGTH_SHORT).show();
                Apps.navigateTo(MainActivity.this, Prefs.SOS_DESTINATION);
            }
        });
        bar.addView(sos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 64)));
        return bar;
    }

    private void buildTiles() {
        if (tiles == null) return;
        tiles.removeAllViews();
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        tiles.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        addTile(Prefs.TILE_MAPS, "Maps", R.drawable.ic_nav, Ui.MAPS, landscape);
        addTile(Prefs.TILE_MUSIC, "Music", R.drawable.ic_music, Ui.MUSIC, landscape);
        addTile(Prefs.TILE_LOGGER, "Apex Logger", R.drawable.ic_timer, Ui.LOGGER, landscape);
        refresh();
    }

    private void addTile(final String tile, final String title, int iconRes, int accent, boolean landscape) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(landscape ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        t.setGravity(landscape ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        t.setBackground(Ui.pressable(this, Ui.SURFACE, 28));
        int p = Ui.dp(this, 20);
        t.setPadding(p, p, p, p);
        t.setTag(tile);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.circle(Ui.withAlpha(accent, 0x33)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accent);
        int badgeSize = Ui.dp(this, landscape ? 112 : 92);
        int iconSize = Ui.dp(this, landscape ? 60 : 50);
        badge.addView(icon, new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        if (landscape) blp.bottomMargin = Ui.dp(this, 18); else blp.rightMargin = Ui.dp(this, 24);
        t.addView(badge, blp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setGravity(landscape ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        TextView name = Ui.text(this, title, 34, Ui.TEXT, true);
        TextView sub = Ui.text(this, "", 17, Ui.TEXT_DIM, false);
        sub.setTag("sub");
        sub.setPadding(0, Ui.dp(this, 8), 0, 0);
        texts.addView(name);
        texts.addView(sub);
        t.addView(texts);

        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                openTile(tile, title);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                chooseApp(tile, title, false);
                return true;
            }
        });

        LinearLayout.LayoutParams lp = landscape
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        int m = Ui.dp(this, 6);
        lp.setMargins(m, m, m, m);
        tiles.addView(t, lp);
    }

    private void openTile(String tile, String title) {
        String pkg = Apps.resolveTile(this, tile);
        if (Apps.open(this, pkg)) return;
        if (Prefs.TILE_MUSIC.equals(tile) && Apps.openCategory(this, Intent.CATEGORY_APP_MUSIC)) return;
        if (Prefs.TILE_MAPS.equals(tile) && Apps.openCategory(this, Intent.CATEGORY_APP_MAPS)) return;
        chooseApp(tile, title, true);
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
        for (int i = 0; i < tiles.getChildCount(); i++) {
            View t = tiles.getChildAt(i);
            String tile = (String) t.getTag();
            TextView sub = t.findViewWithTag("sub");
            String pkg = Apps.resolveTile(this, tile);
            String label = pkg == null ? null : Apps.label(this, pkg);
            if (label != null) sub.setText(label);
            else if (Prefs.TILE_LOGGER.equals(tile)) sub.setText("Tap to choose the app");
            else sub.setText("Phone default");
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
