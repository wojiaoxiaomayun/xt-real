package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/** A small movable button. The one-shot touch layer exists only after explicit activation. */
final class ManualOverlay {
    interface Listener {
        void onStartPicking();
        void onCancelPicking();
        void onPick(int screenX, int screenY);
    }

    private final Ui ui;
    private final WindowManager wm;
    private final Listener listener;
    private final TextView button;
    private final FrameLayout picker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::cancel;
    private final WindowManager.LayoutParams position;
    private boolean visible, picking;

    @SuppressLint("ClickableViewAccessibility")
    ManualOverlay(Context context, Listener listener) {
        this.listener = listener;
        ui = new Ui(context);
        wm = context.getSystemService(WindowManager.class);
        position = params(ui.dp(50), ui.dp(50));
        position.gravity = Gravity.TOP | Gravity.END;
        position.x = ui.dp(8);
        position.y = context.getResources().getDisplayMetrics().heightPixels / 3;
        button = ui.button("译", WHITE, GREEN, this::activate);
        ui.touch(button, GREEN, 25);
        ui.pad(button, 0, 0);
        button.setTextSize(19);
        button.setContentDescription("点选消息翻译");
        button.setElevation(ui.dp(5));
        int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        button.setOnTouchListener(new View.OnTouchListener() {
            int start;
            float down;
            boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        start = position.y;
                        down = e.getRawY();
                        moved = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        int dy = Math.round(e.getRawY() - down);
                        if (Math.abs(dy) > slop) moved = true;
                        if (moved && visible) {
                            int limit = v.getResources().getDisplayMetrics().heightPixels - ui.dp(112);
                            position.y = Math.max(0, Math.min(limit, start + dy));
                            wm.updateViewLayout(button, position);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        if (!moved) v.performClick();
                        break;
                }
                return true;
            }
        });

        picker = new FrameLayout(context);
        picker.setBackgroundColor(0x2200362d);
        TextView hint = ui.button("点一下要翻译的文字　 ·　取消 ×", WHITE, 0xf0163835, this::cancel);
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(WRAP, WRAP,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hintParams.topMargin = ui.dp(8);
        picker.addView(hint, hintParams);
        picker.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && picking) {
                int x = Math.round(e.getRawX()), y = Math.round(e.getRawY());
                dismiss();
                listener.onPick(x, y);
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL
                    || e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) cancel();
            return true;
        });
    }

    private WindowManager.LayoutParams params(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_SECURE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
    }

    private boolean add(View view, WindowManager.LayoutParams params) {
        try {
            wm.addView(view, params);
            return true;
        } catch (WindowManager.BadTokenException | SecurityException failure) {
            Toast.makeText(ui.c, "随译浮窗不可用，请重新开启无障碍服务", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    void show() {
        if (!visible) visible = add(button, position);
    }

    private void activate() {
        if (visible && !picking) listener.onStartPicking();
    }

    void showPicker() {
        if (!visible || picking) return;
        picking = add(picker, params(MATCH, MATCH));
        if (picking) {
            button.setVisibility(View.INVISIBLE);
            main.postDelayed(timeout, 10000);
        } else listener.onCancelPicking();
    }

    boolean picking() { return picking; }

    private void cancel() {
        if (!picking) return;
        dismiss();
        listener.onCancelPicking();
    }

    private void dismiss() {
        if (!picking) return;
        main.removeCallbacks(timeout);
        picking = false;
        wm.removeViewImmediate(picker);
        button.setVisibility(View.VISIBLE);
    }

    void hide() {
        dismiss();
        if (visible) {
            wm.removeViewImmediate(button);
            visible = false;
        }
    }
}
