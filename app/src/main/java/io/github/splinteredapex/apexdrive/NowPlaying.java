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

    /** Music card. Compact: one row (art, track, controls). Tall: art and track, controls below. */
    View build(boolean compact) {
        Activity a = activity;
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.panel(a, 18));
        int p = Ui.dp(a, compact ? 14 : 18);
        card.setPadding(p, p, p, p);
        card.addView(Ui.cardHeader(a, R.drawable.ic_music, "Music", null, null));

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPlayer(); }
        });

        FrameLayout artWrap = new FrameLayout(a);
        artWrap.setBackground(Ui.rounded(a, Ui.SURFACE_HI, 10));
        artWrap.setClipToOutline(true);
        art = new ImageView(a);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artWrap.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int artSize = Ui.dp(a, compact ? 56 : 76);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(artSize, artSize);
        alp.rightMargin = Ui.dp(a, 14);
        row.addView(artWrap, alp);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(a, "", compact ? 17 : 20, Ui.TEXT, 600);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist = Ui.text(a, "", compact ? 13 : 15, Ui.TEXT_DIM, 400);
        artist.setSingleLine(true);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist.setPadding(0, Ui.dp(a, 5), 0, 0);
        texts.addView(title);
        texts.addView(artist);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout controls = row;
        if (!compact) {
            controls = new LinearLayout(a);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER);
        }
        int small = Ui.dp(a, compact ? 48 : 60), big = Ui.dp(a, compact ? 56 : 68);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(small, small);
        lp1.leftMargin = Ui.dp(a, 4);
        controls.addView(button(R.drawable.ic_prev, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false), lp1);
        playPause = button(R.drawable.ic_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(big, big);
        lp2.leftMargin = lp2.rightMargin = Ui.dp(a, compact ? 6 : 28);
        controls.addView(playPause, lp2);
        controls.addView(button(R.drawable.ic_next, KeyEvent.KEYCODE_MEDIA_NEXT, false), new LinearLayout.LayoutParams(small, small));

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        card.addView(row, rlp);
        if (!compact) {
            card.addView(controls, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        root = card;
        render();
        return card;
    }

    private ImageView button(int icon, final int keyCode, boolean primary) {
        Activity a = activity;
        ImageView b = new ImageView(a);
        b.setImageResource(icon);
        b.setColorFilter(primary ? Ui.ON_ACCENT : Ui.TEXT);
        int pad = Ui.dp(a, primary ? 17 : 13);
        b.setPadding(pad, pad, pad, pad);
        b.setBackground(primary ? Ui.pressable(a, Ui.ACCENT, 28) : Ui.pressable(a, 0x00000000, 24));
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
            artist.setText("Press play to resume");
        }
        if (bmp != null) {
            art.setImageBitmap(bmp);
            art.clearColorFilter();
            art.setPadding(0, 0, 0, 0);
        } else {
            art.setImageResource(R.drawable.ic_music);
            art.setColorFilter(Ui.TEXT_DIM);
            int pad = Ui.dp(activity, 15);
            art.setPadding(pad, pad, pad, pad);
        }
        boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
        playPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }
}
