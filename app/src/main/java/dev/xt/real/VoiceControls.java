package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;

/** Preview edits against the active language. Apply them only after confirmation. */
final class VoiceControls {
    private final MainActivity activity;
    private final Engine engine;
    private final VoicePack voice;
    private final ChoiceSheet sheet;
    private final Ui ui;
    private final boolean changeRate;
    private final TextView preview;
    private final LinearLayout options;
    private Speaker speaker;
    private int rate;
    private Speech.Playback playback;

    VoiceControls(MainActivity activity, Engine engine, boolean changeRate) {
        this.activity = activity;
        this.engine = engine;
        this.changeRate = changeRate;
        voice = VoicePack.current(activity);
        speaker = Speaker.selected(activity, voice);
        rate = Speaker.rate(activity);
        sheet = new ChoiceSheet(activity, changeRate ? activity.getString(R.string.reading_speed) : activity.getString(R.string.choose_speaker));
        ui = sheet.ui;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = ui.box(false);
        scroll.addView(content, MATCH, WRAP);
        sheet.body.addView(scroll, MATCH, WRAP);
        preview = ui.button("", ui.accent, ui.tint, this::preview);
        boolean installed = voice.ready(activity);
        preview.setEnabled(installed);
        preview.setAlpha(installed ? 1 : .6f);
        ui.add(content, preview, 0);
        options = ui.box(false);
        ui.add(content, options, 12);
        if (changeRate) rateOptions();
        else speakerOptions(content);
        resetPreview();
        sheet.dialog.setOnDismissListener(d -> stop());
    }

    private void rateOptions() {
        TextView value = ui.text(Speaker.rateLabel(rate), 34, ui.ink, true);
        value.setGravity(Gravity.CENTER);
        ui.add(options, value, 9);
        SeekBar slider = new SeekBar(activity);
        slider.setId(android.R.id.progress);
        slider.setContentDescription(activity.getString(R.string.reading_speed));
        slider.setMin(5);
        slider.setMax(20);
        slider.setProgress(rate);
        slider.setProgressTintList(ColorStateList.valueOf(ui.accent));
        slider.setThumbTintList(ColorStateList.valueOf(ui.accent));
        options.addView(slider, MATCH, ui.dp(54));
        LinearLayout row = ui.box(true);
        ui.add(options, row, 0);
        int[] speeds = {8, 10, 12, 15};
        for (int speed : speeds) {
            TextView preset = ui.button(Speaker.rateLabel(speed), ui.accent, 0, () -> slider.setProgress(speed));
            ui.pad(preset, 0, 4);
            ui.expand(row, preset);
        }
        Runnable update = () -> {
            value.setText(Speaker.rateLabel(rate));
            for (int i = 0; i < speeds.length; i++) {
                TextView item = (TextView) row.getChildAt(i);
                boolean active = speeds[i] == rate;
                item.setSelected(active);
                ui.touch(item, active ? ui.tint : 0, 14);
                item.setTextColor(active ? ui.accent : ui.muted);
            }
            resetPreview();
        };
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                rate = progress;
                update.run();
            }
        });
        update.run();
        TextView help = ui.text(activity.getString(R.string.speed_help), 13, ui.muted, false);
        help.setGravity(Gravity.CENTER);
        ui.add(options, help, 12);
    }

    private void speakerOptions(LinearLayout content) {
        List<Speaker> available = Speaker.available(activity, voice);
        for (Speaker option : available) {
            LinearLayout row = ui.box(true);
            row.setTag(option);
            ui.pad(row, 15, 13);
            ui.expand(row, ui.text(option.displayName(activity), 16, ui.ink, true));
            TextView label = ui.text(option.detail(activity), 13, ui.muted, false);
            ui.pad(label, 10, 0);
            row.addView(label);
            row.addView(new ImageView(ui.c), ui.dp(21), ui.dp(21));
            row.setOnClickListener(v -> { speaker = option; selectSpeaker(); });
            ui.add(options, row, options.getChildCount() == 0 ? 0 : 7);
        }
        selectSpeaker();
        ui.add(content, ui.text(activity.getString(R.string.speaker_help, activity.getString(voice.language)),
                13, ui.muted, false), 14);
        LinearLayout links = ui.box(true);
        ui.expand(links, ui.button(activity.getString(R.string.import_speakers), ui.accent, 0, () -> {
            dismiss();
            activity.pickSpeakers();
        }));
        ui.expand(links, ui.button(activity.getString(R.string.speaker_site), ui.accent, 0, () -> {
            dismiss();
            activity.open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/gradium/phonon-voices")));
        }));
        ui.add(content, links, 4);
    }

    private void selectSpeaker() {
        for (int i = 0; i < options.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) options.getChildAt(i);
            boolean chosen = row.getTag() == speaker;
            ui.touch(row, chosen ? ui.tint : ui.bg, 15);
            sheet.check(row, (ImageView) row.getChildAt(2), chosen, true);
        }
        resetPreview();
    }

    private void resetPreview() {
        stop();
        preview.setText(preview.isEnabled() ? activity.getString(R.string.preview_voice,
                speaker.displayName(activity), Speaker.rateLabel(rate))
                : activity.getString(R.string.need_pack, activity.getString(voice.language)));
    }

    private void preview() {
        if (playback != null) { resetPreview(); return; }
        preview.setText(R.string.stop_preview);
        playback = engine.speech.play(voice.example, voice, speaker, rate, (status, done) -> {
            if (!done) return;
            playback = null;
            if (status == R.string.read_done) resetPreview();
            else preview.setText(status);
        });
    }

    private void stop() {
        if (playback != null) playback.cancel();
        playback = null;
    }

    void show(Runnable refresh) {
        sheet.show(false, () -> {
            stop();
            android.content.SharedPreferences.Editor editor = new Settings(activity).prefs.edit();
            if (changeRate) editor.putInt(Speaker.RATE, rate);
            else editor.putString(Speaker.key(voice), speaker.id);
            editor.apply();
            refresh.run();
        });
    }

    void dismiss() { stop(); sheet.dialog.dismiss(); }
}
