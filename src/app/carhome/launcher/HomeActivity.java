package app.carhome.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.HorizontalScrollView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The home screen. All positions are in the units of {@link Logic.Grid}, which fits them to any display. */
public class HomeActivity extends Activity {
    private static final int LOCATION = 1, PICTURE = 2, SOUND = 3;
    private static final int[] LIMITS = {0, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private Palette p;
    private Typeface figures, bold, medium;
    /** Fills the window; root is drawn again inside it whenever the size changes. */
    private FrameLayout frame;
    private FrameLayout root;
    private Logic.Grid grid = new Logic.Grid(1280, 660);
    private Gauge gauge;
    private TextView range, rangeText, song, songState, aqi, aqiWord, wxTitle, wxText, muteText;
    private final TextView[] stat = new TextView[3], statText = new TextView[3], rowTitle = new TextView[2], rowText = new TextView[2];
    private final ImageView[] rowIcon = new ImageView[2];
    private ImageView prev, play, next, wxIcon, muteIcon, appsIcon;
    private TextView appsText;
    /** Four lines on the map button: only the first two without a route. */
    private final TextView[] mapText = new TextView[4];
    private ImageView mapIcon, phoneIcon, art;
    private TextView phoneText, carText, mapHelp;
    /** Every app in the simple layout's own tile, what it was read from, and the order it is shown in. */
    private List<Apps.App> strip;
    private String stripOf, stripShown;
    private HorizontalScrollView stripView;
    /** An app was just hidden: the others close the gap, and the tile stays where it was swiped to. */
    private boolean stay;
    /** Where the car is, in words, and the position those words are for. */
    private String[] where;
    private Location whereAt;
    private long nextWhere;
    private boolean asking;
    private FrameLayout auto;
    private android.graphics.Bitmap shownArt;
    private String mapsName;
    private int wxTop, shownSound;
    private View aqiStripe, wxPanel, weatherTile, muteTile;
    private FrameLayout sheet;
    private String sheetName;

    private Media media;
    private Phone phone;
    private Fuel fuel;
    private Weather weather;
    private boolean fuelLog, phoneApp, carApp, simple;
    /** Mute paused the phone's music, so it has to start it again. */
    private boolean phoneHeld;
    /** Mute has asked the other players for quiet, or it came from the steering wheel. */
    private boolean focused, wheel;
    /** The phone was thought to be paused when Mute heard it, so a second key would only confuse matters. */
    private boolean unsure;
    private boolean visible, fetching, reading, muted, showHidden;
    private long nextWeather, fuelRead, asked;
    /** The warning in place of the speed or the time. */
    private FrameLayout calm;
    private TextView calmSpeed;
    private boolean calmOn;
    /** Keeps Car Home in front while the display starts. */
    private final Logic.Start start = new Logic.Start();
    private long nextQuestion, dark = -1, napped, started = -1, shownAt;
    /** False until the home screen was made once since Android started this app. */
    private static boolean begun;
    /** The car's own radio was opened, and nothing else was started since. */
    private boolean radio, others;
    /** The app last opened from here, until Car Home shows again; empty for the phone's own and the car's radio. */
    private String inFront = "";
    /** When Mute was last touched here. */
    private long pressed = -9999;
    private int checks;
    /** The picture at the start, and until when it may still begin: something else can be in front first. */
    private Opening opening;
    private long openBy = -1;

    // ---- Life ----
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        bold = font("barlow_semibold.ttf", "sans-serif-medium");
        medium = font("barlow_medium.ttf", "sans-serif-medium");
        figures = font("barlow_semicondensed.ttf", "sans-serif-condensed");
        Logic.units = Store.prefs(this).getInt("units", Logic.unitsFor(Locale.getDefault().getCountry()));
        Logic.h24 = android.text.format.DateFormat.is24HourFormat(this);
        media = new Media(this, () -> { if (visible) showMedia(); });
        phone = new Phone(this, () -> { if (visible) showPhone(); sounds(); });
        phoneApp = Phone.installed(this);
        carApp = Apps.installed(this, Apps.CARPLAY);
        phone.start();
        fuel = Fuel.saved(this);
        fuelLog = Fuel.installed(this);
        weather = Weather.saved(this);
        DriveService.log(this);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        // Newer Android draws apps behind its own bars; keep clear of them.
        frame.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
        frame.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> main.post(this::fit));
        setContentView(frame);
        if (Store.prefs(this).getBoolean("muted", false)) volume(true); // The power went while muted.
        Store.prefs(this).edit().putBoolean("muted", false).apply();
        IntentFilter f = new IntentFilter("android.media.STREAM_MUTE_CHANGED_ACTION");
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(wheelMute, f, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(wheelMute, f);
        f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        for (String s : SLEEPS) f.addAction(s);
        for (String s : WAKES) f.addAction(s);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(power, f);
        f = new IntentFilter(RADIO);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(tuner, f, Context.RECEIVER_EXPORTED); else registerReceiver(tuner, f);
        // What was saved of the screen says nothing if Android started the app anew.
        if (state == null || !begun) {
            started = SystemClock.elapsedRealtime();
            homeFirst();
            if (starts()) openBy = started + 180000;
        }
        napped = Store.nap();
        main.postDelayed(pulse, 5000);
        Welcome.maybe(getApplicationContext());
        new File(getFilesDir(), "opening.jpg").delete(); // From a version that had a welcome animation.
    }

    /** How makers of car displays announce that the car was switched off and on. There is no common way. */
    private static final String[] SLEEPS = {"com.fyt.boot.ACCOFF", "com.glsx.boot.ACCOFF", "com.cayboy.action.ACC_OFF", "com.carboy.action.ACC_OFF", "xy.android.acc.off", "android.intent.action.ACTION_MT_COMMAND_SLEEP_IN",
        "autochips.intent.action.QB_POWEROFF", "com.syu.canbus.action.ACC_OFF", "com.ts.car.acc_off", "com.microntek.acc_off", "com.microntek.boot.ACCOFF", "android.intent.action.QUICKBOOT_POWEROFF"};
    private static final String[] WAKES = {"com.fyt.boot.ACCON", "com.glsx.boot.ACCON", "com.cayboy.action.ACC_ON", "com.carboy.action.ACC_ON", "xy.android.acc.on", "android.intent.action.ACTION_MT_COMMAND_SLEEP_OUT",
        "autochips.intent.action.QB_POWERON", "android.intent.action.QUICKBOOT_POWERON", "com.mediatek.intent.action.QUICKBOOT_POWERON", "com.mediatek.intent.action.BOOT_IPO"};

    /** Many displays only sleep when the car is switched off, so waking up counts as a start too. */
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            long now = SystemClock.elapsedRealtime();
            String what = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(what) || java.util.Arrays.asList(SLEEPS).contains(what)) {
                if (dark < 0) dark = now;
            } else if (dark >= 0) {
                long gap = now - dark;
                dark = -1;
                woke(gap);
            } else if (!Intent.ACTION_SCREEN_ON.equals(what) && now - started > 120000) woke(60000); // The car was switched on, whatever was before.
        }
    };

    /** Notices a sleep that nothing announced: the clock that stops meanwhile falls behind. */
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, 5000);
            if (!getSystemService(android.os.PowerManager.class).isInteractive()) return;
            long slept = Store.nap() - napped;
            napped += slept;
            if (slept < Logic.NAP) return;
            dark = -1;
            woke(slept);
        }
    };

    private void woke(long gap) {
        long now = SystemClock.elapsedRealtime();
        napped = Store.nap();
        if (gap < Logic.NAP || now - started < 5000) return;
        started = now;
        if (gap >= 60000) homeFirst();
        openBy = now + 180000;
        if (visible) open();
    }

    private boolean starts() {
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        android.content.SharedPreferences s = Store.prefs(this);
        Store.begin(this);
        long now = SystemClock.elapsedRealtime();
        boolean first = !begun && now - Store.began < 180000;
        begun = true;
        long alive = first ? Store.before : s.getLong("alive", 0), slept = Store.nap() - (first ? Store.napBefore : s.getLong("nap", Store.nap()));
        boolean starts = Logic.opening(s.getInt("opening boot", -1) != boot, !version().equals(s.getString("opening version", "")), now, slept, Store.now(), alive);
        s.edit().putInt("opening boot", boot).putString("opening version", version()).apply();
        return starts;
    }

    /** Shows the picture if it is due. Not while driving, in case the display starts late. */
    private void open() {
        boolean due = openBy > SystemClock.elapsedRealtime() && Store.prefs(this).getBoolean("start picture", true) && DriveService.kmh < 5;
        closeOpening();
        if (!due) { openBy = -1; return; }
        opening = Opening.of(this, Store.prefs(this).getString("name", ""), () -> hasWindowFocus() && !logo(), this::seen);
        if (opening == null) { openBy = -1; return; }
        frame.addView(opening, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shownAt = SystemClock.elapsedRealtime();
        main.postDelayed(ends, 9000); // Whatever happens, the home screen shows.
    }

    private final Runnable ends = new Runnable() {
        @Override public void run() {
            if (opening != null && opening.drawn() && SystemClock.elapsedRealtime() - shownAt < 30000) main.postDelayed(this, 1000); else seen();
        }
    };

    /** Whether Android still shows the display's own logo on top of everything. Where it doesn't tell, it is taken to be gone. */
    private static boolean logo() {
        try {
            java.lang.reflect.Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class);
            return "0".equals(get.invoke(null, "service.bootanim.exit")) || "running".equals(get.invoke(null, "init.svc.bootanim"));
        } catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }

    private void seen() {
        openBy = -1;
        closeOpening();
    }

    private void closeOpening() {
        main.removeCallbacks(ends);
        if (opening != null) frame.removeView(opening);
        opening = null;
    }

    private void homeFirst() {
        if (!phoneApp || !Store.prefs(this).getBoolean("home first", true)) return;
        long now = SystemClock.elapsedRealtime();
        start.begin(now);
        start.refused = Store.prefs(this).getBoolean("start refused", false);
        nextQuestion = now + 5000;
        main.removeCallbacks(starting);
        main.postDelayed(starting, 500);
    }

    private final Runnable starting = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            boolean before = start.refused;
            if (start.back(now, visible, phone.link.running)) {
                try {
                    startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(new ComponentName(HomeActivity.this, HomeActivity.class)).putExtra("start", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) { /* Tried once more, then given up. */ }
            } else if (!visible && phone.link.running < 0 && now > nextQuestion) {
                // Its announcement may have come before Car Home listened.
                nextQuestion = now + 5000;
                phone.question();
            }
            if (before != start.refused) Store.prefs(HomeActivity.this).edit().putBoolean("start refused", start.refused).apply();
            if (start.on(now)) main.postDelayed(this, 500);
        }
    };

    /** Android 10 and 11 let even the home screen come to the front by itself only with this permission. Newer ones let it, unless the maker changed that. */
    private boolean mayStart() {
        int v = android.os.Build.VERSION.SDK_INT;
        return Settings.canDrawOverlays(this) || v != 29 && v != 30 && !Store.prefs(this).getBoolean("start refused", false);
    }

    /** Lays the screen out again if the room for it changed: first start, turned, or split screen. */
    private void fit() {
        int w = frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight(), h = frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom();
        if (w <= 0 || h <= 0 || root != null && root.getTag().equals(w + "x" + h)) return;
        String open = sheetName;
        boolean ready = Store.prefs(this).getBoolean("set up", false);
        grid = new Logic.Grid(w, h, simple());
        build();
        root.setTag(w + "x" + h);
        if (!ready) openSettings();
        else if ("All apps".equals(open)) openApps();
        else if ("Settings".equals(open)) openSettings();
    }

    private Typeface font(String file, String otherwise) {
        try { return Typeface.createFromAsset(getAssets(), file); } catch (RuntimeException e) { return Typeface.create(otherwise, otherwise.endsWith("condensed") ? Typeface.BOLD : Typeface.NORMAL); }
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        Logic.h24 = android.text.format.DateFormat.is24HourFormat(this);
        DriveService.start(this);
        DriveService.onChange = this::showCar;
        media.start();
        boolean had = fuelLog, hadPhone = phoneApp, hadCar = carApp;
        fuelLog = Fuel.installed(this);
        phoneApp = Phone.installed(this);
        carApp = Apps.installed(this, Apps.CARPLAY);
        if (phoneApp) phone.ask();
        sounds();
        boolean differs = had != fuelLog || hadPhone != phoneApp || hadCar != carApp;
        if (root != null && (differs || "Settings".equals(sheetName))) {
            boolean settings = "Settings".equals(sheetName);
            if (differs) { build(); fitTag(); }
            if (settings) openSettings();
        }
        if (root != null && simple) loadStrip();
        if (fuelLog && SystemClock.elapsedRealtime() > fuelRead) readFuel();
        if (!fuelLog) DriveService.log(this).forgetBefore(Store.now() - 40 * 86400000L);
        main.removeCallbacks(everySecond);
        main.post(everySecond);
        if (openBy >= 0) open();
        inFront = "";
    }

    @Override protected void onPause() {
        visible = false;
        if (opening != null && opening.time() > Logic.Reel.DARK) openBy = -1; // Seen. Cut short by Android Auto, it begins again afterwards.
        closeOpening();
        DriveService.onChange = null;
        main.removeCallbacks(everySecond);
        if (!oneSound()) media.stop(); // Otherwise it goes on listening behind the other app.
        super.onPause();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!i.getBooleanExtra("start", false)) closeSheet(); }

    @Override protected void onDestroy() {
        if (muted && !wheel) muted(false);
        unregisterReceiver(wheelMute);
        unregisterReceiver(power);
        unregisterReceiver(tuner);
        main.removeCallbacks(pulse);
        main.removeCallbacks(tuned);
        main.removeCallbacks(later);
        main.removeCallbacks(still);
        start.end();
        main.removeCallbacks(starting);
        main.removeCallbacks(listen);
        media.stop();
        phone.stop();
        getSystemService(AudioManager.class).abandonAudioFocus(focus);
        background.shutdown();
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        DriveService.start(this);
        // An answer this quick means Android showed nothing, because it was refused for good. Only the system's own page can allow it now.
        if (SystemClock.elapsedRealtime() - asked < 500 && !located() && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", getPackageName(), null)));
        }
        nextWeather = 0;
        if ("Settings".equals(sheetName)) openSettings();
    }

    private boolean located() { return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    @Override public void onBackPressed() { if (opening != null) seen(); else closeSheet(); }

    private final Runnable everySecond = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            main.postDelayed(this, 1000 - SystemClock.elapsedRealtime() % 1000);
            if (root == null) return;
            if (wantLight() != p.light) rebuild();
            showCar();
            showPhone();
            // Nothing announces that the phone's sound began or ended. Asking for the song each second would be slow: it brings its picture.
            int phoneSound = (media.phone ? 1 : 0) + (phoneApp && media.heard() ? 2 : 0);
            if (phoneSound != shownSound) { shownSound = phoneSound; showMedia(); }
            long t = SystemClock.elapsedRealtime();
            if (t > nextWeather && !fetching) fetchWeather();
        }
    };

    // ---- Background work ----
    private void readFuel() {
        if (reading) return;
        reading = true;
        background.execute(() -> {
            Fuel f = Fuel.read(getApplicationContext());
            main.post(() -> {
                reading = false;
                fuelRead = SystemClock.elapsedRealtime() + (f == null ? 0 : 30 * 60000);
                if (f == null) return;
                fuel = f;
                if (f.has("as_of")) DriveService.log(this).forgetBefore(f.time("as_of"));
                showCar();
            });
        });
    }

    private void fetchWeather() {
        double[] at = place();
        if (at == null) { nextWeather = SystemClock.elapsedRealtime() + 10000; showWeather(); return; }
        fetching = true;
        background.execute(() -> {
            Weather w = Weather.fetch(getApplicationContext(), at[0], at[1]);
            main.post(() -> {
                fetching = false;
                // Offline right after startup is normal: the connection takes a moment.
                nextWeather = SystemClock.elapsedRealtime() + (w == null ? 20000 : 15 * 60000);
                if (w != null) weather = w;
                showWeather();
            });
        });
    }

    private Location lastKnown() {
        Location best = null;
        try {
            LocationManager m = getSystemService(LocationManager.class);
            for (String provider : m.getProviders(true)) {
                Location l = m.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getElapsedRealtimeNanos() > best.getElapsedRealtimeNanos())) best = l;
            }
        } catch (SecurityException e) { /* Not allowed yet. */ }
        return best;
    }

    private boolean locationOn() {
        LocationManager m = getSystemService(LocationManager.class);
        return android.os.Build.VERSION.SDK_INT >= 28 ? m.isLocationEnabled() : m.isProviderEnabled(LocationManager.GPS_PROVIDER) || m.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    /** Looks up the road and the area the car is in, again after it has moved. The answer can take long without internet. */
    private void findPlace() {
        long now = SystemClock.elapsedRealtime();
        if (asking || now < nextWhere) return;
        Location at = lastKnown();
        if (at == null || SystemClock.elapsedRealtimeNanos() - at.getElapsedRealtimeNanos() > 600_000_000_000L || whereAt != null && at.distanceTo(whereAt) < 150) return;
        asking = true;
        nextWhere = now + 20000;
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            String[] found = null;
            try {
                List<android.location.Address> l = android.location.Geocoder.isPresent() ? new android.location.Geocoder(app, Locale.getDefault()).getFromLocation(at.getLatitude(), at.getLongitude(), 1) : null;
                if (l != null && !l.isEmpty()) found = Logic.place(l.get(0).getThoroughfare(), l.get(0).getSubLocality(), l.get(0).getLocality(), l.get(0).getAdminArea());
            } catch (IOException | RuntimeException e) { /* No internet, or a display without this service. */ }
            String[] words = found;
            main.post(() -> {
                asking = false;
                whereAt = words == null ? null : at;
                where = words != null ? words : new String[] {String.format(Locale.ROOT, "%.4f, %.4f", at.getLatitude(), at.getLongitude()), "Your position"};
                showPhone();
            });
        }).start();
    }

    /** Last known position, else the one saved before, else null. */
    private double[] place() {
        Location best = lastKnown();
        if (best != null) Store.prefs(this).edit().putFloat("lat", (float) best.getLatitude()).putFloat("lon", (float) best.getLongitude()).apply();
        if (!Store.prefs(this).contains("lat")) return null;
        return new double[] {Store.prefs(this).getFloat("lat", 0), Store.prefs(this).getFloat("lon", 0)};
    }

    /** Light by day and dark by night. The button overrides that until the next sunrise or sunset. */
    private boolean wantLight() {
        boolean day = Store.prefs(this).getBoolean("day", false);
        if (Store.clockSet(this)) {
            int hour = java.time.LocalTime.now().getHour();
            boolean now = Store.prefs(this).contains("lat") ? Logic.isDay(Store.now(), Store.prefs(this).getFloat("lat", 0), Store.prefs(this).getFloat("lon", 0)) : hour >= 7 && hour < 18;
            if (now != day || !Store.prefs(this).contains("day")) Store.prefs(this).edit().putBoolean("day", now).remove("light").apply();
            day = now;
        }
        return Store.prefs(this).getBoolean("light", day);
    }

    private int theme() {
        int t = Store.prefs(this).getInt("theme", 0);
        return t < 0 || t >= Palette.NAME.length ? 0 : t;
    }

    // ---- Building blocks ----
    private int px(float units) { return Math.round(units * grid.scale); }

    private <V extends View> V put(ViewGroup in, V v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(Math.max(1, px(x + w) - px(x)), Math.max(1, px(y + h) - px(y)));
        l.leftMargin = px(x);
        l.topMargin = px(y);
        in.addView(v, l);
        return v;
    }

    private FrameLayout panel(int which) { int[] a = grid.at[which]; return panel(root, a[0], a[1], a[2], a[3]); }

    private FrameLayout panel(ViewGroup in, int x, int y, int w, int h) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(p.panel);
        g.setCornerRadius(px(p.round));
        f.setBackground(g);
        f.setClipToOutline(true);
        return put(in, f, x, y, w, h);
    }

    private TextView text(ViewGroup in, String s, int x, int y, int w, int h, int size, Typeface face, int colour, int gravity) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTypeface(face);
        t.setTextColor(colour);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(gravity | Gravity.CENTER_VERTICAL);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return put(in, t, x, y, w, h);
    }

    private ImageView icon(ViewGroup in, int res, int x, int y, int size, int colour) {
        ImageView i = new ImageView(this);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(colour));
        return put(in, i, x, y, size, size);
    }

    private FrameLayout button(ViewGroup in, String label, int x, int y, int w, int h, Runnable tap) {
        FrameLayout b = new FrameLayout(this);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4796786E), null, new ColorDrawable(Color.WHITE)));
        b.setContentDescription(label);
        b.setOnClickListener(v -> tap.run());
        return put(in, b, x, y, w, h);
    }

    private void line(ViewGroup in, int x, int y, int w, int h) {
        View v = new View(this);
        v.setBackgroundColor(p.line);
        put(in, v, x, y, w, h);
    }

    private static void set(TextView t, String s) { if (!TextUtils.equals(t.getText(), s)) t.setText(s); }

    private static void tint(ImageView i, int colour) { i.setImageTintList(ColorStateList.valueOf(colour)); }

    // ---- The screen ----
    /** Draws everything again in new colours or units, keeping an open sheet open. */
    private void rebuild() {
        String open = sheetName;
        Object size = root.getTag();
        build();
        root.setTag(size);
        if ("Settings".equals(open)) openSettings(); else if ("All apps".equals(open)) openApps();
    }

    /** Simple is for driving with a phone, so it is the usual one when Android Auto or CarPlay can run here. */
    private boolean simple() { return Store.prefs(this).getBoolean("simple", phoneApp || carApp); }

    private void buildCar() {
        // The car, the meter around it, and three figures.
        int w = grid.at[Logic.CAR][2], h = grid.at[Logic.CAR][3];
        FrameLayout car = panel(Logic.CAR);
        float g = Math.min(1.7f, Math.min(w / 440f, (h - 258) / 370f));
        int gw = Math.round(440 * g), gh = Math.round(370 * g), base = h - 128, up = Math.round(338 * g), top = Math.max(0, (base - up - 134) / 2);
        gauge = put(car, new Gauge(this, p, figures, bold, CarArt.chosen(this), g * grid.scale), (w - gw) / 2, top, gw, gh);
        button(car, "Choose your car", 0, 0, w, top + up, this::openCar);
        FrameLayout level = button(car, "Fuel left", 0, top + up, w, 130, () -> {
            if (!fuelLog) openCar(); else if (fuel.has("litres_left")) nearby("fuel station"); else openFuel("refuel");
        });
        range = text(level, "", 0, 16, w, 84, 72, figures, p.ink, Gravity.CENTER);
        rangeText = text(level, "", 0, 100, w, 29, 24, medium, p.ink, Gravity.CENTER);
        line(car, 20, base, w - 40, 2);
        for (int i = 0; i < 3; i++) {
            int x = 20 + i * (w - 40) / 3, sw = (w - 40) / 3;
            stat[i] = text(car, "", x, base + 20, sw, 42, 36, figures, p.ink, Gravity.CENTER);
            statText[i] = text(car, "", x, base + 62, sw, 24, 19, medium, p.soft, Gravity.CENTER);
        }
        button(car, "Figures", 0, base + 2, w, 126, () -> { if (fuelLog) openFuel("dashboard"); });
    }

    private void buildRows() {
        // Two lines that change with the drive.
        int w = grid.at[Logic.ROWS][2];
        int h = grid.at[Logic.ROWS][3] / 2;
        FrameLayout rows = panel(Logic.ROWS);
        for (int i = 0; i < 2; i++) {
            int n = i;
            FrameLayout r = button(rows, "", 0, i * h, w, h, () -> tapRow(n));
            rowTitle[i] = text(r, "", 28, h / 2 - 34, w - 118, 36, 30, bold, p.ink, Gravity.START);
            rowText[i] = text(r, "", 28, h / 2 + 5, w - 118, 26, 21, medium, p.soft, Gravity.START);
            rowIcon[i] = icon(r, R.drawable.ic_pump, w - 76, h / 2 - 24, 48, p.accent);
        }
        line(rows, 0, h - 1, w, 2);
    }

    /** The time or the speed, with Android Auto and Apple CarPlay under it. */
    private void buildSimple() {
        int w = grid.at[Logic.CAR][2], h = grid.at[Logic.CAR][3], top = (h - 262) / 2;
        FrameLayout f = panel(Logic.CAR);
        range = text(f, "", 0, top, w, 142, 128, figures, p.ink, Gravity.CENTER);
        rangeText = text(f, "", 8, top + 148, w - 16, 36, 28, medium, p.ink, Gravity.CENTER);
        stat[0] = text(f, "", 8, top + 222, w - 16, 32, 24, medium, p.soft, Gravity.CENTER);

        h = grid.at[Logic.AUTO][3];
        auto = panel(Logic.AUTO);
        ((GradientDrawable) auto.getBackground()).setColor(p.accent);
        phoneText = projection(0, "Android Auto", R.drawable.ic_auto, this::openPhone);
        ((View) phoneText.getParent()).setOnLongClickListener(v -> letGo());
        carText = projection(1, "Apple CarPlay", R.drawable.ic_carplay, this::openCarPlay);
        put(auto, new View(this), w / 2 - 1, 20, 2, h - 40).setBackgroundColor(p.onAccent & 0x40FFFFFF);
    }

    /** Half of the phone tile. Returns the line that says how it is. */
    private TextView projection(int n, String name, int icon, Runnable tap) {
        int w = grid.at[Logic.AUTO][2] / 2, h = grid.at[Logic.AUTO][3];
        float k = Math.max(1, Math.min(1.5f, Math.min(w / 220f, h / 157f)));
        int top = Math.round((h - 134 * k) / 2);
        FrameLayout b = button(auto, "", n * w, 0, w, h, tap);
        icon(b, icon, Math.round((w - 60 * k) / 2), top, Math.round(60 * k), p.onAccent);
        text(b, name, 4, top + Math.round(67 * k), w - 8, Math.round(36 * k), Math.round(29 * k), bold, p.onAccent, Gravity.CENTER);
        return text(b, "", 4, top + Math.round(106 * k), w - 8, Math.round(28 * k), Math.round(21 * k), medium, p.onAccent, Gravity.CENTER);
    }

    /** Every app, two or more rows high. It scrolls to the left; the ones used most come first. */
    private void buildStrip() {
        int w = grid.at[Logic.APPS][2], h = grid.at[Logic.APPS][3];
        FrameLayout f = panel(Logic.APPS);
        icon(button(f, p.light ? "Dark" : "Light", w - 144, 0, 72, 56, this::otherColours), p.light ? R.drawable.ic_moon : R.drawable.ic_sun, 19, 13, 34, p.accent);
        icon(button(f, "Settings", w - 72, 0, 72, 56, () -> { if ("Settings".equals(sheetName)) closeSheet(); else openSettings(); }), R.drawable.ic_settings, 15, 13, 34, p.accent);
        stripView = put(f, new HorizontalScrollView(this), 0, 56, w, h - 56);
        stripView.setHorizontalScrollBarEnabled(false);
        stripView.setHorizontalFadingEdgeEnabled(true);
        stripView.setFadingEdgeLength(px(40));
        stripShown = null;
        showStrip();
        if (visible) loadStrip();
    }

    private void otherColours() {
        Store.prefs(this).edit().putBoolean("light", !p.light).apply();
        rebuild();
    }

    /** Reading every app and its picture is slow, so only when something was added, removed or hidden. */
    private void loadStrip() {
        showStrip();
        String had = stripOf;
        background.execute(() -> {
            String now = Apps.signature(getApplicationContext());
            if (now.equals(had)) return;
            List<Apps.App> list = Apps.list(getApplicationContext(), false);
            main.post(() -> { strip = list; stripOf = now; showStrip(); });
        });
    }

    private int appOrder() { return Store.prefs(this).getInt("apps by", Logic.MOST); }

    private void showStrip() {
        if (root == null || !simple || stripView == null) return;
        if (strip == null) return;
        Apps.sort(this, strip, appOrder());
        StringBuilder shown = new StringBuilder();
        for (Apps.App a : strip) shown.append(a.id).append(' ');
        if (shown.toString().equals(stripShown)) return;
        stripShown = shown.toString();
        int w = grid.at[Logic.APPS][2], h = grid.at[Logic.APPS][3] - 56, rows = Math.max(2, h / 150), ch = h / rows;
        // Part of the next column shows, so that it is plain that there is more.
        int cw = (int) (w / ((int) (w / 108f - .2f) + .2f));
        FrameLayout all = new FrameLayout(this);
        for (int n = 0; n < strip.size(); n++) {
            Apps.App a = strip.get(n);
            int y = (ch - 94) / 2;
            FrameLayout b = button(all, a.name, n / rows * cw, n % rows * ch, cw, ch, () -> open(a));
            b.setOnLongClickListener(v -> { hide(a); return true; });
            picture(icon(b, R.drawable.ic_apps, (cw - 60) / 2, y, 60, p.accent), a);
            text(b, a.name, 1, y + 69, cw - 2, 25, 18, bold, p.ink, Gravity.CENTER);
        }
        stripView.removeAllViews();
        stripView.addView(all);
        if (!stay) stripView.scrollTo(0, 0);
        stay = false;
    }

    private static void picture(ImageView i, Apps.App a) {
        if (a.own != null) { i.setImageTintList(null); i.setImageDrawable(a.own); } else i.setImageResource(a.icon);
    }

    private void open(Apps.App a) {
        if (!go(a.intent())) { say("Couldn't open " + a.name); return; }
        Apps.used(this, a);
        if (Apps.radio(this, Apps.pkg(a.id))) radio();
    }

    private void build() {
        simple = simple();
        if (grid.simple != simple) grid = grid.as(simple);
        p = new Palette(theme(), wantLight());
        sheet = null;
        sheetName = null;
        root = new FrameLayout(this);
        root.setTag("");
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {p.bg, p.bgEnd}));
        frame.setBackgroundColor(p.light ? Color.BLACK : p.bg);

        int w, h;
        carText = null;
        stripView = null;
        appsIcon = null;
        appsText = null;
        if (simple) buildSimple(); else buildCar();

        // Maps, with two places.
        w = grid.at[Logic.MAP][2];
        h = grid.at[Logic.MAP][3] - 96;
        FrameLayout go = panel(Logic.MAP);
        String maps = Apps.maps(this);
        mapsName = maps == null ? "your maps app" : Apps.name(this, maps);
        FrameLayout map = button(go, "Open " + mapsName, 0, 0, w, h, this::tapMap);
        map.setOnLongClickListener(v -> { openMaps(); return true; });
        mapHelp = null;
        if (simple) {
            int top = (h - 330) / 2;
            mapIcon = icon(map, R.drawable.ic_maps, 24, top, 124, p.accent);
            mapText[0] = text(map, "", 168, top + 6, w - 180, 112, 86, figures, p.ink, Gravity.START);
            mapText[1] = text(map, "", 28, top + 144, w - 48, 46, 38, bold, p.ink, Gravity.START);
            mapText[2] = text(map, "", 28, top + 196, w - 48, 36, 29, medium, p.ink, Gravity.START);
            mapText[3] = text(map, "", 28, top + 240, w - 48, 32, 25, medium, p.soft, Gravity.START);
            FrameLayout help = button(map, "Show turns here", 0, top + 270, w, 60, this::openPhoneHelp);
            mapHelp = text(help, "Turns don't show? Tap here", 28, 0, w - 48, 60, 23, bold, p.accent, Gravity.START);
        } else {
            mapText[0] = text(map, "Map", 28, h / 2 - 61, w - 170, 88, 68, figures, p.ink, Gravity.START);
            mapText[1] = text(map, "Open " + mapsName, 28, h / 2 + 23, w - 150, 28, 23, medium, p.soft, Gravity.START);
            for (int i = 2; i < 4; i++) mapText[i] = text(map, "", 28, h / 2 + 14 + (i - 2) * 25, w - 150, 25, 20, medium, p.soft, Gravity.START);
            mapIcon = icon(map, R.drawable.ic_maps, w - 112, h / 2 - 42, 84, p.accent);
        }
        line(go, 0, h, w, 2);
        line(go, w / 2 - 1, h, 2, 96);
        place(go, "Work", 0, h + 2, w / 2 - 1, 94);
        place(go, "Home", w / 2 + 1, h + 2, w - w / 2 - 1, 94);

        // Air and weather.
        w = grid.at[Logic.AIR][2];
        h = grid.at[Logic.AIR][3];
        int mid = Math.round(w * .43f), y = (h - 112) / 2;
        FrameLayout air = panel(Logic.AIR);
        aqiStripe = put(air, new View(this), 0, 0, 12, h);
        aqi = text(air, "", 28, y + 15, mid - 30, 56, 56, figures, p.ink, Gravity.START);
        aqiWord = text(air, "", 28, y + 71, mid - 30, 26, 20, medium, p.soft, Gravity.START);
        wxPanel = put(air, new View(this), mid, 0, w - mid, h);
        line(air, mid, 0, 2, h);
        wxIcon = icon(air, R.drawable.ic_cloud, mid + 18, y + 31, 50, p.accent);
        wxTop = y;
        wxTitle = text(air, "", mid + 80, y + 16, w - mid - 84, 48, 46, bold, p.ink, Gravity.START);
        wxText = text(air, "", mid + 80, y + 64, w - mid - 84, 26, 21, medium, p.soft, Gravity.START);
        weatherTile = button(air, "Weather", 0, 0, w, h, this::openWeather);

        if (!simple) buildRows();

        // What is playing.
        w = grid.at[Logic.MUSIC][2];
        h = grid.at[Logic.MUSIC][3];
        int side = simple ? w / 4 : Math.round(w * .3f), centre = simple ? side : w - 2 * side, bh = h - 96;
        int big = simple ? 84 : 92;
        FrameLayout music = panel(Logic.MUSIC);
        FrameLayout now = button(music, "Open the music app", 0, 0, w, 96, this::openPlayer);
        song = text(now, "", 24, 14, w - 48, 36, 28, bold, p.ink, Gravity.START);
        songState = text(now, "", 24, 50, w - 48, 28, 21, medium, p.soft, Gravity.START);
        art = put(now, new ImageView(this), 14, 12, 72, 72);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        shownArt = null;
        prev = icon(button(music, "Previous song", 0, 96, side, bh, () -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), R.drawable.ic_prev, (side - 52) / 2, bh / 2 - 26, 52, p.accent);
        play = icon(button(music, "Play or pause", side, 96, centre, bh, () -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)), R.drawable.ic_play, (centre - big) / 2, (bh - big) / 2, big, p.accent);
        next = icon(button(music, "Next song", side + centre, 96, side, bh, () -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), R.drawable.ic_next, (side - 52) / 2, bh / 2 - 26, 52, p.accent);

        if (simple) buildMute(music, 3 * side, w - 3 * side, bh); else buildMute();
        if (simple) buildStrip(); else buildButtons();
        buildCalm();

        frame.removeAllViews();
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (opening != null) frame.addView(opening, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!simple) gauge.driving(DriveService.trip.mode == Logic.Trip.DRIVE, false);
        showCar();
        showWeather();
        showMedia();
        showMute();
        showPhone();
    }

    /** Lies over the clock or the speed, and shows only while the warning lasts. */
    private void buildCalm() {
        int w = grid.at[Logic.CAR][2], h = grid.at[Logic.CAR][3], top = (h - 262) / 2;
        calm = panel(Logic.CAR);
        ((GradientDrawable) calm.getBackground()).setColor(p.alert);
        FrameLayout b = button(calm, "Calm down. nana phone ki velthai messages ani. Tap to close", 0, 0, w, h, () -> { DriveService.speeding.dismiss(SystemClock.elapsedRealtime()); showCar(); });
        text(b, "CALM DOWN", 8, top, w - 16, 100, 74, figures, Color.WHITE, Gravity.CENTER);
        text(b, "nana phone ki velthai", 8, top + 110, w - 16, 40, 32, bold, Color.WHITE, Gravity.CENTER);
        text(b, "messages ani", 8, top + 150, w - 16, 40, 32, bold, Color.WHITE, Gravity.CENTER);
        calmSpeed = text(b, "", 8, top + 216, w - 16, 40, 30, medium, Color.WHITE, Gravity.CENTER);
        calm.setVisibility(View.GONE);
        calmOn = false;
    }

    /** A button of its own, shared with the phone where that can be connected. */
    private void buildMute() {
        int[] at = grid.at[Logic.MUTE];
        int w = at[2], h = at[3];
        boolean share = phoneApp;
        phoneText = null;
        if (share) {
            // Mute shares its place with the phone.
            w = (w - 12) / 2;
            FrameLayout f = panel(root, at[0], at[1], w, h), b = button(f, "", 0, 0, w, h, this::openPhone);
            b.setOnLongClickListener(v -> letGo());
            phoneIcon = icon(b, R.drawable.ic_auto, (w - 46) / 2, (h - 78) / 2, 46, p.accent);
            phoneText = text(b, "", 2, (h - 78) / 2 + 51, w - 4, 26, 21, bold, p.ink, Gravity.CENTER);
            muteTile = panel(root, at[0] + at[2] - w, at[1], w, h);
        } else {
            muteTile = panel(Logic.MUTE);
        }
        FrameLayout m = button((ViewGroup) muteTile, "Mute", 0, 0, w, h, this::mute);
        muteIcon = share ? icon(m, R.drawable.ic_sound, (w - 46) / 2, (h - 78) / 2, 46, p.ink) : icon(m, R.drawable.ic_sound, w / 2 - 86, h / 2 - 30, 60, p.ink);
        muteText = share ? text(m, "", 2, (h - 78) / 2 + 51, w - 4, 26, 21, bold, p.ink, Gravity.CENTER) : text(m, "", w / 2 - 6, h / 2 - 25, w / 2, 50, 38, bold, p.ink, Gravity.START);
    }

    /** The last button of the music panel. It turns red while muted. */
    private void buildMute(FrameLayout music, int x, int w, int h) {
        int tile = w - 12, high = Math.min(h - 24, Math.round(tile * 1.4f));
        muteTile = panel(music, x, 96 + (h - high) / 2, tile, high);
        muteIcon = icon(button((ViewGroup) muteTile, "Mute", 0, 0, tile, high, this::mute), R.drawable.ic_sound, (tile - 56) / 2, (high - 56) / 2, 56, p.ink);
        muteText = null;
    }

    private void buildButtons() {
        FrameLayout apps = panel(Logic.APPS);
        appButton(apps, 0, Apps.VIDEOS, "Videos", R.drawable.ic_video);
        appButton(apps, 1, Apps.MUSIC, "Music", R.drawable.ic_music);
        appButton(apps, 2, Apps.THIRD, fuelLog ? "Fuel log" : "Radio", fuelLog ? R.drawable.ic_pump : R.drawable.ic_radio);
        appButton(apps, 3, Apps.BLUETOOTH, "Bluetooth", R.drawable.ic_bluetooth);
        shortcut(apps, 4, p.light ? "Dark" : "Light", p.light ? R.drawable.ic_moon : R.drawable.ic_sun, this::otherColours);
        shortcut(apps, 5, "All apps", R.drawable.ic_apps, () -> { if (sheet != null) closeSheet(); else openApps(); });
    }

    private ImageView shortcut(ViewGroup in, int n, String name, int icon, Runnable tap) {
        int[] a = grid.at[Logic.APPS];
        int w = a[2] / 3, h = a[3] / 2, x = n % 3 * w, y = n / 3 * h, t = (h - 78) / 2;
        FrameLayout b = button(in, name, x, y, w, h, tap);
        ImageView i = icon(b, icon, (w - 46) / 2, t, 46, p.accent);
        TextView label = text(b, name, 2, t + 51, w - 4, 26, 20, bold, p.ink, Gravity.CENTER);
        if (n == 5) { appsIcon = i; appsText = label; }
        return i;
    }

    /** One of the four buttons the driver can point at any app: hold it to change. */
    private void appButton(ViewGroup in, int n, int slot, String name, int icon) {
        String chosen = Store.prefs(this).getString("button " + slot, null), label = name;
        Drawable own = null;
        if (chosen != null && chosen.equals(Apps.button(this, slot))) {
            try {
                android.content.pm.ActivityInfo a = getPackageManager().getActivityInfo(ComponentName.unflattenFromString(chosen), 0);
                label = a.loadLabel(getPackageManager()).toString();
                own = a.loadIcon(getPackageManager());
            } catch (PackageManager.NameNotFoundException e) { /* Removed since: the usual app takes over. */ }
        }
        ImageView i = shortcut(in, n, label, icon, () -> openButton(slot, name));
        if (own != null) { i.setImageTintList(null); i.setImageDrawable(own); }
        ((View) i.getParent()).setOnLongClickListener(v -> { chooseButton(slot, name); return true; });
    }

    private void openButton(int slot, String name) {
        String id = Apps.button(this, slot);
        if (id != null && Apps.pkg(id).equals(Apps.FUEL)) { openFuel(null); return; }
        if (id != null && go(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(id)))) {
            if (Apps.radio(this, Apps.pkg(id))) radio();
            return;
        }
        if (slot == Apps.BLUETOOTH && go(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) return;
        chooseButton(slot, name);
    }

    private void chooseButton(int slot, String name) {
        openPicker("App for " + name, a -> {
            Store.prefs(this).edit().putString("button " + slot, a.id).apply();
            rebuild();
            say("Hold the button to change it");
        });
    }

    // ---- What it shows ----
    private static String figure(double v, int decimals) { return String.format(Locale.ROOT, "%." + decimals + "f", v); }

    private void showCar() {
        if (root == null) return;
        Logic.Trip t = DriveService.trip;
        boolean drive = t.mode == Logic.Trip.DRIVE;
        int limit = Store.prefs(this).getInt("limit", 0);
        double v = Logic.dist(DriveService.kmh), kmpl = fuelLog ? fuel.kmpl() : 0, since = 0;
        boolean over = limit > 0 && v > limit;
        boolean warn = DriveService.speeding.shows(SystemClock.elapsedRealtime());
        if (warn) set(calmSpeed, v < 0 ? "" : Math.round(v) + " " + Logic.speedUnit() + (over ? ", limit " + limit : ""));
        if (warn != calmOn) { calmOn = warn; calm.setVisibility(warn ? View.VISIBLE : View.GONE); }
        String unit = v < 0 ? "no GPS signal" : over ? Logic.speedUnit() + ", limit " + limit : Logic.speedUnit();
        if (simple) {
            String clock = clock(), today = Math.round(Logic.dist(DriveService.log(this).since(now().toLocalDate().atStartOfDay(now().getZone()).toInstant().toEpochMilli()))) + " " + Logic.distUnit() + " today";
            set(range, drive ? v < 0 ? "--" : String.valueOf(Math.round(v)) : clock);
            range.setTextColor(drive && over ? p.over : p.ink);
            set(rangeText, drive ? unit : date());
            set(stat[0], drive ? clock + ", " + figure(Logic.dist(t.km), 1) + " " + Logic.distUnit() + " this trip" : today);
            return;
        }
        gauge.speed(v < 0 ? "--" : String.valueOf(Math.round(v)), unit, over);
        gauge.driving(drive, visible);
        String tripKm = figure(Logic.dist(t.km), 1) + " " + Logic.distUnit(), minutes = t.minutes() + " min";

        if (fuelLog) {
            since = fuel.has("as_of") ? DriveService.log(this).since(fuel.time("as_of")) : 0;
            double litres = fuel.litres(since);
            boolean known = !Double.isNaN(litres);
            double km = known ? litres * kmpl : 0;
            boolean low = known && (kmpl > 0 ? km < 60 : litres < 5);
            gauge.level(known ? Math.round(litres / fuel.tank() * 200) / 200.0 : 0, low, true);
            set(range, !known ? "--" : kmpl > 0 ? Math.round(Logic.dist(km)) + " " + Logic.distUnit() : Math.round(Logic.volume(litres)) + " " + Logic.volumeUnit());
            range.setTextColor(low ? p.warn : p.ink);
            set(rangeText, !known ? "Tap to add a refuel" : low ? "Low fuel, tap to find a station" : fuel.num("litres_known") == 0 ? "or more of fuel left" : "of fuel left");
            if (t.mode != Logic.Trip.READY) {
                stats(tripKm, "this trip", minutes, "time", kmpl > 0 ? figure(Logic.volume(t.km / kmpl), 1) + " " + Logic.volumeUnit() : "--", "fuel used");
            } else {
                boolean service = fuel.has("service_km_left");
                double left = fuel.num("service_km_left") - since;
                stats(kmpl > 0 ? figure(Logic.economy(kmpl), 1) : "--", Logic.economyUnit(),
                    fuel.has("month_fuel") ? Logic.money(fuel.text("currency"), fuel.num("month_fuel")) : "--", "this month",
                    service ? Math.abs(Math.round(Logic.dist(left))) + " " + Logic.distUnit() : "--", service && left < 0 ? "service late" : "to service");
            }
        } else {
            // Without Fuel log: a clock, the distance driven, and dots that follow the speed.
            gauge.level(drive && v > 0 ? Math.round(v / (Logic.units == Logic.METRIC ? 160 : 100) * Logic.DOTS) / (double) Logic.DOTS : 0, over, false);
            range.setTextColor(p.ink);
            java.time.ZonedDateTime now = now();
            set(range, clock());
            set(rangeText, date());
            long midnight = now.toLocalDate().atStartOfDay(now.getZone()).toInstant().toEpochMilli();
            Logic.DriveLog log = DriveService.log(this);
            String week = Math.round(Logic.dist(log.since(midnight - 6 * 86400000L))) + " " + Logic.distUnit();
            if (t.mode != Logic.Trip.READY) stats(tripKm, "this trip", minutes, "time", week, "last 7 days");
            else stats(Math.round(Logic.dist(log.since(midnight))) + " " + Logic.distUnit(), "today", week, "last 7 days", Math.round(Logic.dist(log.total)) + " " + Logic.distUnit(), "since installed");
        }

        long timer = Store.prefs(this).getLong("parked", 0);
        if (drive && timer != 0) { Store.prefs(this).edit().remove("parked").apply(); timer = 0; }
        if (drive) {
            row(0, "Fuel station", "Nearest on the map", R.drawable.ic_pump, false);
            row(1, "Parking", "Nearest on the map", R.drawable.ic_park, false);
            return;
        }
        if (timer != 0) {
            long gone = Store.now() - timer;
            row(0, gone < 0 ? "Parked" : "Parked " + Logic.timer(gone), "Tap to stop", R.drawable.ic_clock, false);
        } else if (t.mode == Logic.Trip.PARKED || !fuelLog) {
            row(0, "Parking timer", "Tap to start", R.drawable.ic_clock, false);
        } else {
            long zone = TimeZone.getDefault().getOffset(Store.now());
            String ago = fuel.has("last_fill") && Store.clockSet(this) ? Logic.ago(Store.now() + zone, fuel.time("last_fill") + zone) : "";
            row(0, "Log fuel", ago.isEmpty() ? "Add a refuel" : "Last filled " + ago, R.drawable.ic_pump, false);
        }
        String service = fuel.text("service_status"), paper = fuel.text("doc_status");
        if (!fuelLog) {
            row(1, "Fuel station", "Nearest on the map", R.drawable.ic_pump, false);
        } else if (!paper.isEmpty() && (!paper.equals("OK") || service.isEmpty() || service.equals("OK"))) {
            row(1, fuel.text("doc_title"), Logic.expiry((long) fuel.num("doc_days_left")), R.drawable.ic_paper, !paper.equals("OK"));
        } else if (!service.isEmpty()) {
            row(1, fuel.text("service_title"), service.equals("OVERDUE") ? "Overdue" : service.equals("DUE_SOON") ? "Due soon" : "Not due yet", R.drawable.ic_car, !service.equals("OK"));
        } else {
            row(1, "Papers and service", "Add the dates in Fuel log", R.drawable.ic_paper, false);
        }
    }

    private static java.time.ZonedDateTime now() { return java.time.Instant.ofEpochMilli(Store.now()).atZone(java.time.ZoneId.systemDefault()); }

    private String clock() { return Store.clockSet(this) ? now().format(java.time.format.DateTimeFormatter.ofPattern(Logic.h24 ? "HH:mm" : "h:mm", Locale.ROOT)) : "--:--"; }

    private String date() { return Store.clockSet(this) ? now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)) : "Waiting for the time"; }

    private void stats(String... s) {
        for (int i = 0; i < 3; i++) {
            if (!TextUtils.equals(stat[i].getText(), s[i * 2])) {
                stat[i].setText(s[i * 2]);
                stat[i].setTextSize(TypedValue.COMPLEX_UNIT_PX, px(s[i * 2].length() > 8 ? 28 : 36)); // Large amounts of money.
            }
            set(statText[i], s[i * 2 + 1]);
        }
    }

    private void row(int n, String title, String sub, int icon, boolean warn) {
        if (!TextUtils.equals(rowTitle[n].getText(), title)) {
            rowTitle[n].setText(title);
            rowIcon[n].setImageResource(icon);
            ((View) rowTitle[n].getParent()).setContentDescription(title + ", " + sub);
        }
        set(rowText[n], sub);
        rowText[n].setTextColor(warn ? p.warn : p.soft);
    }

    private void tapRow(int n) {
        boolean drive = DriveService.trip.mode == Logic.Trip.DRIVE;
        if (drive || n == 1 && !fuelLog) { nearby(drive && n == 1 ? "parking" : "fuel station"); return; }
        if (n == 1) { openFuel("reminders"); return; }
        if (Store.prefs(this).getLong("parked", 0) != 0) Store.prefs(this).edit().remove("parked").apply();
        else if (DriveService.trip.mode == Logic.Trip.PARKED || !fuelLog) Store.prefs(this).edit().putLong("parked", Store.now()).apply();
        else { openFuel("refuel"); return; }
        showCar();
    }

    private int drawable(String icon) { return getResources().getIdentifier("ic_" + icon, "drawable", getPackageName()); }

    private void showWeather() {
        if (root == null) return;
        Weather w = weather;
        long age = w == null ? Long.MAX_VALUE : Math.max(0, Store.now() - w.at);
        // Until the clock is set, the age is unknown, so an old reading is not passed off as a new one.
        if (w == null || age > 2 * 3600000L || !Store.clockSet(this)) w = null;
        boolean known = w != null && w.aqi > 0, alert = w != null && w.sky.alert != null && age < 3600000L, old = w != null && age > 30 * 60000L;
        int band = known ? Logic.band(w.aqi, w.india ? Logic.AQI_TOP : Logic.US_TOP) : 0;
        String word = known ? (w.india ? Logic.AQI_WORD : Logic.US_WORD)[band] : "not known";
        aqiStripe.setBackgroundColor(known ? Logic.AQI_COLOUR[band] : p.line);
        set(aqi, known ? String.valueOf(w.aqi) : "--");
        set(aqiWord, "AQI " + word);
        wxPanel.setBackgroundColor(alert ? p.warn : Color.TRANSPARENT);
        boolean small = w == null || alert;
        ((FrameLayout.LayoutParams) wxTitle.getLayoutParams()).topMargin = px(wxTop + (small ? 24 : 16));
        wxTitle.getLayoutParams().height = px(small ? 34 : 48);
        wxTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(small ? 26 : 46));
        wxTitle.setText(w == null ? "Weather" : alert ? w.sky.alert : Logic.deg(w.temp));
        wxText.setText(w == null ? (fetching ? "Loading" : !located() && !Store.prefs(this).contains("lat") ? "Needs location" : "No internet") : old && !alert ? age / 60000 + " min ago" : w.sky.alert != null && !alert ? "" : w.sky.text);
        wxTitle.setTextColor(alert ? p.warnInk : p.ink);
        wxText.setTextColor(alert ? p.warnInk : p.soft);
        wxIcon.setImageResource(drawable(w == null ? "offline" : w.sky.icon));
        tint(wxIcon, alert ? p.warnInk : p.accent);
        weatherTile.setContentDescription((known ? "Air quality " + w.aqi + ", " + word : "Air quality not known") + ". " + wxTitle.getText() + ", " + wxText.getText());
    }

    private void showMedia() {
        if (root == null) return;
        if (muted && !focused && !wheel && media.local()) { muted(false); return; } // Another player was started on purpose.
        MediaController m = media.allowed ? media.current() : null;
        boolean on = m != null ? media.on(m) : !media.allowed && (media.phone ? media.heard() : media.sound());
        if (!media.allowed) {
            set(song, "Show song names");
            set(songState, "Tap to allow");
        } else if (m == null) {
            set(song, "Nothing playing");
            set(songState, media.lastApp().isEmpty() ? "Play music in any app" : "Play opens " + Apps.name(this, media.lastApp()));
        } else if (Media.isPhone(m)) {
            boolean named = Media.named(m);
            String by = named ? Media.artist(m) : "";
            set(song, named && Media.title(m) != null ? Media.title(m) : "Phone music");
            set(songState, !named ? "Tap to show song names" : by.isEmpty() ? "On the phone" : by);
        } else {
            String title = Media.title(m), app = Apps.name(this, m.getPackageName());
            set(song, title == null ? app : title);
            set(songState, title == null ? "" : app);
        }
        android.graphics.Bitmap cover = Media.isPhone(m) && Media.named(m) ? Media.art(m) : null;
        if (cover != shownArt) {
            shownArt = cover;
            art.setImageBitmap(cover);
            for (TextView v : new TextView[] {song, songState}) {
                FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) v.getLayoutParams();
                l.leftMargin = px(cover == null ? 24 : 100);
                l.width = px(grid.at[Logic.MUSIC][2] - (cover == null ? 48 : 116));
                v.requestLayout();
            }
        }
        // The picture says how things are, as the driver asked: bars while it is paused. With nothing to pause, the arrow.
        int icon = on && !muted || m == null && !media.phone ? R.drawable.ic_play : R.drawable.ic_pause;
        if (!Integer.valueOf(icon).equals(play.getTag())) {
            play.setImageResource(icon);
            play.setTag(icon);
        }
        tint(prev, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_PREVIOUS) ? p.accent : p.line);
        tint(next, !media.allowed || Media.can(m, PlaybackState.ACTION_SKIP_TO_NEXT) ? p.accent : p.line);
    }

    private void showMute() {
        if (root == null) return;
        int ink = muted ? Color.WHITE : p.ink;
        ((GradientDrawable) muteTile.getBackground()).setColor(muted ? p.alert : muteText == null ? Color.TRANSPARENT : p.panel);
        if (muteText != null) {
            muteText.setTextColor(ink);
            set(muteText, muted ? "Unmute" : "Mute");
        }
        ((View) muteIcon.getParent()).setContentDescription(muted ? "Unmute" : "Mute");
        muteIcon.setImageResource(muted ? R.drawable.ic_muted : R.drawable.ic_sound);
        tint(muteIcon, ink);
    }

    // ---- The phone ----
    private Logic.Turn route() { return phoneApp ? phone.turn() : null; }

    private void showPhone() {
        if (root == null) return;
        media.phone = phoneApp && phone.on();
        Logic.Turn t = route();
        String opens = "Open " + (media.phone ? "Android Auto" : carPlay() ? "Apple CarPlay" : mapsName);
        if (simple) {
            int now = t != null ? TURN : mapState();
            if (now == HERE) findPlace();
            String[] s = t != null ? new String[] {t.what(), t.road.isEmpty() ? t.arrival() : t.road, t.road.isEmpty() ? "" : t.arrival()}
                : now == NO_PHONE ? new String[] {phone.link.mode == Logic.Link.CONNECTING ? "Connecting" : "Connect to phone", "Tap to connect", "Hold for " + mapsName}
                : now == NOT_ALLOWED ? new String[] {"Allow location", "To show where you are", ""}
                : now == LOCATION_OFF ? new String[] {"Turn on location", "To show where you are", ""}
                : now == HERE ? where == null ? new String[] {"Finding location", "No route yet", ""} : new String[] {where[0], where[1], "No route yet"}
                : new String[] {opens, "", ""};
            set(mapText[0], t == null ? "Map" : t.distance());
            for (int i = 0; i < 3; i++) set(mapText[i + 1], s[i]);
            if (t == null) opens = s[0] + (s[1].isEmpty() ? "" : ". " + s[1]);
            ((View) mapHelp.getParent()).setVisibility(t == null && media.phone && !Phone.shares(this) ? View.VISIBLE : View.GONE);
        } else {
            int mid = (grid.at[Logic.MAP][3] - 96) / 2;
            line(mapText[0], t == null ? "Map" : t.distance(), mid - (t == null ? 61 : 70), t == null ? 88 : 54, t == null ? 68 : 46, p.ink);
            line(mapText[1], t == null ? opens : t.what(), mid + (t == null ? 23 : -17), t == null ? 28 : 30, t == null ? 23 : 25, t == null ? p.soft : p.ink);
            set(mapText[2], t == null ? "" : t.road.isEmpty() ? t.arrival() : t.road);
            set(mapText[3], t == null || t.road.isEmpty() ? "" : t.arrival());
        }
        int icon = t == null ? R.drawable.ic_maps : t.arriving() ? R.drawable.ic_pin : t.side == Logic.Turn.LEFT ? R.drawable.ic_left : t.side == Logic.Turn.RIGHT ? R.drawable.ic_right : R.drawable.ic_ahead;
        if (!Integer.valueOf(icon).equals(mapIcon.getTag())) {
            mapIcon.setImageResource(icon);
            mapIcon.setTag(icon);
        }
        ((View) mapIcon.getParent()).setContentDescription((t == null ? opens : t.distance() + ", " + t.what() + " " + t.road + ". " + opens) + (linked() ? ". Hold for " + mapsName : ""));
        if (phoneText == null) return;
        int mode = phone.link.mode;
        if (simple) {
            status(phoneText, "Android Auto", !phoneApp ? "Get the app" : mode == Logic.Link.ON ? "Connected" : mode == Logic.Link.CONNECTING ? "Connecting" : "Connect to phone", mode == Logic.Link.ON ? ". Hold to disconnect" : "");
            status(carText, "Apple CarPlay", !carApp ? "Get the app" : carPlay() ? "Connected" : "Connect to phone", "");
            return;
        }
        set(phoneText, phone.link.label());
        tint(phoneIcon, mode == Logic.Link.ON ? p.lit : mode == Logic.Link.FAILED ? p.warn : p.accent);
        ((View) phoneText.getParent()).setContentDescription(mode == Logic.Link.ON ? "Open Android Auto. Hold to disconnect" : phone.link.label());
    }

    private void status(TextView t, String name, String s, String more) {
        set(t, s);
        ((View) t.getParent()).setContentDescription(name + ". " + s + more);
    }

    /** CarPlay runs in the app DiPlay, which has a player open for as long as an iPhone is connected. */
    private boolean carPlay() { return carApp && media.has(Apps.CARPLAY); }

    private boolean linked() { return phoneApp && phone.on() || carPlay(); }

    private static final int TURN = 0, NO_PHONE = 1, NOT_ALLOWED = 2, LOCATION_OFF = 3, HERE = 4, MAPS = 5;

    /** What the simple layout's map says without a route. */
    private int mapState() { return !phoneApp && !carApp ? MAPS : !linked() ? NO_PHONE : !located() ? NOT_ALLOWED : !locationOn() ? LOCATION_OFF : HERE; }

    private void tapMap() {
        int now = !simple || route() != null ? TURN : mapState();
        if (now == NOT_ALLOWED) allowLocation();
        else if (now == LOCATION_OFF) { if (!go(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))) say("Turn on location in this display's settings"); }
        else if (phoneApp && phone.on()) openPhone();
        else if (carPlay()) openCarPlay();
        else if (now == NO_PHONE) { if (carApp && (!phoneApp || Store.prefs(this).getBoolean("iphone", false))) openCarPlay(); else openPhone(); }
        else openMaps();
    }

    private void allowLocation() {
        asked = SystemClock.elapsedRealtime();
        if (!located()) requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION);
    }

    /** The map button's lines grow and shrink: large for its name, smaller to fit a turn. */
    private void line(TextView t, String s, int y, int h, int size, int colour) {
        set(t, s);
        t.setTextColor(colour);
        if (Integer.valueOf(size).equals(t.getTag())) return;
        t.setTag(size);
        ((FrameLayout.LayoutParams) t.getLayoutParams()).topMargin = px(y);
        t.getLayoutParams().height = px(y + h) - px(y);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
    }

    private boolean letGo() {
        if (!phone.on()) return false;
        phone.disconnect(this);
        say("Disconnecting the phone");
        return true;
    }

    /** Remembers which kind of phone was used last, for the Map button. */
    private void openCarPlay() {
        Store.prefs(this).edit().putBoolean("iphone", true).apply();
        Intent i = carApp ? getPackageManager().getLaunchIntentForPackage(Apps.CARPLAY) : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/shihabal3amri/DiPlay/releases"));
        if (i == null || !go(i)) say(carApp ? "Couldn't open DiPlay" : "Install DiPlay from github.com/shihabal3amri/DiPlay");
    }

    private void openPhone() {
        Store.prefs(this).edit().putBoolean("iphone", false).apply();
        if (!phoneApp) {
            if (!go(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/andreknieriem/open-headunit/releases")))) say("Install Open Headunit from github.com/andreknieriem/open-headunit");
            return;
        }
        Intent i = phone.open();
        if (i == null || !go(i)) { say("Couldn't open Open Headunit"); return; }
        if (!phone.on()) phone.lookForCable();
    }

    private void openPhoneHelp() {
        words("Android Auto",
            "Android Auto runs in the app Open Headunit. Connect the phone there once, while parked.",
            "Tap Android Auto or Map to open it. Hold Android Auto to disconnect, Map for this display's maps.",
            "For song names: its Settings, Advanced, Audio, \u201cAA now playing on media session\u201d and tap Save.",
            "For turns on the Map button: its Settings, Advanced, Navigation, \u201cShare navigation with apps\u201d, Car Home. Not in the Play Store version.",
            "If its own menu shows at startup: Settings, Auto-start, Start on boot, \u201cWait in the background\u201d.",
            "Keep \u201cUse as Car Launcher\u201d off there, or the Home button may open it.");
    }

    private void openSongHelp() {
        words("Song names",
            "Open Headunit keeps the song to itself until this is turned on. It is needed once, while parked:",
            "1.  Open the app Open Headunit, and its Settings.",
            "2.  Under Advanced, Audio, turn on \u201cAA now playing on media session\u201d.",
            "3.  Tap Save. Without that, the switch goes back off.",
            "4.  Play a song on the phone. Its name and artist then show on this screen.");
    }

    // ---- Music and sound ----
    private void openPlayer() {
        if (!media.allowed) {
            allowSongs();
            return;
        }
        MediaController m = media.current();
        if (Media.isPhone(m) && !Media.named(m)) { openSongHelp(); return; }
        openApp(m == null ? media.lastApp() : m.getPackageName());
    }

    private void openApp(String pkg) {
        if (pkg.isEmpty()) { openButton(Apps.MUSIC, "Music"); return; }
        if (pkg.equals("com.android.bluetooth")) { openButton(Apps.BLUETOOTH, "Bluetooth"); return; }
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null || !go(i)) openButton(Apps.MUSIC, "Music");
    }

    private void allowSongs() {
        if (!go(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) say("This display's settings have no page for notification access");
    }

    private void key(int code) {
        if (muted && phoneHeld && code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { mute(); return; }
        if (radio && code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && phone.on() && !media.heard() && Media.isPhone(media.current())) {
            endRadio();
            main.postDelayed(() -> { media.toggle(true); showMedia(); }, 700);
            return;
        }
        boolean sent = media.press(code);
        showMedia();
        if (sent || code != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) return;
        // Nothing was playing. If the last player does not wake up by itself, open it.
        main.postDelayed(() -> {
            if (visible && !Media.playing(media.current()) && !getSystemService(AudioManager.class).isMusicActive()) openApp(media.lastApp());
        }, 2500);
    }

    /**
     * Players on the display pause while Mute holds audio focus, and resume when it is released. Many car displays refuse
     * volume changes from added apps, so this works where a volume mute would not. The volume is muted too, where allowed.
     *
     * Android Auto needs a key instead, and only that. Taking the focus from it makes some displays pause the phone by
     * Bluetooth, so that the key would start it again, and can leave its sound without the car's speakers.
     */
    private final AudioManager.OnAudioFocusChangeListener focus = change -> {
        // Something else was started on purpose, so we are no longer muting. Short prompts give focus back by themselves.
        if (change == AudioManager.AUDIOFOCUS_LOSS) { focused = false; muted(false); }
    };

    private void mute() {
        AudioManager am = getSystemService(AudioManager.class);
        pressed = SystemClock.elapsedRealtime();
        if (muted) {
            boolean resume = phoneHeld && !media.goesOn();
            if (focused) am.abandonAudioFocus(focus);
            focused = false;
            muted(false);
            if (resume) media.flip();
            showMedia();
            return;
        }
        boolean car = phoneApp && (phone.on() || media.heard()), loud = car && media.loud();
        if (!car || media.local() || media.hidden) {
            focused = am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        muted(true);
        main.removeCallbacks(later);
        if (loud) holdPhone();
        else if (car && media.sound()) main.postDelayed(later, 900);
    }

    /**
     * Together with another app the phone may play without having said so. An app that still says it plays, after it was
     * asked for quiet, never did: then the sound is the phone's. Otherwise a key that can't start it by mistake must do.
     */
    private final Runnable later = () -> {
        if (!muted || phoneHeld) return;
        if (media.sound() && media.local() && media.unsure()) holdPhone(); else media.pausePhone();
    };

    private void holdPhone() {
        phoneHeld = true;
        unsure = !media.heard();
        media.flip();
        showMedia();
        checks = 0;
        main.removeCallbacks(still);
        main.postDelayed(still, 4000);
    }

    /** The key may have been lost, or have started what was already paused. */
    private final Runnable still = new Runnable() {
        @Override public void run() {
            if (!muted || !phoneHeld) return;
            if (media.goesOn()) media.flip(); else if (!unsure && media.heard()) media.pausePhone();
            if (++checks < 3) main.postDelayed(this, 4000);
        }
    };

    /** The mute button on the steering wheel, on displays that let Android do the muting. The Mute button here follows it. */
    private final BroadcastReceiver wheelMute = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return;
            boolean now = getSystemService(AudioManager.class).isStreamMute(AudioManager.STREAM_MUSIC);
            if (now == muted) return; // Our own doing.
            if (!now && SystemClock.elapsedRealtime() - pressed < 3000) return; // Some displays take it back at once. The phone is paused all the same.
            if (!now) { mute(); return; }
            wheel = muted = true;
            phoneHeld = false;
            showMute();
            if (visible && phoneApp && phone.on() && !media.local() && media.playsOn()) holdPhone(); else showMedia();
        }
    };

    /** On other displays that button arrives here as a key. */
    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code != KeyEvent.KEYCODE_VOLUME_MUTE && code != KeyEvent.KEYCODE_MUTE) return super.onKeyDown(code, e);
        if (e.getRepeatCount() == 0) mute();
        return true;
    }

    private void volume(boolean on) {
        try {
            getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_UNMUTE : AudioManager.ADJUST_MUTE, 0);
        } catch (RuntimeException e) { /* Not allowed here: pausing the player is enough. */ }
    }

    private void muted(boolean on) {
        muted = on;
        phoneHeld = wheel = false;
        volume(!on);
        Store.prefs(this).edit().putBoolean("muted", on).apply();
        showMute();
        showMedia();
    }

    /** Whether the phone's music pauses when another app begins to play. What plays is known only with notification access. */
    private boolean oneSound() { return phoneApp && media.allowed && Store.prefs(this).getBoolean("one sound", true); }

    private boolean listens;

    private void sounds() {
        if (listens || !phone.on() || !oneSound()) return;
        listens = true;
        media.forget();
        main.post(listen);
    }

    /** Also behind another app, because that is where a video plays. */
    private final Runnable listen = new Runnable() {
        @Override public void run() {
            listens = phone.on() && oneSound();
            if (!listens) return;
            boolean other = media.local() || media.hidden;
            if (other && !others) radio = false; // It took the radio's place.
            others = other;
            if (media.oneSound(muted, visible, radio, inFront) == Logic.OneSound.PAUSE_OTHER && (radio || media.hidden && !media.local())) {
                endRadio();
                // Asking the radio, or an app that can't be told to pause, for quiet may have stopped the phone as well.
                main.postDelayed(() -> { if (!radio && !muted && phone.on() && !media.local() && !media.playsOn()) media.toggle(true); }, 4500);
            }
            main.postDelayed(this, 500);
        }
    };

    /** What the radio of many of these displays tells its home screen; 2 means that it was opened. */
    private static final String RADIO = "com.txznet.launcher.radio.action.recv";
    private final BroadcastReceiver tuner = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (i.getIntExtra("action", 0) == 2 && !radio) radio(); }
    };

    /** The car's own radio is opened: the phone's music pauses, as for a video. It may have been opened before, so this begins anew. */
    private void radio() {
        radio = false;
        media.forget();
        main.removeCallbacks(tuned);
        main.postDelayed(tuned, 1100);
    }

    private final Runnable tuned = () -> radio = true;

    /** Radios stop, or hand back the car's speakers, when another app takes the sound for good. It is given back at once. */
    private void endRadio() {
        radio = false;
        AudioManager am = getSystemService(AudioManager.class);
        AudioManager.OnAudioFocusChangeListener l = change -> {};
        am.requestAudioFocus(l, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        am.abandonAudioFocus(l);
    }

    // ---- Opening things ----
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void openMaps() {
        String m = Apps.maps(this);
        Intent i = m == null ? new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0")) : getPackageManager().getLaunchIntentForPackage(m);
        if (i == null || !go(i)) say("Install a maps app first, such as Google Maps");
    }

    private boolean go(Intent i) {
        start.end(); // From here on the driver decides what is in front.
        try {
            ComponentName to = i.getComponent();
            String app = to == null ? "" : to.getPackageName();
            inFront = app.equals(Phone.APP) || app.equals(Apps.CARPLAY) || !app.isEmpty() && Apps.radio(this, app) ? "" : app;
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (Intent.ACTION_MAIN.equals(i.getAction()) ? Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED : 0)));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void openFuel(String page) {
        fuelRead = 0; // Something may have been added, so ask again on the way back.
        Intent i = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(Apps.FUEL, "app.fuellog.MainActivity")).putExtra("dark", !p.light);
        if (page != null) i.putExtra("open", page);
        if (!go(i)) say("Fuel log isn't installed");
    }

    private void nearby(String what) { map(Apps.search(this, what), what); }

    /** If the chosen app can't show places, any other maps app may. */
    private void map(Intent i, String to) {
        if (!go(i) && !go(Apps.anyMap(to))) say("Install a maps app first, such as Google Maps");
    }

    /** Work and Home: directions to a place saved here, or to the one saved in the maps app. Hold to change. */
    private void place(ViewGroup in, String name, int x, int y, int w, int h) {
        FrameLayout b = button(in, name, x, y, w, h, () -> {
            String to = Store.prefs(this).getString("place " + name, null);
            if (to == null) choosePlace(name);
            else map(Apps.directions(this, to), to);
        });
        b.setOnLongClickListener(v -> { choosePlace(name); return true; });
        text(b, name, 0, 0, w, h, 30, bold, p.ink, Gravity.CENTER);
    }

    private void choosePlace(String name) {
        FrameLayout s = openSheet("Where is " + name.toLowerCase(Locale.ROOT) + "?");
        choice(s, 98, "The car is there now", "Save this place", R.drawable.ic_pin, () -> {
            Location l = null;
            try { l = getSystemService(LocationManager.class).getLastKnownLocation(LocationManager.GPS_PROVIDER); } catch (RuntimeException e) { /* Handled below. */ }
            if (l == null || SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos() > 60_000_000_000L) say(located() ? "No GPS signal here. Try again outside" : "Allow location in Settings first");
            else savePlace(name, String.format(Locale.ROOT, "%.6f,%.6f", l.getLatitude(), l.getLongitude()));
        });
        choice(s, 240, "Use my maps app", "Searches for the place you saved there as " + name, R.drawable.ic_maps, () -> savePlace(name, name));
    }

    private void choice(FrameLayout in, int y, String title, String sub, int icon, Runnable tap) {
        int w = grid.at[Logic.SHEET][2];
        FrameLayout b = button(in, title, 0, y, w, 140, tap);
        text(b, title, 32, 32, w - 180, 42, 34, bold, p.ink, Gravity.START);
        text(b, sub, 32, 76, w - 180, 30, 24, medium, p.soft, Gravity.START);
        icon(b, icon, w - 100, 38, 64, p.accent);
        line(in, 0, y + 140, w, 2);
    }

    private void savePlace(String name, String to) {
        Store.prefs(this).edit().putString("place " + name, to).apply();
        closeSheet();
        say(name + " saved. Hold the button to change it");
    }

    // ---- Sheets over the larger side of the screen ----
    private FrameLayout openSheet(String name) {
        boolean again = name.equals(sheetName);
        if (sheet != null) { root.removeView(sheet); sheet = null; }
        sheetName = name;
        int w = grid.at[Logic.SHEET][2];
        sheet = panel(Logic.SHEET);
        ((GradientDrawable) sheet.getBackground()).setColor(p.sheet);
        sheet.setClickable(true);
        text(sheet, name, 32, 12, name.equals("All apps") ? 290 : w - 150, 72, 52, figures, p.ink, Gravity.START);
        icon(button(sheet, "Close", w - 100, 0, 100, 96, this::closeSheet), R.drawable.ic_close, 29, 27, 42, p.accent);
        line(sheet, w - 102, 0, 2, 96);
        line(sheet, 0, 96, w, 2);
        if (!again) {
            sheet.setAlpha(0);
            sheet.setTranslationY(px(40));
            sheet.animate().alpha(1).translationY(0).setDuration(300).setInterpolator(new PathInterpolator(.3f, .7f, .25f, 1)).withLayer();
        }
        appsButton("Close", R.drawable.ic_close);
        return sheet;
    }

    private void closeSheet() {
        if (sheet == null) return;
        FrameLayout s = sheet;
        if ("Settings".equals(sheetName)) Store.prefs(this).edit().putBoolean("set up", true).apply();
        sheet = null;
        sheetName = null;
        s.animate().alpha(0).translationY(px(40)).setDuration(200).withLayer().withEndAction(() -> { if (s.getParent() != null) ((ViewGroup) s.getParent()).removeView(s); });
        appsButton("All apps", R.drawable.ic_apps);
    }

    /** The simple layout has no such button. */
    private void appsButton(String name, int icon) {
        if (appsText == null) return;
        appsText.setText(name);
        appsIcon.setImageResource(icon);
    }

    private void openWeather() {
        if (weather == null || Store.now() - weather.at > 2 * 3600000L) {
            nextWeather = 0;
            say(place() == null ? "Allow location in Settings to see the weather here" : "Needs internet. Trying again");
            return;
        }
        FrameLayout s = openSheet("Next few hours");
        int n = weather.hours.length, all = grid.at[Logic.SHEET][2], h = grid.at[Logic.SHEET][3], top = 98 + (h - 98 - 420) / 2;
        for (int i = 0; i < n; i++) {
            int w = all / n, x = i * w;
            if (i > 0) line(s, x, 98, 2, h - 158);
            text(s, weather.hours[i][0], x, top, w, 34, 26, medium, p.soft, Gravity.CENTER);
            icon(s, drawable(weather.hours[i][1]), x + (w - 72) / 2, top + 80, 72, p.accent);
            text(s, weather.hours[i][2], x, top + 200, w, 60, 54, figures, p.ink, Gravity.CENTER);
            text(s, weather.hours[i][3], x + 4, top + 280, w - 8, 30, 21, medium, p.soft, Gravity.CENTER);
        }
        line(s, 0, h - 60, all, 2);
        text(s, "Weather and air quality from Open-Meteo.com", 32, h - 48, all - 64, 36, 20, medium, p.soft, Gravity.START);
    }

    // ---- Settings, which is also the first thing a new user sees ----
    private int settingY;

    private void openSettings() {
        ScrollView old = sheet == null || !"Settings".equals(sheetName) ? null : sheet.findViewWithTag("list");
        int at = old == null ? 0 : old.getScrollY();
        FrameLayout s = openSheet("Settings"), list = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setTag("list");
        scroll.addView(list);
        settingY = 0;
        android.content.pm.ResolveInfo home = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        boolean isHome = home != null && home.activityInfo.packageName.equals(getPackageName());
        setting(list, "Location", "For speed, distance and local weather", located() ? "On" : "Allow", this::allowLocation);
        setting(list, "Song names", "Needs notification access. No notification is read", media.allowed ? "On" : "Allow", this::allowSongs);
        setting(list, "Home screen", "Open Car Home when the display starts", isHome ? "On" : "Choose", () -> { if (!go(new Intent(Settings.ACTION_HOME_SETTINGS)) && !go(new Intent(Settings.ACTION_SETTINGS))) say("Press the home button and choose Car Home"); });
        setting(list, "Theme", "Colours for the day and the night", Palette.NAME[theme()], this::openThemes);
        int shape = Store.prefs(this).getInt("car shape", 0);
        setting(list, "Your car", "Shape and colour, or your own picture", shape < 0 ? "Your picture" : CarArt.COLOUR[Store.prefs(this).getInt("car colour", 1)] + " " + CarArt.SHAPE[shape].toLowerCase(Locale.ROOT).replace("suv", "SUV"), this::openCar);
        setting(list, "Units", "Fuel log itself always uses km and litres", Logic.UNITS[Logic.units], () -> {
            Logic.units = (Logic.units + 1) % Logic.UNITS.length;
            Store.prefs(this).edit().putInt("units", Logic.units).remove("limit").apply();
            weather = Weather.saved(this);
            rebuild();
        });
        int limit = Store.prefs(this).getInt("limit", 0);
        setting(list, "Speed warning", "A red alert for one minute above this", limit == 0 ? "Off" : limit + " " + Logic.speedUnit(), () -> {
            int i = 0;
            while (i < LIMITS.length - 1 && LIMITS[i] != limit) i++;
            Store.prefs(this).edit().putInt("limit", LIMITS[(i + 1) % LIMITS.length]).apply();
            openSettings();
        });
        boolean sound = Store.prefs(this).getBoolean("limit sound", true);
        if (limit > 0) setting(list, "Warning sound", "Two beeps, also over Android Auto. Silent while muted", sound ? "On" : "Off", () -> { Store.prefs(this).edit().putBoolean("limit sound", !sound).apply(); openSettings(); });
        String maps = Apps.maps(this);
        setting(list, "Maps app", "Used by Map, Work, Home and nearby places", maps == null ? "Choose" : Apps.name(this, maps), () -> openPicker("Maps app", a -> {
            Store.prefs(this).edit().putString("maps", Apps.pkg(a.id)).apply();
            build();
            fitTag();
            openSettings();
        }));
        setting(list, "Layout", simple ? "Map, music, all apps and your phone" : "Car, fuel, parking and nearby places", simple ? "Simple" : "Full", () -> {
            Store.prefs(this).edit().putBoolean("simple", !simple).apply();
            build();
            fitTag();
            openSettings();
        });
        if (simple) {
            setting(list, "Order of apps", "Which ones come first on the home screen", Logic.ORDER[appOrder()], () -> {
                Store.prefs(this).edit().putInt("apps by", (appOrder() + 1) % Logic.ORDER.length).apply();
                showStrip();
                openSettings();
            });
            setting(list, "All apps", "Hold one to hide it", "Open", this::openApps);
        }
        int away = Apps.hidden(this).size();
        setting(list, "Hide apps", away == 0 ? "Hold any app to hide it" : "Tap to bring apps back", away == 0 ? "None hidden" : away + " hidden", this::openHidden);
        boolean one = Store.prefs(this).getBoolean("one sound", true);
        if (phoneApp) setting(list, "One sound at a time", !media.allowed ? "Needs notification access, like song names" : "A video or the radio pauses the phone's music", !media.allowed ? "Allow" : one ? "On" : "Off", () -> {
            if (!media.allowed) { allowSongs(); return; }
            Store.prefs(this).edit().putBoolean("one sound", !one).apply();
            sounds();
            openSettings();
        });
        boolean first = Store.prefs(this).getBoolean("home first", true), may = mayStart();
        if (phoneApp) setting(list, "Car Home first", first && !may ? "Needs \u201cDisplay over other apps\u201d for Car Home" : "At startup, Android Auto connects behind it", !first ? "Off" : may ? "On" : "Allow", () -> {
            if (first && !may) {
                if (!go(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.fromParts("package", getPackageName(), null)))) say("This display's settings have no page for this");
                return;
            }
            Store.prefs(this).edit().putBoolean("home first", !first).apply();
            start.end();
            openSettings();
        });
        if (phoneApp) setting(list, "Android Auto", "Song names and directions from the phone", "How to", this::openPhoneHelp);
        setting(list, "Start-up picture", "Your name, and the car with its headlights", Store.prefs(this).getBoolean("start picture", true) ? "On" : "Off", this::openStart);
        setting(list, "Welcome voice", "Plays once when the car starts", new String[] {"Off", "Spoken", "Your recording"}[Welcome.choice(this)], this::openVoice);
        setting(list, "About and privacy", "Version " + version(), "Open", this::openAbout);
        list.setMinimumHeight(px(settingY));
        put(s, scroll, 0, 98, grid.at[Logic.SHEET][2], grid.at[Logic.SHEET][3] - 98);
        if (at > 0) scroll.post(() -> scroll.scrollTo(0, at));
    }

    private void fitTag() { root.setTag((frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight()) + "x" + (frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom())); }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; } }

    private void setting(FrameLayout in, String title, String sub, String value, Runnable tap) {
        int w = grid.at[Logic.SHEET][2], y = settingY;
        FrameLayout b = button(in, title + ", " + value, 0, y, w, 104, tap);
        text(b, title, 32, 18, w - 370, 36, 30, bold, p.ink, Gravity.START);
        text(b, sub, 32, 56, w - 370, 28, 21, medium, p.soft, Gravity.START);
        text(b, value, w - 332, 0, 300, 104, 26, bold, value.equals("On") ? p.soft : p.accent, Gravity.END);
        line(in, 0, y + 104, w, 2);
        settingY += 106;
    }

    private void saveCar(int shape, int colour) {
        Store.prefs(this).edit().putInt("car shape", shape).putInt("car colour", colour).apply();
        build();
        fitTag();
        openCar();
    }

    private void openCar() {
        int w = grid.at[Logic.SHEET][2], h = grid.at[Logic.SHEET][3], shape = Store.prefs(this).getInt("car shape", 0), colour = Store.prefs(this).getInt("car colour", 1), third = w / 3;
        boolean own = shape < 0;
        FrameLayout s = openSheet("Your car");
        for (int i = 0; i < 3; i++) {
            int n = i;
            CarArt art = new CarArt(i, colour, null);
            FrameLayout b = button(s, CarArt.SHAPE[i], i * third, 98, third, 212, () -> saveCar(n, colour));
            float k = grid.scale;
            put(b, new View(this) {
                @Override protected void onDraw(android.graphics.Canvas c) { c.scale(k, k); art.draw(c, 0, 0, 255); }
            }, (third - 236) / 2, 24, 236, 124);
            text(b, CarArt.SHAPE[i], 0, 160, third, 34, 26, bold, n == shape ? p.ink : p.soft, Gravity.CENTER);
            if (n == shape) mark(s, i * third + third / 2 - 40, 302, 80);
        }
        line(s, 0, 310, w, 2);
        int step = (w - 40) / 8;
        for (int i = 0; i < 8; i++) {
            int n = i;
            FrameLayout b = button(s, CarArt.COLOUR[i], 20 + i * step, 312, step, 152, () -> saveCar(Math.max(0, shape), n));
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(CarArt.PAINT[i]);
            g.setStroke(px(2), p.line);
            View dot = new View(this);
            dot.setBackground(g);
            put(b, dot, (step - 60) / 2, 28, 60, 60);
            text(b, CarArt.COLOUR[i], 0, 100, step, 30, 21, bold, !own && n == colour ? p.ink : p.soft, Gravity.CENTER);
            if (!own && n == colour) mark(s, 20 + i * step + step / 2 - 30, 456, 60);
        }
        line(s, 0, 464, w, 2);
        FrameLayout b = button(s, "Use your own picture", 0, 466, w, Math.min(162, h - 466), () -> pick(PICTURE, "image/*"));
        text(b, "Use your own picture", 32, 40, w - 180, 40, 32, bold, p.ink, Gravity.START);
        text(b, own ? "In use now. Tap to change it" : "A picture with a clear background looks best", 32, 84, w - 180, 30, 23, medium, p.soft, Gravity.START);
        icon(b, R.drawable.ic_plus, w - 96, 49, 60, p.accent);
    }

    /** Each theme as a small home screen in its own colours, for the day or the night it is now. */
    private void openThemes() {
        int w = grid.at[Logic.SHEET][2], h = grid.at[Logic.SHEET][3] - 98, third = w / 3, half = h / 2, pw = Math.min(third - 48, Math.round((half - 90) * 1.6f)), ph = Math.round(pw / 1.6f);
        FrameLayout s = openSheet("Theme");
        for (int i = 0; i < Palette.NAME.length; i++) {
            int n = i, y = (half - ph - 58) / 2;
            Palette q = new Palette(i, p.light);
            FrameLayout b = button(s, Palette.NAME[i] + (i == theme() ? ", in use" : ""), i % 3 * third, 98 + i / 3 * half, third, half, () -> {
                Store.prefs(this).edit().putInt("theme", n).apply();
                build();
                fitTag();
                openThemes();
            });
            GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {q.bg, q.bgEnd});
            back.setCornerRadius(px(12));
            back.setStroke(px(2), p.line);
            FrameLayout f = put(b, new FrameLayout(this), (third - pw) / 2, y, pw, ph);
            f.setBackground(back);
            int g = 8, col = (pw - 4 * g) / 3, tall = ph - 2 * g, low = tall / 3;
            tile(f, g, g, col, tall - low - g, q.panel, q.round);
            tile(f, g, g + tall - low, col, low, q.accent, q.round);
            tile(f, 2 * g + col, g, col, tall, q.panel, q.round);
            tile(f, 3 * g + 2 * col, g, col, tall, q.panel, q.round);
            icon(f, R.drawable.ic_maps, 2 * g + col + (col - 40) / 2, g + tall / 2 - 20, 40, q.accent);
            put(f, new View(this), g + col / 5, g + (tall - low - g) / 2 - 5, col * 3 / 5, 10).setBackgroundColor(q.ink);
            put(f, new View(this), 3 * g + 2 * col + col / 5, g + tall / 2 - 5, col * 3 / 5, 10).setBackgroundColor(q.soft);
            text(b, Palette.NAME[i], 0, y + ph + 12, third, 34, 26, bold, i == theme() ? p.ink : p.soft, Gravity.CENTER);
            if (i == theme()) mark(b, third / 2 - 40, y + ph + 50, 80);
        }
    }

    private void tile(ViewGroup in, int x, int y, int w, int h, int colour, int round) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(px(round / 3f));
        put(in, new View(this), x, y, w, h).setBackground(g);
    }

    private void mark(ViewGroup in, int x, int y, int w) {
        View v = new View(this);
        v.setBackgroundColor(p.accent);
        put(in, v, x, y, w, 6);
    }

    private void openStart() {
        FrameLayout s = openSheet("Start-up picture"), list = new FrameLayout(this);
        settingY = 0;
        boolean on = Store.prefs(this).getBoolean("start picture", true);
        String name = Store.prefs(this).getString("name", "");
        setting(list, "Your name", name.isEmpty() ? "It says only \u201cHi\u201d until you add it" : "Stays on this display", name.isEmpty() ? "Add" : name, this::askName);
        setting(list, "Show it", "Five seconds, when the display starts. A tap skips it", on ? "On" : "Off", () -> { Store.prefs(this).edit().putBoolean("start picture", !on).apply(); openStart(); });
        if (on) setting(list, "Try it", "See it now", "Play", () -> { openBy = SystemClock.elapsedRealtime() + 1000; open(); });
        if (on && phoneApp && !mayStart()) setting(list, "Android Auto covers it", "Allow \u201cDisplay over other apps\u201d for Car Home", "Allow", () -> {
            if (!go(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.fromParts("package", getPackageName(), null)))) say("This display's settings have no page for this");
        });
        put(s, list, 0, 98, grid.at[Logic.SHEET][2], grid.at[Logic.SHEET][3] - 98);
    }

    private void askName() {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(20)});
        e.setText(Store.prefs(this).getString("name", ""));
        FrameLayout f = new FrameLayout(this);
        f.setPadding(px(32), px(16), px(32), 0);
        f.addView(e);
        new android.app.AlertDialog.Builder(this, p.light ? android.R.style.Theme_Material_Light_Dialog_Alert : android.R.style.Theme_Material_Dialog_Alert).setTitle("Your name").setView(f)
            .setPositiveButton("Save", (d, i) -> { Store.prefs(this).edit().putString("name", e.getText().toString().trim()).apply(); openStart(); })
            .setNegativeButton("Cancel", null).show();
    }

    private void openVoice() {
        FrameLayout s = openSheet("Welcome voice");
        choice(s, 98, "Off", "No sound when the car starts", R.drawable.ic_muted, () -> voice(Welcome.OFF));
        choice(s, 240, "Spoken by this display", "\u201cWelcome aboard. All systems are ready.\u201d", R.drawable.ic_sound, () -> voice(Welcome.SPOKEN));
        choice(s, 382, "Your own recording", "Choose a short sound file", R.drawable.ic_plus, () -> pick(SOUND, "audio/*"));
    }

    private void voice(int choice) {
        Store.prefs(this).edit().putInt("voice", choice).apply();
        openSettings();
        if (choice != Welcome.OFF && !muted) Welcome.play(getApplicationContext(), () -> say(choice == Welcome.OWN ? "This display can't play that file" : "This display has no voice installed. Use your own recording"));
    }

    private void openAbout() {
        words("About and privacy",
            "No account, no ads, no tracking. Trips, places and settings stay here.",
            "For the weather, your position rounded to about 1 km is sent to Open-Meteo.com.",
            "For road names, your position goes to this display's place service, often Google's.",
            "Work, Home and nearby places open in your maps app, which then knows where you go.",
            "Notification access is used only to see which song is playing.",
            "Weather and air quality data by Open-Meteo.com, licence CC BY 4.0.",
            "Speed comes from GPS. Trust your car's own speedometer.");
    }

    private void words(String title, String... lines) {
        FrameLayout s = openSheet(title);
        int w = grid.at[Logic.SHEET][2];
        TextView t = text(s, TextUtils.join("\n\n", lines), 32, 120, w - 64, grid.at[Logic.SHEET][3] - 150, 25, medium, p.ink, Gravity.START);
        t.setSingleLine(false);
        t.setGravity(Gravity.TOP | Gravity.START);
    }

    // ---- The driver's own picture and sound, copied into this app so the original can be moved ----
    private void pick(int what, String type) {
        try {
            start.end();
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), what);
        } catch (RuntimeException e) {
            say("This display has no app for choosing files");
        }
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri from = data.getData();
        background.execute(() -> {
            boolean ok = what == PICTURE ? copyPicture(from) : copySound(from);
            main.post(() -> {
                if (root == null) build(); // Android closed the app while the file was being chosen.
                if (!ok) say(what == PICTURE ? "Couldn't open that picture" : "Couldn't use that file. Choose a sound under 5 MB");
                else if (what == PICTURE) saveCar(-1, Store.prefs(this).getInt("car colour", 1));
                else voice(Welcome.OWN);
            });
        });
    }

    private boolean copyPicture(android.net.Uri from) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(from)) { BitmapFactory.decodeStream(in, null, o); }
            if (o.outWidth <= 0) return false;
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1400) o.inSampleSize *= 2;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(from)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            float k = Math.min(1, 700f / Math.max(b.getWidth(), b.getHeight()));
            b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            File part = new File(getFilesDir(), "part");
            try (OutputStream out = new FileOutputStream(part)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
            return part.renameTo(CarArt.file(this));
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return false;
        }
    }

    private boolean copySound(android.net.Uri from) {
        File part = new File(getFilesDir(), "part");
        try (InputStream in = getContentResolver().openInputStream(from); OutputStream out = new FileOutputStream(part)) {
            byte[] b = new byte[16384];
            long all = 0;
            for (int n; (n = in.read(b)) > 0; ) {
                all += n;
                if (all > 5_000_000) return false;
                out.write(b, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return part.renameTo(Welcome.file(this));
    }

    // ---- All apps ----
    private void openApps() {
        showHidden = false;
        FrameLayout s = openSheet("All apps");
        int w = grid.at[Logic.SHEET][2];
        toggle(s, w - 550, () -> showHidden ? "Hide extras" : "Show hidden", () -> { showHidden = !showHidden; loadApps(s); });
        toggle(s, w - 326, () -> "Settings", this::openSettings);
        loadApps(s);
    }

    private void toggle(ViewGroup in, int x, java.util.function.Supplier<String> label, Runnable tap) {
        TextView[] t = new TextView[1];
        FrameLayout b = button(in, label.get(), x, 0, 224, 96, () -> { tap.run(); t[0].setText(label.get()); });
        t[0] = text(b, label.get(), 0, 0, 224, 96, 22, bold, p.accent, Gravity.CENTER);
    }

    /** Asked for each time, so new installs appear by themselves. Hold an app to hide it or bring it back. */
    private void loadApps(FrameLayout s) {
        load(s, showHidden, a -> { closeSheet(); open(a); }, a -> {
            hide(a);
            loadApps(s);
        });
    }

    /** Hides an app, or brings it back. */
    private void hide(Apps.App a) {
        Set<String> hidden = Apps.hidden(this);
        boolean hide = hidden.add(a.id);
        if (!hide) hidden.remove(a.id);
        Store.prefs(this).edit().putStringSet("hidden", hidden).apply();
        say(a.name + (hide ? " hidden. Settings, Hide apps brings it back" : " is back"));
        stay = hide;
        if (simple) loadStrip();
    }

    /** The hidden apps. A tap brings one back. */
    private void openHidden() { loadHidden(openSheet("Hidden apps")); }

    private void loadHidden(FrameLayout s) {
        background.execute(() -> {
            // An app that was removed from the display can't come back, so it is no longer counted either.
            List<Apps.App> list = Apps.list(getApplicationContext(), true);
            list.removeIf(a -> !a.hidden);
            Set<String> left = new java.util.HashSet<>();
            for (Apps.App a : list) left.add(a.id);
            main.post(() -> {
                if (sheet != s) return;
                Store.prefs(this).edit().putStringSet("hidden", left).apply();
                showApps(s, list, a -> { hide(a); loadHidden(s); }, null);
                if (list.isEmpty()) text(s, "No hidden apps. Hold any app to hide it.", 32, 140, grid.at[Logic.SHEET][2] - 64, 40, 28, medium, p.soft, Gravity.CENTER);
            });
        });
    }

    private void openPicker(String title, java.util.function.Consumer<Apps.App> chosen) { load(openSheet(title), true, chosen, null); }

    private void load(FrameLayout s, boolean all, java.util.function.Consumer<Apps.App> tap, java.util.function.Consumer<Apps.App> hold) {
        background.execute(() -> {
            List<Apps.App> list = Apps.list(getApplicationContext(), all);
            main.post(() -> { if (sheet == s) showApps(s, list, tap, hold); });
        });
    }

    private void showApps(FrameLayout s, List<Apps.App> list, java.util.function.Consumer<Apps.App> tap, java.util.function.Consumer<Apps.App> hold) {
        View old = s.findViewWithTag("list");
        if (old != null) s.removeView(old);
        int w = grid.at[Logic.SHEET][2], columns = w / 170, cw = w / columns;
        GridView g = new GridView(this);
        g.setTag("list");
        g.setNumColumns(columns);
        g.setSelector(new ColorDrawable(Color.TRANSPARENT));
        g.setPadding(0, px(6), 0, px(28));
        g.setClipToPadding(false);
        g.setVerticalFadingEdgeEnabled(true);
        g.setFadingEdgeLength(px(56));
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return list.size(); }
            @Override public Object getItem(int n) { return list.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View v, ViewGroup parent) {
                Apps.App a = list.get(n);
                FrameLayout cell = new FrameLayout(HomeActivity.this);
                cell.setLayoutParams(new GridView.LayoutParams(px(cw), px(152)));
                FrameLayout b = button(cell, a.name, 0, 0, cw, 152, () -> tap.accept(a));
                if (hold != null) b.setOnLongClickListener(x -> { hold.accept(a); return true; });
                picture(icon(b, R.drawable.ic_apps, (cw - 64) / 2, 25, 64, p.accent), a);
                text(b, a.name, 6, 103, cw - 12, 28, 23, bold, a.hidden && hold != null ? p.soft : p.ink, Gravity.CENTER);
                if (a.hidden && hold != null) b.setAlpha(.5f);
                return cell;
            }
        });
        put(s, g, 0, 98, w, grid.at[Logic.SHEET][3] - 98);
    }
}
