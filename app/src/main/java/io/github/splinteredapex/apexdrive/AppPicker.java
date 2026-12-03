package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Big-row list of installed apps for choosing what a tile opens. */
final class AppPicker {
    interface Callback { void onPicked(String pkgOrNull); }

    private AppPicker() {}

    static void show(final Activity a, String title, final Callback cb) {
        final List<Apps.AppEntry> apps = Apps.launchableApps(a);
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return apps.size() + 1; }
            @Override public Object getItem(int i) { return i; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View convert, ViewGroup parent) {
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = Ui.dp(a, 16);
                row.setPadding(pad, Ui.dp(a, 10), pad, Ui.dp(a, 10));
                row.setMinimumHeight(Ui.dp(a, 64));
                ImageView icon = new ImageView(a);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44));
                ilp.rightMargin = Ui.dp(a, 16);
                row.addView(icon, ilp);
                TextView label;
                if (i == 0) {
                    icon.setImageResource(R.drawable.ic_tune);
                    icon.setColorFilter(Ui.TEXT_DIM);
                    label = Ui.text(a, "Automatic (best match)", 20, Ui.TEXT_DIM, false);
                } else {
                    Apps.AppEntry e = apps.get(i - 1);
                    icon.setImageDrawable(e.icon);
                    label = Ui.text(a, e.label, 20, Ui.TEXT, false);
                }
                row.addView(label);
                return row;
            }
        };
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setAdapter(adapter, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        cb.onPicked(which == 0 ? null : apps.get(which - 1).pkg);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
