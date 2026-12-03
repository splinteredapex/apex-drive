package io.github.splinteredapex.apexdrive;

import android.app.Notification;
import android.app.PendingIntent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Optional "track info" access. Android needs this for Apex Drive to see what's playing, and to
 * read the turn-by-turn line from the navigation app's notification. Nothing is stored or sent
 * anywhere; only the navigation app's notification is read.
 */
public class MediaListener extends NotificationListenerService {

    /** The navigation app's current guidance, or null when not navigating. */
    static final class Nav {
        final String title, text, sub;
        final Drawable icon;
        final PendingIntent open;
        Nav(String title, String text, String sub, Drawable icon, PendingIntent open) {
            this.title = title; this.text = text; this.sub = sub; this.icon = icon; this.open = open;
        }
    }

    interface NavListener { void onNav(Nav nav); }

    private static final String[] NAV_APPS = {"com.google.android.apps.maps", "com.waze"};
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile Nav nav;
    private static NavListener listener;

    static Nav nav() { return nav; }

    static void setListener(NavListener l) { listener = l; }

    @Override
    public void onListenerConnected() {
        try {
            for (StatusBarNotification sbn : getActiveNotifications()) onNotificationPosted(sbn);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (!isNavApp(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        boolean guidance = Notification.CATEGORY_NAVIGATION.equals(n.category) || sbn.isOngoing();
        if (!guidance) return;
        Bundle x = n.extras;
        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(x.getCharSequence(Notification.EXTRA_TEXT));
        String sub = str(x.getCharSequence(Notification.EXTRA_SUB_TEXT));
        if (title == null && text == null) return;
        Drawable icon = null;
        Icon large = n.getLargeIcon();
        if (large != null) {
            try { icon = large.loadDrawable(this); } catch (RuntimeException ignored) {}
        }
        publish(new Nav(title, text, sub, icon, n.contentIntent));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (isNavApp(sbn.getPackageName()) && sbn.isOngoing()) publish(null);
    }

    @Override
    public void onListenerDisconnected() {
        publish(null);
    }

    private static void publish(final Nav n) {
        nav = n;
        main.post(new Runnable() {
            @Override public void run() { if (listener != null) listener.onNav(n); }
        });
    }

    private static boolean isNavApp(String pkg) {
        for (String p : NAV_APPS) if (p.equals(pkg)) return true;
        return false;
    }

    private static String str(CharSequence c) {
        return c == null || c.length() == 0 ? null : c.toString();
    }
}
