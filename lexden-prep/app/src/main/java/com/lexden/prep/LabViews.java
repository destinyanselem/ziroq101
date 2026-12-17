package com.lexden.prep;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.util.List;
import java.util.Locale;

/** The drawn apparatus for the virtual lab. Each view only draws; LabActivity holds the state. */
final class LabViews {
    private LabViews() {
    }

    /** Base view with paints and density helpers. */
    abstract static class Base extends View {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Reused while drawing so nothing is allocated in onDraw. */
        final RectF rect = new RectF();
        final Path path = new Path();
        final Path path2 = new Path();
        final float d;
        int fg = 0xFF14213D, muted = 0xFF5B6475, glass = 0xFF8AA0C0, card = 0xFFFFFFFF;
        boolean dark;

        Base(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(2 * d);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            text.setTextSize(12 * d);
        }

        void theme(Ui ui) {
            dark = ui.dark;
            fg = ui.fg;
            muted = ui.muted;
            card = ui.card;
            glass = ui.dark ? 0xFF9FB4D6 : 0xFF6F86A8;
            invalidate();
        }

        float dp(float v) {
            return v * d;
        }

        RectF box(float l, float t, float r, float b) {
            rect.set(l, t, r, b);
            return rect;
        }

        void label(Canvas c, String s, float x, float y, int color, float sizeDp, Paint.Align align) {
            text.setColor(color);
            text.setTextSize(dp(sizeDp));
            text.setTextAlign(align);
            c.drawText(s, x, y, text);
        }
    }

    // ------------------------------------------------------------------ test tube

    static final class TubeView extends Base {
        ChemEngine chem;
        private long fizzUntil;

        TubeView(Context c) {
            super(c);
        }

        void bubble() {
            fizzUntil = SystemClock.uptimeMillis() + 3500;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, tw = dp(58), top = dp(18), bottom = h - dp(46);
            float left = cx - tw / 2f, right = cx + tw / 2f;
            // Rack
            fill.setColor(dark ? 0xFF3A4A66 : 0xFFB9A07A);
            c.drawRoundRect(box(cx - dp(80), bottom - dp(40), cx + dp(80), bottom - dp(28)), dp(3), dp(3), fill);
            // Burner when hot
            long now = SystemClock.uptimeMillis();
            if (chem != null && chem.hot) {
                fill.setColor(0xFF607D8B);
                c.drawRect(cx - dp(10), h - dp(20), cx + dp(10), h, fill);
                float flick = (float) Math.sin(now / 70.0) * dp(3);
                Path f = path2;
                f.reset();
                f.moveTo(cx - dp(10), h - dp(20));
                f.quadTo(cx - dp(6), bottom - dp(10), cx + flick, bottom + dp(2));
                f.quadTo(cx + dp(6), bottom - dp(10), cx + dp(10), h - dp(20));
                f.close();
                fill.setColor(0xCC42A5F5);
                c.drawPath(f, fill);
                fill.setColor(0xAAFFB300);
                c.drawCircle(cx, bottom + dp(10), dp(4), fill);
            }
            // Contents
            Path tube = path;
            tube.reset();
            tube.moveTo(left, top);
            tube.lineTo(left, bottom - tw / 2f);
            tube.arcTo(box(left, bottom - tw, right, bottom), 180, -180);
            tube.lineTo(right, top);
            float level = bottom;
            if (chem != null) {
                c.save();
                c.clipPath(tube);
                c.drawColor(card); // the rack is behind the glass
                float liquidH = chem.liquid <= 0 ? 0
                        : (0.16f + 0.84f * (float) Math.min(chem.liquid, 12) / 12f) * (bottom - top - dp(30));
                level = bottom - liquidH;
                int lc = chem.liquidColour();
                if (chem.liquid > 0) {
                    fill.setColor(lc == 0 ? (dark ? 0x553D5A80 : 0x55B3D4F5) : (lc & 0x00FFFFFF) | 0xCC000000);
                    c.drawRect(left, level, right, bottom, fill);
                    stroke.setColor(dark ? 0x88FFFFFF : 0x66FFFFFF);
                    c.drawLine(left, level, right, level, stroke);
                }
                int pc = chem.precipitateColour();
                if (pc != 0) {
                    // a cloudy band plus a settled layer
                    fill.setColor((pc & 0x00FFFFFF) | 0x66000000);
                    c.drawRect(left, Math.max(level, bottom - dp(70)), right, bottom, fill);
                    fill.setColor((pc & 0x00FFFFFF) | 0xEE000000);
                    c.drawRect(left, bottom - dp(24), right, bottom, fill);
                }
                int sc = chem.solidColour();
                if (sc != 0) {
                    fill.setColor(sc);
                    for (int i = 0; i < 7; i++) {
                        float x = left + dp(8) + (i * 37 % 42) * d;
                        float y = bottom - dp(6) - (i % 3) * dp(5);
                        c.drawCircle(x, y, dp(4 + (i % 2)), fill);
                    }
                }
                int gc = chem.gasColour();
                if (gc != 0) {
                    fill.setColor(gc);
                    c.drawRect(left, top, right, level, fill);
                }
                if (chem.fizzing && now < fizzUntil && chem.liquid > 0) {
                    fill.setColor(0xCCFFFFFF);
                    for (int i = 0; i < 14; i++) {
                        float phase = ((now / 12 + i * 53) % 400) / 400f;
                        float x = left + dp(6) + ((i * 29) % 46) * d;
                        float y = bottom - dp(8) - phase * (bottom - level - dp(8));
                        c.drawCircle(x, y, dp(2 + i % 3), fill);
                    }
                }
                c.restore();
            }
            // Glass
            stroke.setColor(glass);
            stroke.setStrokeWidth(dp(2.5f));
            c.drawPath(tube, stroke);
            stroke.setColor(dark ? 0x55FFFFFF : 0x88FFFFFF);
            stroke.setStrokeWidth(dp(3));
            c.drawLine(left + dp(8), top + dp(14), left + dp(8), bottom - dp(34), stroke);
            stroke.setStrokeWidth(dp(2));
            // Labels
            if (chem != null && chem.liquid <= 0 && chem.solid.isEmpty() && chem.ppt.isEmpty()) {
                label(c, "empty tube", cx, bottom + dp(22), muted, 11, Paint.Align.CENTER);
            }
            if (chem != null && chem.gas != null && chem.fizzing && now < fizzUntil) {
                label(c, "gas given off", cx, top - dp(4) + dp(14), muted, 11, Paint.Align.CENTER);
            }
            if ((chem != null && chem.hot) || (chem != null && chem.fizzing && now < fizzUntil)) postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ titration

    static final class TitrationView extends Base {
        double reading;      // burette reading, cm³ (0 at the top)
        int flaskColour;     // ARGB
        boolean flowing;

        TitrationView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float bx = w * 0.5f, bw = dp(22), btop = dp(10), bbot = h * 0.55f;
            // stand
            fill.setColor(dark ? 0xFF3A4A66 : 0xFF9EA7B5);
            c.drawRect(w * 0.18f, dp(6), w * 0.18f + dp(6), h - dp(6), fill);
            c.drawRect(w * 0.12f, h - dp(10), w * 0.82f, h - dp(4), fill);
            c.drawRect(w * 0.18f, bbot - dp(60), bx - bw / 2f, bbot - dp(54), fill);
            // burette liquid (acid, colourless) — level falls as reading rises
            float scaleTop = btop + dp(10), scaleBot = bbot - dp(10);
            float lvl = scaleTop + (float) (Math.min(50, reading) / 50.0) * (scaleBot - scaleTop);
            fill.setColor(dark ? 0x553D5A80 : 0x55B3D4F5);
            c.drawRect(bx - bw / 2f, lvl, bx + bw / 2f, bbot, fill);
            stroke.setColor(glass);
            c.drawRect(bx - bw / 2f, btop, bx + bw / 2f, bbot, stroke);
            // scale
            stroke.setStrokeWidth(dp(1));
            for (int i = 0; i <= 50; i += 5) {
                float y = scaleTop + i / 50f * (scaleBot - scaleTop);
                c.drawLine(bx + bw / 2f - dp(8), y, bx + bw / 2f, y, stroke);
                if (i % 10 == 0) label(c, String.valueOf(i), bx + bw / 2f + dp(4), y + dp(4), muted, 10, Paint.Align.LEFT);
            }
            stroke.setStrokeWidth(dp(2));
            // tap and jet
            fill.setColor(flowing ? 0xFF2E7D32 : 0xFF8A5A00);
            c.drawRect(bx - dp(12), bbot + dp(2), bx + dp(12), bbot + dp(8), fill);
            c.drawLine(bx, bbot, bx, bbot + dp(22), stroke);
            // flask
            float fy = bbot + dp(40), fb = h - dp(14), fw = dp(80);
            Path flask = path;
            flask.reset();
            flask.moveTo(bx - dp(9), fy);
            flask.lineTo(bx - dp(9), fy + dp(14));
            flask.lineTo(bx - fw / 2f, fb);
            flask.lineTo(bx + fw / 2f, fb);
            flask.lineTo(bx + dp(9), fy + dp(14));
            flask.lineTo(bx + dp(9), fy);
            c.save();
            c.clipPath(flask);
            fill.setColor(flaskColour == 0 ? (dark ? 0x553D5A80 : 0x55B3D4F5) : (flaskColour & 0x00FFFFFF) | 0xCC000000);
            c.drawRect(bx - fw / 2f, fb - (fb - fy) * 0.42f, bx + fw / 2f, fb, fill);
            c.restore();
            stroke.setColor(glass);
            c.drawPath(flask, stroke);
            if (flowing) {
                long t = SystemClock.uptimeMillis();
                fill.setColor(dark ? 0xAA8FB2FF : 0xAA4A7BD0);
                float dy = (t % 300) / 300f * (fy - bbot - dp(22));
                c.drawCircle(bx, bbot + dp(24) + dy, dp(2.5f), fill);
                postInvalidateOnAnimation();
            }
            // reading box
            label(c, String.format(Locale.US, "Burette: %.2f cm³", reading), w * 0.98f, dp(24), fg, 13, Paint.Align.RIGHT);
        }
    }

    // ------------------------------------------------------------------ circuit

    static final class CircuitView extends Base {
        int cells = 2;
        boolean parallel, closed, fuseBlown;
        double r1 = 4, r2 = 6, current, v1, p1, p2;

        CircuitView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float l = dp(28), r = w - dp(28), t = dp(36), b = h - dp(40);
            int wire = closed && !fuseBlown ? (dark ? 0xFFFFD166 : 0xFFB57A00) : fg;
            stroke.setColor(wire);
            stroke.setStrokeWidth(dp(2.5f));
            // battery on the left side, vertical
            float my = (t + b) / 2f;
            c.drawLine(l, t, l, my - dp(10 * cells), stroke);
            c.drawLine(l, my + dp(10 * cells), l, b, stroke);
            for (int i = 0; i < cells; i++) {
                float y = my - dp(10 * cells) + dp(20 * i) + dp(5);
                stroke.setColor(fg);
                c.drawLine(l - dp(14), y, l + dp(14), y, stroke);
                stroke.setStrokeWidth(dp(5));
                c.drawLine(l - dp(7), y + dp(9), l + dp(7), y + dp(9), stroke);
                stroke.setStrokeWidth(dp(2.5f));
            }
            label(c, String.format(Locale.US, "%.1f V", cells * 1.5), l + dp(18), my + dp(4), muted, 11, Paint.Align.LEFT);
            // top wire with switch and fuse
            stroke.setColor(wire);
            float sx = l + (r - l) * 0.22f;
            c.drawLine(l, t, sx - dp(14), t, stroke);
            c.drawCircle(sx - dp(14), t, dp(3), stroke);
            c.drawCircle(sx + dp(14), t, dp(3), stroke);
            if (closed) c.drawLine(sx - dp(14), t, sx + dp(14), t, stroke);
            else c.drawLine(sx - dp(14), t, sx + dp(10), t - dp(14), stroke);
            label(c, closed ? "switch on" : "switch off", sx, t - dp(16), muted, 10, Paint.Align.CENTER);
            float fx = l + (r - l) * 0.5f;
            c.drawLine(sx + dp(14), t, fx - dp(16), t, stroke);
            stroke.setColor(fuseBlown ? 0xFFC62828 : fg);
            c.drawRect(fx - dp(16), t - dp(6), fx + dp(16), t + dp(6), stroke);
            if (!fuseBlown) c.drawLine(fx - dp(16), t, fx + dp(16), t, stroke);
            else {
                c.drawLine(fx - dp(16), t, fx - dp(4), t + dp(3), stroke);
                c.drawLine(fx + dp(16), t, fx + dp(4), t - dp(3), stroke);
            }
            label(c, fuseBlown ? "fuse blown" : "fuse", fx, t - dp(10), fuseBlown ? 0xFFC62828 : muted, 10, Paint.Align.CENTER);
            stroke.setColor(wire);
            // ammeter on top right
            float ax = l + (r - l) * 0.78f;
            c.drawLine(fx + dp(16), t, ax - dp(14), t, stroke);
            meter(c, ax, t, "A");
            c.drawLine(ax + dp(14), t, r, t, stroke);
            c.drawLine(r, t, r, b, stroke);
            // loads on the bottom
            float cxL = l + (r - l) * 0.38f, cxR = l + (r - l) * 0.68f;
            if (!parallel) {
                c.drawLine(l, b, cxL - dp(14), b, stroke);
                bulb(c, cxL, b, p1, "R₁ " + fmt(r1) + " Ω");
                c.drawLine(cxL + dp(14), b, cxR - dp(14), b, stroke);
                bulb(c, cxR, b, p2, "R₂ " + fmt(r2) + " Ω");
                c.drawLine(cxR + dp(14), b, r, b, stroke);
                // voltmeter across R1
                stroke.setColor(muted);
                stroke.setStrokeWidth(dp(1.5f));
                float vy = b - dp(46);
                c.drawLine(cxL - dp(20), b, cxL - dp(20), vy, stroke);
                c.drawLine(cxL + dp(20), b, cxL + dp(20), vy, stroke);
                c.drawLine(cxL - dp(20), vy, cxL - dp(14), vy, stroke);
                c.drawLine(cxL + dp(14), vy, cxL + dp(20), vy, stroke);
                meter(c, cxL, vy, "V");
            } else {
                float bx = l + (r - l) * 0.3f, ex = l + (r - l) * 0.82f, upper = b - dp(72);
                c.drawLine(l, b, bx, b, stroke);
                c.drawLine(bx, b, bx, upper, stroke);
                c.drawLine(ex, b, ex, upper, stroke);
                c.drawLine(ex, b, r, b, stroke);
                float mid = (bx + ex) / 2f;
                c.drawLine(bx, upper, mid - dp(14), upper, stroke);
                bulb(c, mid, upper, p1, "R₁ " + fmt(r1) + " Ω");
                c.drawLine(mid + dp(14), upper, ex, upper, stroke);
                c.drawLine(bx, b, mid - dp(14), b, stroke);
                bulb(c, mid, b, p2, "R₂ " + fmt(r2) + " Ω");
                c.drawLine(mid + dp(14), b, ex, b, stroke);
                label(c, "V across R₁ = " + fmt(v1) + " V", (l + r) / 2f, upper - dp(34), muted, 11, Paint.Align.CENTER);
            }
            stroke.setStrokeWidth(dp(2));
            label(c, String.format(Locale.US, "I = %.2f A", closed && !fuseBlown ? current : 0), ax, t + dp(30), fg, 12, Paint.Align.CENTER);
        }

        private void meter(Canvas c, float x, float y, String s) {
            fill.setColor(dark ? 0xFF17233A : 0xFFFFFFFF);
            c.drawCircle(x, y, dp(14), fill);
            int old = stroke.getColor();
            stroke.setColor(fg);
            c.drawCircle(x, y, dp(14), stroke);
            stroke.setColor(old);
            label(c, s, x, y + dp(5), fg, 14, Paint.Align.CENTER);
        }

        private void bulb(Canvas c, float x, float y, double power, String name) {
            float glow = closed && !fuseBlown ? (float) Math.min(1, Math.sqrt(power / 4.0)) : 0;
            if (glow > 0.02f) {
                fill.setColor(Color.argb((int) (40 + 160 * glow), 255, 214, 0));
                c.drawCircle(x, y, dp(14 + 14 * glow), fill);
            }
            fill.setColor(glow > 0.02f ? Color.rgb(255, 236, (int) (120 + 100 * (1 - glow))) : (dark ? 0xFF17233A : 0xFFFFFFFF));
            c.drawCircle(x, y, dp(13), fill);
            int old = stroke.getColor();
            stroke.setColor(fg);
            c.drawCircle(x, y, dp(13), stroke);
            c.drawLine(x - dp(9), y - dp(9), x + dp(9), y + dp(9), stroke);
            c.drawLine(x - dp(9), y + dp(9), x + dp(9), y - dp(9), stroke);
            stroke.setColor(old);
            label(c, name, x, y + dp(30), muted, 10, Paint.Align.CENTER);
        }
    }

    static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
        return String.format(Locale.US, "%.2f", v);
    }

    // ------------------------------------------------------------------ pendulum

    static final class PendulumView extends Base {
        double lengthCm = 60;
        long startedAt = SystemClock.uptimeMillis();
        long watchStart = -1;   // stopwatch start (uptime) or -1
        boolean running = true;

        PendulumView(Context c) {
            super(c);
        }

        double period() {
            return 2 * Math.PI * Math.sqrt(lengthCm / 100.0 / 9.81);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float px = w / 2f, py = dp(16);
            fill.setColor(dark ? 0xFF3A4A66 : 0xFF9EA7B5);
            c.drawRect(px - dp(60), py - dp(8), px + dp(60), py, fill);
            double tSec = (SystemClock.uptimeMillis() - startedAt) / 1000.0;
            double theta = Math.toRadians(10) * Math.cos(2 * Math.PI * tSec / period());
            float maxLen = h - py - dp(40);
            float len = (float) (lengthCm / 100.0) * maxLen;
            float bx = px + (float) Math.sin(theta) * len, by = py + (float) Math.cos(theta) * len;
            stroke.setColor(fg);
            stroke.setStrokeWidth(dp(1.5f));
            c.drawLine(px, py, bx, by, stroke);
            fill.setColor(0xFF8A5A00);
            c.drawCircle(bx, by, dp(10), fill);
            // reference mark (fiducial) at the rest position
            stroke.setColor(0xFFC62828);
            c.drawLine(px, py + len + dp(16), px, py + len + dp(28), stroke);
            label(c, "l = " + fmt(lengthCm) + " cm", dp(8), h - dp(10), fg, 13, Paint.Align.LEFT);
            if (watchStart > 0) {
                double el = (SystemClock.uptimeMillis() - watchStart) / 1000.0;
                // completed oscillations past the reference mark: the bob passes the middle every half-period
                label(c, String.format(Locale.US, "%.2f s", el), w - dp(8), dp(30), fg, 20, Paint.Align.RIGHT);
            }
            stroke.setStrokeWidth(dp(2));
            if (running) postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ generator

    static final class GeneratorView extends Base {
        double revPerSec = 2, turns = 200, field = 0.2, area = 0.01;
        boolean dc;
        final long t0 = SystemClock.uptimeMillis();
        /** The trace is drawn slowed down so it is easy to see: one screen shows 2 turns of the coil. */
        GeneratorView(Context c) {
            super(c);
        }

        double peak() {
            return turns * field * area * 2 * Math.PI * revPerSec;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float top = h * 0.48f;
            // Magnets
            float cx = w * 0.30f, cy = top / 2f + dp(6);
            fill.setColor(0xFFC62828);
            c.drawRoundRect(box(cx - dp(96), cy - dp(34), cx - dp(62), cy + dp(34)), dp(4), dp(4), fill);
            fill.setColor(0xFF1565C0);
            c.drawRoundRect(box(cx + dp(62), cy - dp(34), cx + dp(96), cy + dp(34)), dp(4), dp(4), fill);
            label(c, "N", cx - dp(79), cy + dp(5), Ui.WHITE, 14, Paint.Align.CENTER);
            label(c, "S", cx + dp(79), cy + dp(5), Ui.WHITE, 14, Paint.Align.CENTER);
            // Field lines
            stroke.setColor(dark ? 0x558FB2FF : 0x550D3B8C);
            stroke.setStrokeWidth(dp(1));
            for (int i = -2; i <= 2; i++) c.drawLine(cx - dp(60), cy + i * dp(12), cx + dp(60), cy + i * dp(12), stroke);
            // Coil seen from the side: its width shrinks as it turns
            double time = (SystemClock.uptimeMillis() - t0) / 1000.0;
            double slow = Math.min(1.0, 1.2 / Math.max(revPerSec, 0.01)); // animate at a watchable speed
            double angle = 2 * Math.PI * revPerSec * slow * time;
            float half = (float) Math.abs(Math.cos(angle)) * dp(44);
            stroke.setColor(dark ? 0xFFFFB74D : 0xFFB5651D);
            stroke.setStrokeWidth(dp(3));
            c.drawRect(cx - half, cy - dp(30), cx + half, cy + dp(30), stroke);
            stroke.setStrokeWidth(dp(2));
            stroke.setColor(fg);
            c.drawLine(cx, cy + dp(30), cx, cy + dp(44), stroke);
            label(c, dc ? "split-ring commutator (d.c.)" : "slip rings (a.c.)", cx, cy + dp(58), muted, 11, Paint.Align.CENTER);
            // Bulb
            double rms = peak() / Math.sqrt(2); // brightness follows the r.m.s. value for a.c. and d.c. alike
            float glow = (float) Math.min(1, rms / 12.0);
            float bx = w * 0.80f;
            if (glow > 0.02f) {
                fill.setColor(Color.argb((int) (40 + 170 * glow), 255, 214, 0));
                c.drawCircle(bx, cy, dp(18 + 22 * glow), fill);
            }
            fill.setColor(glow > 0.02f ? 0xFFFFF59D : (dark ? 0xFF17233A : 0xFFFFFFFF));
            c.drawCircle(bx, cy, dp(16), fill);
            stroke.setColor(fg);
            c.drawCircle(bx, cy, dp(16), stroke);
            label(c, "bulb", bx, cy + dp(34), muted, 11, Paint.Align.CENTER);
            // Oscilloscope
            float ot = top + dp(8), ob = h - dp(8), ol = dp(8), orr = w - dp(8);
            fill.setColor(0xFF0B2A1A);
            c.drawRoundRect(box(ol, ot, orr, ob), dp(8), dp(8), fill);
            stroke.setColor(0x3340FF80);
            stroke.setStrokeWidth(dp(1));
            float mid = (ot + ob) / 2f;
            for (int i = 1; i < 8; i++) c.drawLine(ol + (orr - ol) * i / 8f, ot, ol + (orr - ol) * i / 8f, ob, stroke);
            c.drawLine(ol, mid, orr, mid, stroke);
            double scale = Math.max(5, Math.ceil(peak() / 5) * 5); // volts at the top of the screen
            Path p = path;
            p.reset();
            int n = 160;
            for (int i = 0; i <= n; i++) {
                double ph = angle - 4 * Math.PI * (n - i) / n; // two turns across the screen
                double e = peak() * Math.sin(ph);
                if (dc) e = Math.abs(e);
                float x = ol + (orr - ol) * i / n;
                float y = mid - (float) (e / scale) * (mid - ot - dp(6));
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            stroke.setColor(0xFF40FF80);
            stroke.setStrokeWidth(dp(2));
            c.drawPath(p, stroke);
            label(c, "e.m.f. (" + fmt(scale) + " V full scale)", ol + dp(6), ot + dp(14), 0xFF40FF80, 10, Paint.Align.LEFT);
            postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ graph

    /** A scatter graph with a best-fit straight line through the points. */
    static final class GraphView extends Base {
        List<double[]> points;
        String xLabel = "x", yLabel = "y";
        boolean throughOrigin;

        GraphView(Context c) {
            super(c);
        }

        /** Least-squares slope and intercept: {m, c}. */
        static double[] fit(List<double[]> pts, boolean origin) {
            int n = pts.size();
            if (n == 0) return new double[]{0, 0};
            if (origin) {
                double sxy = 0, sxx = 0;
                for (double[] p : pts) {
                    sxy += p[0] * p[1];
                    sxx += p[0] * p[0];
                }
                return new double[]{sxx == 0 ? 0 : sxy / sxx, 0};
            }
            double sx = 0, sy = 0, sxy = 0, sxx = 0;
            for (double[] p : pts) {
                sx += p[0];
                sy += p[1];
                sxy += p[0] * p[1];
                sxx += p[0] * p[0];
            }
            double den = n * sxx - sx * sx;
            if (den == 0) return new double[]{0, sy / n};
            double m = (n * sxy - sx * sy) / den;
            return new double[]{m, (sy - m * sx) / n};
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float l = dp(40), r = w - dp(12), t = dp(10), b = h - dp(30);
            stroke.setColor(muted);
            stroke.setStrokeWidth(dp(1.5f));
            c.drawLine(l, t, l, b, stroke);
            c.drawLine(l, b, r, b, stroke);
            label(c, xLabel, (l + r) / 2f, h - dp(6), muted, 11, Paint.Align.CENTER);
            c.save();
            c.rotate(-90, dp(12), (t + b) / 2f);
            label(c, yLabel, dp(12), (t + b) / 2f, muted, 11, Paint.Align.CENTER);
            c.restore();
            if (points == null || points.isEmpty()) {
                label(c, "Record readings to plot the graph", (l + r) / 2f, (t + b) / 2f, muted, 12, Paint.Align.CENTER);
                return;
            }
            double maxX = 0, maxY = 0;
            for (double[] p : points) {
                maxX = Math.max(maxX, p[0]);
                maxY = Math.max(maxY, p[1]);
            }
            maxX = nice(maxX * 1.1);
            maxY = nice(maxY * 1.1);
            label(c, fmt(maxX), r, b + dp(12), muted, 10, Paint.Align.RIGHT);
            label(c, fmt(maxY), l - dp(4), t + dp(10), muted, 10, Paint.Align.RIGHT);
            label(c, "0", l - dp(4), b, muted, 10, Paint.Align.RIGHT);
            fill.setColor(fg);
            for (double[] p : points) {
                float x = l + (float) (p[0] / maxX) * (r - l), y = b - (float) (p[1] / maxY) * (b - t);
                c.drawLine(x - dp(4), y - dp(4), x + dp(4), y + dp(4), stroke);
                c.drawLine(x - dp(4), y + dp(4), x + dp(4), y - dp(4), stroke);
            }
            if (points.size() >= 2) {
                double[] f = fit(points, throughOrigin);
                stroke.setColor(dark ? 0xFF8FB2FF : 0xFF0D3B8C);
                stroke.setStrokeWidth(dp(2));
                float y0 = b - (float) (f[1] / maxY) * (b - t);
                float y1 = b - (float) ((f[0] * maxX + f[1]) / maxY) * (b - t);
                c.save();
                c.clipRect(l, t, r, b);
                c.drawLine(l, y0, r, y1, stroke);
                c.restore();
            }
        }

        private static double nice(double v) {
            if (v <= 0) return 1;
            double e = Math.pow(10, Math.floor(Math.log10(v)));
            double m = v / e;
            double n = m <= 1 ? 1 : m <= 2 ? 2 : m <= 2.5 ? 2.5 : m <= 5 ? 5 : 10;
            return n * e;
        }
    }
}
