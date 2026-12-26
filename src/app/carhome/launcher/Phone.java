package app.carhome.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Android Auto, through the separate app Open Headunit. That app announces what the phone is doing and takes simple
 * commands; its contract/README.md describes both. Its package and the names of its commands differ on purpose.
 */
final class Phone {
    static final String APP = "com.andrerinas.headunitrevived";
    private static final String SESSION = APP + ".SESSION_STATE", ROUTE = APP + ".NAVIGATION_UPDATE", CODE = "com.andrerinas.openheadunit.";
    /** A route that has not been heard of for this long is not worth trusting. */
    private static final long OLD = 3 * 60000;

    final Logic.Link link = new Logic.Link();
    private final Context c;
    private final Runnable onChange;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Logic.Turn turn;
    private long heard;
    private boolean listening, asked;

    Phone(Context c, Runnable onChange) { this.c = c; this.onChange = onChange; }

    static boolean installed(Context c) { return Apps.installed(c, APP); }

    private final BroadcastReceiver news = new BroadcastReceiver() {
        @Override public void onReceive(Context x, Intent i) {
            long now = SystemClock.elapsedRealtime();
            if (SESSION.equals(i.getAction())) {
                link.said(i.getStringExtra("state"), now);
                if (link.mode != Logic.Link.ON) turn = null;
            } else if (ROUTE.equals(i.getAction())) {
                turn = Logic.Turn.of(i.getIntExtra("distance_meters", -1), i.getIntExtra("next_event_type", 0), i.getIntExtra("turn_side", 0), i.getIntExtra("turn_number", -1),
                    i.getStringExtra("road"), i.getIntExtra("total_distance_meters", -1), i.getStringExtra("estimated_arrival"));
                heard = now;
                if (turn != null && !shares(c)) Store.prefs(c).edit().putBoolean("turns", true).apply();
            }
            onChange.run();
        }
    };

    /** Listens for as long as the home screen exists, also behind Android Auto, so it is right the moment it shows again. */
    void start() {
        if (listening) return;
        IntentFilter f = new IntentFilter(SESSION);
        f.addAction(ROUTE);
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(news, f, Context.RECEIVER_EXPORTED); else c.registerReceiver(news, f);
        listening = true;
    }

    void stop() {
        if (listening) c.unregisterReceiver(news);
        listening = false;
        main.removeCallbacksAndMessages(null);
    }

    /**
     * Asks how things are, in case an announcement was missed. Asking starts Open Headunit if it is closed, which is slow
     * on a small display: so once, a while after the start, and later only when it was last seen connected.
     */
    void ask() {
        if (asked && link.mode != Logic.Link.ON) return;
        main.postDelayed(this::question, asked ? 0 : 8000);
        asked = true;
    }

    /** Asks right now. */
    void question() {
        send("ACTION_QUERY_STATE", reply -> {
            link.answered(reply != null && reply.optBoolean("connected"), reply == null ? null : reply.optString("state"), SystemClock.elapsedRealtime());
            if (link.mode != Logic.Link.ON) turn = null;
            onChange.run();
        });
    }

    /** The next turn, or null without a route. */
    Logic.Turn turn() {
        long now = SystemClock.elapsedRealtime();
        link.check(now);
        if (turn != null && now - heard > OLD) turn = null;
        return turn;
    }

    /** Whether it has ever passed on a turn. Until then its setting for that is probably still off. */
    static boolean shares(Context c) { return Store.prefs(c).getBoolean("turns", false); }

    boolean on() { return link.mode == Logic.Link.ON; }

    /** Opening it also returns to Android Auto when the phone is connected, and otherwise connects the way it was set up to. */
    Intent open() { return c.getPackageManager().getLaunchIntentForPackage(APP); }

    /** Looks for a phone on the cable. Sent a moment after opening: Android refuses it while Open Headunit is in the background. */
    void lookForCable() { main.postDelayed(() -> { if (!on()) send("ACTION_CONNECT", null); }, 1500); }

    /** Newer Android may refuse this from the background too; then it goes by way of a screen that closes itself at once. */
    void disconnect(Activity from) {
        send("ACTION_DISCONNECT", reply -> {
            if (reply != null && reply.optBoolean("ok")) return;
            try {
                from.startActivity(new Intent(CODE + "ACTION_DISCONNECT").setComponent(new ComponentName(APP, CODE + "main.AutomationActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) { /* An older version without it. Its own screen can still disconnect. */ }
        });
    }

    private interface Answer { void got(JSONObject reply); }

    /** The reply is null when nobody answered. */
    private void send(String what, Answer then) {
        Intent i = new Intent(CODE + what).setComponent(new ComponentName(APP, CODE + "automation.AutomationReceiver")).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        c.sendOrderedBroadcast(i, null, new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent same) {
                if (then == null || !listening) return;
                JSONObject reply = null;
                try { if (getResultData() != null) reply = new JSONObject(getResultData()); } catch (JSONException e) { /* As good as no answer. */ }
                then.got(reply);
            }
        }, main, 0, null, null);
    }
}
