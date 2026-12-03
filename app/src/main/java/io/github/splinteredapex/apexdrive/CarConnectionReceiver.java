package io.github.splinteredapex.apexdrive;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

import java.util.Locale;

/**
 * Wakes when any Bluetooth device connects or disconnects. If it is the car, opens Apex Drive
 * (or closes it on disconnect).
 */
public class CarConnectionReceiver extends BroadcastReceiver {
    static final String CHANNEL_ID = "car_connected";
    static final int NOTIFICATION_ID = 42;
    static final String EXTRA_FROM_CAR = "from_car";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        BluetoothDevice device = deviceFrom(intent);
        if (device == null || !isCar(context, device)) return;

        boolean connected;
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
            connected = true;
        } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) {
            connected = false;
        } else if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action)
                || BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED.equals(action)) {
            int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
            if (state == BluetoothProfile.STATE_CONNECTED) connected = true;
            else if (state == BluetoothProfile.STATE_DISCONNECTED) connected = false;
            else return;
        } else {
            return;
        }

        if (connected) onCarConnected(context); else onCarDisconnected(context);
    }

    static void onCarConnected(Context context) {
        long now = System.currentTimeMillis();
        // Several Bluetooth events arrive per connection; act on the first only.
        if (now - Prefs.lastAutoLaunch(context) < 20_000) return;
        Prefs.setLastAutoLaunch(context, now);

        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(EXTRA_FROM_CAR, true);

        // "Display over other apps" is what lets Android open us from the background.
        if (Settings.canDrawOverlays(context)) {
            try {
                context.startActivity(open);
                return;
            } catch (RuntimeException ignored) {
                // Fall through to the notification.
            }
        }
        showOpenNotification(context, open);
    }

    static void onCarDisconnected(Context context) {
        Prefs.setLastAutoLaunch(context, 0);
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIFICATION_ID);
        if (Prefs.closeOnDisconnect(context)) MainActivity.closeIfOpen();
    }

    /** Fallback when Android blocks the direct launch: a full-screen / heads-up prompt. */
    private static void showOpenNotification(Context context, Intent open) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;
        ensureChannel(nm);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_car)
                .setContentTitle("Car connected")
                .setContentText("Tap to open Apex Drive")
                .setCategory(Notification.CATEGORY_NAVIGATION)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000);
        boolean fsiAllowed = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent();
        if (fsiAllowed) b.setFullScreenIntent(pi, true);
        try {
            nm.notify(NOTIFICATION_ID, b.build());
        } catch (SecurityException ignored) {
            // Notifications not allowed; nothing more we can do.
        }
    }

    static void ensureChannel(NotificationManager nm) {
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Car connected",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Shown when your car connects, if Apex Drive can't open by itself");
        nm.createNotificationChannel(ch);
    }

    @SuppressWarnings("deprecation")
    private static BluetoothDevice deviceFrom(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    /** Matches the saved car address first, then the name or the name you gave it in Settings. */
    static boolean isCar(Context context, BluetoothDevice device) {
        String savedAddress = Prefs.carAddress(context);
        if (savedAddress != null && savedAddress.equalsIgnoreCase(device.getAddress())) return true;
        String want = Prefs.carName(context).toLowerCase(Locale.ROOT);
        try {
            String alias = device.getAlias();
            if (alias != null && alias.trim().toLowerCase(Locale.ROOT).equals(want)) return true;
            String name = device.getName();
            return name != null && name.trim().toLowerCase(Locale.ROOT).equals(want);
        } catch (SecurityException e) {
            return false;
        }
    }
}
