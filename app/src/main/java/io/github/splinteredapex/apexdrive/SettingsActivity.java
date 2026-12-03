package io.github.splinteredapex.apexdrive;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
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
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Settings: the car, drive mode, default apps, display and optional access. */
public class SettingsActivity extends Activity {
    private LinearLayout list;
    private ScrollView scroll;

    static boolean hasBluetooth(Context c) {
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setDecorFitsSystemWindows(false);
        scroll = new ScrollView(this);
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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CarLink.REQUEST_CODE && resultCode == RESULT_OK && data != null
                && android.os.Build.VERSION.SDK_INT >= 33) {
            android.companion.AssociationInfo info = data.getParcelableExtra(
                    android.companion.CompanionDeviceManager.EXTRA_ASSOCIATION, android.companion.AssociationInfo.class);
            if (info != null) CarLink.saved(this, info.getDeviceMacAddress());
        }
        render();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        render();
        // After two refusals Android stops asking; send the person to the app's settings instead.
        if (requestCode == 1 && !hasBluetooth(this) && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)) {
            openAppDetails();
        }
        if (requestCode == 3 && !hasLocation(this) && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            openAppDetails();
        }
    }

    private void render() {
        Ui.update(this);
        scroll.setBackground(Ui.carbon(this));
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        list.removeAllViews();

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_chevron);
        back.setRotation(180);
        back.setColorFilter(Ui.TEXT);
        int bp = Ui.dp(this, 12);
        back.setPadding(bp, bp, bp, bp);
        back.setBackground(Ui.pressable(this, 0x00000000, 24));
        back.setContentDescription("Done");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        header.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        TextView title = Ui.text(this, "Settings", 28, Ui.TEXT, 600);
        title.setLetterSpacing(-0.01f);
        title.setPadding(Ui.dp(this, 8), 0, 0, 0);
        header.addView(title);
        list.addView(header);

        // Required
        boolean bt = hasBluetooth(this);
        boolean linked = CarLink.isLinked(this);
        if (!bt || !linked) section("Set up");
        if (!bt) {
            row("1  Nearby devices", "Lets Apex Drive see when your car connects. Nothing else.",
                    "Allow", new Runnable() {
                        @Override public void run() {
                            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
                        }
                    }, false);
        }
        if (!linked) {
            row((bt ? "" : "2  ") + "Link your car", "Do this in the car with it switched on. Android asks once to link Apex Drive "
                            + "to \u201C" + Prefs.carName(this) + "\u201D; that's what lets it open by itself.",
                    "Link", new Runnable() {
                        @Override public void run() { CarLink.link(SettingsActivity.this); }
                    }, false);
        }

        // Drive mode
        section("Drive mode");
        String addr = Prefs.carAddress(this);
        row("Car", "“" + Prefs.carName(this) + "”" + (addr != null ? " · this exact device" : " · matched by name"),
                "Change", new Runnable() {
                    @Override public void run() { chooseCar(); }
                }, false);
        toggle("Resume music on connect", Prefs.resumeMusicOnConnect(this), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setResumeMusicOnConnect(SettingsActivity.this, on); }
        });
        final String[] openKeys = {Prefs.OPEN_NOTHING, Prefs.TILE_MAPS, Prefs.TILE_LOGGER};
        final String[] openNames = {"Nothing", "Navigate", "Apex Logger"};
        row("Then open", openNames[indexOf(openKeys, Prefs.openOnConnect(this))], "Change", new Runnable() {
            @Override public void run() {
                choose("After connecting, open", openNames, indexOf(openKeys, Prefs.openOnConnect(SettingsActivity.this)),
                        new Chosen() {
                            @Override public void on(int i) { Prefs.setOpenOnConnect(SettingsActivity.this, openKeys[i]); }
                        });
            }
        }, false);
        toggle("Close when the car disconnects", Prefs.closeOnDisconnect(this), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setCloseOnDisconnect(SettingsActivity.this, on); }
        });
        toggle("Come back after starting navigation or logging", Prefs.returnAfterNav(this), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setReturnAfterNav(SettingsActivity.this, on); }
        });
        row("Screen stays on", "Only while the car is connected. For no lock screen in the car, add the car as a "
                + "trusted device: Settings › Security & privacy › More security & privacy › Extend Unlock › Trusted devices.", null, null, false);
        row("Test auto-open", "Tap, then go to your home screen. Apex Drive opens in 5 seconds, as if the car connected.",
                "Test", new Runnable() {
                    @Override public void run() { testDriveMode(); }
                }, false);
        if (linked) {
            row("Linked to your car", "Unlink if you change car.", "Unlink", new Runnable() {
                @Override public void run() { CarLink.unlink(SettingsActivity.this); render(); }
            }, true);
        }

        // Default apps
        section("Default apps");
        tileRow(Prefs.TILE_MAPS, "Navigate");
        tileRow(Prefs.TILE_MUSIC, "Music");
        tileRow(Prefs.TILE_LOGGER, "Apex Logger");

        // Display
        section("Display");
        final String[] nightKeys = {Prefs.NIGHT_AUTO, Prefs.NIGHT_DAY, Prefs.NIGHT_NIGHT};
        final String[] nightNames = {"Automatic (sunset to sunrise)", "Always day", "Always night"};
        row("Night mode", nightNames[indexOf(nightKeys, Prefs.nightMode(this))], "Change", new Runnable() {
            @Override public void run() {
                choose("Night mode", nightNames, indexOf(nightKeys, Prefs.nightMode(SettingsActivity.this)), new Chosen() {
                    @Override public void on(int i) { Prefs.setNightMode(SettingsActivity.this, nightKeys[i]); }
                });
            }
        }, false);
        final float[] dims = {0f, 0.3f, 0.55f};
        final String[] dimNames = {"Off", "Light", "Strong"};
        int di = 1;
        for (int i = 0; i < dims.length; i++) if (Math.abs(dims[i] - Prefs.nightDim(this)) < 0.01f) di = i;
        final int currentDim = di;
        row("Night dimming", dimNames[di] + " · darkens and warms the app only. Your phone's brightness is never changed.",
                "Change", new Runnable() {
                    @Override public void run() {
                        choose("Night dimming", dimNames, currentDim, new Chosen() {
                            @Override public void on(int i) { Prefs.setNightDim(SettingsActivity.this, dims[i]); }
                        });
                    }
                }, false);

        // Optional access
        section("Optional access");
        row("Location", hasLocation(this)
                        ? "On · satellite fix for Start logging, and local sunset times."
                        : "Off · needed for Start logging (satellite fix) and local sunset times.",
                hasLocation(this) ? null : "Allow", new Runnable() {
                    @Override public void run() {
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION}, 3);
                    }
                }, hasLocation(this));
        boolean np = NowPlaying.hasAccess(this);
        row("Track info and live turns", np
                        ? "On · shows what's playing and the next turn from Google Maps or Waze."
                        : "Off · music buttons and Where to? work without it; turn on to see the track and next turn here. Android treats this access as restricted for apps "
                        + "not from the Play Store, so it shows a warning; leave it off if you'd rather not.",
                np ? "Manage" : "Turn on", new Runnable() {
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
                }, np);

        section("SOS");
        row("Destination", "Noble's Hospital, Strang, Braddan. One tap starts driving directions.", null, null, false);

        TextView foot = Ui.text(this, "Apex Drive " + versionName()
                + "\nUses Nearby devices and a link to your car. Location and track info only if you turn them on. No internet access.",
                12, Ui.TEXT_FAINT, 400);
        foot.setLineSpacing(Ui.dp(this, 4), 1f);
        foot.setPadding(Ui.dp(this, 4), Ui.dp(this, 28), 0, Ui.dp(this, 8));
        list.addView(foot);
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

    private void section(String title) {
        TextView t = Ui.label(this, title, Ui.TEXT_DIM);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 28), 0, Ui.dp(this, 10));
        list.addView(t);
    }

    private void row(String title, String detail, String action, final Runnable r, boolean done) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.panel(this, 14));
        int p = Ui.dp(this, 16);
        row.setPadding(p, p, p, p);
        row.setMinimumHeight(Ui.dp(this, 64));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, title, 16, Ui.TEXT, 600));
        if (detail != null) {
            TextView d = Ui.text(this, detail, 13, Ui.TEXT_DIM, 400);
            d.setLineSpacing(Ui.dp(this, 2), 1f);
            d.setPadding(0, Ui.dp(this, 5), 0, 0);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (done) {
            ImageView ok = new ImageView(this);
            ok.setImageResource(R.drawable.ic_check);
            ok.setColorFilter(Ui.ACCENT);
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
            olp.leftMargin = Ui.dp(this, 12);
            row.addView(ok, olp);
        }
        if (action != null && r != null) {
            TextView b = Ui.text(this, action, 14, Ui.ACCENT, 600);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Ui.pressableOutline(this, Ui.withAlpha(Ui.ACCENT, 0x88), 12));
            b.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { r.run(); }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 44));
            blp.leftMargin = Ui.dp(this, 12);
            row.addView(b, blp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 8);
        list.addView(row, lp);
    }

    private void toggle(String title, boolean on, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(16);
        s.setTypeface(Ui.font(this, 600));
        s.setTextColor(Ui.TEXT);
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        s.setBackground(Ui.panel(this, 14));
        int p = Ui.dp(this, 16);
        s.setPadding(p, p, p, p);
        s.setMinHeight(Ui.dp(this, 64));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 8);
        list.addView(s, lp);
    }

    private void tileRow(final String tile, final String title) {
        String pkg = Apps.resolveTile(this, tile);
        String label = pkg == null ? null : Apps.label(this, pkg);
        boolean chosen = Prefs.tilePackage(this, tile) != null;
        String detail = label == null
                ? (Prefs.TILE_LOGGER.equals(tile) ? "Not found yet. Choose it from your apps." : "Your phone's default app")
                : label + (chosen ? "" : " · automatic");
        row(title, detail, "Change", new Runnable() {
            @Override public void run() {
                AppPicker.show(SettingsActivity.this, "App for " + title, new AppPicker.Callback() {
                    @Override public void onPicked(String p) {
                        Prefs.setTilePackage(SettingsActivity.this, tile, p);
                        render();
                    }
                });
            }
        }, false);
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
                .setTitle(devices.isEmpty() ? "Which device is your car?" : "Pick your car")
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

    private void testDriveMode() {
        Toast.makeText(this, "Go to your home screen now. Apex Drive opens in 5 seconds.", Toast.LENGTH_LONG).show();
        final Context app = getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                Prefs.setLastAutoLaunch(app, 0);
                CarConnectionReceiver.onCarConnected(app);
                // A test isn't a real drive: don't lock Back.
                Prefs.setDriving(app, false);
            }
        }, 5000);
    }

    private void openAppDetails() {
        startSafely(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void startSafely(Intent i) {
        try {
            startActivity(i);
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
