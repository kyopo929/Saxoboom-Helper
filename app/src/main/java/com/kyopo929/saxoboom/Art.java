package com.kyopo929.saxoboom;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.HashMap;
import java.util.Map;

/** Draws the saxophone in a 120 × 150 box. A new costume is a few more shapes here. */
final class Art {
    static final int W = 120, H = 150;
    static final int INK = 0xFF2B1A08, GOLD = 0xFFEF9F27, LIGHT = 0xFFFAC775, RED = 0xFFA32D2D, WHITE = 0xFFFFFFFF;

    boolean asleep = true, alert, ninja;
    float arm;          // degrees the waving arm is turned
    float z = -1;       // 0..1 while the sleeping z's float, otherwise -1
    float note = -1;    // 0..1 while notes come out, otherwise -1
    boolean blink;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, Path> paths = new HashMap<>();

    Art() {
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
    }

    void draw(Canvas c) {
        halo(c);
        stroke(c, "M56 118V139M74 118V139", INK, 5, 255);
        shape(c, "M59 146H41Q41 135 56 136Z", RED);
        shape(c, "M71 146H89Q89 135 74 136Z", RED);
        stroke(c, "M94 86Q112 92 104 108", INK, 5, 255);
        dot(c, 103, 110, 6, WHITE);
        if (asleep) {
            stroke(c, "M38 82Q22 92 28 108", INK, 5, 255);
            dot(c, 28, 110, 6, WHITE);
        } else {
            c.save();
            c.rotate(arm, 38, 80);
            stroke(c, "M38 80Q18 82 14 60", INK, 5, 255);
            dot(c, 14, 56, 7, WHITE);
            c.restore();
        }
        String neck = "M48 24Q48 8 32 11L18 17";
        stroke(c, neck, INK, 12, 255);
        stroke(c, neck, GOLD, 7, 255);
        stroke(c, "M19 16L5 22", INK, 10, 255);
        shape(c, "M41 22H56L61 86Q63 97 70 94Q76 91 73 78L64 55L110 47Q98 66 96 90Q92 124 64 124Q36 124 36 92Z", GOLD);
        stroke(c, "M43 88Q44 114 64 116", LIGHT, 4, 255);
        c.save();
        c.rotate(-9, 87, 51);
        oval(c, 87, 51, 24, 7, 0xFF854F0B);
        c.restore();
        stroke(c, "M39 22H58", INK, 7, 255);
        stroke(c, "M39 22H58", LIGHT, 3, 255);
        dot(c, 50, 75, 4, 0xFFFAEEDA);
        dot(c, 51, 86, 4, 0xFFFAEEDA);
        dot(c, 84, 80, 4, 0xFFFAEEDA);
        if (ninja) {
            shape(c, "M36 33L18 26L22 36L14 43L36 40Z", 0xFFD85A30);
            shape(c, "M38 32H60L61 41H37Z", 0xFFD85A30);
        }
        if (asleep || blink) {
            dot(c, 38, 54, 12, LIGHT);
            dot(c, 60, 54, 12, LIGHT);
            stroke(c, "M28 58Q38 65 48 58M50 58Q60 65 70 58", INK, 3, 255);
        } else {
            dot(c, 38, 54, 12, WHITE);
            dot(c, 60, 54, 12, WHITE);
            fill.setColor(INK);
            c.drawCircle(41, 56, 4.5f, fill);
            c.drawCircle(58, 56, 4.5f, fill);
            stroke(c, "M27 38Q35 32 42 37M57 37Q64 32 71 38", INK, 3.5f, 255);
        }
        if (asleep) stroke(c, "M61 107H69", INK, 3, 255);
        else shape(c, "M54 102Q65 116 78 101Z", RED);
        if (alert) {
            fill.setColor(0xFFE24B4A);
            c.drawCircle(86, 22, 12, fill);
            stroke(c, "M86 15V23M86 28V29", WHITE, 3, 255);
        } else if (asleep && z >= 0) {
            c.save();
            c.translate(0, -8 * z);
            stroke(c, "M82 28H92L82 40H92M98 12H106L98 22H106", 0xFF185FA5, 3, fade(z));
            c.restore();
        }
        if (note >= 0) {
            c.save();
            c.translate(0, 6 - 18 * note);
            notes(c, 0xFF534AB7, fade(note), "M84 34V14L98 10V30", 80, 35, 94, 31);
            c.restore();
            float n2 = (note + 0.5f) % 1;
            c.save();
            c.translate(0, 6 - 18 * n2);
            notes(c, 0xFF993556, fade(n2), "M112 36V18Q120 20 119 28", 108, 37, -1, -1);
            c.restore();
        }
    }

    /** A light edge around everything, like a sticker, so it shows on dark wallpapers too. */
    private void halo(Canvas c) {
        int edge = 0xFFFFF6E0;
        stroke(c, "M56 118V139M74 118V139M94 86Q112 92 104 108", edge, 11, 255);
        stroke(c, "M59 146H41Q41 135 56 136ZM71 146H89Q89 135 74 136Z", edge, 9, 255);
        spot(c, 103, 110, edge);
        c.save();
        if (!asleep) c.rotate(arm, 38, 80);
        stroke(c, asleep ? "M38 82Q22 92 28 108" : "M38 80Q18 82 14 60", edge, 11, 255);
        spot(c, asleep ? 28 : 14, asleep ? 110 : 56, edge);
        c.restore();
        stroke(c, "M48 24Q48 8 32 11L18 17", edge, 18, 255);
        stroke(c, "M19 16L5 22", edge, 16, 255);
        stroke(c, "M39 22H58", edge, 13, 255);
        stroke(c, "M41 22H56L61 86Q63 97 70 94Q76 91 73 78L64 55L110 47Q98 66 96 90Q92 124 64 124Q36 124 36 92Z", edge, 9, 255);
        c.save();
        c.rotate(-9, 87, 51);
        fill.setColor(edge);
        c.drawOval(58.5f, 39.5f, 115.5f, 62.5f, fill);
        c.restore();
        fill.setColor(edge);
        c.drawCircle(38, 54, 16.5f, fill);
        c.drawCircle(60, 54, 16.5f, fill);
        if (!asleep) stroke(c, "M27 38Q35 32 42 37M57 37Q64 32 71 38", edge, 9.5f, 255);
        if (ninja) stroke(c, "M36 33L18 26L22 36L14 43L36 40Z", edge, 9, 255);
    }
    private void spot(Canvas c, float x, float y, int color) { fill.setColor(color); c.drawCircle(x, y, 11, fill); }

    private static int fade(float p) { return (int) (255 * Math.sin(Math.PI * p)); }

    private void notes(Canvas c, int color, int alpha, String stem, float x1, float y1, float x2, float y2) {
        stroke(c, stem, color, 3, alpha);
        fill.setColor(color);
        fill.setAlpha(alpha);
        c.drawOval(x1 - 5, y1 - 4, x1 + 5, y1 + 4, fill);
        if (x2 >= 0) c.drawOval(x2 - 5, y2 - 4, x2 + 5, y2 + 4, fill);
        fill.setAlpha(255);
    }
    private void shape(Canvas c, String d, int color) {
        fill.setColor(color);
        c.drawPath(path(d), fill);
        stroke(c, d, INK, 3, 255);
    }
    private void stroke(Canvas c, String d, int color, float w, int alpha) {
        line.setColor(color);
        line.setAlpha(alpha);
        line.setStrokeWidth(w);
        c.drawPath(path(d), line);
    }
    private void dot(Canvas c, float x, float y, float r, int color) { oval(c, x, y, r, r, color); }
    private void oval(Canvas c, float x, float y, float rx, float ry, int color) {
        fill.setColor(color);
        c.drawOval(x - rx, y - ry, x + rx, y + ry, fill);
        line.setColor(INK);
        line.setAlpha(255);
        line.setStrokeWidth(3);
        c.drawOval(x - rx, y - ry, x + rx, y + ry, line);
    }

    /** SVG path text (absolute M L H V Q Z only), read once each. */
    private Path path(String d) {
        Path p = paths.get(d);
        if (p != null) return p;
        p = new Path();
        float x = 0, y = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([MLHVQZ])([^MLHVQZ]*)").matcher(d);
        while (m.find()) {
            String t = m.group(2).trim();
            float[] n = new float[t.isEmpty() ? 0 : t.split("[ ,]+").length];
            for (int i = 0; i < n.length; i++) n[i] = Float.parseFloat(t.split("[ ,]+")[i]);
            switch (m.group(1).charAt(0)) {
                case 'M': x = n[0]; y = n[1]; p.moveTo(x, y); break;
                case 'L': x = n[0]; y = n[1]; p.lineTo(x, y); break;
                case 'H': x = n[0]; p.lineTo(x, y); break;
                case 'V': y = n[0]; p.lineTo(x, y); break;
                case 'Q': x = n[2]; y = n[3]; p.quadTo(n[0], n[1], x, y); break;
                default: p.close();
            }
        }
        paths.put(d, p);
        return p;
    }
}
