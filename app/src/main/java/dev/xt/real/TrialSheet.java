package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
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

/** Private, single-request test translator. Editing or closing cancels the old result. */
final class TrialSheet {
    private static final int LIMIT = 2000;
    private final Engine engine;
    private final Settings settings;
    private final ChoiceSheet sheet;
    private final Ui ui;
    private final EditText input;
    private final ScrollView scroll;
    private final LinearLayout translation;
    private final TextView source, count, result, clear, copy;
    private Engine.Job job;

    TrialSheet(Activity activity, Engine engine) {
        this.engine = engine;
        settings = new Settings(activity);
        sheet = new ChoiceSheet(activity, activity.getString(R.string.try_translation));
        ui = sheet.ui;
        scroll = new ScrollView(activity);
        LinearLayout content = ui.box(false);
        scroll.addView(content, MATCH, WRAP);
        sheet.body.addView(scroll, MATCH, WRAP);

        LinearLayout original = card(ui.bg);
        source = ui.text("", 14, ui.accent, true);
        clear = ui.button(ui.c.getString(R.string.clear), ui.muted, 0, this::clear);
        header(original, source, clear);
        input = new EditText(activity);
        input.setId(android.R.id.edit);
        input.setBackground(null);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setHint(ui.c.getString(R.string.translate_hint));
        input.setHintTextColor(ui.muted);
        input.setTextColor(ui.ink);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(2);
        input.setTextSize(18);
        input.setLineSpacing(ui.dp(3), 1f);
        ui.pad(input, 0, 2);
        ui.add(original, input, 0);
        count = ui.text("", 12, ui.muted, false);
        count.setGravity(Gravity.END);
        ui.add(original, count, 6);
        ui.add(content, original, 0);

        translation = card(blend(ui.tint, WHITE, .25f));
        copy = ui.button(ui.c.getString(R.string.copy_result), ui.accent, 0, this::copy);
        header(translation, ui.text(ui.c.getString(R.string.trial_target, Settings.name(ui.c, settings.to)), 14, ui.accent, true), copy);
        result = ui.text("", 18, ui.ink, false);
        result.setMinLines(2);
        result.setTextIsSelectable(true);
        result.setPadding(0, 0, 0, ui.dp(6));
        ui.add(translation, result, 3);
        ui.add(content, translation, 12);
        sheet.done.setOnClickListener(v -> translate());
        sheet.dialog.setOnDismissListener(d -> cancel());
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { reset(); }
        });
        if (settings.sources.isEmpty() || settings.sources.contains("eng_Latn")) {
            input.setText(R.string.trial_english);
            input.setSelectAllOnFocus(true);
        } else reset();
    }

    void show() { sheet.show(false); }

    private LinearLayout card(int color) {
        LinearLayout box = ui.box(false);
        box.setBackground(ui.shape(color, 18));
        box.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(14));
        return box;
    }

    private void header(LinearLayout parent, TextView label, TextView action) {
        LinearLayout row = ui.box(true);
        ui.expand(row, label);
        action.setTextSize(13);
        action.setMinWidth(ui.dp(48));
        action.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        ui.pad(action, 0, 0);
        row.addView(action);
        ui.add(parent, row, 0);
    }

    private void clear() {
        input.setText("");
        input.requestFocus();
        input.getContext().getSystemService(InputMethodManager.class).showSoftInput(input, 0);
    }

    private void cancel() {
        if (job != null) job.cancel();
        job = null;
    }

    private void reset() {
        cancel();
        int size = input.length();
        boolean valid = size <= LIMIT && !input.getText().toString().trim().isEmpty();
        clear.setVisibility(size == 0 ? View.INVISIBLE : View.VISIBLE);
        count.setText(ui.c.getString(R.string.trial_count, size, LIMIT));
        count.setTextColor(size > LIMIT ? 0xffad364b : ui.muted);
        source.setText(ui.c.getString(R.string.trial_source, settings.sourceLabel(ui.c)));
        result.setTextColor(ui.muted);
        result.setText(size > LIMIT ? ui.c.getString(R.string.text_too_long) : ui.c.getString(R.string.result_hint));
        copy.setVisibility(View.INVISIBLE);
        copy.setText(R.string.copy_result);
        sheet.done.setEnabled(valid);
        sheet.done.setAlpha(valid ? 1 : .5f);
        sheet.done.setText(R.string.translate_tab);
    }

    private void translate() {
        if (job != null || !sheet.done.isEnabled()) return;
        input.getContext().getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
        copy.setVisibility(View.INVISIBLE);
        copy.setText(R.string.copy_result);
        result.setTextColor(ui.ink);
        result.setText(R.string.on_device);
        scroll.post(() -> scroll.smoothScrollTo(0, translation.getTop()));
        sheet.done.setEnabled(false);
        sheet.done.setText(R.string.translating);
        job = engine.translate(input.getText().toString().trim(), settings, (text, done) -> {
            if (job.source != null)
                source.setText(ui.c.getString(R.string.trial_source, Settings.name(ui.c, job.source)));
            result.setText(text);
            if (done) {
                copy.setVisibility(job.hasTranslation ? View.VISIBLE : View.INVISIBLE);
                job = null;
                sheet.done.setEnabled(true);
                sheet.done.setText(R.string.translate_again);
            }
        });
    }

    private void copy() {
        ui.c.getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText(ui.c.getString(R.string.target), result.getText().toString()));
        copy.setText(R.string.copied);
    }
}
