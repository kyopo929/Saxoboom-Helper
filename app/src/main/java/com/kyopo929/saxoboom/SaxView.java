package com.kyopo929.saxoboom;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

/** The character on screen. Asleep it's a still picture, apart from one slow breath every few seconds. */
final class SaxView extends View {
    static final int SLEEP = 0, AWAKE = 1, SOLO = 2;
    private static final long BREATH = 2600, REST = 7000;

    final Art art = new Art();
    private int mode = SLEEP;
    private boolean running = true;
    private long since;
    private final float dp;
    private final Runnable breathe = new Runnable() { @Override public void run() { since = SystemClock.uptimeMillis(); invalidate(); } };

    SaxView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        setMode(SLEEP);
    }

    int mode() { return mode; }
    void setMode(int m) {
        mode = m;
        art.asleep = m == SLEEP;
        since = SystemClock.uptimeMillis();
        setAlpha(m == SLEEP ? 0.85f : 1f);
        setContentDescription(m == SLEEP ? "Saxoboom, asleep. Tap for today" : "Saxoboom");
        removeCallbacks(breathe);
        invalidate();
    }
    void setAlert(boolean on) { if (art.alert != on) { art.alert = on; invalidate(); } }
    void setNinja(boolean on) { if (art.ninja != on) { art.ninja = on; invalidate(); } }
    /** Off while the screen is off: nothing is drawn and nothing is scheduled. */
    void setRunning(boolean on) { running = on; removeCallbacks(breathe); if (on) { since = SystemClock.uptimeMillis(); invalidate(); } }

    @Override protected void onDetachedFromWindow() { removeCallbacks(breathe); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis() - since;
        float unit = (mode == SLEEP ? 0.68f : 0.87f) * dp, turn = 0, sx = 1, sy = 1;
        boolean again = running;
        art.z = art.note = -1;
        art.blink = false;
        if (mode == SLEEP) {
            turn = 9;
            if (running && t < BREATH) {
                float p = t / (float) BREATH, b = (float) Math.sin(Math.PI * p);
                sx = 1 + 0.03f * b;
                sy = 1 - 0.035f * b;
                art.z = p;
            } else {
                again = false;
                if (running) { removeCallbacks(breathe); postDelayed(breathe, REST); }
            }
        } else {
            art.arm = 9 + 9 * (float) Math.sin(t / 130.0);
            art.blink = t % 3200 > 3060;
            if (mode == SOLO) {
                float s = (float) Math.sin(t / 145.0);
                turn = 11 * s;
                sy = 1 - 0.03f * Math.abs(s);
                art.note = (t % 1000) / 1000f;
            }
        }
        c.save();
        c.translate(getWidth() / 2f, getHeight() - 6 * dp);
        c.rotate(turn);
        c.scale(unit * sx, unit * sy);
        c.translate(-65, -147);
        art.draw(c);
        c.restore();
        if (again) postInvalidateOnAnimation();
    }
}
