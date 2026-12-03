package io.github.splinteredapex.apexdrive;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Finds and opens the apps behind each tile. */
final class Apps {
    private Apps() {}

    static final String[] MUSIC_DEFAULTS = {
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.apple.android.music",
            "com.amazon.mp3",
            "deezer.android.app",
            "com.aspiro.tidal",
    };
    static final String[] MAPS_DEFAULTS = {
            "com.google.android.apps.maps",
            "com.waze",
    };

    static final class AppEntry {
        final String pkg;
        final String label;
        final Drawable icon;
        AppEntry(String pkg, String label, Drawable icon) { this.pkg = pkg; this.label = label; this.icon = icon; }
    }

    static boolean isInstalled(Context c, String pkg) {
        if (pkg == null) return false;
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** Every app with a home-screen icon, sorted by name. */
    static List<AppEntry> launchableApps(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
        List<AppEntry> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo ri : infos) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName()) || seen.contains(pkg)) continue;
            seen.add(pkg);
            out.add(new AppEntry(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
        }
        Collections.sort(out, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) { return a.label.compareToIgnoreCase(b.label); }
        });
        return out;
    }

    /** The package a tile should open: the user's choice, else a sensible installed default. */
    static String resolveTile(Context c, String tile) {
        String chosen = Prefs.tilePackage(c, tile);
        if (isInstalled(c, chosen)) return chosen;
        if (Prefs.TILE_MUSIC.equals(tile)) return firstInstalled(c, MUSIC_DEFAULTS);
        if (Prefs.TILE_MAPS.equals(tile)) return firstInstalled(c, MAPS_DEFAULTS);
        if (Prefs.TILE_LOGGER.equals(tile)) return findByLabel(c, "apexlogger");
        return null;
    }

    private static String firstInstalled(Context c, String[] pkgs) {
        for (String p : pkgs) if (isInstalled(c, p)) return p;
        return null;
    }

    /** Finds an app whose name, ignoring case and spaces, contains the given text. */
    static String findByLabel(Context c, String squashedLower) {
        for (AppEntry e : launchableApps(c)) {
            String l = e.label.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "");
            if (l.contains(squashedLower)) return e.pkg;
        }
        return null;
    }

    static boolean open(Context c, String pkg) {
        if (pkg == null) return false;
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    /** Opens the phone's default app for a category, e.g. music or maps. */
    static boolean openCategory(Context c, String category) {
        Intent i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    /** Starts turn-by-turn driving navigation straight away. */
    static void navigateTo(Context c, String destination) {
        Uri uri = Uri.parse("google.navigation:q=" + Uri.encode(destination) + "&mode=d");
        Intent i = new Intent(Intent.ACTION_VIEW, uri);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String maps = Prefs.tilePackage(c, Prefs.TILE_MAPS);
        // Google Maps handles google.navigation; prefer it so navigation starts with no chooser.
        if (isInstalled(c, "com.google.android.apps.maps")) i.setPackage("com.google.android.apps.maps");
        try {
            c.startActivity(i);
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        // Fallback: any maps app, e.g. Waze.
        Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destination)));
        geo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (isInstalled(c, maps)) geo.setPackage(maps);
        try {
            c.startActivity(geo);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, "No maps app found", Toast.LENGTH_LONG).show();
        }
    }
}
