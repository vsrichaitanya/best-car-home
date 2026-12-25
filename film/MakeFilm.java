import java.awt.image.BufferedImage; import java.io.*; import java.util.stream.*; import javax.imageio.*;

/**
 * Draws the welcome film: a boxy car seen from the side turns to the front, drives at the camera and past it. It is no particular car.
 * Every shape is a distance field, so every edge is round. With any JDK, from the folder above (about five minutes):
 *   mkdir -p build/film && javac -d build film/MakeFilm.java
 *   java -cp build MakeFilm shoot build/film 960 4 0 1
 *   java -cp build MakeFilm pack build/film res/raw/film.bin .72
 * When the number of pictures or the moment of the turn changes, change Logic.Reel too.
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
    static double smin(double a, double b, double k) { double h = Math.max(k - Math.abs(a - b), 0) / k; return Math.min(a, b) - h * h * k / 4; }
    static double smax(double a, double b, double k) { return -smin(-a, -b, k); }
    static double poly(double[] v, double x, double y) {
        double d = 1e9; boolean in = false;
        for (int i = 0, j = v.length - 2; i < v.length; j = i, i += 2) {
            double ex = v[j] - v[i], ey = v[j + 1] - v[i + 1], wx = x - v[i], wy = y - v[i + 1], t = clamp((wx * ex + wy * ey) / (ex * ex + ey * ey), 0, 1), bx = wx - ex * t, by = wy - ey * t;
            d = Math.min(d, bx * bx + by * by);
            if (v[i + 1] > y != v[j + 1] > y && x < (v[j] - v[i]) * (y - v[i + 1]) / (v[j + 1] - v[i + 1]) + v[i]) in = !in;
        }
        return (in ? -1 : 1) * Math.sqrt(d);
    }
    static final double[] BODY = {-1.88, .37, -1.965, .46, -1.97, .66, -1.925, .74, -1.935, 1.03, -1.87, 1.1, -1.5, 1.145, -.86, 1.18, 1.9, 1.2, 1.95, 1.1, 1.95, .64, 1.985, .6, 1.985, .42, 1.88, .36};
    static final double[] CABIN = {-1.0, 1.1, -.45, 1.655, -.33, 1.735, -.1, 1.768, 1.5, 1.775, 1.78, 1.745, 1.86, 1.66, 1.945, 1.16, 1.945, 1.1};
    static final double FRONT = -1.28, REAR = 1.4, AXLE = .365;
    static final int PAINT = 1, BLACK = 2, TYRE = 3, RIM = 4, CHROME = 5, STEEL = 6, MIRROR = 7, HOLE = 8, ROOFED = 9, PLATE = 10, SPARE = 11;

    static final class Hit { double d; int m; void add(double e, int n) { if (e < d) { d = e; m = n; } } }

    static double cabinHalf(double y) { return .845 - .15 * clamp((y - 1.15) / .62, -.2, 1.1); }

    static void car(double x, double y, double z, double roll, double steer, Hit h) {
        h.d = 1e9; h.m = 0;
        double s = z < 0 ? -1 : 1, a = Math.abs(z);
        // Body, narrower at its corners.
        double bulge = .018 * step(.6, .48, a) * step(-.85, -1.0, x);
        double body = pull(poly(BODY, x, y - bulge), a - (.868 - .03 * step(.9, 1.2, y)), .04);
        double corner = x < 0 ? .3 : .16;
        body = smax(body, box(x - .005, a, 1.985, .872, corner), .05);
        double wells = 1e9;
        for (int i = 0; i < 2; i++) { double q = len(x - (i == 0 ? FRONT : REAR), y - AXLE); wells = Math.min(wells, Math.max(q - .455, .45 - a)); }
        // Where the grilles sit.
        double up = box(x + 1.95, y - .885, a, .075, .103, .555, .02), low = Math.max(box(x + 1.97, y - .568, a, .08, .083, .56, .02), (a - .52 - (y - .568) * .7) * .8);
        double cut = Math.min(wells, Math.min(up, low));
        double cab = pull(poly(CABIN, x, y), (a - cabinHalf(y)) * .97, .05);
        h.add(Math.max(body, -cut), PAINT);
        h.add(cab, ROOFED);
        if (cut < .1) h.add(Math.max(body + .035, -wells), HOLE);
        if (h.d > .7) return;
        if (x < -1.7) {
            double g = Math.abs(((y - .8) / .042 - Math.floor((y - .8) / .042)) - .5) * .042;
            double bar = box(x + 1.927, g, .012, .0075, .003);
            double gap = Math.abs((a / .185 - Math.floor(a / .185)) - .5) * .185;
            h.add(Math.max(Math.max(Math.max(bar, a - .545), Math.abs(y - .885) - .09), .006 - (.0925 - gap)), CHROME);
            double fr = Math.abs(box(y - .885, a, .108, .56, .03)) - .007;
            h.add(pull(fr, Math.abs(x + 1.93) - .02, .004), CHROME);
            double g2 = Math.abs(((y - .5) / .05 - Math.floor((y - .5) / .05)) - .5) * .05;
            h.add(Math.max(Math.max(box(x + 1.95, g2, .012, .008, .003), Math.abs(y - .568) - .075), a - .5 - (y - .568) * .7), STEEL);
            h.add(box(x + 1.965, y - .452, a, .035, .03, .5 - (y - .45) * .6, .012), STEEL);
            h.add(box(x + 1.995, y - .475, a, .014, .058, .25, .008), PLATE);
        }
        // Black round the wheels, along the doors and under them.
        for (int i = 0; i < 2; i++) {
            double wx = i == 0 ? FRONT : REAR, q = len(x - wx, y - AXLE);
            if (Math.abs(q - .47) < .3) h.add(Math.max(pull(Math.abs(q - .478) - .034, Math.abs(a - .845) - .055, .014), .35 - y), BLACK);
        }
        h.add(box(x - .06, y - 1.0, a - .85, .97, .014, .022, .006), BLACK);
        h.add(box(x - .06, y - .43, a - .85, .86, .075, .032, .015), BLACK);
        h.add(box(x - .06, y - .315, a - .885, .8, .022, .075, .014), BLACK);
        h.add(box(x - .19, y - 1.0, a - .866, .085, .027, .03, .014), BLACK);
        h.add(box(x - .93, y - 1.0, a - .866, .085, .027, .03, .014), BLACK);
        // Mirrors.
        h.add(box(x + .7, y - 1.26, a - 1.0, .062, .088, .105, .045), MIRROR);
        h.add(box(x + .68, y - 1.2, a - .87, .035, .025, .07, .012), BLACK);
        // The spare wheel at the back.
        double sp = len(y - .99, z + .05);
        h.add(pull(sp - .335, Math.abs(x - 2.04) - .1, .05), SPARE);
        h.add(pull(sp - .23, Math.abs(x - 2.135) - .02, .012), STEEL);
        // The aerial.
        double t = clamp(((x + .2) * .3 + (y - 1.76) * .3) / .18, 0, 1);
        h.add((len(x + .2 - .3 * t, y - 1.76 - .3 * t, z) - .006) * .8, BLACK);
        for (int i = 0; i < 2; i++) wheel(x - (i == 0 ? FRONT : REAR), y - AXLE, a - .77, i == 0 ? steer * s : 0, roll, h);
    }

    static void wheel(double x, double y, double z, double steer, double roll, Hit h) {
        if (len(x, y, z) > .9) { h.add(len(x, y, z) - .5, TYRE); return; }
        if (steer != 0) { double c = Math.cos(steer), n = Math.sin(steer), u = x * c - z * n; z = x * n + z * c; x = u; }
        double r = len(x, y), tyre = box(r, z, .365, .115, .045);
        tyre = Math.max(tyre, -Math.max(r - .262, .03 - z));
        tyre = Math.max(tyre, -(Math.max(Math.abs(Math.abs(z) - .045) - .006, .352 - r)));
        h.add(tyre, TYRE);
        h.add(pull(r - .25, Math.abs(z - .0) - .03, .01), HOLE);
        h.add(pull(Math.abs(r - .252) - .013, Math.abs(z - .06) - .05, .008), RIM);
        double an = Math.atan2(y, x) + roll, part = 2 * Math.PI / 5;
        an = an - part * Math.round(an / part);
        double u = r * Math.cos(an), v = Math.abs(r * Math.sin(an)), dish = .085 - .035 * step(.2, .06, r);
        double sp = box(u - .14, v - (.022 + .16 * Math.max(0, u - .05)), .115, .017, .008);
        h.add(pull(sp * .9, Math.abs(z - dish) - .02, .008), RIM);
        h.add(pull(r - .058, Math.abs(z - .06) - .025, .01), RIM);
        h.add(pull(r - .03, Math.abs(z - .088) - .006, .003), STEEL);
    }

    // ---- Light ----
    static double soft(double v, double half, double edge) { return 1 - step(half - edge, half + edge, Math.abs(v)); }

    /** The studio, as it mirrors in the paint: a long lamp above, a strip behind the camera, one on each side and one at the back. */
    static double studio(double x, double y, double z, double rough) {
        double l = .012 + .02 * Math.max(0, y), e = .25 + rough * 2.5;
        if (y > .05) {
            double k = 5 / y, px = x * k, pz = z * k;
            l += 2.1 * soft(px, 4.2, 1.2 + e) * soft(pz - .3, .8, .5 + e) / (1 + rough * 2);
            l += .9 * soft(px, 5, 1 + e) * soft(pz + 5.5, .8, .4 + e) / (1 + rough * 2);
        }
        if (z > .05) { double k = 8 / z; l += .5 * soft(x * k, 7, 1.5 + e) * soft(y * k - 2.4, .55, .25 + e) / (1 + rough * 2); }
        for (int s = -1; s <= 1; s += 2) if (x * s > .05) { double k = 7 / (x * s); l += .8 * soft(z * k, 3.5, 1 + e) * soft(y * k - 2.6, .9, .4 + e) / (1 + rough * 2); }
        return l;
    }

    static final class Ray { final Hit h = new Hit(); double r, g, b; double nx, ny, nz, t; }

    /** Where the car is: turned by yaw, then moved towards the camera. */
    static final class Pose { double lit = 1, c, s, z, roll, steer, lamps, cx, cy, cz, tx, ty, tz, zoom; }

    static double at(Pose p, double x, double y, double z, Hit h) { double wz = z - p.z; car(x * p.c + wz * p.s, y, -x * p.s + wz * p.c, p.roll, p.steer, h); return h.d; }

    /** Distance to what is hit, or -1. */
    static double march(Pose p, double ox, double oy, double oz, double dx, double dy, double dz, double far, Hit h) {
        // Nothing outside this ball.
        double bx = ox, by = oy - .95, bz = oz - p.z, b = bx * dx + by * dy + bz * dz, c = bx * bx + by * by + bz * bz - 2.55 * 2.55, q = b * b - c;
        if (q < 0) return -1;
        q = Math.sqrt(q);
        double t = Math.max(0.002, -b - q), end = Math.min(far, -b + q);
        for (int i = 0; i < 160 && t < end; i++) { double d = at(p, ox + dx * t, oy + dy * t, oz + dz * t, h); if (d < .0006 * Math.max(1, t * .5)) return t; t += d * .85; }
        return -1;
    }

    static void normal(Pose p, double x, double y, double z, Ray r, Hit h) {
        double e = .0012, a = at(p, x + e, y - e, z - e, h), b = at(p, x - e, y - e, z + e, h), c = at(p, x - e, y + e, z - e, h), d = at(p, x + e, y + e, z + e, h);
        double nx = a - b - c + d, ny = -a - b + c + d, nz = -a + b - c + d, l = len(nx, ny, nz);
        r.nx = nx / l; r.ny = ny / l; r.nz = nz / l;
    }

    static double open(Pose p, double x, double y, double z, double nx, double ny, double nz, Hit h) {
        double o = 0, w = 1;
        for (int i = 1; i <= 5; i++) { double d = .05 * i * i * .5 + .01; o += (d - Math.max(0, at(p, x + nx * d, y + ny * d, z + nz * d, h))) * w; w *= .6; }
        return clamp(1 - 1.5 * o, 0, 1);
    }

    static final double[] TEAL = {.0075, .043, .058};

    /** Colour of a point of the car seen along d. */
    static void shade(Pose p, double x, double y, double z, double dx, double dy, double dz, int m, Ray r, Hit h) {
        normal(p, x, y, z, r, h);
        double nx = r.nx, ny = r.ny, nz = r.nz, wz = z - p.z;
        double cx = x * p.c + wz * p.s, cy = y, cz = -x * p.s + wz * p.c, a = Math.abs(cz), kx = nx * p.c + nz * p.s, kz = (-nx * p.s + nz * p.c) * (cz < 0 ? -1 : 1);
        double R = .012, G = .012, B = .013, f0 = .04, rough = .5, glowR = 0, glowG = 0, glowB = 0, metal = 0;
        double ao = open(p, x, y, z, nx, ny, nz, h);
        boolean paint = m == PAINT || m == MIRROR, glass = false;
        if (paint) { R = TEAL[0]; G = TEAL[1]; B = TEAL[2]; f0 = .055; rough = .03; }
        if (m == PAINT) {
            boolean front = kx < -.35 && cx < -1.6;
            // Lines between the panels.
            if (kz > .6 && cy > .5 && cy < 1.19 && cx > -.9) { for (double l : new double[] {-.79, .3, 1.03}) if (Math.abs(cx - l) < .005) ao *= .12; }
            if (kz > .6 && cx > -1.75 && cx < -.79 && Math.abs(cy - 1.085) < .004) ao *= .2;
            if (ny > .7 && cx < -1.0 && (Math.abs(a - .74) < .004)) ao *= .25;
            if (ny > .5 && cx > -1.06 && cx < -.8) { R = G = B = .008; f0 = .03; rough = .6; }
            if (cy < .47 && !(front && cy > .4)) { R = G = B = .01; f0 = .04; rough = .5; }
            if (kz > .6 && Math.abs(cx + .93) < .05 && Math.abs(cy - 1.04) < .018) { R = .5; G = .14; B = .01; glowR = .25; glowG = .06; }
            // Head lamps, round the corner.
            double top = 1.025 - .03 * step(-1.9, -1.55, cx), bottom = .79 + .1 * step(.6, .87, a) + .1 * step(-1.85, -1.55, cx);
            if (cx < -1.52 && a > .575 && cy > bottom && cy < top && kx < .3) {
                double edge = Math.min(Math.min(a - .575, cy - bottom), Math.min(top - cy, cx < -1.5 ? -1.52 - cx : 1));
                R = G = B = .10; f0 = .1; rough = .02;
                double q1 = len(cy - .9, a - .665), q2 = len((cy - .915) * 1.1, a - .79);
                double on = p.lamps;
                double glow = 4.6 * step(.062, .03, q1) + 1.1 * step(.05, .03, q2) + .16;
                if (q1 > .062 && q1 < .072 || q2 > .05 && q2 < .057) { R = G = B = .35; }
                glowR = glow * on; glowG = glow * on * .97; glowB = glow * on * .92;
                if (edge < .012) { R = G = B = .02; glowR = glowG = glowB = 0; }
                if (cy < bottom + .034 && cy > bottom + .014) { glowR = glowG = 3.2 * on; glowB = 3.3 * on; }
            }
            // Fog lamps.
            if (front) {
                double q = len(cy - .565, (a - .705) * .9), pod = box(cy - .565, a - .705 - (cy - .565) * .5, .068, .1, .03);
                if (pod < 0) { R = G = B = .012; f0 = .04; rough = .3; }
                if (q < .042) { double g = 4.5 * p.lamps * step(.042, .02, q) + .15 * p.lamps; R = G = B = .3; glowR = g; glowG = g * .95; glowB = g * .85; }
                if (cy > 1.012 && cy < 1.03 && a < .56) { R = G = B = .5; f0 = .6; metal = 1; rough = .05; }
            }
            if (cx > 1.8 && a > .68 && cy > .86) { R = .25; G = B = .01; f0 = .08; rough = .05; glowR = .5; glowG = .01; glowB = .015; }
        } else if (m == ROOFED) {
            R = G = B = .009; f0 = .05; rough = .06;
            double half = cabinHalf(cy);
            if (kz > .7) {
                double left = -.8 + (cy - 1.17) * 1.0;
                glass = cy > 1.225 && cy < 1.625 && (cx > left && cx < .27 || cx > .345 && cx < .99 || cx > 1.085 && cx < 1.75 - (cy - 1.2) * .12);
                if (glass && cx > left && cx < left + .02) glass = false;
                if (cx > 1.86 && cy < 1.35) { R = .25; G = B = .01; glowR = .5; glowG = .01; glowB = .015; }
            } else if (kx < -.4) glass = cy > 1.2 && cy < 1.67 && a < half - .075;
            else if (kx > .6) glass = cy > 1.25 && cy < 1.62 && a < half - .12;
            // The pillars beside the windscreen have the colour of the body.
            if (!glass && cy < 1.70 && (kx < -.35 && a > half - .075 || kz > .5 && cx < -.8 + (cy - 1.17) * 1.0 + .02)) { R = TEAL[0]; G = TEAL[1]; B = TEAL[2]; }
            if (glass) { R = .006; G = .009; B = .011; f0 = .09; rough = .01; }
        } else if (m == TYRE) { R = G = B = .013; f0 = .03; rough = .8; }
        else if (m == RIM) { R = G = B = .03; f0 = .16; rough = .12; metal = .4; }
        else if (m == CHROME) { R = G = B = .1; f0 = .75; rough = .05; metal = 1; }
        else if (m == STEEL) { R = G = B = .13; f0 = .35; rough = .3; metal = .6; }
        else if (m == HOLE) { R = G = B = .003; f0 = .01; rough = .8; }
        else if (m == PLATE) { R = G = B = .01; f0 = .05; rough = .1; if (Math.abs(cy - .475) > .048 || a > .24) { R = G = B = .2; } }
        else if (m == SPARE) { R = G = B = .012; f0 = .05; rough = .15; }
        // Broad light from above and in front, and a little from behind.
        double lit = 2.6 * Math.max(0, .1 * nx + .82 * ny + .56 * nz) + .55 * Math.max(0, .35 * ny - .93 * nz) + .5 * Math.max(0, nz) + .22 * (1 + ny);
        double c = -(dx * nx + dy * ny + dz * nz), rx = dx + 2 * c * nx, ry = dy + 2 * c * ny, rz = dz + 2 * c * nz;
        double fr = f0 + (1 - f0) * Math.pow(1 - clamp(c, 0, 1), 5) * (1 - rough * .8), mirror = studio(rx, ry, rz, rough) * step(-.25, .1, ry + .15) * (.35 + .65 * ao);
        double fl = paint ? .5 * Math.pow(clamp(.1 * (nx + 0) + .82 * ny + .56 * nz, 0, 1), 12) : 0;
        if (paint) lit *= mix(.5, 1.15, step(.4, 1.15, cy)) * (1 + .5 * step(.03, 0, Math.abs(cy - .735)) * step(.5, .8, kz)); // Deeper towards the floor, with a crease along the doors.
        lit *= p.lit; fl *= p.lit; mirror *= p.lit;
        if (glass) mirror *= .12 + .75 * step(1.15, 1.75, cy) * step(1.1, -.2, Math.abs(x) * .9);
        r.r = R * (lit + fl) * ao * (1 - metal * .5) + fr * mirror + glowR;
        r.g = G * (lit + fl) * ao * (1 - metal * .5) + fr * mirror * 1.01 + glowG;
        r.b = B * (lit + fl) * ao * (1 - metal * .5) + fr * mirror * 1.04 + glowB;
    }

    static void trace(Pose p, double ox, double oy, double oz, double dx, double dy, double dz, Ray r) {
        Hit h = r.h;
        r.r = r.g = r.b = 0;
        if (at(p, ox, oy, oz, h) < .01) return; // Inside it: black.
        double floor = dy < -.0001 ? -oy / dy : 1e9, t = march(p, ox, oy, oz, dx, dy, dz, Math.min(40, floor), h);
        if (t > 0) { shade(p, ox + dx * t, oy + dy * t, oz + dz * t, dx, dy, dz, h.m, r, h); return; }
        if (floor > 40) return;
        double x = ox + dx * floor, z = oz + dz * floor, wz = z - p.z, away = len(x, wz * 1.2);
        double near = open(p, x, .001, z, 0, 1, 0, h), fade = step(6.0, 1.2, away);
        double base = .016 * fade * fade * near;
        // What the lamps throw on the floor.
        double cx = x * p.c + wz * p.s, cz = -x * p.s + wz * p.c, ahead = -cx - 2.0, pool = 0;
        if (ahead > 0) pool = p.lamps * .11 * step(0, .8, ahead) * Math.exp(-ahead * .8) * step(3.4, 1.2, ahead) * Math.exp(-Math.pow(cz / (.75 + ahead * .28), 2));
        double r0 = base + pool, g0 = base * 1.05 + pool * .97, b0 = base * 1.15 + pool * .92;
        double k = (.05 + .5 * Math.pow(1 + dy, 4)) * step(5, 1.5, away), m = march(p, x, .002, z, dx, -dy, dz, 12, h);
        if (m > 0) { shade(p, x + dx * m, -dy * m, z + dz * m, dx, -dy, dz, h.m, r, h); double lo = Math.exp(-(-dy * m) * .9); r0 += r.r * k * lo; g0 += r.g * k * lo; b0 += r.b * k * lo; }
        r.r = r0; r.g = g0; r.b = b0;
    }

    // ---- The scene over time ----
    static final double TURN = 2.0, GO = 1.6, END = 3.0;
    static double ease(double t) { t = clamp(t, 0, 1); return t * t * t * (t * (t * 6 - 15) + 10); }

    static Pose pose(double t, double lamps) {
        Pose p = new Pose();
        double yaw = Math.PI / 2 * ease(t / TURN), go = clamp((t - GO) / (END - GO), 0, 1), s = 7.0 * Math.pow(go, 2.3);
        p.c = Math.cos(yaw); p.s = -Math.sin(yaw);
        p.z = s; p.roll = -(s + 1.4 * ease(t / TURN)) / .365; p.steer = .42 * Math.sin(Math.PI * clamp(t / TURN, 0, 1));
        p.lamps = lamps; p.lit = 1 - .93 * step(3.0, 5.5, s); // It leaves the light as it comes close.
        p.cx = 0; p.cy = mix(1.12, .92, ease(go * 1.3)); p.cz = 7.6;
        p.tx = 0; p.ty = mix(.80, .86, ease(t / TURN)); p.tz = 0;
        p.zoom = mix(2.18, 2.5, ease(t / TURN) * (1 - .3 * go));
        return p;
    }

    static double film(double v) { v *= 1.15; return Math.pow(clamp(v * (2.51 * v + .03) / (v * (2.43 * v + .59) + .14), 0, 1), 1 / 2.2); }

    static BufferedImage frame(double t, double lamps, int W, int H, int n, double shutter) {
        double[][] px = new double[H][W * 3];
        IntStream.range(0, H).parallel().forEach(j -> {
            Ray r = new Ray();
            java.util.SplittableRandom rnd = new java.util.SplittableRandom(j * 7919L + 17);
            Pose[] ps = new Pose[n * n];
            for (int i = 0; i < ps.length; i++) ps[i] = pose(t + shutter * (((i * 7) % ps.length + .5) / ps.length - .5), lamps);
            int[] order = new int[n * n];
            for (int i = 0; i < order.length; i++) order[i] = n == 4 ? new int[] {1, 7, 8, 14, 0, 2, 3, 4, 5, 6, 9, 10, 11, 12, 13, 15}[i] : i;
            for (int i = 0; i < W; i++) {
              double lo = 9, hi = 0, sr = 0, sg = 0, sb = 0;
              int took = 0;
              for (int s : order) {
                // Four looks are enough where they agree.
                if (n == 4 && took == 4 && hi - lo < .012) break;
                Pose p = ps[s];
                double u = (i + (s % n + rnd.nextDouble()) / n - W / 2.0) / (W / 2.0), v = -(j + (s / n + rnd.nextDouble()) / n - H / 2.0) / (W / 2.0);
                double fy = p.ty - p.cy, fz = p.tz - p.cz, l = len(fy, fz); fy /= l; fz /= l;
                double dx = u, dy = fy * p.zoom + v * -fz, dz = fz * p.zoom + v * fy;
                l = len(dx, dy, dz);
                trace(p, p.cx, p.cy, p.cz, dx / l, dy / l, dz / l, r);
                sr += Math.min(r.r, 9); sg += Math.min(r.g, 9); sb += Math.min(r.b, 9); took++;
                double seen = film(r.r * .3 + r.g * .6 + r.b * .1);
                lo = Math.min(lo, seen); hi = Math.max(hi, seen);
              }
              px[j][i * 3] = sr / took; px[j][i * 3 + 1] = sg / took; px[j][i * 3 + 2] = sb / took;
            }
        });
        glow(px, W, H);
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) {
            double ex = Math.min(i, W - 1 - i) / (W * .07), ey = Math.min(j, H - 1 - j) / (H * .07), v = 1;
            v = mix(step(0, 1, ex) * step(0, 1, ey), 1, step(.38, .73, (t - GO) / (END - GO))); // Melts into the black around it.
            int c = 0;
            for (int k = 0; k < 3; k++) c = c << 8 | (int) (film(px[j][i * 3 + k]) * v * 255 + .5);
            im.setRGB(i, j, c);
        }
        return im;
    }

    /** Light spills over around the lamps. */
    static void glow(double[][] px, int W, int H) {
        for (double size : new double[] {.006, .022, .07}) {
            int r = Math.max(1, (int) (W * size));
            double[][] b = new double[H][W * 3];
            for (int j = 0; j < H; j++) for (int i = 0; i < W * 3; i++) b[j][i] = Math.max(0, px[j][i] - 1.0);
            for (int pass = 0; pass < 3; pass++) { b = blur(b, W, H, r, true); b = blur(b, W, H, r, false); }
            double k = size < .01 ? .3 : size < .03 ? .3 : .3;
            for (int j = 0; j < H; j++) for (int i = 0; i < W * 3; i++) px[j][i] += b[j][i] * k;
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

    static final int FPS = 30, COUNT = 88;

    /** MakeFilm shoot <folder> <width> <samples> <first> <step>: every step-th picture as a PNG. Picture 0 is the side with its lamps off, 1 the same with them on. */
    static void shoot(String[] s) throws Exception {
        int W = Integer.parseInt(s[2]), H = W * 31 / 60, n = Integer.parseInt(s[3]);
        for (int i = Integer.parseInt(s[4]); i < COUNT; i += Integer.parseInt(s[5])) {
            File f = new File(s[1], String.format("%03d.png", i));
            if (!f.exists()) ImageIO.write(frame(Math.max(0, i - 1) / (double) FPS, i == 0 ? .0 : 1, W, H, n, i < 2 ? 0 : .6 / FPS), "png", f);
        }
    }

    /** MakeFilm pack <folder> <file> <quality>: the pictures as JPEGs in one file: how many, where each ends, then all of them. */
    static void pack(String[] s) throws Exception {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(new FileOutputStream(s[2]));
        out.writeInt(COUNT);
        for (int i = 0; i < COUNT; i++) {
            ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam q = w.getDefaultWriteParam();
            q.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); q.setCompressionQuality(Float.parseFloat(s[3]));
            ((javax.imageio.plugins.jpeg.JPEGImageWriteParam) q).setOptimizeHuffmanTables(true);
            try (javax.imageio.stream.ImageOutputStream o = ImageIO.createImageOutputStream(all)) { w.setOutput(o); w.write(null, new IIOImage(ImageIO.read(new File(s[1], String.format("%03d.png", i))), null, null), q); }
            w.dispose();
            out.writeInt(all.size());
        }
        all.writeTo(out);
        out.close();
        System.out.println(new File(s[2]).length() + " bytes");
    }

    /** MakeFilm look <file.png> <width> <samples> <time>... : a few moments under each other. */
    public static void main(String[] s) throws Exception {
        if (s[0].equals("shoot")) { shoot(s); return; }
        if (s[0].equals("pack")) { pack(s); return; }
        int W = Integer.parseInt(s[2]), H = W * 31 / 60, n = Integer.parseInt(s[3]);
        long began = System.currentTimeMillis();
        int k = s.length - 4, cols = k > 1 ? 2 : 1;
        BufferedImage all = new BufferedImage(W * cols, H * ((k + cols - 1) / cols), BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < k; i++) all.getGraphics().drawImage(frame(Double.parseDouble(s[4 + i]), 1, W, H, n, 0), i % cols * W, i / cols * H, null);
        ImageIO.write(all, "png", new File(s[1]));
        System.out.println(System.currentTimeMillis() - began + " ms");
    }
}
