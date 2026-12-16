package dev.xt.real;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final int IMPORT = 11;
    private static final String DISCLOSURE =
            "开启后，随译会通过无障碍服务读取你选定应用中的可见文字和位置，包括可能含隐私的聊天消息。"
            + "只有在你主动操作后才读取和翻译文字，结果显示在浮窗。不会截图、代你操作、保存聊天记录或上传内容。\n\n"
            + "仅在你点「粘贴」后读取一次剪贴板文字。请只选择愿意共享屏幕文字的应用。你可以在首页暂停，或在系统设置中关闭服务。";
    private HomeView home;
    private Engine engine;

    @Override protected void onCreate(Bundle state) {
        setTheme(Settings.Theme.current(this).style);
        super.onCreate(state);
        engine = (Engine) getApplication();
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
                            + s.mode.description + " 读不到文字时，可复制后点「粘贴」。")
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

    void selectMode() {
        Settings s = new Settings(this);
        new ChoiceSheet(this, "翻译方式").modes(s.mode, mode -> {
            if (mode != s.mode) s.prefs.edit().putInt(Settings.MODE, mode.id).apply();
            refresh();
        });
    }

    void selectTheme() {
        new ThemePicker(this).show(theme -> {
            if (theme == Settings.Theme.current(this)) return;
            new Settings(this).prefs.edit().putString(Settings.THEME, theme.name()).apply();
            recreate();
        });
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
        Settings s = new Settings(this);
        new AppPicker(this, s.apps).show(packages -> {
            if (!packages.equals(s.apps)) s.prefs.edit().putStringSet(Settings.APPS, packages)
                    .remove(Settings.APP).putBoolean(Settings.ON, false).apply();
            refresh();
        });
    }

    void access() {
        new AlertDialog.Builder(this).setTitle("无障碍服务的用途")
                .setMessage(DISCLOSURE + "\n\n前往「已安装的服务」或「下载的应用」，找到「"
                        + getString(R.string.service_name) + "」。授权后返回首页开始翻译。")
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
        new TrialSheet(this, engine).show();
    }

    void about() {
        new AlertDialog.Builder(this).setTitle("随译  ·  0.3.0")
                .setMessage(DISCLOSURE + "\n\n仅在内存中短暂保留文字。应用没有网络权限。"
                        + "点击模型页面会交给外部浏览器处理。\n\n"
                        + "遇到自绘气泡或受保护的界面，可能读不到消息。可以先复制文字，再点「粘贴」。"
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
