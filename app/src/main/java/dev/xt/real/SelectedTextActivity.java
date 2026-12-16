package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Explicit Android text-selection menu action, independent of accessibility permissions.
 * Only display the translation. Never replace the caller's text. */
public final class SelectedTextActivity extends Activity {
    private Engine.Job task;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Intent request = getIntent();
        if (!Intent.ACTION_PROCESS_TEXT.equals(request.getAction())) { finish(); return; }
        CharSequence input = request.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (input == null || input.length() == 0) { finish(); return; }
        Settings settings = new Settings(this);
        Ui ui = new Ui(this);
        LinearLayout body = ui.box(false);
        ui.pad(body, 22, 18);
        TextView heading = ui.text("", 14, ui.accent, true);
        String destination = Settings.name(settings.to);
        heading.setText(getString(R.string.language_direction, settings.sourceLabel(), destination));
        ui.add(body, heading, 0);
        TextView result = ui.text("正在本机翻译…", 18, ui.ink, false);
        ui.add(body, result, 20);
        ui.add(body, ui.button("关闭", WHITE, ui.accent, this::finish), 20);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body, MATCH, WRAP);
        setContentView(scroll);
        setFinishOnTouchOutside(true);
        if (!ModelFile.ready(this)) {
            result.setText("请先在随译中导入离线模型");
        } else if (input.length() > 2000) {
            result.setText("所选文字太长，请分段翻译");
        } else {
            task = ((Engine)getApplication()).translate(input.toString(), settings, (text, done) -> {
                if (task.source != null)
                    heading.setText(getString(R.string.language_direction, Settings.name(task.source), destination));
                result.setText(text);
            });
        }
    }

    @Override protected void onDestroy() {
        if (task != null) task.cancel();
        super.onDestroy();
    }
}
