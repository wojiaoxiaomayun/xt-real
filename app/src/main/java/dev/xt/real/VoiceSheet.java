package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class VoiceSheet {
    static void languages(MainActivity activity) {
        ChoiceSheet menu = new ChoiceSheet(activity, activity.getString(R.string.language_pack));
        Ui ui = menu.ui;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = ui.box(false);
        scroll.addView(list, MATCH, WRAP);
        menu.body.addView(scroll, MATCH, WRAP);
        VoicePack active = VoicePack.current(activity);
        VoicePack[] choice = {active};
        Runnable update = () -> {
            menu.done.setText(choice[0].lang.equals("en") ? activity.getString(R.string.choose_english) :
                    choice[0].ready(activity) ? activity.getString(R.string.switch_language, activity.getString(choice[0].language))
                            : activity.getString(R.string.import_pack, activity.getString(choice[0].language)));
            for (int i = 0; i < list.getChildCount(); i++) {
                LinearLayout row = (LinearLayout) list.getChildAt(i);
                boolean chosen = row.getTag() == choice[0];
                ui.touch(row, chosen ? ui.tint : ui.bg, 15);
                menu.check(row, (ImageView) row.getChildAt(2), chosen, true);
            }
        };
        for (VoicePack pack : VoicePack.values()) {
            if (pack == VoicePack.FULL) continue;
            VoicePack option = pack == VoicePack.LIGHT && (active == VoicePack.FULL ||
                    (!pack.ready(activity) && VoicePack.FULL.ready(activity))) ? VoicePack.FULL : pack;
            LinearLayout row = ui.box(true);
            row.setTag(option);
            ui.pad(row, 15, 14);
            ui.expand(row, ui.text(activity.getString(option.language), 16, ui.ink, true));
            boolean installed = option.ready(activity);
            String state = installed ? (option == active ? activity.getString(R.string.in_use) : activity.getString(R.string.imported)) :
                    option == VoicePack.LIGHT ? "31M / 40M" : activity.getString(R.string.missing_full);
            TextView tag = ui.text(state, 13, installed ? ui.accent : ui.muted, false);
            ui.pad(tag, 10, 0);
            row.addView(tag);
            row.addView(new ImageView(ui.c), ui.dp(21), ui.dp(21));
            row.setOnClickListener(v -> { choice[0] = option; update.run(); });
            ui.add(list, row, list.getChildCount() > 0 ? 7 : 0);
        }
        update.run();
        menu.show(true, () -> {
            VoicePack voice = choice[0];
            if (voice.lang.equals("en") || !voice.ready(activity)) activity.voiceModel(voice);
            else new Settings(activity).prefs.edit().putString(Settings.VOICE, voice.id).apply();
            activity.refresh();
        });
    }

    private final MainActivity activity;
    private final Engine engine;
    private final ChoiceSheet sheet;
    private final Ui ui;
    private final LinearLayout models;
    private final TextView help, site, remove;
    private VoicePack selected;

    VoiceSheet(MainActivity activity, Engine engine, VoicePack initial) {
        this.activity = activity;
        this.engine = engine;
        sheet = new ChoiceSheet(activity, activity.getString(R.string.voice_title, activity.getString(initial.language)));
        ui = sheet.ui;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = ui.box(false);
        scroll.addView(content, MATCH, WRAP);
        sheet.body.addView(scroll, MATCH, WRAP);
        models = ui.box(false);
        ui.add(content, models, 0);
        for (VoicePack voice : VoicePack.values()) {
            if (!voice.lang.equals(initial.lang)) continue;
            LinearLayout card = ui.box(true);
            card.setTag(voice);
            ui.pad(card, 16, 15);
            ImageView icon = new ImageView(ui.c);
            icon.setImageResource(R.drawable.ic_wave);
            icon.setColorFilter(ui.accent);
            card.addView(icon, ui.dp(26), ui.dp(26));
            LinearLayout labels = ui.box(false);
            ui.pad(labels, 12, 0);
            ui.add(labels, ui.text(voice.label, 16, ui.ink, true), 0);
            String detail = voice.ready(activity) ? activity.getString(R.string.imported_model, activity.getString(voice.language))
                    : activity.getString(voice.detail);
            ui.add(labels, ui.text(detail, 13, ui.muted, false), 5);
            ui.expand(card, labels);
            ImageView mark = new ImageView(ui.c);
            card.addView(mark, ui.dp(22), ui.dp(22));
            card.setOnClickListener(v -> select(voice));
            card.setContentDescription(voice.label + " · " + detail);
            ui.add(models, card, models.getChildCount() == 0 ? 0 : 10);
        }
        help = ui.text("", 14, ui.muted, false);
        help.setLineSpacing(ui.dp(5), 1);
        ui.add(content, help, 16);
        site = ui.button(activity.getString(R.string.model_files), ui.accent, 0, () ->
                activity.open(new Intent(Intent.ACTION_VIEW, Uri.parse(selected.url()))));
        ui.add(content, site, 4);
        remove = ui.button(activity.getString(R.string.remove_model), 0xffae3144, 0, this::remove);
        ui.add(content, remove, 4);
        select(initial);
    }

    private void select(VoicePack voice) {
        selected = voice;
        boolean ready = voice.ready(activity);
        for (int i = 0; i < models.getChildCount(); i++) {
            LinearLayout card = (LinearLayout) models.getChildAt(i);
            boolean active = card.getTag() == voice;
            ui.touch(card, active ? ui.tint : ui.bg, 16);
            sheet.check(card, (ImageView) card.getChildAt(2), active, true);
        }
        String tip = voice == VoicePack.LIGHT ? activity.getString(R.string.light_license)
                : activity.getString(R.string.full_license);
        String language = activity.getString(voice.language);
        help.setText(ready ? activity.getString(R.string.speech_ready, language)
                : tip + "\n" + activity.getString(R.string.pack_instructions, language));
        site.setVisibility(ready ? View.GONE : View.VISIBLE);
        remove.setVisibility(ready ? View.VISIBLE : View.GONE);
        sheet.done.setText(ready ? activity.getString(R.string.use_model) : activity.getString(R.string.choose_local));
    }

    private void remove() {
        new AlertDialog.Builder(activity).setTitle(activity.getString(
                        R.string.delete_prompt, activity.getString(selected.language), selected.label))
                .setMessage(activity.getString(R.string.delete_explanation))
                .setNegativeButton(activity.getString(R.string.cancel), null)
                .setPositiveButton(activity.getString(R.string.delete), (d, i) -> {
                    sheet.dialog.dismiss();
                    engine.removeVoice(selected);
                }).show();
    }

    void show(Runnable refresh) {
        sheet.show(false, () -> {
            if (selected.ready(activity)) {
                new Settings(activity).prefs.edit().putString(Settings.VOICE, selected.id).apply();
                refresh.run();
            } else activity.pickVoice(selected);
        });
    }
}
