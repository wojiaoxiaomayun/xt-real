package dev.xt.real;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int WHITE = Color.WHITE;
    static final int MATCH = -1, WRAP = -2;
    final Context c;
    final Settings.Theme theme;
    final int accent, deep, end, glow, tint, bg, ink, muted, line;
    Ui(Context context) { this(context, Settings.Theme.current(context)); }

    Ui(Context context, Settings.Theme theme) {
        this.theme = theme;
        c = new ContextThemeWrapper(context, theme.style);
        TypedArray colors = c.obtainStyledAttributes(R.styleable.Palette);
        try {
            accent = colors.getColor(R.styleable.Palette_android_colorAccent, 0);
            deep = colors.getColor(R.styleable.Palette_xtDeep, 0);
            end = colors.getColor(R.styleable.Palette_xtEnd, 0);
            glow = colors.getColor(R.styleable.Palette_xtGlow, 0);
            tint = colors.getColor(R.styleable.Palette_xtTint, 0);
            bg = colors.getColor(R.styleable.Palette_xtCanvas, WHITE);
        } finally { colors.recycle(); }
        ink = blend(deep, 0xff151b29, .55f);
        muted = blend(deep, 0xff687083, .8f);
        line = blend(deep, WHITE, .89f);
    }

    static int blend(int a, int b, float ratio) {
        return Color.rgb(Math.round(Color.red(a) * (1 - ratio) + Color.red(b) * ratio),
                Math.round(Color.green(a) * (1 - ratio) + Color.green(b) * ratio),
                Math.round(Color.blue(a) * (1 - ratio) + Color.blue(b) * ratio));
    }

    GradientDrawable gradient(int radius) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{deep, end});
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    Drawable bubble() {
        return floatingIcon(R.drawable.ic_floating_translate);
    }

    Drawable speechBubble() {
        return floatingIcon(R.drawable.ic_floating_speech);
    }

    private Drawable floatingIcon(int icon) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{blend(end, glow, .35f), accent, deep});
        base.setShape(GradientDrawable.OVAL);
        return new LayerDrawable(new Drawable[]{base, c.getDrawable(icon)});
    }

    int dp(int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    LinearLayout box(boolean horizontal) {
        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (horizontal) layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    void pad(View v, int x, int y) { v.setPadding(dp(x), dp(y), dp(x), dp(y)); }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    void touch(View v, int color, int radius) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf((accent & 0xffffff) | 0x29000000),
                shape(color, radius), shape(WHITE, radius)));
        v.setFocusable(true);
    }

    TextView text(String value, int size, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(dp(2), 1f);
        return tv;
    }

    TextView button(String value, int color, int bg, Runnable action) {
        TextView tv = text(value, 15, color, true);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(48));
        pad(tv, 12, 10);
        touch(tv, bg, 14);
        tv.setOnClickListener(v -> action.run());
        tv.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return tv;
    }

    void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(margin);
        parent.addView(child, p);
    }

    void expand(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(0, WRAP, 1));
    }
}
