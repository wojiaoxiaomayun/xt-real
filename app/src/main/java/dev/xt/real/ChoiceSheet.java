package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.Consumer;

/** Shared bottom sheet with a scrollable middle and a fixed action. */
final class ChoiceSheet {
    final Dialog dialog;
    final Ui ui;
    final LinearLayout body;
    final TextView done;

    ChoiceSheet(Activity activity, String title) {
        ui = new Ui(activity);
        dialog = new Dialog(activity, android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setDimAmount(.36f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root = ui.box(false);
        GradientDrawable bg = ui.shape(WHITE, 0);
        int r = ui.dp(28);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        root.setBackground(bg);
        root.setPadding(ui.dp(20), ui.dp(14), ui.dp(20), ui.dp(20));
        LinearLayout header = ui.box(true);
        TextView heading = ui.text(title, 21, ui.ink, true);
        heading.setAccessibilityHeading(true);
        ui.expand(header, heading);
        TextView close = ui.button("×", ui.muted, ui.bg, dialog::dismiss);
        close.setTextSize(22);
        close.setContentDescription(ui.c.getString(R.string.close));
        ui.pad(close, 0, 0);
        ui.touch(close, ui.bg, 20);
        header.addView(close, ui.dp(40), ui.dp(40));
        ui.add(root, header, 0);
        body = ui.box(false);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(MATCH, WRAP, 1);
        middle.topMargin = ui.dp(16);
        root.addView(body, middle);
        done = ui.button(ui.c.getString(R.string.done), WHITE, ui.accent, dialog::dismiss);
        done.setTextSize(16);
        done.setMinHeight(ui.dp(52));
        ui.add(root, done, 16);
        dialog.setContentView(root);
    }

    void show(boolean tall, Runnable save) {
        done.setOnClickListener(v -> {
            save.run();
            dialog.dismiss();
        });
        show(tall);
    }

    void show(boolean tall) {
        int width = ui.c.getResources().getDisplayMetrics().widthPixels;
        int height = ui.c.getResources().getDisplayMetrics().heightPixels;
        dialog.getWindow().setLayout(Math.min(width, ui.dp(540)),
                tall ? Math.min(ui.dp(720), Math.round(height * .84f)) : WRAP);
        dialog.show();
    }

    void check(View row, ImageView mark, boolean selected, boolean radio) {
        row.setSelected(selected);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(radio ? "android.widget.RadioButton" : "android.widget.CheckBox");
                info.setCheckable(true);
                info.setChecked(selected);
            }
        });
        GradientDrawable shape = ui.shape(selected ? ui.accent : WHITE, radio ? 12 : 7);
        if (!selected) shape.setStroke(ui.dp(2), blend(ui.muted, WHITE, .65f));
        mark.setBackground(shape);
        mark.setImageResource(selected ? R.drawable.ic_check : 0);
        ui.pad(mark, 2, 2);
    }

    void modes(Settings.Mode initial, boolean speech, Consumer<Settings.Mode> save) {
        ScrollView scroll = new ScrollView(ui.c);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout options = ui.box(false);
        scroll.addView(options, MATCH, WRAP);
        body.addView(scroll, MATCH, WRAP);
        Settings.Mode[] selected = {initial};
        for (Settings.Mode mode : Settings.Mode.values()) {
            ModeRow row = new ModeRow(mode, speech);
            row.bind(mode == initial);
            row.setOnClickListener(v -> {
                selected[0] = mode;
                for (int i = 0; i < options.getChildCount(); i++) {
                    ModeRow option = (ModeRow) options.getChildAt(i);
                    option.bind(option == v);
                }
            });
            ui.add(options, row, options.getChildCount() == 0 ? 0 : 10);
        }
        show(false, () -> save.accept(selected[0]));
    }

    private final class ModeRow extends LinearLayout {
        private final ImageView icon, mark;
        private final TextView name;

        ModeRow(Settings.Mode mode, boolean speech) {
            super(ui.c);
            setGravity(Gravity.CENTER_VERTICAL);
            ui.pad(this, 14, 16);
            icon = new ImageView(ui.c);
            icon.setImageResource(mode.icon);
            ui.pad(icon, 9, 9);
            addView(icon, ui.dp(42), ui.dp(42));
            LinearLayout labels = ui.box(false);
            ui.pad(labels, 12, 0);
            name = ui.text(ui.c.getString(mode.label(speech)), 16, ui.ink, true);
            ui.add(labels, name, 0);
            ui.add(labels, ui.text(ui.c.getString(mode.description(speech)), 13, ui.muted, false), 5);
            ui.expand(this, labels);
            mark = new ImageView(ui.c);
            addView(mark, ui.dp(22), ui.dp(22));
            setContentDescription(name.getText() + ". " + ui.c.getString(mode.description(speech)));
        }

        void bind(boolean selected) {
            ui.touch(this, selected ? blend(ui.tint, WHITE, .28f) : ui.bg, 18);
            GradientDrawable border = ui.shape(Color.TRANSPARENT, 18);
            if (selected) border.setStroke(ui.dp(2), ui.accent);
            setForeground(border);
            icon.setBackground(ui.shape(selected ? ui.accent : ui.tint, 13));
            icon.setColorFilter(selected ? WHITE : ui.accent);
            name.setTextColor(selected ? ui.accent : ui.ink);
            check(this, mark, selected, true);
        }
    }
}
