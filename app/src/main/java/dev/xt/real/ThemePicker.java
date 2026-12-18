package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class ThemePicker {
    private final ChoiceSheet sheet;
    private final Ui ui;
    private final LinearLayout preview;
    private final ImageView bubble;
    private final TextView caption;
    private final List<Tile> tiles = new ArrayList<>();
    private Settings.Theme selected;

    ThemePicker(Activity activity) {
        sheet = new ChoiceSheet(activity, activity.getString(R.string.theme));
        ui = sheet.ui;
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = ui.box(false);
        scroll.addView(content, MATCH, WRAP);
        sheet.body.addView(scroll, MATCH, WRAP);
        preview = ui.box(true);
        ui.pad(preview, 18, 18);
        LinearLayout text = ui.box(false);
        caption = ui.text(ui.c.getString(R.string.overlay_preview), 13, WHITE, true);
        ui.add(text, caption, 0);
        ui.add(text, ui.text(ui.c.getString(R.string.theme_sample), 17, WHITE, false), 8);
        ui.expand(preview, text);
        bubble = new ImageView(activity);
        preview.addView(bubble, ui.dp(48), ui.dp(48));
        ui.add(content, preview, 0);

        LinearLayout row = null;
        for (Settings.Theme theme : Settings.Theme.values()) {
            boolean first = tiles.size() % 2 == 0;
            if (first) {
                row = ui.box(true);
                ui.add(content, row, tiles.isEmpty() ? 18 : 10);
            }
            Tile tile = new Tile(new Ui(activity, theme));
            tiles.add(tile);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (!first) p.leftMargin = ui.dp(10);
            row.addView(tile, p);
        }
        select(ui);
    }

    void show(Consumer<Settings.Theme> save) {
        sheet.show(false, () -> save.accept(selected));
    }

    private void select(Ui colors) {
        selected = colors.theme;
        preview.setBackground(colors.gradient(19));
        caption.setTextColor(colors.glow);
        bubble.setImageDrawable(colors.bubble());
        colors.touch(sheet.done, colors.accent, 14);
        for (Tile tile : tiles) tile.update();
    }

    private final class Tile extends LinearLayout {
        final Ui colors;
        final ImageView mark;
        Tile(Ui colors) {
            super(colors.c);
            this.colors = colors;
            setOrientation(VERTICAL);
            ui.pad(this, 14, 13);
            LinearLayout header = ui.box(true);
            ui.expand(header, ui.text(ui.c.getString(colors.theme.label), 15, colors.ink, true));
            mark = new ImageView(ui.c);
            header.addView(mark, ui.dp(20), ui.dp(20));
            ui.add(this, header, 0);
            android.view.View strip = new android.view.View(ui.c);
            GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{colors.deep, colors.accent, colors.end, colors.glow});
            gradient.setCornerRadius(ui.dp(7));
            strip.setBackground(gradient);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, ui.dp(14));
            p.topMargin = ui.dp(12);
            addView(strip, p);
            setContentDescription(ui.c.getString(colors.theme.label));
            setOnClickListener(v -> select(colors));
        }

        void update() {
            boolean active = colors.theme == selected;
            colors.touch(this, active ? colors.tint : colors.bg, 16);
            GradientDrawable line = colors.shape(Color.TRANSPARENT, 16);
            line.setStroke(ui.dp(active ? 2 : 1), active ? colors.accent : colors.line);
            setForeground(line);
            sheet.check(this, mark, active, true);
            if (active) mark.setBackground(colors.shape(colors.accent, 10));
        }
    }
}
