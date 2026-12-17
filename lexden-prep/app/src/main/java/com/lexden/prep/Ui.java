package com.lexden.prep;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Colours and small view helpers. All screens are built in code to keep the app light. */
final class Ui {
    static final int BRAND = 0xFF0D3B8C;
    static final int BRAND_DARK = 0xFF082A66;
    static final int ACCENT = 0xFFFFC300;
    static final int GOOD = 0xFF2E7D32;
    static final int BAD = 0xFFC62828;
    static final int WHITE = 0xFFFFFFFF;

    final Context c;
    final boolean dark;
    final int bg;
    final int card;
    final int fg;
    final int muted;
    final int line;
    final int chosen;
    final int goodSoft;
    final int badSoft;
    /** Text colours for right/wrong that stay readable on both page and tinted panels. */
    final int good;
    final int bad;
    final int link;

    Ui(Context c, Store store) {
        this.c = c;
        int mode = store.themeMode();
        boolean systemDark = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = mode == Store.THEME_DARK || (mode == Store.THEME_SYSTEM && systemDark);
        bg = dark ? 0xFF0B1220 : 0xFFF2F5FA;
        card = dark ? 0xFF17233A : 0xFFFFFFFF;
        fg = dark ? 0xFFE8ECF4 : 0xFF14213D;
        muted = dark ? 0xFF9AA7BD : 0xFF5B6475;
        line = dark ? 0xFF2A3854 : 0xFFDCE2EC;
        chosen = dark ? 0xFF2D5BB8 : 0xFFDCE7FB;
        goodSoft = dark ? 0xFF1B3D27 : 0xFFE3F3E5;
        badSoft = dark ? 0xFF4A2026 : 0xFFFBE4E4;
        good = dark ? 0xFF8EE39E : GOOD;
        bad = dark ? 0xFFFF9C94 : BAD;
        link = dark ? 0xFF8FB2FF : BRAND;
    }

    int dp(int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Status bar in brand blue; navigation bar matches the page. */
    void styleWindow(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(BRAND_DARK);
        w.setNavigationBarColor(bg);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(flags);
        decor.setBackgroundColor(bg);
    }

    AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(c, dark ? R.style.Dialog_LexdenPrep_Dark : R.style.Dialog_LexdenPrep);
    }

    GradientDrawable round(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    GradientDrawable outlined(int color, int stroke, int radiusDp) {
        GradientDrawable d = round(color, radiusDp);
        d.setStroke(dp(1), stroke);
        return d;
    }

    Drawable ripple(Drawable content) {
        int rippleColor = dark ? 0x33FFFFFF : 0x220D3B8C;
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    TextView text(CharSequence value, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    TextView bold(CharSequence value, int sp, int color) {
        TextView t = text(value, sp, color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** A tappable rounded block. */
    TextView button(CharSequence label, int background, int foreground, View.OnClickListener onClick) {
        TextView b = bold(label, 15, foreground);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setBackground(ripple(round(background, 12)));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(onClick);
        return b;
    }

    /** Secondary button: page-coloured with an outline. */
    TextView outlineButton(CharSequence label, View.OnClickListener onClick) {
        TextView b = button(label, card, fg, onClick);
        b.setBackground(ripple(outlined(card, line, 12)));
        return b;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** White (or dark) rounded panel with padding. */
    LinearLayout panel() {
        LinearLayout p = column();
        p.setBackground(outlined(card, line, 16));
        p.setPadding(dp(16), dp(14), dp(16), dp(14));
        return p;
    }

    /** Small rounded "LD" badge used in headers. */
    View badge(int sizeDp) {
        TextView t = bold("LD", Math.max(12, sizeDp / 3), WHITE);
        t.setGravity(Gravity.CENTER);
        GradientDrawable d = round(BRAND, sizeDp / 4);
        d.setStroke(dp(2), ACCENT);
        t.setBackground(d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        t.setLayoutParams(lp);
        return t;
    }

    /** Horizontal bar showing a percentage. */
    View bar(int percent, int color) {
        LinearLayout track = row();
        track.setBackground(round(line, 4));
        View fill = new View(c);
        fill.setBackground(round(color, 4));
        int p = Math.max(0, Math.min(100, percent));
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(8), p));
        View rest = new View(c);
        track.addView(rest, new LinearLayout.LayoutParams(0, dp(8), 100 - p));
        return track;
    }

    int scoreColor(int percent) {
        if (percent >= 70) return good;
        if (percent >= 50) return dark ? 0xFFFFC94D : 0xFFB57A00;
        return bad;
    }

    LinearLayout.LayoutParams full(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }

    LinearLayout.LayoutParams wrapCenter(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    LinearLayout.LayoutParams weight(int sideDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(sideDp);
        lp.rightMargin = dp(sideDp);
        return lp;
    }

    /** A reading passage that can be folded away to leave room for the question. */
    View passagePanel(String title, String body, boolean open, View.OnClickListener toggle) {
        LinearLayout p = column();
        p.setBackground(outlined(dark ? 0xFF132038 : 0xFFF7F9FD, line, 16));
        p.setPadding(dp(16), dp(4), dp(16), dp(open ? 14 : 4));
        LinearLayout head = row();
        head.setMinimumHeight(dp(44));
        head.setClickable(true);
        head.setOnClickListener(toggle);
        head.setContentDescription(title + (open ? ", tap to hide the passage" : ", tap to read the passage"));
        head.addView(bold(title, 14, link), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(text(open ? "Hide ▲" : "Read ▼", 13, link));
        p.addView(head);
        if (open) p.addView(text(body, 15, fg), full(2));
        return p;
    }

    /** Brand-coloured top bar with a back arrow, a title and an optional subtitle. */
    LinearLayout topBar(String title, String subtitle, View.OnClickListener onBack) {
        LinearLayout h = row();
        h.setBackgroundColor(BRAND);
        h.setPadding(dp(4), dp(6), dp(12), dp(6));
        TextView back = bold("←", 24, WHITE);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        back.setBackground(ripple(round(BRAND, 24)));
        back.setClickable(true);
        back.setOnClickListener(onBack);
        h.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout titles = column();
        titles.setPadding(dp(4), 0, 0, 0);
        TextView t = bold(title, 18, WHITE);
        t.setMaxLines(2);
        titles.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) titles.addView(text(subtitle, 12, 0xFFC9D6F2));
        h.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return h;
    }

    /** A tappable row with a title, a detail line and a chevron. */
    LinearLayout navRow(CharSequence title, CharSequence detail, int detailColor, View.OnClickListener onClick) {
        LinearLayout r = row();
        r.setPadding(0, dp(8), 0, dp(8));
        r.setMinimumHeight(dp(52));
        r.setBackground(ripple(round(card, 8)));
        r.setClickable(true);
        r.setOnClickListener(onClick);
        LinearLayout texts = column();
        texts.addView(text(title, 16, fg));
        if (detail != null && detail.length() > 0) texts.addView(text(detail, 13, detailColor));
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(bold("›", 22, muted));
        r.setContentDescription(title + (detail == null ? "" : ", " + detail));
        return r;
    }

    View divider() {
        View d = new View(c);
        d.setBackgroundColor(line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        d.setLayoutParams(lp);
        return d;
    }

    /** A labelled box with a coloured edge, for key ideas, tips and warnings in lessons. */
    LinearLayout callout(String label, CharSequence body, int color) {
        LinearLayout box = row();
        box.setGravity(Gravity.TOP);
        box.setBackground(outlined(card, line, 12));
        View edge = new View(c);
        edge.setBackground(round(color, 3));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(5), ViewGroup.LayoutParams.MATCH_PARENT);
        box.addView(edge, elp);
        LinearLayout texts = column();
        texts.setPadding(dp(12), dp(10), dp(12), dp(12));
        texts.addView(bold(label, 13, color));
        TextView t = text(body, 16, fg);
        t.setPadding(0, dp(4), 0, 0);
        texts.addView(t);
        box.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return box;
    }

    /** Colour used for "remember" and analogy boxes. */
    int amber() {
        return dark ? 0xFFFFD166 : 0xFF8A5A00;
    }

    /** A small tag such as "Hard", coloured by difficulty, for question headers. */
    TextView levelTag(String level) {
        int color = "easy".equals(level) ? good : "hard".equals(level) ? bad : (dark ? 0xFFFFD166 : 0xFF8A5A00);
        TextView t = bold(Questions.levelName(level), 11, color);
        t.setPadding(dp(8), dp(2), dp(8), dp(2));
        t.setBackground(outlined(card, color, 10));
        return t;
    }

    /** mm:ss, or h:mm:ss from one hour up. */
    static String clock(long ms) {
        long s = Math.max(0L, ms / 1000L);
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    /** Section heading inside a page. */
    TextView heading(CharSequence value) {
        TextView t = bold(value, 13, muted);
        t.setAllCaps(true);
        t.setLetterSpacing(0.06f);
        return t;
    }
}
