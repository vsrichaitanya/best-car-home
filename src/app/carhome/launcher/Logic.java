package app.carhome.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The rules behind the home screen. Plain Java with no Android in it, so test/LogicTest.java can check it on a computer. */
final class Logic {
    private Logic() {}

    // ---- Air quality, on India's scale (CPCB breakpoints, 24 hour averages in µg/m³) ----
    private static final double[][] PM25 = {{30, 50}, {60, 100}, {90, 200}, {120, 300}, {250, 400}, {380, 500}};
    private static final double[][] PM10 = {{50, 50}, {100, 100}, {250, 200}, {350, 300}, {430, 400}, {510, 500}};
    static final int[] AQI_TOP = {50, 100, 200, 300, 400, 500};
    static final String[] AQI_WORD = {"good", "satisfactory", "moderate", "poor", "very poor", "severe"};
    static final int[] AQI_COLOUR = {0xFF4FA84B, 0xFF9CC24A, 0xFFE8CF2E, 0xFFEE9330, 0xFFE2392F, 0xFFA01C4C};

    private static double sub(double v, double[][] table) {
        double lo = 0, index = 0;
        for (double[] step : table) {
            if (v <= step[0]) return index + (v - lo) * (step[1] - index) / (step[0] - lo);
            lo = step[0];
            index = step[1];
        }
        return 500;
    }

    /** 0 means not known: India's rule asks for at least 16 of the 24 hours. */
    static int aqi(double[] pm25, double[] pm10) {
        double a = average(pm25), b = average(pm10);
        if (Double.isNaN(a) && Double.isNaN(b)) return 0;
        double worst = Math.max(Double.isNaN(a) ? 0 : sub(a, PM25), Double.isNaN(b) ? 0 : sub(b, PM10));
        return (int) Math.max(1, Math.round(worst));
    }

    private static double average(double[] hours) {
        double sum = 0;
        int n = 0;
        for (double h : hours) if (!Double.isNaN(h) && h >= 0) { sum += h; n++; }
        return n < 16 ? Double.NaN : sum / n;
    }

    /** The US scale, used outside India. */
    static final int[] US_TOP = {50, 100, 150, 200, 300, 500};
    static final String[] US_WORD = {"good", "moderate", "poor", "unhealthy", "very bad", "hazardous"};

    static int band(int aqi, int[] top) {
        for (int i = 0; i < top.length; i++) if (aqi <= top[i]) return i;
        return top.length - 1;
    }

    // ---- Units ----
    static final int METRIC = 0, US = 1, UK = 2;
    static final String[] UNITS = {"km, km/h, °C", "Miles, mph, °F", "Miles, mph, °C"};
    static int units = METRIC;
    static boolean h24;

    static int unitsFor(String country) { return country.equals("US") || country.equals("LR") ? US : country.equals("GB") ? UK : METRIC; }
    static double dist(double km) { return units == METRIC ? km : km / 1.609344; }
    static String distUnit() { return units == METRIC ? "km" : "mi"; }
    static String speedUnit() { return units == METRIC ? "km/h" : "mph"; }
    static String deg(double celsius) { return Math.round(units == US ? celsius * 9 / 5 + 32 : celsius) + "°"; }
    static double volume(double litres) { return units == METRIC ? litres : litres / (units == US ? 3.785411784 : 4.54609); }
    static String volumeUnit() { return units == METRIC ? "L" : "gal"; }
    static double economy(double kmpl) { return units == METRIC ? kmpl : dist(kmpl) * (units == US ? 3.785411784 : 4.54609); }
    static String economyUnit() { return units == METRIC ? "km per litre" : "miles per gal"; }
    static String hour(int h) { return h24 ? String.format(Locale.ROOT, "%02d:00", h) : (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM"); }

    // ---- The layout: seven panels that fill any screen ----
    static final int CAR = 0, MAP = 1, AIR = 2, ROWS = 3, MUSIC = 4, MUTE = 5, APPS = 6, SHEET = 7, AUTO = 8;

    /**
     * Drawn for 1280x660 (or 912x1046 upright) and then enlarged or reduced as a whole to the largest size that fits.
     * Whatever is left over is shared between the panels, so there are no bars at the sides.
     */
    static final class Grid {
        final boolean tall, simple;
        private final int width, height;
        /** Real pixels for each layout unit. */
        final float scale;
        /** x, y, width and height of each panel, in layout units. */
        final int[][] at = new int[9][];

        Grid(int width, int height) { this(width, height, false); }

        /** The same screen the other way. */
        Grid as(boolean simple) { return new Grid(width, height, simple); }

        /** Simple has the map in a column of its own, buttons for the phone, and Mute inside the music panel, so that the others are taller. */
        Grid(int width, int height, boolean simple) {
            this.simple = simple;
            this.width = width;
            this.height = height;
            float wide = Math.min(width / 1280f, height / 660f), up = Math.min(width / 912f, height / 1046f);
            tall = up > wide;
            scale = Math.max(.1f, tall ? up : wide);
            int w = Math.max(tall ? 912 : 1280, (int) (width / scale)), h = Math.max(tall ? 1046 : 660, (int) (height / scale)), g = 12, m = 16;
            int ex = w - (tall ? 912 : 1280), ey = h - (tall ? 1046 : 660);
            if (tall) {
                int l = 440 + ex / 2, r = w - 2 * m - g - l, x = m + l + g, more = Math.round(ey * .6f);
                int car = 628 + more, map = 250 + Math.round(more * .4f), air = 112 + Math.round(more * .2f);
                int y = m + car + g, rest = h - m - y, music = Math.round((rest - g) * .69f);
                at[CAR] = new int[] {m, m, l, car};
                at[MAP] = new int[] {x, m, r, map};
                at[AIR] = new int[] {x, m + map + g, r, air};
                at[ROWS] = new int[] {x, m + map + air + 2 * g, r, car - map - air - 2 * g};
                at[APPS] = new int[] {m, y, l, rest};
                at[MUSIC] = new int[] {x, y, r, music};
                at[MUTE] = new int[] {x, y + music + g, r, rest - music - g};
                at[SHEET] = new int[] {m, m, w - 2 * m, car};
            } else {
                int a = 440 + Math.round(ex * .34f), b = 428 + Math.round(ex * .36f), c = w - 2 * m - 2 * g - a - b;
                int h1 = 250 + Math.round(ey * .4f), h2 = 112 + Math.round(ey * .2f), h3 = h - 2 * m - 2 * g - h1 - h2;
                int x2 = m + a + g, x3 = x2 + b + g, y2 = m + h1 + g, y3 = y2 + h2 + g;
                at[CAR] = new int[] {m, m, a, h - 2 * m};
                at[MAP] = new int[] {x2, m, b, h1};
                at[AIR] = new int[] {x2, y2, b, h2};
                at[ROWS] = new int[] {x2, y3, b, h3};
                at[MUSIC] = new int[] {x3, m, c, h1};
                at[MUTE] = new int[] {x3, y2, c, h2};
                at[APPS] = new int[] {x3, y3, c, h3};
                at[SHEET] = new int[] {m, m, a + g + b, h - 2 * m};
            }
            if (!simple) return;
            int[] car = at[CAR], map = at[MAP], air = at[AIR], mute = at[MUTE];
            int auto = Math.round(car[3] * .26f), end = car[1] + car[3];
            air[3] += 10;
            at[AUTO] = new int[] {car[0], end - auto, car[2], auto};
            at[AIR] = new int[] {car[0], end - auto - g - air[3], car[2], air[3]};
            car[3] -= auto + air[3] + 2 * g;
            map[3] = end - map[1];
            if (tall) at[MUSIC][3] += g + mute[3]; else { at[APPS][1] = mute[1]; at[APPS][3] += g + mute[3]; }
            at[ROWS] = at[MUTE] = null;
        }
    }

    // ---- Apps: which come first ----
    static final int MOST = 0, RECENT = 1, NAMES = 2;
    static final String[] ORDER = {"Most used", "Recent", "A to Z"};

    /** Compares two apps by how often and how lately each was opened. Those never opened follow by name. */
    static int first(int order, int uses, long last, String name, int uses2, long last2, String name2) {
        int by = order == MOST ? Integer.compare(uses2, uses) : 0;
        if (by == 0 && order != NAMES) by = Long.compare(last2, last);
        return by != 0 ? by : name.compareToIgnoreCase(name2);
    }

    // ---- Where the car is, in two lines: the closest name known, then what is around it ----
    static String[] place(String... names) {
        java.util.List<String> known = new java.util.ArrayList<>();
        for (String n : names) if (n != null && !n.trim().isEmpty() && !known.contains(n.trim())) known.add(n.trim());
        if (known.isEmpty()) return null;
        return new String[] {known.get(0), String.join(", ", known.subList(1, Math.min(3, known.size())))};
    }

    // ---- Weather: an alert only when it matters, most dangerous first ----
    static final class Sky {
        /** Null when there is nothing to warn about. */
        String alert;
        String text;
        String icon;
    }

    /**
     * rain and codes are 15 minute steps: [0] is the 15 minutes up to now, [1] the next 15 minutes, up to [4].
     * Visibility in metres, NaN when unknown.
     */
    static Sky sky(double temp, int code, double visibility, double gust, boolean day, double[] rain, int[] codes) {
        Sky s = new Sky();
        String t = deg(temp);
        boolean cold = temp <= 1, snowing = code >= 71 && code <= 77 || code == 85 || code == 86;
        int storm = -1, wet = -1;
        for (int i = 0; i < codes.length && i <= 4 && storm < 0; i++) if (codes[i] >= 95) storm = i;
        if (code >= 95) storm = 0;
        for (int i = 1; i < rain.length && i <= 4 && wet < 0; i++) if (rain[i] >= 0.2) wet = i;
        boolean raining = rain.length > 0 && rain[0] >= 0.1;
        if (visibility < 500) {
            s.alert = visibility < 200 ? "Dense fog" : "Fog";
            s.text = "See " + Math.max(10, Math.round(visibility * (units == METRIC ? 1 : 1.0936) / 10) * 10) + (units == METRIC ? " m, " : " yd, ") + t;
            s.icon = "fog";
        } else if (storm >= 0) {
            s.alert = storm == 0 ? "Storm now" : "Storm soon";
            s.text = when(storm, "Drive slowly") + ", " + t;
            s.icon = "storm";
        } else if (code == 56 || code == 57 || code == 66 || code == 67) {
            s.alert = "Icy rain";
            s.text = "Slippery, " + t;
            s.icon = "snow";
        } else if (snowing) {
            s.alert = "Snow";
            s.text = "Now, " + t;
            s.icon = "snow";
        } else if (raining && cold) {
            s.alert = "Icy roads";
            s.text = "Slippery, " + t;
            s.icon = "snow";
        } else if (raining && rain[0] >= 1.9) {
            s.alert = "Heavy rain";
            s.text = "Now, " + t;
            s.icon = "rain";
        } else if (!raining && wet > 0) {
            s.alert = cold ? "Snow soon" : "Rain soon";
            s.text = when(wet, "") + ", " + t;
            s.icon = cold ? "snow" : "rain";
        } else if (gust >= 50) {
            s.alert = "Strong wind";
            s.text = Math.round(dist(gust)) + " " + speedUnit() + ", " + t;
            s.icon = "wind";
        } else if (temp >= 42) {
            s.alert = "Very hot";
            s.text = t + " outside";
            s.icon = "hot";
        } else {
            s.text = word(code);
            s.icon = icon(code, day);
        }
        return s;
    }

    private static String when(int step, String now) {
        return step == 0 ? now : step == 1 ? "In a few min" : "In " + (step - 1) * 15 + " min";
    }

    static String word(int c) {
        return c <= 1 ? "Clear" : c == 2 ? "Some cloud" : c == 3 ? "Cloudy" : c <= 48 ? "Misty" : c <= 57 ? "Drizzle"
            : c <= 67 ? "Rain" : c <= 77 ? "Snow" : c <= 82 ? "Rain" : c <= 86 ? "Snow" : "Storm";
    }

    static String icon(int c, boolean day) {
        return c <= 1 ? (day ? "sun" : "moon") : c <= 3 ? "cloud" : c <= 48 ? "fog" : c >= 95 ? "storm" : c >= 71 && c <= 77 || c == 85 || c == 86 ? "snow" : "rain";
    }

    // ---- Day or night, from the sun's height above the horizon ----
    static boolean isDay(long now, double lat, double lon) {
        double d = now / 86400000.0 - 10957.5; // Days since noon on 1 January 2000, UTC.
        double g = Math.toRadians(357.529 + 0.98560028 * d), q = 280.459 + 0.98564736 * d;
        double l = Math.toRadians(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)), e = Math.toRadians(23.439);
        double ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l)), dec = Math.asin(Math.sin(e) * Math.sin(l));
        double hour = Math.toRadians((18.697374558 + 24.06570982441908 * d) % 24 * 15 + lon) - ra, la = Math.toRadians(lat);
        return Math.toDegrees(Math.asin(Math.sin(la) * Math.sin(dec) + Math.cos(la) * Math.cos(dec) * Math.cos(hour))) > -0.833;
    }

    // ---- Kilometres driven, remembered with their time so fuel used since any refuel can be worked out ----
    static final class DriveLog {
        private final List<long[]> times = new ArrayList<>();
        private final List<Double> totals = new ArrayList<>();
        double total;

        static DriveLog parse(String saved) {
            DriveLog l = new DriveLog();
            try {
                for (String part : saved.split(";")) {
                    if (part.isEmpty()) continue;
                    int i = part.indexOf(':');
                    if (i < 0) l.total = Double.parseDouble(part);
                    else l.mark(Long.parseLong(part.substring(0, i)), Double.parseDouble(part.substring(i + 1)));
                }
            } catch (NumberFormatException e) { /* Keep what was readable. */ }
            if (!l.totals.isEmpty()) l.total = Math.max(l.total, l.totals.get(l.totals.size() - 1));
            return l;
        }

        String save() {
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%.3f", total));
            for (int i = 0; i < times.size(); i++) b.append(String.format(Locale.ROOT, ";%d:%.3f", times.get(i)[0], totals.get(i)));
            return b.toString();
        }

        void add(long time, double km) {
            if (times.isEmpty()) mark(time, total);
            total += km;
            if (total - totals.get(totals.size() - 1) >= 2) mark(time, total);
        }

        /** A new time earlier than the last one means the clock moved back; the kilometres still count. */
        private void mark(long time, double at) {
            if (!times.isEmpty()) time = Math.max(time, times.get(times.size() - 1)[0]);
            times.add(new long[] {time});
            totals.add(at);
        }

        double since(long asOf) {
            if (times.isEmpty()) return 0;
            int i = times.size() - 1;
            while (i >= 0 && times.get(i)[0] > asOf) i--;
            if (i < 0) return total - totals.get(0);
            return total - totals.get(i);
        }

        /** Forgets the detail from before the last refuel, which is never needed again. */
        void forgetBefore(long asOf) {
            while (times.size() > 1 && (times.get(1)[0] <= asOf || times.size() > 3000)) { times.remove(0); totals.remove(0); }
        }

        int size() { return times.size(); }
    }

    // ---- Driving, or parked ----
    static final class Trip {
        static final int READY = 0, DRIVE = 1, PARKED = 2;
        int mode = READY;
        double km;
        private long started, still = -1, parked, last;
        private int fast;

        /** Times are milliseconds since the display started. kmh is below 0 when there is no satellite signal. Returns true on a change. */
        boolean update(long now, double kmh, double addKm) {
            int before = mode;
            last = now;
            fast = kmh > 8 ? fast + 1 : 0;
            if (fast >= 2 && mode != DRIVE) {
                // A long red light or jam is still the same trip.
                if (mode == READY || now - parked > 10 * 60000L) { km = 0; started = now; }
                mode = DRIVE;
            }
            km += addKm;
            if (mode == DRIVE) {
                if (kmh >= 3) still = -1;
                else if (still < 0) still = now;
                else if (now - still >= (kmh < 0 ? 120000 : 60000)) { mode = PARKED; parked = still; }
            }
            if (mode != DRIVE) still = -1;
            return mode != before;
        }

        long minutes() { return mode == READY ? 0 : Math.max(1, Math.round(((mode == DRIVE ? last : parked) - started) / 60000.0)); }
    }

    /** Kilometres between two position reports. Ignores the small drift GPS shows while standing still. */
    static double kmBetween(double seconds, double metres, boolean hasSpeed, double metresPerSecond, double accuracy) {
        if (seconds <= 0 || seconds > 1800) return 0;
        if (hasSpeed && seconds <= 5) return metresPerSecond < 0.8 ? 0 : metresPerSecond * seconds / 1000;
        // After a gap such as an underpass, use the straight line, if it is believable.
        return accuracy < 50 && metres > 50 && metres / seconds < 45 ? metres / 1000 : 0;
    }

    // ---- The phone, connected through Open Headunit ----
    static final class Link {
        static final int OFF = 0, CONNECTING = 1, ON = 2, FAILED = 3;
        int mode = OFF;
        /** Since when Android Auto itself is running, not only connected; below 0 while it isn't. */
        long running = -1;
        private long since;

        /** What Open Headunit announced. Words it may add later change nothing. */
        void said(String state, long now) {
            if (state == null) return;
            switch (state) {
                case "connecting": set(CONNECTING, now); break;
                case "connected": set(ON, now); break;
                case "projecting": set(ON, now); runs(now); break;
                case "disconnected": set(OFF, now); break;
                case "failed": set(FAILED, now); break;
                default: break;
            }
        }

        /** The answer to a question. "Not connected" is also the answer while it is still connecting, and after it failed. */
        void answered(boolean connected, long now) {
            if (connected) set(ON, now); else if (mode == ON) set(OFF, now);
        }

        /** The same with Open Headunit's own word for how far it is. Without that word, a few seconds must be enough. */
        void answered(boolean connected, String state, long now) {
            answered(connected, now);
            if (connected && (state == null || state.isEmpty())) runs(now + 5000); else if (connected && state.equals("TransportStarted")) runs(now);
        }

        private void runs(long from) { if (running < 0 || from < running) running = from; }

        /** Open Headunit may be closed halfway and then never says how it ended. */
        void check(long now) { if (mode == CONNECTING && now - since > 90000) set(OFF, now); }

        private void set(int to, long now) {
            if (mode != to || to == CONNECTING) since = now;
            mode = to;
            if (to != ON) running = -1;
        }

        String label() { return mode == ON ? "Android Auto" : mode == CONNECTING ? "Connecting" : mode == FAILED ? "Try again" : "Connect phone"; }
    }

    /**
     * Car Home first when the display starts. Open Headunit opens Android Auto by itself as soon as the phone connects, and
     * needs its screen for a moment to finish that. So this lets it, and says when to come back to the front. It never
     * says so for anything else in front, which may be the picture of a reversing camera.
     */
    static final class Start {
        private static final long LASTS = 180000, SETTLE = 1200, AGAIN = 2500, SURE = 10000;
        private static final int TRIES = 2, TIMES = 4;
        /** Android didn't let it come to the front. */
        boolean refused;
        private long from = -1, tried, seen;
        private int tries, times;

        void begin(long now) { from = now; tries = times = 0; seen = -1; }

        void end() { from = -1; }

        boolean on(long now) { return from >= 0 && now - from < LASTS; }

        /** Asked twice a second; true each time Car Home should come to the front. Only Android Auto that began since the start counts. */
        boolean back(long now, boolean visible, long running) {
            if (!on(now)) return false;
            if (visible) {
                if (tries > 0) refused = false;
                tries = 0;
                if (running < from) seen = -1; else if (seen < 0) seen = now; else if (now - seen > SURE) end();
                return false;
            }
            seen = -1;
            if (running < from || now - running < SETTLE || tries > 0 && now - tried < AGAIN) return false;
            if (tries == TRIES) refused = true;
            if (tries == TRIES || times == TIMES) { end(); return false; }
            tries++;
            times++;
            tried = now;
            return true;
        }
    }

    static boolean radio(String app, String name) { return java.util.regex.Pattern.compile("radio|\\bfm\\b").matcher((app + " " + name).toLowerCase(Locale.ROOT)).find(); }

    /** Bluetooth music on the display comes from the phone. */
    static boolean passesOn(String app) {
        String a = app.toLowerCase(java.util.Locale.ROOT);
        return a.contains("bluetooth") || a.contains("btmusic") || a.contains("bt_music") || a.contains("a2dp") || a.contains("avrcp") || a.contains("btaudio") || (a + ".").contains(".bt.");
    }

    /**
     * One sound at a time. Open Headunit doesn't tell the phone when another app begins to play, so both are heard. This
     * says when to pause which: whoever began last goes on.
     *
     * The phone listens only to a key that turns playing around, so it has to be certain that it plays. Some displays
     * pause it by themselves, by Bluetooth, and then the key would start it again. Displays also show the phone's own
     * music as a player of theirs, which starts together with it and is no reason to pause anything.
     */
    static final class OneSound {
        static final int NOTHING = 0, TURN_PHONE = 1, PAUSE_PHONE = 2, PAUSE_OTHER = 3, PLAY_PHONE = 4;
        private static final long QUIET = 5000, TOGETHER = 4000, BY_ITSELF = 10000, LEFT = 3000, AWAY = 2500;
        private boolean known, was, fresh, waiting, ours, on, held, left, begun;
        private long began, quiet, onSince, sent = -1, stopped, leftAt;
        private int again;

        void reset() { known = held = false; }

        /** Whether the phone is kept paused until the other app is left. */
        boolean holds() { return held; }

        /**
         * Asked twice a second. other: another app plays. moved: when the phone's song last moved on, below 0 if the phone
         * never tells, and gap: how often it tells. says: Open Headunit names the songs and calls this one playing.
         * maybe: the phone is only thought to play. gone: the driver has left that app, for Car Home or by closing it.
         *
         * Until then the phone stays paused, also while the video is: some displays start it again by themselves at
         * once. Afterwards it goes on, if it played before.
         */
        int step(long now, boolean other, long moved, long gap, boolean says, boolean maybe, boolean gone) {
            long window = Math.max(3000, 2 * gap + 1000);
            boolean plays = moved >= 0 ? now < moved + window : says || maybe;
            if (!known) {
                known = true;
                was = other;
                on = plays;
                fresh = waiting = ours = held = begun = false;
                left = gone;
                began = leftAt = now;
                stopped = now - BY_ITSELF;
                quiet = onSince = now - QUIET;
                sent = -1;
                return NOTHING;
            }
            if (gone != left) { left = gone; leftAt = now; }
            boolean sure = moved >= 0 || says;
            if (plays && !on) { begun = true; onSince = now; } else if (!plays || now - onSince > 3000) begun = false;
            boolean starts = begun && sure; // It can take a moment to say so.
            on = plays;
            if (other && !was) {
                if (now - quiet >= QUIET) fresh = ours = true;
                began = now;
                waiting = fresh && plays && now - onSince >= TOGETHER;
                if (!waiting) fresh = false; else { held = true; again = 0; }
            } else if (!other && was) {
                quiet = stopped = now;
                if (waiting) held = false; // It was never paused.
                waiting = false;
            }
            was = other;
            if (sent >= 0) {
                // The key may have been lost.
                boolean still = moved > sent + 2000 && now < moved + gap + 1000;
                if (still || now > sent + 6000 + gap) {
                    sent = -1;
                    if (still && (other || held && !gone)) return TURN_PHONE;
                }
                return NOTHING;
            }
            if (waiting) {
                if (moved >= 0) {
                    if (moved > began + 800 && now < moved + gap + 500) return done(TURN_PHONE, now);
                    return now - began > window + 1000 ? done(NOTHING, now) : NOTHING;
                }
                return now - began < 3000 ? NOTHING : done(says ? TURN_PHONE : maybe ? PAUSE_PHONE : NOTHING, now);
            }
            if (held && !other && gone) {
                // Stopped from here, and not by leaving: then nothing should start instead.
                if (plays || stopped > leftAt + LEFT) held = false;
                else if (now - Math.max(stopped, leftAt) >= AWAY) { held = false; return PLAY_PHONE; }
                return NOTHING;
            }
            if (held && (!other && plays || other && starts)) {
                begun = false;
                if ((now - stopped < BY_ITSELF || other && now - began < QUIET) && again < 3) { again++; return done(sure ? TURN_PHONE : PAUSE_PHONE, now); }
                held = false; // So late it was the driver.
            }
            if (starts && other && ours && now - began >= QUIET) { begun = false; return PAUSE_OTHER; }
            return NOTHING;
        }

        private int done(int what, long now) {
            fresh = waiting = false;
            if (what == TURN_PHONE) sent = now;
            return what;
        }
    }

    /**
     * Apps that play without telling Android's list of players, as some video apps and the display's own do. Android still
     * says how many sounds play and of which kind, but not whose they are. A film's sound can't be the phone's. Any other
     * counts only in an app that was opened from Car Home, when it joins music of the phone that played already.
     */
    static final class Untold {
        static final long FILM = 1500, OTHER = 4000, STEADY = 5000, SETTLED = 12000, LATELY = 6000;
        private int films, base, level;
        private long since = -1, based, began, played = -1;
        private boolean on, film, wasHome;

        /** Whether a film's sound is there that wasn't on the home screen. */
        boolean more(int films) { return films > this.films; }

        /**
         * Asked twice a second. app: what was opened from Car Home, empty if that is not known. tells: that app is known to
         * say itself when it plays. phone: the phone plays.
         */
        boolean step(long now, int films, int others, boolean home, String app, boolean tells, boolean phone) {
            if (!phone) played = -1; else if (played < 0) played = now;
            if (!on && home) {
                this.films = wasHome ? Math.min(this.films, films) : films;
                if (others >= base || now - based > LATELY) { base = others; based = now; } // Between two songs there may be none.
                since = -1;
            }
            wasHome = home;
            if (on) {
                // Once the phone has become quiet, this many sounds are the app's, with any that is kept open for nothing.
                if (!film && !home && now - began >= SETTLED) level = Math.max(level, others);
                on = !(tells && !home) && (film ? more(films) : others > 0 && (!home || (level > 0 ? others >= level : others > base)));
                return on;
            }
            if (home) return false;
            this.films = Math.min(this.films, films);
            film = more(films);
            boolean other = !film && !app.isEmpty() && others > base;
            if (tells || !film && !other) { since = -1; return false; }
            if (since < 0) {
                since = now;
                if (other && (played < 0 || now - played < STEADY)) { base = others; since = -1; return false; } // The phone's own.
            }
            if (now - since < (film ? FILM : OTHER)) return false;
            on = true;
            level = 0;
            began = now;
            since = -1;
            return true;
        }
    }

    /** The next turn of the route on the phone. Kept as numbers, so a change of units shows at once. */
    static final class Turn {
        static final int AHEAD = 0, LEFT = 1, RIGHT = 2;
        /** By Android Auto's number for the kind of turn; null where it says nothing useful. */
        private static final String[] KIND = {null, "Set off", null, "Slight turn", "Turn", "Sharp turn", "U-turn", "Take the ramp", "Take the exit", "Keep", "Merge",
            "Enter the roundabout", "Leave the roundabout", "Roundabout", "Straight on", null, "Ferry", "Train ferry", null, "Arrive"};
        private static final int STRAIGHT = 14, ROUNDABOUT = 13, FERRY = 16, DESTINATION = 19;
        final int side, kind;
        final String road;
        private final int metres, exit, total;
        private final String eta;

        private Turn(int metres, int kind, int side, int exit, String road, int total, String eta) {
            this.metres = metres;
            this.kind = kind;
            this.side = side == LEFT || side == RIGHT ? side : AHEAD;
            this.exit = exit;
            this.road = road;
            this.total = total;
            this.eta = eta;
        }

        /** Null when there is no route: Open Headunit says so by sending everything empty. Distances in metres, below 0 when not known. */
        static Turn of(int metres, int kind, int side, int exit, String road, int total, String eta) {
            if (kind < 0 || kind >= KIND.length) kind = 0;
            road = tidy(road);
            if (metres < 0 && KIND[kind] == null && road.isEmpty()) return null;
            return new Turn(metres, kind, side, exit, road, total, tidy(eta));
        }

        /** Any app could send this, so nothing in it is trusted to be short or on one line. */
        private static String tidy(String s) {
            s = s == null ? "" : s.replaceAll("\\s+", " ").trim();
            return s.length() > 80 ? s.substring(0, 80) : s;
        }

        boolean arriving() { return kind == DESTINATION; }

        String distance() { return metres < 0 ? "Next" : metres < 10 ? "Now" : away(metres); }

        String what() {
            String s = KIND[kind];
            if (s == null) return "Continue";
            if (kind == ROUNDABOUT) return exit > 0 ? s + ", exit " + exit : s;
            if (side == AHEAD) return s.equals("Keep") ? "Fork" : s;
            String to = side == LEFT ? "left" : "right";
            if (kind == STRAIGHT) return "Keep " + to;
            if (kind == DESTINATION) return "Arrive, on the " + to;
            return kind > ROUNDABOUT || kind == 11 || kind == 12 || kind == 1 ? s : kind == 7 || kind == 8 ? s + ", " + to : s + " " + to;
        }

        /** "Arrive 5:42 PM, 12 km", with whatever part is known. */
        String arrival() {
            String left = total < 0 ? "" : away(total);
            return eta.isEmpty() ? left.isEmpty() ? "" : left + " to go" : "Arrive " + eta + (left.isEmpty() ? "" : ", " + left);
        }
    }

    /** A distance to read at a glance: 350 m, 1.2 km, 12 km; or feet (yards in the UK) and miles. */
    static String away(int metres) {
        double big = dist(metres / 1000.0);
        if (units == METRIC ? metres < 995 : big < 0.19) {
            if (units == METRIC) return Math.round(metres / 10.0) * 10 + " m";
            return units == US ? Math.max(1, Math.round(metres * 3.28084 / 50)) * 50 + " ft" : Math.max(1, Math.round(metres * 1.09361 / 10)) * 10 + " yd";
        }
        return (big < 9.95 ? String.format(Locale.ROOT, "%.1f", big) : String.valueOf(Math.round(big))) + " " + distUnit();
    }

    // ---- Fuel meter ----
    static final int DOTS = 84;

    /** Lit columns of dots for one of the five rows, giving the slanted edge of the design. */
    static int lit(double share, int row) {
        int steps = (int) Math.round(Math.max(0, Math.min(1, share)) * DOTS);
        if (steps == 0) return 0;
        long lean = Math.round((4 - row * 2) * Math.min(1, (DOTS - steps) / 8.0));
        return (int) Math.max(1, Math.min(DOTS, steps + lean));
    }

    // ---- Too fast ----
    /** Decides when to warn. The warning lasts a minute, also after slowing down. */
    static final class Speeding {
        static final long SHOWN = 60000, STEADY = 2000, AGAIN = 60000, STILL = 5 * 60000;
        private long since, until, next;

        /** True when a warning begins: a little over the limit, for longer than a moment. Comes back a minute after the last one, or after five without ever slowing down. */
        boolean update(long now, double speed, int limit, double margin) {
            if (limit <= 0) { since = until = next = 0; return false; }
            if (speed <= limit) {
                since = 0;
                next = Math.min(next, until + AGAIN);
                return false;
            }
            if (since == 0 && speed > limit + margin) since = now;
            if (since == 0 || now - since < STEADY || now < next) return false;
            until = now + SHOWN;
            next = until + STILL;
            return true;
        }

        boolean shows(long now) { return now < until; }

        void dismiss(long now) { until = Math.min(until, now); }
    }

    // ---- Startup voice ----
    /** Plays unless the car was off for under ten minutes. An unset clock says nothing about the gap, so it plays. */
    static boolean welcome(long now, long lastAlive) { return lastAlive == 0 || now < lastAlive || now - lastAlive >= 10 * 60000L; }

    /**
     * Whether Car Home was opened because the display started, and not because Android closed it for a while. Each version
     * also shows its picture once. up: time since the display started. slept: how long it has slept since Car Home last
     * ran, at alive.
     */
    static boolean opening(boolean newBoot, boolean newVersion, long up, long slept, long now, long alive) {
        return newBoot || newVersion || up < 120000 || slept >= NAP || now < alive || now - alive > 120000;
    }

    /** The shortest sleep that counts as the car having been switched off. */
    static final long NAP = 10000;

    /** The picture at the start, in milliseconds: it appears, the headlights blink twice and stay on, it goes dark, and the home screen shows. */
    static final class Reel {
        static final long HOME = 4500, END = 5000, DARK = 3500, WAIT = 700;
        private static final long[] ON = {1500, 2050, 2600}, OFF = {1780, 2330, 9999};
        private Reel() {}

        private static float part(long t, long from, long to) { return Math.max(0, Math.min(1, (float) (t - from) / (to - from))); }

        /** How black it is: 1 hides everything. */
        static float dark(long t) { return t < DARK ? 1 - part(t, 0, 600) : t < HOME ? part(t, DARK, 4300) : 1 - part(t, HOME, END); }

        static float lamps(long t) {
            float on = 0;
            for (int i = 0; i < ON.length; i++) on = Math.max(on, Math.min(part(t, ON[i], ON[i] + 70), 1 - part(t, OFF[i], OFF[i] + 120)));
            return on;
        }
    }

    // ---- Words ----
    /** Both times already shifted to local time, so "yesterday" changes at midnight here. */
    static String ago(long now, long then) {
        long days = Math.floorDiv(now, 86400000L) - Math.floorDiv(then, 86400000L);
        return days < 0 ? "" : days == 0 ? "today" : days == 1 ? "yesterday" : days + " days ago";
    }

    static String expiry(long days) {
        return days < 0 ? "Expired " + -days + (days == -1 ? " day ago" : " days ago") : days == 0 ? "Expires today" : days == 1 ? "Expires tomorrow" : "Expires in " + days + " days";
    }

    static String timer(long ms) {
        long s = Math.max(0, ms / 1000);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** Whole amounts. Lakh and crore grouping for rupees, thousands for the rest. */
    static String money(String sign, double v) {
        int step = sign.equals("₹") ? 2 : 3;
        String d = String.valueOf(Math.round(Math.abs(v)));
        StringBuilder out = new StringBuilder(d.length() > 3 ? d.substring(d.length() - 3) : d);
        for (int end = d.length() - 3; end > 0; end -= step) out.insert(0, d.substring(Math.max(0, end - step), end) + ",");
        return (v <= -0.5 ? "-" : "") + sign + out;
    }
}
