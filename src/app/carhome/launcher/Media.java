package app.carhome.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Follows whichever app is playing, and controls that app. */
final class Media {
    private final Context c;
    private final Runnable onChange;
    private final List<MediaController> watched = new ArrayList<>();
    private MediaSession.Token newest;
    private boolean listening;
    /** False until notification access is allowed; the buttons then work as plain media keys. */
    boolean allowed;
    /** True while a phone is connected through Open Headunit. */
    boolean phone;
    /** What the phone was just told to do: its sound takes a few seconds to follow. */
    private boolean told;
    private long until;

    Media(Context c, Runnable onChange) { this.c = c; this.onChange = onChange; }

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::watch;

    void start() {
        MediaSessionManager m = c.getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(c, MediaAccess.class);
        try {
            if (!listening) m.addOnActiveSessionsChangedListener(changed, me);
            listening = allowed = true;
            watch(m.getActiveSessions(me));
        } catch (SecurityException e) {
            allowed = false;
            onChange.run();
        }
    }

    void stop() {
        if (listening) c.getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(changed);
        listening = false;
        watch(null);
    }

    private void watch(List<MediaController> now) {
        for (MediaController m : watched) m.unregisterCallback(callback(m));
        watched.clear();
        callbacks.clear();
        if (now != null) {
            for (MediaController m : now) {
                if (m.getPackageName().equals("com.android.server.telecom")) continue; // Headset button, not music.
                watched.add(m);
                m.registerCallback(callback(m));
            }
        }
        onChange.run();
    }

    private final java.util.Map<MediaController, MediaController.Callback> callbacks = new java.util.HashMap<>();

    private MediaController.Callback callback(MediaController m) {
        MediaController.Callback k = callbacks.get(m);
        if (k == null) {
            k = new MediaController.Callback() {
                private boolean was = playing(m);
                @Override public void onPlaybackStateChanged(PlaybackState s) {
                    boolean is = playing(m);
                    if (is && !was) newest = m.getSessionToken();
                    was = is;
                    onChange.run();
                }
                @Override public void onMetadataChanged(MediaMetadata d) { onChange.run(); }
            };
            callbacks.put(m, k);
        }
        return k;
    }

    static boolean playing(MediaController m) {
        PlaybackState s = m == null ? null : m.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    /** The newest app playing; else the one used last, even if paused; else null. */
    MediaController current() {
        MediaController first = null, paused = null, car = null;
        String last = lastApp();
        for (MediaController m : watched) {
            if (isPhone(m)) car = m;
            if (playing(m)) {
                if (m.getSessionToken().equals(newest)) return remember(m);
                if (first == null) first = m;
            } else if (paused == null && m.getPackageName().equals(last) && title(m) != null) {
                paused = m;
            }
        }
        if (first == null && car != null && heard()) first = car;
        // Nothing plays or was played: the phone, if there is one, is the likeliest to be wanted.
        return first != null ? remember(first) : paused != null || !phone ? paused : car;
    }

    private MediaController remember(MediaController m) {
        if (!m.getPackageName().equals(lastApp())) Store.prefs(c).edit().putString("player", m.getPackageName()).apply();
        return m;
    }

    String lastApp() { return Store.prefs(c).getString("player", ""); }

    static String title(MediaController m) {
        MediaMetadata d = m.getMetadata();
        if (d == null) return null;
        CharSequence t = d.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (TextUtils.isEmpty(t)) t = d.getText(MediaMetadata.METADATA_KEY_TITLE);
        return TextUtils.isEmpty(t) ? null : t.toString();
    }

    static String artist(MediaController m) {
        MediaMetadata d = m.getMetadata();
        CharSequence t = d == null ? null : d.getText(MediaMetadata.METADATA_KEY_ARTIST);
        return t == null ? "" : t.toString();
    }

    static android.graphics.Bitmap art(MediaController m) {
        MediaMetadata d = m.getMetadata();
        return d == null ? null : d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
    }

    /** False while Open Headunit only says that a phone is there: naming the song has to be turned on in its settings. */
    static boolean named(MediaController m) {
        MediaMetadata d = m.getMetadata();
        return d != null && (!TextUtils.isEmpty(d.getText(MediaMetadata.METADATA_KEY_ALBUM)) || d.getLong(MediaMetadata.METADATA_KEY_DURATION) > 0 || art(m) != null);
    }

    static boolean can(MediaController m, long action) { return m != null && m.getPlaybackState() != null && (m.getPlaybackState().getActions() & action) != 0; }

    static boolean isPhone(MediaController m) { return m != null && m.getPackageName().equals(Phone.APP); }

    /** Whether to show it as playing. */
    boolean on(MediaController m) { return isPhone(m) ? heard() : playing(m); }

    boolean sound() { return c.getSystemService(AudioManager.class).isMusicActive(); }

    /**
     * True if the phone is what is heard now. Open Headunit often says "playing" or "stopped" when the phone's player is
     * not, so only its "paused" is believed; otherwise there has to be sound that no other app claims.
     */
    boolean heard() {
        if (SystemClock.elapsedRealtime() < until) return told;
        if (!sound()) return false;
        boolean here = phone;
        for (MediaController m : watched) {
            if (!isPhone(m)) { if (playing(m)) return false; }
            else if (playing(m)) here = true;
            else if (m.getPlaybackState() != null && m.getPlaybackState().getState() == PlaybackState.STATE_PAUSED) return false;
        }
        return here;
    }

    /** Plays or pauses the phone's music with the one key that does both, as a steering wheel does, so no state is needed. */
    void toggle(boolean play) {
        told = play;
        until = SystemClock.elapsedRealtime() + 5000;
        phoneKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    /** Pauses the phone's music. Does nothing if it is paused already, but not every phone listens to this key. */
    void pausePhone() { phoneKey(KeyEvent.KEYCODE_MEDIA_PAUSE); }

    private void phoneKey(int key) {
        // Open Headunit tells two presses apart by their time.
        long t = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0), up = new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0);
        for (MediaController m : watched) {
            if (!isPhone(m)) continue;
            m.dispatchMediaButtonEvent(down);
            m.dispatchMediaButtonEvent(up);
            return;
        }
        if (allowed) return;
        AudioManager a = c.getSystemService(AudioManager.class);
        a.dispatchMediaKeyEvent(down);
        a.dispatchMediaKeyEvent(up);
    }

    /** Returns false if there was nothing to control, so the caller can open an app instead. */
    boolean press(int key) {
        MediaController m = allowed ? current() : null;
        if (m == null) {
            AudioManager a = c.getSystemService(AudioManager.class);
            boolean active = a.isMusicActive();
            a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            return active;
        }
        MediaController.TransportControls t = m.getTransportControls();
        if (key == KeyEvent.KEYCODE_MEDIA_NEXT) { if (can(m, PlaybackState.ACTION_SKIP_TO_NEXT)) t.skipToNext(); }
        else if (key == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { if (can(m, PlaybackState.ACTION_SKIP_TO_PREVIOUS)) t.skipToPrevious(); }
        else if (isPhone(m)) toggle(!heard());
        else if (playing(m)) t.pause();
        else t.play();
        return true;
    }
}
