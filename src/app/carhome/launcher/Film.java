package app.carhome.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;

/**
 * The welcome film: the driver's own picture if there is one, then a car from the side that turns to the front and drives past the screen, into black.
 * A thread of its own opens the pictures just before they are due. A slow display shows fewer of them, never a slower film.
 */
final class Film extends View {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF place = new RectF(0, 0, 0, 0);
    private final File own;
    private final String greeting, wish;
    private final Typeface large, small;
    /** All pictures as JPEGs after each other, and where each one ends. */
    private byte[] film;
    private int[] ends;
    private Bitmap picture, dark, lit;
    private volatile Bitmap shown;
    /** Set once everything is ready and the clock runs. */
    private volatile Logic.Reel reel;
    private volatile long began;
    private volatile boolean over;

    /** started tells how long it will take; failed runs when this display can't play it. */
    Film(Context c, File own, String greeting, String wish, Typeface large, Typeface small, java.util.function.LongConsumer started, Runnable failed) {
        super(c);
        this.own = own;
        this.greeting = greeting;
        this.wish = wish;
        this.large = large;
        this.small = small;
        ink.setColor(Color.WHITE);
        ink.setTextAlign(Paint.Align.CENTER);
        Thread t = new Thread(() -> {
            try {
                load();
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                main.post(() -> { if (!over) failed.run(); });
                return;
            }
            Logic.Reel r = new Logic.Reel(picture != null);
            main.post(() -> {
                if (over) return;
                began = SystemClock.uptimeMillis();
                reel = r;
                started.accept(r.end);
                invalidate();
            });
            try { play(r); } catch (InterruptedException | RuntimeException | OutOfMemoryError e) { /* The picture stands still, and the film ends in time all the same. */ }
        }, "film");
        t.setDaemon(true);
        t.start();
    }

    static File picture(Context c) { return new File(c.getFilesDir(), "opening.jpg"); }

    void stop() { over = true; }

    boolean ready() { return reel != null; }

    private void load() throws IOException {
        try (DataInputStream in = new DataInputStream(getResources().openRawResource(R.raw.film))) {
            ends = new int[in.readInt()];
            for (int i = 0; i < ends.length; i++) ends[i] = in.readInt();
            film = new byte[ends[ends.length - 1]];
            in.readFully(film);
        }
        if (ends.length != Logic.Reel.PICTURES) throw new IOException("Another film");
        dark = open(0, null);
        lit = open(1, null);
        if (own.exists()) picture = BitmapFactory.decodeFile(own.getPath());
    }

    private Bitmap open(int n, Bitmap again) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inMutable = true;
        o.inSampleSize = 1;
        o.inBitmap = again;
        int from = n == 0 ? 0 : ends[n - 1];
        Bitmap b = BitmapFactory.decodeByteArray(film, from, ends[n] - from, o);
        if (b == null) throw new IOException("Can't open picture " + n);
        return b;
    }

    private void play(Logic.Reel r) throws InterruptedException {
        // Four take turns, so none changes while the screen still reads it.
        Bitmap[] b = new Bitmap[4];
        for (int last = 1, i = 0; !over; ) {
            int next = reel == null ? 1 : r.picture(SystemClock.uptimeMillis() - began + 20);
            if (next >= ends.length) return;
            if (next == last) { Thread.sleep(5); continue; }
            try { b[i] = open(next, b[i]); } catch (IOException e) { return; }
            shown = b[i];
            last = next;
            i = (i + 1) % b.length;
        }
    }

    @Override protected void onDraw(Canvas c) {
        Logic.Reel r = reel;
        if (r == null) return;
        long t = SystemClock.uptimeMillis() - began;
        int w = getWidth(), h = getHeight();
        if (t < r.side) draw(c, picture, w, h, 0, 1 + .03f * t / r.side, r.opening(t));
        else if (t < r.turn) {
            if (r.lamps(t) < 1) draw(c, dark, w, h, 0, 1, r.dawn(t));
            draw(c, lit, w, h, 0, 1, r.lamps(t));
        } else if (t < r.gone) draw(c, shown == null ? lit : shown, w, h, r.fill(t), 1, 1);
        if (r.words(t) > 0) {
            // On the floor in front of the car.
            float high = Math.min(h, w * 31 / 60f), y = (h - high) / 2 + high * .9f, size = 62 * Math.min(h / 660f, w / 900f);
            line(c, greeting, large, size, w, y, r.words(t));
            line(c, wish, small, size * .5f, w, y + size * .72f, r.words(t) * .75f);
        }
        if (t < r.end && !over) postInvalidateOnAnimation();
    }

    /** fill 0 shows all of the picture, 1 leaves no edge of the screen black. */
    private void draw(Canvas c, Bitmap b, int w, int h, float fill, float zoom, float light) {
        if (light <= 0) return;
        float k = Logic.Reel.scale(b.getWidth(), b.getHeight(), w, h, fill) * zoom, x = b.getWidth() * k / 2, y = b.getHeight() * k / 2;
        place.set(w / 2f - x, h / 2f - y, w / 2f + x, h / 2f + y);
        paint.setAlpha(Math.round(255 * light));
        c.drawBitmap(b, null, place, paint);
    }

    private void line(Canvas c, String s, Typeface face, float size, int w, float y, float light) {
        ink.setTypeface(face);
        ink.setTextSize(size);
        float wide = ink.measureText(s);
        if (wide > w * .92f) ink.setTextSize(size * w * .92f / wide);
        ink.setAlpha(Math.round(255 * light));
        c.drawText(s, w / 2f, y, ink);
    }
}
