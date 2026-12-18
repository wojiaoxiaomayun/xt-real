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
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** A small movable button. The one-shot touch layer exists only after explicit activation. */
final class ManualOverlay {
    interface Listener {
        void onStartPicking();
        void onStartSpeaking();
        void onPick(int screenX, int screenY);
        void onCancelPicking();
    }

    private final Ui ui;
    private final WindowManager wm;
    private final Listener listener;
    private final ImageButton button, speaker;
    private final LinearLayout pair;
    private View dock;
    private final FrameLayout picker;
    private final TextView hint;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::cancel;
    private final WindowManager.LayoutParams position;
    private boolean visible, picking;

    @SuppressLint("ClickableViewAccessibility")
    ManualOverlay(Context context, Listener listener) {
        this.listener = listener;
        ui = new Ui(context);
        wm = context.getSystemService(WindowManager.class);
        position = params(ui.dp(52), ui.dp(52));
        position.gravity = Gravity.TOP | Gravity.END;
        position.x = ui.dp(8);
        position.y = context.getResources().getDisplayMetrics().heightPixels / 3;
        pair = ui.box(false);
        pair.setClipChildren(false);
        button = control(context, false);
        speaker = control(context, true);
        picker = new FrameLayout(context);
        picker.setBackgroundColor(0x22000000 | (ui.deep & 0xffffff));
        hint = ui.button(ui.c.getString(R.string.pick_translation), WHITE, ui.deep, this::cancel);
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

    @SuppressLint("ClickableViewAccessibility")
    private ImageButton control(Context context, boolean speech) {
        ImageButton control = new ImageButton(context, null, 0);
        control.setImageDrawable(speech ? ui.speechBubble() : ui.bubble());
        control.setOnClickListener(v -> {
            if (!visible || picking) return;
            if (speech) listener.onStartSpeaking();
            else listener.onStartPicking();
        });
        ui.touch(control, ui.accent, 26);
        ui.pad(control, 0, 0);
        control.setContentDescription(speech ? ui.c.getString(R.string.bubble_speech) : ui.c.getString(R.string.bubble_translation));
        control.setElevation(ui.dp(5));
        int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        control.setOnTouchListener(new View.OnTouchListener() {
            int start;
            float down;
            boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        start = position.y;
                        down = e.getRawY();
                        moved = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        int dy = Math.round(e.getRawY() - down);
                        if (Math.abs(dy) > slop) {
                            moved = true;
                            v.setPressed(false);
                        }
                        if (moved && visible) {
                            int limit = v.getResources().getDisplayMetrics().heightPixels - position.height - ui.dp(60);
                            position.y = Math.max(0, Math.min(limit, start + dy));
                            wm.updateViewLayout(dock, position);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        v.setPressed(false);
                        if (!moved) v.performClick();
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        break;
                }
                return true;
            }
        });

        return control;
    }

    private WindowManager.LayoutParams params(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
    }

    private boolean add(View view, WindowManager.LayoutParams params) {
        try {
            wm.addView(view, params);
            return true;
        } catch (WindowManager.BadTokenException | SecurityException failure) {
            Toast.makeText(ui.c, ui.c.getString(R.string.overlay_unavailable), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    void show(boolean translate, boolean speech) {
        if (visible || (!translate && !speech)) return;
        pair.removeAllViews();
        position.height = ui.dp(52);
        if (translate && speech) {
            pair.addView(button, MATCH, ui.dp(52));
            LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(MATCH, ui.dp(52));
            below.topMargin = ui.dp(10);
            pair.addView(speaker, below);
            position.height = 2 * ui.dp(52) + below.topMargin;
            dock = pair;
        } else dock = speech ? speaker : button;
        position.y = Math.max(0, Math.min(position.y,
                ui.c.getResources().getDisplayMetrics().heightPixels - position.height - ui.dp(60)));
        visible = add(dock, position);
    }

    void showPicker(boolean combined, boolean speech) {
        if (!visible || picking) return;
        hint.setText(speech ? ui.c.getString(R.string.pick_speech) : ui.c.getString(R.string.pick_translation));
        hint.setVisibility(combined ? View.GONE : View.VISIBLE);
        picking = add(picker, params(MATCH, MATCH));
        if (picking) {
            dock.setVisibility(View.INVISIBLE);
            main.postDelayed(timeout, 10000);
        }
    }

    boolean picking() { return picking; }

    private void cancel() {
        if (!picking) return;
        dismiss();
        listener.onCancelPicking();
    }

    void dismiss() {
        if (!picking) return;
        main.removeCallbacks(timeout);
        picking = false;
        wm.removeViewImmediate(picker);
        dock.setVisibility(View.VISIBLE);
    }

    void hide() {
        dismiss();
        if (visible) {
            wm.removeViewImmediate(dock);
            visible = false;
        }
    }
}
