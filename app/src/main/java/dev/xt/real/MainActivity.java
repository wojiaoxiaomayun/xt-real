package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final int IMPORT = 11;
    private static final String DISCLOSURE =
            "开启后，随译会通过无障碍服务读取你选定应用中的可见文字和位置，包括可能含隐私的聊天消息。"
            + "根据翻译方式，在本机翻译新增、选中或点选的文字，结果显示在浮窗。不会截图、代你操作、保存聊天记录或上传内容。\n\n"
            + "请只选择愿意共享屏幕文字的应用。你可以在首页暂停，或在系统设置中关闭服务。";
    private HomeView home;
    private Engine engine;
    private Ui ui;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        engine = (Engine) getApplication();
        ui = new Ui(this);
        home = new HomeView(this);
    }

    @Override protected void onResume() {
        super.onResume();
        engine.importObserver = this::refresh;
        refresh();
    }

    @Override protected void onPause() {
        engine.importObserver = null;
        super.onPause();
    }

    private boolean authorized() {
        AccessibilityManager manager = getSystemService(AccessibilityManager.class);
        ComponentName own = new ComponentName(this, TranslationService.class);
        for (AccessibilityServiceInfo service :
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (own.equals(ComponentName.unflattenFromString(service.getId()))) return true;
        }
        return false;
    }

    private String appName(String pkg) {
        if (pkg.isEmpty()) return "";
        PackageManager pm = getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return pkg; }
    }

    private void refresh() {
        Settings s = new Settings(this);
        List<String> names = new ArrayList<>();
        for (String pkg : s.apps) names.add(appName(pkg));
        String summary = names.size() > 2 ? names.get(0) + "、" + names.get(1) + " 等 " + names.size() + " 个应用"
                : String.join("、", names);
        home.update(s, summary, authorized(), engine);
    }

    void primary() {
        Settings s = new Settings(this);
        boolean access = authorized();
        if (s.enabled && access) {
            s.prefs.edit().putBoolean(Settings.ON, false).apply();
            refresh();
        } else if (!ModelFile.ready(this)) modelDialog();
        else if (s.apps.isEmpty()) selectApp();
        else if (!access) access();
        else {
            List<String> labels = new ArrayList<>();
            List<Intent> launches = new ArrayList<>();
            for (String pkg : s.apps) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) { toast("应用不可用，请重新选择"); selectApp(); return; }
                labels.add(appName(pkg));
                launches.add(launch);
            }
            new AlertDialog.Builder(this)
                    .setTitle("开始屏幕翻译？")
                    .setMessage("已选应用　" + String.join("、", labels) + "\n\n" + DISCLOSURE + "\n\n"
                            + (s.mode == Settings.SELECTED ? "选中一段文字，再点右侧「译」。" : s.mode == Settings.AUTO
                            ? "进入聊天后等待新消息。"
                            : "选中文字后点右侧「译」。没有选区时，可再点一条消息，也可长按或三击消息。"))
                    .setNegativeButton("取消", null)
                    .setPositiveButton("同意并开始", (d, i) -> {
                        s.prefs.edit().putBoolean(Settings.ON, true).apply();
                        refresh();
                        if (launches.size() == 1) open(launches.get(0));
                        else new AlertDialog.Builder(this).setTitle("先打开哪个应用？")
                                .setItems(labels.toArray(new String[0]), (a, index) -> open(launches.get(index)))
                                .setNegativeButton("稍后打开", null).show();
                    }).show();
        }
    }

    void leftOnly(boolean enabled) {
        new Settings(this).prefs.edit().putBoolean(Settings.LEFT, enabled).apply();
        refresh();
    }

    void selectMode() {
        Settings s = new Settings(this);
        String[] options = {"自动 + 手动\n翻译新消息，也可选中文字后点「译」",
                "仅手动\n长按、三击、点选，或选中后点「译」", "仅自动\n只翻译新增文字，隐藏「译」",
                "选中文本翻译\n只翻译选中后点「译」的片段，不响应长按和三击"};
        new AlertDialog.Builder(this).setTitle("翻译方式")
                .setSingleChoiceItems(options, s.mode, (dialog, index) -> {
                    s.prefs.edit().putInt(Settings.MODE, index).apply();
                    dialog.dismiss();
                    refresh();
                }).setNegativeButton("取消", null).show();
    }

    void swap() {
        Settings s = new Settings(this);
        if (Settings.DETECT.equals(s.from)) {
            List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
            for (String code : Settings.CODES) {
                if (code.equals(s.to) || (!s.sources.isEmpty() && !s.sources.contains(code))) continue;
                codes.add(code);
                labels.add(Settings.name(code));
            }
            new AlertDialog.Builder(this).setTitle("交换后翻译成哪种语言？")
                    .setItems(labels.toArray(new String[0]), (d, i) -> {
                        s.direction(Collections.singleton(s.to), codes.get(i));
                        refresh();
                    }).setNegativeButton("取消", null).show();
            return;
        }
        s.direction(Collections.singleton(s.to), s.from);
        refresh();
    }

    void selectLanguage(boolean source) {
        Settings s = new Settings(this);
        if (source) { selectSources(s); return; }
        int selected = Arrays.asList(Settings.CODES).indexOf(s.to);
        new AlertDialog.Builder(this).setTitle("译文语言")
                .setSingleChoiceItems(Settings.NAMES, selected, (d, i) -> {
                    String code = Settings.CODES[i];
                    if (code.equals(s.from)) swap();
                    else {
                        Set<String> sources = new HashSet<>(s.sources);
                        sources.remove(code);
                        s.direction(sources, code);
                    }
                    d.dismiss();
                    refresh();
                }).setNegativeButton("取消", null).show();
    }

    private void selectSources(Settings s) {
        List<String> codes = new ArrayList<>(Arrays.asList(Settings.CODES));
        codes.remove(s.to);
        String[] labels = new String[codes.size() + 1];
        boolean[] checked = new boolean[labels.length];
        labels[0] = "自动识别全部支持的语言";
        checked[0] = s.sources.isEmpty();
        for (int i = 0; i < codes.size(); i++) {
            labels[i + 1] = Settings.name(codes.get(i));
            checked[i + 1] = s.sources.contains(codes.get(i));
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("原文语言 · 单选固定，多选自动")
                .setMultiChoiceItems(labels, checked, (d, index, on) -> {
                    checked[index] = on;
                    if (!on) return;
                    for (int i = 0; i < labels.length; i++) {
                        if ((i == 0) == (index == 0)) continue;
                        checked[i] = false;
                        ((AlertDialog)d).getListView().setItemChecked(i, false);
                    }
                }).setNegativeButton("取消", null).setPositiveButton("确定", null).show();
        // ListView only binds visible rows. Seed every choice and keep the complete selection.
        for (int i = 0; i < checked.length; i++) dialog.getListView().setItemChecked(i, checked[i]);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Set<String> sources = new HashSet<>();
            for (int i = 0; i < codes.size(); i++)
                if (checked[i + 1]) sources.add(codes.get(i));
            if (sources.isEmpty() && !checked[0]) {
                toast("请选择原文语言或自动识别"); return;
            }
            s.direction(sources, s.to);
            dialog.dismiss();
            refresh();
        });
    }

    void selectApp() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>();
        HashMap<String, String> names = new HashMap<>();
        Set<String> seen = new HashSet<>();
        seen.add(getPackageName());
        for (ResolveInfo info : pm.queryIntentActivities(intent, 0)) {
            String pkg = info.activityInfo.packageName;
            if (info.activityInfo.exported && seen.add(pkg)) {
                names.put(pkg, info.loadLabel(pm).toString());
                apps.add(info);
            }
        }
        if (apps.isEmpty()) { toast("未找到可打开的应用"); return; }
        Collator collator = Collator.getInstance(Locale.CHINA);
        apps.sort((a, b) -> collator.compare(names.get(a.activityInfo.packageName), names.get(b.activityInfo.packageName)));
        Settings s = new Settings(this);
        String[] labels = new String[apps.size()];
        boolean[] selected = new boolean[apps.size()];
        for (int i = 0; i < labels.length; i++) {
            ResolveInfo entry = apps.get(i);
            String pkg = entry.activityInfo.packageName;
            labels[i] = names.get(pkg) + "\n" + pkg;
            selected[i] = s.apps.contains(pkg);
        }
        new AlertDialog.Builder(this).setTitle("选择翻译应用 · 可多选")
                .setMultiChoiceItems(labels, selected, (d, index, on) -> selected[index] = on)
                .setPositiveButton("确定", (d, index) -> {
                    Set<String> packages = new HashSet<>();
                    for (int i = 0; i < selected.length; i++)
                        if (selected[i]) packages.add(apps.get(i).activityInfo.packageName);
                    if (!packages.equals(s.apps)) s.prefs.edit().putStringSet(Settings.APPS, packages)
                            .remove(Settings.APP).putBoolean(Settings.ON, false).apply();
                    refresh();
                }).setNegativeButton("取消", null).show();
    }

    void access() {
        new AlertDialog.Builder(this).setTitle("无障碍服务的用途")
                .setMessage(DISCLOSURE + "\n\n前往「已安装的服务」或「下载的应用」，找到「随译 · 屏幕翻译」。授权后返回首页开始翻译。")
                .setNegativeButton("取消", null)
                .setPositiveButton("前往设置", (d, i) ->
                        open(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
    }

    void modelDialog() {
        if (engine.progress >= 0) { toast("模型正在导入"); return; }
        new AlertDialog.Builder(this).setTitle("导入 VoxNexus-MT 0.6B")
                .setMessage("请在浏览器登录 Hugging Face，阅读并接受模型许可。在 Files 中下载\n\n"
                        + ModelFile.NAME + "\n\n约 346 MiB。下载后返回这里选择文件。随译会校验文件并保存一份到应用私有目录。")
                .setNeutralButton("模型页面", (d, i) -> open(new Intent(Intent.ACTION_VIEW, Uri.parse(ModelFile.URL))))
                .setNegativeButton("取消", null)
                .setPositiveButton("选择文件", (d, i) -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                    try { startActivityForResult(picker, IMPORT); }
                    catch (ActivityNotFoundException e) { toast("未找到系统文件选择器"); }
                }).show();
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (request == IMPORT && code == RESULT_OK && data != null && data.getData() != null)
            engine.install(data.getData());
    }

    void trial() {
        if (!ModelFile.ready(this)) { modelDialog(); return; }
        Settings s = new Settings(this);
        LinearLayout box = ui.box(false);
        ui.pad(box, 24, 12);
        EditText input = new EditText(this);
        input.setHint("输入一条消息");
        input.setMinLines(2);
        input.setMaxLines(4);
        input.setTextSize(16);
        input.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if (s.sources.isEmpty() || s.sources.contains("eng_Latn")) input.setText(R.string.trial_english);
        input.setSelectAllOnFocus(true);
        ui.add(box, input, 0);
        TextView result = ui.text("", 17, GREEN, true);
        result.setMaxLines(7);
        result.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());
        ui.add(box, result, 16);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(s.sourceLabel() + "  →  " + Settings.name(s.to))
                .setView(box).setPositiveButton("翻译", null).setNegativeButton("关闭", null).create();
        Engine.Job[] task = new Engine.Job[1];
        dialog.setOnDismissListener(d -> { if (task[0] != null) task[0].cancel(); });
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty() || text.length() > 2000) { input.setError("请输入 1 到 2000 个字符"); return; }
            if (task[0] != null) task[0].cancel();
            result.setText("正在本机翻译…");
            task[0] = engine.translate(text, s, (value, done) -> {
                if (task[0].source != null) dialog.setTitle(Settings.name(task[0].source) + "  →  " + Settings.name(s.to));
                result.setText(value);
            });
        });
    }

    void about() {
        new AlertDialog.Builder(this).setTitle("随译  ·  0.3.0")
                .setMessage(DISCLOSURE + "\n\n仅在内存中短暂保留文字。应用没有网络权限。"
                        + "点击模型页面会交给外部浏览器处理。\n\n"
                        + "遇到自绘气泡或受保护的界面，可能读不到消息。左右位置只是判断发送方的线索。"
                        + "\n\nPowered by VoxNexus\nVoxNexus MT Community License 1.0\n"
                        + "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms")
                .setNeutralButton("模型页面", (d, i) -> open(new Intent(Intent.ACTION_VIEW, Uri.parse(ModelFile.URL))))
                .setNegativeButton("开源许可", (d, i) -> licenses())
                .setPositiveButton("关闭", null).show();
    }

    private void licenses() {
        StringBuilder text = new StringBuilder();
        for (String name : new String[]{"language-model.txt", "fastText-MIT.txt", "VoxNexus-MIT.txt", "ggml-third-party.txt",
                "Apache-2.0.txt", "LLVM-Apache-2.0-with-LLVM-exceptions.txt"}) {
            try (InputStream in = getAssets().open(name)) {
                byte[] buf = new byte[4096];
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                int n;
                while ((n = in.read(buf)) >= 0) bytes.write(buf, 0, n);
                text.append(name).append("\n\n").append(new String(bytes.toByteArray(), StandardCharsets.UTF_8))
                        .append("\n\n");
            } catch (IOException e) { toast("无法读取许可文件"); return; }
        }
        new AlertDialog.Builder(this).setTitle("开源许可").setMessage(text).setPositiveButton("关闭", null).show();
    }

    private boolean open(Intent intent) {
        try { startActivity(intent); return true; }
        catch (ActivityNotFoundException | SecurityException e) {
            toast("无法打开，请检查系统设置或应用安装状态");
            return false;
        }
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
}
