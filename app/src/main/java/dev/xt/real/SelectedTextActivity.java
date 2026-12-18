package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Explicit Android text-selection menu action, independent of accessibility permissions.
 * Only display the translation. Never replace the caller's text. */
public final class SelectedTextActivity extends Activity {
    private Engine.Job task;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        Intent request = getIntent();
        if (!Intent.ACTION_PROCESS_TEXT.equals(request.getAction())) { finish(); return; }
        CharSequence input = request.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (input == null || input.length() == 0) { finish(); return; }
        Settings settings = new Settings(this);
        Ui ui = new Ui(this);
        LinearLayout body = ui.box(false);
        ui.pad(body, 22, 18);
        TextView heading = ui.text("", 14, ui.accent, true);
        String destination = Settings.name(this, settings.to);
        heading.setText(getString(R.string.language_direction, settings.sourceLabel(this), destination));
        ui.add(body, heading, 0);
        TextView result = ui.text(getString(R.string.on_device), 18, ui.ink, false);
        ui.add(body, result, 20);
        ui.add(body, ui.button(getString(R.string.close), WHITE, ui.accent, this::finish), 20);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body, MATCH, WRAP);
        setContentView(scroll);
        setFinishOnTouchOutside(true);
        if (!ModelFile.ready(this)) {
            result.setText(R.string.need_model);
        } else if (input.length() > 2000) {
            result.setText(R.string.selection_too_long);
        } else {
            task = ((Engine)getApplication()).translate(input.toString(), settings, (text, done) -> {
                if (task.source != null)
                    heading.setText(getString(R.string.language_direction, Settings.name(this, task.source), destination));
                result.setText(text);
            });
        }
    }

    @Override protected void onDestroy() {
        if (task != null) task.cancel();
        super.onDestroy();
    }
}
