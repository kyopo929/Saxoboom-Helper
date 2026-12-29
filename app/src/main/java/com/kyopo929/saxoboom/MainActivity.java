package com.kyopo929.saxoboom;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.Locale;

/** Setup and settings. */
public class MainActivity extends Activity {
    private Store store;
    private LinearLayout box;
    private float dp;
    private String message = "";
    private boolean changing;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        dp = getResources().getDisplayMetrics().density;
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        ScrollView s = new ScrollView(this);
        s.setFitsSystemWindows(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int m = Math.round(20 * dp);
        box.setPadding(m, m, m, m);
        s.addView(box);
        setContentView(s);
        look();
    }
    @Override protected void onResume() {
        super.onResume();
        draw();
        if (Buddy.self == null) Buddy.start(this);
        box.postDelayed(this::draw, 1500);
    }

    private TextView text(String t, float sp) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setPadding(0, Math.round(14 * dp), 0, Math.round(4 * dp));
        box.addView(v);
        return v;
    }
    private Button button(String t, Runnable r) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(v -> r.run());
        box.addView(b);
        return b;
    }
    private void toggle(String t, boolean on, java.util.function.Consumer<Boolean> set) {
        Switch s = new Switch(this);
        s.setText(t);
        s.setTextSize(17);
        s.setChecked(on);
        s.setMinHeight(Math.round(52 * dp));
        s.setOnCheckedChangeListener((v, x) -> set.accept(x));
        box.addView(s);
    }

    private void draw() {
        if (box.findFocus() instanceof EditText && ((EditText) box.findFocus()).length() > 0) return; // don't wipe a key being typed
        box.removeAllViews();
        text("Saxoboom Helper", 26);
        if (!Buddy.allowed(this)) {
            text("1. Let Saxoboom show over other apps", 17);
            button("Allow", () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
            return;
        }
        if (store.key().isEmpty() || changing) { connect(); if (store.key().isEmpty()) { toggles(); return; } }
        else {
            String err = store.p.getString("error", "");
            text(err.isEmpty() ? "Connected to Tally" : err, 17);
        }
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) button("Keep reminders on time", this::battery);
        toggles();
        button("Quiet from " + clock(store.quietFrom()), () -> pick("quietFrom", store.quietFrom()));
        button("Quiet until " + clock(store.quietTo()), () -> pick("quietTo", store.quietTo()));
        button("Try it", () -> { if (Buddy.self != null) Buddy.self.demo(true); });
        if (!changing) button("Change Tally key", () -> { changing = true; draw(); });
        String latest = store.p.getString("latest", "");
        if (Api.older(BuildConfig.VERSION_NAME, latest)) button("Download version " + latest, () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Api.APK))));
        text("Version " + BuildConfig.VERSION_NAME, 14);
    }
    private void toggles() {
        toggle("Saxoboom on", store.on(), on -> {
            store.set("on", on);
            if (on) Buddy.start(this); else stopService(new Intent(this, Buddy.class));
        });
        toggle("Ninja headband", store.ninja(), on -> { store.set("ninja", on); if (Buddy.self != null) Buddy.self.refresh(); });
    }
    private void connect() {
        TextView label = text("Tally key", 17);
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        label.setLabelFor(e.getId());
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        box.addView(e);
        TextView m = text(message, 15);
        m.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Button b = button("Connect", () -> { });
        b.setOnClickListener(v -> {
            String k = e.getText().toString().trim();
            if (!k.matches("[A-Za-z0-9]{32,64}")) { m.setText("That isn’t a Tally key"); return; }
            b.setEnabled(false);
            m.setText("Connecting…");
            new Thread(() -> {
                String err = "";
                try { Api.feed(k); } catch (Api.Failed x) { err = x.getMessage(); }
                final String r = err;
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (!r.isEmpty()) { b.setEnabled(true); m.setText(r); return; }
                    e.setText("");
                    changing = false;
                    store.connect(k);
                    if (Buddy.self != null) Buddy.self.sync(null); else Buddy.start(this);
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
                    draw();
                });
            }).start();
        });
    }
    @SuppressLint("BatteryLife")
    private void battery() { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }

    static String clock(int m) { return String.format(Locale.US, "%d:%02d %s", (m / 60 + 11) % 12 + 1, m % 60, m < 720 ? "AM" : "PM"); }
    private void pick(String k, int now) { new TimePickerDialog(this, (v, h, m) -> { store.set(k, h * 60 + m); draw(); if (Buddy.self != null) Buddy.self.tick(); }, now / 60, now % 60, false).show(); }

    /** Every time the app is opened: is there a newer version? */
    private void look() {
        new Thread(() -> {
            String v = Api.latest();
            if (v.isEmpty()) return;
            store.set("latest", v);
            store.set("looked", System.currentTimeMillis());
            runOnUiThread(() -> { if (!isDestroyed() && Api.older(BuildConfig.VERSION_NAME, v)) draw(); });
        }).start();
    }
}
