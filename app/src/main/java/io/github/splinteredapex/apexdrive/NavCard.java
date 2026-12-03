package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The navigation card. Idle: "Where to?". Navigating: the next turn, distance and ETA, read from
 * the navigation app's notification (needs the optional track-info access).
 */
final class NavCard implements MediaListener.NavListener {
    static final int REQUEST_SPEECH = 77;

    private final Activity a;
    private FrameLayout body;
    private Dialog sheet;
    private EditText input;

    NavCard(Activity a) { this.a = a; }

    View build(boolean land) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.panel(a, 18));
        int p = Ui.dp(a, land ? 14 : 18);
        card.setPadding(p, p, p, p);

        card.addView(Ui.cardHeader(a, R.drawable.ic_nav, "Navigate", "Map  ›", new View.OnClickListener() {
            @Override public void onClick(View v) { openMap(); }
        }));

        body = new FrameLayout(a);
        card.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { openMap(); return true; }
        });
        render(MediaListener.nav());
        return card;
    }

    void start() {
        MediaListener.setListener(this);
        render(MediaListener.nav());
    }

    void stop() { MediaListener.setListener(null); }

    @Override public void onNav(MediaListener.Nav nav) { render(nav); }

    private void render(MediaListener.Nav nav) {
        if (body == null) return;
        body.removeAllViews();
        if (nav == null) renderIdle(); else renderGuidance(nav);
    }

    private void renderIdle() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.BOTTOM);

        List<String> recents = Prefs.recentPlaces(a);
        if (recents.isEmpty()) {
            TextView hint = Ui.text(a, "Say or type a destination.\nThe next turn shows here while you drive.", 15, Ui.TEXT_FAINT, 400);
            hint.setLineSpacing(Ui.dp(a, 4), 1f);
            hint.setPadding(Ui.dp(a, 2), 0, 0, Ui.dp(a, 14));
            col.addView(hint);
        } else {
            col.addView(Ui.label(a, "Recent", Ui.TEXT_FAINT));
        }
        for (int i = 0; i < Math.min(3, recents.size()); i++) {
            final String place = recents.get(i);
            TextView r = Ui.text(a, place, 17, Ui.TEXT_DIM, 500);
            r.setSingleLine(true);
            r.setEllipsize(TextUtils.TruncateAt.END);
            r.setBackground(Ui.pressable(a, 0x00000000, 10));
            r.setPadding(Ui.dp(a, 2), Ui.dp(a, 14), 0, Ui.dp(a, 14));
            r.setCompoundDrawablePadding(Ui.dp(a, 10));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { go(place); }
            });
            col.addView(r);
        }

        LinearLayout field = new LinearLayout(a);
        field.setOrientation(LinearLayout.HORIZONTAL);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackground(Ui.pressable(a, Ui.withAlpha(Ui.TEXT, 0x10), 14));
        field.setPadding(Ui.dp(a, 18), 0, Ui.dp(a, 8), 0);
        TextView where = Ui.text(a, "Where to?", 22, Ui.TEXT, 500);
        field.addView(where, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView mic = new ImageView(a);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setColorFilter(Ui.ACCENT);
        int mp = Ui.dp(a, 12);
        mic.setPadding(mp, mp, mp, mp);
        mic.setBackground(Ui.pressable(a, 0x00000000, 24));
        mic.setContentDescription("Say where to");
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { listen(); }
        });
        field.addView(mic, new LinearLayout.LayoutParams(Ui.dp(a, 52), Ui.dp(a, 52)));
        field.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSheet(); }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 64));
        flp.topMargin = Ui.dp(a, 6);
        col.addView(field, flp);
        body.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
    }

    private void renderGuidance(MediaListener.Nav nav) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (nav.icon != null) {
            ImageView turn = new ImageView(a);
            turn.setImageDrawable(nav.icon);
            turn.setColorFilter(Ui.TEXT);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(a, 72), Ui.dp(a, 72));
            tlp.rightMargin = Ui.dp(a, 18);
            row.addView(turn, tlp);
        }
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        if (nav.title != null) {
            TextView t = Ui.text(a, nav.title, 34, Ui.TEXT, 300);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(t);
        }
        if (nav.text != null) {
            TextView d = Ui.text(a, nav.text, 17, Ui.TEXT_DIM, 500);
            d.setMaxLines(2);
            d.setEllipsize(TextUtils.TruncateAt.END);
            d.setPadding(0, Ui.dp(a, 8), 0, 0);
            texts.addView(d);
        }
        if (nav.sub != null) {
            TextView s = Ui.label(a, nav.sub, Ui.ACCENT);
            s.setPadding(0, Ui.dp(a, 10), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMap(); }
        });
        body.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
    }

    private void openMap() {
        MediaListener.Nav nav = MediaListener.nav();
        if (nav != null && nav.open != null) {
            try { nav.open.send(); return; } catch (PendingIntent.CanceledException ignored) {}
        }
        String pkg = Apps.resolveTile(a, Prefs.TILE_MAPS);
        if (!Apps.open(a, pkg)) Apps.openCategory(a, Intent.CATEGORY_APP_MAPS);
    }

    /** Voice first: Android's own speech prompt (no microphone permission needed by Apex Drive). */
    void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Where to?");
        try {
            a.startActivityForResult(i, REQUEST_SPEECH);
        } catch (ActivityNotFoundException e) {
            openSheet();
        }
    }

    void onSpeechResult(Intent data) {
        if (data == null) return;
        ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) go(r.get(0).trim());
    }

    /** Typed search plus recent places, full screen and large. */
    private void openSheet() {
        sheet = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(a, 20);
        root.setPadding(p, p, p, p);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.panel(a, 14));
        bar.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0);
        ImageView back = new ImageView(a);
        back.setImageResource(R.drawable.ic_chevron);
        back.setRotation(180);
        back.setColorFilter(Ui.TEXT_DIM);
        int bp = Ui.dp(a, 13);
        back.setPadding(bp, bp, bp, bp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(Ui.dp(a, 52), Ui.dp(a, 52)));
        input = new EditText(a);
        input.setHint("Where to?");
        input.setHintTextColor(Ui.TEXT_FAINT);
        input.setTextColor(Ui.TEXT);
        input.setTypeface(Ui.font(a, 500));
        input.setTextSize(20);
        input.setBackground(new ColorDrawable(0));
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                String q = v.getText().toString().trim();
                if (!q.isEmpty()) go(q);
                return true;
            }
        });
        bar.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(a, 64), 1f));
        ImageView mic = new ImageView(a);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setColorFilter(Ui.ACCENT);
        int mp = Ui.dp(a, 13);
        mic.setPadding(mp, mp, mp, mp);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); listen(); }
        });
        bar.addView(mic, new LinearLayout.LayoutParams(Ui.dp(a, 52), Ui.dp(a, 52)));
        root.addView(bar);

        List<String> recents = Prefs.recentPlaces(a);
        if (!recents.isEmpty()) {
            TextView rl = Ui.label(a, "Recent", Ui.TEXT_DIM);
            rl.setPadding(Ui.dp(a, 4), Ui.dp(a, 24), 0, Ui.dp(a, 8));
            root.addView(rl);
            ScrollView sv = new ScrollView(a);
            LinearLayout list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            for (final String place : recents) {
                TextView r = Ui.text(a, place, 18, Ui.TEXT, 500);
                r.setSingleLine(true);
                r.setEllipsize(TextUtils.TruncateAt.END);
                r.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
                r.setBackground(Ui.pressable(a, 0x00000000, 10));
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { go(place); }
                });
                list.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 60)));
            }
            sv.addView(list);
            root.addView(sv);
        }
        sheet.setContentView(root);
        Window w = sheet.getWindow();
        if (w != null) {
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        sheet.show();
        input.requestFocus();
    }

    /** Starts guidance, then (if set) brings Apex Drive back to the front while it continues. */
    void go(String place) {
        if (sheet != null && sheet.isShowing()) sheet.dismiss();
        Prefs.addRecentPlace(a, place);
        Apps.navigateTo(a, place);
        if (Prefs.returnAfterNav(a)) MainActivity.returnToFrontSoon(a, 3500);
    }
}
