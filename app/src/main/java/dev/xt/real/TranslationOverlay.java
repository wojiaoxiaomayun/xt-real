package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;

final class TranslationOverlay {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WindowManager wm;
    private final WindowManager.LayoutParams params;
    private final LinearLayout panel;
    private final ScrollView scroll;
    private final TextView title, output;
    private final ArrayDeque<String> recent = new ArrayDeque<>();
    private final Runnable hide = this::clear;
    private final Ui ui;
    private boolean attached, dismissed;

    TranslationOverlay(Context c) {
        ui = new Ui(c);
        wm = c.getSystemService(WindowManager.class);
        params = new WindowManager.LayoutParams(WRAP, WRAP,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = ui.dp(84);
        panel = ui.box(false);
        panel.setBackground(ui.shape(0xf51a3334, 20));
        panel.setElevation(ui.dp(6));
        LinearLayout top = ui.box(true);
        title = ui.text("", 13, 0xffa0f1d2, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setMinHeight(ui.dp(46));
        ui.pad(title, 18, 6);
        ui.expand(top, title);
        TextView close = ui.button("×", WHITE, 0, this::clear);
        close.setTextSize(21);
        close.setContentDescription("关闭本条译文");
        top.addView(close, ui.dp(48), ui.dp(48));
        ui.add(panel, top, 0);
        scroll = new ScrollView(c) {
            @Override protected void onMeasure(int width, int height) {
                int cap = Math.min(ui.dp(210), getResources().getDisplayMetrics().heightPixels / 3);
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(
                        Math.min(cap, MeasureSpec.getSize(height)), MeasureSpec.AT_MOST));
            }
        };
        output = ui.text("", 17, WHITE, false);
        output.setPadding(ui.dp(18), 0, ui.dp(18), ui.dp(16));
        scroll.addView(output, MATCH, WRAP);
        ui.add(panel, scroll, 0);
        enableDrag();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void enableDrag() {
        title.setOnTouchListener(new View.OnTouchListener() {
            int origin;
            float down;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    origin = params.y;
                    down = e.getRawY();
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && attached) {
                    int max = v.getResources().getDisplayMetrics().heightPixels - panel.getHeight() - ui.dp(54);
                    params.y = Math.max(0, Math.min(max, origin + Math.round(e.getRawY() - down)));
                    wm.updateViewLayout(panel, params);
                }
                return true;
            }
        });
    }

    void begin(String direction) {
        direction(direction);
        show("翻译中…", false);
    }

    private void direction(String direction) {
        dismissed = false;
        main.removeCallbacks(hide);
        setDirection(direction);
    }

    void setDirection(String direction) {
        title.setText(ui.c.getString(R.string.overlay_title, direction));
    }

    void show(String translation, boolean done) {
        if (dismissed) return;
        if (!attached) {
            DisplayMetrics metrics = panel.getResources().getDisplayMetrics();
            params.width = Math.min(ui.dp(440), metrics.widthPixels - ui.dp(28));
            try {
                wm.addView(panel, params);
                attached = true;
            } catch (WindowManager.BadTokenException | SecurityException e) {
                dismissed = true;
                return;
            }
        }
        StringBuilder value = new StringBuilder();
        for (String previous : recent) value.append(previous).append("\n\n");
        output.setText(value.append(translation));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        if (done) {
            if (recent.size() == 2) recent.removeFirst();
            recent.addLast(translation);
            main.postDelayed(hide, Math.min(30000, 7500 + translation.length() * 120L));
        }
    }

    void clear() {
        main.removeCallbacks(hide);
        dismissed = true;
        recent.clear();
        output.setText("");
        if (attached) {
            wm.removeViewImmediate(panel);
            attached = false;
        }
    }
}
