package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class SpeechTrial {
    private final ChoiceSheet sheet;
    private final VoicePack voice;
    private final Engine engine;
    private final EditText input;
    private final TextView status;
    private Speech.Playback playback;

    SpeechTrial(Activity activity, Engine engine, VoicePack voice) {
        this.engine = engine;
        this.voice = voice;
        sheet = new ChoiceSheet(activity, activity.getString(R.string.try_speech));
        Ui ui = sheet.ui;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = ui.box(false);
        scroll.addView(content, MATCH, WRAP);
        sheet.body.addView(scroll, MATCH, WRAP);
        LinearLayout card = ui.box(false);
        card.setBackground(ui.shape(ui.bg, 18));
        card.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(16));
        LinearLayout header = ui.box(true);
        ui.expand(header, ui.text(activity.getString(voice.language) + "  ·  " + Speaker.selected(activity, voice).displayName(activity)
                + "  ·  " + Speaker.rateLabel(Speaker.rate(activity)), 14, ui.accent, true));
        input = new EditText(activity);
        TextView clear = ui.button(sheet.ui.c.getString(R.string.clear), ui.muted, 0, () -> input.setText(""));
        clear.setTextSize(13);
        ui.pad(clear, 0, 0);
        clear.setMinWidth(ui.dp(48));
        clear.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        header.addView(clear);
        ui.add(card, header, 0);
        input.setId(android.R.id.edit);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setTextColor(ui.ink);
        input.setHintTextColor(ui.muted);
        input.setHint(activity.getString(R.string.read_hint, activity.getString(voice.language)));
        input.setTextSize(18);
        input.setBackground(null);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP | Gravity.START);
        ui.pad(input, 0, 2);
        ui.add(card, input, 0);
        TextView count = ui.text("", 12, ui.muted, false);
        count.setGravity(Gravity.END);
        ui.add(card, count, 6);
        ui.add(content, card, 0);
        status = ui.text("", 14, ui.accent, true);
        status.setGravity(Gravity.CENTER);
        ui.add(content, status, 16);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                stop();
                count.setText(activity.getString(R.string.trial_count, s.length(), 2000));
                clear.setVisibility(s.length() == 0 ? View.INVISIBLE : View.VISIBLE);
                boolean valid = s.length() <= 2000 && !s.toString().trim().isEmpty();
                sheet.done.setEnabled(valid);
                sheet.done.setAlpha(valid ? 1 : .5f);
                status.setText(s.length() > 2000 ? sheet.ui.c.getString(R.string.speech_too_long) : sheet.ui.c.getString(R.string.media_output));
            }
        });
        input.setText(voice.example);
        input.setSelectAllOnFocus(true);
        sheet.done.setOnClickListener(v -> toggle());
        sheet.dialog.setOnDismissListener(d -> stop());
    }

    private void toggle() {
        if (playback != null) { stop(); status.setText(R.string.stopped); return; }
        input.getContext().getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
        status.setText(R.string.synthesizing);
        sheet.done.setText(R.string.stop_speech);
        playback = engine.speak(input.getText().toString().trim(), voice, (message, done) -> {
            status.setText(message);
            if (done) { playback = null; sheet.done.setText(R.string.read_again); }
        });
    }

    private void stop() {
        if (playback != null) playback.cancel();
        playback = null;
        sheet.done.setText(R.string.start_reading);
    }

    void show() { sheet.show(false); }
    void dismiss() { stop(); sheet.dialog.dismiss(); }
}
