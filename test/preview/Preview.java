package app.carhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;

/** Draws the real home screen code at any screen size: Preview <folder>. Fails when a word does not fit. */
public class Preview {
    static File out;
    static boolean bad;

    static void base() {
        Context.P.m.clear();
        Context.P.m.put("set up", true);
        int hour = java.time.LocalTime.now().getHour();
        Context.P.m.put("day", hour >= 7 && hour < 18);
        Context.P.m.put("light", false);
        Logic.units = Logic.METRIC;
        Fuel.here = true;
        Phone.here = false;
        Phone.mode = Logic.Link.OFF;
        Phone.T = null;
        Phone.shares = false;
        Media.car = Media.named = Media.carplay = Apps.carplay = false;
        android.location.Location.fix = null;
        android.location.LocationManager.on = android.location.Geocoder.here = true;
        Fuel.m = new HashMap<>();
        long now = System.currentTimeMillis();
        Object[] f = {"currency", "$", "as_of", now, "litres_left", 24.5, "litres_known", 1, "kmpl", 15.8, "month_fuel", 1280.0, "last_fill", now - 3 * 86400000L, "service_km_left", 2400.0,
            "service_title", "Engine oil", "service_status", "OK", "doc_title", "Insurance", "doc_status", "DUE_SOON", "doc_days_left", 12};
        for (int i = 0; i < f.length; i += 2) Fuel.m.put((String) f[i], f[i + 1]);
        Media.on = true;
        DriveService.trip = new Logic.Trip();
        DriveService.log = new Logic.DriveLog();
        DriveService.kmh = 0;
        DriveService.speeding = new Logic.Speeding();
        Welcome.first = false;
        Context.P.m.put("hello film", false);
        weather(21, 0, 5000, 62, false);
    }

    static void weather(double temp, int code, double see, int aqi, boolean india) {
        Weather w = new Weather();
        w.at = System.currentTimeMillis();
        w.temp = temp; w.aqi = aqi; w.india = india;
        w.sky = Logic.sky(temp, code, see, 10, true, new double[] {0, 0, 0, 0, 0}, new int[] {0, 0, 0, 0, 0});
        w.hours = new String[][] {{Logic.hour(9), "sun", Logic.deg(22), "Clear"}, {Logic.hour(10), "cloud", Logic.deg(23), "Some cloud"}, {Logic.hour(11), "rain", Logic.deg(22), "Rain 60%"}, {Logic.hour(12), "storm", Logic.deg(20), "Rain 100%"}, {Logic.hour(13), "fog", Logic.deg(19), "Fog"}, {Logic.hour(14), "moon", Logic.deg(18), "Clear"}};
        Weather.W = w;
    }

    static void phone(int mode, Logic.Turn t) { Phone.here = true; Phone.mode = mode; Phone.T = t; }

    /** The position is known, without a change of the colours. */
    static void fix() {
        android.location.Location.fix = new android.location.Location();
        Context.P.m.put("day", Logic.isDay(System.currentTimeMillis(), 17.4483f, 78.3915f));
    }

    static void drive(double kmh, double km) {
        for (int i = 0; i < 1500; i++) DriveService.trip.update(i * 1000L, kmh, km / 1500);
        DriveService.kmh = kmh;
    }

    static View find(View v, String name) {
        if (v.desc != null && v.click != null && v.desc.startsWith(name)) return v;
        if (v instanceof ViewGroup) for (View c : ((ViewGroup) v).ch) { View f = find(c, name); if (f != null) return f; }
        return null;
    }

    static void turn(android.app.Activity a, int w, int h) throws Exception {
        for (int i = 0; i < 4; i++) {
            a.content.layout(0, 0, w, h);
            Thread.sleep(25);
            for (Runnable r; (r = Handler.Q.poll()) != null; ) r.run();
        }
        a.content.layout(0, 0, w, h);
    }

    static void shot(String name, int w, int h, String... taps) throws Exception {
        TextView.CUT.clear();
        HomeActivity a = new HomeActivity();
        a.onCreate(null);
        turn(a, w, h);
        a.onResume();
        turn(a, w, h);
        for (String t : taps) {
            View v = find(a.content, t);
            if (v == null) throw new IllegalStateException(name + ": no button " + t);
            v.click.onClick(v);
            turn(a, w, h);
        }
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        a.content.paint(new Canvas(i.createGraphics()));
        javax.imageio.ImageIO.write(i, "png", new File(out, name + ".png"));
        if (!TextView.CUT.isEmpty()) { bad = true; System.out.println(name + " does not fit: " + TextView.CUT); }
        a.onPause();
    }

    /** One moment of the welcome film, played by the app's own player. */
    static void film(String name, int w, int h, long at) throws Exception {
        Welcome.first = true;
        Context.P.m.put("hello film", true);
        HomeActivity a = new HomeActivity();
        a.onCreate(null);
        android.os.SystemClock.on = 0;
        turn(a, w, h);
        Film f = film(a.content);
        for (int i = 0; i < 200 && !f.ready(); i++) turn(a, w, h);
        android.os.SystemClock.on = at;
        Thread.sleep(150);
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        a.content.paint(new Canvas(i.createGraphics()));
        javax.imageio.ImageIO.write(i, "png", new File(out, name + ".png"));
        f.stop();
    }

    static Film film(View v) {
        if (v instanceof Film) return (Film) v;
        if (v instanceof ViewGroup) for (View c : ((ViewGroup) v).ch) { Film f = film(c); if (f != null) return f; }
        return null;
    }

    /** Preview <folder> <part> <parts>: a part of the sizes, so several can run at once. */
    public static void main(String[] s) {
        try { all(s); } catch (Throwable e) { e.printStackTrace(); System.exit(2); }
    }

    static void all(String[] s) throws Exception {
        out = new File(s[0]);
        out.mkdirs();
        int[][] sizes = {{800, 432}, {1024, 552}, {1024, 600}, {1280, 660}, {1280, 752}, {1920, 660}, {1920, 1020}, {2000, 1140}, {1280, 432}, {2560, 1380}, {768, 964}, {1080, 1860}, {1200, 1870}, {600, 976}, {960, 960}};
        int part = Integer.parseInt(s[1]), parts = Integer.parseInt(s[2]);
        for (int k = part; k < sizes.length; k += parts) {
            int[] z = sizes[k];
            String n = z[0] + "x" + z[1];
            base(); shot(n + "-home", z[0], z[1]);
            for (String sheet : new String[] {"All apps", "Air quality", "Choose your car", "Work"}) { base(); shot(n + "-" + sheet.toLowerCase().replace(' ', '-'), z[0], z[1], sheet); }
            base(); Fuel.here = false; drive(94, 38.4); Context.P.m.put("limit", 90); Logic.units = Logic.METRIC; shot(n + "-driving", z[0], z[1]);
            base(); Context.P.m.remove("set up"); Media.on = false; Context.P.m.put("nogps", true); Weather.W = null; shot(n + "-first-start", z[0], z[1]);
            base(); phone(Logic.Link.OFF, null); shot(n + "-simple", z[0], z[1]);
            base(); phone(Logic.Link.ON, null); Media.car = true; shot(n + "-simple-new", z[0], z[1]);
            base(); phone(Logic.Link.ON, null); Media.car = true; shot(n + "-song-help", z[0], z[1], "Open the music app");
            base(); phone(Logic.Link.ON, Logic.Turn.of(1240, 13, 0, 2, "Mahatma Gandhi Road", 118300, "12:42 PM")); Media.car = Media.named = Phone.shares = true; drive(152, 107.9); Context.P.m.put("limit", 90); shot(n + "-simple-route", z[0], z[1]);
            base(); phone(Logic.Link.FAILED, null); Context.P.m.put("light", true); shot(n + "-simple-light", z[0], z[1], "Settings");
            base(); Context.P.m.put("simple", true); shot(n + "-simple-no-app", z[0], z[1]);
            base(); phone(Logic.Link.ON, null); fix(); Media.car = Media.named = Phone.shares = true; shot(n + "-simple-place", z[0], z[1]);
            base(); phone(Logic.Link.CONNECTING, null); Apps.carplay = Media.carplay = true; android.location.LocationManager.on = false; shot(n + "-simple-carplay", z[0], z[1], "Settings", "Order of apps, Most used", "Order of apps, Recent", "Close");
            base(); phone(Logic.Link.ON, null); fix(); android.location.Geocoder.here = false; shot(n + "-simple-no-names", z[0], z[1], "Mute");
            base(); phone(Logic.Link.OFF, null); Context.P.m.put("simple", false); shot(n + "-phone", z[0], z[1]);
            base(); Context.P.m.put("simple", false); phone(Logic.Link.ON, Logic.Turn.of(1240, 13, 0, 2, "Mahatma Gandhi Road", 118300, "12:42 PM")); drive(52, 7.9); shot(n + "-phone-route", z[0], z[1], "Mute");
            base(); phone(Logic.Link.FAILED, null); shot(n + "-phone-help", z[0], z[1], "Settings", "Android Auto, How to");
            base(); tooFast(); shot(n + "-too-fast", z[0], z[1]);
            base(); phone(Logic.Link.ON, null); tooFast(); shot(n + "-simple-too-fast", z[0], z[1]);
            base(); Welcome.first = true; shot(n + "-hello", z[0], z[1]);
            base(); Welcome.first = true; Context.P.m.put("name", "Maximiliana Longname"); shot(n + "-hello-name", z[0], z[1]);
            base(); film(n + "-film-1", z[0], z[1], 1500);
            base(); Context.P.m.put("name", "Maximiliana Longname"); film(n + "-film-2", z[0], z[1], 3000);
            base(); Context.P.m.put("name", "Asha"); film(n + "-film-3", z[0], z[1], 4200);
            base(); film(n + "-film-4", z[0], z[1], 4250); base(); film(n + "-film-5", z[0], z[1], 5300);
            base(); film(n + "-film-6", z[0], z[1], 6300);
            base(); film(n + "-film-7", z[0], z[1], 6900); base(); film(n + "-film-8", z[0], z[1], 7600);
            base(); Context.P.m.put("limit", 90); Context.P.m.remove("hello film"); shot(n + "-hello-settings", z[0], z[1], "All apps", "Settings", "Welcome animation, On");
            base(); shot(n + "-theme", z[0], z[1], "All apps", "Settings", "Theme, Classic", "Sunset");
            base(); shot(n + "-about", z[0], z[1], "All apps", "Settings", "About and privacy, Open");
            base(); shot(n + "-voice", z[0], z[1], "All apps", "Settings", "Welcome voice, Off");
        }
        for (int t = part; t < Palette.NAME.length; t += parts) for (boolean day : new boolean[] {false, true}) {
            String n = Palette.NAME[t].toLowerCase() + (day ? "-day" : "-night");
            theme(t, day); phone(Logic.Link.ON, null); fix(); Media.car = Media.named = Phone.shares = true; shot(n, 1280, 660);
            theme(t, day); phone(Logic.Link.OFF, null); weather(-3, 73, 5000, 250, false); shot(n + "-muted", 768, 964, "Mute");
            theme(t, day); phone(Logic.Link.OFF, null); shot(n + "-settings", 1024, 600, "Settings");
            theme(t, day); phone(Logic.Link.OFF, null); shot(n + "-themes", 1280, 660, "Settings", "Theme, ");
            theme(t, day); shot(n + "-full", 1280, 660);
            theme(t, day); phone(Logic.Link.ON, null); tooFast(); shot(n + "-too-fast", 1280, 660);
            theme(t, day); Welcome.first = true; Context.P.m.put("name", "Asha"); shot(n + "-hello", 1280, 660);
            theme(t, day); drive(152, 38.4); Context.P.m.put("limit", 90); shot(n + "-full-driving", 1280, 660, "Mute");
        }
        if (part == 0) looks();
        System.exit(bad ? 1 : 0);
    }

    /** Over the limit for a few seconds. */
    static void tooFast() {
        drive(152, 38.4);
        Context.P.m.put("limit", 90);
        for (int i = 0; i < 4; i++) DriveService.speeding.update(android.os.SystemClock.elapsedRealtime() - 5000 + i * 1000, 94.4, 90, 2);
    }

    static void theme(int t, boolean day) { base(); Context.P.m.put("theme", t); Context.P.m.put("light", day); }

    /** Turning the display while the app runs must give the same picture as starting it that way. */
    static void turned() throws Exception {
        base();
        HomeActivity a = new HomeActivity();
        a.onCreate(null);
        turn(a, 1280, 660);
        a.onResume();
        for (int[] z : new int[][] {{768, 964}, {1024, 552}, {1280, 660}}) {
            turn(a, z[0], z[1]);
            Logic.Grid g = new Logic.Grid(z[0], z[1]);
            View mute = find(a.content, "Mute");
            if (mute == null || Math.abs(mute.w - g.at[Logic.MUTE][2] * g.scale) > 2) { bad = true; System.out.println("Not laid out again at " + z[0] + "x" + z[1]); }
        }
    }

    static void looks() throws Exception {
        turned();
        base(); Context.P.m.put("light", true); Context.P.m.put("car colour", 5); shot("light", 1280, 660);
        base(); drive(46, 12.3); shot("driving", 1280, 660);
        base(); Fuel.here = false; Context.P.m.put("light", true); Context.P.m.put("car shape", 1); Context.P.m.put("car colour", 4); shot("no-fuel-log", 1280, 660);
        base(); Context.P.m.put("units", Logic.US); Fuel.m.put("litres_left", 3.0); weather(-3, 73, 5000, 250, false); Context.P.m.put("car shape", 2); shot("miles-low-snow", 1280, 660);
        base(); weather(9, 45, 150, 350, true); Fuel.m.put("currency", "₹"); Fuel.m.put("month_fuel", 123456.0); shot("india-fog", 1280, 660);
        base(); weather(9, 0, 5000, 90, true); shot("india-satisfactory", 1280, 660);
    }
}
