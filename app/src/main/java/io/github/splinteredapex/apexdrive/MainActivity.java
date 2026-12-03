package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/** The full-screen driving screen. */
public class MainActivity extends Activity {
    private static WeakReference<MainActivity> current = new WeakReference<>(null);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView setupBanner;
    private NowPlaying nowPlaying;
    private NavCard navCard;
    private LoggerCard loggerCard;
    private boolean resumed;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (Ui.update(MainActivity.this)) rebuild();
            applyKeepAwake();
            handler.postDelayed(this, 30_000);
        }
    };

    static void closeIfOpen() {
        MainActivity a = current.get();
        if (a != null && !a.isFinishing()) a.finishAndRemoveTask();
    }

    /** Car connected or disconnected: keep the screen awake only while driving. */
    static void drivingChanged() {
        MAIN.post(new Runnable() {
            @Override public void run() {
                MainActivity a = current.get();
                if (a != null && !a.isFinishing()) a.applyKeepAwake();
            }
        });
    }

    /** After handing off to another app (navigation, logger), bring the driving screen back. */
    static void returnToFrontSoon(Context c, long delayMs) {
        final Context app = c.getApplicationContext();
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    app.startActivity(new Intent(app, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                } catch (RuntimeException ignored) {
                }
            }
        }, delayMs);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = new WeakReference<>(this);
        getWindow().setDecorFitsSystemWindows(false);
        nowPlaying = new NowPlaying(this);
        navCard = new NavCard(this);
        loggerCard = new LoggerCard(this);
        Ui.update(this);
        buildUi();
        applyKeepAwake();
        handleCarStart(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleCarStart(intent);
    }

    private void handleCarStart(Intent intent) {
        applyKeepAwake();
        if (intent == null || !intent.getBooleanExtra(CarConnectionReceiver.EXTRA_FROM_CAR, false)) return;
        intent.removeExtra(CarConnectionReceiver.EXTRA_FROM_CAR);
        onCarStart();
    }

    /** Screen stays on only while connected to the car; otherwise the phone's own timeout applies. */
    void applyKeepAwake() {
        if (Prefs.driving(this)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        goImmersive();
        applyKeepAwake();
        if (Ui.update(this)) buildUi(); else refresh();
        startCards();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 30_000);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        stopCards();
        super.onPause();
    }

    private void startCards() {
        nowPlaying.start();
        navCard.start();
        loggerCard.start();
    }

    private void stopCards() {
        nowPlaying.stop();
        navCard.stop();
        loggerCard.stop();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == NavCard.REQUEST_SPEECH && resultCode == RESULT_OK) navCard.onSpeechResult(data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == LoggerCard.REQUEST_LOCATION && resumed) { loggerCard.stop(); loggerCard.start(); }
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
        rebuild();
    }

    /** Rebuilds the layout, restarting live cards if they were running. */
    void rebuild() {
        if (resumed) stopCards();
        buildUi();
        if (resumed) startCards();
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
                @Override public void run() {
                    String pkg = Apps.resolveTile(MainActivity.this, open);
                    if (!Apps.open(MainActivity.this, pkg) && Prefs.TILE_MAPS.equals(open)) {
                        Apps.openCategory(MainActivity.this, Intent.CATEGORY_APP_MAPS);
                    }
                }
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

        root.addView(buildTopBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        setupBanner = Ui.text(this, "", 15, Ui.ACCENT, 500);
        setupBanner.setBackground(Ui.pressableOutline(this, Ui.withAlpha(Ui.ACCENT, 0x99), 14));
        setupBanner.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        setupBanner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        root.addView(setupBanner, margins(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)));

        LinearLayout cards = new LinearLayout(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = Ui.dp(this, 4);
        root.addView(cards, clp);
        if (land) {
            // Navigation left; music and logger stacked right.
            cards.setOrientation(LinearLayout.HORIZONTAL);
            cards.addView(navCard.build(true), margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.1f)));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            cards.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            right.addView(nowPlaying.build(true), margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)));
            right.addView(loggerCard.build(true), margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)));
        } else {
            cards.setOrientation(LinearLayout.VERTICAL);
            cards.addView(navCard.build(false), margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.35f)));
            cards.addView(nowPlaying.build(false), margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)));
            cards.addView(loggerCard.build(false), margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)));
        }

        setContentView(root);
        refresh();
    }

    private LinearLayout.LayoutParams margins(LinearLayout.LayoutParams lp) {
        int m = Ui.dp(this, 5);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    /** Time on the left; voice, settings and SOS on the right. */
    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);

        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        time.setTextColor(Ui.TEXT);
        time.setTypeface(Ui.font(this, 300));
        time.setFontFeatureSettings("tnum");
        time.setIncludeFontPadding(false);
        bar.addView(time, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int s = Ui.dp(this, 52);
        ImageView mic = new ImageView(this);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setColorFilter(Ui.TEXT);
        int mp = Ui.dp(this, 14);
        mic.setPadding(mp, mp, mp, mp);
        mic.setBackground(Ui.pressableOutline(this, Ui.STROKE, 26));
        mic.setContentDescription("Voice");
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                openVoice();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(s, s);
        mlp.rightMargin = Ui.dp(this, 8);
        bar.addView(mic, mlp);

        ImageView cog = new ImageView(this);
        cog.setImageResource(R.drawable.ic_cog);
        cog.setColorFilter(Ui.TEXT_DIM);
        int cp = Ui.dp(this, 14);
        cog.setPadding(cp, cp, cp, cp);
        cog.setBackground(Ui.pressable(this, 0x00000000, 26));
        cog.setContentDescription("Settings");
        cog.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(s, s);
        glp.rightMargin = Ui.dp(this, 8);
        bar.addView(cog, glp);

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

    /** Header mic: the phone's assistant (Gemini / Google Assistant). */
    private void openVoice() {
        String[] actions = {Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST};
        for (String action : actions) {
            try {
                startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        navCard.listen();
    }

    private void refresh() {
        if (setupBanner == null) return;
        boolean needsSetup = !SettingsActivity.hasBluetooth(this);
        setupBanner.setVisibility(needsSetup ? View.VISIBLE : View.GONE);
        setupBanner.setText("Allow Nearby devices so Apex Drive opens when your car connects  ›");
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }
}
