package app.carhome.launcher;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public class LogicTest {
    static double[] h(double v) { double[] a = new double[24]; Arrays.fill(a, v); return a; }
    static final double[] DRY = {0, 0, 0, 0, 0};
    static final int[] CALM = {0, 0, 0, 0, 0};
    static Logic.Sky sky(double t, int c, double vis, double gust, double[] r, int[] k) { return Logic.sky(t, c, vis, gust, true, r, k); }

    @Test public void aqiMatchesIndianBands() {
        assertEquals(50, Logic.aqi(h(30), h(20)));
        assertEquals(100, Logic.aqi(h(60), h(20)));
        assertEquals(300, Logic.aqi(h(120), h(20)));
        assertEquals(200, Logic.aqi(h(10), h(250)));
        assertEquals(412, Logic.aqi(h(266), h(289)), 1);   // Delhi, 24 December 2026
        assertEquals(500, Logic.aqi(h(900), h(900)));
        assertEquals("severe", Logic.AQI_WORD[Logic.band(412, Logic.AQI_TOP)]);
        assertEquals("satisfactory", Logic.AQI_WORD[Logic.band(100, Logic.AQI_TOP)]);
        assertEquals("moderate", Logic.AQI_WORD[Logic.band(101, Logic.AQI_TOP)]);
    }
    @Test public void aqiNeedsEnoughHours() {
        double[] few = h(Double.NaN); for (int i = 0; i < 15; i++) few[i] = 100;
        assertEquals(0, Logic.aqi(few, h(Double.NaN)));
        few[15] = 100; assertTrue(Logic.aqi(few, h(Double.NaN)) > 0);
        assertEquals(50, Logic.aqi(h(Double.NaN), h(50)));
    }
    @Test public void calmWeatherHasNoAlert() {
        Logic.Sky s = sky(24, 0, 5000, 16, DRY, CALM);
        assertNull(s.alert); assertEquals("Clear", s.text); assertEquals("sun", s.icon);
        assertEquals("moon", Logic.sky(12, 0, 5000, 5, false, DRY, CALM).icon);
        assertNull(sky(41.9, 0, 5000, 49, DRY, CALM).alert);
        assertNull(sky(20, 45, 900, 5, DRY, CALM).alert);
        assertNull("unknown visibility is not fog", sky(20, 0, Double.NaN, 5, DRY, CALM).alert);
        assertNull("light rain already falling is no news", sky(20, 61, 5000, 5, new double[] {0.5, 0.5, 0.5, 0, 0}, CALM).alert);
    }
    @Test public void alerts() {
        Logic.Sky f = sky(9, 45, 150, 5, DRY, CALM);
        assertEquals("Dense fog", f.alert); assertEquals("See 150 m, 9°", f.text);
        assertEquals("Fog", sky(9, 45, 200, 5, DRY, CALM).alert);
        assertEquals("Fog", sky(9, 45, 499, 5, DRY, CALM).alert);
        Logic.Sky r = sky(24, 3, 5000, 5, new double[] {0, 0, 0, 0.4, 1}, CALM);
        assertEquals("Rain soon", r.alert); assertEquals("In 30 min, 24°", r.text);
        assertEquals("Heavy rain", sky(24, 65, 5000, 5, new double[] {3, 3, 3, 3, 3}, CALM).alert);
        assertEquals("Storm soon", sky(27, 3, 5000, 5, new double[] {0, 0, 1, 1, 1}, new int[] {3, 3, 95, 95, 95}).alert);
        assertEquals("Storm now", sky(27, 96, 5000, 90, DRY, CALM).alert);
        assertEquals("Strong wind", sky(45, 0, 5000, 50, DRY, CALM).alert);
        assertEquals("Very hot", sky(42, 0, 5000, 10, DRY, CALM).alert);
        assertEquals("fog comes first", "Dense fog", sky(9, 95, 100, 90, new double[] {5, 5, 5, 5, 5}, CALM).alert);
    }
    static long ist(int y, int mo, int d, int h, int mi) { return java.time.ZonedDateTime.of(y, mo, d, h, mi, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }
    @Test public void sunriseAndSunsetInDelhi() { // 24 Dec: about 7:11 and 17:30. 21 June: about 5:24 and 19:22.
        assertFalse(Logic.isDay(ist(2026, 12, 24, 7, 3), 28.6, 77.2)); assertTrue(Logic.isDay(ist(2026, 12, 24, 7, 19), 28.6, 77.2));
        assertTrue(Logic.isDay(ist(2026, 12, 24, 17, 22), 28.6, 77.2)); assertFalse(Logic.isDay(ist(2026, 12, 24, 17, 38), 28.6, 77.2));
        assertFalse(Logic.isDay(ist(2026, 6, 21, 5, 16), 28.6, 77.2)); assertTrue(Logic.isDay(ist(2026, 6, 21, 5, 32), 28.6, 77.2));
        assertTrue(Logic.isDay(ist(2026, 6, 21, 19, 14), 28.6, 77.2)); assertFalse(Logic.isDay(ist(2026, 6, 21, 19, 30), 28.6, 77.2));
    }
    @Test public void kilometresSinceARefuel() {
        Logic.DriveLog l = new Logic.DriveLog();
        assertEquals(0, l.since(0), 0);
        for (int i = 1; i <= 1000; i++) l.add(i * 1000L, 0.05);           // 50 km
        assertEquals(50, l.since(0), 1e-6);
        assertEquals(25, l.since(500_000), 2.1);
        assertEquals(0, l.since(2_000_000), 2.1);
        Logic.DriveLog back = Logic.DriveLog.parse(l.save());
        assertEquals(l.total, back.total, 0.001); assertEquals(l.since(500_000), back.since(500_000), 0.002);
        back.forgetBefore(500_000);
        assertTrue(back.size() < l.size()); assertEquals(l.since(500_000), back.since(500_000), 0.002);
    }
    @Test public void driveLogSurvivesBadData() {
        assertEquals(0, Logic.DriveLog.parse("").total, 0);
        assertEquals(12.5, Logic.DriveLog.parse("12.5;1000:x").total, 0);
        Logic.DriveLog l = new Logic.DriveLog(); l.add(5_000_000, 3); l.add(1_000, 3);   // clock jumped back
        assertEquals(6, l.total, 0); assertEquals(6, l.since(0), 0);
    }
    @Test public void tripStartsStopsAndSurvivesAJam() {
        Logic.Trip t = new Logic.Trip(); long n = 0;
        assertFalse("one odd reading is not driving", t.update(n += 1000, 30, 0)); assertFalse(t.update(n += 1000, 0, 0));
        t.update(n += 1000, 20, 0.005); assertTrue(t.update(n += 1000, 20, 0.005)); assertEquals(Logic.Trip.DRIVE, t.mode);
        for (int i = 0; i < 600; i++) t.update(n += 1000, 36, 0.01);
        assertEquals(6, t.km, 0.02); assertEquals(10, t.minutes());
        for (int i = 0; i < 59; i++) t.update(n += 1000, 0, 0);
        assertEquals("a short stop is still driving", Logic.Trip.DRIVE, t.mode);
        t.update(n += 1000, 0, 0); t.update(n += 1000, 0, 0); assertEquals(Logic.Trip.PARKED, t.mode); assertEquals(10, t.minutes());
        for (int i = 0; i < 300; i++) t.update(n += 1000, 0, 0);
        t.update(n += 1000, 20, 0); t.update(n += 1000, 20, 0); assertEquals("five minutes in a jam: same trip", 6, t.km, 0.02);
        for (int i = 0; i < 700; i++) t.update(n += 1000, 0, 0);
        t.update(n += 1000, 20, 0); t.update(n += 1000, 20, 0); assertEquals("after a long stop: new trip", 0, t.km, 0.001);
        for (int i = 0; i < 100; i++) t.update(n += 1000, -1, 0);
        assertEquals("no signal in an underpass", Logic.Trip.DRIVE, t.mode);
    }
    @Test public void distanceIgnoresDriftAndJumps() {
        assertEquals(0.01, Logic.kmBetween(1, 9, true, 10, 5), 1e-9);
        assertEquals(0, Logic.kmBetween(1, 3, true, 0.5, 5), 0);
        assertEquals(0.6, Logic.kmBetween(60, 600, true, 10, 10), 1e-9);
        assertEquals("a jump", 0, Logic.kmBetween(10, 5000, false, 0, 10), 0);
        assertEquals(0, Logic.kmBetween(-1, 100, true, 10, 5), 0);
    }
    @Test public void meter() {
        for (int r = 0; r < 5; r++) { assertEquals(0, Logic.lit(0, r)); assertEquals(84, Logic.lit(1, r)); assertEquals(84, Logic.lit(1.4, r)); assertTrue(Logic.lit(0.01, r) >= 1); }
        assertTrue(Logic.lit(0.5, 0) > Logic.lit(0.5, 4));
    }
    @Test public void welcomeVoice() {
        long now = 1_800_000_000_000L;
        assertTrue(Logic.welcome(now, 0)); assertFalse(Logic.welcome(now, now - 9 * 60000)); assertTrue(Logic.welcome(now, now - 10 * 60000)); assertTrue(Logic.welcome(1_640_000_000_000L, now));
    }
    @Test public void words() {
        assertEquals("1:05", Logic.timer(65_000)); assertEquals("1:01:05", Logic.timer(3_665_000)); assertEquals("0:00", Logic.timer(-5));
        assertEquals("Expires in 12 days", Logic.expiry(12)); assertEquals("Expired 1 day ago", Logic.expiry(-1)); assertEquals("Expires today", Logic.expiry(0));
        assertEquals("₹1,02,940", Logic.money("₹", 102940)); assertEquals("₹2,940", Logic.money("₹", 2940.4)); assertEquals("₹0", Logic.money("₹", 0)); assertEquals("₹999", Logic.money("₹", 999)); assertEquals("₹1,23,45,678", Logic.money("₹", 12345678));
        assertEquals("yesterday", Logic.ago(86400000L * 5 + 1, 86400000L * 5 - 1)); assertEquals("6 days ago", Logic.ago(86400000L * 9, 86400000L * 3)); assertEquals("", Logic.ago(0, 86400000L * 3));
    }
    @Test public void usAirQuality() {
        assertEquals("good", Logic.US_WORD[Logic.band(50, Logic.US_TOP)]); assertEquals("moderate", Logic.US_WORD[Logic.band(51, Logic.US_TOP)]);
        assertEquals("unhealthy", Logic.US_WORD[Logic.band(151, Logic.US_TOP)]); assertEquals("hazardous", Logic.US_WORD[Logic.band(900, Logic.US_TOP)]);
        assertEquals(Logic.US_TOP.length, Logic.US_WORD.length);
    }
    @Test public void winterAlerts() {
        assertEquals("Snow", sky(-2, 73, 5000, 5, DRY, CALM).alert); assertEquals("snow", Logic.icon(73, true));
        assertEquals("Icy rain", sky(0, 66, 5000, 5, DRY, CALM).alert);
        assertEquals("Icy roads", sky(1, 61, 5000, 5, new double[] {0.5, 0, 0, 0, 0}, CALM).alert);
        assertEquals("Snow soon", sky(-1, 3, 5000, 5, new double[] {0, 0, 1, 1, 1}, CALM).alert);
    }
    @Test public void units() {
        try {
            assertEquals(Logic.US, Logic.unitsFor("US")); assertEquals(Logic.UK, Logic.unitsFor("GB")); assertEquals(Logic.METRIC, Logic.unitsFor("IN"));
            Logic.units = Logic.US;
            assertEquals(62.1, Logic.dist(100), .05); assertEquals("70\u00b0", Logic.deg(21)); assertEquals(35.3, Logic.economy(15), .05); assertEquals(1, Logic.volume(3.785411784), 1e-9);
            assertTrue("no signal stays below zero", Logic.dist(-1) < 0);
            Logic.units = Logic.UK;
            assertEquals("21\u00b0", Logic.deg(21)); assertEquals(42.4, Logic.economy(15), .05);
        } finally { Logic.units = Logic.METRIC; }
        assertEquals("$1,234,567", Logic.money("$", 1234567)); assertEquals("\u20b912,34,567", Logic.money("\u20b9", 1234567)); assertEquals("$950", Logic.money("$", 950));
    }
    @Test public void phoneLink() {
        Logic.Link l = new Logic.Link();
        assertEquals("Connect phone", l.label());
        l.said("connecting", 1000); assertEquals("Connecting", l.label());
        l.answered(false, 2000); assertEquals("still connecting", Logic.Link.CONNECTING, l.mode);
        l.said("connected", 3000); l.said("projecting", 4000); assertEquals("Android Auto", l.label());
        l.said("something new", 5000); l.said(null, 5000); assertEquals(Logic.Link.ON, l.mode);
        l.answered(false, 6000); assertEquals("closed without a word", Logic.Link.OFF, l.mode);
        l.answered(true, 7000); assertEquals(Logic.Link.ON, l.mode);
        l.said("disconnected", 8000); assertEquals(Logic.Link.OFF, l.mode);
        l.said("failed", 9000); assertEquals("Try again", l.label());
        l.answered(false, 9500); assertEquals("asking does not hide a failure", Logic.Link.FAILED, l.mode);
    }
    @Test public void connectingDoesNotLastForever() {
        Logic.Link l = new Logic.Link();
        l.said("connecting", 0); l.check(60000); assertEquals(Logic.Link.CONNECTING, l.mode);
        l.said("connecting", 60000); l.check(120000); assertEquals("a new try counts from its own start", Logic.Link.CONNECTING, l.mode);
        l.check(150001); assertEquals(Logic.Link.OFF, l.mode);
        l.said("projecting", 0); l.check(9_000_000); assertEquals("a long drive stays connected", Logic.Link.ON, l.mode);
    }
    @Test public void whenAndroidAutoRuns() {
        Logic.Link l = new Logic.Link();
        l.said("connecting", 1000); l.said("connected", 2000); assertEquals("not yet", -1, l.running);
        l.answered(true, "HandshakeComplete", 2500); assertEquals("nor now", -1, l.running);
        l.said("projecting", 3000); l.said("projecting", 9000); l.said("connected", 9500); l.answered(true, "TransportStarted", 9900); assertEquals("since the first word", 3000, l.running);
        l.said("disconnected", 10000); assertEquals(-1, l.running);
        l.answered(true, "TransportStarted", 11000); assertEquals("heard by asking", 11000, l.running);
        l.answered(false, "Disconnected", 12000); assertEquals(-1, l.running);
        l.answered(true, null, 13000); assertEquals("a version that doesn't say", 18000, l.running);
        l.said("projecting", 14000); assertEquals("until it does", 14000, l.running);
        l.said("failed", 15000); assertEquals(-1, l.running); assertEquals(Logic.Link.FAILED, l.mode);
    }
    /** Asks twice a second from one moment to the other; how often it said to come back. */
    static int returns(Logic.Start s, long from, long to, boolean visible, long running) { int n = 0; for (long t = from; t < to; t += 500) if (s.back(t, visible, running)) n++; return n; }
    @Test public void homeFirstAtStart() {
        Logic.Start s = new Logic.Start();
        assertEquals("not asked to", 0, returns(s, 0, 9000, false, 1000));
        s.begin(10000);
        assertEquals("something else in front, such as a camera", 0, returns(s, 10000, 60000, false, -1));
        assertFalse("a moment for Android Auto", s.back(61000, false, 60500)); assertTrue(s.back(61700, false, 60500));
        assertEquals("not at once again", 0, returns(s, 61800, 64000, false, 60500));
        assertFalse(s.back(64000, true, 60500)); assertFalse(s.refused);
        assertEquals("up again: back again", 1, returns(s, 64500, 65500, false, 60500));
        returns(s, 65500, 77000, true, 60500); assertFalse("done", s.on(77000)); assertEquals("then the driver decides", 0, returns(s, 77000, 90000, false, 60500));
    }
    @Test public void homeFirstGivesUp() {
        Logic.Start s = new Logic.Start();
        s.begin(0); assertEquals("refused by Android", 2, returns(s, 0, 60000, false, 5000)); assertTrue(s.refused); assertFalse(s.on(60000));
        s.begin(100000); assertEquals("connected since before", 0, returns(s, 100000, 160000, false, 5000));
        assertTrue(s.back(161000, false, 150000)); s.back(161500, true, 150000); assertFalse("allowed by now", s.refused);
        s.end(); assertFalse("something was opened", s.back(170000, false, 150000));
        s.begin(200000); assertFalse("much later", s.back(390000, false, 385000));
        s.begin(400000); int n = 0; for (long t = 401000; t < 500000; t += 500) if (s.back(t, t % 1000 == 0, 401000)) n++;
        assertTrue("no endless fight: " + n, n <= 4);
    }
    /** A phone that tells each second how far its song is, or never, and another app. What was done is written down with its time. */
    static final class Room {
        final Logic.OneSound one = new Logic.OneSound();
        long t = 100000, moved = -1;
        boolean phone = true, app, tells = true, says = true, deaf, home;
        String did = "";
        Room run(int ms) {
            for (long end = t + ms; t < end; t += 500) {
                if (phone && tells && t % 1000 == 0) moved = t;
                int d = one.step(t, app, tells ? moved : -1, 1000, says && phone, phone, home);
                if (d == 0) continue;
                did += d;
                if ((d == 1 || d == 4) && !deaf) phone = !phone; else if (d == 2) phone = false; else if (d == 3) app = false;
                deaf = false;
            }
            return this;
        }
    }
    @Test public void aVideoPausesThePhone() {
        for (int kind = 0; kind < 3; kind++) {
            Room r = new Room(); r.tells = kind == 0; r.says = kind < 2;
            String key = kind < 2 ? "1" : "2";
            r.run(20000); assertEquals("", r.did);
            r.app = true; r.run(kind == 0 ? 3000 : 4000); assertEquals("kind " + kind, key, r.did); assertFalse(r.phone);
            r.run(60000); r.app = false; r.run(20000); assertEquals("stays paused, " + kind, key, r.did);
            r.app = true; r.run(20000); assertEquals("nothing to pause, " + kind, key, r.did); assertFalse(r.phone);
            r.phone = true; r.run(20000);
            if (kind < 2) { assertEquals("the phone began last", key + "3", r.did); assertTrue(r.phone); }
        }
    }
    @Test public void aVideoThatStutters() {
        Room r = new Room(); r.run(20000);
        r.app = true; r.run(500); r.app = false; r.run(1000); r.app = true; r.run(4000); assertEquals("1", r.did); assertFalse(r.phone);
    }
    @Test public void untilTheVideoAppIsLeft() {
        for (int kind = 0; kind < 3; kind++) for (int lag = 500; lag <= 6000; lag += 500) {
            String key = kind < 2 ? "1" : "2", at = "kind " + kind + ", " + lag + " ms: ";
            Room r = new Room(); r.tells = kind == 0; r.says = kind < 2; r.run(20000);
            r.app = true; r.run(40000); assertEquals(at, key, r.did);
            r.app = false; r.run(lag); r.phone = true; r.run(5000); assertEquals(at + "it starts by itself", key + key, r.did); assertFalse(r.phone);
            r.run(60000); r.app = true; r.run(30000); r.app = false; r.run(30000); assertFalse(at + "another video", r.phone); assertEquals(key + key, r.did);
            r.home = true; r.run(5000); assertEquals(at + "then the music goes on", key + key + "4", r.did); assertTrue(r.phone);
            r.run(60000); assertEquals(key + key + "4", r.did);
        }
        Room r = new Room(); r.run(20000); r.app = true; r.run(20000); r.home = true; r.run(2000); r.app = false; r.run(1000); r.phone = true; r.run(20000); assertEquals("the display starts it on leaving", "1", r.did); assertTrue(r.phone);
        r = new Room(); r.run(20000); r.app = true; r.run(20000); r.app = false; r.run(20000); r.phone = true; r.run(20000); assertEquals("the driver starts it", "1", r.did); assertTrue(r.phone);
        r = new Room(); r.home = true; r.run(20000); r.app = true; r.run(20000); r.app = false; r.run(30000); assertEquals("stopped from the home screen", "1", r.did); assertFalse(r.phone);
        r = new Room(); r.phone = false; r.run(20000); r.app = true; r.run(20000); r.app = false; r.run(5000); r.home = true; r.run(30000); assertEquals("it didn't play before", "", r.did); assertFalse(r.phone);
        r = new Room(); r.run(20000); r.app = true; r.run(1000); r.app = false; r.run(20000); r.home = true; r.run(20000); assertEquals("only for a second", "", r.did); assertTrue(r.phone);
    }
    private static boolean untold(Logic.Untold u, long[] t, int ms, int films, int others, boolean home, String app, boolean tells, boolean phone) {
        boolean on = false;
        for (long end = t[0] + ms; t[0] < end; t[0] += 500) on = u.step(t[0], films, others, home, app, tells, phone);
        return on;
    }
    @Test public void appsThatDontSayTheyPlay() {
        for (boolean film : new boolean[] {true, false}) for (int kept = 0; kept <= 1; kept++) { // kept: Open Headunit keeps its sound open while paused.
            Logic.Untold u = new Logic.Untold(); long[] t = {100000}; int f = film ? 1 : 0, o = film ? 0 : 1; String at = "film " + film + ", kept " + kept;
            assertFalse(untold(u, t, 10000, 0, 1, true, "", false, true));
            assertFalse(at, untold(u, t, 10000, 0, 1, false, "app", false, true));
            assertFalse("a moment", untold(u, t, 1500, f, 1 + o, false, "app", false, true));
            assertTrue(at, untold(u, t, 4000, f, 1 + o, false, "app", false, true));
            assertTrue(at, untold(u, t, 20000, f, kept + o, false, "app", false, false));
            assertFalse("left, " + at, untold(u, t, 2000, 0, kept, true, "", false, false));
        }
        Logic.Untold u = new Logic.Untold(); long[] t = {100000};
        untold(u, t, 10000, 0, 1, true, "", false, true);
        assertFalse("it says so itself", untold(u, t, 20000, 1, 1, false, "app", true, true));
        assertFalse("not known what was opened", untold(u, t, 20000, 0, 2, false, "", false, true));
        u = new Logic.Untold(); untold(u, t, 10000, 0, 0, true, "", false, false); untold(u, t, 10000, 0, 0, false, "app", false, false);
        assertFalse("the phone's own, begun later", untold(u, t, 30000, 0, 1, false, "app", false, true));
        u = new Logic.Untold(); assertFalse("a film's sound that is always there", untold(u, t, 10000, 1, 1, true, "", false, true)); assertFalse(untold(u, t, 30000, 1, 1, false, "app", false, true));
    }
    @Test public void theCarsOwnRadio() {
        for (String s : new String[] {"com.tw.radio", "com.syu.radio", "com.android.fmradio", "com.maker.fm"}) assertTrue(s, Logic.radio(s, "x"));
        assertTrue(Logic.radio("com.maker.tuner", "Radio")); assertTrue(Logic.radio("com.maker.tuner", "FM")); assertFalse(Logic.radio("com.google.android.youtube", "YouTube")); assertFalse(Logic.radio("com.tw.music", "Music"));
        assertTrue(Logic.passesOn("com.tw.bt"));
    }
    @Test public void theKeyIsLost() {
        Room r = new Room(); r.run(20000); r.deaf = true; r.app = true; r.run(20000); assertEquals("11", r.did); assertFalse(r.phone);
    }
    @Test public void theDisplayPausesThePhoneItself() {
        for (boolean tells : new boolean[] {true, false}) for (int after = 0; after <= 500; after += 500) {
            Room r = new Room(); r.tells = tells; r.run(20000); r.app = true; r.run(after); r.phone = false; r.run(30000);
            assertEquals("", r.did); assertFalse(r.phone);
        }
    }
    @Test public void theSameMusicTwice() {
        for (int before = -1000; before <= 2000; before += 500) {
            Room r = new Room(); r.phone = false; r.run(20000);
            if (before < 0) { r.app = true; r.run(-before); r.phone = true; } else { r.phone = true; r.run(before); r.app = true; }
            r.run(20000); r.app = false; r.run(1500); r.app = true; r.run(30000);
            assertEquals("shown as another player, " + before, "", r.did); assertTrue(r.phone);
        }
        Room r = new Room(); r.app = true; r.run(60000); assertEquals("always said to play", "", r.did);
        assertTrue(Logic.passesOn("com.android.bluetooth")); assertTrue(Logic.passesOn("com.syu.bt")); assertTrue(Logic.passesOn("com.ts.BTMusic")); assertFalse(Logic.passesOn("com.google.android.youtube")); assertFalse(Logic.passesOn("com.btv.app"));
    }
    @Test public void openingPicture() {
        assertEquals("black at first", 1, Logic.Reel.dark(0), 0); assertEquals(0, Logic.Reel.dark(1000), 0); assertEquals(0, Logic.Reel.lamps(1400), 0);
        int blinks = 0; boolean was = false;
        for (long t = 0; t <= Logic.Reel.END; t += 10) {
            boolean on = Logic.Reel.lamps(t) > .5; if (on && !was) blinks++; was = on;
            assertTrue("lit only while it can be seen", t < 1500 ? Logic.Reel.lamps(t) == 0 : true);
            assertTrue("" + t, Logic.Reel.dark(t) >= 0 && Logic.Reel.dark(t) <= 1);
        }
        assertEquals(3, blinks); assertEquals("black before the home screen", 1, Logic.Reel.dark(4400), 0); assertEquals(1, Logic.Reel.dark(Logic.Reel.HOME), 0); assertEquals("nothing is left", 0, Logic.Reel.dark(Logic.Reel.END), 0);
    }
    @Test public void whenThePictureShows() {
        long now = 1_800_000_000_000L, min = 60000;
        assertTrue("the display started", Logic.opening(true, false, 20000, 0, now, now - 1000)); assertTrue("just installed", Logic.opening(false, true, 900 * min, 0, now, now - 1000));
        assertTrue("sleeps, and closes its apps", Logic.opening(false, false, 900 * min, 0, now, now - 30 * min)); assertTrue("the clock is behind", Logic.opening(false, false, 900 * min, 0, now, now + min));
        assertTrue("displays that don't count their starts", Logic.opening(false, false, 30000, 0, now, now - 1000)); assertFalse("closed by Android during a drive", Logic.opening(false, false, 40 * min, 0, now, now - 20000));
        assertTrue("a short sleep", Logic.opening(false, false, 900 * min, 15000, now, now - 20000)); assertFalse("a moment", Logic.opening(false, false, 900 * min, 3000, now, now - 20000));
    }
    static String turn(int kind, int side) { return Logic.Turn.of(300, kind, side, -1, "", -1, "").what(); }
    @Test public void nextTurnInWords() {
        assertEquals("Turn left", turn(4, 1)); assertEquals("Turn right", turn(4, 2)); assertEquals("Turn", turn(4, 3)); assertEquals("Turn", turn(4, 0));
        assertEquals("Keep left", turn(14, 1)); assertEquals("Straight on", turn(14, 0)); assertEquals("Keep right", turn(9, 2)); assertEquals("Fork", turn(9, 0));
        assertEquals("Take the exit, right", turn(8, 2)); assertEquals("U-turn left", turn(6, 1)); assertEquals("Arrive, on the left", turn(19, 1)); assertEquals("Arrive", turn(19, 0));
        assertEquals("Leave the roundabout", turn(12, 1)); assertEquals("Ferry", turn(16, 0));
        assertEquals("Roundabout, exit 2", Logic.Turn.of(300, 13, 0, 2, "", -1, "").what()); assertEquals("Roundabout", turn(13, 0));
        for (int k : new int[] {0, 2, 15, 18, 20, 31, -1}) assertEquals("kind " + k, "Continue", turn(k, 0));
    }
    @Test public void nextTurnEndsWithTheRoute() {
        assertNull("everything empty is the end", Logic.Turn.of(-1, 0, 3, -1, "", -1, ""));
        assertNull(Logic.Turn.of(-1, 0, 3, -1, null, -1, null));
        assertNotNull(Logic.Turn.of(300, 0, 3, -1, "", -1, "")); assertNotNull(Logic.Turn.of(-1, 0, 3, -1, "MG Road", -1, ""));
        Logic.Turn t = Logic.Turn.of(-1, 4, 1, -1, " MG\n  Road ", 12300, "5:42 PM");
        assertEquals("Next", t.distance()); assertEquals("MG Road", t.road); assertEquals("Arrive 5:42 PM, 12 km", t.arrival());
        assertEquals("12 km to go", Logic.Turn.of(5, 4, 1, -1, "", 12300, "").arrival()); assertEquals("Arrive 17:42", Logic.Turn.of(5, 4, 1, -1, "", -1, "17:42").arrival()); assertEquals("", Logic.Turn.of(5, 4, 1, -1, "", -1, "").arrival());
        assertEquals("Now", Logic.Turn.of(5, 4, 1, -1, "", -1, "").distance());
        char[] long1 = new char[500]; Arrays.fill(long1, 'x'); assertEquals(80, Logic.Turn.of(5, 4, 1, -1, new String(long1), -1, "").road.length());
    }
    @Test public void distancesAtAGlance() {
        assertEquals("10 m", Logic.away(10)); assertEquals("350 m", Logic.away(347)); assertEquals("990 m", Logic.away(994)); assertEquals("1.0 km", Logic.away(995)); assertEquals("1.2 km", Logic.away(1234)); assertEquals("9.9 km", Logic.away(9949)); assertEquals("10 km", Logic.away(9950)); assertEquals("124 km", Logic.away(123600));
        try {
            Logic.units = Logic.US; assertEquals("50 ft", Logic.away(10)); assertEquals("500 ft", Logic.away(150)); assertEquals("0.2 mi", Logic.away(310)); assertEquals("1.0 mi", Logic.away(1609));
            Logic.units = Logic.UK; assertEquals("160 yd", Logic.away(150)); assertEquals("10 yd", Logic.away(10)); assertEquals("12 mi", Logic.away(19312));
        } finally { Logic.units = Logic.METRIC; }
    }
    /** Any window a car display could give: panels inside the screen, none overlapping, none smaller than designed. */
    @Test public void panelsFitEveryScreen() {
        int[][] least = {{440, 628}, {428, 250}, {396, 112}, {396, 242}, {356, 250}, {356, 112}, {356, 242}, {880, 628}};
        for (int w = 320; w <= 3840; w += 47) for (int h = 240; h <= 2400; h += 41) {
            Logic.Grid g = new Logic.Grid(w, h);
            for (int i = 0; i < 8; i++) {
                int[] a = g.at[i]; String at = w + "x" + h + " panel " + i;
                assertTrue(at, a[0] >= 16 && a[1] >= 16 && (a[0] + a[2]) * g.scale <= w + 1 && (a[1] + a[3]) * g.scale <= h + 1);
                assertTrue(at + " too small", a[2] >= (i == 1 ? 396 : least[i][0]) - 1 && a[3] >= least[i][1] - 3);
                for (int j = 0; j < i && i < 7; j++) { int[] b = g.at[j]; assertFalse(at + " covers " + j, a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]); }
            }
        }
    }

    @Test public void appsUsedMostComeFirst() {
        assertTrue(Logic.first(Logic.MOST, 5, 1, "Z", 2, 9, "A") < 0); assertTrue(Logic.first(Logic.MOST, 2, 1, "A", 2, 9, "Z") > 0); assertTrue(Logic.first(Logic.MOST, 0, 0, "a", 0, 0, "B") < 0);
        assertTrue(Logic.first(Logic.RECENT, 5, 1, "A", 1, 9, "Z") > 0); assertTrue(Logic.first(Logic.RECENT, 0, 0, "Z", 1, 1, "A") > 0);
        assertTrue(Logic.first(Logic.NAMES, 5, 9, "Z", 0, 0, "a") > 0); assertEquals(3, Logic.ORDER.length);
    }

    @Test public void placeInTwoLines() {
        assertArrayEquals(new String[] {"Main Road", "Madhapur, Hyderabad"}, Logic.place("Main Road", "Madhapur", "Hyderabad", "Telangana"));
        assertArrayEquals(new String[] {"Madhapur", "Hyderabad, Telangana"}, Logic.place(null, "Madhapur", " Hyderabad ", "Telangana"));
        assertArrayEquals(new String[] {"Delhi", ""}, Logic.place(null, null, "Delhi", "Delhi"));
        assertNull(Logic.place(null, "", " ", null));
    }

    @Test public void simpleLayoutFitsEveryScreen() {
        int[][] least = {{440, 318}, {396, 628}, {440, 122}, null, {356, 250}, null, {356, 366}, null, {440, 163}};
        for (int w = 320; w <= 3840; w += 47) for (int h = 240; h <= 2400; h += 41) {
            Logic.Grid g = new Logic.Grid(w, h).as(true);
            assertNull(g.at[Logic.ROWS]);
            assertNull(g.at[Logic.MUTE]);
            for (int i = 0; i < 9; i++) {
                if (least[i] == null) continue;
                int[] a = g.at[i]; String at = w + "x" + h + " panel " + i;
                assertTrue(at, a[0] >= 16 && a[1] >= 16 && (a[0] + a[2]) * g.scale <= w + 1 && (a[1] + a[3]) * g.scale <= h + 1);
                assertTrue(at + " too small " + a[2] + "x" + a[3], a[2] >= least[i][0] - 1 && a[3] >= least[i][1] - 3);
                for (int j = 0; j < i; j++) { if (least[j] == null) continue; int[] b = g.at[j]; assertFalse(at + " covers " + j, a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]); }
            }
            assertEquals(3, new Logic.Grid(w, h).at[Logic.ROWS].length - 1);
        }
    }

    @Test public void warnsForAMinuteWhenTooFast() {
        Logic.Speeding s = new Logic.Speeding();
        long t = 1000;
        for (int i = 0; i < 100; i++) assertFalse(s.update(t += 1000, 82, 80, 3)); // Hardly over.
        assertFalse(s.update(t += 1000, 90, 80, 3)); // A single reading may be wrong.
        assertFalse(s.update(t += 1000, 78, 80, 3));
        assertFalse(s.update(t += 1000, 90, 80, 3));
        assertFalse(s.update(t += 1000, 90, 80, 3));
        assertFalse(s.shows(t));
        assertTrue(s.update(t += 1000, 90, 80, 3));
        assertTrue(s.shows(t) && s.shows(t + 59999));
        assertFalse(s.shows(t + 60000));
        long began = t;
        while (t < began + 6 * 60000 - 1000) assertFalse(s.update(t += 1000, 95, 80, 3)); // Never slowed down: again five minutes after the end.
        assertTrue(s.update(t += 1000, 95, 80, 3));
        began = t;
        assertFalse(s.update(t += 1000, 70, 80, 3));
        assertTrue(s.shows(t)); // Slowing down does not end it.
        while (t < began + 2 * 60000 - 1000) assertFalse(s.update(t += 1000, 95, 80, 3)); // Slowed down in between: a minute after the end.
        assertTrue(s.update(t += 1000, 95, 80, 3));
        s.dismiss(t);
        assertFalse(s.shows(t));
        assertFalse(s.update(t += 1000, 95, 80, 3));
        s.update(t += 1000, -1, 80, 3); // No signal.
        s = new Logic.Speeding();
        for (int i = 0; i < 9; i++) assertFalse(s.update(t += 1000, 200, 0, 3)); // Switched off.
        s.update(t += 1000, 200, 80, 3); s.update(t += 2000, 200, 80, 3);
        assertTrue(s.shows(t));
        s.update(t += 1000, 200, 0, 3);
        assertFalse(s.shows(t));
    }

    private static double bright(int c) {
        double r = 0;
        for (int i = 0; i < 3; i++) { double v = (c >> 16 - 8 * i & 255) / 255.0; r += new double[] {.2126, .7152, .0722}[i] * (v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4)); }
        return r;
    }

    private static void reads(String what, double least, int a, int b) {
        double x = bright(a), y = bright(b), c = (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
        assertTrue(what + " " + c, c >= least);
    }

    @Test public void everyThemeCanBeRead() {
        for (int t = 0; t < Palette.NAME.length; t++) for (boolean day : new boolean[] {false, true}) {
            Palette p = new Palette(t, day);
            String n = Palette.NAME[t] + (day ? " day " : " night ");
            assertEquals(n, 255, p.sheet >>> 24);
            for (int on : new int[] {Palette.over(p.panel, p.bg), Palette.over(p.panel, p.bgEnd), p.sheet}) {
                reads(n + "ink", 7, p.ink, on);
                reads(n + "soft", 7, p.soft, on);
                reads(n + "accent", 4.5, p.accent, on);
                reads(n + "warn", 4.5, p.warn, on);
                reads(n + "too fast", 4.5, p.over, on);
            }
            reads(n + "phone", 4.5, p.onAccent, p.accent);
            reads(n + "muted", 4.5, 0xFFFFFFFF, p.alert);
            reads(n + "alert", 4.5, p.warnInk, p.warn);
        }
        assertEquals(new Palette(0, false).ink, new Palette(99, false).ink);
        assertEquals(0xFF804020, Palette.over(0xFF804020, 0xFFFFFFFF));
        assertEquals(0xFF7F7F7F, Palette.over(0x80000000, 0xFFFFFFFF));
    }
}
