package dev.xt.real;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

final class Settings {
    static final String APP = "app", ON = "on", FROM = "from", TO = "to";
    static final String MODE = "mode", APPS = "apps", SOURCES = "sources", DETECT = "auto";
    static final String THEME = "theme";
    static final String VOICE = "voice", SPEECH_ON = "speech_on";
    static final String SPEECH_APPS = "speech_apps", SPEECH_MODE = "speech_mode";
    enum Theme {
        COAST(R.string.coast, R.style.Coast), IRIS(R.string.iris, R.style.Iris),
        ROSE(R.string.rose, R.style.Rose), AMBER(R.string.amber, R.style.Amber),
        LAGOON(R.string.lagoon, R.style.Lagoon), GRAPHITE(R.string.graphite, R.style.Graphite);

        final int label;
        final int style;
        Theme(int label, int style) {
            this.label = label;
            this.style = style;
        }
        static Theme current(Context context) {
            String name = context.getSharedPreferences("translator", Context.MODE_PRIVATE).getString(THEME, "");
            for (Theme theme : values()) if (theme.name().equals(name)) return theme;
            return COAST;
        }
    }

    enum Mode {
        MANUAL(1, R.string.manual, R.string.manual_hint,
                R.string.manual_description, R.drawable.ic_touch),
        SELECTED(3, R.string.selected, R.string.selected_hint,
                R.string.selected_description, R.drawable.ic_selection),
        COMBINED(4, R.string.combined, R.string.combined_hint,
                R.string.combined_description, R.drawable.ic_paste);

        final int id, icon;
        final int label, hint, description;
        Mode(int id, int label, int hint, int description, int icon) {
            this.id = id;
            this.label = label;
            this.hint = hint;
            this.description = description;
            this.icon = icon;
        }

        static Mode fromId(int id) {
            // Only preserve gesture triggers for users who explicitly selected manual mode.
            for (Mode mode : values()) if (mode.id == id) return mode;
            return SELECTED;
        }

        int label(boolean speech) {
            if (!speech) return label;
            return switch (this) {
                case MANUAL -> R.string.tap_read;
                case SELECTED -> R.string.selection_read;
                case COMBINED -> label;
            };
        }

        int hint(boolean speech) {
            if (!speech) return hint;
            return switch (this) {
                case MANUAL -> R.string.tap_read_hint;
                case SELECTED -> R.string.selection_read_hint;
                case COMBINED -> R.string.combined_read_hint;
            };
        }

        int description(boolean speech) {
            if (!speech) return description;
            return switch (this) {
                case MANUAL -> R.string.tap_read_description;
                case SELECTED -> R.string.selection_read_description;
                case COMBINED -> R.string.combined_read_description;
            };
        }
    }

    final SharedPreferences prefs;
    final String from, to;
    final Set<String> apps, speechApps, sources;
    final boolean enabled;
    final VoicePack voice;
    final boolean speechEnabled;
    final Mode mode, speechMode;

    Settings(Context context) {
        prefs = context.getSharedPreferences("translator", Context.MODE_PRIVATE);
        // Old installations store a single package and language. Never broaden access on upgrade.
        apps = packages(context, prefs.getStringSet(APPS, Collections.singleton(prefs.getString(APP, ""))));
        speechApps = packages(context, prefs.getStringSet(SPEECH_APPS, apps));
        to = prefs.getString(TO, "zho_Hans");
        Set<String> langs = new TreeSet<>(prefs.getStringSet(SOURCES,
                Collections.singleton(prefs.getString(FROM, "eng_Latn"))));
        langs.retainAll(Arrays.asList(CODES));
        langs.remove(to);
        sources = Collections.unmodifiableSet(langs);
        from = langs.size() == 1 ? langs.iterator().next() : DETECT;
        mode = Mode.fromId(prefs.getInt(MODE, Mode.SELECTED.id));
        speechMode = Mode.fromId(prefs.getInt(SPEECH_MODE, Mode.COMBINED.id));
        enabled = prefs.getBoolean(ON, false) && !apps.isEmpty() && ModelFile.ready(context);
        voice = VoicePack.current(context);
        speechEnabled = prefs.getBoolean(SPEECH_ON, false) && !speechApps.isEmpty() && voice.ready(context);
    }

    private static Set<String> packages(Context context, Set<String> values) {
        Set<String> selected = new TreeSet<>(values);
        selected.remove("");
        selected.remove(context.getPackageName());
        return Collections.unmodifiableSet(selected);
    }

    Set<String> apps(boolean speech) { return speech ? speechApps : apps; }
    Mode mode(boolean speech) { return speech ? speechMode : mode; }

    void saveApps(boolean speech, Set<String> selected) {
        if (selected.equals(apps(speech))) return;
        SharedPreferences.Editor edit = prefs.edit();
        if (speech) {
            edit.putStringSet(SPEECH_APPS, selected).putBoolean(SPEECH_ON, false);
        } else {
            // Freeze the old shared list before the first translation-only change.
            if (!prefs.contains(SPEECH_APPS)) edit.putStringSet(SPEECH_APPS, speechApps);
            edit.putStringSet(APPS, selected).remove(APP).putBoolean(ON, false);
        }
        edit.apply();
    }

    boolean gestures() { return mode == Mode.MANUAL; }
    boolean active() { return enabled || speechEnabled; }
    boolean allows(String pkg, boolean speech) {
        return (speech ? speechEnabled : enabled) && apps(speech).contains(pkg);
    }

    Set<String> activeApps() {
        Set<String> result = new TreeSet<>();
        if (enabled) result.addAll(apps);
        if (speechEnabled) result.addAll(speechApps);
        return result;
    }

    String sourceLabel(Context context) {
        return sources.size() > 1 ? context.getString(R.string.source_count, sources.size()) : name(context, from);
    }

    void direction(Set<String> input, String target) {
        prefs.edit().putStringSet(SOURCES, new TreeSet<>(input)).remove(FROM).putString(TO, target).apply();
    }

    static final String[] CODES = {
        "eng_Latn", "zho_Hans", "zho_Hant", "jpn_Jpan", "kor_Hang", "fra_Latn", "deu_Latn",
        "spa_Latn", "rus_Cyrl", "por_Latn", "ita_Latn", "tha_Thai", "vie_Latn", "ind_Latn",
        "zsm_Latn", "tgl_Latn", "hin_Deva", "arb_Arab", "ben_Beng", "urd_Arab", "mar_Deva",
        "tel_Telu", "tur_Latn", "tam_Taml", "pes_Arab", "guj_Gujr", "pol_Latn", "mya_Mymr",
        "ukr_Cyrl", "nld_Latn", "khm_Khmr", "ces_Latn", "heb_Hebr"
    };
    static String name(Context context, String code) {
        if (DETECT.equals(code)) return context.getString(R.string.source_auto);
        int index = Arrays.asList(CODES).indexOf(code);
        return index < 0 ? code : context.getResources().getStringArray(R.array.language_names)[index];
    }
}
