package io.github.splinteredapex.apexdrive;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/**
 * The look: near-black carbon, hairline panels, one typeface (Inter), one accent colour.
 * After dark every colour dims and warms inside the app. Phone brightness is never touched.
 */
final class Ui {
    private static final int B_BG = 0xFF050506;
    private static final int B_CARBON_A = 0xFF060708;
    private static final int B_CARBON_B = 0xFF0D0E10;
    private static final int B_SURFACE = 0xFF0F1012;
    private static final int B_SURFACE_HI = 0xFF16171A;
    private static final int B_STROKE = 0xFF1E2024;
    private static final int B_TEXT = 0xFFF4F4F5;
    private static final int B_TEXT_DIM = 0xFF8B9099;
    private static final int B_TEXT_FAINT = 0xFF555961;
    private static final int B_ACCENT = 0xFFFF7A1A;
    private static final int B_SOS = 0xFFE5383B;

    static int BG, CARBON_A, CARBON_B, SURFACE, SURFACE_HI, STROKE, TEXT, TEXT_DIM, TEXT_FAINT, ACCENT, SOS;
    static final int ON_ACCENT = 0xFF050506;
    /** 0 = daylight, 1 = full night. */
    static float night = -1;
    private static float appliedDim = -1;

    private static Typeface interBase;
    private static final SparseArray<Typeface> faces = new SparseArray<>();

    static { apply(0, 0.45f); }

    private Ui() {}

    /** Works out how dark it is; returns true if the colours changed and the screen should redraw. */
    static boolean update(Context c) {
        float f;
        String mode = Prefs.nightMode(c);
        if (Prefs.NIGHT_DAY.equals(mode)) f = 0;
        else if (Prefs.NIGHT_NIGHT.equals(mode)) f = 1;
        else f = Sun.darkness(Prefs.lastLat(c), Prefs.lastLon(c), System.currentTimeMillis());
        f = Math.round(f * 10) / 10f;
        float dim = Prefs.nightDim(c);
        if (f == night && dim == appliedDim) return false;
        apply(f, dim);
        return true;
    }

    private static void apply(float f, float dim) {
        night = f;
        appliedDim = dim;
        float d = dim * f; // how much to darken text and accents
        BG = scale(B_BG, 1);
        CARBON_A = scale(B_CARBON_A, 1 - 0.3f * f);
        CARBON_B = scale(B_CARBON_B, 1 - 0.3f * f);
        SURFACE = scale(B_SURFACE, 1 - 0.25f * f);
        SURFACE_HI = scale(B_SURFACE_HI, 1 - 0.25f * f);
        STROKE = warm(B_STROKE, f, 0.2f * f);
        TEXT = warm(B_TEXT, f, d);
        TEXT_DIM = warm(B_TEXT_DIM, f, d);
        TEXT_FAINT = warm(B_TEXT_FAINT, f, d * 0.5f);
        ACCENT = warm(B_ACCENT, f, d);
        SOS = scale(B_SOS, 1 - 0.45f * d);
    }

    /** Less blue and a little less green (warmer), then darker by `darken`. */
    private static int warm(int c, float f, float darken) {
        float r = Color.red(c), g = Color.green(c) * (1 - 0.12f * f), b = Color.blue(c) * (1 - 0.45f * f);
        float k = 1 - darken;
        return Color.argb(Color.alpha(c), Math.round(r * k), Math.round(g * k), Math.round(b * k));
    }

    private static int scale(int c, float k) {
        return Color.argb(Color.alpha(c), Math.round(Color.red(c) * k), Math.round(Color.green(c) * k),
                Math.round(Color.blue(c) * k));
    }

    /** Inter at any weight from 100 to 900 (variable font). */
    static Typeface font(Context c, int weight) {
        Typeface t = faces.get(weight);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/Inter.ttf")
                    .setFontVariationSettings("'wght' " + weight + ", 'opsz' 28")
                    .build();
        } catch (RuntimeException e) {
            t = null;
        }
        if (t == null) t = Typeface.create(Typeface.SANS_SERIF, weight, false);
        faces.put(weight, t);
        return t;
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Fine twill-weave carbon, kept very low-contrast so it reads as texture, not pattern. */
    static Drawable carbon(Context c) {
        int cell = dp(c, 3);
        int size = cell * 2;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                boolean vertical = (x + y) % 2 == 0;
                float l = x * cell, t = y * cell;
                p.setShader(vertical
                        ? new LinearGradient(l, t, l + cell, t, new int[]{CARBON_A, CARBON_B, CARBON_A}, null, Shader.TileMode.CLAMP)
                        : new LinearGradient(l, t, l, t + cell, new int[]{CARBON_A, CARBON_B, CARBON_A}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(l, t, l + cell, t + cell, p);
            }
        }
        ShapeDrawable weave = new ShapeDrawable(new RectShape());
        weave.getPaint().setShader(new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        // Vignette: darker towards the bottom so the panels float.
        GradientDrawable shade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x66000000});
        return new LayerDrawable(new Drawable[]{weave, shade});
    }

    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable panel(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{SURFACE_HI, SURFACE});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), STROKE);
        return g;
    }

    static GradientDrawable outline(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x00000000);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), color);
        return g;
    }

    static Drawable pressablePanel(Context c, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), panel(c, radiusDp), rounded(c, Color.WHITE, radiusDp));
    }

    static Drawable pressable(Context c, int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(c, color, radiusDp),
                rounded(c, Color.WHITE, radiusDp));
    }

    static Drawable pressableOutline(Context c, int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), outline(c, color, radiusDp),
                rounded(c, Color.WHITE, radiusDp));
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    static TextView text(Context c, String s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(font(c, weight));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Small uppercase label with wide letter-spacing, instrument-panel style. */
    static TextView label(Context c, String s, int color) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.ROOT), 11, color, 600);
        t.setLetterSpacing(0.14f);
        return t;
    }

    /** Card header: small icon and label on the left, optional action text on the right. */
    static android.widget.LinearLayout cardHeader(Context c, int icon, String label, String action,
                                                   android.view.View.OnClickListener onAction) {
        android.widget.LinearLayout head = new android.widget.LinearLayout(c);
        head.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView i = new android.widget.ImageView(c);
        i.setImageResource(icon);
        i.setColorFilter(TEXT_DIM);
        head.addView(i, new android.widget.LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)));
        TextView l = label(c, label, TEXT_DIM);
        l.setPadding(dp(c, 10), 0, 0, 0);
        head.addView(l, new android.widget.LinearLayout.LayoutParams(0, dp(c, 32), 1f));
        if (action != null) {
            TextView a = label(c, action, TEXT_DIM);
            a.setTag("action");
            a.setPadding(dp(c, 12), 0, dp(c, 4), 0);
            if (onAction != null) {
                a.setBackground(pressable(c, 0x00000000, 8));
                a.setOnClickListener(onAction);
            }
            head.addView(a, new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 32)));
        }
        return head;
    }
}
