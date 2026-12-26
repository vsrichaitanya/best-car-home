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
 * The welcome film: a photo of a car, the room gets dark, the car switches on its lamps, turns to the front and drives past the screen, into black.
 * A thread of its own opens the pictures just before they are due. A slow display shows fewer of them, never a slower film.
 */
final class Film extends View {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF place = new RectF(0, 0, 0, 0);
    private final String greeting, name, wish;
    private final Typeface large, small;
    /** All pictures as JPEGs after each other, and where each one ends. */
    private byte[] film;
    private int[] ends;
    private Bitmap photo, dark, lit;
    private volatile Bitmap shown;
    /** Everything is loaded and the clock runs. */
    private volatile boolean ready;
    private volatile long began;
    private volatile boolean over;

    /** started tells how long it will take; failed runs when this display can't play it. */
    Film(Context c, String greeting, String name, String wish, Typeface large, Typeface small, java.util.function.LongConsumer started, Runnable failed) {
        super(c);
        this.greeting = greeting;
        this.name = name;
        this.wish = wish;
        this.large = large;
        this.small = small;
        ink.setColor(Color.WHITE);
        ink.setTextAlign(Paint.Align.CENTER);
        Thread t = new Thread(() -> {
            try {
                load(c);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                main.post(() -> { if (!over) failed.run(); });
                return;
            }
            main.post(() -> {
                if (over) return;
                began = SystemClock.uptimeMillis();
                ready = true;
                started.accept(Logic.Reel.END);
                invalidate();
            });
            try { play(); } catch (InterruptedException | RuntimeException | OutOfMemoryError e) { /* The picture stands still, and the film ends in time all the same. */ }
        }, "film");
        t.setDaemon(true);
        t.start();
    }

    void stop() { over = true; }

    boolean ready() { return ready; }

    private void load(Context c) throws IOException {
        new File(c.getFilesDir(), "opening.jpg").delete(); // From a version that showed a picture of the driver's here.
        try (DataInputStream in = new DataInputStream(getResources().openRawResource(R.raw.film))) {
            ends = new int[in.readInt()];
            for (int i = 0; i < ends.length; i++) ends[i] = in.readInt();
            film = new byte[ends[ends.length - 1]];
            in.readFully(film);
        }
        if (ends.length != Logic.Reel.PICTURES) throw new IOException("Another film");
        photo = open(0, null);
        dark = open(1, null);
        lit = open(2, null);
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

    private void play() throws InterruptedException {
        // Four take turns, so none changes while the screen still reads it.
        Bitmap[] b = new Bitmap[4];
        for (int last = 2, i = 0; !over; ) {
            int next = !ready ? 2 : Logic.Reel.picture(SystemClock.uptimeMillis() - began + 20);
            if (next >= ends.length) return;
            if (next == last) { Thread.sleep(5); continue; }
            try { b[i] = open(next, b[i]); } catch (IOException e) { return; }
            shown = b[i];
            last = next;
            i = (i + 1) % b.length;
        }
    }

    @Override protected void onDraw(Canvas c) {
        if (!ready) return;
        long t = SystemClock.uptimeMillis() - began;
        int w = getWidth(), h = getHeight();
        float k = Logic.Reel.scale(t, w, h);
        if (t < Logic.Reel.TURN) {
            float zoom = Logic.Reel.zoom(t);
            if (Logic.Reel.lamps(t) < 1) draw(c, dark, w, h, k * zoom, Logic.Reel.dark(t));
            draw(c, lit, w, h, k * zoom, Logic.Reel.lamps(t));
            draw(c, photo, w, h, k * zoom, Logic.Reel.photo(t));
        } else if (t < Logic.Reel.GONE) draw(c, shown == null ? lit : shown, w, h, k, 1);
        float light = Logic.Reel.words(t);
        if (light > 0) {
            // In the dark beside the car, and below it on an upright screen.
            boolean upright = h > w;
            float size = upright ? w / 11f : 84 * k, wide = upright ? w * .9f : 660 * k, x = upright ? w / 2f : w / 2f - 482 * k, y = upright ? h / 2f + 500 * k + size : h / 2f - 20 * k;
            if (name.isEmpty()) line(c, greeting, large, size, wide, x, y, light);
            else {
                line(c, greeting, small, size * .6f, wide, x, y - size * 1.05f, light * .8f);
                line(c, name, large, size * 1.25f, wide, x, y + size * .1f, light);
            }
            line(c, wish, small, size * .5f, wide, x, y + size * .95f, light * .75f);
        }
        if (t < Logic.Reel.END && !over) postInvalidateOnAnimation();
    }

    /** In the middle. k is how large a pixel of the photo gets; every picture is as wide as that. */
    private void draw(Canvas c, Bitmap b, int w, int h, float k, float light) {
        if (light <= 0) return;
        float x = Logic.Reel.WIDE * k / 2, y = x * b.getHeight() / b.getWidth();
        place.set(w / 2f - x, h / 2f - y, w / 2f + x, h / 2f + y);
        paint.setAlpha(Math.round(255 * light));
        c.drawBitmap(b, null, place, paint);
    }

    private void line(Canvas c, String s, Typeface face, float size, float most, float x, float y, float light) {
        ink.setTypeface(face);
        ink.setTextSize(size);
        float wide = ink.measureText(s);
        if (wide > most) ink.setTextSize(size * most / wide);
        ink.setAlpha(Math.round(255 * light));
        c.drawText(s, x, y, ink);
    }
}
