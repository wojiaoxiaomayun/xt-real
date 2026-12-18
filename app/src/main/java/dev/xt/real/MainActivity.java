package dev.xt.real;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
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
    private static final int IMPORT = 11, SPEAKERS = 12, PACK_BASE = 100;
    private HomeView home;
    private Engine engine;
    enum Page { TRANSLATE, SPEECH, GENERAL }
    private Page page = Page.TRANSLATE;
    private SpeechTrial trialSpeech;
    private VoiceControls voiceControls;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        setTheme(Settings.Theme.current(this).style);
        super.onCreate(state);
        if (state != null) page = Page.valueOf(state.getString("page", Page.TRANSLATE.name()));
        engine = (Engine) getApplication();
        home = new HomeView(this, page);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("page", page.name());
        super.onSaveInstanceState(state);
    }

    @Override protected void onStop() {
        if (trialSpeech != null) trialSpeech.dismiss();
        if (voiceControls != null) voiceControls.dismiss();
        super.onStop();
    }

    void showPage(Page next) {
        if (page == next) return;
        page = next;
        home = new HomeView(this, page);
        refresh();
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

    String appSummary(Set<String> apps) {
        if (apps.isEmpty()) return getString(R.string.select_apps);
        List<String> names = new ArrayList<>();
        for (String pkg : apps) {
            names.add(appName(pkg));
            if (names.size() == 2) break;
        }
        return apps.size() > 2 ? getResources().getQuantityString(R.plurals.app_summary, apps.size(),
                names.get(0), names.get(1), apps.size())
                : String.join(getString(R.string.list_separator), names);
    }

    void refresh() {
        home.update(new Settings(this), authorized(), engine);
        if (engine.showImportedSpeakers) {
            engine.showImportedSpeakers = false;
            if (page == Page.SPEECH && !isFinishing()) speechControl(false);
        }
    }

    void primary() {
        if (page == Page.GENERAL) return;
        boolean speechPage = page == Page.SPEECH;
        Settings s = new Settings(this);
        Set<String> apps = s.apps(speechPage);
        boolean access = authorized();
        String flag = speechPage ? Settings.SPEECH_ON : Settings.ON;
        if ((speechPage ? s.speechEnabled : s.enabled) && access) {
            s.prefs.edit().putBoolean(flag, false).apply();
            refresh();
        } else if (!(speechPage ? s.voice.ready(this) : ModelFile.ready(this))) modelDialog();
        else if (apps.isEmpty()) selectApp(speechPage);
        else if (!access) access();
        else {
            List<String> labels = new ArrayList<>();
            List<Intent> launches = new ArrayList<>();
            for (String pkg : apps) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) { toast(getString(R.string.app_missing)); selectApp(speechPage); return; }
                labels.add(appName(pkg));
                launches.add(launch);
            }
            new AlertDialog.Builder(this)
                    .setTitle(speechPage ? getString(R.string.start_read_prompt, getString(s.voice.language)) : getString(R.string.start_translate_prompt))
                    .setMessage(getString(R.string.selected_app_list, String.join(getString(R.string.list_separator), labels)) + "\n\n" + getString(R.string.disclosure) + "\n\n"
                            + getString(s.mode(speechPage).description(speechPage)) + " "
                            + (speechPage ? getString(R.string.stop_instructions) : getString(R.string.paste_instructions)))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.agree, (d, i) -> {
                        s.prefs.edit().putBoolean(flag, true).apply();
                        refresh();
                        if (launches.size() == 1) open(launches.get(0));
                        else new AlertDialog.Builder(this).setTitle(R.string.open_first)
                                .setItems(labels.toArray(new String[0]), (a, index) -> open(launches.get(index)))
                                .setNegativeButton(R.string.open_later, null).show();
                    }).show();
        }
    }

    void selectMode(boolean speech) {
        Settings s = new Settings(this);
        new ChoiceSheet(this, speech ? getString(R.string.reading_mode) : getString(R.string.translation_mode)).modes(s.mode(speech), speech, mode -> {
            if (mode != s.mode(speech))
                s.prefs.edit().putInt(speech ? Settings.SPEECH_MODE : Settings.MODE, mode.id).apply();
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
                labels.add(Settings.name(this, code));
            }
            new AlertDialog.Builder(this).setTitle(R.string.swap_target)
                    .setItems(labels.toArray(new String[0]), (d, i) -> {
                        s.direction(Collections.singleton(s.to), codes.get(i));
                        refresh();
                    }).setNegativeButton(R.string.cancel, null).show();
            return;
        }
        s.direction(Collections.singleton(s.to), s.from);
        refresh();
    }

    void selectLanguage(boolean source) {
        Settings s = new Settings(this);
        if (source) { selectSources(s); return; }
        int selected = Arrays.asList(Settings.CODES).indexOf(s.to);
        new AlertDialog.Builder(this).setTitle(R.string.target_language)
                .setSingleChoiceItems(getResources().getStringArray(R.array.language_names), selected, (d, i) -> {
                    String code = Settings.CODES[i];
                    if (code.equals(s.from)) swap();
                    else {
                        Set<String> sources = new HashSet<>(s.sources);
                        sources.remove(code);
                        s.direction(sources, code);
                    }
                    d.dismiss();
                    refresh();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void selectSources(Settings s) {
        List<String> codes = new ArrayList<>(Arrays.asList(Settings.CODES));
        codes.remove(s.to);
        String[] labels = new String[codes.size() + 1];
        boolean[] checked = new boolean[labels.length];
        labels[0] = getString(R.string.all_languages);
        checked[0] = s.sources.isEmpty();
        for (int i = 0; i < codes.size(); i++) {
            labels[i + 1] = Settings.name(this, codes.get(i));
            checked[i + 1] = s.sources.contains(codes.get(i));
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.source_languages)
                .setMultiChoiceItems(labels, checked, (d, index, on) -> {
                    checked[index] = on;
                    if (!on) return;
                    for (int i = 0; i < labels.length; i++) {
                        if ((i == 0) == (index == 0)) continue;
                        checked[i] = false;
                        ((AlertDialog)d).getListView().setItemChecked(i, false);
                    }
                }).setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.ok, null).show();
        // ListView only binds visible rows. Seed every choice and keep the complete selection.
        for (int i = 0; i < checked.length; i++) dialog.getListView().setItemChecked(i, checked[i]);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Set<String> sources = new HashSet<>();
            for (int i = 0; i < codes.size(); i++)
                if (checked[i + 1]) sources.add(codes.get(i));
            if (sources.isEmpty() && !checked[0]) {
                toast(getString(R.string.source_required)); return;
            }
            s.direction(sources, s.to);
            dialog.dismiss();
            refresh();
        });
    }

    void selectApp(boolean speech) {
        Settings s = new Settings(this);
        new AppPicker(this, s.apps(speech), speech).show(packages -> {
            s.saveApps(speech, packages);
            refresh();
        });
    }

    void access() {
        new AlertDialog.Builder(this).setTitle(R.string.access_purpose)
                .setMessage(getString(R.string.disclosure) + "\n\n"
                        + getString(R.string.access_steps, getString(R.string.service_name)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.open_settings, (d, i) ->
                        open(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
    }

    void modelDialog() {
        if (page == Page.SPEECH) {
            if (engine.speechProgress >= 0) { toast(getString(R.string.model_busy)); return; }
            voiceModel(VoicePack.current(this));
            return;
        }
        if (engine.progress >= 0) { toast(getString(R.string.model_import_busy)); return; }
        new AlertDialog.Builder(this).setTitle(R.string.import_vox)
                .setMessage(getString(R.string.model_instructions, ModelFile.NAME))
                .setNeutralButton(R.string.model_page, (d, i) -> open(new Intent(Intent.ACTION_VIEW, Uri.parse(ModelFile.URL))))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.choose_file, (d, i) -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                    try { startActivityForResult(picker, IMPORT); }
                    catch (ActivityNotFoundException e) { toast(getString(R.string.no_picker)); }
                }).show();
    }

    void voiceModel(VoicePack voice) {
        new VoiceSheet(this, engine, voice).show(this::refresh);
    }

    void speechLanguages() {
        if (engine.speechProgress < 0) VoiceSheet.languages(this);
    }

    void speechControl(boolean rate) {
        if (engine.speechProgress >= 0) { toast(getString(R.string.model_busy)); return; }
        voiceControls = new VoiceControls(this, engine, rate);
        voiceControls.show(this::refresh);
    }

    void pickSpeakers() { pickFiles(SPEAKERS); }
    void pickVoice(VoicePack voice) { pickFiles(PACK_BASE + voice.ordinal()); }

    private void pickFiles(int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(intent, request); }
        catch (ActivityNotFoundException e) { toast(getString(R.string.no_picker)); }
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (request == IMPORT && code == RESULT_OK && data != null && data.getData() != null)
            engine.install(data.getData());
        if ((request == SPEAKERS || (request >= PACK_BASE && request < PACK_BASE + VoicePack.values().length)) && code == RESULT_OK && data != null) {
            List<Uri> files = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    files.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) files.add(data.getData());
            for (Uri uri : files) {
                if (uri == null || !"content".equals(uri.getScheme())) { toast(getString(R.string.local_model_only)); return; }
            }
            if (request == SPEAKERS) engine.importSpeakers(files);
            else engine.installVoice(VoicePack.values()[request - PACK_BASE], files);
        }
    }

    void trial() {
        if (page == Page.SPEECH) {
            VoicePack voice = VoicePack.current(this);
            if (!voice.ready(this) || engine.speechProgress >= 0) { modelDialog(); return; }
            trialSpeech = new SpeechTrial(this, engine, voice);
            trialSpeech.show();
            return;
        }
        if (!ModelFile.ready(this)) { modelDialog(); return; }
        new TrialSheet(this, engine).show();
    }

    void about() {
        new AlertDialog.Builder(this).setTitle(R.string.about_title)
                .setMessage(getString(R.string.disclosure) + "\n\n" + getString(R.string.about_details)
                        + "\n\nPowered by VoxNexus\nVoxNexus MT Community License 1.0\n"
                        + "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms")
                .setNeutralButton(R.string.model_page, (d, i) -> open(new Intent(Intent.ACTION_VIEW, Uri.parse(ModelFile.URL))))
                .setNegativeButton(R.string.licenses, (d, i) -> licenses())
                .setPositiveButton(R.string.close, null).show();
    }

    private void licenses() {
        StringBuilder text = new StringBuilder();
        for (String name : new String[]{"Phonon-MIT.txt", "language-model.txt", "fastText-MIT.txt", "VoxNexus-MIT.txt", "ggml-third-party.txt",
                "Apache-2.0.txt", "LLVM-Apache-2.0-with-LLVM-exceptions.txt"}) {
            try (InputStream in = getAssets().open(name)) {
                byte[] buf = new byte[4096];
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                int n;
                while ((n = in.read(buf)) >= 0) bytes.write(buf, 0, n);
                text.append(name).append("\n\n").append(new String(bytes.toByteArray(), StandardCharsets.UTF_8))
                        .append("\n\n");
            } catch (IOException e) { toast(getString(R.string.license_error)); return; }
        }
        new AlertDialog.Builder(this).setTitle(R.string.licenses).setMessage(text).setPositiveButton(R.string.close, null).show();
    }

    boolean open(Intent intent) {
        try { startActivity(intent); return true; }
        catch (ActivityNotFoundException | SecurityException e) {
            toast(getString(R.string.open_failed));
            return false;
        }
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
}
