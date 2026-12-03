package io.github.splinteredapex.apexdrive;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * The now-playing bar: big previous / play-pause / next buttons, plus the track and artwork
 * when Apex Drive has notification access.
 */
final class NowPlaying {
    private final Activity activity;
    private final ComponentName listener;
    private MediaSessionManager msm;
    private MediaController controller;
    private ImageView art;
    private ImageView playPause;
    private TextView title;
    private TextView artist;
    private View root;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { render(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { render(); }
        @Override public void onSessionDestroyed() { pickController(); }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override public void onActiveSessionsChanged(List<MediaController> controllers) { pickController(); }
            };

    NowPlaying(Activity a) {
        activity = a;
        listener = new ComponentName(a, MediaListener.class);
    }

    static boolean hasAccess(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(c.getPackageName());
    }

    /** Landscape: one row. Portrait: track on top, big buttons spread across underneath. */
    View build(boolean landscape) {
        Activity a = activity;
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.panel(a, 24));
        int p = Ui.dp(a, 12);
        bar.setPadding(p, p, p, p);

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPlayer(); }
        });

        FrameLayout artWrap = new FrameLayout(a);
        artWrap.setBackground(Ui.rounded(a, Ui.withAlpha(Ui.MUSIC, 0x33), 14));
        artWrap.setClipToOutline(true);
        art = new ImageView(a);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artWrap.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int artSize = Ui.dp(a, 56);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(artSize, artSize);
        alp.rightMargin = Ui.dp(a, 14);
        info.addView(artWrap, alp);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(a, "", 19, Ui.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist = Ui.text(a, "", 15, Ui.TEXT_DIM, false);
        artist.setSingleLine(true);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist.setPadding(0, Ui.dp(a, 6), 0, 0);
        texts.addView(title);
        texts.addView(artist);
        info.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        ImageView prev = button(R.drawable.ic_prev, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false);
        playPause = button(R.drawable.ic_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true);
        ImageView next = button(R.drawable.ic_next, KeyEvent.KEYCODE_MEDIA_NEXT, false);
        int size = Ui.dp(a, landscape ? 60 : 64);
        if (landscape) {
            for (ImageView b : new ImageView[]{prev, playPause, next}) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                lp.leftMargin = Ui.dp(a, 8);
                buttons.addView(b, lp);
            }
            bar.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bar.addView(buttons);
        } else {
            for (ImageView b : new ImageView[]{prev, playPause, next}) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, size, 1f);
                lp.leftMargin = lp.rightMargin = Ui.dp(a, 4);
                buttons.addView(b, lp);
            }
            bar.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Ui.dp(a, 10);
            bar.addView(buttons, blp);
        }
        root = bar;
        render();
        return bar;
    }

    private ImageView button(int icon, final int keyCode, boolean primary) {
        Activity a = activity;
        ImageView b = new ImageView(a);
        b.setImageResource(icon);
        b.setColorFilter(primary ? Ui.ON_ACCENT : Ui.TEXT);
        int pad = Ui.dp(a, primary ? 14 : 12);
        b.setPadding(pad, pad, pad, pad);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setBackground(primary ? Ui.pressable(a, Ui.MUSIC, 40) : Ui.pressable(a, Ui.withAlpha(Ui.TEXT, 0x14), 40));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                press(keyCode);
            }
        });
        return b;
    }

    private void press(int keyCode) {
        if (controller != null) {
            MediaController.TransportControls t = controller.getTransportControls();
            if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) { t.skipToNext(); return; }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { t.skipToPrevious(); return; }
            PlaybackState s = controller.getPlaybackState();
            if (s != null && s.getState() == PlaybackState.STATE_PLAYING) t.pause(); else t.play();
            return;
        }
        sendMediaKey(activity, keyCode);
    }

    /** Works with no special permission: Android passes it to the last music app used. */
    static void sendMediaKey(Context c, int keyCode) {
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null) return;
        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
    }

    private void openPlayer() {
        String pkg = controller != null ? controller.getPackageName() : Apps.resolveTile(activity, Prefs.TILE_MUSIC);
        if (!Apps.open(activity, pkg)) Apps.openCategory(activity, android.content.Intent.CATEGORY_APP_MUSIC);
    }

    void start() {
        if (!hasAccess(activity)) { controller = null; render(); return; }
        try {
            msm = activity.getSystemService(MediaSessionManager.class);
            msm.addOnActiveSessionsChangedListener(sessionsChanged, listener);
        } catch (SecurityException e) {
            msm = null;
        }
        pickController();
    }

    void stop() {
        if (msm != null) {
            try { msm.removeOnActiveSessionsChangedListener(sessionsChanged); } catch (RuntimeException ignored) {}
        }
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
    }

    private void pickController() {
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
        if (msm != null) {
            try {
                List<MediaController> list = msm.getActiveSessions(listener);
                // Prefer whatever is playing; otherwise the most recent session.
                for (MediaController mc : list) {
                    PlaybackState s = mc.getPlaybackState();
                    if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { controller = mc; break; }
                }
                if (controller == null && !list.isEmpty()) controller = list.get(0);
            } catch (SecurityException ignored) {
            }
        }
        if (controller != null) controller.registerCallback(callback);
        render();
    }

    private void render() {
        if (root == null) return;
        MediaMetadata md = controller == null ? null : controller.getMetadata();
        PlaybackState st = controller == null ? null : controller.getPlaybackState();
        String t = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
        String ar = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        Bitmap bmp = md == null ? null : md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (bmp == null && md != null) bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ART);

        if (t != null) {
            title.setText(t);
            String app = Apps.label(activity, controller.getPackageName());
            artist.setText(ar != null ? ar : (app != null ? app : ""));
        } else {
            String pkg = Apps.resolveTile(activity, Prefs.TILE_MUSIC);
            String app = pkg == null ? null : Apps.label(activity, pkg);
            title.setText(app != null ? app : "Music");
            artist.setText(hasAccess(activity) ? "Press play to resume" : "Allow “Now playing” in setup to see the track");
        }
        if (bmp != null) {
            art.setImageBitmap(bmp);
            art.clearColorFilter();
            art.setPadding(0, 0, 0, 0);
        } else {
            art.setImageResource(R.drawable.ic_music);
            art.setColorFilter(Ui.MUSIC);
            int pad = Ui.dp(activity, 14);
            art.setPadding(pad, pad, pad, pad);
        }
        boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
        playPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }
}
