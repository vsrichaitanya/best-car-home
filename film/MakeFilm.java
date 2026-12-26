import java.awt.image.BufferedImage; import java.io.*; import java.util.*; import java.util.stream.*; import javax.imageio.*;

/**
 * Makes the welcome film out of two photos of a car: one from the front and the side, which opens the film, and one from straight ahead.
 * Both are laid over a plain model of the car, each seen by the camera that took it, so the car can turn to the front and drive at the screen.
 * With any JDK, from the folder above (about ten minutes), and the photos as PNGs of 1713 x 672 and 1600 x 900:
 *   mkdir -p build/film && javac -d build film/MakeFilm.java
 *   java -cp build MakeFilm side.png,front.png shoot build/film 1024 4 0 1
 *   java -cp build MakeFilm side.png,front.png pack build/film res/raw/film.bin .72
 * The cameras and the outlines below belong to these two photos. When the number of pictures changes, change Logic.Reel too.
 */
public class MakeFilm {
    // ---- Shapes. The car faces -x, y is up, metres. ----
    static double len(double a, double b) { return Math.sqrt(a * a + b * b); }
    static double len(double a, double b, double c) { return Math.sqrt(a * a + b * b + c * c); }
    static double clamp(double v, double a, double b) { return v < a ? a : v > b ? b : v; }
    static double mix(double a, double b, double t) { return a + (b - a) * t; }
    static double step(double a, double b, double v) { double t = clamp((v - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }
    static double box(double x, double y, double hx, double hy, double r) { double a = Math.abs(x) - hx + r, b = Math.abs(y) - hy + r; return len(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0) - r; }
    static double box(double x, double y, double z, double hx, double hy, double hz, double r) { double a = Math.abs(x) - hx + r, b = Math.abs(y) - hy + r, c = Math.abs(z) - hz + r; return len(Math.max(a, 0), Math.max(b, 0), Math.max(c, 0)) + Math.min(Math.max(a, Math.max(b, c)), 0) - r; }
    static double pull(double d, double dz, double r) { double a = d + r, b = dz + r; return len(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0) - r; }
    static double poly(double[] v, double x, double y) {
        double d = 1e9; boolean in = false;
        for (int i = 0, j = v.length - 2; i < v.length; j = i, i += 2) {
            double ex = v[j] - v[i], ey = v[j + 1] - v[i + 1], wx = x - v[i], wy = y - v[i + 1], t = clamp((wx * ex + wy * ey) / (ex * ex + ey * ey), 0, 1), bx = wx - ex * t, by = wy - ey * t;
            d = Math.min(d, bx * bx + by * by);
            if (v[i + 1] > y != v[j + 1] > y && x < (v[j] - v[i]) * (y - v[i + 1]) / (v[j + 1] - v[i + 1]) + v[i]) in = !in;
        }
        return (in ? -1 : 1) * Math.sqrt(d);
    }
    static final double[] BODY = {-1.98, .24, -2.06, .33, -2.10, .38, -2.10, .50, -2.085, .53, -2.08, .71, -2.055, .82, -2.035, .93, -1.965, 1.055, -1.93, 1.10, -1.5, 1.175, -.93, 1.235, 1.72, 1.235, 1.75, 1.1, 1.78, .6, 1.74, .36, 1.6, .3, -1.6, .3};
    static final double[] CABIN = {-1.02, 1.1, -1.0, 1.2, -.42, 1.69, -.36, 1.735, -.2, 1.762, .6, 1.775, 1.45, 1.745, 1.56, 1.69, 1.72, 1.25, 1.72, 1.1};
    static final double FRONT = -1.34, REAR = 1.34, AXLE = .352;
    static final int BODYWORK = 1, TYRE = 3, RIM = 4, HOLE = 8, MIRROR = 7, WIRE = 9;

    static final class Hit { double d; int m; void add(double e, int n) { if (e < d) { d = e; m = n; } } }

    static double bow(double a) { double q = Math.min(a, .92) / .86; q *= q; return .31 * q * q; }

    static void car(double x, double y, double z, double steer, Hit h) {
        h.d = 1e9; h.m = 0;
        double s = z < 0 ? -1 : 1, a = Math.abs(z);
        // The front is bent back towards its corners.
        double xb = x - bow(a) * step(-1.0, -1.75, x);
        double nose = step(-1.1, -1.6, x), half = .85 - .06 * step(1.08, 1.22, y) - .03 * step(1.3, 1.75, x) + nose * .04;
        double body = pull(poly(BODY, xb, y), a - half, .035) * (x < -.95 && a > .3 ? .62 : .9);
        double wells = 1e9;
        for (int i = 0; i < 2; i++) { double q = len(x - (i == 0 ? FRONT : REAR), y - AXLE); wells = Math.min(wells, Math.max(q - .43, .5 - a)); }
        wells = Math.min(wells, Math.max(Math.abs(x) - 1.2, Math.max(y - .3, .2 - a)));
        h.add(Math.max(body, -wells), BODYWORK);
        h.add(pull(poly(CABIN, x, y), (a - (.825 - .155 * clamp((y - 1.2) / .55, -.2, 1.1))) * .97, .05), BODYWORK);
        if (wells < .1) h.add(Math.max(body + .1, wells - .02), HOLE);
        if (h.d > .7) return;
        for (int i = 0; i < 2; i++) {
            double q = len(x - (i == 0 ? FRONT : REAR), y - AXLE);
            if (Math.abs(q - .47) < .3) h.add(Math.max(pull(Math.abs(q - .463) - .035, Math.abs(a - .82) - (i == 0 ? .065 : .05), .03), Math.max(.4 - y, Math.max(x - 1.72, -1.74 - x))), BODYWORK);
        }
        h.add(box(x - .05, y - .33, a - .86, .82, .035, .07, .014), BODYWORK);
        // Mirrors.
        h.add(box(x + .62, y - 1.28, a - .94, .07, .094, .1, .05), MIRROR);
        h.add(box(x + .62, y - 1.215, a - .87, .035, .03, .09, .012), MIRROR);
        // The aerial.
        double t = clamp(((x - A0[0]) * AD[0] + (y - A0[1]) * AD[1]) / (AD[0] * AD[0] + AD[1] * AD[1]), 0, 1);
        h.add((len(x - A0[0] - AD[0] * t, y - A0[1] - AD[1] * t, z) - .005) * .9, WIRE);
        for (int i = 0; i < 2; i++) wheel(x - (i == 0 ? FRONT : REAR), y - AXLE, a - .745, i == 0 ? steer * s : 0, h);
    }
    static final double[] A0 = {-.15, 1.75}, AD = {.33, .2};

    static void wheel(double x, double y, double z, double steer, Hit h) {
        if (len(x, y, z) > .9) { h.add(len(x, y, z) - .5, TYRE); return; }
        if (steer != 0) { double c = Math.cos(steer), n = Math.sin(steer), u = x * c - z * n; z = x * n + z * c; x = u; }
        double r = len(x, y);
        h.add(Math.max(box(r, z, .352, .12, .045), -Math.max(r - .245, .05 - z)), TYRE);
        h.add(pull(r - .25, Math.abs(z - .04) - .03, .01), RIM);
    }

    // ---- The photos and their cameras ----
    /** A photo laid over the car: the camera that took it, its colours with the lamps off, and what the lamps add. Linear light. */
    static final class Look {
        final double x, y, z, wide, high, u0, v0;
        final double[] f, r = new double[3], u = new double[3];
        final int w, h;
        final float[][] skin, lamp;
        /** How surely each spot is the car, and not what is behind it. */
        final float[] sure;
        Look(int w, int h, double stretch, double... c) {
            this.w = w; this.h = h; x = c[0]; y = c[1]; z = c[2]; wide = c[6] * stretch; high = c[6]; u0 = c[7]; v0 = c[8];
            double cy = Math.cos(c[3]), sy = Math.sin(c[3]), cp = Math.cos(c[4]), sp = Math.sin(c[4]), cr = Math.cos(c[5]), sr = Math.sin(c[5]);
            f = new double[] {cy * cp, sp, -sy * cp};
            double[] a = {sy, 0, cy}, b = {a[1] * f[2] - a[2] * f[1], a[2] * f[0] - a[0] * f[2], a[0] * f[1] - a[1] * f[0]};
            for (int i = 0; i < 3; i++) { r[i] = a[i] * cr - b[i] * sr; u[i] = a[i] * sr + b[i] * cr; }
            skin = new float[w * h][]; lamp = new float[w * h][]; sure = new float[w * h];
        }
        double across(double px, double py, double pz) { double a = px - x, b = py - y, c = pz - z; return u0 + wide * (a * r[0] + b * r[1] + c * r[2]) / (a * f[0] + b * f[1] + c * f[2]); }
        double down(double px, double py, double pz) { double a = px - x, b = py - y, c = pz - z; return v0 - high * (a * u[0] + b * u[1] + c * u[2]) / (a * f[0] + b * f[1] + c * f[2]); }
    }
    static final int PW = 1713, PH = 672;
    static final double[] CAM = {-8.45982, .80879, 4.72999, .48239, .00321, -.00718, 2650.889, 1366.0441, 355.8639};
    static final Look SIDE = new Look(PW, PH, 1, CAM), FACE = new Look(1600, 900, 1.22313, -7.46812, .91342, .00021, -.00029, -.01305, -.00184, 2500.188, 797, 450);
    static final double[] F = SIDE.f, R = SIDE.r, U = SIDE.u;

    static final double[] OUTLINE = {770, 420, 776, 392, 790, 340, 795, 318, 803, 290, 812, 279, 832, 276, 842, 266, 862, 260, 930, 252, 976, 243, 981, 236, 981, 215, 990, 208, 1003, 207, 1030, 180, 1050, 158, 1088, 122, 1096, 114, 1107, 110, 1180, 100, 1250, 95, 1330, 91, 1400, 91, 1420, 93, 1500, 109, 1560, 123, 1612, 139, 1622, 148, 1635, 170, 1650, 210, 1660, 248, 1668, 262, 1676, 300, 1680, 340, 1681, 390, 1678, 440, 1668, 468, 1666, 500, 1660, 530, 1652, 550, 1640, 562, 1620, 568, 1600, 566, 1585, 555, 1572, 530, 1566, 512, 1500, 524, 1444, 536, 1395, 541, 1388, 541, 1380, 570, 1365, 595, 1345, 612, 1320, 623, 1290, 626, 1260, 623, 1235, 612, 1215, 595, 1200, 575, 1192, 562, 1140, 563, 1060, 556, 970, 553, 960, 580, 940, 592, 900, 597, 850, 592, 830, 580, 812, 556, 800, 530, 796, 518, 780, 508, 771, 490, 768, 450};
    static final double[] SCREEN = {1092, 124, 1397, 109, 1368, 222, 1345, 236, 990, 238}, WIN1 = {1428, 121, 1499, 133, 1508, 245, 1413, 245, 1411, 185}, WIN2 = {1517, 136, 1575, 150, 1587, 245, 1530, 245}, WIN3 = {1601, 158, 1624, 164, 1649, 241, 1620, 240}, MIRR = {1398, 225, 1420, 215, 1424, 195, 1438, 190, 1488, 190, 1500, 200, 1504, 220, 1502, 240, 1480, 249, 1400, 250};
    static final double[] LENS = {1131, 280, 1275, 268, 1271, 290, 1255, 307, 1228, 318, 1160, 333, 1102, 340}, FARLENS = {808, 279, 852, 283, 846, 300, 838, 338, 797, 322, 800, 300};

    static double gauss(double x, double y, double sx, double sy) { return Math.exp(-(x * x / (sx * sx) + y * y / (sy * sy))); }

    static void side(String file) throws IOException {
        float[][] skin = SIDE.skin, lamp = SIDE.lamp;
        float[] sure = SIDE.sure;
        BufferedImage im = ImageIO.read(new File(file));
        boolean[] in = new boolean[PW * PH];
        int[] from = new int[PW * PH];
        ArrayDeque<Integer> next = new ArrayDeque<>();
        for (int j = 0; j < PH; j++) for (int i = 0; i < PW; i++) {
            int k = j * PW + i, c = im.getRGB(i, j);
            float[] v = {lin(c >> 16 & 255), lin(c >> 8 & 255), lin(c & 255)}, e = new float[3];
            double x = i + .5, y = j + .5;
            // The fog lamps shine in the photo. Off, they are grey glass.
            for (double[] f : new double[][] {{1172.7, 436.7, 1}, {798.3, 426.7, .8}}) {
                double d = Math.min(len((x - f[0]) / 1.5, y - f[1]) / f[2], len((x - f[0]) / 5.5, (y - f[1]) * 1.3) / f[2] + 2);
                double most = .035 + .06 * step(8, 14, d) + 2 * step(13, 24, d), l = Math.max(v[0], Math.max(v[1], v[2]));
                if (l > most) for (int q = 0; q < 3; q++) v[q] *= most / l;
                double g = 9 * gauss(x - f[0], y - f[1], 8 * f[2], 8 * f[2]) + .5 * gauss(x - f[0], y - f[1], 26 * f[2], 13 * f[2]);
                e[0] += g; e[1] += g * .97; e[2] += g * .9;
            }
            double near = poly(LENS, x, y), far = poly(FARLENS, x, y);
            if (Math.min(near, far) < 0) {
                double l = .3 * v[0] + .6 * v[1] + .1 * v[2], edge = step(0, -4, Math.min(near, far));
                double g = near < 0 ? 6 * gauss(x - 1166, y - 307, 13, 9) + 3.5 * gauss(x - 1232, y - 296, 8, 7) : 5 * gauss(x - 826, y - 307, 6, 9);
                g = (g + 1.5 * l + .05) * edge;
                e[0] += g; e[1] += g * .98; e[2] += g * .95;
                for (int q = 0; q < 3; q++) v[q] *= .7;
            }
            if (y > 541 && x > 850 && x < 1190) for (int q = 0; q < 3; q++) v[q] = Math.min(v[q], .006f); // The floor shows under the bumper.
            // Less daylight in the windows.
            double glass = Math.min(poly(SCREEN, x, y), Math.min(Math.max(poly(WIN1, x, y), -poly(MIRR, x, y)), Math.min(poly(WIN2, x, y), poly(WIN3, x, y))));
            double dim = mix(GLASS, 1, step(-1.5, 1.5, glass));
            for (int q = 0; q < 3; q++) v[q] *= dim;
            skin[k] = v; lamp[k] = e;
            double edge0 = poly(OUTLINE, x, y);
            sure[k] = (float) step(-1, -5, edge0);
            if (edge0 < -2) { in[k] = true; from[k] = k; next.add(k); }
        }
        spread(SIDE, in, from, next);
    }

    /** The picture from straight ahead. The wall behind the car is plain and light, which tells the two apart. */
    static void face(String file) throws IOException {
        BufferedImage im = ImageIO.read(new File(file));
        int W = FACE.w, H = FACE.h;
        boolean[] wall = new boolean[W * H], in = new boolean[W * H];
        int[] from = new int[W * H];
        ArrayDeque<Integer> next = new ArrayDeque<>();
        for (int i = 0; i < W; i++) { wall[i] = true; next.add(i); }
        while (!next.isEmpty()) {
            int k = next.poll(), i = k % W, j = k / W;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = i + d[0], y = j + d[1], n = y * W + x;
                if (x < 0 || y < 0 || x >= W || y >= H || wall[n]) continue;
                int c = im.getRGB(x, y), a = c >> 16 & 255, b = c >> 8 & 255, e = c & 255, most = Math.max(a, Math.max(b, e)), least = Math.min(a, Math.min(b, e));
                if (most - least < 16 && least > (y > 735 ? 110 : 185)) { wall[n] = true; next.add(n); }
            }
        }
        // Steps from the wall, up to 12.
        int[] deep = new int[W * H];
        Arrays.fill(deep, 12);
        for (int k = 0; k < wall.length; k++) if (wall[k]) { deep[k] = 0; next.add(k); }
        while (!next.isEmpty()) {
            int k = next.poll(), i = k % W, j = k / W;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { int x = i + d[0], y = j + d[1], n = y * W + x; if (x >= 0 && y >= 0 && x < W && y < H && deep[n] > deep[k] + 1) { deep[n] = deep[k] + 1; next.add(n); } }
        }
        for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) {
            int k = j * W + i, c = im.getRGB(i, j);
            float[] v = {lin(c >> 16 & 255), lin(c >> 8 & 255), lin(c & 255)}, e = new float[3];
            double x = i + .5, y = j + .5, m = Math.abs(x - 797), l = .3 * v[0] + .6 * v[1] + .1 * v[2]; // Both halves are alike.
            double g = 9 * gauss(m - 373.5, y - 563, 15, 12) + .5 * gauss(m - 373.5, y - 563, 48, 22);
            double lens = poly(FACELENS, m, y);
            if (lens < 0) { g += (6 * gauss(m - 333, y - 392, 24, 15) + 3.5 * gauss(m - 384, y - 394, 14, 12) + 1.5 * l + .05) * step(0, -5, lens); for (int q = 0; q < 3; q++) v[q] *= .7; }
            e[0] = (float) g; e[1] = (float) (g * .97); e[2] = (float) (g * .92);
            // The seats and the rear window stay in the dark.
            double glass = poly(FACESCREEN, m, y), dim = mix(.45, 1, step(-2, 2, glass)), most = glass < 0 ? .045 : 9, top = Math.max(v[0], Math.max(v[1], v[2])) * dim;
            if (top > most) dim *= most * (1 + .5 * (1 - most / top)) / top;
            for (int q = 0; q < 3; q++) v[q] *= dim;
            FACE.skin[k] = v; FACE.lamp[k] = e;
            FACE.sure[k] = (float) step(2, 7, deep[k]);
            if (deep[k] > 3) { in[k] = true; from[k] = k; next.add(k); }
        }
        spread(FACE, in, from, next);
    }
    /** The right half, measured from the middle. */
    static final double[] FACELENS = {278, 352, 406, 345, 423, 363, 443, 398, 426, 408, 401, 413, 269, 436}, FACESCREEN = {-9, 140, 271, 145, 345, 297, -9, 297};

    /** Outside of the car its own edge goes on. */
    static void spread(Look l, boolean[] in, int[] from, ArrayDeque<Integer> next) {
        while (!next.isEmpty()) {
            int k = next.poll(), i = k % l.w, j = k / l.w;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = i + d[0], y = j + d[1], n = y * l.w + x;
                if (x < 0 || y < 0 || x >= l.w || y >= l.h || in[n]) continue;
                in[n] = true; from[n] = from[k]; next.add(n);
            }
        }
        float[][] s = l.skin.clone();
        for (int k = 0; k < s.length; k++) l.skin[k] = s[from[k]];
    }
    static double GLASS = .3;
    static float lin(int c) { return (float) Math.pow(c / 255.0, 2.2); }

    static double sure(Look l, double x, double y, double z) { return l.sure[(int) clamp(l.down(x, y, z), 0, l.h - 1) * l.w + (int) clamp(l.across(x, y, z), 0, l.w - 1)]; }

    /** Adds what a photo shows at a point of the car, times w. */
    static void photo(Look l, double x, double y, double z, double w, double lamps, double[] out) {
        double u = clamp(l.across(x, y, z) - .5, 0, l.w - 1.01), v = clamp(l.down(x, y, z) - .5, 0, l.h - 1.01);
        int i = (int) u, j = (int) v, k = j * l.w + i, d = l.w;
        double p = u - i, q = v - j;
        float[][] a = l.skin, b = l.lamp;
        for (int n = 0; n < 3; n++) {
            out[n] += w * CAR * ((a[k][n] * (1 - p) + a[k + 1][n] * p) * (1 - q) + (a[k + d][n] * (1 - p) + a[k + d + 1][n] * p) * q);
            if (lamps > 0) out[n] += w * lamps * ((b[k][n] * (1 - p) + b[k + 1][n] * p) * (1 - q) + (b[k + d][n] * (1 - p) + b[k + d + 1][n] * p) * q);
        }
    }
    static double CAR = .85;

    /** How well the photo shows a point of the resting car: 0 when it is hidden or turned away. */
    static double seen(Look look, double x, double y, double z, double nx, double ny, double nz, double low, double high, Hit h) {
        double a = look.x - x, b = look.y - y, c = look.z - z, l = len(a, b, c), w = step(low, high, (a * nx + b * ny + c * nz) / l);
        if (w <= 0) return 0;
        a /= l; b /= l; c /= l;
        double near = 1;
        for (double t = .03; t < 3.2; ) {
            car(x + nx * .012 + a * t, y + ny * .012 + b * t, z + nz * .012 + c * t, 0, h);
            near = Math.min(near, h.d / .006);
            if (near < .05) return 0;
            t += Math.max(h.d * .85, .004);
        }
        return w * clamp(near, 0, 1);
    }

    // ---- The scene ----
    static final class Ray { final Hit h = new Hit(); double floor = 1; final double[] c = new double[3]; }
    /** Where the car is: turned by an angle, then moved. All zero is the car in the photo. */
    static final class Pose { double c = 1, s, x, z, roll, steer, lamps, lit = 1, turn; }

    static double at(Pose p, double x, double y, double z, Hit h) { double a = x - p.x, b = z - p.z; car(a * p.c - b * p.s, y, a * p.s + b * p.c, p.steer, h); return h.d; }

    static double march(Pose p, double ox, double oy, double oz, double dx, double dy, double dz, double far, Hit h) {
        double bx = ox - p.x, by = oy - .95, bz = oz - p.z, b = bx * dx + by * dy + bz * dz, c = bx * bx + by * by + bz * bz - 2.5 * 2.5, q = b * b - c;
        if (q < 0) return -1;
        q = Math.sqrt(q);
        double t = Math.max(.002, -b - q), end = Math.min(far, -b + q);
        for (int i = 0; i < 220 && t < end; i++) { double d = at(p, ox + dx * t, oy + dy * t, oz + dz * t, h); if (d < .0006 * Math.max(1, t * .5)) return t; t += d * .85; }
        return -1;
    }

    static double open(Pose p, double x, double y, double z, double nx, double ny, double nz, Hit h) {
        double o = 0, w = 1;
        for (int i = 1; i <= 5; i++) { double d = .05 * i * i * .5 + .01; o += (d - Math.max(0, at(p, x + nx * d, y + ny * d, z + nz * d, h))) * w; w *= .6; }
        return clamp(1 - 1.5 * o, 0, 1);
    }

    static void shade(Pose p, double x, double y, double z, double dx, double dy, double dz, int m, Ray r) {
        Hit h = r.h;
        double e = .002, a = at(p, x + e, y - e, z - e, h), b = at(p, x - e, y - e, z + e, h), c = at(p, x - e, y + e, z - e, h), d = at(p, x + e, y + e, z + e, h);
        double nx = a - b - c + d, ny = -a - b + c + d, nz = -a + b - c + d, l = len(nx, ny, nz);
        nx /= l; ny /= l; nz /= l;
        // The same point and direction on the car as it stands in the photo.
        double wx = x - p.x, wz = z - p.z, cx = wx * p.c - wz * p.s, cy = y, cz = wx * p.s + wz * p.c, kx = nx * p.c - nz * p.s, ky = ny, kz = nx * p.s + nz * p.c;
        if (m == TYRE || m == RIM) {
            double hub = cx < 0 ? FRONT : REAR, side = cz < 0 ? -1 : 1, u = cx - hub, v = cy - AXLE, w = cz - side * .745;
            if (hub == FRONT && p.steer != 0) { double cc = Math.cos(p.steer), n = Math.sin(p.steer), q = u * cc - w * n; w = u * n + w * cc; u = q; q = kx * cc - kz * n; kz = kx * n + kz * cc; kx = q; }
            if (m == RIM) { double cc = Math.cos(p.roll), n = Math.sin(p.roll), q = u * cc - v * n; v = u * n + v * cc; u = q; }
            cx = hub + u; cy = AXLE + v; cz = side * .745 + w;
        }
        double[] o = r.c;
        o[0] = o[1] = o[2] = 0;
        double one = seen(SIDE, cx, cy, cz, kx, ky, kz, .06, m == TYRE || m == RIM ? .2 : .42, h), two = one > .999 ? 0 : (1 - one) * seen(SIDE, cx, cy, -cz, kx, ky, -kz, .02, .2, h), rest;
        // On the far side the edge of the car is hard to tell from the wall, and the near side shows it better.
        if (cz < 0 && one > 0) { double keep = m == MIRROR ? 0 : sure(SIDE, cx, cy, cz) * (1 - p.turn * step(-.42, -.5, cz)); if (keep < 1) { one *= keep; two = (1 - one) * seen(SIDE, cx, cy, -cz, kx, ky, -kz, .02, .2, h); } }
        rest = 1 - one - two;
        double lamps = p.lamps * (cy < .75 ? step(-1.76, -1.82, cx) : 1); // The fog lamps end where the wheel arch starts.
        // As it turns, the picture from straight ahead takes over wherever that shows the car better.
        double ahead = p.turn <= 0 ? 0 : (cx < -2 && Math.abs(cz) < .28 && cy > .35 && cy < .5 ? step(.46, .54, p.turn) : step(.12, .8, p.turn)) * // The writing on the plate changes at once.
             seen(FACE, cx, cy, cz, kx, ky, kz, .12, .4, h), stay;
        if (ahead > 0) ahead *= sure(FACE, cx, cy, cz);
        stay = 1 - ahead; one *= stay; two *= stay; rest *= stay;
        if (ahead > 0) photo(FACE, cx, cy, cz, ahead, lamps, o);
        if (one > 0) photo(SIDE, cx, cy, cz, one, lamps, o);
        if (two > 0) photo(SIDE, cx, cy, -cz, two, lamps, o);
        if (rest > 0) { // Nobody has seen this. It is black, with a little light from above.
            double g = (m == BODYWORK || m == MIRROR ? .006 : .003) * (.6 + Math.max(0, ny));
            o[0] += rest * g; o[1] += rest * g * 1.15; o[2] += rest * g * 1.3;
        }
        for (int i = 0; i < 3; i++) o[i] *= p.lit;
    }

    static void trace(Pose p, double dx, double dy, double dz, Ray r) {
        Hit h = r.h;
        double[] o = r.c;
        double ox = CAM[0], oy = CAM[1], oz = CAM[2];
        if (at(p, ox, oy, oz, h) < .01) { o[0] = o[1] = o[2] = 0; return; } // Inside it: black.
        double floor = dy < -.0001 ? -oy / dy : 1e9, t = march(p, ox, oy, oz, dx, dy, dz, Math.min(40, floor), h);
        if (t > 0) { shade(p, ox + dx * t, oy + dy * t, oz + dz * t, dx, dy, dz, h.m, r); return; }
        o[0] = o[1] = o[2] = 0;
        if (floor > 40) return;
        double x = ox + dx * floor, z = oz + dz * floor, wx = x - p.x, wz = z - p.z, away = len(wx, wz);
        double near = open(p, x, .001, z, 0, 1, 0, h), fade = step(4.6, .6, away), base = .022 * fade * fade * near * p.lit * step(.015, .11, -dy);
        double cx = wx * p.c - wz * p.s, cz = wx * p.s + wz * p.c, ahead = -cx - 2.1, pool = 0;
        if (ahead > 0) for (int s = -1; s <= 1; s += 2) pool += p.lamps * .13 * step(0, .7, ahead) * Math.exp(-ahead * .55) * step(4.6, 1.2, ahead) * Math.exp(-Math.pow((cz - s * .62) / (.42 + ahead * .25), 2));
        double k = (.05 + .5 * Math.pow(1 + dy, 4)) * step(5, 1.5, away), m = march(p, x, .002, z, dx, -dy, dz, 12, h), q0 = 0, q1 = 0, q2 = 0;
        if (m > 0) { shade(p, x + dx * m, -dy * m, z + dz * m, dx, -dy, dz, h.m, r); double lo = Math.exp(-(-dy * m) * .9) * k; q0 = Math.min(o[0], 3) * lo; q1 = Math.min(o[1], 3) * lo; q2 = Math.min(o[2], 3) * lo; }
        o[0] = (base * .85 + pool + q0) * r.floor; o[1] = (base + pool * .97 + q1) * r.floor; o[2] = (base * 1.1 + pool * .9 + q2) * r.floor;
    }

    // ---- The scene over time ----
    static final double TURN = 1.9, GO = 1.25, END = 3.1;
    static final int FPS = 30, COUNT = 95;
    static double ease(double t) { t = clamp(t, 0, 1); return t * t * t * (t * (t * 6 - 15) + 10); }

    /** The film shows the photo's width, and 146 of its lines more above and below. */
    static final int HIGH = 964;

    static Pose pose(double t, double lamps) {
        Pose p = new Pose();
        // From the camera through the middle of the picture.
        double k = (PW / 2.0 - CAM[7]) / CAM[6], gx = F[0] + R[0] * k, gz = F[2] + R[2] * k, l = len(gx, gz);
        gx /= l; gz /= l;
        double turn = ease(t / TURN), full = Math.atan2(-gz, gx), go = clamp((t - GO) / (END - GO), 0, 1), far = mix(7.6, 1.4, Math.pow(go, 2.4));
        double an = full * turn;
        p.c = Math.cos(an); p.s = Math.sin(an);
        p.x = turn * (CAM[0] + gx * far); p.z = turn * (CAM[2] + gz * far);
        p.roll = -(turn * 1.6 + 6.2 * Math.pow(go, 2.4)) / .352;
        p.steer = .38 * Math.sin(Math.PI * clamp(t / TURN, 0, 1));
        p.lamps = lamps; p.lit = 1 - step(4.2, 2.15, far); p.turn = turn;
        return p;
    }

    static double film(double v) { return Math.pow(v < .55 ? v : .55 + .45 * (1 - Math.exp(-(v - .55) / .45)), 1 / 2.2); }

    static BufferedImage frame(double t, double lamps, int W, int n, double shutter) {
        int H = W * HIGH / PW / 2 * 2;
        double[][] px = new double[H][W * 3];
        double k = PW / (double) W, wide = step(.3, .6, (t - GO) / (END - GO));
        IntStream.range(0, H).parallel().forEach(j -> {
            Ray r = new Ray();
            SplittableRandom rnd = new SplittableRandom(j * 7919L + 17);
            Pose[] ps = new Pose[n * n];
            for (int i = 0; i < ps.length; i++) ps[i] = pose(t + shutter * (((i * 7) % ps.length + .5) / ps.length - .5), lamps);
            int[] order = new int[n * n];
            for (int i = 0; i < order.length; i++) order[i] = n == 4 ? new int[] {1, 7, 8, 14, 0, 2, 3, 4, 5, 6, 9, 10, 11, 12, 13, 15}[i] : i;
            for (int i = 0; i < W; i++) {
                r.floor = mix(step(0, 1, Math.min(i / (W * .3), (W - 1 - i) / (W * .12))) * step(0, 1, (H - 1 - j) / (H * .16)), 1, wide);
                double lo = 9, hi = 0, sr = 0, sg = 0, sb = 0;
                int took = 0;
                for (int s : order) {
                    if (n == 4 && took == 4 && hi - lo < .012) break; // Four looks are enough where they agree.
                    double u = ((i + (s % n + rnd.nextDouble()) / n) * k - CAM[7]) / CAM[6], v = -((j + (s / n + rnd.nextDouble()) / n) * k - (HIGH - PH) / 2.0 - CAM[8]) / CAM[6];
                    double dx = F[0] + R[0] * u + U[0] * v, dy = F[1] + R[1] * u + U[1] * v, dz = F[2] + R[2] * u + U[2] * v, l = len(dx, dy, dz);
                    trace(ps[s], dx / l, dy / l, dz / l, r);
                    sr += Math.min(r.c[0], 9); sg += Math.min(r.c[1], 9); sb += Math.min(r.c[2], 9); took++;
                    double seen = film(r.c[0] * .3 + r.c[1] * .6 + r.c[2] * .1);
                    lo = Math.min(lo, seen); hi = Math.max(hi, seen);
                }
                px[j][i * 3] = sr / took; px[j][i * 3 + 1] = sg / took; px[j][i * 3 + 2] = sb / took;
            }
        });
        glow(px, W, H);
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) {
            double v = mix(step(0, 1, Math.min(i, W - 1 - i) / (W * .015)) * step(0, 1, Math.min(j, H - 1 - j) / (H * .04)), 1, wide); // Melts into the black around it.
            int c = 0;
            for (int q = 0; q < 3; q++) c = c << 8 | (int) (film(px[j][i * 3 + q]) * v * 255 + .5);
            im.setRGB(i, j, c);
        }
        return im;
    }

    /** Light spills over around the lamps. */
    static void glow(double[][] px, int W, int H) {
        for (double size : new double[] {.004, .014, .05}) {
            int r = Math.max(1, (int) (W * size));
            double[][] b = new double[H][W * 3];
            for (int j = 0; j < H; j++) for (int i = 0; i < W * 3; i++) b[j][i] = Math.max(0, px[j][i] - 1.0);
            for (int pass = 0; pass < 3; pass++) { b = blur(b, W, H, r, true); b = blur(b, W, H, r, false); }
            for (int j = 0; j < H; j++) for (int i = 0; i < W * 3; i++) px[j][i] += b[j][i] * .3;
        }
    }

    static double[][] blur(double[][] a, int W, int H, int r, boolean flat) {
        double[][] o = new double[H][W * 3];
        IntStream.range(0, flat ? H : W).parallel().forEach(q -> {
            int n = flat ? W : H;
            for (int k = 0; k < 3; k++) {
                double sum = 0;
                for (int i = -r; i < n; i++) {
                    if (i + r < n) sum += flat ? a[q][(i + r) * 3 + k] : a[i + r][q * 3 + k];
                    if (i - r - 1 >= 0) sum -= flat ? a[q][(i - r - 1) * 3 + k] : a[i - r - 1][q * 3 + k];
                    if (i >= 0) { if (flat) o[q][i * 3 + k] = sum / (2 * r + 1); else o[i][q * 3 + k] = sum / (2 * r + 1); }
                }
            }
        });
        return o;
    }

    /** shoot <folder> <width> <samples> <first> <step>: every step-th picture as a PNG. Picture 0 is the car in the photo with its lamps off, 1 the same with them on; these two stand still, and are as large as the photo. */
    static void shoot(String[] s) throws Exception {
        int W = Integer.parseInt(s[3]), n = Integer.parseInt(s[4]);
        for (int i = Integer.parseInt(s[5]); i < COUNT; i += Integer.parseInt(s[6])) {
            File f = new File(s[2], String.format("%03d.png", i));
            if (!f.exists()) ImageIO.write(frame(Math.max(0, i - 1) / (double) FPS, i == 0 ? 0 : 1, i < 2 ? PW : W, n, i < 2 ? 0 : .6 / FPS), "png", f);
        }
    }

    /** pack <folder> <file> <quality>: the pictures as JPEGs in one file: how many, where each ends, then all of them. The photo itself comes first. */
    static void pack(String[] s) throws Exception {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(new FileOutputStream(s[3]));
        out.writeInt(COUNT + 1);
        for (int i = -1; i < COUNT; i++) {
            ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam q = w.getDefaultWriteParam();
            q.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); q.setCompressionQuality(i < 2 ? .85f : Float.parseFloat(s[4]));
            ((javax.imageio.plugins.jpeg.JPEGImageWriteParam) q).setOptimizeHuffmanTables(true);
            try (javax.imageio.stream.ImageOutputStream o = ImageIO.createImageOutputStream(all)) { w.setOutput(o); w.write(null, new IIOImage(ImageIO.read(i < 0 ? new File(s[0].split(",")[0]) : new File(s[2], String.format("%03d.png", i))), null, null), q); }
            w.dispose();
            out.writeInt(all.size());
        }
        all.writeTo(out);
        out.close();
        System.out.println(new File(s[3]).length() + " bytes");
    }

    /** look <file.png> <width> <samples> <lamps> <time>... : a few moments beside each other. */
    public static void main(String[] s) throws Exception {
        if (!s[1].equals("pack")) { String[] both = s[0].split(","); side(both[0]); face(both[1]); }
        if (s[1].equals("shoot")) { shoot(s); return; }
        if (s[1].equals("pack")) { pack(s); return; }
        int W = Integer.parseInt(s[3]), n = Integer.parseInt(s[4]), k = s.length - 6, cols = k > 1 ? 2 : 1;
        long began = System.currentTimeMillis();
        BufferedImage all = null;
        for (int i = 0; i < k; i++) {
            BufferedImage f = frame(Double.parseDouble(s[6 + i]), Double.parseDouble(s[5]), W, n, 0);
            if (all == null) all = new BufferedImage(W * cols, f.getHeight() * ((k + cols - 1) / cols), BufferedImage.TYPE_INT_RGB);
            all.getGraphics().drawImage(f, i % cols * W, i / cols * f.getHeight(), null);
        }
        ImageIO.write(all, "png", new File(s[2]));
        System.out.println(System.currentTimeMillis() - began + " ms");
    }
}
