package com.kyopo929.saxoboom;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Keeps Saxoboom on the screen: naps, wakes up when something is due, answers taps, checks Tally. */
public class Buddy extends Service {
    static Buddy self;
    private static final long CHECK_EVERY = 30 * 60000L, IGNORED = 20000L;
    private static final String AWAY_BACK = "back";

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }
    static void start(Context c) {
        if (!allowed(c) || !new Store(c).on()) return;
        try { c.startForegroundService(new Intent(c, Buddy.class)); } catch (RuntimeException e) { /* Android said not now; the next alarm or opening the app tries again */ }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final Solo solo = new Solo();
    Store store;
    private WindowManager wm;
    private SaxView view;
    private WindowManager.LayoutParams at;
    private View sentinel;
    private Bubble bubble;
    private Store.Wake current;
    private ValueAnimator move;
    private float dp, feetX, feetY;   // where it stands, in pixels
    private boolean fullScreen, syncing, dragging;
    private long closedAt, tried;     // when a tap elsewhere closed the bubble; when Tally was last asked
    String newer = "";
    private final Runnable ignored = this::ignore, backToSleep = this::settle;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        store = new Store(this);
        dp = getResources().getDisplayMetrics().density;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        NotificationChannel ch = new NotificationChannel("on", "Saxoboom is on", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, notice());
        if (!allowed(this) || !store.on()) { stopSelf(); return START_NOT_STICKY; }
        if (view == null) appear();
        if (i != null && AWAY_BACK.equals(i.getAction())) { store.set("away", 0L); refresh(); }
        tick();
        sync(null);
        return START_STICKY;
    }

    private Notification notice() {
        boolean away = store.awayUntil() > System.currentTimeMillis();
        Notification.Builder b = new Notification.Builder(this, "on").setSmallIcon(R.drawable.ic_sax).setContentTitle(away ? "Saxoboom is away" : "Saxoboom is napping")
            .setOngoing(true).setShowWhen(false).setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (away) b.addAction(new Notification.Action.Builder(null, "Call back", PendingIntent.getForegroundService(this, 3, new Intent(this, Buddy.class).setAction(AWAY_BACK), PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }

    /* ---------- on the screen ---------- */
    private void appear() {
        self = this;
        view = new SaxView(this);
        view.setNinja(store.ninja());
        view.setAlert(store.p.getBoolean("alert", false));
        at = params(false);
        home();
        place();
        touches();
        wm.addView(view, at);
        // A line one pixel wide and the height of the screen: Android tells it when an app goes full screen
        sentinel = new View(this);
        WindowManager.LayoutParams s = params(false);
        s.width = 1;
        s.height = WindowManager.LayoutParams.MATCH_PARENT;
        s.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (Build.VERSION.SDK_INT >= 30) {
            s.setFitInsetsTypes(0);
            sentinel.setOnApplyWindowInsetsListener((v, in) -> { setFullScreen(!in.isVisible(WindowInsets.Type.statusBars())); return in; });
        }
        wm.addView(sentinel, s);
        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(screen, f);
        refresh();
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean off = Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            if (view != null) view.setRunning(!off);
            if (off) return;
            if (System.currentTimeMillis() - store.p.getLong("synced", 0) > 10 * 60000) sync(null);
            main.postDelayed(Buddy.this::tick, 1200);
        }
    };

    static WindowManager.LayoutParams params(boolean typing) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            (typing ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }
    Point size() {
        Point p = new Point();
        if (Build.VERSION.SDK_INT >= 30) { android.graphics.Rect r = wm.getMaximumWindowMetrics().getBounds(); p.set(r.width(), r.height()); }
        else wm.getDefaultDisplay().getRealSize(p);
        return p;
    }
    private void home() {
        Point s = size();
        feetX = store.p.getFloat("x", 0.87f) * s.x;
        feetY = store.p.getFloat("y", 0.8f) * s.y;
    }
    /** Puts the window where the feet are, kept on the screen. Asleep the window is small, so it blocks few taps. */
    private void place() {
        Point s = size();
        boolean small = view.mode() == SaxView.SLEEP;
        at.width = Math.round((small ? 96 : 150) * dp);
        at.height = Math.round((small ? 112 : 158) * dp);
        feetX = Math.max(44 * dp, Math.min(s.x - 44 * dp, feetX));
        feetY = Math.max(150 * dp, Math.min(s.y - 30 * dp, feetY));
        at.x = Math.round(feetX - at.width / 2f);
        at.y = Math.round(feetY - at.height);
        if (view.isAttachedToWindow()) wm.updateViewLayout(view, at);
    }
    @Override public void onConfigurationChanged(Configuration c) { // turned, folded or unfolded
        super.onConfigurationChanged(c);
        if (view == null) return;
        dp = getResources().getDisplayMetrics().density;
        stopMove();
        home();
        place();
        if (bubble != null) bubble.place(at);
    }
    private void setFullScreen(boolean on) { if (fullScreen != on) { fullScreen = on; refresh(); if (!on) tick(); } }
    private boolean away() { return store.awayUntil() > System.currentTimeMillis(); }

    /** Settings changed, or it was sent away or called back. */
    void refresh() {
        if (view == null) return;
        boolean show = !fullScreen && !away();
        if (!show) { closeBubble(); main.removeCallbacks(backToSleep); solo.stop(); if (view.mode() != SaxView.SLEEP) { view.setMode(SaxView.SLEEP); stopMove(); home(); place(); } }
        view.setVisibility(show ? View.VISIBLE : View.GONE);
        view.setNinja(store.ninja());
        getSystemService(NotificationManager.class).notify(1, notice());
    }
    private void alert(boolean on) { store.set("alert", on); view.setAlert(on); }

    /* ---------- moving ---------- */
    private void stopMove() { if (move != null) { ValueAnimator m = move; move = null; m.cancel(); } }
    private void go(float x, float y, int hops, float height, long ms, Runnable then) {
        stopMove();
        final float x0 = feetX, y0 = feetY;
        final ValueAnimator m = ValueAnimator.ofFloat(0, 1).setDuration(ms);
        m.setInterpolator(null);
        m.addUpdateListener(a -> {
            if (move != m) return;
            float p = (float) a.getAnimatedValue(), k = Math.min(1, p * (hops > 2 ? 2 : 1)); // gets there halfway, then keeps jumping
            feetX = x0 + (x - x0) * k;
            float ground = y0 + (y - y0) * k;
            feetY = ground - (float) Math.abs(Math.sin(Math.PI * hops * p)) * height;
            place();
        });
        m.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (move != m) return;
                move = null;
                feetX = x;
                feetY = y;
                place();
                if (then != null) then.run();
            }
        });
        move = m;
        m.start();
    }
    private void wakeUp() { main.removeCallbacks(backToSleep); view.setMode(SaxView.AWAKE); place(); }
    /** Back to its spot, then asleep; or straight on to the next thing that's due. */
    private void settle() {
        if (view == null) return;
        closeBubble();
        solo.stop();
        if (nextDue() != null && canShow()) { tick(); return; }
        float x = feetX, y = feetY;
        home();
        float hx = feetX, hy = feetY;
        feetX = x;
        feetY = y;
        view.setMode(SaxView.AWAKE);
        go(hx, hy, 2, 16 * dp, Math.hypot(hx - x, hy - y) < 4 * dp ? 1 : 600, () -> { view.setMode(SaxView.SLEEP); place(); });
    }

    private void touches() {
        GestureDetector g = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            float dx, dy;
            @Override public boolean onDown(MotionEvent e) { dx = feetX - e.getRawX(); dy = feetY - e.getRawY(); return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { if (SystemClock.uptimeMillis() - closedAt < 700) return true; if (bubble != null) { if (current != null) ignore(); else settle(); } else today(); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { playSolo(); return true; }
            @Override public void onLongPress(MotionEvent e) { if (!dragging) sendAway(); }
            @Override public boolean onScroll(MotionEvent a, MotionEvent e, float x, float y) {
                if (bubble != null || view.mode() != SaxView.SLEEP) return false; // only while it naps
                dragging = true;
                feetX = e.getRawX() + dx;
                feetY = e.getRawY() + dy;
                place();
                return true;
            }
        }, main);
        view.setOnTouchListener((v, e) -> {
            g.onTouchEvent(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (dragging) {
                    dragging = false;
                    Point s = size();
                    store.set("x", feetX / s.x);
                    store.set("y", feetY / s.y);
                }
            }
            return true;
        });
        view.setOnClickListener(v -> today()); // screen readers
    }

    /* ---------- what's due ---------- */
    private boolean canShow() {
        return view != null && bubble == null && !dragging && !fullScreen && !away() && getSystemService(PowerManager.class).isInteractive() && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private Store.Wake nextDue() {
        long now = System.currentTimeMillis();
        Store.Wake best = null;
        for (Store.Wake w : store.wakes()) if (w.at <= now && w.until > now && !store.isSeen(w) && (best == null || w.big && !best.big || w.big == best.big && w.at < best.at)) best = w;
        return best;
    }
    /** Looks at the clock: shows what's due, notes what was missed, and sets the next alarm. */
    void tick() {
        if (view == null) return;
        long now = System.currentTimeMillis(), next = Long.MAX_VALUE;
        boolean quiet = store.quietNow(), missed = false;
        for (Store.Wake w : store.wakes()) {
            if (store.isSeen(w)) continue;
            if (w.at > now) next = Math.min(next, w.at);
            else if (w.until <= now || quiet || away()) { store.seen(w); missed = true; }
        }
        if (missed) alert(true);
        long back = store.awayUntil();
        if (back > now) next = Math.min(next, back);
        else if (back > 0) { store.set("away", 0L); refresh(); }
        AlarmManager am = getSystemService(AlarmManager.class);
        PendingIntent tick = PendingIntent.getBroadcast(this, 1, new Intent(this, WakeReceiver.class).setAction(WakeReceiver.TICK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (next == Long.MAX_VALUE) am.cancel(tick);
        else if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, tick);
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, tick);
        Store.Wake w = nextDue();
        if (w == null || !canShow()) return;
        // Ask Tally first, in case it was finished or moved on another device (without a connection it goes by what it knows)
        if (now - store.p.getLong("synced", 0) > 120000 && now - tried > 60000 && !store.key().isEmpty()) sync(null); else remind(w);
    }

    void remind(Store.Wake w) {
        store.seen(w);
        current = w;
        wakeUp();
        Bubble b = new Bubble(this, false);
        b.text(w.title, w.sub);
        if (w.event) b.buttons(new String[] {"Got it", "5 more min"}, new Runnable[] { this::answered, () -> later(w) });
        else b.buttons(new String[] {"Done", "Snooze 1h", "Not now"}, new Runnable[] { () -> send(w, true), () -> send(w, false), this::ignore });
        Runnable show = () -> { open(b); main.postDelayed(ignored, IGNORED); };
        if (w.big) {
            Point s = size();
            go(s.x / 2f, s.y * 0.62f, 4, 60 * dp, 2000, () -> { if (current == w) show.run(); });
        } else go(feetX, feetY, 1, 30 * dp, 450, () -> { if (current == w) show.run(); });
    }
    private void open(Bubble b) { closeBubbleOnly(); bubble = b; b.show(wm, at); }
    private void closeBubbleOnly() { if (bubble != null) { bubble.close(wm); bubble = null; } }
    private void closeBubble() { main.removeCallbacks(ignored); closeBubbleOnly(); current = null; }
    private void ignore() { if (view != null) { alert(true); settle(); } }
    private void answered() { say("Back to my nap."); }
    private void later(Store.Wake w) {
        Store.Wake n = new Store.Wake();
        n.id = w.id; n.title = w.title; n.sub = w.sub; n.event = true; n.big = w.big;
        n.at = System.currentTimeMillis() + 5 * 60000;
        n.until = Math.max(w.until, n.at + 5 * 60000);
        n.key = w.id + "|local|" + n.at;
        if (!w.id.isEmpty()) store.addLocal(n);
        say("OK, in 5 minutes.");
        tick();
    }
    private void send(Store.Wake w, boolean done) {
        if (w.id.isEmpty()) { say(done ? "Nice. Back to my nap." : "OK, in an hour."); return; } // the Try it button
        main.removeCallbacks(ignored);
        String key = store.key();
        net.execute(() -> {
            String msg;
            boolean ok = false;
            try {
                if (done) { Api.done(key, w.id); msg = "Nice. Back to my nap."; }
                else msg = "OK, at " + Api.call(key, "saxoboom/later", Api.obj("id", w.id, "minutes", 60)).optString("until") + ".";
                ok = true;
            } catch (Api.Failed e) { msg = e.getMessage(); }
            final String m = msg;
            final boolean good = ok;
            main.post(() -> { if (view == null) return; if (!good) alert(true); say(m); sync(null); });
        });
    }
    private void say(String text) {
        closeBubble();
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        Bubble b = new Bubble(this, false);
        b.text(text, "");
        open(b);
        main.removeCallbacks(backToSleep);
        main.postDelayed(backToSleep, 2200);
    }

    /* ---------- taps ---------- */
    void today() {
        if (view == null) return;
        closeBubble();
        stopMove();
        alert(false);
        wakeUp();
        if (store.key().isEmpty()) { settle(); startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
        Bubble b = new Bubble(this, true);
        b.today(store.list(), newer);
        b.outside = this::tappedElsewhere;
        open(b);
        sync(() -> { if (bubble == b) b.today(store.list(), newer); });
    }
    void finish(String id, Bubble b) {
        String key = store.key();
        net.execute(() -> {
            String err = null;
            try { Api.done(key, id); } catch (Api.Failed e) { err = e.getMessage(); }
            final String m = err;
            main.post(() -> { if (m != null && bubble == b) b.status(m); sync(() -> { if (bubble == b) b.today(store.list(), newer); }); });
        });
    }
    void add(String text, Bubble b) {
        String key = store.key();
        net.execute(() -> {
            try {
                JSONObject r = Api.call(key, "saxoboom/add", Api.obj("text", text));
                String when = r.optString("when");
                main.post(() -> { if (bubble == b) b.added(when.isEmpty() ? "Added" : "Added for " + when); sync(() -> { if (bubble == b) b.today(store.list(), newer); }); });
            } catch (Api.Failed e) { main.post(() -> { if (bubble == b) b.failed(e.getMessage()); }); }
        });
    }
    void openUpdate() { settle(); startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Api.APK)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    void playSolo() {
        if (view == null) return;
        closeBubble();
        stopMove();
        main.removeCallbacks(backToSleep);
        view.setMode(SaxView.SOLO);
        place();
        net.execute(() -> { Solo.sound(); main.post(() -> { if (view != null && view.mode() == SaxView.SOLO) { solo.play(); main.postDelayed(backToSleep, 3300); } }); });
    }
    void sendAway() {
        closeBubble();
        stopMove();
        wakeUp();
        Bubble b = new Bubble(this, true);
        b.text("Send me away?", "");
        b.buttons(new String[] {"1 hour", "Until tomorrow", "Stay"}, new Runnable[] { () -> leave(System.currentTimeMillis() + 3600000L), () -> leave(tomorrow()), this::settle });
        b.outside = this::tappedElsewhere;
        open(b);
    }
    private void tappedElsewhere() { closedAt = SystemClock.uptimeMillis(); settle(); }
    private void leave(long until) { store.set("away", until); refresh(); tick(); }
    private long tomorrow() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, 1);
        c.set(Calendar.HOUR_OF_DAY, store.quietTo() / 60);
        c.set(Calendar.MINUTE, store.quietTo() % 60);
        c.set(Calendar.SECOND, 0);
        return c.getTimeInMillis();
    }
    /** For the emulator check. */
    String state() { return view == null ? "off" : (view.getVisibility() == View.VISIBLE ? "shown " : "hidden ") + (bubble != null ? "bubble" : view.mode() == SaxView.SLEEP ? "asleep" : "awake"); }
    /** The Try it button in the app. */
    void demo(boolean big) {
        if (view == null) return;
        closeBubble();
        store.set("away", 0L);
        refresh();
        Store.Wake w = new Store.Wake();
        w.id = ""; w.key = "demo"; w.title = "Send the monthly report"; w.sub = "This is a test"; w.big = big;
        remind(w);
    }

    /* ---------- Tally ---------- */
    void sync(Runnable then) {
        AlarmManager am = getSystemService(AlarmManager.class);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + CHECK_EVERY, PendingIntent.getBroadcast(this, 2, new Intent(this, WakeReceiver.class).setAction(WakeReceiver.SYNC), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        String key = store.key();
        if (key.isEmpty() || syncing && then == null) return;
        syncing = true;
        tried = System.currentTimeMillis();
        boolean look = System.currentTimeMillis() - store.p.getLong("looked", 0) > 12 * 3600000L;
        net.execute(() -> {
            JSONObject feed = null;
            String err = "", latest = null;
            try { feed = Api.feed(key); } catch (Api.Failed e) { err = e.getMessage(); }
            if (look) latest = Api.latest();
            final JSONObject f = feed;
            final String m = err, v = latest;
            main.post(() -> {
                syncing = false;
                if (!key.equals(store.key())) return; // connected with another key meanwhile
                store.set("error", m);
                if (v != null && !v.isEmpty()) { store.set("looked", System.currentTimeMillis()); store.set("latest", v); }
                newer = Api.older(BuildConfig.VERSION_NAME, store.p.getString("latest", "")) ? store.p.getString("latest", "") : "";
                if (f != null) store.saveFeed(f);
                if (then != null) then.run();
                tick();
            });
        });
    }

    @Override public void onDestroy() {
        self = null;
        main.removeCallbacksAndMessages(null);
        stopMove();
        solo.stop();
        net.shutdown();
        if (view != null) {
            closeBubble();
            unregisterReceiver(screen);
            wm.removeView(view);
            wm.removeView(sentinel);
            view = null;
        }
        super.onDestroy();
    }
}
