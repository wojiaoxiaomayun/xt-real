package dev.xt.real;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xfff3f6f5, INK = 0xff172e30, GREEN = 0xff076c60, MUTED = 0xff556c6b;
    static final int PALE = 0xffe2f4ed, WHITE = 0xffffffff, LINE = 0xffe5edeb;
    static final int MATCH = -1, WRAP = -2;
    final Context c;
    Ui(Context context) { c = context; }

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
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x25058b78),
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
