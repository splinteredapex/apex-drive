package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothDeviceFilter;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.content.IntentSender;
import android.net.MacAddress;
import android.os.Build;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;

/**
 * Links Apex Drive to the car through Android's companion-device system: one standard Android
 * prompt ("Allow Apex Drive to access Car?"). A linked app may open itself when its device
 * connects, so no "Display over other apps" permission is needed.
 */
final class CarLink {
    static final int REQUEST_CODE = 42;

    private CarLink() {}

    @SuppressWarnings("deprecation")
    static boolean isLinked(Context c) {
        CompanionDeviceManager cdm = c.getSystemService(CompanionDeviceManager.class);
        if (cdm == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 33) return !cdm.getMyAssociations().isEmpty();
            return !cdm.getAssociations().isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void link(final Activity a) {
        CompanionDeviceManager cdm = a.getSystemService(CompanionDeviceManager.class);
        if (cdm == null) {
            Toast.makeText(a, "This phone doesn't support linking devices", Toast.LENGTH_LONG).show();
            return;
        }
        BluetoothDeviceFilter.Builder filter = new BluetoothDeviceFilter.Builder();
        String addr = Prefs.carAddress(a);
        if (addr != null) {
            filter.setAddress(addr);
        } else {
            filter.setNamePattern(Pattern.compile("^" + Pattern.quote(Prefs.carName(a)) + "$", Pattern.CASE_INSENSITIVE));
        }
        AssociationRequest request = new AssociationRequest.Builder()
                .addDeviceFilter(filter.build())
                .setSingleDevice(addr != null)
                .build();

        if (Build.VERSION.SDK_INT >= 33) {
            Executor main = a.getMainExecutor();
            cdm.associate(request, main, new CompanionDeviceManager.Callback() {
                @Override public void onAssociationPending(IntentSender chooser) { launch(a, chooser); }
                @Override public void onAssociationCreated(AssociationInfo info) { saved(a, info.getDeviceMacAddress()); }
                @Override public void onFailure(CharSequence error) { failed(a, error); }
            });
        } else {
            associateLegacy(a, cdm, request);
        }
    }

    @SuppressWarnings("deprecation")
    private static void associateLegacy(final Activity a, CompanionDeviceManager cdm, AssociationRequest request) {
        cdm.associate(request, new CompanionDeviceManager.Callback() {
            @Override public void onDeviceFound(IntentSender chooser) { launch(a, chooser); }
            @Override public void onFailure(CharSequence error) { failed(a, error); }
        }, null);
    }

    private static void launch(Activity a, IntentSender chooser) {
        try {
            a.startIntentSenderForResult(chooser, REQUEST_CODE, null, 0, 0, 0);
        } catch (IntentSender.SendIntentException e) {
            failed(a, e.getMessage());
        }
    }

    static void saved(Context c, MacAddress mac) {
        if (mac != null) Prefs.setCarAddress(c, mac.toString().toUpperCase(java.util.Locale.ROOT));
    }

    private static void failed(Activity a, CharSequence error) {
        Toast.makeText(a, "Couldn't find the car. Make sure it's on and its Bluetooth is connected, then try again.",
                Toast.LENGTH_LONG).show();
    }

    /** Forgets the link (Settings, "Unlink"). */
    @SuppressWarnings("deprecation")
    static void unlink(Context c) {
        CompanionDeviceManager cdm = c.getSystemService(CompanionDeviceManager.class);
        if (cdm == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                List<AssociationInfo> list = cdm.getMyAssociations();
                for (AssociationInfo i : list) cdm.disassociate(i.getId());
            } else {
                for (String mac : cdm.getAssociations()) cdm.disassociate(mac);
            }
        } catch (RuntimeException ignored) {
        }
    }
}
