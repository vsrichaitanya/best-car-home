package app.carhome.launcher;

/** The colours of a theme, for the night or for the day. */
final class Palette {
    static final String[] NAME = {"Classic", "Midnight", "Mono", "Sport", "Sunset", "Aurora"};
    /** How round the corners of the panels are. */
    private static final int[] ROUND = {14, 20, 30, 4, 24, 24};
    /** By theme, night then day: the background from its top left to its bottom right, panel, line, ink, soft, accent, and what is written on the accent. */
    private static final int[][][] SET = {
        {{0xFF000000, 0xFF000000, 0xFF1A1415, 0xFF3A3032, 0xFFF6F0EE, 0xFFCBC0BC, 0xFFD6BC80, 0xFF000000},
         {0xFFC9CCC5, 0xFFC9CCC5, 0xFFE6E8E2, 0xFFC3C7BE, 0xFF17190D, 0xFF45483A, 0xFF55562A, 0xFFC9CCC5}},
        {{0xFF060A12, 0xFF060A12, 0xFF111B2C, 0xFF27364F, 0xFFF2F6FC, 0xFFB4C2D6, 0xFF7FB8FF, 0xFF06101F},
         {0xFFC4D0DF, 0xFFC4D0DF, 0xFFEAF0F7, 0xFFC2CEDC, 0xFF0E1A2B, 0xFF3B4B61, 0xFF1F5FA8, 0xFFFFFFFF}},
        {{0xFF000000, 0xFF000000, 0xFF1C1C1E, 0xFF38383A, 0xFFFFFFFF, 0xFFB8B8BD, 0xFFF2F2F2, 0xFF000000},
         {0xFFD9D9DC, 0xFFD9D9DC, 0xFFFFFFFF, 0xFFD4D4D8, 0xFF111111, 0xFF4A4A4F, 0xFF1C1C1E, 0xFFFFFFFF}},
        {{0xFF000000, 0xFF000000, 0xFF141414, 0xFF383838, 0xFFFFFFFF, 0xFFBDBDBD, 0xFFFF7A1A, 0xFF140800},
         {0xFFCFCFCF, 0xFFCFCFCF, 0xFFF2F2F2, 0xFFC8C8C8, 0xFF121212, 0xFF444444, 0xFFB84A00, 0xFFFFFFFF}},
        {{0xFF2A0F4A, 0xFFB5485A, 0xB8140A20, 0x40FFFFFF, 0xFFFFF6EF, 0xFFDCC8CC, 0xFFFFC07A, 0xFF2A1030},
         {0xFFFFD9B0, 0xFFF5A9B0, 0xCCFFF8F2, 0x30401020, 0xFF2C1228, 0xFF5C3F50, 0xFF9A3A4E, 0xFFFFFFFF}},
        {{0xFF041E2E, 0xFF0F6A62, 0xB8051519, 0x40FFFFFF, 0xFFF0FBF8, 0xFFB5D0CA, 0xFF78E8C8, 0xFF04201C},
         {0xFFBFE6E4, 0xFFA9CFE6, 0xCCF7FEFD, 0x300A2226, 0xFF0A2226, 0xFF35565A, 0xFF0A6A66, 0xFFFFFFFF}}};

    final boolean light;
    /** Sheet is the panel without anything showing through, for what opens on top of other panels. */
    final int round, bg, bgEnd, panel, sheet, line, dot, lit, ink, soft, accent, onAccent, alert, warn, warnInk, over;

    Palette(int theme, boolean light) {
        int t = theme < 0 || theme >= SET.length ? 0 : theme;
        int[] c = SET[t][light ? 1 : 0];
        this.light = light;
        round = ROUND[t];
        bg = c[0];
        bgEnd = c[1];
        panel = c[2];
        sheet = over(panel, over(bg & 0xFFFFFF | 0x80000000, bgEnd));
        line = c[3];
        ink = c[4];
        soft = c[5];
        accent = c[6];
        onAccent = c[7];
        dot = t > 0 ? soft & 0xFFFFFF | 0x59000000 : light ? 0xFFB0B4AA : 0xFF594E51;
        lit = t > 0 ? accent : light ? 0xFF5F5F2E : 0xFFE23642;
        // Warnings look the same in every theme.
        alert = light ? 0xFFB3141D : 0xFFC0222D;
        warn = light ? 0xFF8A4A00 : 0xFFF5B14C;
        warnInk = light ? 0xFFFFFFFF : 0xFF17120A;
        over = light ? 0xFFB3141D : 0xFFFF6B66;
    }

    int lowDots() { return light ? 0xFFB56A10 : warn; }

    /** What is seen when one colour lies over a solid one. */
    static int over(int top, int under) {
        int a = top >>> 24, r = 0xFF;
        for (int i = 16; i >= 0; i -= 8) r = r << 8 | ((top >> i & 255) * a + (under >> i & 255) * (255 - a) + 127) / 255;
        return r;
    }
}
