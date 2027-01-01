package app.carhome.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

/** The picture when the display starts: the car appears, its headlights blink, it goes dark, and the home screen shows. */
final class Opening extends View {
    /** The size of the picture in its own units, and the part of it that has the headlights. */
    private static final float WIDE = 663, HIGH = 255, LAMPS_X = 280, LAMPS_Y = 80, LAMPS_W = 250, LAMPS_H = 80;
    /** Where the words stand in it. */
    private static final float LEFT = 13.3f, ROOM = 233.3f, NAME = 110, LINE = 120.7f, WORDS = 139.3f;
    private static final int INK = 0xFF07090B;

    private final Bitmap car, lit;
    private final String name;
    private final Runnable done;
    /** Whether it can be seen yet: a display that is still starting may have its own logo on top. */
    private final java.util.function.BooleanSupplier ready;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Typeface large = Typeface.create("sans-serif-condensed", Typeface.BOLD), small = Typeface.create("sans-serif", Typeface.BOLD);
    private long first = -1, last, at;
    private boolean ended, going;

    private Opening(Context c, Bitmap car, Bitmap lit, String name, java.util.function.BooleanSupplier ready, Runnable done) {
        super(c);
        this.car = car;
        this.lit = lit;
        this.name = name;
        this.ready = ready;
        this.done = done;
        setContentDescription("Skip");
        setOnClickListener(v -> end());
    }

    /** Null if this display can't read the pictures. */
    static Opening of(Context c, String name, java.util.function.BooleanSupplier ready, Runnable done) {
        try {
            Bitmap car = read(c, R.raw.start), lit = read(c, R.raw.start_lit);
            return car == null || lit == null ? null : new Opening(c, car, lit, name, ready, done);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap read(Context c, int which) throws IOException {
        try (InputStream in = c.getResources().openRawResource(which)) { return BitmapFactory.decodeStream(in); }
    }

    /** How far it is. Only what was drawn counts, because a display that starts stands still now and then. */
    long time() { return at; }

    boolean drawn() { return first >= 0; }

    private void tick() {
        long now = SystemClock.uptimeMillis();
        if (first < 0) first = last = now;
        at += Math.min(now - last, 100);
        last = now;
        // The car stays in view until the headlights can be seen too.
        if (!going && at >= Logic.Reel.WAIT) {
            going = ready.getAsBoolean() || now - first > 12000;
            if (!going) at = Logic.Reel.WAIT;
        }
    }

    private void end() {
        if (ended) return;
        ended = true;
        post(done);
    }

    @Override protected void onDraw(Canvas c) {
        tick();
        long t = time();
        draw(c, getWidth(), getHeight(), t);
        if (t >= Logic.Reel.END) end(); else postInvalidateOnAnimation();
    }

    void draw(Canvas c, int w, int h, long t) {
        if (t < Logic.Reel.HOME) picture(c, w, h, Logic.Reel.lamps(t));
        fill(0xFF000000, Logic.Reel.dark(t));
        c.drawRect(0, 0, w, h, p);
    }

    private void fill(int colour, float alpha) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(colour);
        p.setAlpha(Math.round(255 * alpha));
    }

    private void picture(Canvas c, int w, int h, float lamps) {
        // All of its width shows, and on very wide screens a little of its height is cut off.
        float k = Math.min(w / WIDE, h / HIGH * 1.06f), x = (w - WIDE * k) / 2, y = (h - HIGH * k) / 2;
        fill(0xFF000000, 1);
        c.drawRect(0, 0, w, h, p);
        fill(0xFF000000, 1);
        c.drawBitmap(car, null, new RectF(x, y, x + WIDE * k, y + HIGH * k), p);
        if (lamps > 0) {
            p.setAlpha(Math.round(255 * lamps));
            c.drawBitmap(lit, null, new RectF(x + LAMPS_X * k, y + LAMPS_Y * k, x + (LAMPS_X + LAMPS_W) * k, y + (LAMPS_Y + LAMPS_H) * k), p);
        }
        // Where the screen is larger, the edges of the picture go on and fade away.
        int bw = car.getWidth(), bh = car.getHeight();
        if (y > 0) {
            edge(c, new Rect(0, 0, bw, 1), new RectF(0, 0, w, y + 1), 0, y + 1, 0, 0);
            edge(c, new Rect(0, bh - 1, bw, bh), new RectF(0, h - y - 1, w, h), 0, h - y - 1, 0, h);
        }
        if (x > 0) {
            edge(c, new Rect(0, 0, 1, bh), new RectF(0, y, x + 1, y + HIGH * k), x + 1, 0, 0, 0);
            edge(c, new Rect(bw - 1, 0, bw, bh), new RectF(w - x - 1, y, w, y + HIGH * k), w - x - 1, 0, w, 0);
        }
        c.save();
        c.translate(x, y);
        c.scale(k, k);
        words(c);
        c.restore();
    }

    private void edge(Canvas c, Rect of, RectF to, float x1, float y1, float x2, float y2) {
        fill(0xFF000000, 1);
        c.drawBitmap(car, of, to, p);
        p.setShader(new LinearGradient(x1, y1, x2, y2, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        c.drawRect(to.left, to.top, to.right, to.bottom, p);
        p.setShader(null);
    }

    private void words(Canvas c) {
        fill(INK, 1);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(large);
        float size = fit("Hi " + name, 50);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(size * .055f);
        c.drawText(("Hi " + name).trim(), LEFT, NAME, p);
        p.setStyle(Paint.Style.FILL);
        for (int d = -1; d < 2; d += 2) {
            float end = d < 0 ? LEFT : LEFT + ROOM, mid = LEFT + ROOM / 2 + d * ROOM * .04f;
            Path line = new Path();
            line.moveTo(end, LINE);
            line.lineTo(mid, LINE + 1);
            line.lineTo(mid, LINE + 1.4f);
            line.lineTo(end, LINE + 3);
            line.close();
            c.drawPath(line, p);
        }
        p.setTypeface(small);
        String words = "Fasten your seat belt, You are in real SUV.";
        fit(words, 20);
        c.drawText(words, LEFT, WORDS, p);
    }

    /** As large as the room allows. */
    private float fit(String s, float most) {
        p.setTextSize(100);
        float size = Math.min(most, 100 * ROOM / p.measureText(s));
        p.setTextSize(size);
        return size;
    }
}
