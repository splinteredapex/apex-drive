package io.github.splinteredapex.apexdrive;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Locale;

/** Wakes when a Bluetooth device connects or disconnects. If it's the car, opens or closes Apex Drive. */
public class CarConnectionReceiver extends BroadcastReceiver {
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
        Prefs.setDriving(context, true);
        // Allowed from the background because Apex Drive is linked to the car (companion device).
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(EXTRA_FROM_CAR, true);
        try {
            context.startActivity(open);
        } catch (RuntimeException ignored) {
        }
    }

    static void onCarDisconnected(Context context) {
        Prefs.setLastAutoLaunch(context, 0);
        Prefs.setDriving(context, false);
        if (Prefs.closeOnDisconnect(context)) MainActivity.closeIfOpen();
        else MainActivity.drivingChanged();
    }

    @SuppressWarnings("deprecation")
    private static BluetoothDevice deviceFrom(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    /** Matches the saved car first, then the name or the name you gave it in Bluetooth settings. */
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
