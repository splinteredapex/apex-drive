package io.github.splinteredapex.apexdrive;

import android.app.Activity;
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
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Shared look. Colours are carbon-dark by day and shift warmer and dimmer as it gets dark
 * (see {@link #update}).
 */
final class Ui {
    // Base (daylight) colours.
    private static final int B_BG = 0xFF0A0B0D;
    private static final int B_CARBON_A = 0xFF0E1013;
    private static final int B_CARBON_B = 0xFF1A1D22;
    private static final int B_SURFACE_TOP = 0xF01D2127;
    private static final int B_SURFACE_BOTTOM = 0xF0121519;
    private static final int B_STROKE = 0xFF2B3038;
    private static final int B_TEXT = 0xFFF2F4F7;
    private static final int B_TEXT_DIM = 0xFF9AA3AF;
    private static final int B_MUSIC = 0xFF1DB954;
    private static final int B_MAPS = 0xFF4C8DF6;
    private static final int B_LOGGER = 0xFFF59E0B;
    private static final int B_VOICE = 0xFFA78BFA;
    private static final int B_OK = 0xFF22C55E;

    static int BG, CARBON_A, CARBON_B, SURFACE_TOP, SURFACE_BOTTOM, STROKE, TEXT, TEXT_DIM;
    static int MUSIC, MAPS, LOGGER, VOICE, OK;
    static final int SOS = 0xFFE11D48;
    static final int ON_ACCENT = 0xFF0A0B0D;
    /** 0 = daylight, 1 = full night. */
    static float night = -1;

    static { apply(0); }

    private Ui() {}

    /** Works out how dark it is now; returns true if the colours changed enough to redraw. */
    static boolean update(Context c) {
        float f;
        String mode = Prefs.nightMode(c);
        if (Prefs.NIGHT_DAY.equals(mode)) f = 0;
        else if (Prefs.NIGHT_NIGHT.equals(mode)) f = 1;
        else f = Sun.darkness(Prefs.lastLat(c), Prefs.lastLon(c), System.currentTimeMillis());
        f = Math.round(f * 10) / 10f; // steps of 10% so the screen doesn't redraw constantly
        if (f == night) return false;
        apply(f);
        return true;
    }

    private static void apply(float f) {
        night = f;
        BG = dim(B_BG, f, 0.5f);
        CARBON_A = dim(B_CARBON_A, f, 0.5f);
        CARBON_B = dim(B_CARBON_B, f, 0.55f);
        SURFACE_TOP = dim(B_SURFACE_TOP, f, 0.45f);
        SURFACE_BOTTOM = dim(B_SURFACE_BOTTOM, f, 0.45f);
        STROKE = warm(B_STROKE, f, 0.4f);
        TEXT = warm(B_TEXT, f, 0.25f);
        TEXT_DIM = warm(B_TEXT_DIM, f, 0.35f);
        MUSIC = accent(B_MUSIC, f);
        MAPS = accent(B_MAPS, f);
        LOGGER = warm(B_LOGGER, f, 0.25f);
        VOICE = accent(B_VOICE, f);
        OK = accent(B_OK, f);
    }

    /** Shifts a colour towards warm amber (less blue, less green) and darker, by factor f. */
    private static int warm(int c, float f, float darken) {
        int a = Color.alpha(c);
        float r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        g *= 1 - 0.22f * f;
        b *= 1 - 0.62f * f;
        float k = 1 - darken * f;
        return Color.argb(a, Math.round(r * k), Math.round(g * k), Math.round(b * k));
    }

    /** Accent colours keep their hue at night (so tiles stay recognisable), just dimmer and a touch warmer. */
    private static int accent(int c, float f) {
        float r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        b *= 1 - 0.2f * f;
        float k = 1 - 0.38f * f;
        return Color.argb(Color.alpha(c), Math.round(r * k), Math.round(g * k), Math.round(b * k));
    }

    private static int dim(int c, float f, float amount) {
        float k = 1 - amount * f;
        return Color.argb(Color.alpha(c), Math.round(Color.red(c) * k), Math.round(Color.green(c) * k),
                Math.round(Color.blue(c) * k));
    }

    /** Leaves brightness to Android in daylight; takes over and dims it as night falls. */
    static void applyBrightness(Activity a) {
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        if (night <= 0) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        } else {
            float nightLevel = Prefs.nightBrightness(a);
            float dayLevel = 0.6f;
            lp.screenBrightness = dayLevel + (nightLevel - dayLevel) * night;
        }
        a.getWindow().setAttributes(lp);
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Twill-weave carbon fibre, drawn as a small repeating tile. */
    static Drawable carbon(Context c) {
        int cell = dp(c, 4);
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
        ShapeDrawable d = new ShapeDrawable(new RectShape());
        d.getPaint().setShader(new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        return d;
    }

    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    /** Raised panel: subtle top-lit gradient with a hairline edge. */
    static GradientDrawable panel(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{SURFACE_TOP, SURFACE_BOTTOM});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), STROKE);
        return g;
    }

    static Drawable pressablePanel(Context c, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), panel(c, radiusDp), rounded(c, Color.WHITE, radiusDp));
    }

    static Drawable pressable(Context c, int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), rounded(c, color, radiusDp),
                rounded(c, Color.WHITE, radiusDp));
    }

    static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        return t;
    }
}
