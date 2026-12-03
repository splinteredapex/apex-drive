package io.github.splinteredapex.apexdrive;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** One-screen setup: permissions, which Bluetooth device is the car, and what each tile opens. */
public class SettingsActivity extends Activity {
    private LinearLayout list;
    private ScrollView scroll;

    static boolean hasBluetooth(Context c) {
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasOverlay(Context c) { return Settings.canDrawOverlays(c); }

    static boolean hasNotifications(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled();
    }

    static boolean hasBattery(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    static int stepsLeft(Context c) {
        int n = 0;
        if (!hasBluetooth(c)) n++;
        if (!hasOverlay(c)) n++;
        if (!hasNotifications(c)) n++;
        if (!hasBattery(c)) n++;
        return n;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        this.scroll = scroll;
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final int pad = Ui.dp(this, 20);
        scroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                list.setPadding(pad + i.left, pad + i.top, pad + i.right, pad + i.bottom);
                return WindowInsets.CONSUMED;
            }
        });
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        render();
        if (requestCode == 1 && !hasBluetooth(this) && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)) {
            openAppDetails();
        }
        if (requestCode == 2 && !hasNotifications(this)
                && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            startSafely(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void render() {
        Ui.update(this);
        Ui.applyBrightness(this);
        scroll.setBackground(Ui.carbon(this));
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        list.removeAllViews();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹  Done", 20, Ui.TEXT, true);
        back.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 22), 0);
        back.setBackground(Ui.pressablePanel(this, 18));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        header.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 56)));
        TextView title = Ui.text(this, "Settings", 30, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 20), 0, 0, 0);
        header.addView(title);
        list.addView(header);

        section("Let Apex Drive open by itself",
                "One-time Android permissions. Each button takes you to the right screen; turn it on, then come back.");
        step(hasBluetooth(this), "Nearby devices",
                "So Apex Drive can tell when your car connects.", "Allow", new Runnable() {
                    @Override public void run() {
                        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
                    }
                });
        step(hasOverlay(this), "Display over other apps",
                "Android only lets an app open itself from the background with this. Find Apex Drive in the list and switch it on.",
                "Open", new Runnable() {
                    @Override public void run() {
                        startSafely(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    }
                });
        step(hasNotifications(this), "Notifications",
                "Backup: if Android ever blocks the auto-open, you get a one-tap prompt instead.", "Allow",
                new Runnable() {
                    @Override public void run() {
                        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
) {
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                        } else {
                            startSafely(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                        }
                    }
                });
        step(hasBattery(this), "Battery: unrestricted",
                "Stops Android putting Apex Drive to sleep, so it never misses the car connecting.", "Allow",
                new Runnable() {
                    @SuppressLint("BatteryLife")
                    @Override public void run() {
                        startSafely(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())));
                    }
                });

        section("Extras", "Optional. Each one turns on a feature.");
        step(NowPlaying.hasAccess(this), "Now playing",
                "Shows the song and artwork on the main screen. In the list, switch on Apex Drive. If it's greyed out: App info \u2192 \u22EE \u2192 Allow restricted settings.",
                "Open", new Runnable() {
                    @Override public void run() {
                        Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                        new ComponentName(SettingsActivity.this, MediaListener.class).flattenToString());
                        try {
                            startActivity(i);
                        } catch (RuntimeException e) {
                            startSafely(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                        }
                    }
                });
        step(hasLocation(this), "Location",
                "For your speed and heading, and so night mode knows exactly when it gets dark where you are.",
                "Allow", new Runnable() {
                    @Override public void run() {
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION}, 3);
                    }
                });

        section("When the car connects", null);
        toggle("Resume music", Prefs.resumeMusicOnConnect(this), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                Prefs.setResumeMusicOnConnect(SettingsActivity.this, on);
            }
        });
        final String[] openKeys = {Prefs.OPEN_NOTHING, Prefs.TILE_MAPS, Prefs.TILE_LOGGER};
        final String[] openNames = {"Nothing, stay on Apex Drive", "Maps", "Apex Logger"};
        row("Then open", openNames[indexOf(openKeys, Prefs.openOnConnect(this))], "Change", new Runnable() {
            @Override public void run() {
                choose("After connecting, open", openNames, indexOf(openKeys, Prefs.openOnConnect(SettingsActivity.this)),
                        new Chosen() {
                            @Override public void on(int i) { Prefs.setOpenOnConnect(SettingsActivity.this, openKeys[i]); }
                        });
            }
        });

        section("Display", null);
        final String[] nightKeys = {Prefs.NIGHT_AUTO, Prefs.NIGHT_DAY, Prefs.NIGHT_NIGHT};
        final String[] nightNames = {"Automatic: follows sunset and sunrise", "Always day", "Always night"};
        row("Night mode", nightNames[indexOf(nightKeys, Prefs.nightMode(this))]
                        + ". After dark the screen dims and the colours turn warm.", "Change", new Runnable() {
            @Override public void run() {
                choose("Night mode", nightNames, indexOf(nightKeys, Prefs.nightMode(SettingsActivity.this)), new Chosen() {
                    @Override public void on(int i) { Prefs.setNightMode(SettingsActivity.this, nightKeys[i]); }
                });
            }
        });
        final float[] levels = {0.05f, 0.15f, 0.3f};
        final String[] levelNames = {"Very dim", "Dim", "Medium"};
        int li = 1;
        for (int i = 0; i < levels.length; i++) if (Math.abs(levels[i] - Prefs.nightBrightness(this)) < 0.01f) li = i;
        final int current = li;
        row("Brightness at night", levelNames[li], "Change", new Runnable() {
            @Override public void run() {
                choose("Brightness at night", levelNames, current, new Chosen() {
                    @Override public void on(int i) { Prefs.setNightBrightness(SettingsActivity.this, levels[i]); }
                });
            }
        });
        toggle("Speed in mph (off for km/h)", Prefs.useMph(this), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setUseMph(SettingsActivity.this, on); }
        });

        section("Your car", null);
        String addr = Prefs.carAddress(this);
        row("Bluetooth device", "“" + Prefs.carName(this) + "”"
                        + (addr != null ? "  ·  locked to this exact device" : "  ·  matched by name"),
                "Change", new Runnable() {
                    @Override public void run() { chooseCar(); }
                });
        toggle("Close when the car disconnects", Prefs.closeOnDisconnect(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        Prefs.setCloseOnDisconnect(SettingsActivity.this, on);
                    }
                });
        row("Test auto-open", "Tap, then go to your home screen. Apex Drive opens after 5 seconds, as if the car connected.",
                "Test", new Runnable() {
                    @Override public void run() { testAutoOpen(); }
                });

        section("Default apps", "Tip: long-press a tile on the main screen to change it too.");
        tileRow(Prefs.TILE_MAPS, "Maps");
        tileRow(Prefs.TILE_MUSIC, "Music");
        tileRow(Prefs.TILE_LOGGER, "Apex Logger");

        section("SOS", null);
        row("Destination", "Noble's Hospital, Strang, Braddan. Tap SOS to start driving directions straight away.",
                null, null);

        TextView ver = Ui.text(this, "Apex Drive " + versionName(), 14, Ui.TEXT_DIM, false);
        ver.setPadding(0, Ui.dp(this, 24), 0, 0);
        list.addView(ver);
    }

    static boolean hasLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private interface Chosen { void on(int index); }

    private static int indexOf(String[] keys, String v) {
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(v)) return i;
        return 0;
    }

    private void choose(String title, String[] names, int checked, final Chosen cb) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        cb.on(which);
                        d.dismiss();
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void section(String title, String sub) {
        TextView t = Ui.text(this, title, 22, Ui.TEXT, true);
        t.setPadding(0, Ui.dp(this, 28), 0, Ui.dp(this, sub == null ? 12 : 6));
        list.addView(t);
        if (sub != null) {
            TextView s = Ui.text(this, sub, 16, Ui.TEXT_DIM, false);
            s.setPadding(0, 0, 0, Ui.dp(this, 12));
            list.addView(s);
        }
    }

    private void step(boolean done, String title, String detail, String action, Runnable r) {
        row((done ? "✓  " : "○  ") + title, detail, done ? null : action, r, done ? Ui.OK : Ui.LOGGER);
    }

    private void row(String title, String detail, String action, Runnable r) {
        row(title, detail, action, r, Ui.TEXT);
    }

    private void row(String title, String detail, String action, final Runnable r, int titleColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.panel(this, 20));
        int p = Ui.dp(this, 18);
        row.setPadding(p, p, p, p);
        row.setMinimumHeight(Ui.dp(this, 80));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 19, titleColor, true);
        texts.addView(t);
        if (detail != null) {
            TextView d = Ui.text(this, detail, 15, Ui.TEXT_DIM, false);
            d.setPadding(0, Ui.dp(this, 6), 0, 0);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (action != null && r != null) {
            TextView b = Ui.text(this, action, 18, Ui.ON_ACCENT, true);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Ui.pressable(this, Ui.LOGGER, 16));
            b.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { r.run(); }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 52));
            blp.leftMargin = Ui.dp(this, 16);
            row.addView(b, blp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 10);
        list.addView(row, lp);
    }

    private void toggle(String title, boolean on, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(19);
        s.setTextColor(Ui.TEXT);
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        s.setBackground(Ui.panel(this, 20));
        int p = Ui.dp(this, 18);
        s.setPadding(p, p, p, p);
        s.setMinHeight(Ui.dp(this, 80));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 10);
        list.addView(s, lp);
    }

    private void tileRow(final String tile, final String title) {
        String pkg = Apps.resolveTile(this, tile);
        String label = pkg == null ? null : Apps.label(this, pkg);
        boolean chosen = Prefs.tilePackage(this, tile) != null;
        String detail = label == null
                ? (Prefs.TILE_LOGGER.equals(tile) ? "Not found yet. Choose it from your apps." : "Your phone's default app")
                : label + (chosen ? "" : "  ·  picked automatically");
        row(title, detail, "Change", new Runnable() {
            @Override public void run() {
                AppPicker.show(SettingsActivity.this, "Choose the app for " + title, new AppPicker.Callback() {
                    @Override public void onPicked(String p) {
                        Prefs.setTilePackage(SettingsActivity.this, tile, p);
                        render();
                    }
                });
            }
        });
    }

    @SuppressLint("MissingPermission")
    private void chooseCar() {
        final List<BluetoothDevice> devices = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        if (hasBluetooth(this)) {
            BluetoothManager bm = getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            Set<BluetoothDevice> bonded = adapter == null ? null : adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    String n = d.getAlias();
                    if (n == null) n = d.getName();
                    if (n == null) n = d.getAddress();
                    devices.add(d);
                    names.add(n);
                }
            }
        }
        names.add("Type a name instead…");
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(devices.isEmpty() ? "Which device is your car?" : "Pick your car from paired devices")
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which < devices.size()) {
                            Prefs.setCarName(SettingsActivity.this, names.get(which));
                            Prefs.setCarAddress(SettingsActivity.this, devices.get(which).getAddress());
                            render();
                        } else {
                            typeCarName();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void typeCarName() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(Prefs.carName(this));
        input.setSelectAllOnFocus(true);
        FrameLayout wrap = new FrameLayout(this);
        int p = Ui.dp(this, 24);
        wrap.setPadding(p, Ui.dp(this, 8), p, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Car's Bluetooth name")
                .setMessage("Exactly as it appears in your phone's Bluetooth list.")
                .setView(wrap)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Prefs.setCarName(SettingsActivity.this, input.getText().toString());
                        Prefs.setCarAddress(SettingsActivity.this, null);
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void testAutoOpen() {
        Toast.makeText(this, "Go to your home screen now. Apex Drive opens in 5 seconds.", Toast.LENGTH_LONG).show();
        final Context app = getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                Prefs.setLastAutoLaunch(app, 0);
                CarConnectionReceiver.onCarConnected(app);
            }
        }, 5000);
    }

    private void openAppDetails() {
        startSafely(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void startSafely(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            openAppDetailsFallback();
        }
    }

    private void openAppDetailsFallback() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException ignored) {
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }
}
