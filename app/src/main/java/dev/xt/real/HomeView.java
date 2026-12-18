package dev.xt.real;

import static dev.xt.real.Ui.*;
import dev.xt.real.MainActivity.Page;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Set;

final class HomeView {
    private final MainActivity activity;
    private final Ui ui;
    private final Page page;
    private final boolean speech;
    private final LinearLayout root, content;
    private TextView model, status, action, message;
    private TextView source, target, language, speaker, speed;
    private TextView service, apps, mode;

    @SuppressWarnings("deprecation")
    HomeView(MainActivity activity, Page page) {
        this.activity = activity;
        this.page = page;
        speech = page == Page.SPEECH;
        ui = new Ui(activity);
        root = ui.box(false);
        root.setBackgroundColor(ui.bg);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        content = ui.box(false);
        ui.pad(content, 20, 12);
        scroll.addView(content, MATCH, WRAP);

        LinearLayout header = ui.box(true);
        ImageView logo = new ImageView(activity);
        logo.setImageDrawable(speech ? ui.speechBubble() : ui.bubble());
        header.addView(logo, ui.dp(36), ui.dp(36));
        TextView name = ui.text(activity.getString(R.string.app_title), 24, ui.ink, true);
        ui.pad(name, 10, 0);
        ui.expand(header, name);
        TextView about = ui.button(activity.getString(R.string.privacy), ui.muted, 0, activity::about);
        about.setTextSize(13);
        about.setPadding(ui.dp(8), 0, 0, 0);
        header.addView(about);
        ui.add(content, header, 0);

        LinearLayout tabs = ui.box(true);
        tabs.setBackground(ui.shape(ui.tint, 17));
        ui.pad(tabs, 4, 4);
        tab(tabs, activity.getString(R.string.translate_tab), Page.TRANSLATE);
        tab(tabs, activity.getString(R.string.speech_tab), Page.SPEECH);
        tab(tabs, activity.getString(R.string.settings_tab), Page.GENERAL);
        ui.add(content, tabs, 8);

        if (page == Page.GENERAL) generalSettings();
        else featurePage();
        activity.setContentView(root);
    }

    private void generalSettings() {
        TextView heading = ui.text(activity.getString(R.string.service_appearance), 16, ui.ink, true);
        heading.setAccessibilityHeading(true);
        ui.add(content, heading, 20);
        LinearLayout common = ui.box(false);
        common.setBackground(ui.shape(WHITE, 21));
        ui.add(content, common, 9);
        service = row(common, R.drawable.ic_access, activity.getString(R.string.accessibility), activity::access);
        divider(common, ui.line, 0);
        row(common, R.drawable.ic_palette, activity.getString(R.string.theme), activity::selectTheme,
                ui.deep, ui.end, ui.glow).setText(ui.theme.label);

        TextView language = ui.text(activity.getString(R.string.app_language), 16, ui.ink, true);
        language.setAccessibilityHeading(true);
        ui.add(content, language, 20);
        LinearLayout choices = ui.box(true);
        choices.setBackground(ui.shape(WHITE, 20));
        ui.pad(choices, 6, 6);
        languageChoice(choices, AppLanguage.CHINESE, R.string.language_zh);
        languageChoice(choices, AppLanguage.ENGLISH, R.string.language_en);
        ui.add(content, choices, 9);
    }

    private void languageChoice(LinearLayout choices, String tag, int label) {
        boolean active = AppLanguage.current(activity).equals(tag);
        TextView button = ui.button(activity.getString(label), active ? ui.accent : ui.muted,
                active ? ui.tint : 0, () -> AppLanguage.choose(activity, tag));
        button.setSelected(active);
        if (active) {
            var check = activity.getDrawable(R.drawable.ic_check).mutate();
            check.setTint(ui.accent);
            check.setBounds(0, 0, ui.dp(18), ui.dp(18));
            button.setCompoundDrawablesRelative(null, null, check, null);
        }
        ui.expand(choices, button);
    }

    private void featurePage() {
        LinearLayout hero = ui.box(false);
        hero.setBackground(ui.gradient(24));
        ui.pad(hero, 18, 15);
        LinearLayout direction = ui.box(true);
        if (speech) {
            LinearLayout info = ui.box(false);
            ui.add(info, ui.text(activity.getString(R.string.reading_language), 13, ui.glow, true), 0);
            LinearLayout current = ui.box(true);
            language = ui.text("", 23, WHITE, true);
            current.addView(language);
            current.addView(icon(R.drawable.ic_down, ui.glow), ui.dp(20), ui.dp(20));
            ui.add(info, current, 6);
            ui.touch(direction, 0, 14);
            direction.setOnClickListener(v -> activity.speechLanguages());
            ui.expand(direction, info);
            ImageView wave = new ImageView(ui.c);
            wave.setImageResource(R.drawable.ic_voice_art);
            direction.addView(wave, ui.dp(118), ui.dp(60));
        } else {
            source = language(direction, activity.getString(R.string.source), true);
            ImageView swap = icon(R.drawable.ic_swap, WHITE);
            ui.pad(swap, 12, 12);
            ui.touch(swap, 0x22ffffff, 24);
            swap.setContentDescription(activity.getString(R.string.swap));
            swap.setOnClickListener(v -> activity.swap());
            direction.addView(swap, ui.dp(48), ui.dp(48));
            target = language(direction, activity.getString(R.string.target_caption), false);
        }
        ui.add(hero, direction, 0);
        divider(hero, 0x30ffffff, 16);
        status = ui.text("", 13, blend(ui.glow, WHITE, .55f), false);
        ui.add(hero, status, 15);
        ui.add(content, hero, 12);

        LinearLayout section = ui.box(true);
        ui.expand(section, ui.text(speech ? activity.getString(R.string.screen_speech) : activity.getString(R.string.screen_translation), 18, ui.ink, true));
        TextView trial = ui.button(speech ? activity.getString(R.string.try_speech) : activity.getString(R.string.try_translation), ui.accent, 0, activity::trial);
        trial.setTextSize(14);
        trial.setPadding(ui.dp(8), 0, 0, 0);
        section.addView(trial);
        ui.add(content, section, 8);

        LinearLayout setup = ui.box(false);
        setup.setBackground(ui.shape(WHITE, 21));
        model = row(setup, speech ? R.drawable.ic_wave : R.drawable.ic_model,
                speech ? activity.getString(R.string.speech_model) : activity.getString(R.string.offline_model), activity::modelDialog);
        if (speech) {
            divider(setup, ui.line, 0);
            LinearLayout controls = ui.box(true);
            LinearLayout left = ui.box(false), right = ui.box(false);
            speaker = row(left, R.drawable.ic_person, activity.getString(R.string.speaker), () -> activity.speechControl(false));
            speed = row(right, R.drawable.ic_speed, activity.getString(R.string.rate), () -> activity.speechControl(true));
            ui.expand(controls, left);
            View split = new View(activity);
            split.setBackgroundColor(ui.line);
            controls.addView(split, ui.dp(1), ui.dp(38));
            ui.expand(controls, right);
            ui.add(setup, controls, 0);
        }
        divider(setup, ui.line, 0);
        apps = row(setup, R.drawable.ic_apps, speech ? activity.getString(R.string.reading_apps) : activity.getString(R.string.translation_apps), () -> activity.selectApp(speech));
        divider(setup, ui.line, 0);
        mode = row(setup, R.drawable.ic_touch, speech ? activity.getString(R.string.reading_mode) : activity.getString(R.string.translation_mode), () -> activity.selectMode(speech));
        ui.add(content, setup, 4);

        message = ui.text("", 13, 0xff98392c, false);
        ui.add(content, message, 12);
        TextView credit = ui.text(speech ? "Powered by Gradium Phonon" : "Powered by VoxNexus", 12, ui.muted, false);
        credit.setGravity(Gravity.CENTER);
        ui.add(content, credit, 10);

        LinearLayout bottom = ui.box(false);
        ui.pad(bottom, 20, 12);
        action = ui.button("", WHITE, ui.accent, activity::primary);
        action.setTextSize(16);
        action.setMinHeight(ui.dp(54));
        ui.add(bottom, action, 0);
        LinearLayout note = ui.box(true);
        note.setGravity(Gravity.CENTER);
        note.addView(icon(R.drawable.ic_lock, ui.muted), ui.dp(14), ui.dp(14));
        note.addView(ui.text("  " + activity.getString(speech ? R.string.speech_note : R.string.translation_note), 12, ui.muted, false));
        ui.add(bottom, note, 10);
        ui.add(root, bottom, 0);
    }

    private void tab(LinearLayout tabs, String label, Page target) {
        boolean selected = page == target;
        TextView tab = ui.button(label, selected ? ui.accent : ui.muted, selected ? WHITE : 0,
                () -> activity.showPage(target));
        ui.pad(tab, 3, 8);
        tab.setMinHeight(ui.dp(42));
        tab.setSelected(selected);
        if (selected) tab.setElevation(ui.dp(1));
        ui.expand(tabs, tab);
    }

    private ImageView icon(int resource, int color) {
        ImageView image = new ImageView(activity);
        image.setImageResource(resource);
        image.setColorFilter(color);
        return image;
    }

    private void divider(LinearLayout parent, int color, int top) {
        View line = new View(activity);
        line.setBackgroundColor(color);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, ui.dp(1));
        p.setMargins(0, ui.dp(top), 0, 0);
        parent.addView(line, p);
    }

    private TextView language(LinearLayout parent, String title, boolean from) {
        LinearLayout column = ui.box(false);
        column.setGravity(Gravity.CENTER);
        ui.pad(column, 0, 6);
        ui.touch(column, 0, 12);
        TextView caption = ui.text(title, 12, blend(ui.glow, WHITE, .55f), false);
        caption.setGravity(Gravity.CENTER);
        column.addView(caption);
        LinearLayout choice = ui.box(true);
        choice.setGravity(Gravity.CENTER);
        TextView value = ui.text("", 20, WHITE, true);
        value.setMaxLines(2);
        value.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        value.setGravity(Gravity.CENTER);
        choice.addView(value, new LinearLayout.LayoutParams(0, ui.dp(46), 1));
        choice.setPadding(ui.dp(16), 0, 0, 0);
        choice.addView(icon(R.drawable.ic_down, ui.glow), ui.dp(16), ui.dp(16));
        ui.add(column, choice, 5);
        column.setOnClickListener(v -> activity.selectLanguage(from));
        ui.expand(parent, column);
        return value;
    }

    private TextView row(LinearLayout parent, int drawable, String label, Runnable click, int... swatches) {
        LinearLayout row = ui.box(true);
        ui.pad(row, 15, 10);
        ui.touch(row, 0, 18);
        ImageView icon = icon(drawable, ui.accent);
        icon.setBackground(ui.shape(ui.tint, 12));
        ui.pad(icon, 8, 8);
        row.addView(icon, ui.dp(38), ui.dp(38));
        LinearLayout labels = ui.box(false);
        ui.pad(labels, 12, 0);
        ui.add(labels, ui.text(label, 15, ui.ink, true), 0);
        TextView detail = ui.text("", 13, ui.muted, false);
        detail.setMaxLines(2);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(labels, detail, 4);
        ui.expand(row, labels);
        for (int color : swatches) {
            View dot = new View(activity);
            dot.setBackground(ui.shape(color, 8));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(15), ui.dp(15));
            p.rightMargin = ui.dp(4);
            row.addView(dot, p);
        }
        row.addView(icon(R.drawable.ic_arrow, blend(ui.muted, WHITE, .3f)), ui.dp(18), ui.dp(18));
        row.setOnClickListener(v -> click.run());
        ui.add(parent, row, 0);
        return detail;
    }

    void update(Settings s, boolean authorized, Engine engine) {
        if (page == Page.GENERAL) {
            service.setText(authorized ? activity.getString(R.string.access_on) : activity.getString(R.string.authorize));
            return;
        }
        Set<String> selected = s.apps(speech);
        String appName = activity.appSummary(selected);
        apps.setText(appName);
        mode.setText(s.mode(speech).label(speech));
        boolean installed = ModelFile.ready(activity), loading = engine.progress >= 0;
        boolean active = s.enabled && authorized;
        if (speech) {
            installed = s.voice.ready(activity);
            loading = engine.speechProgress >= 0;
            active = s.speechEnabled && authorized;
            language.setText(s.voice.language);
            speaker.setText(Speaker.selected(activity, s.voice).displayName(activity));
            speed.setText(Speaker.rateLabel(Speaker.rate(activity)));
            model.setText(loading ? activity.getString(R.string.processing_files) : installed
                    ? s.voice.label + "  ·  " + activity.getString(s.voice.language)
                    : activity.getString(R.string.model_pending, s.voice.label));
        } else {
            source.setText(s.sourceLabel(activity));
            target.setText(Settings.name(activity, s.to));
            model.setText(loading ? activity.getString(R.string.importing_progress, engine.progress) :
                    installed ? activity.getString(R.string.model_verified) : activity.getString(R.string.model_missing));
        }
        String state = active ? activity.getString(R.string.active) : activity.getString(R.string.inactive);
        status.setText(activity.getString(R.string.home_status, state, activity.getString(s.mode(speech).hint(speech))));
        String error = engine.errorMessage(activity, speech);
        message.setVisibility(error == null ? View.GONE : View.VISIBLE);
        message.setText(error);
        action.setEnabled(!loading || active);
        action.setAlpha(action.isEnabled() ? 1f : .65f);
        int progress = speech ? engine.speechProgress : engine.progress;
        if (active) action.setText(speech ? R.string.pause_reading : R.string.pause_translation);
        else if (loading) action.setText(activity.getString(R.string.processing_progress, progress));
        else if (!installed) action.setText(speech
                ? activity.getString(R.string.import_speech, activity.getString(s.voice.language))
                : activity.getString(R.string.import_translation));
        else if (selected.isEmpty()) action.setText(speech ? R.string.choose_read_apps : R.string.choose_translate_apps);
        else if (!authorized) action.setText(R.string.enable_access);
        else if (selected.size() > 1) action.setText(activity.getResources().getQuantityString(
                speech ? R.plurals.start_read_many : R.plurals.start_translate_many, selected.size(), selected.size()));
        else action.setText(activity.getString(speech ? R.string.start_read_one : R.string.start_translate_one, appName));
        ui.touch(action, active ? ui.ink : ui.accent, 15);
    }
}
