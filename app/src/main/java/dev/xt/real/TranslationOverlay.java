package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.Consumer;

final class TranslationOverlay {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WindowManager wm;
    private final WindowManager.LayoutParams params;
    private final LinearLayout panel;
    private final ScrollView scroll;
    private final TextView title, output, paste, stop;
    private Runnable dismissPicker, stopAudio;
    private boolean speech;
    private final Runnable hide = this::clear;
    private final Ui ui;
    private boolean attached, dismissed;
    private Consumer<String> pendingPaste;
    private final Runnable pasteTimeout = () -> finishPaste(null);

    TranslationOverlay(Context c, Runnable onPaste) {
        ui = new Ui(c);
        wm = c.getSystemService(WindowManager.class);
        params = new WindowManager.LayoutParams(WRAP, WRAP,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = ui.dp(84);
        panel = new LinearLayout(c) {
            @Override public void onWindowFocusChanged(boolean hasFocus) {
                super.onWindowFocusChanged(hasFocus);
                if (hasFocus && pendingPaste != null && acceptingFocus()) readClipboard();
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.gradient(20));
        panel.setElevation(ui.dp(6));
        LinearLayout top = ui.box(true);
        title = ui.text("", 13, ui.glow, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setMinHeight(ui.dp(46));
        ui.pad(title, 18, 6);
        ui.expand(top, title);
        paste = pasteButton(onPaste);
        paste.setVisibility(View.GONE);
        top.addView(paste, WRAP, WRAP);
        stop = pasteButton(this::clear);
        stop.setText(R.string.stop);
        stop.setContentDescription(ui.c.getString(R.string.stop_speech));
        stop.setCompoundDrawablesRelative(null, null, null, null);
        stop.setVisibility(View.GONE);
        top.addView(stop, WRAP, WRAP);
        TextView close = ui.button("×", WHITE, 0, this::clear);
        close.setTextSize(20);
        close.setTypeface(Typeface.DEFAULT);
        close.setContentDescription(ui.c.getString(R.string.close_overlay));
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

    private TextView pasteButton(Runnable onPaste) {
        TextView button = ui.button(ui.c.getString(R.string.paste), WHITE, 0, onPaste);
        button.setContentDescription(ui.c.getString(R.string.paste_translate));
        button.setTextSize(13);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        Drawable icon = ui.c.getDrawable(R.drawable.ic_paste).mutate();
        icon.setBounds(0, 0, ui.dp(15), ui.dp(15));
        icon.setTint(WHITE);
        button.setCompoundDrawablesRelative(icon, null, null, null);
        button.setCompoundDrawablePadding(ui.dp(4));
        // Inset only the artwork. The full 48 dp height remains tappable.
        GradientDrawable chip = ui.shape(0x24ffffff, 24);
        chip.setStroke(Math.max(1, ui.dp(1) / 2), 0x55ffffff);
        RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(0x42ffffff), chip, ui.shape(WHITE, 24));
        button.setBackground(new InsetDrawable(ripple, ui.dp(3), ui.dp(10), ui.dp(3), ui.dp(10)));
        ui.pad(button, 13, 14);
        return button;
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

    void offerPick(Runnable dismissPicker) {
        offerPick(dismissPicker, false);
    }

    private void pasteMode(boolean speech) {
        this.speech = speech;
        paste.setContentDescription(speech ? ui.c.getString(R.string.paste_read) : ui.c.getString(R.string.paste_translate));
    }

    void offerPick(Runnable dismissPicker, boolean speech) {
        pasteMode(speech);
        this.dismissPicker = dismissPicker;
        direction(speech ? ui.c.getString(R.string.tap_read) : ui.c.getString(R.string.pick_text));
        scroll.setVisibility(View.GONE);
        paste.setVisibility(View.VISIBLE);
        show("", false);
        if (!attached) clear();
    }

    private void stopPicking() {
        if (dismissPicker == null) return;
        dismissPicker.run();
        dismissPicker = null;
        paste.setVisibility(View.GONE);
        scroll.setVisibility(View.VISIBLE);
    }

    void begin(String direction) {
        paste.setVisibility(View.GONE);
        direction(direction);
        show(ui.c.getString(R.string.translating), false);
    }

    void offerPaste(String reason) {
        offerPaste(reason, false);
    }

    void offerPaste(String reason, boolean speech) {
        pasteMode(speech);
        direction(speech ? ui.c.getString(R.string.read_language, ui.c.getString(VoicePack.current(ui.c).language)) : ui.c.getString(R.string.manual_translation));
        paste.setVisibility(View.VISIBLE);
        show(reason, false);
        main.postDelayed(hide, 15000);
    }

    boolean pasting() { return pendingPaste != null; }

    boolean beginSpeech(Runnable cancel) {
        paste.setVisibility(View.GONE);
        stop.setVisibility(View.VISIBLE);
        stopAudio = cancel;
        direction(ui.c.getString(R.string.read_language, ui.c.getString(VoicePack.current(ui.c).language)));
        show(ui.c.getString(R.string.synthesizing), false);
        if (!attached) clear();
        return attached;
    }

    void speechStatus(String state, boolean done) {
        if (done) {
            stopAudio = null;
            stop.setVisibility(View.GONE);
        }
        show(state, done);
    }

    // Only the already-visible panel takes focus, without opening the keyboard or an activity.
    void requestPaste(Consumer<String> callback) {
        if (!attached || pasting() || paste.getVisibility() != View.VISIBLE) return;
        // Remove the full-screen touch layer before this same panel requests clipboard focus.
        if (dismissPicker != null) {
            stopPicking();
            direction(speech ? ui.c.getString(R.string.paste_read) : ui.c.getString(R.string.paste_translate));
            show(ui.c.getString(R.string.pasting), false);
        }
        pendingPaste = callback;
        main.removeCallbacks(hide);
        paste.setEnabled(false);
        params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        params.flags |= WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        main.postDelayed(pasteTimeout, 1200);
        wm.updateViewLayout(panel, params);
    }

    private boolean acceptingFocus() {
        return (params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0;
    }

    private void readClipboard() {
        String text = null;
        try {
            text = plainText(ui.c.getSystemService(ClipboardManager.class).getPrimaryClip());
        } catch (SecurityException denied) {
            // The user can retry in this panel if the system declined the paste.
        }
        finishPaste(text);
    }

    static String plainText(ClipData clip) {
        if (clip == null || clip.getItemCount() != 1) return null;
        PersistableBundle extras = clip.getDescription().getExtras();
        if (extras != null && extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE)) return null;
        CharSequence text = clip.getItemAt(0).getText();
        return text == null ? null : text.toString().trim();
    }

    private void releaseFocus() {
        main.removeCallbacks(pasteTimeout);
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        params.flags &= ~WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        paste.setEnabled(true);
    }

    private void finishPaste(String text) {
        Consumer<String> request = pendingPaste;
        if (request == null || !acceptingFocus()) return;
        releaseFocus();
        wm.updateViewLayout(panel, params);
        // Allow WindowManager to return focus to the original app before checking its identity.
        main.postDelayed(() -> {
            if (pendingPaste != request) return;
            pendingPaste = null;
            request.accept(text);
        }, 100);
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
        output.setText(translation);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        if (done) {
            main.postDelayed(hide, Math.min(30000, 7500 + translation.length() * 120L));
        }
    }

    void clear() {
        if (stopAudio != null) stopAudio.run();
        stopAudio = null;
        stop.setVisibility(View.GONE);
        stopPicking();
        pendingPaste = null;
        releaseFocus();
        main.removeCallbacks(hide);
        dismissed = true;
        paste.setVisibility(View.GONE);
        output.setText("");
        if (attached) {
            wm.removeViewImmediate(panel);
            attached = false;
        }
    }
}
