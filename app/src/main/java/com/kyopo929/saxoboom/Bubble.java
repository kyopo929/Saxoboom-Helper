package com.kyopo929.saxoboom;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** The speech bubble: a reminder with buttons, or today's list with a box to add a task. */
final class Bubble {
    private static final int INK = 0xFF2B1A08, SOFT = 0xFF6B5B4B, LATE = 0xFFA32D2D;
    private final Buddy buddy;
    private final Context c;
    private final float dp;
    private final FrameLayout root;
    private final LinearLayout box;
    private final WindowManager.LayoutParams p;
    private LinearLayout rows;
    private EditText input;
    private TextView status;
    Runnable outside;

    Bubble(Buddy b, boolean typing) {
        buddy = b;
        c = new ContextThemeWrapper(b, android.R.style.Theme_DeviceDefault_Light);
        dp = b.getResources().getDisplayMetrics().density;
        root = new FrameLayout(c) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && outside != null) { if (e.getAction() == KeyEvent.ACTION_UP) outside.run(); return true; }
                return super.dispatchKeyEvent(e);
            }
        };
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(16), px(14), px(16), px(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFDF8);
        bg.setCornerRadius(px(18));
        bg.setStroke(px(2), INK);
        box.setBackground(bg);
        root.addView(box);
        root.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE && outside != null) outside.run(); return false; });
        p = Buddy.params(typing);
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
    }
    private int px(float v) { return Math.round(v * dp); }

    private TextView line(String t, float sp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    void text(String title, String sub) {
        TextView t = line(title, 17, INK, true);
        t.setMaxLines(4);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        box.addView(t);
        if (!sub.isEmpty()) box.addView(line(sub, 14, SOFT, false));
    }
    private Button button(String label, Runnable run) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(INK);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(px(12), 0, px(12), 0);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFAEEDA);
        g.setCornerRadius(px(12));
        g.setStroke(px(1), 0xFFBA7517);
        b.setBackground(g);
        b.setOnClickListener(v -> run.run());
        return b;
    }
    void buttons(String[] labels, Runnable[] runs) {
        LinearLayout r = new LinearLayout(c);
        for (int i = 0; i < labels.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(44));
            if (i > 0) lp.leftMargin = px(8);
            r.addView(button(labels[i], runs[i]), lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = px(10);
        box.addView(r, lp);
    }

    /** Fills the list, or fills it again after a change without touching what's being typed. */
    void today(JSONArray list, String newer) {
        if (rows == null) {
            rows = new LinearLayout(c);
            rows.setOrientation(LinearLayout.VERTICAL);
            ScrollView s = new ScrollView(c) {
                @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(Math.min(px(300), buddy.size().y / 3), View.MeasureSpec.AT_MOST)); }
            };
            s.addView(rows);
            box.addView(s, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout r = new LinearLayout(c);
            r.setGravity(Gravity.CENTER_VERTICAL);
            input = new EditText(c);
            input.setHint("Add a task");
            input.setTextSize(16);
            input.setTextColor(INK);
            input.setHintTextColor(SOFT);
            input.setSingleLine();
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE);
            input.setOnEditorActionListener((v, a, e) -> { submit(); return true; });
            r.addView(input, new LinearLayout.LayoutParams(0, px(48), 1));
            r.addView(button("Add", this::submit), new LinearLayout.LayoutParams(-2, px(44)));
            box.addView(r, new LinearLayout.LayoutParams(-1, -2));
            status = line("", 14, SOFT, false);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            status.setVisibility(View.GONE);
            box.addView(status);
        }
        rows.removeAllViews();
        if (list.length() == 0) rows.addView(line("Nothing left today", 17, INK, true));
        for (int i = 0; i < list.length(); i++) rows.addView(row(list.optJSONObject(i)));
        if (!newer.isEmpty()) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(44));
            lp.topMargin = px(8);
            rows.addView(button("Update to version " + newer, buddy::openUpdate), lp);
        }
    }
    private View row(JSONObject o) {
        boolean event = o.optBoolean("event");
        String late = o.optString("late"), small = event ? o.optString("time", "") : late.isEmpty() ? o.optString("time") : late;
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(px(44));
        if (event) {
            View d = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFFEF9F27);
            g.setCornerRadius(px(3));
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(6), px(26));
            lp.setMargins(px(13), 0, px(13), 0);
            r.addView(d, lp);
        } else {
            CheckBox k = new CheckBox(c);
            k.setButtonTintList(ColorStateList.valueOf(0xFFBA7517));
            k.setContentDescription("Done: " + o.optString("title"));
            k.setOnCheckedChangeListener((v, on) -> { if (on) { k.setEnabled(false); buddy.finish(o.optString("id"), this); } });
            r.addView(k);
        }
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView title = line(o.optString("title"), 16, INK, false);
        title.setMaxLines(2);
        t.addView(title);
        if (!small.isEmpty()) t.addView(line(small, 13, late.isEmpty() ? SOFT : LATE, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }
    private void submit() {
        String t = input.getText().toString().trim();
        if (t.isEmpty() || !input.isEnabled()) return;
        input.setEnabled(false);
        buddy.add(t, this);
    }
    void added(String m) { input.setText(""); input.setEnabled(true); status(m); }
    void failed(String m) { input.setEnabled(true); status(m); } // what was typed stays
    void status(String m) { if (status != null) { status.setText(m); status.setVisibility(View.VISIBLE); } }

    private int width() { return Math.min(px(316), buddy.size().x - px(24)); }
    private void where(WindowManager.LayoutParams at) {
        Point s = buddy.size();
        p.width = rows != null ? width() : WindowManager.LayoutParams.WRAP_CONTENT;
        root.measure(View.MeasureSpec.makeMeasureSpec(width(), rows != null ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
        int w = root.getMeasuredWidth(), h = root.getMeasuredHeight(), mid = at.x + at.width / 2;
        if (rows == null) p.width = w;
        p.x = Math.max(px(12), Math.min(s.x - w - px(12), mid - w / 2));
        int above = at.y - h;
        p.y = rows != null ? px(56) : above > px(40) ? above : at.y + at.height; // the list goes to the top, clear of the keyboard
    }
    void show(WindowManager wm, WindowManager.LayoutParams at) { where(at); wm.addView(root, p); }
    void place(WindowManager.LayoutParams at) { if (root.isAttachedToWindow()) { where(at); ((WindowManager) buddy.getSystemService(Context.WINDOW_SERVICE)).updateViewLayout(root, p); } }
    void close(WindowManager wm) { outside = null; if (root.getParent() != null || root.isAttachedToWindow()) wm.removeViewImmediate(root); }
}
