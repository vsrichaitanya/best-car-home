package app.carhome.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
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
    /** Whether the phone's music plays, as far as is known, and when it was last told to play or pause. */
    private boolean plays, sounded;
    private long told = -EVENT, seen = -1;
    /** The song's own position tells for certain, on phones that send it: when it last moved on, and how often it does. */
    private long stamp = -1, place, moved = -1, gap = 1000, since;
    /** How long the phone may take to say what it did, and how long its sound may take to follow. */
    private static final long EVENT = 1500, SOUND = 5000;

    Media(Context c, Runnable onChange) { this.c = c; this.onChange = onChange; }

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::watch;

    void start() {
        MediaSessionManager m = c.getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(c, MediaAccess.class);
        try {
            if (!listening) m.addOnActiveSessionsChangedListener(changed, me);
            listening = allowed = true;
            since = SystemClock.elapsedRealtime();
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
        boolean phonePlays = plays(), here = phone && car() != null;
        for (MediaController m : watched) {
            if (isPhone(m)) car = m;
            if ((phonePlays || here) && echo(m)) continue;
            if (isPhone(m) ? phonePlays : playing(m)) {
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
        if (d == null) return false;
        String t = title(m);
        return t != null && !t.equals("Android Auto") || !TextUtils.isEmpty(d.getText(MediaMetadata.METADATA_KEY_ALBUM)) || d.getLong(MediaMetadata.METADATA_KEY_DURATION) > 0;
    }

    static boolean can(MediaController m, long action) { return m != null && m.getPlaybackState() != null && (m.getPlaybackState().getActions() & action) != 0; }

    /** Whether this app has a player open, also while it is paused. */
    boolean has(String pkg) {
        for (MediaController m : watched) if (m.getPackageName().equals(pkg)) return true;
        return false;
    }

    static boolean isPhone(MediaController m) { return m != null && m.getPackageName().equals(Phone.APP); }

    /** Whether to show it as playing. */
    boolean on(MediaController m) { return isPhone(m) ? heard() : playing(m); }

    boolean sound() { return c.getSystemService(AudioManager.class).isMusicActive(); }

    private MediaController car() {
        for (MediaController m : watched) if (isPhone(m)) return m;
        return null;
    }

    /** True if the phone is what is heard now. */
    boolean heard() {
        if (!plays()) return false;
        if (SystemClock.elapsedRealtime() < told + EVENT) return true;
        return !local() && (phone || car() != null);
    }

    /**
     * Whether the phone's music plays. Open Headunit keeps its sound output open once music has played, so Android goes on
     * reporting sound after a pause: only silence, and sound that begins, say something. Its "playing" and "paused" are
     * right at the moment it says them, but it does not always say it. Without either, what the phone was told last counts.
     */
    private boolean plays() {
        long now = SystemClock.elapsedRealtime();
        MediaController car = car();
        PlaybackState s = car == null ? null : car.getPlaybackState();
        follow(s);
        if (now < told + EVENT || now < DriveService.beeps) return plays;
        int says = s == null ? PlaybackState.STATE_NONE : s.getState();
        boolean sound = sound();
        if (sound && !sounded && now > told + SOUND && !film) {
            plays = local() ? says == PlaybackState.STATE_PLAYING : says != PlaybackState.STATE_PAUSED;
        }
        sounded = sound;
        long at = s == null ? -1 : s.getLastPositionUpdateTime();
        if (at != seen) {
            seen = at;
            if (at >= told && (says == PlaybackState.STATE_PLAYING || says == PlaybackState.STATE_PAUSED)) plays = says == PlaybackState.STATE_PLAYING;
        }
        // Directions being spoken look like a stop for a moment. Only when it also names songs does it know better.
        if (plays && says == PlaybackState.STATE_STOPPED && at >= told && now > at + 2 * EVENT && named(car)) plays = false;
        if (!sound && now > told + SOUND) plays = false;
        return plays;
    }

    private void follow(PlaybackState s) {
        long at = s == null ? -1 : s.getLastPositionUpdateTime();
        if (at == stamp) return;
        if (at < 0) { stamp = -1; return; }
        long now = s.getPosition(), on = now - place, after = at - stamp;
        if (stamp >= 0 && on > 0 && after <= 15000 && on < after + 3000) { moved = at; gap = after; }
        stamp = at;
        place = now;
    }

    private long window() { return Math.max(3000, 2 * gap + 1000); }

    /** True, false, or null when the position can't tell: this phone doesn't send it, or not since the last change. */
    private Boolean moves() {
        plays();
        long now = SystemClock.elapsedRealtime();
        return moved < 0 || car() == null || now < Math.max(since, told) + window() ? null : (Boolean) (now < moved + window());
    }

    /** Whether the phone's song certainly still moves on, some time after a key that should have paused it. */
    boolean goesOn() {
        plays();
        return moved > told + 2500 && SystemClock.elapsedRealtime() < moved + gap + 1000;
    }

    boolean playsOn() { Boolean m = moves(); return m != null ? m : heard(); }

    /** Whether Mute has to pause the phone. Its state may be wrong, so without a position to go by any sound counts. */
    boolean loud() {
        boolean plays = plays(), local = local();
        Boolean m = moves();
        if (local) return m != null && m; // Both say so, and only a song that moves on is proof.
        return plays || (m != null ? m : sound());
    }

    /** Whether nothing at all tells if the phone plays. */
    boolean unsure() {
        MediaController car = car();
        PlaybackState s = car == null ? null : car.getPlaybackState();
        return moves() == null && (s == null || s.getState() != PlaybackState.STATE_PAUSED);
    }

    /** True if a player on the display itself is on. */
    boolean local() { return other() != null; }

    /** The phone's own music, shown by the display as a player of its own: by Bluetooth, or with the very same song. */
    private boolean echo(MediaController m) {
        if (isPhone(m)) return false;
        if (Logic.passesOn(m.getPackageName())) return true;
        MediaController car = car();
        String song = car == null || !named(car) ? null : title(car);
        return song != null && song.equals(title(m));
    }

    private MediaController other() {
        for (MediaController m : watched) if (!isPhone(m) && playing(m) && !echo(m)) { tellers.add(m.getPackageName()); return m; }
        return null;
    }

    private final Logic.OneSound one = new Logic.OneSound();
    private String otherApp = "";
    /** Apps that said themselves that they play, since the display was switched on. */
    private final java.util.Set<String> tellers = new java.util.HashSet<>();
    private final Logic.Untold untold = new Logic.Untold();
    /** An app plays without saying so. film: sound that begins now is that of an app, not the phone's. */
    boolean hidden;
    private boolean film;

    /** opened: the app last opened from Car Home, or empty. */
    private void listenFor(boolean home, String opened) {
        int films = 0, others = 0;
        try {
            for (AudioPlaybackConfiguration a : c.getSystemService(AudioManager.class).getActivePlaybackConfigurations()) {
                int use = a.getAudioAttributes().getUsage(), kind = a.getAudioAttributes().getContentType();
                if (use != AudioAttributes.USAGE_MEDIA && use != AudioAttributes.USAGE_GAME && use != AudioAttributes.USAGE_UNKNOWN) continue;
                if (kind == AudioAttributes.CONTENT_TYPE_MOVIE) films++;
                else if (kind != AudioAttributes.CONTENT_TYPE_SPEECH && kind != AudioAttributes.CONTENT_TYPE_SONIFICATION) others++;
            }
        } catch (RuntimeException e) { /* This display doesn't say. */ }
        boolean tells = other() != null || tellers.contains(opened) && has(opened);
        if (opened.isEmpty()) for (String t : tellers) tells |= has(t);
        film = untold.more(films) || one.holds() && !home && !opened.isEmpty();
        hidden = untold.step(SystemClock.elapsedRealtime(), films, others, home, opened, tells, playsOn());
    }

    void forget() { one.reset(); }

    /**
     * Pauses the phone when another app begins to play, or that app when the phone does, and returns what it did.
     * home: Car Home is in front. radio: the car's own radio is on, which Android knows nothing of. opened: the app last
     * opened from Car Home, or empty.
     */
    int oneSound(boolean muted, boolean home, boolean radio, String opened) {
        listenFor(home, opened);
        MediaController other = other(), car = car();
        if (car == null || muted) { one.reset(); return Logic.OneSound.NOTHING; }
        if (other != null) otherApp = other.getPackageName(); else if (hidden) otherApp = "";
        boolean maybe = plays(), says = named(car) && playing(car), closed = !radio && !otherApp.isEmpty() && !has(otherApp);
        int todo = one.step(SystemClock.elapsedRealtime(), other != null || hidden || radio, moved, gap, says, maybe, home || closed);
        if (todo == Logic.OneSound.TURN_PHONE) toggle(false);
        else if (todo == Logic.OneSound.PLAY_PHONE) toggle(true);
        else if (todo == Logic.OneSound.PAUSE_PHONE) pausePhone();
        else if (todo == Logic.OneSound.PAUSE_OTHER && other != null) other.getTransportControls().pause();
        if (todo != Logic.OneSound.NOTHING) onChange.run();
        return todo;
    }

    /** Presses that key for Mute. What is thought of the phone turns around with it, right or wrong. */
    void flip() { toggle(!plays()); }

    /** Plays or pauses the phone's music with the one key that does both, as a steering wheel does, so no state is needed. */
    void toggle(boolean play) {
        plays = play;
        told = SystemClock.elapsedRealtime();
        phoneKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    /** Pauses the phone's music. Does nothing if it is paused already, but not every phone listens to this key. */
    void pausePhone() { phoneKey(KeyEvent.KEYCODE_MEDIA_PAUSE); }

    private void phoneKey(int key) {
        // Open Headunit tells two presses apart by their time.
        long t = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0), up = new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0);
        // Behind another app nothing is watched, but the steering wheel still works.
        List<MediaController> all = watched;
        if (!listening && allowed) try { all = c.getSystemService(MediaSessionManager.class).getActiveSessions(new ComponentName(c, MediaAccess.class)); } catch (SecurityException e) { /* No longer allowed. */ }
        for (MediaController m : all) {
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
        if (m == null && phone && key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { toggle(!heard()); return true; }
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
