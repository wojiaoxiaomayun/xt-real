package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

final class HomeView {
    private final MainActivity activity;
    private final Ui ui;
    private final LinearLayout root, content;
    private final TextView source, target, model, app, service, status, action, message, mode;
    private final LinearLayout side;
    private final Switch left;

    @SuppressWarnings("deprecation")
    HomeView(MainActivity activity) {
        this.activity = activity;
        ui = new Ui(activity);
        root = ui.box(false);
        root.setBackgroundColor(BG);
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
        logo.setImageResource(R.drawable.ic_app);
        header.addView(logo, ui.dp(36), ui.dp(36));
        TextView name = ui.text("随译", 24, INK, true);
        ui.pad(name, 10, 0);
        ui.expand(header, name);
        TextView about = ui.button("隐私与许可", MUTED, 0, activity::about);
        about.setTextSize(13);
        about.setPadding(ui.dp(8), 0, 0, 0);
        header.addView(about);
        ui.add(content, header, 0);

        LinearLayout hero = ui.box(false);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff123937, 0xff0a5e55});
        background.setCornerRadius(ui.dp(24));
        hero.setBackground(background);
        ui.pad(hero, 18, 15);
        LinearLayout direction = ui.box(true);
        source = language(direction, "原文", true);
        ImageView swap = icon(R.drawable.ic_swap, 0xffc3fced);
        ui.pad(swap, 12, 12);
        ui.touch(swap, 0x22ffffff, 24);
        swap.setContentDescription("交换翻译方向");
        swap.setOnClickListener(v -> activity.swap());
        direction.addView(swap, ui.dp(48), ui.dp(48));
        target = language(direction, "译文", false);
        ui.add(hero, direction, 0);
        divider(hero, 0x30ffffff, 16);
        status = ui.text("", 13, 0xffc1f6df, false);
        ui.add(hero, status, 15);
        ui.add(content, hero, 12);

        LinearLayout section = ui.box(true);
        ui.expand(section, ui.text("屏幕翻译", 18, INK, true));
        TextView trial = ui.button("试译一句", GREEN, 0, activity::trial);
        trial.setTextSize(14);
        trial.setPadding(ui.dp(8), 0, 0, 0);
        section.addView(trial);
        ui.add(content, section, 8);

        LinearLayout setup = ui.box(false);
        setup.setBackground(ui.shape(WHITE, 21));
        model = row(setup, R.drawable.ic_model, "离线模型", activity::modelDialog);
        divider(setup, LINE, 0);
        app = row(setup, R.drawable.ic_apps, "翻译应用", activity::selectApp);
        divider(setup, LINE, 0);
        service = row(setup, R.drawable.ic_access, "无障碍服务", activity::access);
        divider(setup, LINE, 0);
        mode = row(setup, R.drawable.ic_touch, "翻译方式", activity::selectMode);
        ui.add(content, setup, 4);

        side = ui.box(true);
        side.setBackground(ui.shape(WHITE, 18));
        ui.pad(side, 16, 9);
        LinearLayout description = ui.box(false);
        ui.add(description, ui.text("只自动翻译左侧消息", 15, INK, true), 0);
        ui.add(description, ui.text("手动翻译不受气泡位置限制", 12, MUTED, false), 5);
        ui.expand(side, description);
        left = new Switch(activity);
        left.setMinHeight(ui.dp(48));
        left.setContentDescription("只自动翻译左侧消息");
        left.setOnClickListener(v -> activity.leftOnly(left.isChecked()));
        side.addView(left);
        side.setOnClickListener(v -> left.performClick());
        ui.add(content, side, 12);
        message = ui.text("", 13, 0xff98392c, false);
        ui.add(content, message, 12);
        TextView credit = ui.text("Powered by VoxNexus", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);
        ui.add(content, credit, 10);

        LinearLayout bottom = ui.box(false);
        ui.pad(bottom, 20, 12);
        action = ui.button("", WHITE, GREEN, activity::primary);
        action.setTextSize(16);
        action.setMinHeight(ui.dp(54));
        ui.add(bottom, action, 0);
        LinearLayout note = ui.box(true);
        note.setGravity(Gravity.CENTER);
        note.addView(icon(R.drawable.ic_lock, MUTED), ui.dp(14), ui.dp(14));
        note.addView(ui.text("  仅在本机翻译，不保存聊天记录", 12, MUTED, false));
        ui.add(bottom, note, 10);
        ui.add(root, bottom, 0);
        activity.setContentView(root);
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
        TextView caption = ui.text(title, 12, 0xffb0d8cb, false);
        caption.setGravity(Gravity.CENTER);
        column.addView(caption);
        LinearLayout choice = ui.box(true);
        choice.setGravity(Gravity.CENTER);
        TextView value = ui.text("", 20, WHITE, true);
        value.setMaxLines(1);
        value.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        value.setGravity(Gravity.CENTER);
        choice.addView(value, new LinearLayout.LayoutParams(WRAP, ui.dp(34)));
        choice.setPadding(ui.dp(16), 0, 0, 0);
        choice.addView(icon(R.drawable.ic_down, 0xffc5e8da), ui.dp(16), ui.dp(16));
        ui.add(column, choice, 5);
        column.setOnClickListener(v -> activity.selectLanguage(from));
        ui.expand(parent, column);
        return value;
    }

    private TextView row(LinearLayout parent, int drawable, String label, Runnable click) {
        LinearLayout row = ui.box(true);
        ui.pad(row, 15, 10);
        ui.touch(row, 0, 18);
        ImageView icon = icon(drawable, GREEN);
        icon.setBackground(ui.shape(PALE, 12));
        ui.pad(icon, 8, 8);
        row.addView(icon, ui.dp(38), ui.dp(38));
        LinearLayout labels = ui.box(false);
        ui.pad(labels, 12, 0);
        ui.add(labels, ui.text(label, 15, INK, true), 0);
        TextView detail = ui.text("", 13, MUTED, false);
        detail.setMaxLines(2);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(labels, detail, 4);
        ui.expand(row, labels);
        row.addView(icon(R.drawable.ic_arrow, 0xff879c98), ui.dp(18), ui.dp(18));
        row.setOnClickListener(v -> click.run());
        ui.add(parent, row, 0);
        return detail;
    }

    void update(Settings s, String appName, boolean authorized, Engine engine) {
        boolean installed = ModelFile.ready(activity), loading = engine.progress >= 0;
        boolean active = s.enabled && authorized;
        source.setText(s.sourceLabel());
        target.setText(Settings.name(s.to));
        left.setChecked(s.left);
        mode.setText(Settings.MODES[s.mode]);
        side.setVisibility(s.automatic() ? View.VISIBLE : View.GONE);
        String hint = s.mode == Settings.AUTO ? "自动翻译新增文字" : s.mode == Settings.SELECTED
                ? "选中文字，再点「译」" : "长按、三击，或选中文字点「译」";
        String state = active ? "●  已开启" : "○  未开启";
        status.setText(activity.getString(R.string.home_status, state, hint));
        model.setText(loading ? "正在导入并校验  " + engine.progress + "%" :
                installed ? "VoxNexus-MT 0.6B  ·  已校验" : "VoxNexus-MT 0.6B  ·  待导入");
        app.setText(s.apps.isEmpty() ? "选择聊天应用，支持多选" : appName);
        service.setText(authorized ? "已开启" : "在系统设置中授权");
        message.setVisibility(engine.importError == null ? View.GONE : View.VISIBLE);
        message.setText(engine.importError);
        action.setEnabled(!loading || active);
        action.setAlpha(action.isEnabled() ? 1f : .65f);
        action.setText(active ? "暂停翻译" : loading ? "正在导入  " + engine.progress + "%" :
                !installed ? "导入离线模型" : s.apps.isEmpty() ? "选择翻译应用" :
                !authorized ? "开启无障碍服务" : s.apps.size() > 1 ? "开始翻译 · " + s.apps.size() + " 个应用" :
                        "开始翻译并打开 " + appName);
        ui.touch(action, active ? INK : GREEN, 15);
    }
}
